package org.btcmap.ui.map

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.btcmap.map.MAP_OBJECT_KIND_EVENT
import org.btcmap.ui.LocalIconFont
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.expressions.dsl.Feature
import org.maplibre.compose.expressions.dsl.all
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.convertToString
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/** One event plotted on [MyEventsMap]: the id a selection reports, and where its pin goes. */
data class EventsMapPoint(
    val id: Long,
    val lat: Double,
    val lon: Double,
)

/** The halo that marks the selected event. */
private const val EVENTS_SELECTION_HALO_LAYER_ID = "my_events_selection_halo"

/** The selected pin's halo radius: a soft disc around the pin's tip. */
private val SELECTION_HALO_RADIUS = 18.dp

/** How far the map zooms in on a single event, or on the selected card's event. */
private const val SELECTED_EVENT_ZOOM = 14.0

/** The closest the fit zooms out to, so a wide spread still keeps the map usable. */
private const val MIN_ZOOM = 0.0

/** MapLibre's world width at zoom 0, in pixels per map tile. */
private const val WORLD_TILE_SIZE = 512.0

/**
 * The clear space the fit keeps from the pane's edges. It is measured from the
 * pins themselves, not from their coordinates: a pin's tip sits on its
 * coordinate and its body rises and spreads around it, so the fit pads the
 * coordinates by the pin's size before fitting them.
 */
private val EVENTS_FIT_MARGIN = 40.dp

/**
 * The wide my-events layout's map pane: the user's upcoming events as the app's
 * own event pins on one interactive map, with the card-side selection
 * highlighted and reported through [onSelect].
 *
 * The pane opens already fitted to [fitEvents] rather than at a world view that
 * animates to them: a world view has to load the whole planet's tiles first,
 * including the CJK glyph ranges the app does not bundle, so the map would show
 * a bare basemap and half-loaded tiles for seconds before settling. Fitting up
 * front also keeps the pins off the pane's edges, with a margin that accounts
 * for the pin bodies. [events] are the pins to plot — the upcoming events, or
 * only the event the user picked — and [fitEvents] defaults to them; a host can
 * pass past events there to frame the pane when nothing is upcoming without
 * plotting their pins. With nothing to frame, the pane opens at
 * [fallbackCamera], the main map's last viewport. Selection flies the camera to
 * the chosen pin, and a click on the map itself reports [onDeselect] and lets
 * the host restore the opening view. The fit follows the pane through resizes
 * until the user pans, zooms or selects an event.
 *
 * MapLibre's logo and the expanding attribution pill are dropped, like the
 * app's other in-app maps, so the pane reads as part of the screen. The host
 * supplies the points, the style and the palette, so a test can render the list
 * without a GPU.
 */
