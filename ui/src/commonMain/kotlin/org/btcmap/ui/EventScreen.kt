package org.btcmap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.btcmap.db.table.event.Event
import org.btcmap.event.displayWebsite
import org.btcmap.ui.map.EventPreviewMap
import org.btcmap.ui.map.MarkerPalette
import org.maplibre.compose.map.MapState

/** Test tags for the event body's map, rows and controls. */
const val EVENT_MAP_TAG = "event-map"
const val EVENT_ZOOM_IN_TAG = "event-zoom-in"
const val EVENT_ZOOM_OUT_TAG = "event-zoom-out"
const val EVENT_DATE_TAG = "event-date"
const val EVENT_WEBSITE_TAG = "event-website"
const val EVENT_DESCRIPTION_TAG = "event-description"
const val EVENT_DIRECTIONS_TAG = "event-directions"
const val EVENT_CALENDAR_TAG = "event-calendar"

/** The map's height in the single-column body of a phone-width window. */
private val EVENT_MAP_HEIGHT = 240.dp

/**
 * How tall the map may get in a wider single-column body. The map is full-width
 * there, and a tablet-height hero would push the details off the screen.
 */
private val EVENT_MAP_MAX_HEIGHT = 360.dp

/**
 * The width at which the body splits into a map pane and a details pane.
 *
 * Above the 840dp "expanded" size class rather than at it: the split spends a
 * fixed inset and a text measure on the details side, and at 840 the text column
 * that is left (about 300dp) would be narrower than a comfortable measure. At
 * 1024 both panes have room.
 */
private val EVENT_WIDE_LAYOUT_WIDTH = 1024.dp

/** The details pane's width on a wide window: two fifths, within these bounds. */
private val EVENT_DETAILS_MIN_WIDTH = 360.dp
private val EVENT_DETAILS_MAX_WIDTH = 520.dp

/** The inset around the map pane and the vertical padding of the details pane. */
private val EVENT_WIDE_PANE_INSET = 24.dp

/** The details pane's horizontal padding: it is the text's own margin. */
private val EVENT_WIDE_TEXT_PADDING = 32.dp

/** The event screen's strings, so the screen stays resource-free. */
data class EventScreenLabels(
    /** Formats a same-day event's date and its start and end times. */
    val dateRange: (date: String, start: String, end: String) -> String,
    /** The content description of the map's zoom-in control. */
    val zoomIn: String,
    /** The content description of the map's zoom-out control. */
    val zoomOut: String,
    /** The content description of the event sheet's directions action. */
    val directions: String,
    /** The event sheet's edit action and the edit screen's title. */
    val edit: String,
    /** The event sheet's action that opens the event as its own screen. */
    val openFullScreen: String,
    /** The body's action that hands the event to the user's calendar. */
    val addToCalendar: String,
    /** The delete action and the confirm button's label. */
    val delete: String,
    /** The delete confirmation's title and message. */
    val deleteConfirmTitle: String,
    val deleteConfirmMessage: String,
    /** Shown in the body when the delete call fails. */
    val deleteFailed: String,
    /** The confirmation's dismiss button. */
    val cancel: String,
)

/**
 * An event's details: its own map, its dates, its website and its description.
 * The host supplies its own top bar (with the event's name, the directions action
 * and a back affordance), so the body carries no title of its own.
 *
 * The body adapts to the window it is given. On a phone it stays one column with
 * a [EVENT_MAP_HEIGHT] map. On a tablet or a narrow desktop window the column
 * keeps its [CONTENT_MAX_WIDTH] cap but the map takes [EVENT_MAP_ASPECT] of the
 * width, so it grows with the space instead of staying a strip. From
 * [EVENT_WIDE_LAYOUT_WIDTH] the body splits: the map becomes a full-height pane
 * on the left and the text a capped, scrolling pane on the right, so the map no
 * longer scrolls away and the description keeps a readable measure.
 *
 * [onDirections] and [onAddToCalendar] draw the labelled actions under the date:
 * directions, the first thing a visitor does, and the calendar hand-off. The
 * sheet leaves both null because its header already carries directions and its
 * body has no room. [onOpenUrl] opens the event's website and the links in its
 * description; null leaves both as plain text.
 *
 * The description is selectable, since it is the text a visitor copies.
 *
 * [map] renders the event's map; the host supplies it so a test can render the
 * screen without a GPU.
 *
 * The body is a [ContentColumn], so a wide desktop or tablet window caps and
 * centres it rather than stretching the map and rows edge to edge.
 */
