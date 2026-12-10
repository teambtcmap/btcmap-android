package org.btcmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch
import org.btcmap.util.rethrowIfCancellation

/** Test tag so a test can retry a failed load. */
const val MY_EVENTS_RETRY_TAG = "my-events-retry"

/** Test tag prefix for a card's revoke button, keyed by the event id. */
const val MY_EVENTS_REVOKE_TAG_PREFIX = "my-events-revoke-"

/** Test tag prefix for a card's duplicate button, keyed by the event id. */
const val MY_EVENTS_DUPLICATE_TAG_PREFIX = "my-events-duplicate-"

/** Test tag prefix for a whole card, keyed by the event id. */
const val MY_EVENTS_CARD_TAG_PREFIX = "my-events-card-"

/**
 * The window width at or above which the list splits off a map pane. It is the
 * Material 3 expanded breakpoint, so phones and small tablets keep the
 * single-column list.
 */
private val MY_EVENTS_WIDE_LAYOUT_WIDTH = 840.dp

/** The width of the card rail beside the map on a wide window. */
private val MY_EVENTS_LIST_PANE_WIDTH = 400.dp

/**
 * The banner's width-to-height ratio. A ratio rather than a fixed height keeps
 * the banner proportional on a tablet-sized card instead of a thin strip.
 */
private const val EVENT_CARD_MAP_ASPECT = 2.5f

/** A submitted event's review state, as the API reports it. */
enum class MyEventStatus {
    Pending,
    Live,
    Rejected;

    companion object {
        /**
         * Maps the API's status string. Anything unrecognised reads as pending,
         * the only state a fresh submission can be in.
         */
        fun fromValue(value: String): MyEventStatus = when (value) {
            "live" -> Live
            "rejected" -> Rejected
            else -> Pending
        }
    }
}

/**
 * One of the signed-in user's submitted events: enough to render it and to seed
 * a duplicate. [startsAtLocal] and [endsAtLocal] are the event's own wall-clock
 * times (no offset), so repeating it keeps the same local hour. [description] is
 * the free-form text, empty when the event has none.
 */
data class MyEventUi(
    val id: Long,
    val lat: Double,
    val lon: Double,
    val name: String,
    val website: String,
    val startsAt: Instant,
    val endsAt: Instant?,
    val status: MyEventStatus,
    val startsAtLocal: String,
    val endsAtLocal: String?,
    val description: String = "",
)

/** The my-events screen's strings, so it stays resource-free. */
data class MyEventsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    val duplicate: String,
    val revoke: String,
    val revokeFailed: String,
    val statusPending: String,
    val statusLive: String,
    val statusRejected: String,
    /** Formats a same-day event's date and its start and end times. */
    val dateRange: (date: String, start: String, end: String) -> String,
)

/**
 * The events the signed-in user has submitted, newest first, each a card with
 * its date and review status and duplicate/revoke actions. The list is loaded
 * through [load] and revoked through [revoke], so the host owns the API calls
 * and the screen stays testable; [onDuplicate] hands an event to the host to
 * open a pre-filled add-event screen.
 *
 * Below [MY_EVENTS_WIDE_LAYOUT_WIDTH] the cards sit in one column, each with a
 * map banner; above it the screen splits into a card rail beside [overviewMap],
 * which plots every event on one map and follows the card selection. The rail
 * drops the banners then, since the pane already shows where the events are.
 *
 * [map] renders the per-event banner and [overviewMap] the wide layout's map
 * pane; the host supplies both so a test can render the list without a GPU. The
 * screen carries no title of its own: the host shows "My events" in its own
 * title bar, and its back affordance leaves this screen.
 */
