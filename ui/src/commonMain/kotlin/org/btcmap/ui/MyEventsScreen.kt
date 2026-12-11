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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import io.ktor.http.Url
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch
import org.btcmap.db.table.event.Event
import org.btcmap.util.rethrowIfCancellation

/** Test tag so a test can retry a failed load. */
const val MY_EVENTS_RETRY_TAG = "my-events-retry"

/** Test tag prefix for a card's action overflow button, keyed by the event id. */
const val MY_EVENTS_MENU_TAG_PREFIX = "my-events-menu-"

/** Test tag prefix for a card's duplicate menu item, keyed by the event id. */
const val MY_EVENTS_DUPLICATE_TAG_PREFIX = "my-events-duplicate-"

/** Test tag prefix for a card's edit menu item, keyed by the event id. */
const val MY_EVENTS_EDIT_TAG_PREFIX = "my-events-edit-"

/** Test tag prefix for a card's delete menu item, keyed by the event id. */
const val MY_EVENTS_DELETE_TAG_PREFIX = "my-events-delete-"

/** Test tag prefix for a card's delete confirmation button, keyed by the event id. */
const val MY_EVENTS_DELETE_CONFIRM_TAG_PREFIX = "my-events-delete-confirm-"

/** Test tag prefix for a card's delete failure, keyed by the event id. */
const val MY_EVENTS_DELETE_ERROR_TAG_PREFIX = "my-events-delete-error-"

/** Test tag prefix for a whole card, keyed by the event id. */
const val MY_EVENTS_CARD_TAG_PREFIX = "my-events-card-"

/** Lazy-list key prefix for a section heading, so a header and a card never share a key. */
private const val MY_EVENTS_SECTION_KEY_PREFIX = "my-events-section-"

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
    /** The optional OpenStreetMap place link, in `<type>/<id>` form. */
    val placeOsmId: String? = null,
)

/**
 * The cached [Event] shape the edit route takes, built from this list item. The
 * list comes from `GET /me/events` rather than the event cache, so the edit form
 * is seeded from it directly; a blank website or description becomes null rather
 * than an empty value the form would submit.
 */
fun MyEventUi.toEvent(): Event = Event(
    id = id,
    lat = lat,
    lon = lon,
    name = name,
    website = website.takeIf { it.isNotEmpty() }?.let { runCatching { Url(it) }.getOrNull() },
    startsAt = startsAt,
    endsAt = endsAt,
    placeOsmId = placeOsmId,
    description = description.takeIf { it.isNotEmpty() },
)

/** The my-events screen's strings, so it stays resource-free. */
data class MyEventsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    val duplicate: String,
    val edit: String,
    /** The delete action and its confirmation's confirm button. */
    val delete: String,
    val deleteConfirmTitle: String,
    val deleteConfirmMessage: String,
    /** Shown in the confirmation when the delete call fails. */
    val deleteFailed: String,
    /** The confirmation's dismiss button. */
    val cancel: String,
    /** The action overflow's content description. */
    val moreActions: String,
    val statusPending: String,
    val statusLive: String,
    val statusRejected: String,
    /** The heading above the events that have not ended yet. */
    val upcoming: String,
    /** The heading above the events that have ended. */
    val past: String,
    /** Formats a same-day event's date and its start and end times. */
    val dateRange: (date: String, start: String, end: String) -> String,
)

