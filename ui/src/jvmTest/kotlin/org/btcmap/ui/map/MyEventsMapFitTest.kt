package org.btcmap.ui.map

import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.Position

/**
 * The fitted camera the my-events pane opens with: the events' pins fit inside
 * the pane's margin on both axes, with even margins around the pin bodies rather
 * than around their coordinates, and the fit never zooms past street level.
 */
class MyEventsMapFitTest {

    private fun point(id: Long, lat: Double, lon: Double) = EventsMapPoint(id, lat, lon)

    /** The pin height the fit has to leave room for, at the default margin. */
    private val pin = MARKER_PIN_HEIGHT_DP.dp

    @Test
    fun sameLatitude_fitsTheLongitudeSpan() {
        // 90 degrees of longitude is a quarter of the world: at zoom 2 a 512 dp
        // pane is 4 world tiles wide, which is exactly the span.
        val camera = eventsCamera(
            events = listOf(point(1, 0.0, 0.0), point(2, 0.0, 90.0)),
            width = 512.dp,
            height = 512.dp,
            margin = 0.dp,
            pinSize = 0.dp,
        )

        assertNotNull(camera)
        assertEquals(2.0, camera.zoom, 0.0001)
        assertEquals(45.0, camera.center.longitude, 0.0001)
        assertEquals(0.0, camera.center.latitude, 0.0001)
    }

    @Test
    fun aLargerMargin_shrinksTheFit() {
        val tight = eventsCamera(
            events = listOf(point(1, 0.0, 0.0), point(2, 0.0, 90.0)),
            width = 512.dp,
            height = 512.dp,
            margin = 0.dp,
            pinSize = 0.dp,
        )
        // Halving the available width halves the zoom: one level out.
        val roomy = eventsCamera(
            events = listOf(point(1, 0.0, 0.0), point(2, 0.0, 90.0)),
            width = 512.dp,
            height = 4096.dp,
            margin = 128.dp,
            pinSize = 0.dp,
        )

        assertNotNull(tight)
        assertNotNull(roomy)
        assertEquals(1.0, tight.zoom - roomy.zoom, 0.0001)
    }

    @Test
    fun theWiderAxisWins() {
        // A narrow pane cannot fit the longitude span at the vertical fit's
        // zoom, so the horizontal limit decides.
        val camera = eventsCamera(
            events = listOf(point(1, 0.0, 0.0), point(2, 0.0, 90.0)),
            width = 256.dp,
            height = 4096.dp,
            margin = 0.dp,
            pinSize = 0.dp,
        )

        assertNotNull(camera)
        assertEquals(1.0, camera.zoom, 0.0001)
    }

    @Test
    fun pinBodiesKeepTheSameMarginTopAndBottom() {
        // Two events on one meridian, a degree apart: the fit must place the
        // northern pin's body top and the southern pin's tip the same distance
        // from the pane's edges, even though the pins hang above their
        // coordinates.
        val north = point(1, 1.0, 10.0)
        val south = point(2, 0.0, 10.0)
        val height = 800.dp
        val margin = 40.dp

        val camera = eventsCamera(
            events = listOf(north, south),
            width = 1200.dp,
            height = height,
            margin = margin,
            pinSize = pin,
        )

        assertNotNull(camera)
        val northTip = screenY(north.lat, camera, height)
        val southTip = screenY(south.lat, camera, height)
        // A pin's tip is its coordinate and its body rises a pin height above.
        val topGap = northTip - pin.value.toDouble()
        val bottomGap = height.value - southTip

        assertEquals(margin.value.toDouble(), topGap, 0.001)
        assertEquals(margin.value.toDouble(), bottomGap, 0.001)
    }

    @Test
    fun thePinHeight_shrinksTheFit() {
        val events = listOf(point(1, 1.0, 10.0), point(2, 0.0, 10.0))
        val withoutPin = eventsCamera(events, 800.dp, 600.dp, margin = 40.dp, pinSize = 0.dp)
        val withPin = eventsCamera(events, 800.dp, 600.dp, margin = 40.dp, pinSize = pin)

        assertNotNull(withoutPin)
        assertNotNull(withPin)
        assertTrue(withPin.zoom < withoutPin.zoom)
    }

    @Test
    fun aSingleEvent_opensAtStreetLevel() {
        val camera = eventsCamera(
            events = listOf(point(1, 52.5, 13.4)),
            width = 1200.dp,
            height = 800.dp,
        )

        assertNotNull(camera)
        assertEquals(14.0, camera.zoom, 0.0001)
        assertEquals(13.4, camera.center.longitude, 0.0001)
        assertEquals(52.5, camera.center.latitude, 0.0001)
    }

    @Test
    fun aPaneWithoutRoom_hasNoCamera() {
        assertNull(
            eventsCamera(
                events = listOf(point(1, 0.0, 0.0), point(2, 0.0, 90.0)),
                width = 100.dp,
                height = 100.dp,
            ),
        )
        assertNull(eventsCamera(emptyList(), 1200.dp, 800.dp))
    }

    @Test
    fun nothingToFit_opensAtTheFallbackCamera() {
        val fallback = CameraPosition(center = Position(-20.0, 10.0), zoom = 3.0)

        // No events at all: the pane opens where the main map was left.
        assertEquals(
            fallback,
            eventsPaneCamera(emptyList(), 1200.dp, 800.dp, fallback),
        )
    }

    @Test
    fun pointsToFit_winOverTheFallbackCamera() {
        val fallback = CameraPosition(center = Position(-20.0, 10.0), zoom = 3.0)

        val camera = eventsPaneCamera(
            fitEvents = listOf(point(1, 52.5, 13.4)),
            width = 1200.dp,
            height = 800.dp,
            fallback = fallback,
        )

        assertEquals(13.4, camera.center.longitude, 0.0001)
        assertEquals(52.5, camera.center.latitude, 0.0001)
        assertEquals(14.0, camera.zoom, 0.0001)
    }

    /** The screen y, in dp, of a latitude at [camera], measured from the pane's top. */
    private fun screenY(lat: Double, camera: CameraPosition, height: androidx.compose.ui.unit.Dp): Double {
        val world = 512.0 * 2.0.pow(camera.zoom)
        val y = mercatorY(lat) * world
        val center = mercatorY(camera.center.latitude) * world
        return height.value / 2 + (y - center)
    }

    private fun mercatorY(lat: Double): Double {
        val radians = lat * PI / 180.0
        return (1.0 - ln(tan(radians) + 1.0 / cos(radians)) / PI) / 2.0
    }
}
