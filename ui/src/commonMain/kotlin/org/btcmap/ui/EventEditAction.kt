package org.btcmap.ui

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.withContext
import org.btcmap.account.canManageEvents
import org.btcmap.db.Database
import org.btcmap.platform.ioDispatcher

/**
 * Whether the signed-in user may manage events — edit any event, create live
 * ones, review submissions. Reading it needs the cached user, so it starts false
 * and resolves off the main thread; the server stays authoritative.
 */
@Composable
internal fun rememberCanManageEvents(db: Database): Boolean {
    var canManage by remember { mutableStateOf(false) }

    LaunchedEffect(db) {
        canManage = withContext(ioDispatcher) { db.user.select()?.canManageEvents() } == true
    }

    return canManage
}

/**
 * The event screen's edit action for a top bar: an edit icon when [onEdit] is not
 * null (the user may manage events), nothing otherwise.
 */
@Composable
fun EventEditAction(
    labels: EventScreenLabels,
    onEdit: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (onEdit == null) return

    IconButton(
        onClick = onEdit,
        modifier = modifier.testTag(EVENT_EDIT_TAG),
    ) {
        MaterialSymbol(glyph = "edit", contentDescription = labels.edit)
    }
}

/**
 * The event screen's edit action as an overflow menu item, for when the title
 * needs the bar's width. [onClick] is expected to dismiss the menu first.
 */
@Composable
fun EventEditMenuItem(
    labels: EventScreenLabels,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(labels.edit) },
        leadingIcon = { MaterialSymbol(glyph = "edit", contentDescription = null) },
        onClick = onClick,
    )
}

/**
 * The event screen's delete action as an overflow menu item, paired with the
 * confirmation a [DeleteActionHandle] draws. [onClick] is expected to dismiss the
 * menu and request the confirmation.
 */
@Composable
fun EventDeleteMenuItem(
    labels: EventScreenLabels,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(labels.delete) },
        leadingIcon = { MaterialSymbol(glyph = "delete", contentDescription = null) },
        onClick = onClick,
    )
}