@Composable
fun EventScreen(
    event: Event,
    geoJson: String,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    iconFont: FontFamily?,
    usingOpenFreeMap: Boolean,
    labels: EventScreenLabels,
    /** Opens a link from the website row or the description; null shows text. */
    onOpenUrl: ((String) -> Unit)? = null,
    /** The labelled directions action under the date; null draws none. */
    onDirections: (() -> Unit)? = null,
    /** The labelled calendar action next to it; null draws none. */
    onAddToCalendar: (() -> Unit)? = null,
    /**
     * A flat horizontal inset for the body, or null for the standalone screen's
     * own layout. The map's event sheet sets it so the body lines up with its
     * header, and in return gets the sheet's single-column body: no headline (the
     * sheet's header carries the name), no directions action and no wide split.
     */
    contentPadding: Dp? = null,
    /**
     * Whether the body draws its own preview map. The map's event sheet says no
     * because the map is already behind it; the standalone screen says yes.
     */
    showMap: Boolean = true,
    modifier: Modifier = Modifier,
    map: @Composable (modifier: Modifier, onState: (MapState) -> Unit) -> Unit =
        { mapModifier, onState ->
            EventPreviewMap(
                lat = event.lat,
                lon = event.lon,
                geoJson = geoJson,
                styleUrl = styleUrl,
                styleJson = styleJson,
                palette = palette,
                usingOpenFreeMap = usingOpenFreeMap,
                iconFont = iconFont,
                onState = onState,
                modifier = mapModifier,
            )
        },
) {
    var mapState by remember { mutableStateOf<MapState?>(null) }

    // The map with its zoom controls. The map is square and flush with the bar:
    // it is the body's media, not a floating card, so the controls simply sit on
    // it.
    val mapBlock: @Composable (Modifier) -> Unit = { mapModifier ->
        Box(modifier = mapModifier) {
            map(
                Modifier
                    .fillMaxSize()
                    .testTag(EVENT_MAP_TAG),
                { mapState = it },
            )
            // The zoom controls sit on a tonal container so they stay legible
            // over the map imagery, the way the main map's controls do.
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) {
                FilledTonalIconButton(
                    onClick = { mapState?.zoomBy(1.0) },
                    modifier = Modifier.testTag(EVENT_ZOOM_IN_TAG),
                ) {
                    MaterialSymbol(glyph = "add", contentDescription = labels.zoomIn)
                }
                FilledTonalIconButton(
                    onClick = { mapState?.zoomBy(-1.0) },
                    modifier = Modifier.testTag(EVENT_ZOOM_OUT_TAG),
                ) {
                    MaterialSymbol(glyph = "remove", contentDescription = labels.zoomOut)
                }
            }
        }
    }

    if (contentPadding != null) {
        // The sheet's body: a flat inset that lines up with its header. The host
        // caps the sheet's own width, so the text here keeps its measure.
        Column(
            modifier = modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = contentPadding),
        ) {
            EventDetails(
                event = event,
                labels = labels,
                onOpenUrl = onOpenUrl,
                onDirections = null,
                onAddToCalendar = null,
                showHeadline = false,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (showMap && maxWidth >= EVENT_WIDE_LAYOUT_WIDTH) {
            EventWideBody(
                event = event,
                labels = labels,
                onOpenUrl = onOpenUrl,
                onDirections = onDirections,
                onAddToCalendar = onAddToCalendar,
                detailsWidth = (maxWidth * 0.4f)
                    .coerceIn(EVENT_DETAILS_MIN_WIDTH, EVENT_DETAILS_MAX_WIDTH),
                mapBlock = mapBlock,
            )
        } else {
            // One column: the map is the body's media, flush under the app bar
            // and edge to edge, as on the wide body; the details below keep the
            // screen's margins and readable measure.
            val compact = maxWidth < CONTENT_MAX_WIDTH
            val mapHeight = if (compact) {
                EVENT_MAP_HEIGHT
            } else {
                (maxWidth / 2).coerceAtMost(EVENT_MAP_MAX_HEIGHT)
            }
            val horizontal = if (compact) 16.dp else 24.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (showMap) {
                    mapBlock(Modifier.fillMaxWidth().height(mapHeight))
                }
                Column(
                    modifier = Modifier
                        .widthIn(max = CONTENT_MAX_WIDTH)
                        .fillMaxWidth()
                        .padding(horizontal = horizontal),
                ) {
                    EventDetails(
                        event = event,
                        labels = labels,
                        onOpenUrl = onOpenUrl,
                        onDirections = onDirections,
                        onAddToCalendar = onAddToCalendar,
                        showHeadline = true,
                        modifier = if (showMap) Modifier.padding(top = 16.dp) else Modifier,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

/**
 * The wide body: the map as a full-height pane beside the text. The panes sit
 * on one screen rather than over each other, so the map stays in view while the
 * details scroll.
 */
@Composable
private fun EventWideBody(
    event: Event,
    labels: EventScreenLabels,
    onOpenUrl: ((String) -> Unit)?,
    onDirections: (() -> Unit)?,
    onAddToCalendar: (() -> Unit)?,
    detailsWidth: Dp,
    mapBlock: @Composable (Modifier) -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        // The map is the screen's media: flush with the top bar and the window's
        // left edge, with only a margin at the bottom. It has no right gutter:
        // the text pane's own start padding is the gutter, so the text sits the
        // same distance from the map as it does from the window's right edge.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(bottom = EVENT_WIDE_PANE_INSET),
        ) {
            mapBlock(Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier.width(detailsWidth).fillMaxHeight(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = EVENT_DETAILS_MAX_WIDTH)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = EVENT_WIDE_TEXT_PADDING,
                        end = EVENT_WIDE_TEXT_PADDING,
                        // The text starts where the phone body starts it, just
                        // under the bar; the map above it is flush.
                        top = 16.dp,
                        bottom = EVENT_WIDE_PANE_INSET,
                    ),
            ) {
                EventDetails(
                    event = event,
                    labels = labels,
                    onOpenUrl = onOpenUrl,
                    onDirections = onDirections,
                    onAddToCalendar = onAddToCalendar,
                    showHeadline = true,
                )
                Spacer(modifier = Modifier.height(EVENT_WIDE_PANE_INSET))
            }
        }
    }
}

/**
 * The event's text: an optional headline, the dates, the primary action, the
 * website and the description. The sheet passes [showHeadline] = false because
 * its header already shows the name, and a null [onDirections] because its
 * header carries that action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventDetails(
    event: Event,
    labels: EventScreenLabels,
    onOpenUrl: ((String) -> Unit)?,
    onDirections: (() -> Unit)?,
    onAddToCalendar: (() -> Unit)?,
    showHeadline: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (showHeadline) {
            Text(
                text = event.name,
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        // A multi-day event spans two lines; everything else fits on one.
        val time = eventTimeText(event.startsAt, event.endsAt, labels.dateRange)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 16.dp)
                .testTag(EVENT_DATE_TAG),
        ) {
            MaterialSymbol(
                glyph = "schedule",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
            Column(modifier = Modifier.padding(start = 16.dp)) {
                Text(text = time.start, style = MaterialTheme.typography.bodyLarge)
                time.end?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        // The website sits directly under the dates, so the two pieces of event
        // information read together, and the actions follow as one row.
        event.displayWebsite?.let { url ->
            WebsiteRow(
                text = url.toString(),
                onClick = onOpenUrl?.let { open -> { open(url.toString()) } },
                modifier = Modifier
                    .padding(top = 16.dp)
                    .testTag(EVENT_WEBSITE_TAG),
            )
        }

        if (onDirections != null || onAddToCalendar != null) {
            // A flow row, so the two labels wrap onto a second line on a narrow
            // phone or in a wordy locale instead of clipping.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 16.dp),
            ) {
                if (onDirections != null) {
                    FilledTonalButton(
                        onClick = onDirections,
                        modifier = Modifier.testTag(EVENT_DIRECTIONS_TAG),
                    ) {
                        MaterialSymbol(glyph = "directions", contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(labels.directions)
                    }
                }
                if (onAddToCalendar != null) {
                    OutlinedButton(
                        onClick = onAddToCalendar,
                        modifier = Modifier.testTag(EVENT_CALENDAR_TAG),
                    ) {
                        MaterialSymbol(glyph = "calendar_month", contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(labels.addToCalendar)
                    }
                }
            }
        }

        // The free-form description sits last, below the link: the website is
        // what a visitor acts on, while the description can be several lines.
        // Its inline markdown links are drawn as their labels, so a description
        // that says `[Taste Bar](https://…)` reads as a link instead of syntax.
        // It is selectable, since it is the text a visitor copies.
        event.description?.takeIf { it.isNotBlank() }?.let { description ->
            SelectionContainer {
                Text(
                    text = descriptionWithLinks(description, onOpenUrl),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .testTag(EVENT_DESCRIPTION_TAG),
                )
            }
        }
    }
}

/**
 * The event's website: an earth glyph and, when [onClick] is set, a tappable
 * link in the secondary colour, matching the area screen's website row.
 */
@Composable
private fun WebsiteRow(
    text: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        ),
    ) {
        MaterialSymbol(
            glyph = "public",
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (onClick != null) {
                MaterialTheme.colorScheme.secondary
            } else {
                LocalContentColor.current
            },
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

private fun MapState.zoomBy(delta: Double) {
    val camera = cameraPosition
    setCameraPosition(camera.copy(zoom = camera.zoom + delta))
}
