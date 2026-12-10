package org.btcmap.web

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.btcmap.api.ActivityFeedItem
import org.btcmap.api.Api
import org.btcmap.api.getPlaceOsmId
import org.btcmap.db.Database
import org.btcmap.db.table.event.Event
import org.btcmap.dbstats.BundleStats
import org.btcmap.event.calendarFileName
import org.btcmap.event.toIcs
import org.btcmap.i18n.Strings
import org.btcmap.place.toOsmUrl
import org.btcmap.ui.AppPlatform
import org.btcmap.ui.map.OfflinePacks
import org.btcmap.offline.OfflineAreaState
import org.btcmap.offline.OfflineBounds
import org.btcmap.util.userFacingMessage

@JsFun("(url) => { window.open(url, '_blank', 'noopener,noreferrer'); }")
private external fun jsOpen(url: String)

@JsFun("(url) => { window.location.href = url; }")
private external fun jsNavigate(url: String)

@JsFun("(text) => { navigator.clipboard?.writeText(text).catch(() => {}); }")
private external fun jsCopy(text: String)

@JsFun(
    """(text) => {
        if (navigator.share) {
            navigator.share({ text }).catch(() => {});
        } else {
            navigator.clipboard?.writeText(text).catch(() => {});
        }
    }""",
)
private external fun jsShare(text: String)

@JsFun("(message) => { console.error(message); }")
private external fun jsConsoleError(message: String)

/**
 * Saves [content] as [name]. A browser cannot hand a file to another app
 * directly, so the `.ics` lands in the downloads folder and the user opens it,
 * which registers the event with their calendar.
 */
@JsFun(
    """(name, content) => {
        const blob = new Blob([content], { type: 'text/calendar;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = name;
        document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        setTimeout(() => URL.revokeObjectURL(url), 10000);
    }""",
)
private external fun jsDownloadCalendar(name: String, content: String)

@JsFun("() => /Android/i.test(navigator.userAgent)")
private external fun jsIsAndroid(): Boolean

// iPadOS reports a desktop Macintosh user agent; the touch points give it away.
@JsFun(
    """() => /iPhone|iPad|iPod/i.test(navigator.userAgent) ||
        (/Macintosh/i.test(navigator.userAgent) && navigator.maxTouchPoints > 1)""",
)
private external fun jsIsIos(): Boolean

/** The browser implementation of the shared [AppPlatform]. */
class WebAppPlatform(
    private val db: Database,
    private val api: Api,
    private val scope: CoroutineScope,
    private val onOpenPlace: (Long) -> Unit,
    private val onMessage: (String) -> Unit,
) : AppPlatform {

    private val availableUpdate = MutableStateFlow(false)

    override val updateAvailable: StateFlow<Boolean> = availableUpdate

    override fun showUpdateDialog() = Unit

    override fun openUrl(url: String) = jsOpen(url)

    override fun openLightningWallet(bolt11: String) = jsNavigate("lightning:$bolt11")

    override fun copyBolt11(label: String, bolt11: String) {
        jsCopy(bolt11)
        onMessage(Strings.current()["copied_to_clipboard"])
    }

    override fun showMessage(message: String) = onMessage(message)

    /**
     * Hands the directions to the phone's own maps app: Android apps answer a
     * `geo:` URI and iOS answers Apple Maps' link, so the tap opens the
     * installed navigation app, or the system's app chooser, instead of a web
     * page. A desktop browser has no such handler and keeps the OpenStreetMap
     * directions page.
     */
    override fun openDirections(lat: Double, lon: Double) {
        val coordinates = "$lat,$lon"
        when {
            jsIsAndroid() -> jsNavigate("geo:$coordinates?q=$coordinates")
            jsIsIos() -> jsNavigate("https://maps.apple.com/?daddr=$coordinates")
            else -> jsOpen("https://www.openstreetmap.org/directions?to=$coordinates")
        }
    }

    override fun addEventToCalendar(event: Event) {
        jsDownloadCalendar(event.calendarFileName(), event.toIcs())
    }

    /** Selecting photos needs a file-input bridge to Kotlin; not wired yet. */
    override suspend fun pickPhotos(): List<ByteArray> = emptyList()

    /** The browser has no bundled database snapshots. */
    override suspend fun loadBundles(): Map<String, BundleStats> = emptyMap()

    override fun showError(throwable: Throwable) {
        val message = throwable.userFacingMessage(Strings.current()["error"])
        jsConsoleError(message)
        onMessage(message)
    }

    override fun openFeedItem(item: ActivityFeedItem) {
        if (item.type != ActivityFeedItem.TYPE_PLACE_DELETED) return
        scope.launch {
            val osmId = db.place.selectByIdIncludingDeleted(item.placeId)?.osmId
                ?: runCatching { api.getPlaceOsmId(item.placeId) }.getOrNull()
            val url = osmId?.toOsmUrl() ?: return@launch
            jsOpen(url)
        }
    }

    override fun openPlace(placeId: Long) = onOpenPlace(placeId)

    override fun shareText(text: String) = jsShare(text)

    override fun openDialer(phone: String?) {
        val number = phone?.trim()
        if (!number.isNullOrEmpty()) jsNavigate("tel:$number")
    }

    override fun openEmail(email: String?) {
        val address = email?.trim()
        if (!address.isNullOrEmpty()) jsNavigate("mailto:$address")
    }

    override fun openOnBtcmap(url: String) = jsOpen(url)

    override val updateVersionLabel: String? get() = null

    override fun checkForUpdates(onResult: (String) -> Unit) = Unit

    override fun reportFullyDrawn() = Unit
}

/** The browser has no MapLibre offline storage, so packs are never available. */
class NoOfflinePacks : OfflinePacks {
    private val _states = MutableStateFlow<Map<Long, OfflineAreaState>>(emptyMap())

    override val states: StateFlow<Map<Long, OfflineAreaState>> = _states

    override fun download(
        areaId: Long,
        areaName: String,
        bounds: OfflineBounds,
        styleUrl: String,
        maxZoom: Int,
    ) = Unit

    override fun delete(areaId: Long) = Unit

    override fun dispose() = Unit

    override fun setStatesForTesting(states: Map<Long, OfflineAreaState>) {
        _states.value = states
    }
}
