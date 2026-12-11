package org.btcmap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The already-resolved strings [UserProfileScreen] renders. */
data class UserProfileLabels(
    val username: String,
    val password: String,
    val savedPlaces: String,
    val savedAreas: String,
    val logOut: String,
    val editUsername: String,
    val editPassword: String,
    val uploadedImages: String,
    val myEvents: String,
    val myNotes: String,
)

data class UserProfileUiState(
    val username: String,
    val password: String,
    val labels: UserProfileLabels,
)

/** The window width at or above which the account uses its two-pane layout. */
private val PROFILE_EXPANDED_WIDTH = 840.dp

/** The widest the two-pane layout grows before it stops and centres. */
private val PROFILE_MAX_WIDTH = 1000.dp

/**
 * The signed-in account page: a placeholder avatar and username above the
 * account's edit actions, with the user's saved and submitted content in a
 * second group. [message] is an optional confirmation banner, such as the one
 * shown after a username or password change.
 *
 * The layout follows the Material 3 window size classes: a single column on a
 * phone, and two panes once the window is as wide as [PROFILE_EXPANDED_WIDTH],
 * so a desktop or tablet window uses its width instead of stretching one
 * narrow column across it.
 */
@Composable
fun UserProfileScreen(
    state: UserProfileUiState,
    onEditUsername: () -> Unit,
    onEditPassword: () -> Unit,
    onOpenSavedPlaces: () -> Unit,
    onOpenSavedAreas: () -> Unit,
    onOpenUploadedImages: () -> Unit,
    onOpenMyEvents: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onLogOut: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoPane = maxWidth >= PROFILE_EXPANDED_WIDTH
        val contentWidth = if (twoPane) PROFILE_MAX_WIDTH else CONTENT_MAX_WIDTH
        val horizontal = if (maxWidth >= 600.dp) 24.dp else 16.dp

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = contentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontal, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                message?.let { MessageBanner(it) }

                if (twoPane) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ProfileHeader(state)
                            AccountCard(state, onEditUsername, onEditPassword)
                            LogOutButton(state.labels.logOut, onLogOut)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            ContentCard(
                                state = state,
                                onOpenSavedPlaces = onOpenSavedPlaces,
                                onOpenSavedAreas = onOpenSavedAreas,
                                onOpenMyEvents = onOpenMyEvents,
                                onOpenMyNotes = onOpenMyNotes,
                                onOpenUploadedImages = onOpenUploadedImages,
                            )
                        }
                    }
                } else {
                    ProfileHeader(state)
                    AccountCard(state, onEditUsername, onEditPassword)
                    ContentCard(
                        state = state,
                        onOpenSavedPlaces = onOpenSavedPlaces,
                        onOpenSavedAreas = onOpenSavedAreas,
                        onOpenMyEvents = onOpenMyEvents,
                        onOpenMyNotes = onOpenMyNotes,
                        onOpenUploadedImages = onOpenUploadedImages,
                    )
                    LogOutButton(state.labels.logOut, onLogOut)
                }
            }
        }
    }
}

/** The avatar and username at the top of the account page. */
@Composable
private fun ProfileHeader(state: UserProfileUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        AvatarPlaceholder()
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = state.labels.username,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = state.username,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A generic avatar until accounts carry a picture: a person glyph in a tonal
 * circle. It is decorative, so the username beside it is the only announcement.
 */
@Composable
private fun AvatarPlaceholder() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .size(80.dp)
            .clearAndSetSemantics {},
    ) {
        Box(contentAlignment = Alignment.Center) {
            MaterialSymbol(glyph = "person", contentDescription = null, size = 44.sp)
        }
    }
}

/** The username and password rows. */
@Composable
private fun AccountCard(
    state: UserProfileUiState,
    onEditUsername: () -> Unit,
    onEditPassword: () -> Unit,
) {
    ProfileCard {
        EditRow(
            glyph = "person",
            title = state.labels.editUsername,
            value = state.username,
            onClick = onEditUsername,
        )
        ListDivider()
        EditRow(
            glyph = "lock",
            title = state.labels.editPassword,
            value = state.password,
            onClick = onEditPassword,
        )
    }
}

/** The saved and submitted content the account owns. */
@Composable
private fun ContentCard(
    state: UserProfileUiState,
    onOpenSavedPlaces: () -> Unit,
    onOpenSavedAreas: () -> Unit,
    onOpenUploadedImages: () -> Unit,
    onOpenMyEvents: () -> Unit,
    onOpenMyNotes: () -> Unit,
) {
    ProfileCard {
        NavRow(
            glyph = "bookmark",
            text = state.labels.savedPlaces,
            onClick = onOpenSavedPlaces,
        )
        ListDivider()
        NavRow(
            glyph = "public",
            text = state.labels.savedAreas,
            onClick = onOpenSavedAreas,
        )
        ListDivider()
        NavRow(
            glyph = "event",
            text = state.labels.myEvents,
            onClick = onOpenMyEvents,
        )
        ListDivider()
        NavRow(
            glyph = "notes",
            text = state.labels.myNotes,
            onClick = onOpenMyNotes,
        )
        ListDivider()
        NavRow(
            glyph = "photo_library",
            text = state.labels.uploadedImages,
            onClick = onOpenUploadedImages,
        )
    }
}

/** A grouped card of account rows. */
@Composable
private fun ProfileCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        content = content,
    )
}

/** A row that opens an edit form, showing the current value underneath. */
@Composable
private fun EditRow(
    glyph: String,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(
                text = value,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = { LeadingIcon(glyph) },
        trailingContent = {
            MaterialSymbol(
                glyph = "edit",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** A row that opens one of the user's content lists. */
@Composable
private fun NavRow(glyph: String, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { LeadingIcon(glyph) },
        trailingContent = {
            MaterialSymbol(
                glyph = "chevron_right",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/** A row's leading glyph in a tonal, rounded container. */
@Composable
private fun LeadingIcon(glyph: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            MaterialSymbol(glyph = glyph, contentDescription = null, size = 22.sp)
        }
    }
}

/** A divider inset to start where the row's text starts, past the leading icon. */
@Composable
private fun ListDivider() {
    HorizontalDivider(modifier = Modifier.padding(start = 72.dp))
}

@Composable
private fun LogOutButton(label: String, onLogOut: () -> Unit) {
    OutlinedButton(
        onClick = onLogOut,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
        ),
    ) {
        MaterialSymbol(glyph = "logout", contentDescription = null, size = 20.sp)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

/** A confirmation banner, such as the one after a username change. */
@Composable
private fun MessageBanner(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            MaterialSymbol(glyph = "check_circle", contentDescription = null, size = 20.sp)
            Spacer(Modifier.width(12.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
