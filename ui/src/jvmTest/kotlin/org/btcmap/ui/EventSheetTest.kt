package org.btcmap.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import org.btcmap.db.table.event.Event
import org.btcmap.ui.map.MarkerPalette
import org.btcmap.util.toUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * The map's event sheet: its header carries the event's name and actions, and
 * the event body renders beneath it without its own map.
 */
@OptIn(ExperimentalTestApi::class)
class EventSheetTest {

    private val event = Event(
        id = 1L,
        lat = 7.8,
        lon = 98.3,
        name = "Phuket Bitcoin Meetup",
        website = "https://example.com/meetup".toUrl(),
        startsAt = Instant.parse("2026-11-01T18:00:00Z"),
        endsAt = Instant.parse("2026-11-01T20:00:00Z"),
    )

    private val palette = MarkerPalette(
        markerBackground = Color(0xFF00BCD4),
        markerIcon = Color.White,
        boostedMarkerBackground = Color(0xFF00BCD4),
        boostedMarkerIcon = Color.White,
        badgeBackground = Color(0xFFE53935),
        badgeText = Color.White,
    )

    @Test
    fun showsTheNameActionsAndBody() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    EventSheet(
                        event = event,
                        geoJson = "",
                        styleUrl = "",
                        styleJson = null,
                        palette = palette,
                        iconFont = null,
                        usingOpenFreeMap = true,
                        labels = TEST_EVENT_SCREEN_LABELS,
                        onDismiss = {},
                        onOpenUrl = {},
                        onOpenFullScreen = {},
                        onDirections = {},
                        onEdit = {},
                        onDelete = {},
                    )
                }
            }
            onNodeWithText("Phuket Bitcoin Meetup").assertIsDisplayed()
            onNodeWithContentDescription("Directions").assertIsDisplayed()
            onNodeWithContentDescription("Edit event").assertIsDisplayed()
            onNodeWithContentDescription("Open full screen").assertIsDisplayed()
            onNodeWithTag(EVENT_EDIT_TAG).assertIsDisplayed()
            onNodeWithTag(EVENT_DELETE_TAG).assertIsDisplayed()
            onNodeWithTag(EVENT_WEBSITE_TAG).assertExists()
        }
    }

    @Test
    fun openFullScreen_callsBack() {
        var opened = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    EventSheet(
                        event = event,
                        geoJson = "",
                        styleUrl = "",
                        styleJson = null,
                        palette = palette,
                        iconFont = null,
                        usingOpenFreeMap = true,
                        labels = TEST_EVENT_SCREEN_LABELS,
                        onDismiss = {},
                        onOpenFullScreen = { opened++ },
                    )
                }
            }
            onNodeWithTag(EVENT_FULL_SCREEN_TAG).performClick()
        }
        assertEquals(1, opened)
    }

    @Test
    fun drawsNoFullScreenActionWhenTheHostDoesNotOfferIt() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    EventSheet(
                        event = event,
                        geoJson = "",
                        styleUrl = "",
                        styleJson = null,
                        palette = palette,
                        iconFont = null,
                        usingOpenFreeMap = true,
                        labels = TEST_EVENT_SCREEN_LABELS,
                        onDismiss = {},
                    )
                }
            }
            onNodeWithTag(EVENT_FULL_SCREEN_TAG).assertDoesNotExist()
        }
    }

    @Test
    fun drawsNoEditActionWhenTheUserMayNotEdit() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    EventSheet(
                        event = event,
                        geoJson = "",
                        styleUrl = "",
                        styleJson = null,
                        palette = palette,
                        iconFont = null,
                        usingOpenFreeMap = true,
                        labels = TEST_EVENT_SCREEN_LABELS,
                        onDismiss = {},
                        onEdit = null,
                    )
                }
            }
            onNodeWithTag(EVENT_EDIT_TAG).assertDoesNotExist()
        }
    }
}
