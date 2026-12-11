package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * The my-events list: the fetched rows render with their status, an empty result
 * shows the empty state, a failed load can be retried, and a card's action
 * overflow offers duplicate, edit and delete.
 */
class MyEventsScreenTest {

    private val pending = MyEventUi(
        id = 1L,
        lat = 7.8,
        lon = 98.3,
        name = "Pending Meetup",
        website = "https://example.com",
        startsAt = Instant.parse("2026-11-01T18:00:00Z"),
        endsAt = null,
        status = MyEventStatus.Pending,
        startsAtLocal = "2026-11-01T18:00:00",
        endsAtLocal = null,
    )
    private val live = MyEventUi(
        id = 2L,
        lat = 7.9,
        lon = 98.4,
        name = "Live Meetup",
        website = "",
        startsAt = Instant.parse("2026-09-01T18:00:00Z"),
        endsAt = Instant.parse("2026-09-01T20:00:00Z"),
        status = MyEventStatus.Live,
        startsAtLocal = "2026-09-01T18:00:00",
        endsAtLocal = "2026-09-01T20:00:00",
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersEventsWithStatuses() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(pending, live) },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Pending Meetup").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Pending Meetup").assertIsDisplayed()
            onNodeWithText("Pending review").assertIsDisplayed()
            onNodeWithText("Live Meetup").assertIsDisplayed()
            // Both fixtures are in the past by now, so the live event drops
            // its "Live" chip: the "Past" section already says it is over.
            assertEquals(0, onAllNodesWithText("Live").fetchSemanticsNodes().size)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun emptyList_showsTheEmptyState() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { emptyList() },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            onNodeWithText("You haven't submitted any events yet.").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun failedLoad_retriesIntoTheList() {
        var attempts = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = {
                            attempts++
                            if (attempts == 1) throw RuntimeException("boom") else listOf(live)
                        },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            onNodeWithTag(MY_EVENTS_RETRY_TAG).assertIsDisplayed()
            onNodeWithTag(MY_EVENTS_RETRY_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Live Meetup").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Live Meetup").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun deletePending_asksToConfirmAndRemovesTheCard() {
        val deleted = mutableListOf<Long>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(pending, live) },
                        delete = { deleted += it.id },
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_MENU_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // The actions live in the overflow now, behind a confirmation.
            onNodeWithTag(MY_EVENTS_MENU_TAG_PREFIX + pending.id).performClick()
            onNodeWithTag(MY_EVENTS_DELETE_TAG_PREFIX + pending.id).performClick()
            onNodeWithTag(MY_EVENTS_DELETE_CONFIRM_TAG_PREFIX + pending.id).performClick()
            // Deleting soft-deletes the event, so its card is dropped.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Pending Meetup").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithText("Live Meetup").assertIsDisplayed()
        }
        assertEquals(listOf(pending.id), deleted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun deleteFailure_showsTheError() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(pending) },
                        delete = { throw RuntimeException("403") },
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_MENU_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_EVENTS_MENU_TAG_PREFIX + pending.id).performClick()
            onNodeWithTag(MY_EVENTS_DELETE_TAG_PREFIX + pending.id).performClick()
            onNodeWithTag(MY_EVENTS_DELETE_CONFIRM_TAG_PREFIX + pending.id).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't delete the event").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Couldn't delete the event").assertIsDisplayed()
            onNodeWithTag(MY_EVENTS_DELETE_ERROR_TAG_PREFIX + pending.id)
                .assertIsDisplayed()
            // The row keeps its pending state when the delete failed.
            onNodeWithText("Pending review").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun duplicate_callsBackWithTheEvent() {
        val duplicated = mutableListOf<MyEventUi>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(live) },
                        delete = {},
                        onDuplicate = { duplicated += it },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id).performClick()
            onNodeWithTag(MY_EVENTS_DUPLICATE_TAG_PREFIX + live.id).performClick()
        }
        assertEquals(listOf(live), duplicated)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun edit_callsBackForAManager() {
        val edited = mutableListOf<MyEventUi>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(live) },
                        delete = {},
                        onDuplicate = {},
                        onEdit = { edited += it },
                        canManageEvents = true,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id).performClick()
            onNodeWithTag(MY_EVENTS_EDIT_TAG_PREFIX + live.id).performClick()
        }
        assertEquals(listOf(live), edited)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun nonManagers_seeNeitherEditNorLiveDelete() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(live) },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_EVENTS_MENU_TAG_PREFIX + live.id).performClick()
            // Duplicate stays; a live event cannot be deleted without a role.
            onNodeWithTag(MY_EVENTS_DUPLICATE_TAG_PREFIX + live.id).assertIsDisplayed()
            assertEquals(
                0,
                onAllNodesWithTag(MY_EVENTS_EDIT_TAG_PREFIX + live.id)
                    .fetchSemanticsNodes()
                    .size,
            )
            assertEquals(
                0,
                onAllNodesWithTag(MY_EVENTS_DELETE_TAG_PREFIX + live.id)
                    .fetchSemanticsNodes()
                    .size,
            )
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_plotsOnlyUpcomingEventsAndSelectionFiltersThem() {
        var banners = 0
        var paneEvents: List<MyEventUi> = emptyList()
        var paneFit: List<MyEventUi> = emptyList()
        var selected: Long? = null
        var deselect: (() -> Unit)? = null
        val future = live.copy(
            id = 3L,
            name = "Future Meetup",
            startsAt = Instant.parse("2999-01-01T18:00:00Z"),
            endsAt = null,
        )
        val later = future.copy(
            id = 4L,
            name = "Later Meetup",
            startsAt = Instant.parse("2999-02-01T18:00:00Z"),
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MyEventsScreen(
                            labels = TEST_MY_EVENTS_LABELS,
                            load = { listOf(future, later, pending) },
                            delete = {},
                            onDuplicate = {},
                            map = { _, _ -> banners++ },
                            overviewMap = { events, fitEvents, selectedId, _, onDeselect, _ ->
                                paneEvents = events
                                paneFit = fitEvents
                                selected = selectedId
                                deselect = onDeselect
                            },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_CARD_TAG_PREFIX + future.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // The rail drops the per-card map banners: the pane shows where the
            // events are instead, with one map runtime rather than one per card.
            assertEquals(0, banners)
            // The pane plots and frames only the upcoming events; the past one
            // keeps its card but gets no pin.
            assertEquals(listOf(future, later), paneEvents)
            assertEquals(listOf(future, later), paneFit)
            assertEquals(null, selected)

            // Picking a card leaves only that event's pin on the map.
            onNodeWithTag(MY_EVENTS_CARD_TAG_PREFIX + future.id).performClick()
            waitUntil(timeoutMillis = 5_000) { selected == future.id }
            assertEquals(listOf(future), paneEvents)
            assertEquals(listOf(future, later), paneFit)
            onNodeWithText("Future Meetup").assertIsDisplayed()

            // A click on the map drops the selection and brings the default
            // pins back.
            runOnIdle { deselect?.invoke() }
            waitUntil(timeoutMillis = 5_000) { selected == null }
            assertEquals(listOf(future, later), paneEvents)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_selectingAPastEventShowsItsPin() {
        var paneEvents: List<MyEventUi> = emptyList()
        var paneFit: List<MyEventUi> = emptyList()
        var selected: Long? = null
        val future = live.copy(
            id = 3L,
            name = "Future Meetup",
            startsAt = Instant.parse("2999-01-01T18:00:00Z"),
            endsAt = null,
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MyEventsScreen(
                            labels = TEST_MY_EVENTS_LABELS,
                            load = { listOf(future, pending) },
                            delete = {},
                            onDuplicate = {},
                            overviewMap = { events, fitEvents, selectedId, _, _, _ ->
                                paneEvents = events
                                paneFit = fitEvents
                                selected = selectedId
                            },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_CARD_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertEquals(listOf(future), paneEvents)

            // A past card picked in the rail reveals its pin, which the default
            // view hides, while the opening fit still frames the upcoming event.
            onNodeWithTag(MY_EVENTS_CARD_TAG_PREFIX + pending.id).performClick()
            waitUntil(timeoutMillis = 5_000) { selected == pending.id }
            assertEquals(listOf(pending), paneEvents)
            assertEquals(listOf(future), paneFit)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_withOnlyPastEvents_framesThemWithoutPins() {
        var paneEvents: List<MyEventUi> = emptyList()
        var paneFit: List<MyEventUi> = emptyList()
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MyEventsScreen(
                            labels = TEST_MY_EVENTS_LABELS,
                            load = { listOf(pending, live) },
                            delete = {},
                            onDuplicate = {},
                            overviewMap = { events, fitEvents, _, _, _, _ ->
                                paneEvents = events
                                paneFit = fitEvents
                            },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_EVENTS_CARD_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // Nothing upcoming: the past events frame the pane, but no pin is
            // drawn for them.
            assertEquals(emptyList(), paneEvents)
            assertEquals(setOf(pending, live), paneFit.toSet())
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_withNoEvents_stillShowsTheMapPane() {
        var paneRendered = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MyEventsScreen(
                            labels = TEST_MY_EVENTS_LABELS,
                            load = { emptyList() },
                            delete = {},
                            onDuplicate = {},
                            overviewMap = { _, _, _, _, _, _ -> paneRendered = true },
                        )
                    }
                }
            }
            onNodeWithText("You haven't submitted any events yet.").assertIsDisplayed()
            // With nothing to fit the pane falls back to the main map's last
            // viewport, so it still renders beside the empty rail.
            assertEquals(true, paneRendered)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun narrowWindow_keepsTheMapBannerOnEachCard() {
        var banners = 0
        var paneRendered = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(400.dp, 800.dp)) {
                        MyEventsScreen(
                            labels = TEST_MY_EVENTS_LABELS,
                            load = { listOf(pending, live) },
                            delete = {},
                            onDuplicate = {},
                            map = { _, _ -> banners++ },
                            overviewMap = { _, _, _, _, _, _ -> paneRendered = true },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Pending Meetup").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(true, banners > 0)
            assertEquals(false, paneRendered)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersUpcomingAndPastSections() {
        val future = pending.copy(
            id = 3L,
            name = "Future Meetup",
            startsAt = Instant.parse("2999-01-01T18:00:00Z"),
            startsAtLocal = "2999-01-01T18:00:00",
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(future, live) },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Future Meetup").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Upcoming").assertIsDisplayed()
            onNodeWithText("Past").assertIsDisplayed()
            onNodeWithText("Future Meetup").assertIsDisplayed()
            onNodeWithText("Live Meetup").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun liveChip_showsForUpcomingEventsOnly() {
        val upcomingLive = live.copy(
            id = 3L,
            name = "Upcoming Live",
            startsAt = Instant.parse("2999-01-01T18:00:00Z"),
            endsAt = null,
        )
        val pastLive = live.copy(id = 4L, name = "Past Live")
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(upcomingLive, pastLive) },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Upcoming Live").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Upcoming Live").assertIsDisplayed()
            onNodeWithText("Past Live").assertIsDisplayed()
            // The upcoming live event keeps its chip; the past one drops it.
            assertEquals(1, onAllNodesWithText("Live").fetchSemanticsNodes().size)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun allUpcoming_hidesThePastHeading() {
        val future = live.copy(
            id = 3L,
            name = "Future Meetup",
            startsAt = Instant.parse("2999-01-01T18:00:00Z"),
            endsAt = null,
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyEventsScreen(
                        labels = TEST_MY_EVENTS_LABELS,
                        load = { listOf(future) },
                        delete = {},
                        onDuplicate = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Future Meetup").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Upcoming").assertIsDisplayed()
            assertEquals(0, onAllNodesWithText("Past").fetchSemanticsNodes().size)
        }
    }

    @Test
    fun toEvent_seedsTheEditFormFromTheListCopy() {
        val cached = pending.copy(
            website = "https://example.com/meetup",
            description = "Weekly meetup",
            placeOsmId = "node/1",
        ).toEvent()

        assertEquals(pending.id, cached.id)
        assertEquals(pending.lat, cached.lat)
        assertEquals(pending.lon, cached.lon)
        assertEquals(pending.name, cached.name)
        assertEquals("https://example.com/meetup", cached.website.toString())
        assertEquals(pending.startsAt, cached.startsAt)
        assertEquals(pending.endsAt, cached.endsAt)
        assertEquals("node/1", cached.placeOsmId)
        assertEquals("Weekly meetup", cached.description)
    }

    @Test
    fun toEvent_leavesABlankWebsiteAndDescriptionNull() {
        val cached = pending.copy(website = "", description = "", placeOsmId = null).toEvent()

        assertEquals(null, cached.website)
        assertEquals(null, cached.description)
        assertEquals(null, cached.placeOsmId)
    }

    @Test
    fun myEventSections_groupsUpcomingThenPast() {
        val now = Instant.parse("2026-10-05T12:00:00Z")
        fun event(id: Long, start: String, end: String? = null) = MyEventUi(
            id = id,
            lat = 0.0,
            lon = 0.0,
            name = "Event $id",
            website = "",
            startsAt = Instant.parse(start),
            endsAt = end?.let(Instant::parse),
            status = MyEventStatus.Pending,
            startsAtLocal = start,
            endsAtLocal = end,
        )

        val sections = myEventSections(
            listOf(
                event(1L, "2026-09-01T18:00:00Z"), // oldest past
                event(2L, "2026-12-01T18:00:00Z"), // furthest future
                event(3L, "2026-10-07T18:00:00Z"), // soonest upcoming
                event(4L, "2026-09-20T18:00:00Z"), // most recent past
                // Started before now but still running: stays upcoming.
                event(5L, "2026-10-04T18:00:00Z", "2026-10-06T18:00:00Z"),
            ),
            now,
        )

        // Upcoming soonest first, then past most recent first.
        assertEquals(listOf(true, false), sections.map { it.upcoming })
        assertEquals(listOf(5L, 3L, 2L), sections[0].events.map { it.id })
        assertEquals(listOf(4L, 1L), sections[1].events.map { it.id })
    }
}
