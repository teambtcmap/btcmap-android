package org.btcmap.ui.map

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.Marker
import org.btcmap.db.table.place.MarkerCell
import org.btcmap.json.parseJson
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class MapObjectsGeoJsonTest {
    private val now = Instant.parse("2026-06-01T00:00:00Z")

    @Test
    fun mapObjectsGeoJson_mergesEveryKindInACellIntoOneCluster() {
        val features = features(
            cellDegrees = 0.5,
            merchantCells = listOf(MarkerCell(count = 2, lat = 10.0, lon = 20.0, marker = null)),
            notes = listOf(note(1L, lat = 10.01, lon = 20.01)),
        )

        Assert.assertEquals(1, features.size)
        val properties = features[0].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("3", properties["point_count"]!!.jsonPrimitive.content)
        Assert.assertEquals("true", properties["cluster"]!!.jsonPrimitive.content)
    }

    @Test
    fun mapObjectsGeoJson_writesASingleObjectAsItsOwnFeature() {
        val features = features(
            cellDegrees = 0.5,
            merchantCells = listOf(
                MarkerCell(count = 1, lat = 10.0, lon = 20.0, marker = marker(7L, 10.0, 20.0)),
            ),
            notes = listOf(note(2L, lat = 12.0, lon = 22.0)),
        )

        Assert.assertEquals(2, features.size)
        val merchant = features[0].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("7", merchant["id"]!!.jsonPrimitive.content)
        Assert.assertNull(merchant["cluster"])
        val note = features[1].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("note", note["kind"]!!.jsonPrimitive.content)
    }

    @Test
    fun mapObjectsGeoJson_leavesOutHiddenKinds() {
        val features = features(
            cellDegrees = 0.5,
            visibleKinds = setOf(MarkerKind.Merchants),
            notes = listOf(note(1L, lat = 10.0, lon = 20.0)),
        )

        Assert.assertEquals(0, features.size)
    }

    @Test
    fun mapObjectsGeoJson_withoutCellsKeepsEveryObjectSeparate() {
        val features = features(
            cellDegrees = 0.0,
            merchantCells = listOf(
                MarkerCell(count = 1, lat = 10.0, lon = 20.0, marker = marker(1L, 10.0, 20.0)),
                MarkerCell(count = 1, lat = 10.01, lon = 20.01, marker = marker(2L, 10.01, 20.01)),
            ),
        )

        Assert.assertEquals(2, features.size)
        Assert.assertTrue(
            features.none { it.jsonObject["properties"]!!.jsonObject["point_count"] != null },
        )
    }

    private fun features(
        cellDegrees: Double,
        visibleKinds: Set<MarkerKind> = MarkerKind.entries.toSet(),
        merchantCells: List<MarkerCell> = emptyList(),
        exchangeCells: List<MarkerCell> = emptyList(),
        notes: List<Note> = emptyList(),
    ) = parseJson(
        mapObjectsGeoJson(
            cellDegrees = cellDegrees,
            visibleKinds = visibleKinds,
            merchantCells = merchantCells,
            exchangeCells = exchangeCells,
            events = emptyList(),
            notes = notes,
            now = now,
        ),
    ).jsonObject["features"]!!.jsonArray

    private fun marker(id: Long, lat: Double, lon: Double) = Marker(
        id = id,
        lat = lat,
        lon = lon,
        icon = "local_cafe",
        boostedUntil = null,
        requiredAppUrl = null,
        comments = 0,
        verifiedAt = null,
    )

    private fun note(id: Long, lat: Double, lon: Double) = Note(
        id = id,
        lat = lat,
        lon = lon,
        text = "note",
        icon = "notes",
        public = false,
        createdAt = now,
        updatedAt = now,
    )
}
