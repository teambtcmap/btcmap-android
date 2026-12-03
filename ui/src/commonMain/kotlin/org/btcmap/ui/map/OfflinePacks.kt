package org.btcmap.ui.map

import kotlinx.coroutines.flow.StateFlow
import org.btcmap.offline.OfflineAreaState
import org.btcmap.offline.OfflineBounds

/**
 * The app-scoped offline regions the area screen drives.
 *
 * MapLibre Compose's offline storage only exists on Android and the JVM, so the
 * interface lives in common code and `MapLibreOfflinePacks` implements it for
 * those hosts. The browser has no offline packs.
 */
interface OfflinePacks {

    /** The state of every tracked area's pack, by area id. */
    val states: StateFlow<Map<Long, OfflineAreaState>>

    fun download(
        areaId: Long,
        areaName: String,
        bounds: OfflineBounds,
        styleUrl: String,
        maxZoom: Int,
    )

    fun delete(areaId: Long)

    fun dispose()

    /** Test-only: publishes [states] without touching storage or the network. */
    fun setStatesForTesting(states: Map<Long, OfflineAreaState>)
}
