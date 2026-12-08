package org.btcmap.web

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.svg.SvgDecoder
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.Source
import org.btcmap.account.AccountSession
import org.btcmap.api.Api
import org.btcmap.api.apiHttpClient
import org.btcmap.api.getEvent
import org.btcmap.api.toEvent
import org.btcmap.bundle.BundledAreas
import org.btcmap.bundle.BundledComments
import org.btcmap.bundle.BundledEvents
import org.btcmap.bundle.BundledPlaces
import org.btcmap.db.Database
import org.btcmap.db.table.event.Event
import org.btcmap.i18n.Strings
import org.btcmap.note.Notes
import org.btcmap.platform.ioDispatcher
import org.btcmap.search.NominatimSearch
import org.btcmap.settings.KEY_AUTH_TOKEN
import org.btcmap.settings.Settings
import org.btcmap.settings.applyLanguage
import org.btcmap.settings.hostedStyleUrl
import org.btcmap.settings.mapStyle
import org.btcmap.sync.Sync
import org.btcmap.sync.SyncManager
import org.btcmap.ui.AppRoot
import org.btcmap.ui.AppTheme
import org.btcmap.ui.AppRoute
import org.btcmap.ui.AppServices
import org.btcmap.ui.MapStyleSpec
import org.btcmap.ui.appLabels
import org.btcmap.ui.formatBytes
import org.btcmap.util.DeepLink
import org.btcmap.util.deepLinkForPath
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.toUrl
import org.w3c.dom.HTMLElement

private const val API_URL = "https://api.btcmap.org"
private const val USER_AGENT = "btcmap-web"
private const val DATABASE_NAME = "btcmap.db"
private const val ICON_FONT_URL = "material-symbols.ttf"
private const val BUNDLES_PATH = "bundles"

/** The snapshot at [name], fetched from the same CDN origin as the app shell. */
private suspend fun bundleSource(http: HttpClient, name: String): Source {
    val base = document.baseURI.substringBeforeLast('/')
    val response = http.get("$base/$BUNDLES_PATH/$name")
    check(response.status.isSuccess()) { "Could not fetch $name: ${response.status}" }
    return Buffer().write(response.body<ByteArray>())
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // Compose empties its container when it starts, so it mounts in #app while
    // the shell's startup screen (index.html) sits beside it and stays up until
    // Compose has painted a frame.
    val container = document.getElementById("app") as? HTMLElement ?: document.body!!
    ComposeViewport(container) {
        WebApp()
    }
}