@Composable
fun MyEventsMap(
    events: List<EventsMapPoint>,
    selectedId: Long?,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Runs when the map itself is clicked, so the host can drop the selection. */
    onDeselect: () -> Unit = {},
    /** The points the camera frames; defaults to the plotted [events]. */
    fitEvents: List<EventsMapPoint> = events,
    /** Where the pane opens when there is nothing to fit. */
    fallbackCamera: CameraPosition = CameraPosition(
        center = Position(0.0, 0.0),
        zoom = SELECTED_EVENT_ZOOM,
    ),
) {
    val geoJson = remember(events) { eventsGeoJson(events) }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val iconFont = LocalIconFont.current
    val factory = remember(textMeasurer, iconFont, density, palette) {
        MarkerBitmapFactory(
            textMeasurer = textMeasurer,
            iconFont = iconFont,
            density = density,
            palette = palette,
        )
    }

    BoxWithConstraints(modifier = modifier) {
        // The pane's own size, known at composition, so the first camera is
        // already the fitted one and the map requests only the tiles it will
        // draw instead of the world's.
        val initialCamera = remember(events, fitEvents, maxWidth, maxHeight, fallbackCamera) {
            eventsPaneCamera(fitEvents, maxWidth, maxHeight, fallbackCamera)
        }

        val state = rememberMapState(
            baseStyle = if (styleJson != null) BaseStyle.Json(styleJson) else BaseStyle.Uri(styleUrl),
            initialCameraPosition = initialCamera,
        ) {
            val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson))

            // The halo sits under the marker layers, so the selected pin still
            // keeps its own shape and the halo reads as a highlight around it.
            CircleLayer(
                id = EVENTS_SELECTION_HALO_LAYER_ID,
                source = source,
                filter = all(
                    Feature.get("kind").convertToString().eq(const(MAP_OBJECT_KIND_EVENT)),
                    Feature.get("id").convertToString().eq(const(selectedId?.toString().orEmpty())),
                ),
                visible = selectedId != null,
                color = const(palette.markerBackground),
                opacity = const(0.3f),
                radius = const(SELECTION_HALO_RADIUS),
            )

            EventMarkerLayers(
                source = source,
                onMarkerClick = { features ->
                    val id = features.firstOrNull()?.properties?.get("id")?.jsonPrimitive?.longOrNull
                    if (id == null) {
                        ClickResult.Pass
                    } else {
                        onSelect(id)
                        ClickResult.Consume
                    }
                },
            )
        }

        // The style asks for a marker image by name the first time a layer
        // needs it, so no layer has to be declared again when a new icon appears.
        rememberMarkerImages(state, factory)

        // Refit when the pane resizes, following the engine's viewport (the size
        // the map actually draws at) rather than the composition's constraints,
        // and move without animating: an animated fit would request the tiles of
        // every zoom it passes. Refitting stops once the user takes the camera
        // over, so resizing a window no longer undoes a pan or zoom.
        var cameraTakenOver by remember { mutableStateOf(false) }
        // Whether the current camera is looking at a selected event, so dropping
        // the selection can tell that the opening fit has to be restored.
        var hadSelection by remember { mutableStateOf(false) }

        // A click that no pin consumed is a click on the map itself: it drops
        // the selection, and the effect below puts the opening view back.
        val currentOnDeselect by rememberUpdatedState(onDeselect)
        val interactions = remember {
            MapInteractions {
                callbacks {
                    click {
                        onUnhandled {
                            currentOnDeselect()
                            ClickResult.Consume
                        }
                    }
                }
            }
        }

        LaunchedEffect(state) {
            state.events.collect { event ->
                if (event is MapEvent.CameraMoveEnded &&
                    state.cameraMoveReason == CameraMoveReason.Gesture
                ) {
                    cameraTakenOver = true
                }
            }
        }

        LaunchedEffect(state, geoJson, fitEvents, cameraTakenOver) {
            if (cameraTakenOver) return@LaunchedEffect
            snapshotFlow { state.viewport?.size }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { size ->
                    eventsCamera(fitEvents, size.width, size.height)
                        ?.let(state::setCameraPosition)
                }
        }

        // Fly to the selected event, which is the only one the host plots while
        // a selection is up. The zoom never goes below the focus zoom, so
        // selecting from a fitted view lands close, but selecting a pin the user
        // has already zoomed past leaves the camera where it is. Selecting is
        // itself taking the camera over, so later resizes leave it alone.
        //
        // Dropping the selection hands the camera back to the fit effect, which
        // restores the view the pane opened with — the same state as opening the
        // screen anew, without animating through every zoom level between.
        LaunchedEffect(state, selectedId, events) {
            if (selectedId != null) {
                val selected = events.firstOrNull { it.id == selectedId }
                    ?: return@LaunchedEffect
                hadSelection = true
                cameraTakenOver = true
                state.animateCamera(
                    CameraUpdate(
                        center = Position(selected.lon, selected.lat),
                        zoom = state.cameraPosition.zoom.coerceAtLeast(SELECTED_EVENT_ZOOM),
                    ),
                )
            } else if (hadSelection) {
                hadSelection = false
                cameraTakenOver = false
            }
        }

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = state,
            interactions = interactions,
            uiOptions = platformMapUiOptions(),
            // The logo and the attribution pill would sit over the pane's pins;
            // the app draws its own attribution elsewhere.
            overlay = {},
        )
    }
}

/**
 * The camera that fits [events] in a [width] × [height] pane, keeping
 * [EVENTS_FIT_MARGIN] clear around the pins themselves, or null when the events
 * or the pane leave no room to fit.
 *
 * The fit works on the pins, not on their coordinates: a pin's tip sits on its
 * coordinate and its body rises a pin height above it, so a fit that centres the
 * coordinates leaves the topmost pin against the pane's top edge and a pin
 * height of empty space under the bottommost one. Padding the coordinates
 * asymmetrically does not fix that — padding only limits the zoom, it does not
 * move the centre — so the bounds are instead grown by the pin's size and the
 * camera is centred on those grown bounds. Both margins then come out even.
 *
 * MapLibre zooms with 512 dp tiles, so a span of [span] world units plus a pin
 * of [pinSize] dp needs `log2((available - pinSize) / (span * 512))` zoom; the
 * tighter of the two axes wins. The zoom is capped at [SELECTED_EVENT_ZOOM] so a
 * tight cluster does not open at street level.
 */
