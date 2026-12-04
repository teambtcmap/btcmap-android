package org.btcmap.db.table.place

import androidx.sqlite.SQLiteConnection
import org.btcmap.db.bindHttpUrlOrNull
import org.btcmap.db.bindJsonObjectOrNull
import org.btcmap.db.bindLongOrNull
import org.btcmap.db.bindTextOrNull
import org.btcmap.db.bindInstant
import org.btcmap.db.bindInstantOrNull
import org.btcmap.db.escapeLikePattern
import org.btcmap.db.getInstantOrNull
import org.btcmap.db.getLongOrNull
import org.btcmap.db.getTextOrNull
import kotlin.time.Instant

/**
 * Caps the number of bound variables per statement. Android 10 (minSdk 29)
 * ships SQLite with a limit of 999, and [PlaceQueries.selectByOsmIds] binds one
 * per id, so it splits large inputs into chunks below that.
 */
private const val MAX_QUERY_VARIABLES = 900

/** The columns [PlaceQueries.insert] writes, in binding order. */
private val INSERT_COLUMNS = listOf(
    ID, UPDATED_AT, LAT, LON, ICON, NAME, LOCALIZED_NAME, VERIFIED_AT, ADDRESS,
    OPENING_HOURS, PHONE, WEBSITE, EMAIL, TWITTER, FACEBOOK, INSTAGRAM, LINE,
    REQUIRED_APP_URL, BOOSTED_UNTIL, COMMENTS, TELEGRAM, OSM_ID, DELETED_AT,
)

/**
 * How many rows go into one INSERT: SQLite takes 999 variables by default, and
 * the statement binds one per column per row.
 */
private const val INSERT_ROWS_PER_STATEMENT = MAX_QUERY_VARIABLES / 23

/** `(?1, ?2, …), (?24, …)` for [count] rows of [INSERT_COLUMNS]. */
private fun placeholders(count: Int): String = buildString {
    for (row in 0 until count) {
        if (row > 0) append(',')
        append('(')
        for (column in 1..INSERT_COLUMNS.size) {
            if (column > 1) append(',')
            append('?').append(row * INSERT_COLUMNS.size + column)
        }
        append(')')
    }
}

class PlaceQueries(private val conn: SQLiteConnection) {
    suspend fun insert(rows: List<Place>) {
        if (rows.isEmpty()) return

        // A row per step means a message per row to the SQLite worker, and the
        // whole chunk queues in front of whatever the map is asking for: on the
        // browser a sync chunk could hold a viewport query for half a minute.
        // Several rows per statement keep the queue short.
        rows.chunked(INSERT_ROWS_PER_STATEMENT).forEach { chunk ->
            conn.prepare(
                """
                INSERT OR REPLACE INTO $TABLE (${INSERT_COLUMNS.joinToString()})
                VALUES ${placeholders(chunk.size)};
                """
            ).use { stmt ->
                chunk.forEachIndexed { index, row ->
                    val offset = index * INSERT_COLUMNS.size
                    stmt.bindLong(offset + 1, row.id)
                    stmt.bindInstant(offset + 2, row.updatedAt)
                    stmt.bindDouble(offset + 3, row.lat)
                    stmt.bindDouble(offset + 4, row.lon)
                    stmt.bindText(offset + 5, row.icon)
                    stmt.bindTextOrNull(offset + 6, row.name)
                    stmt.bindJsonObjectOrNull(offset + 7, row.localizedName)
                    stmt.bindInstantOrNull(offset + 8, row.verifiedAt)
                    stmt.bindTextOrNull(offset + 9, row.address)
                    stmt.bindTextOrNull(offset + 10, row.openingHours)
                    stmt.bindTextOrNull(offset + 11, row.phone)
                    stmt.bindHttpUrlOrNull(offset + 12, row.website)
                    stmt.bindTextOrNull(offset + 13, row.email)
                    stmt.bindHttpUrlOrNull(offset + 14, row.twitter)
                    stmt.bindHttpUrlOrNull(offset + 15, row.facebook)
                    stmt.bindHttpUrlOrNull(offset + 16, row.instagram)
                    stmt.bindHttpUrlOrNull(offset + 17, row.line)
                    stmt.bindHttpUrlOrNull(offset + 18, row.requiredAppUrl)
                    stmt.bindInstantOrNull(offset + 19, row.boostedUntil)
                    stmt.bindLongOrNull(offset + 20, row.comments)
                    stmt.bindHttpUrlOrNull(offset + 21, row.telegram)
                    stmt.bindTextOrNull(offset + 22, row.osmId)
                    stmt.bindInstantOrNull(offset + 23, row.deletedAt)
                }
                stmt.step()
            }
        }
    }

