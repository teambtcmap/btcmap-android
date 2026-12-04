package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.btcmap.platform.ioDispatcher
import org.btcmap.platform.runsOnSingleThread
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.StyleLoadState

/**
 * Keeps the rows fetched for the map's viewport up to date while the camera
 * moves.
 *
 * Only the visible bounds are queried: an expanded box would fetch several
 * times the objects the map can draw, and a pan re-queries anyway.
 */
@Composable
fun <T : Any> rememberViewportData(
    state: MapState,
    /**
     * Bumped by the host when the synced data behind these rows changed, so the
     * viewport is queried again instead of being left stale until the next
     * camera move.
     */
    reloadKey: Int = 0,
    /**
     * Whether the kind is on the map. A hidden kind is not queried: the query
     * scans the rows in view, and asking for something that cannot be drawn
     * only queues work in front of the kinds the user is waiting for.
     */
    enabled: Boolean = true,
    fetch: suspend (ViewportBounds) -> List<T>,
): State<Set<T>> {
    val latestFetch by rememberUpdatedState(fetch)

    // A State rather than the value: reading it in the screen's composition
    // would recompose the whole screen on every viewport update, which on the
    // browser is most of a frame and leaves the map waiting behind it.
    val snapshot = remember { mutableStateOf<Set<T>>(emptySet()) }

    LaunchedEffect(state, state.style.loadState, reloadKey, enabled) {
        if (!enabled) {
            snapshot.value = emptySet()
            return@LaunchedEffect
        }
        if (state.style.loadState !is StyleLoadState.Ready) return@LaunchedEffect

        coroutineScope {
            // A query cannot be interrupted once the SQLite worker has started
            // it, so cancelling it and starting another would only queue a
            // second query behind the first. Keep one request slot instead: a
            // move during a fetch replaces the pending request, and the latest
            // viewport is queried after the running one finishes.
            val requests = Channel<Unit>(Channel.CONFLATED)

            launch {
                // A drag moves the camera for as long as the finger is down, and
                // a fling can keep it gliding for seconds after the release, so
                // waiting for it to stop would leave the map bare for the whole
                // gesture. Keep fetching while it moves: the features reach the
                // map as it pans, and the query on the move end only fills the
                // last stretch.
                //
                // A single-threaded host pays for every publish on the thread
                // the map draws with, so it asks less often: one at a time
                // instead of building a backlog that the pin the user is
                // waiting for ends up behind.
                val interval = if (runsOnSingleThread) {
                    CAMERA_PREFETCH_SINGLE_THREAD_MS
                } else {
                    CAMERA_PREFETCH_MS
                }
                while (true) {
                    if (state.isCameraMoving) {
                            requests.trySend(Unit)
                        delay(interval)
                    } else {
                        delay(CAMERA_SETTLE_POLL_MS)
                    }
                }
            }

            launch {
                state.events.filterIsInstance<MapEvent.CameraMoveEnded>().collectLatest {
                    // A wheel zoom reports its move end as the animation starts,
                    // and a gesture can report one per step, so the event alone
                    // does not mean the camera has stopped. Wait for it to stop,
                    // then for a quiet moment, so the query is for the viewport
                    // the user is looking at instead of one the camera has
                    // already left.
                    while (state.isCameraMoving) delay(CAMERA_SETTLE_POLL_MS)
                    delay(CAMERA_SETTLE_MS)
                    requests.trySend(Unit)
                }
            }

            // Load the initial viewport without waiting for a camera move.
            requests.trySend(Unit)

            while (true) {
                requests.receive()

                // viewport is null until the map renders its first frame. Wait
                // for it instead of bailing, so the features around the initial
                // camera load without the user having to move the map.
                val viewport = state.viewport ?: state.awaitViewport()
                val bounds = ViewportBounds(viewport.visibleBounds)
                val rows = withContext(ioDispatcher) { latestFetch(bounds) }

                // The camera may have moved while the query ran. While it is
                // still moving the next request corrects this one, and showing
                // the pins that did arrive beats leaving the map bare mid-pan;
                // once it has stopped, only an exact match is published.
                val current = state.viewport
                val moved = current != null && ViewportBounds(current.visibleBounds) != bounds
                if (moved) {
                    // Drop it and wait for the next refresh: asking again right
                    // away would spawn a query per completion, and the worker
                    // would spend its time on viewports the camera has left.
                    continue
                }

                val near = rows.toSet()
                if (near == snapshot.value) continue
                snapshot.value = near
            }
        }
    }

    return snapshot
}

/** How long the camera has to stay still before its viewport is queried. */
internal const val CAMERA_SETTLE_MS = 50L

/** How often a moving camera is re-checked while waiting for it to stop. */
private const val CAMERA_SETTLE_POLL_MS = 20L

/** How often the viewport is refreshed while the camera is being moved. */
private const val CAMERA_PREFETCH_MS = 120L

/**
 * The same on a host where the map shares the one thread: each publish costs a
 * sizeable slice of a frame there, and asking for them faster than that builds
 * a backlog instead of producing pins.
 */
private const val CAMERA_PREFETCH_SINGLE_THREAD_MS = 400L
