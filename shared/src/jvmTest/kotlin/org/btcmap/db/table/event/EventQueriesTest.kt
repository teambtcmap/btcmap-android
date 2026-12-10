package org.btcmap.db.table.event

import kotlinx.coroutines.runBlocking
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import org.btcmap.util.toUrl
import org.btcmap.db.Database
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class EventQueriesTest {
    private fun createDatabase(): Database = runBlocking {
        org.btcmap.db.testDatabase().apply { connect() }
    }

    @Test
    fun insert_and_selectAll() = runBlocking<Unit> {
        val db = createDatabase()
        val event = Event(
            id = 1L,
            lat = 40.7128,
            lon = -74.0060,
            name = "Bitcoin Meetup",
            website = "https://example.com".toUrl(),
            startsAt = Instant.parse("2024-06-01T18:00:00Z"),
            endsAt = Instant.parse("2024-06-01T20:00:00Z"),
            placeOsmId = "node/14385962692",
        )

        db.event.insert(listOf(event))
        val results = db.event.selectAll()

        Assert.assertEquals(1, results.size)
        Assert.assertEquals(1L, results[0].id)
        Assert.assertEquals("Bitcoin Meetup", results[0].name)
        Assert.assertEquals(40.7128, results[0].lat, 0.0001)
        Assert.assertEquals(-74.0060, results[0].lon, 0.0001)
        Assert.assertEquals("node/14385962692", results[0].placeOsmId)
    }

    @Test
    fun insert_and_selectById() = runBlocking<Unit> {
        val db = createDatabase()
        val event = Event(
            id = 42L,
            lat = 51.5074,
            lon = -0.1278,
            name = "London BTC",
            website = "https://london.btc".toUrl(),
            startsAt = Instant.parse("2024-07-01T19:00:00Z"),
            endsAt = null,
        )

        db.event.insert(listOf(event))
        val result = db.event.selectById(42L)

        Assert.assertNotNull(result)
        Assert.assertEquals(42L, result!!.id)
        Assert.assertEquals("London BTC", result.name)
        Assert.assertNull(result.endsAt)
        Assert.assertNull(result.description)
    }

    @Test
    fun insert_and_selectDescription() = runBlocking<Unit> {
        val db = createDatabase()
        db.event.insert(
            listOf(
                Event(
                    id = 1L,
                    lat = 40.7128,
                    lon = -74.0060,
                    name = "Meetup",
                    website = null,
                    startsAt = Instant.parse("2024-06-01T18:00:00Z"),
                    endsAt = null,
                    description = "Weekly meetup, all welcome",
                )
            )
        )

        val result = db.event.selectById(1L)

        Assert.assertEquals("Weekly meetup, all welcome", result!!.description)
    }

    @Test
    fun insert_replacesTheDescriptionOfAnExistingEvent() = runBlocking<Unit> {
        val db = createDatabase()
        db.event.insert(listOf(event(id = 1L).copy(description = "first")))
        db.event.insert(listOf(event(id = 1L).copy(description = null)))

        // A cleared description must win over the stored one, not be skipped.
        Assert.assertNull(db.event.selectById(1L)!!.description)
    }

    @Test
    fun insert_and_selectEventWithoutWebsite() = runBlocking<Unit> {
        val db = createDatabase()
        val event = Event(
            id = 1L,
            lat = 40.7128,
            lon = -74.0060,
            name = "No Website",
            website = null,
            startsAt = Instant.parse("2024-06-01T18:00:00Z"),
            endsAt = null,
        )

        db.event.insert(listOf(event))

        Assert.assertNull(db.event.selectById(1L)!!.website)
    }

    @Test
    fun selectById_returnsNullWhenNotFound() = runBlocking<Unit> {
        val db = createDatabase()

        val result = db.event.selectById(999L)

        Assert.assertNull(result)
    }

    @Test
    fun selectAll_returnsEmptyListWhenEmpty() = runBlocking<Unit> {
        val db = createDatabase()

        val results = db.event.selectAll()

        Assert.assertTrue(results.isEmpty())
    }

    @Test
    fun insert_and_selectByBounds() = runBlocking<Unit> {
        val db = createDatabase()
        val event1 = Event(
            id = 1L,
            lat = 40.7128,
            lon = -74.0060,
            name = "NYC Event",
            website = "https://example.com".toUrl(),
            startsAt = Instant.parse("2024-06-01T18:00:00Z"),
            endsAt = null,
        )
        val event2 = Event(
            id = 2L,
            lat = 51.5074,
            lon = -0.1278,
            name = "London Event",
            website = "https://example.com".toUrl(),
            startsAt = Instant.parse("2024-07-01T18:00:00Z"),
            endsAt = null,
        )
        val event3 = Event(
            id = 3L,
            lat = 34.0522,
            lon = -118.2437,
            name = "LA Event",
            website = "https://example.com".toUrl(),
            startsAt = Instant.parse("2024-08-01T18:00:00Z"),
            endsAt = null,
        )

        db.event.insert(listOf(event1, event2, event3))

        val results = db.event.selectByBounds(
            minLat = 40.0,
            maxLat = 52.0,
            minLon = -75.0,
            maxLon = 0.0,
        )

        Assert.assertEquals(2, results.size)
        Assert.assertEquals("NYC Event", results[0].name)
        Assert.assertEquals("London Event", results[1].name)
    }

    @Test
    fun selectByBounds_returnsEmptyListWhenNoMatch() = runBlocking<Unit> {
        val db = createDatabase()
        val event = Event(
            id = 1L,
            lat = 40.7128,
            lon = -74.0060,
            name = "NYC Event",
            website = "https://example.com".toUrl(),
            startsAt = Instant.parse("2024-06-01T18:00:00Z"),
            endsAt = null,
        )

        db.event.insert(listOf(event))

        val results = db.event.selectByBounds(
            minLat = 50.0,
            maxLat = 60.0,
            minLon = -80.0,
            maxLon = -70.0,
        )

        Assert.assertTrue(results.isEmpty())
    }

    @Test
    fun insert_storesUpdatedAt() = runBlocking<Unit> {
        val db = createDatabase()
        val event = event(id = 1L, updatedAt = "2024-05-01T10:00:00Z")

        db.event.insert(listOf(event))

        Assert.assertEquals(
            Instant.parse("2024-05-01T10:00:00Z"),
            db.event.selectById(1L)!!.updatedAt,
        )
    }

    @Test
    fun insert_replacesAnExistingEvent() = runBlocking<Unit> {
        val db = createDatabase()
        db.event.insert(listOf(event(id = 1L, name = "first")))
        db.event.insert(listOf(event(id = 1L, name = "second")))

        Assert.assertEquals(1, db.event.selectAll().size)
        Assert.assertEquals("second", db.event.selectById(1L)!!.name)
    }

    @Test
    fun selectCount_excludesTombstonesUnlessAsked() = runBlocking<Unit> {
        val db = createDatabase()
        val deletedAt = Instant.parse("2024-01-02T10:00:00Z")
        db.event.insert(
            listOf(
                event(id = 1L),
                event(id = 2L, updatedAt = "2024-01-02T10:00:00Z").copy(deletedAt = deletedAt),
            )
        )

        Assert.assertEquals(1L, db.event.selectCount())
        Assert.assertEquals(2L, db.event.selectCount(includeDeleted = true))
    }

    @Test
    fun selectMaxUpdatedAt_returnsNullWhenEmpty() = runBlocking<Unit> {
        val db = createDatabase()

        Assert.assertNull(db.event.selectMaxUpdatedAt())
    }

    @Test
    fun selectMaxUpdatedAt_returnsNewestByInstantNotText() = runBlocking<Unit> {
        val db = createDatabase()
        db.event.insert(
            listOf(
                event(id = 1L, updatedAt = "2024-01-01T10:00:00Z"),
                event(id = 2L, updatedAt = "2024-01-01T10:00:00.500Z"),
            )
        )

        // "10:00:00Z" sorts after "10:00:00.500Z" as text but is earlier by
        // instant, so a plain max() would pick the wrong cursor.
        Assert.assertEquals(
            Instant.parse("2024-01-01T10:00:00.500Z"),
            db.event.selectMaxUpdatedAt(),
        )
    }

    @Test
    fun selectBySearchString_treatsWildcardsLiterally() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "50% Off Meetup")
        insertEvent(db, id = 2L, name = "500 Satoshis Meetup")

        // Without an ESCAPE clause "%" is a wildcard, so "50%" would also match
        // "500 Satoshis Meetup".
        val results = db.event.selectBySearchString("50%")

        Assert.assertEquals(1, results.size)
        Assert.assertEquals("50% Off Meetup", results[0].name)
    }

    @Test
    fun selectBySearchString_matchesNameSubstring() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "Bitcoin Meetup")
        insertEvent(db, id = 2L, name = "Ethereum Meetup")

        val results = db.event.selectBySearchString("bitcoin")

        Assert.assertEquals(1, results.size)
        Assert.assertEquals("Bitcoin Meetup", results[0].name)
    }

    @Test
    fun selectBySearchString_isCaseInsensitive() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "Bitcoin Meetup")

        Assert.assertEquals(1, db.event.selectBySearchString("bitcoin").size)
        Assert.assertEquals(1, db.event.selectBySearchString("BITCOIN").size)
        Assert.assertEquals(1, db.event.selectBySearchString("BiTcOiN").size)
    }

    @Test
    fun selectBySearchString_returnsEmptyListWhenNoMatch() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "Bitcoin Meetup")

        Assert.assertTrue(db.event.selectBySearchString("lightning").isEmpty())
    }

    @Test
    fun selectBySearchString_doesNotMatchWebsite() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "London BTC", website = "https://bitcoin.example.com")

        Assert.assertTrue(db.event.selectBySearchString("bitcoin").isEmpty())
    }

    @Test
    fun selectBySearchString_returnsAllMatchesWithoutLimit() = runBlocking<Unit> {
        val db = createDatabase()
        insertEvent(db, id = 1L, name = "Bitcoin Meetup Berlin")
        insertEvent(db, id = 2L, name = "Bitcoin Meetup Lisbon")
        insertEvent(db, id = 3L, name = "Bitcoin Meetup Paris")
        insertEvent(db, id = 4L, name = "Ethereum Conference")

        val results = db.event.selectBySearchString("meetup")

        Assert.assertEquals(3, results.size)
    }

    @Test
    fun insert_keepsTombstoneButHidesItFromSelects() = runBlocking<Unit> {
        val db = createDatabase()
        val deletedAt = Instant.parse("2024-01-02T10:00:00Z")
        db.event.insert(
            listOf(
                event(id = 1L, name = "Bitcoin Meetup", updatedAt = "2024-01-02T10:00:00Z")
                    .copy(deletedAt = deletedAt)
            )
        )

        Assert.assertNull(db.event.selectById(1L))
        Assert.assertTrue(db.event.selectAll().isEmpty())
        Assert.assertTrue(db.event.selectByBounds(40.0, 41.0, -75.0, -73.0).isEmpty())
        Assert.assertTrue(db.event.selectBySearchString("Bitcoin").isEmpty())

        // The tombstone must still advance the delta cursor and stay on disk.
        Assert.assertEquals(deletedAt, db.event.selectMaxUpdatedAt())
        Assert.assertEquals(1L, physicalRowCount(db, "event"))
    }

    private fun physicalRowCount(db: Database, table: String): Long {
        db.conn.prepare("SELECT count(*) FROM $table;").use {
            it.step()
            return it.getLong(0)
        }
    }

    private fun event(
        id: Long,
        name: String = "Event $id",
        updatedAt: String = "2024-01-01T00:00:00Z",
    ): Event {
        return Event(
            id = id,
            lat = 40.7128,
            lon = -74.0060,
            name = name,
            website = null,
            startsAt = Instant.parse("2099-06-01T18:00:00Z"),
            endsAt = null,
            updatedAt = Instant.parse(updatedAt),
        )
    }

    private suspend fun insertEvent(
        db: Database,
        id: Long,
        name: String,
        website: String? = null,
    ) {
        db.event.insert(
            listOf(
                Event(
                    id = id,
                    lat = 40.7128,
                    lon = -74.0060,
                    name = name,
                    website = website?.toUrl(),
                    startsAt = Instant.parse("2024-06-01T18:00:00Z"),
                    endsAt = null,
                )
            )
        )
    }
}