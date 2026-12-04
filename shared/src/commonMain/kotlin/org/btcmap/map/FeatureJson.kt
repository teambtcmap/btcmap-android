package org.btcmap.map

import kotlin.time.Clock
import kotlin.time.Instant
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.Marker

/**
 * The single-feature writers the map sources are assembled from, shared by the
 * per-kind GeoJSON builders and by the caller that merges every kind into one
 * collection. Written by hand because the map parses these strings directly and
 * a session's worth of them is built on every camera rest.
 */

/** Appends one place/pin feature carrying its glyph, badge and sort order. */
fun StringBuilder.appendMarkerFeature(
    marker: Marker,
    kind: String,
    now: Instant = Clock.System.now(),
) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(marker.lon)
    append(',')
    append(marker.lat)
    append("]},\"properties\":{\"id\":")
    append(marker.id)
    append(",\"kind\":")
    appendJsonString(kind)
    append(",\"count\":1,\"iconId\":")
    appendJsonString(marker.icon)
    append(",\"comments\":")
    append(marker.comments)
    append(",\"boosted\":")
    append(marker.isBoosted(now))
    append(",\"outdated\":")
    append(marker.isOutdated(now))
    append(",\"sortKey\":")
    append(-marker.lat)
    append("}}")
}

/** Appends one event feature. */
fun StringBuilder.appendEventFeature(event: Event) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(event.lon)
    append(',')
    append(event.lat)
    append("]},\"properties\":{\"id\":")
    append(event.id)
    append(",\"kind\":")
    appendJsonString(MAP_OBJECT_KIND_EVENT)
    append("}}")
}

/** Appends one note feature carrying the icon its pin draws. */
fun StringBuilder.appendNoteFeature(note: Note) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(note.lon)
    append(',')
    append(note.lat)
    append("]},\"properties\":{\"id\":")
    append(note.id)
    append(",\"kind\":")
    appendJsonString(MAP_OBJECT_KIND_NOTE)
    append(",\"icon\":")
    appendJsonString(note.icon)
    append("}}")
}

/**
 * Appends one already-aggregated cell: the map draws it as a cluster through
 * the same `point_count` property it uses for its own, so the layers need no
 * change.
 */
fun StringBuilder.appendClusterFeature(lat: Double, lon: Double, count: Int, kind: String) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(lon)
    append(',')
    append(lat)
    append("]},\"properties\":{\"cluster\":true,\"point_count\":")
    append(count)
    append(",\"kind\":")
    appendJsonString(kind)
    append("}}")
}

/**
 * The grid cell [latitude]/[longitude] falls into, as one long key. Truncating
 * towards zero matches the `CAST(... AS INTEGER)` the database groups by, so a
 * cell computed here and one aggregated in SQL line up.
 */
fun cellKey(latitude: Double, longitude: Double, cellDegrees: Double): Long {
    val y = (latitude / cellDegrees).toInt().toLong()
    val x = (longitude / cellDegrees).toInt().toLong()
    return (y shl 32) xor (x and 0xffffffffL)
}
