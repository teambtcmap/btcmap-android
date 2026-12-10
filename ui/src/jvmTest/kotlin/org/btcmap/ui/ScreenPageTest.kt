package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The standard top bar: actions stay in the bar while the title fits, and
 * collapse into an overflow menu when the title would be cut short.
 */
@OptIn(ExperimentalTestApi::class)
class ScreenPageTest {

    private val longTitle = "Bangtao Bitcoin Meetup, December 14 2026, at Taste Bar & Restaurant"

    @OptIn(ExperimentalTestApi::class)
    private fun androidx.compose.ui.test.ComposeUiTest.render(
        title: String,
        onAction: () -> Unit,
        onOverflowAction: () -> Unit,
    ) {
        setContent {
            AppTheme {
                // A phone-width window, where a long event name competes with the
                // actions for the bar's width.
                Box(modifier = Modifier.width(320.dp)) {
                    ScreenPage(
                        title = title,
                        onBack = {},
                        actions = {
                            IconButton(onClick = onAction) {
                                MaterialSymbol(glyph = "edit", contentDescription = "Edit")
                            }
                        },
                        overflowActions = { dismiss ->
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                onClick = {
                                    dismiss()
                                    onOverflowAction()
                                },
                            )
                        },
                        overflowContentDescription = "More actions",
                    ) {}
                }
            }
        }
    }

    @Test
    fun aShortTitle_keepsTheActionInTheBar() {
        var clicks = 0
        runComposeUiTest {
            render(title = "Meetup", onAction = { clicks++ }, onOverflowAction = { clicks++ })
            waitForIdle()
            onNodeWithContentDescription("Edit").assertIsDisplayed()
            onAllNodesWithContentDescription("More actions").assertCountEquals(0)
            onNodeWithContentDescription("Edit").performClick()
        }
        assertEquals(1, clicks)
    }

    @Test
    fun aLongTitle_collapsesTheActionIntoTheOverflow() {
        var barClicks = 0
        var overflowClicks = 0
        runComposeUiTest {
            render(
                title = longTitle,
                onAction = { barClicks++ },
                onOverflowAction = { overflowClicks++ },
            )
            // The collapse follows the title's first layout, so it lands a frame
            // after the composition.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithContentDescription("More actions").fetchSemanticsNodes().isNotEmpty()
            }
            onAllNodesWithContentDescription("Edit").assertCountEquals(0)
            onNodeWithContentDescription("More actions").performClick()
            onNodeWithText("Edit").assertIsDisplayed()
            onNodeWithText("Edit").performClick()
        }
        assertEquals(0, barClicks)
        assertEquals(1, overflowClicks)
    }
}
