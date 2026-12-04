package org.btcmap.db.table.place

/**
 * One grid cell of the map's markers: a single place, or a cluster of places in
 * the same cell.
 *
 * The map draws tens of thousands of pins at a low zoom otherwise, and the
 * GeoJSON source has to parse, tile and cluster every one of them before the
 * first pin appears. Grouping in the query keeps the row count near the number
 * of cells the viewport can show.
 */
data class MarkerCell(
    /** How many places the cell holds. */
    val count: Int,
    /** The centre of the cell. */
    val lat: Double,
    val lon: Double,
    /** The place itself when [count] is 1, null for a cluster. */
    val marker: Marker?,
)