internal fun eventsCamera(
    events: List<EventsMapPoint>,
    width: Dp,
    height: Dp,
    margin: Dp = EVENTS_FIT_MARGIN,
    pinSize: Dp = MARKER_PIN_HEIGHT_DP.dp,
): CameraPosition? {
    if (events.isEmpty()) return null

    val pin = pinSize.value.toDouble()
    val availableWidth = (width - margin - margin).value.toDouble() - pin
    val availableHeight = (height - margin - margin).value.toDouble() - pin
    if (availableWidth <= 1.0 || availableHeight <= 1.0) return null

    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    for (event in events) {
        val x = mercatorX(event.lon)
        val y = mercatorY(event.lat)
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }
    val spanX = maxX - minX
    val spanY = maxY - minY

    if (spanX <= 0.0 && spanY <= 0.0) {
        return CameraPosition(
            center = Position(
                (minX + maxX) / 2 * 360.0 - 180.0,
                atan(sinh(PI * (1.0 - (minY + maxY)))) * 180.0 / PI,
            ),
            zoom = SELECTED_EVENT_ZOOM,
        )
    }

    // A zero span on one axis means every event shares that coordinate, so
    // that axis imposes no limit.
    val zoomX = if (spanX > 0.0) {
        log2(availableWidth / (spanX * WORLD_TILE_SIZE))
    } else {
        Double.MAX_VALUE
    }
    val zoomY = if (spanY > 0.0) {
        log2(availableHeight / (spanY * WORLD_TILE_SIZE))
    } else {
        Double.MAX_VALUE
    }
    val zoom = minOf(zoomX, zoomY).coerceIn(MIN_ZOOM, SELECTED_EVENT_ZOOM)

    // The pins' bodies rise above their coordinates, so the bounds grow
    // northwards by a pin height; the centre follows to keep the pins even.
    val pinFraction = pin / (WORLD_TILE_SIZE * 2.0.pow(zoom))
    val centerY = (minY + maxY) / 2 - pinFraction / 2

    return CameraPosition(
        center = Position(
            (minX + maxX) / 2 * 360.0 - 180.0,
            atan(sinh(PI * (1.0 - 2 * centerY))) * 180.0 / PI,
        ),
        zoom = zoom,
    )
}

/**
 * The pane's opening camera: the fit of [fitEvents], or [fallback] when there is
 * nothing to frame (no points, or a pane too small to fit them). The host passes
 * the past events as [fitEvents] when none are upcoming, so the pane still shows
 * their part of the world — without plotting their pins — and falls back to the
 * main map's saved viewport only when the user has no events at all.
 */
internal fun eventsPaneCamera(
    fitEvents: List<EventsMapPoint>,
    width: Dp,
    height: Dp,
    fallback: CameraPosition,
    margin: Dp = EVENTS_FIT_MARGIN,
    pinSize: Dp = MARKER_PIN_HEIGHT_DP.dp,
): CameraPosition = eventsCamera(fitEvents, width, height, margin, pinSize) ?: fallback

/** A longitude as a fraction of the world's width, the way MapLibre's projection measures it. */
private fun mercatorX(lon: Double): Double = (lon + 180.0) / 360.0

/** A latitude as a fraction of the world's height, on the Web Mercator cylinder. */
private fun mercatorY(lat: Double): Double {
    // Web Mercator is undefined at the poles; MapLibre clamps the same way.
    val radians = lat.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE) * PI / 180.0
    return (1.0 - ln(tan(radians) + 1.0 / cos(radians)) / PI) / 2.0
}

/** The latitude Web Mercator cuts off at, so the projection stays finite. */
private const val MAX_MERCATOR_LATITUDE = 85.05112878

/**
 * The events as a GeoJSON collection: one unclustered feature per event, with
 * the `kind` and `id` the map's event marker layers and the selection halo read.
 */
private fun eventsGeoJson(events: List<EventsMapPoint>): String {
    val sb = StringBuilder(events.size * 96 + 64)
    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    events.forEachIndexed { index, event ->
        if (index > 0) sb.append(',')
        sb.append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
        sb.append(event.lon)
        sb.append(',')
        sb.append(event.lat)
        sb.append("]},\"properties\":{\"id\":")
        sb.append(event.id)
        // The kind is a compile-time constant of plain word characters, so it
        // needs no escaping.
        sb.append(",\"kind\":\"")
        sb.append(MAP_OBJECT_KIND_EVENT)
        sb.append("\"}}")
    }
    sb.append("]}")
    return sb.toString()
}