/**
 * The events the signed-in user has submitted, split into an "Upcoming" and a
 * "Past" section, each a card with its date and review status and an action
 * overflow holding duplicate, edit and delete. An event stays upcoming until it
 * ends, so an ongoing multi-day event is not filed away early, and a past event
 * drops its "Live" chip, which would otherwise read as though it were still
 * running. The list is loaded through [load] and deleted through [delete], so
 * the host owns the API calls and the screen stays testable; [onDuplicate] and
 * [onEdit] hand an event to the host to open a pre-filled form.
 *
 * [canManageEvents] is whether the signed-in user holds an event manager, admin
 * or root role: edit is offered only then, and delete only for a live or
 * rejected event — a pending submission can always be deleted by its submitter,
 * which the API calls revoking. The server stays authoritative, and a refused
 * request leaves the card in place with the failure in the confirmation.
 *
 * Below [MY_EVENTS_WIDE_LAYOUT_WIDTH] the cards sit in one column, each with a
 * map banner; above it the screen splits into a card rail beside [overviewMap],
 * which plots the upcoming events on one map and follows the card selection.
 * The rail drops the banners then, since the pane already shows where the events
 * are. The pane plots only the upcoming events and frames them; with none
 * upcoming it still frames the past events but draws no pins, and with no events
 * at all it opens at the main map's last viewport. Picking a card leaves only
 * that event's pin on the map — including a past one, whose pin is otherwise
 * hidden — and a click on the map drops the selection and restores the opening
 * camera and pins.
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
    delete: suspend (MyEventUi) -> Unit,
    onDuplicate: (MyEventUi) -> Unit,
    onEdit: (MyEventUi) -> Unit = {},
    canManageEvents: Boolean = false,
    modifier: Modifier = Modifier,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit = { _, _ -> },
    /**
     * The wide layout's map pane. [events] are the pins to plot — the upcoming
     * events, or only the card the user picked — while [fitEvents] are the ones
     * whose bounds frame the pane, falling back to the past events when nothing
     * is upcoming. [onDeselect] runs when the map itself is clicked, so a
     * selection can be dropped and the pane restored to [fitEvents].
     */
    overviewMap: @Composable (
        events: List<MyEventUi>,
        fitEvents: List<MyEventUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        onDeselect: () -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _, _, _ -> },
) {
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var sections by remember { mutableStateOf<List<MyEventsSection>>(emptyList()) }
    // The cards in list order, flattened out of the sections, for the empty
    // check, the map pane and the selected card's position.
    val events = sections.flatMap { it.events }
    // The event the wide layout's map pane highlights and flies to, and the
    // card that drives it. A delete drops the card, which also clears the
    // selection because the pane only sees the events still in the list.
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loadError = null
        try {
            sections = myEventSections(load(), Clock.System.now())
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            loadError = t.message ?: t.toString()
        } finally {
            loaded = true
        }
    }

    suspend fun deleteEvent(event: MyEventUi) {
        delete(event)
        // Deleting soft-deletes the event, so it is gone from /me/events;
        // drop the card rather than refetch the list. A section left with no
        // cards disappears with it.
        sections = sections
            .map { section ->
                section.copy(events = section.events.filterNot { it.id == event.id })
            }
            .filter { it.events.isNotEmpty() }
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

        else -> BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            // Remembered outside the branches, so dragging a window across the
            // breakpoint keeps the list's scroll position.
            val listState = rememberLazyListState()
            val selected = events.firstOrNull { it.id == selectedId }
            val rows = remember(sections) { myEventsRows(sections) }
            val upcoming = sections.firstOrNull { it.upcoming }?.events.orEmpty()
            val past = sections.firstOrNull { !it.upcoming }?.events.orEmpty()
            // The pane plots only what is still ahead, or the single card the
            // user picked — including a past one, whose pin is otherwise hidden.
            // With nothing upcoming it still frames the past events, but draws
            // no pins for them, and with no events at all it opens at the main
            // map's last viewport. The default fit is kept for the reset that a
            // click on the map performs.
            val fitEvents = upcoming.ifEmpty { past }
            val paneEvents = selected?.let { listOf(it) } ?: upcoming

            // A card selected on the map scrolls into view; a card the user
            // clicked is already visible, so it is left where it is.
            LaunchedEffect(selected?.id) {
                val id = selected?.id ?: return@LaunchedEffect
                val index = rows.indexOfFirst { it is MyEventsRow.Card && it.event.id == id }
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
                        if (events.isEmpty()) {
                            EmptyState(message = labels.empty, modifier = Modifier.fillMaxSize())
                        } else {
                            MyEventsList(
                                rows = rows,
                                labels = labels,
                                listState = listState,
                                showMaps = false,
                                selectedId = selected?.id,
                                onSelect = { selectedId = it },
                                canManageEvents = canManageEvents,
                                map = map,
                                onDuplicate = onDuplicate,
                                onEdit = onEdit,
                                onDelete = ::deleteEvent,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    VerticalDivider(modifier = Modifier.fillMaxHeight())
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        overviewMap(
                            paneEvents,
                            fitEvents,
                            selected?.id,
                            { selectedId = it },
                            { selectedId = null },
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
                    if (events.isEmpty()) {
                        EmptyState(message = labels.empty, modifier = Modifier.fillMaxSize())
                    } else {
                        MyEventsList(
                            rows = rows,
                            labels = labels,
                            listState = listState,
                            showMaps = true,
                            selectedId = null,
                            onSelect = null,
                            canManageEvents = canManageEvents,
                            map = map,
                            onDuplicate = onDuplicate,
                            onEdit = onEdit,
                            onDelete = ::deleteEvent,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

/** A heading and the cards it groups, in display order. */
internal data class MyEventsSection(
    /** True for the events that have not ended yet, false for the past ones. */
    val upcoming: Boolean,
    val events: List<MyEventUi>,
)

/** One row of the list: a section heading or an event card. */
private sealed interface MyEventsRow {
    data class Header(val upcoming: Boolean) : MyEventsRow

    /** [past] is true when the card sits under the "Past" heading. */
    data class Card(val event: MyEventUi, val past: Boolean) : MyEventsRow
}

/** Flattens [sections] into the list's rows, each heading above its cards. */
private fun myEventsRows(sections: List<MyEventsSection>): List<MyEventsRow> = buildList {
    sections.forEach { section ->
        add(MyEventsRow.Header(section.upcoming))
        section.events.forEach { add(MyEventsRow.Card(it, past = !section.upcoming)) }
    }
}

/** The cards themselves, shared by the single-column and the rail layouts. */
@Composable
private fun MyEventsList(
    rows: List<MyEventsRow>,
    labels: MyEventsLabels,
    listState: LazyListState,
    showMaps: Boolean,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    canManageEvents: Boolean,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit,
    onDuplicate: (MyEventUi) -> Unit,
    onEdit: (MyEventUi) -> Unit,
    onDelete: suspend (MyEventUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            items = rows,
            key = { _, row ->
                when (row) {
                    is MyEventsRow.Header -> MY_EVENTS_SECTION_KEY_PREFIX + row.upcoming
                    is MyEventsRow.Card -> row.event.id
                }
            },
        ) { index, row ->
            when (row) {
                is MyEventsRow.Header -> MyEventsSectionHeader(
                    text = if (row.upcoming) labels.upcoming else labels.past,
                    // The first heading sits directly under the content
                    // padding; a later one gets extra air above the cards it
                    // follows, on top of the list's own spacing.
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 8.dp),
                )

                is MyEventsRow.Card -> MyEventCard(
                    event = row.event,
                    past = row.past,
                    labels = labels,
                    selected = row.event.id == selectedId,
                    showMap = showMaps,
                    canManageEvents = canManageEvents,
                    onClick = onSelect?.let { select -> { select(row.event.id) } },
                    map = map,
                    onDuplicate = { onDuplicate(row.event) },
                    onEdit = { onEdit(row.event) },
                    // A pending submission is always the submitter's to
                    // delete; a live or rejected one needs a manager's RPC.
                    onDelete = if (
                        canManageEvents || row.event.status == MyEventStatus.Pending
                    ) {
                        { onDelete(row.event) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun MyEventsSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun MyEventCard(
    event: MyEventUi,
    /** True when the card is under the "Past" heading. */
    past: Boolean,
    labels: MyEventsLabels,
    selected: Boolean,
    showMap: Boolean,
    /** Whether edit is offered; delete availability travels with [onDelete]. */
    canManageEvents: Boolean,
    /**
     * Selects the card in the wide layout's map pane, or null where a card is
     * not a selection target (the single-column layout).
     */
    onClick: (() -> Unit)?,
    onDuplicate: () -> Unit,
    onEdit: () -> Unit,
    /** Null when the signed-in user may not delete this event. */
    onDelete: (suspend () -> Unit)?,
    map: @Composable (event: MyEventUi, modifier: Modifier) -> Unit,
) {
    val deleteHandle = rememberDeleteActionHandle(
        labels = DeleteActionLabels(
            delete = labels.delete,
            title = labels.deleteConfirmTitle,
            message = labels.deleteConfirmMessage,
            failed = labels.deleteFailed,
            cancel = labels.cancel,
        ),
        onDelete = onDelete,
        // The card is dropped by the delete call itself, from the list.
        onDeleted = {},
        confirmTag = MY_EVENTS_DELETE_CONFIRM_TAG_PREFIX + event.id,
        errorTag = MY_EVENTS_DELETE_ERROR_TAG_PREFIX + event.id,
    )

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

        // One list-item row: the name and date on the start, the review state
        // and the action overflow on the end. Keeping them on one line stops the
        // 48 dp menu button from leaving a mostly empty footer under a short
        // date. A past event's "live" chip is dropped — the section already says
        // it is over, so the chip would read as if it were still live — while
        // pending and rejected stay, because they still ask something of the
        // user.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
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
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!(past && event.status == MyEventStatus.Live)) {
                Spacer(Modifier.width(12.dp))
                StatusPill(status = event.status, labels = labels)
                Spacer(Modifier.width(8.dp))
            }
            MyEventActionMenu(
                event = event,
                labels = labels,
                canManageEvents = canManageEvents,
                deleteHandle = deleteHandle,
                onDuplicate = onDuplicate,
                onEdit = onEdit,
            )
        }
    }
}

/** The card's overflow: duplicate, edit and delete behind one menu button. */
@Composable
private fun MyEventActionMenu(
    event: MyEventUi,
    labels: MyEventsLabels,
    canManageEvents: Boolean,
    deleteHandle: DeleteActionHandle,
    onDuplicate: () -> Unit,
    onEdit: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier.testTag(MY_EVENTS_MENU_TAG_PREFIX + event.id),
        ) {
            MaterialSymbol(
                glyph = "more_vert",
                contentDescription = labels.moreActions,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            DropdownMenuItem(
                text = { Text(labels.duplicate) },
                leadingIcon = {
                    MaterialSymbol(glyph = "content_copy", contentDescription = null)
                },
                onClick = {
                    menuOpen = false
                    onDuplicate()
                },
                modifier = Modifier.testTag(MY_EVENTS_DUPLICATE_TAG_PREFIX + event.id),
            )
            if (canManageEvents) {
                DropdownMenuItem(
                    text = { Text(labels.edit) },
                    leadingIcon = {
                        MaterialSymbol(glyph = "edit", contentDescription = null)
                    },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                    modifier = Modifier.testTag(MY_EVENTS_EDIT_TAG_PREFIX + event.id),
                )
            }
            if (deleteHandle.available) {
                DropdownMenuItem(
                    text = { Text(labels.delete) },
                    leadingIcon = {
                        MaterialSymbol(glyph = "delete", contentDescription = null)
                    },
                    onClick = {
                        menuOpen = false
                        deleteHandle.request()
                    },
                    modifier = Modifier.testTag(MY_EVENTS_DELETE_TAG_PREFIX + event.id),
                )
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
 * Splits the user's saved events into the list's sections: the events still to
 * happen, soonest first, then the ones that have ended, most recent first. An
 * event counts as past once its end has passed — or its start, when it has no
 * end — so an ongoing multi-day event stays with the upcoming ones rather than
 * being filed away after its first day.
 *
 * [now] is a parameter so the grouping is deterministic in tests.
 */
internal fun myEventSections(events: List<MyEventUi>, now: Instant): List<MyEventsSection> {
    val (upcoming, past) = events.partition { (it.endsAt ?: it.startsAt) > now }

    return buildList {
        if (upcoming.isNotEmpty()) {
            add(MyEventsSection(upcoming = true, events = upcoming.sortedBy { it.startsAt }))
        }
        if (past.isNotEmpty()) {
            add(MyEventsSection(upcoming = false, events = past.sortedByDescending { it.startsAt }))
        }
    }
}
