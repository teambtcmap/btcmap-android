package org.btcmap.sync

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The observable face of the app-scoped sync.
 *
 * Screens depend on this rather than on [SyncManager] so a test can install a
 * controller that keeps the background full sync out of the way while leaving
 * an explicitly requested comments sync working.
 */
interface SyncController {
    val state: StateFlow<SyncState>
    val events: SharedFlow<SyncEvent>

    /**
     * The timings of the last completed full sync run, or null before the first
     * one. In memory only, for the database stats screen.
     */
    val lastSyncStats: StateFlow<SyncRunStats?>

    /**
     * Requests a full sync: it runs now, or after the run already in progress.
     * Requests made while one is running collapse into a single extra run, so a
     * screen that has just changed data is guaranteed a sync that sees it.
     */
    fun start()

    /**
     * Syncs only the comments, for a screen that has to wait for its own change
     * rather than for the whole full sync.
     */
    suspend fun syncComments(): Sync.Report
}