@Composable
fun MyEventsScreen(
    labels: MyEventsLabels,
    load: suspend () -> List<MyEventUi>,
    revoke: suspend (MyEventUi) -> Unit,
    onDuplicate: (MyEventUi) -> Unit,
    modifier: Modifier = Modifier,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit = { _, _ -> },
    overviewMap: @Composable (
        events: List<MyEventUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _ -> },
) {
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var events by remember { mutableStateOf<List<MyEventUi>>(emptyList()) }
    // The event the wide layout's map pane highlights and flies to, and the
    // card that drives it. A revoke drops the card, which also clears the
    // selection because the pane only sees the events still in the list.
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val revoking = remember { mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loadError = null
        try {
            events = orderMyEventsByDate(load(), Clock.System.now())
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            loadError = t.message ?: t.toString()
        } finally {
            loaded = true
        }
    }

    fun revokeEvent(event: MyEventUi) {
        actionError = null
        scope.launch {
            revoking.add(event.id)
            try {
                revoke(event)
                // Revocation soft-deletes the event, so it is gone from
                // /me/events; drop the card rather than refetch the list.
                events = events.filterNot { it.id == event.id }
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                actionError = labels.revokeFailed
            } finally {
                revoking.remove(event.id)
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    val error = loadError
    when {
        !loaded -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        error != null -> ErrorState(
            message = labels.failed,
            retry = labels.retry,
            onRetry = { scope.launch { reload() } },
            modifier = modifier,
        )

        events.isEmpty() -> EmptyState(message = labels.empty, modifier = modifier)

        else -> BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            // Remembered outside the branches, so dragging a window across the
            // breakpoint keeps the list's scroll position.
            val listState = rememberLazyListState()
            val selected = events.firstOrNull { it.id == selectedId }

            // A card selected on the map scrolls into view; a card the user
            // clicked is already visible, so it is left where it is.
            LaunchedEffect(selected?.id) {
                val id = selected?.id ?: return@LaunchedEffect
                val index = events.indexOfFirst { it.id == id }
                if (index < 0) return@LaunchedEffect
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                    listState.animateScrollToItem(index)
                }
            }

            if (maxWidth >= MY_EVENTS_WIDE_LAYOUT_WIDTH) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(MY_EVENTS_LIST_PANE_WIDTH)
                            .fillMaxHeight(),
                    ) {
                        actionError?.let { ActionErrorRow(it) }
                        MyEventsList(
                            events = events,
                            labels = labels,
                            revoking = revoking,
                            listState = listState,
                            showMaps = false,
                            selectedId = selected?.id,
                            onSelect = { selectedId = it },
                            map = map,
                            onDuplicate = onDuplicate,
                            onRevoke = ::revokeEvent,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    VerticalDivider(modifier = Modifier.fillMaxHeight())
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        overviewMap(
                            events,
                            selected?.id,
                            { selectedId = it },
                            Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                // One column, capped and centred so a tablet-sized window does
                // not stretch the cards edge to edge.
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = CONTENT_MAX_WIDTH)
                        .fillMaxWidth()
                        .fillMaxHeight(),
                ) {
                    actionError?.let { ActionErrorRow(it) }
                    MyEventsList(
                        events = events,
                        labels = labels,
                        revoking = revoking,
                        listState = listState,
                        showMaps = true,
                        selectedId = null,
                        onSelect = null,
                        map = map,
                        onDuplicate = onDuplicate,
                        onRevoke = ::revokeEvent,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** The cards themselves, shared by the single-column and the rail layouts. */
@Composable
private fun MyEventsList(
    events: List<MyEventUi>,
    labels: MyEventsLabels,
    revoking: List<Long>,
    listState: LazyListState,
    showMaps: Boolean,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit,
    onDuplicate: (MyEventUi) -> Unit,
    onRevoke: (MyEventUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(events, key = { it.id }) { event ->
            MyEventCard(
                event = event,
                labels = labels,
                revoking = event.id in revoking,
                selected = event.id == selectedId,
                showMap = showMaps,
                onClick = onSelect?.let { select -> { select(event.id) } },
                map = map,
                onDuplicate = { onDuplicate(event) },
                onRevoke = { onRevoke(event) },
            )
        }
    }
}

/** The failure of a card action, above the list. */
@Composable
private fun ActionErrorRow(message: String) {
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun MyEventCard(
    event: MyEventUi,
    labels: MyEventsLabels,
    revoking: Boolean,
    selected: Boolean,
    showMap: Boolean,
    /**
     * Selects the card in the wide layout's map pane, or null where a card is
     * not a selection target (the single-column layout).
     */
    onClick: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onRevoke: () -> Unit,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit,
) {
    EventCardShell(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(MY_EVENTS_CARD_TAG_PREFIX + event.id),
    ) {
        if (showMap) {
            // Full-width map banner; the card clips it to its rounded corners.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(EVENT_CARD_MAP_ASPECT)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                map(event, Modifier.fillMaxSize())
            }
        }

        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = event.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val time = eventTimeText(event.startsAt, event.endsAt, labels.dateRange)
            Text(
                text = listOfNotNull(time.start, time.end).joinToString(" - "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            // Footer: the review state on the start, the actions on the end,
            // so the card reads title -> date -> status/actions.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                StatusPill(status = event.status, labels = labels)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onDuplicate,
                        modifier = Modifier.testTag(MY_EVENTS_DUPLICATE_TAG_PREFIX + event.id),
                    ) {
                        Text(labels.duplicate)
                    }
                    if (event.status == MyEventStatus.Pending) {
                        TextButton(
                            onClick = onRevoke,
                            enabled = !revoking,
                            modifier = Modifier.testTag(MY_EVENTS_REVOKE_TAG_PREFIX + event.id),
                        ) {
                            if (revoking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(labels.revoke)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The card's frame: outlined, tinted on hover with a mouse and in the primary
 * container when it is the selected event, and clickable only where the card has
 * an action of its own.
 */
@Composable
private fun EventCardShell(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val colors = CardDefaults.outlinedCardColors(
        containerColor = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surface
        },
    )
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        CardDefaults.outlinedCardBorder()
    }

    if (onClick != null) {
        OutlinedCard(
            onClick = onClick,
            interactionSource = interaction,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    } else {
        OutlinedCard(
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    }
}

/** The review state as a tonal pill, the M3 way to show a non-interactive label. */
@Composable
private fun StatusPill(status: MyEventStatus, labels: MyEventsLabels, modifier: Modifier = Modifier) {
    val container = when (status) {
        MyEventStatus.Pending -> MaterialTheme.colorScheme.tertiaryContainer
        MyEventStatus.Live -> MaterialTheme.colorScheme.primaryContainer
        MyEventStatus.Rejected -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when (status) {
        MyEventStatus.Pending -> MaterialTheme.colorScheme.onTertiaryContainer
        MyEventStatus.Live -> MaterialTheme.colorScheme.onPrimaryContainer
        MyEventStatus.Rejected -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(percent = 50),
        modifier = modifier,
    ) {
        Text(
            text = statusLabel(status, labels),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            MaterialSymbol(
                glyph = "event_busy",
                contentDescription = null,
                size = 48.sp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    retry: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(MY_EVENTS_RETRY_TAG),
            ) {
                Text(retry)
            }
        }
    }
}

private fun statusLabel(status: MyEventStatus, labels: MyEventsLabels): String = when (status) {
    MyEventStatus.Pending -> labels.statusPending
    MyEventStatus.Live -> labels.statusLive
    MyEventStatus.Rejected -> labels.statusRejected
}

/**
 * Orders the user's saved events for display: the next upcoming events first
 * (soonest first), then past events (most recent first). That puts the event
 * closest to today at the top, rather than the newest submission.
 *
 * [now] is a parameter so the ordering is deterministic in tests.
 */
internal fun orderMyEventsByDate(events: List<MyEventUi>, now: Instant): List<MyEventUi> =
    events.sortedWith { a, b ->
        val aUpcoming = a.startsAt > now
        val bUpcoming = b.startsAt > now
        when {
            aUpcoming != bUpcoming -> if (aUpcoming) -1 else 1
            aUpcoming -> a.startsAt.compareTo(b.startsAt)
            else -> b.startsAt.compareTo(a.startsAt)
        }
    }