    suspend fun selectById(id: Long): Place? {
        conn.prepare(
            """
                SELECT ${FullProjection.COLUMNS}
                FROM $TABLE
                WHERE $ID = ?1 AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindLong(1, id)
            if (it.step()) {
                return FullProjection.fromStatement(it)
            }
            return null
        }
    }

    /**
     * Selects a place by id whether or not it is a tombstone. Most reads hide
     * deleted places; a caller that already knows the row may be deleted, such
     * as resolving the OSM link for a delete entry in the activity feed, needs
     * the tombstone's last-known data.
     */
    suspend fun selectByIdIncludingDeleted(id: Long): Place? {
        conn.prepare(
            """
                SELECT ${FullProjection.COLUMNS}
                FROM $TABLE
                WHERE $ID = ?1;
            """
        ).use {
            it.bindLong(1, id)
            if (it.step()) {
                return FullProjection.fromStatement(it)
            }
            return null
        }
    }

    suspend fun selectByOsmId(osmId: String): Place? {
        conn.prepare(
            """
                SELECT ${FullProjection.COLUMNS}
                FROM $TABLE
                WHERE $OSM_ID = ?1 AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindText(1, osmId)
            if (it.step()) {
                return FullProjection.fromStatement(it)
            }
            return null
        }
    }

    /**
     * Places matching any of the given OSM ids, keyed by their OSM id. Ids with
     * no matching place are simply absent from the result.
     *
     * A single query, so a caller resolving the places behind a list of issues
     * does not run one query per row. The ids are chunked so a very long list
     * does not exceed SQLite's bound-variable limit, and the chunks' results are
     * merged.
     */
    suspend fun selectByOsmIds(osmIds: Collection<String>): Map<String, Place> {
        val ids = osmIds.toSet()
        if (ids.isEmpty()) return emptyMap()

        val places = mutableMapOf<String, Place>()
        for (chunk in ids.chunked(MAX_QUERY_VARIABLES)) {
            val placeholders = chunk.indices.joinToString(", ") { "?${it + 1}" }
            conn.prepare(
                """
                    SELECT ${FullProjection.COLUMNS}
                    FROM $TABLE
                    WHERE $OSM_ID IN ($placeholders) AND $DELETED_AT IS NULL;
                """
            ).use { stmt ->
                chunk.forEachIndexed { index, osmId -> stmt.bindText(index + 1, osmId) }
                while (stmt.step()) {
                    val place = FullProjection.fromStatement(stmt)
                    place.osmId?.let { places[it] = place }
                }
            }
        }
        return places
    }

    suspend fun selectBySearchString(searchString: String): List<SearchPlace> {
        // The base name plus the raw `localized_name` JSON, so a query in any
        // cached language matches. The caller re-checks the parsed names, so
        // the JSON match only has to be a superset. Only the fields search
        // needs are read; the rest of the row is never shown.
        conn.prepare(
            """
                SELECT ${PlaceSearchProjection.COLUMNS}
                FROM $TABLE
                WHERE (
                    UPPER($NAME) LIKE '%' || UPPER(?1) || '%' ESCAPE '\'
                    OR UPPER($LOCALIZED_NAME) LIKE '%' || UPPER(?1) || '%' ESCAPE '\'
                ) AND $DELETED_AT IS NULL;
            """
        ).use {
            it.bindText(1, searchString.escapeLikePattern())
            val rows = mutableListOf<SearchPlace>()
            while (it.step()) {
                rows.add(PlaceSearchProjection.fromStatement(it))
            }
            return rows
        }
    }

