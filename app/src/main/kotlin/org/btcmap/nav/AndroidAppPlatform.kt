package org.btcmap.nav

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.source
import org.btcmap.App
import org.btcmap.BuildConfig
import org.btcmap.api.ActivityFeedItem
import org.btcmap.api.getPlaceOsmId
import org.btcmap.dbstats.BundleStats
import org.btcmap.dbstats.DATABASE_BUNDLES
import org.btcmap.dbstats.readBundles
import org.btcmap.db.table.event.Event
import org.btcmap.event.displayWebsite
import org.btcmap.i18n.Strings
import org.btcmap.map.UpdateNotificationController
import org.btcmap.platform.ioDispatcher
import org.btcmap.place.toOsmUrl
import org.btcmap.ui.AppPlatform
import org.btcmap.util.markdownLinksAsText
import org.btcmap.util.userFacingMessage

/** The Android implementation of the shared [AppPlatform]. */
class AndroidAppPlatform(
    private val activity: org.btcmap.Activity,
    private val photoPicker: suspend () -> List<ByteArray>,
    private val openPlaceAction: (Long) -> Unit,
) : AppPlatform {

    private val availableUpdate = MutableStateFlow(false)

    private val updateController = UpdateNotificationController(
        context = activity,
        lifecycleOwner = activity,
        onUpdateAvailable = { availableUpdate.value = it },
    )

    override val updateAvailable: StateFlow<Boolean> = availableUpdate

    override fun showUpdateDialog() {
        updateController.showDialog()
    }

    // Only the beta build can install its own updates, so only it reports a
    // version or offers the manual check. The release is updated by its store
    // and the debug build is installed locally.
    override val updateVersionLabel: String?
        get() = updateController.versionLabel.takeIf { BuildConfig.BUILD_TYPE == "beta" }

    override fun checkForUpdates(onResult: (String) -> Unit) {
        updateController.checkForUpdates(onResult)
    }

    override fun reportFullyDrawn() {
        activity.reportFullyDrawn()
    }

    override fun openUrl(url: String) {
        activity.startActivity(
            Intent.createChooser(Intent(Intent.ACTION_VIEW, url.toUri()), null),
        )
    }

    override fun openLightningWallet(bolt11: String) {
        val intent = Intent(Intent.ACTION_VIEW, "lightning:$bolt11".toUri())
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            activity.showMessage(Strings.current()["you_dont_have_a_compatible_wallet"])
        }
    }

    override fun copyBolt11(label: String, bolt11: String) {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, bolt11))
        activity.showMessage(Strings.current()["copied_to_clipboard"])
    }

    override fun showMessage(message: String) {
        activity.showMessage(message)
    }

    override fun openPlace(placeId: Long) {
        openPlaceAction(placeId)
    }

    override fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        activity.startActivity(Intent.createChooser(intent, null))
    }

    override fun openDialer(phone: String?) {
        val number = phone?.trim()
        if (number.isNullOrEmpty()) return
        activity.startActivity(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))
    }

    override fun openEmail(email: String?) {
        val address = email?.trim()
        if (address.isNullOrEmpty()) return
        activity.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri()))
    }

    /**
     * Targets the browser explicitly: a plain VIEW intent would be captured by
     * this app's own verified App Link for btcmap.org/merchant and reopen the
     * place instead of the site. Falls back to a chooser that excludes this app.
     */
    override fun openOnBtcmap(url: String) {
        val uri = url.toUri()

        CustomTabsClient.getPackageName(activity, null)?.let { browser ->
            val customTabs = CustomTabsIntent.Builder().build()
            customTabs.intent.setPackage(browser)
            try {
                customTabs.launchUrl(activity, uri)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall through to the chooser below.
            }
        }

        val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), null)
        chooser.putExtra(
            Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(activity, org.btcmap.Activity::class.java)),
        )
        try {
            activity.startActivity(chooser)
        } catch (t: Throwable) {
            showError(t)
        }
    }

    override fun openDirections(lat: Double, lon: Double) {
        val coordinates = "$lat,$lon"
        val uri = "geo:$coordinates?q=$coordinates".toUri()
        activity.startActivity(
            Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), null),
        )
    }

    /**
     * The calendar app's own new-event editor, pre-filled: the insert intent is
     * permission-free (the user confirms in the calendar app) and needs no `.ics`
     * file to hand over. The event's website joins the description, since the
     * insert extras have no URL field.
     */
    override fun addEventToCalendar(event: Event) {
        val details = buildList {
            event.description?.takeIf { it.isNotBlank() }?.let { add(markdownLinksAsText(it)) }
            event.displayWebsite?.let { add(it.toString()) }
        }.joinToString("\n\n")

        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startsAt.toEpochMilliseconds())
            .putExtra(CalendarContract.Events.TITLE, event.name)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, "${event.lat},${event.lon}")
        event.endsAt?.let {
            intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it.toEpochMilliseconds())
        }
        if (details.isNotEmpty()) {
            intent.putExtra(CalendarContract.Events.DESCRIPTION, details)
        }

        try {
            activity.startActivity(Intent.createChooser(intent, null))
        } catch (_: ActivityNotFoundException) {
            activity.showMessage(Strings.current()["event_add_to_calendar_failed"])
        }
    }

    override suspend fun pickPhotos(): List<ByteArray> = photoPicker()

    override suspend fun loadBundles(): Map<String, BundleStats> = withContext(ioDispatcher) {
        val reads = readBundles(DATABASE_BUNDLES) { fileName ->
            runCatching { activity.assets.open(fileName).source() }.getOrNull()
        }
        reads.failures.forEach(::showError)
        reads.stats
    }

    override fun showError(throwable: Throwable) {
        // A screen's coroutine may call this from a non-Looper thread, so post
        // the toast to the main looper rather than toasting in place.
        val message = throwable.userFacingMessage(Strings.current()["error"])
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        }
    }

    override fun openFeedItem(item: ActivityFeedItem) {
        if (item.type == ActivityFeedItem.TYPE_PLACE_DELETED) {
            openDeletedPlace(item.placeId)
        }
    }

    /**
     * A deleted place has no screen to open, so its feed row opens the
     * OpenStreetMap page instead. The OSM id comes from the local tombstone when
     * present, and from the server otherwise.
     */
    private fun openDeletedPlace(placeId: Long) {
        activity.lifecycleScope.launch {
            val app = activity.applicationContext as App
            val osmId = withContext(ioDispatcher) {
                app.db.place.selectByIdIncludingDeleted(placeId)?.osmId
                    ?: try {
                        app.api.getPlaceOsmId(placeId)
                    } catch (t: Throwable) {
                        null
                    }
            } ?: return@launch

            val url = osmId.toOsmUrl() ?: return@launch
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        }
    }
}
