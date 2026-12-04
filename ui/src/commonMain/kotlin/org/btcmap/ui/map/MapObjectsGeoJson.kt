package org.btcmap.ui.map

import kotlin.time.Clock
import kotlin.time.Instant
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.MarkerCell
import org.btcmap.map.MAP_OBJECT_KIND_EVENT
import org.btcmap.map.MAP_OBJECT_KIND_EXCHANGE
import org.btcmap.map.MAP_OBJECT_KIND_MERCHANT
import org.btcmap.map.MAP_OBJECT_KIND_NOTE
import org.btcmap.map.appendClusterFeature
import org.btcmap.map.appendEventFeature
import org.btcmap.map.appendMarkerFeature
import org.btcmap.map.appendNoteFeature
import org.btcmap.map.cellKey

/**
 * Every visible map object as one GeoJSON collection.
 *
 * All kinds share a single grid: a cell holding one object becomes that
 * object's own feature, and a cell holding several becomes one cluster carrying
 * the total count. Aggregating each kind separately lets a merchant cluster and
 * a note cluster land on the same square as two overlapping bubbles, and a
 * single pin of one kind blends into the cluster of another.
 *
 * [cellDegrees] 0 disables the grouping: every object is written on its own.
 */
fun mapObjectsGeoJson(
    cellDegrees: Double,
    visibleKinds: Set<MarkerKind>,
    merchantCells: Iterable<MarkerCell>,
    exchangeCells: Iterable<MarkerCell>,
    events: Iterable<Event>,
    notes: Iterable<Note>,
    now: Instant = Clock.System.now(),
): String {
    val sb = StringBuilder(1024)
    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    var first = true

    fun separate(block: StringBuilder.() -> Unit) {
        if (!first) sb.append(',')
        first = false
        sb.block()
    }

    if (cellDegrees <= 0.0) {
        if (MarkerKind.Merchants in visibleKinds) {
            for (cell in merchantCells) {
                val marker = cell.marker ?: continue
                separate { appendMarkerFeature(marker, MAP_OBJECT_KIND_MERCHANT, now) }
            }
        }
        if (MarkerKind.Exchanges in visibleKinds) {
            for (cell in exchangeCells) {
                val marker = cell.marker ?: continue
                separate { appendMarkerFeature(marker, MAP_OBJECT_KIND_EXCHANGE, now) }
            }
        }
        if (MarkerKind.Events in visibleKinds) {
            for (event in events) separate { appendEventFeature(event) }
        }
        if (MarkerKind.Notes in visibleKinds) {
            for (note in notes) separate { appendNoteFeature(note) }
        }
    } else {
        val cells = LinkedHashMap<Long, Cell>()

        if (MarkerKind.Merchants in visibleKinds) {
            for (cell in merchantCells) {
                cells.add(
                    lat = cell.lat,
                    lon = cell.lon,
                    count = cell.count,
                    kind = MAP_OBJECT_KIND_MERCHANT,
                    cellDegrees = cellDegrees,
                    single = cell.marker?.let { marker ->
                        { target: StringBuilder ->
                            target.appendMarkerFeature(marker, MAP_OBJECT_KIND_MERCHANT, now)
                        }
                    },
                )
            }
        }
        if (MarkerKind.Exchanges in visibleKinds) {
            for (cell in exchangeCells) {
                cells.add(
                    lat = cell.lat,
                    lon = cell.lon,
                    count = cell.count,
                    kind = MAP_OBJECT_KIND_EXCHANGE,
                    cellDegrees = cellDegrees,
                    single = cell.marker?.let { marker ->
                        { target: StringBuilder ->
                            target.appendMarkerFeature(marker, MAP_OBJECT_KIND_EXCHANGE, now)
                        }
                    },
                )
            }
        }
        if (MarkerKind.Events in visibleKinds) {
            for (event in events) {
                cells.add(
                    lat = event.lat,
                    lon = event.lon,
                    count = 1,
                    kind = MAP_OBJECT_KIND_EVENT,
                    cellDegrees = cellDegrees,
                    single = { target -> target.appendEventFeature(event) },
                )
            }
        }
        if (MarkerKind.Notes in visibleKinds) {
            for (note in notes) {
                cells.add(
                    lat = note.lat,
                    lon = note.lon,
                    count = 1,
                    kind = MAP_OBJECT_KIND_NOTE,
                    cellDegrees = cellDegrees,
                    single = { target -> target.appendNoteFeature(note) },
                )
            }
        }

        for (cell in cells.values) {
            val single = cell.single
            if (cell.count == 1 && single != null) {
                separate { single(sb) }
            } else {
                separate {
                    appendClusterFeature(
                        lat = cell.latSum / cell.count,
                        lon = cell.lonSum / cell.count,
                        count = cell.count,
                        kind = cell.firstKind,
                    )
                }
            }
        }
    }

    sb.append("]}")
    return sb.toString()
}

/** One grid cell while the kinds are being merged. */
private class Cell {
    var count = 0
    var latSum = 0.0
    var lonSum = 0.0
    var firstKind: String = ""

    /**
     * How to write the cell's object, while the cell holds exactly one. Null as
     * soon as a second object joins, since the cell becomes a cluster.
     */
    var single: ((StringBuilder) -> Unit)? = null
}

private fun MutableMap<Long, Cell>.add(
    lat: Double,
    lon: Double,
    count: Int,
    kind: String,
    cellDegrees: Double,
    single: ((StringBuilder) -> Unit)?,
) {
    val key = cellKey(lat, lon, cellDegrees)
    val existing = this[key]
    if (existing == null) {
        this[key] = Cell().apply {
            this.count = count
            latSum = lat * count
            lonSum = lon * count
            firstKind = kind
            this.single = if (count == 1) single else null
        }
        return
    }

    existing.count += count
    existing.latSum += lat * count
    existing.lonSum += lon * count
    if (existing.count != 1) existing.single = null
}