    /**
     * Full places inside the bounding box, ordered by latitude descending like
     * [selectMerchantsByBounds]. When [withBoost] is true only places that carry
     * a boost timestamp are returned, so a caller looking for active boosts does
     * not load every place in a large area; it still checks that the boost is
     * active. The caller also narrows the box with the area's point-in-polygon
     * test where the association has to match the server's.
     */
    suspend fun selectByBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        withBoost: Boolean = false,
    ): List<Place> {
        val boostClause = if (withBoost) " AND $BOOSTED_UNTIL IS NOT NULL" else ""
        conn.prepare(
            """
                SELECT ${FullProjection.COLUMNS}
                FROM $TABLE
                WHERE $LAT >= ?1 AND $LAT <= ?2 AND $LON >= ?3 AND $LON <= ?4
                    AND $DELETED_AT IS NULL$boostClause
                ORDER BY $LAT DESC;
            """
        ).use {
            it.bindDouble(1, minLat)
            it.bindDouble(2, maxLat)
            it.bindDouble(3, minLon)
            it.bindDouble(4, maxLon)
            val rows = mutableListOf<Place>()
            while (it.step()) {
                rows.add(FullProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectMerchantsByBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minVerifiedAt: Instant? = null,
    ): List<Marker> {
        val whereClause = buildString {
            append("$ICON <> 'local_atm' AND $ICON <> 'currency_exchange'")
            append(" AND $DELETED_AT IS NULL")
            append(" AND $LAT >= ?1 AND $LAT <= ?2 AND $LON >= ?3 AND $LON <= ?4")
            if (minVerifiedAt != null) {
                // julianday, not plain text: timestamps are stored as
                // Instant.toString(), which is not fixed-width, so text
                // ordering is not chronological (see selectMaxUpdatedAt).
                append(" AND julianday($VERIFIED_AT) >= julianday(?5)")
            }
        }
        conn.prepare(
            """
                SELECT ${MarkerProjection.COLUMNS}
                FROM $TABLE
                WHERE $whereClause
                ORDER BY $LAT DESC;
            """
        ).use {
            it.bindDouble(1, minLat)
            it.bindDouble(2, maxLat)
            it.bindDouble(3, minLon)
            it.bindDouble(4, maxLon)
            if (minVerifiedAt != null) {
                it.bindText(5, minVerifiedAt.toString())
            }
            val rows = mutableListOf<Marker>()
            while (it.step()) {
                rows.add(MarkerProjection.fromStatement(it))
            }
            return rows
        }
    }

    /**
     * Markers inside the box, grouped into [cellDegrees]-sized grid cells when
     * it is positive: one row per occupied cell, with its count and centre, and
     * the place itself when the cell holds only that one. Grouping here instead
     * of in the app is what keeps a world view from reading and handing over
     * every place on the planet before the first pin can be drawn.
     *
     * At [cellDegrees] 0 the rows come back ungrouped, one cell per place.
     */
    suspend fun selectMarkerCellsByBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minVerifiedAt: Instant? = null,
        cellDegrees: Double = 0.0,
        exchanges: Boolean = false,
    ): List<MarkerCell> {
        if (cellDegrees <= 0.0) {
            val rows = if (exchanges) {
                selectExchangesByBounds(minLat, maxLat, minLon, maxLon, minVerifiedAt)
            } else {
                selectMerchantsByBounds(minLat, maxLat, minLon, maxLon, minVerifiedAt)
            }
            return rows.map { MarkerCell(count = 1, lat = it.lat, lon = it.lon, marker = it) }
        }

        val iconClause = if (exchanges) {
            "($ICON = 'local_atm' OR $ICON = 'currency_exchange')"
        } else {
            "$ICON <> 'local_atm' AND $ICON <> 'currency_exchange'"
        }
        val whereClause = buildString {
            append(iconClause)
            append(" AND $DELETED_AT IS NULL")
            append(" AND $LAT >= ?1 AND $LAT <= ?2 AND $LON >= ?3 AND $LON <= ?4")
            if (minVerifiedAt != null) {
                append(" AND julianday($VERIFIED_AT) >= julianday(?5)")
            }
        }
        conn.prepare(
            """
                SELECT COUNT(*) AS n,
                    AVG($LAT), AVG($LON),
                    MIN($ID), MIN($ICON), MIN($COMMENTS),
                    MIN($BOOSTED_UNTIL), MIN($REQUIRED_APP_URL), MIN($VERIFIED_AT)
                FROM $TABLE
                WHERE $whereClause
                GROUP BY CAST($LAT / ?6 AS INTEGER), CAST($LON / ?6 AS INTEGER)
                ORDER BY AVG($LAT) DESC;
            """
        ).use {
            it.bindDouble(1, minLat)
            it.bindDouble(2, maxLat)
            it.bindDouble(3, minLon)
            it.bindDouble(4, maxLon)
            if (minVerifiedAt != null) {
                it.bindText(5, minVerifiedAt.toString())
            }
            it.bindDouble(6, cellDegrees)
            val cells = mutableListOf<MarkerCell>()
            while (it.step()) {
                val count = it.getLong(0).toInt()
                val lat = it.getDouble(1)
                val lon = it.getDouble(2)
                cells.add(
                    MarkerCell(
                        count = count,
                        lat = lat,
                        lon = lon,
                        // A one-place cell has exactly one row, so the MIN()
                        // columns are that place's own values.
                        marker = if (count == 1) {
                            Marker(
                                id = it.getLong(3),
                                lat = lat,
                                lon = lon,
                                icon = it.getText(4),
                                comments = it.getLongOrNull(5) ?: 0,
                                boostedUntil = it.getInstantOrNull(6),
                                requiredAppUrl = it.getTextOrNull(7),
                                verifiedAt = it.getInstantOrNull(8),
                            )
                        } else {
                            null
                        },
                    ),
                )
            }
            return cells
        }
    }

    suspend fun selectExchanges(): List<Marker> {
        conn.prepare(
            """
                SELECT ${MarkerProjection.COLUMNS}
                FROM $TABLE
                WHERE
                    ($ICON = 'local_atm' OR $ICON = 'currency_exchange')
                    AND $DELETED_AT IS NULL
                ORDER BY $LAT DESC;
            """
        ).use {
            val rows = mutableListOf<Marker>()
            while (it.step()) {
                rows.add(MarkerProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectExchangesByBounds(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minVerifiedAt: Instant? = null,
    ): List<Marker> {
        val whereClause = buildString {
            append("($ICON = 'local_atm' OR $ICON = 'currency_exchange')")
            append(" AND $DELETED_AT IS NULL")
            append(" AND $LAT >= ?1 AND $LAT <= ?2 AND $LON >= ?3 AND $LON <= ?4")
            if (minVerifiedAt != null) {
                // julianday, not plain text: see selectMerchantsByBounds.
                append(" AND julianday($VERIFIED_AT) >= julianday(?5)")
            }
        }
        conn.prepare(
            """
                SELECT ${MarkerProjection.COLUMNS}
                FROM $TABLE
                WHERE $whereClause
                ORDER BY $LAT DESC;
            """
        ).use {
            it.bindDouble(1, minLat)
            it.bindDouble(2, maxLat)
            it.bindDouble(3, minLon)
            it.bindDouble(4, maxLon)
            if (minVerifiedAt != null) {
                it.bindText(5, minVerifiedAt.toString())
            }
            val rows = mutableListOf<Marker>()
            while (it.step()) {
                rows.add(MarkerProjection.fromStatement(it))
            }
            return rows
        }
    }

    suspend fun selectMaxUpdatedAt(): Instant? {
        // See CommentQueries.selectMaxUpdatedAt: text ordering of
        // Instant.toString() values is not chronological.
        conn.prepare(
            """
            SELECT $UPDATED_AT
            FROM $TABLE
            ORDER BY julianday($UPDATED_AT) DESC
            LIMIT 1;
            """
        ).use {
            if (!it.step()) {
                return null
            }
            return it.getInstantOrNull(0)
        }
    }

    /**
     * Row count for the table. Tombstones are excluded by default; callers that
     * need to know whether the table is populated at all (the bundled seed
     * guard) pass [includeDeleted] = true, because a table that holds only
     * deleted places is still already populated and re-seeding it would
     * resurrect places that were deleted after the snapshot was built.
     */
    suspend fun selectCount(includeDeleted: Boolean = false): Long {
        val where = if (includeDeleted) "" else " WHERE $DELETED_AT IS NULL"
        conn.prepare("SELECT count(*) FROM $TABLE$where;").use {
            it.step()
            return it.getLong(0)
        }
    }

    /**
     * Removes every row, tombstone included.
     *
     * Used only by the bundled seed, which is the sole writer on a table it just
     * found empty: it clears a seed interrupted by a previous launch before
     * retrying, and a partial seed after a parse failure. Nothing else may call
     * this while sync rows could be present.
     */
    suspend fun deleteAll() {
        conn.prepare("DELETE FROM $TABLE;").use { it.step() }
    }
}
