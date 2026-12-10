package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/**
 * A screen with the app's standard top bar: a back affordance, a title and
 * optional [actions], with [content] filling the space below.
 *
 * Shared by every host that shows a screen which does not draw its own top bar,
 * so the Android fragments and the desktop window present the same chrome. A
 * screen that owns its top bar instead (the add-place, add-event and
 * event-review forms) builds its own `Scaffold`; this is for the plain pages
 * wrapped around a shared body.
 *
 * [overflowActions] are the same actions as menu items, drawn in an overflow
 * menu when the title would be cut short beside [actions] — on a narrow window or
 * with a long title. The title is measured by the bar itself: when it reports
 * that its text had to be ellipsized, the actions collapse for that width and
 * title. [dismiss] closes the menu, so an item should run it before its own
 * action. A null [overflowActions] keeps [actions] in the bar at all widths.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenPage(
    title: String,
    onBack: () -> Unit,
    backContentDescription: String = "Back",
    actions: @Composable RowScope.() -> Unit = {},
    overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    /** The overflow button's accessible name; used only with [overflowActions]. */
    overflowContentDescription: String = "",
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            // The bar's own width, which decides whether the title has room for
            // the actions beside it.
            BoxWithConstraints {
                // Reset when the title or the width changes; once collapsed the
                // bar stays collapsed, because with the room the menu frees the
                // title no longer reports an overflow.
                var collapsed by remember(title, maxWidth) { mutableStateOf(false) }
                var menuOpen by remember { mutableStateOf(false) }

                TopAppBar(
                    title = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { layout ->
                                if (
                                    overflowActions != null &&
                                    !collapsed &&
                                    layout.hasVisualOverflow
                                ) {
                                    collapsed = true
                                }
                            },
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            MaterialSymbol(
                                glyph = "arrow_back",
                                contentDescription = backContentDescription,
                            )
                        }
                    },
                    actions = {
                        if (overflowActions != null && collapsed) {
                            // The menu anchors to its button, so the Box wraps
                            // both and the button keeps the bar's alignment.
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    MaterialSymbol(
                                        glyph = "more_vert",
                                        contentDescription = overflowContentDescription,
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false },
                                ) {
                                    overflowActions(this) { menuOpen = false }
                                }
                            }
                        } else {
                            actions()
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            content()
        }
    }
}