@Composable
private fun WebApp() {
    LaunchedEffect(Unit) {
        // The HTML startup screen covers the canvas; drop it after the first
        // composed frame so the blank canvas is never visible, and mark the app
        // as started so the shell does not show its "taking too long" message.
        withFrameNanos { }
        document.documentElement?.setAttribute("data-app-ready", "true")
        document.getElementById("startup")?.remove()
    }

    var loaded by remember { mutableStateOf<WebServices?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var openPlaceId by remember { mutableStateOf<Long?>(null) }
    // The event a link opened, resolved before the root renders so the app
    // shows it straight away instead of the map and then a jump to the event.
    var pendingEvent by remember { mutableStateOf<Event?>(null) }
    // Bumped when the settings change the UI language, so the labels rebuild
    // without recreating the whole app.
    var labelsVersion by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        try {
            val web = WebServices.create(
                onMessage = { message = it },
                onOpenPlace = { openPlaceId = it },
            )
            when (val link = deepLinkForPath(window.location.pathname)) {
                is DeepLink.Event -> pendingEvent = web.eventById(link.id)
                is DeepLink.Place -> openPlaceId = link.id
                null -> Unit
            }
            loaded = web
        } catch (t: Throwable) {
            failure = t.message ?: t.toString()
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2_500)
            message = null
        }
    }

    AppTheme {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val web = loaded
            when {
                failure != null -> StartupMessage(title = "BTC Map", body = failure.orEmpty())
                web == null -> Loading()
                else -> {
                    val labels = remember(labelsVersion, web) {
                        appLabels(
                            strings = Strings.current(),
                            currentStyle = web.app.settings.mapStyle,
                            formatNumber = ::formatNumber,
                            formatBytes = ::formatBytes,
                            formatFeedDate = ::formatFeedDate,
                        )
                    }
                    AppRoot(
                        services = web.app,
                        platform = web.platform,
                        labels = labels,
                        startRoute = AppRoute.Map,
                        onExit = {},
                        openPlaceId = openPlaceId,
                        onOpenPlaceConsumed = { openPlaceId = null },
                        pendingEvent = pendingEvent,
                        onEventConsumed = { pendingEvent = null },
                        onRouteChanged = { route -> document.title = titleFor(route) },
                        onLanguageChanged = {
                            web.app.settings.applyLanguage()
                            labelsVersion++
                        },
                    )
                }
            }

            message?.let { text ->
                Surface(
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp),
                ) {
                    Text(
                        text = text,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Text(
            text = "Loading BTC Map…",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun StartupMessage(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/**
 * The browser tab's title for the screen on top. The map and the screens that
 * sit between it and an event keep the app's name, while an event names itself
 * so a tab opened from a link is recognisable among others.
 */
private fun titleFor(route: AppRoute): String = when (route) {
    is AppRoute.EventDetails -> "${route.event.name} - BTC Map"
    else -> "BTC Map"
}

/** The web host's services, built once the database worker has opened. */
private class WebServices(
    val app: AppServices,
    val platform: WebAppPlatform,
) {
    /**
     * Resolves a deep-linked event, preferring the local snapshot and falling
     * back to the API for one the database has not synced yet. A bad or
     * deleted id resolves to null, which leaves the app on the map.
     */
    suspend fun eventById(id: Long): Event? = withContext(ioDispatcher) {
        app.db.event.selectById(id) ?: try {
            app.api.getEvent(id).toEvent()
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            null
        }
    }

    companion object {
        suspend fun create(
            onMessage: (String) -> Unit,
            onOpenPlace: (Long) -> Unit,
        ): WebServices {
            val db = Database(driver = webSqliteDriver(), path = DATABASE_NAME).apply { connect() }
            val settings = Settings(dbProvider = { db }, legacyValues = { emptyMap() })
            settings.preload()
            settings.applyLanguage()

            val http = apiHttpClient(USER_AGENT)

            // Loading the typeface from its bytes gives the marker bitmaps the
            // real font on the first frame. A FontFamily that is still loading
            // when the services are built would keep the icon names as text.
            val iconFont = FontFamily(
                Font(
                    identity = "material-symbols",
                    data = http.get(ICON_FONT_URL).body(),
                ),
            )

            val api = Api(
                httpClient = http,
                baseUrl = { API_URL.toUrl() },
                token = { settings.getString(KEY_AUTH_TOKEN, null) },
                userAgent = USER_AGENT,
            )

            val syncManager = SyncManager(
                sync = { Sync(api, db) },
                refreshUser = { AccountSession.refresh(api, db, settings) },
                syncNotes = { Notes.sync(api, db, settings) },
                // The snapshots are served from this site's CDN origin, so a
                // fresh install gets its data from the edge instead of pulling
                // every row from the API. The import fetches them lazily, after
                // checking the database, so a seeded install downloads nothing.
                seedPlaces = { onBatch ->
                    BundledPlaces.import(db, onBatch) {
                        bundleSource(http, BundledPlaces.FILE_NAME)
                    }.placesImported
                },
                seedEvents = {
                    BundledEvents.import(db) {
                        bundleSource(http, BundledEvents.FILE_NAME)
                    }.eventsImported
                },
                seedComments = {
                    BundledComments.import(db) {
                        bundleSource(http, BundledComments.FILE_NAME)
                    }.commentsImported
                },
                seedAreas = {
                    BundledAreas.import(db) {
                        bundleSource(http, BundledAreas.FILE_NAME)
                    }.areasImported
                },
            )

            val imageLoader = ImageLoader.Builder(PlatformContext.INSTANCE)
                .components {
                    add(KtorNetworkFetcherFactory(http))
                    // Community icons are SVGs; the JVM hosts pick this up
                    // through the library's service loader, the browser has to
                    // register it explicitly.
                    add(SvgDecoder.Factory())
                }
                .build()
            // AsyncImage resolves through Coil's singleton, not through the
            // loader passed to AppServices, so make them the same instance.
            SingletonImageLoader.setSafe { imageLoader }

            val platform = WebAppPlatform(
                db = db,
                api = api,
                scope = CoroutineScope(SupervisorJob()),
                onOpenPlace = onOpenPlace,
                onMessage = onMessage,
            )

            val app = AppServices(
                api = api,
                db = db,
                settings = settings,
                syncController = syncManager,
                imageLoader = imageLoader,
                imageHomeDirectory = "/",
                authTokenLabel = "BTC Map (web)",
                offlinePacks = NoOfflinePacks(),
                offlineStyleUrlFor = { style -> style.hostedStyleUrl(systemDarkTheme()) },
                offlineStyleMatches = { _, _ -> false },
                usingOpenFreeMap = true,
                styleFor = { style -> MapStyleSpec(style.hostedStyleUrl(systemDarkTheme()), null) },
                iconFont = iconFont,
                nominatimSearch = NominatimSearch.create("$USER_AGENT (https://btcmap.org)"),
            )

            syncManager.start()
            return WebServices(app, platform)
        }
    }
}
