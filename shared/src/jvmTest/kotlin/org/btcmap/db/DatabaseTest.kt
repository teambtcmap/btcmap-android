package org.btcmap.db

import kotlinx.coroutines.runBlocking
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.junit.Assert
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.time.Instant

/** The `place` table as it shipped in schema version 102, with `bundled`. */
private const val VERSION_102_PLACE_CREATE = """
    CREATE TABLE place (
        id INTEGER PRIMARY KEY NOT NULL,
        bundled INTEGER NOT NULL,
        updated_at TEXT NOT NULL,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        icon TEXT NOT NULL,
        name TEXT,
        localized_name TEXT,
        verified_at TEXT,
        address TEXT,
        opening_hours TEXT,
        localized_opening_hours TEXT,
        phone TEXT,
        website TEXT,
        email TEXT,
        twitter TEXT,
        facebook TEXT,
        instagram TEXT,
        line TEXT,
        required_app_url TEXT,
        boosted_until TEXT,
        comments INTEGER,
        telegram TEXT,
        osm_id TEXT,
        deleted_at TEXT
    );
"""

/** The `area` table as it shipped in schema version 101, without `geo_json`. */
private const val VERSION_101_AREA_CREATE = """
    CREATE TABLE area (
        id INTEGER PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        type TEXT NOT NULL,
        url_alias TEXT NOT NULL,
        icon TEXT,
        icon_wide TEXT,
        website_url TEXT NOT NULL,
        description TEXT,
        bbox_west REAL,
        bbox_south REAL,
        bbox_east REAL,
        bbox_north REAL,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
    );
"""

/**
 * The `area` table as it stood through schema version 105, before the
 * per-language `localized_name`/`localized_description` columns were added.
 * Version 106 appends those columns in place.
 */
private const val VERSION_105_AREA_CREATE = """
    CREATE TABLE area (
        id INTEGER PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        type TEXT NOT NULL,
        url_alias TEXT NOT NULL,
        icon TEXT,
        icon_wide TEXT,
        website_url TEXT NOT NULL,
        description TEXT,
        bbox_west REAL,
        bbox_south REAL,
        bbox_east REAL,
        bbox_north REAL,
        geo_json TEXT,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
    );
"""

/**
 * The `area` table as it stood through schema version 107, with the per-language
 * columns but before `verified_at`. Migration 107 appends that column in place.
 */
private const val VERSION_107_AREA_CREATE = """
    CREATE TABLE area (
        id INTEGER PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        type TEXT NOT NULL,
        url_alias TEXT NOT NULL,
        icon TEXT,
        icon_wide TEXT,
        website_url TEXT NOT NULL,
        description TEXT,
        bbox_west REAL,
        bbox_south REAL,
        bbox_east REAL,
        bbox_north REAL,
        geo_json TEXT,
        updated_at TEXT NOT NULL,
        deleted_at TEXT,
        localized_name TEXT,
        localized_description TEXT
    );
"""

/**
 * The `event` table as it shipped through schema version 104, with the legacy
 * `area_id` column. Migration 104 rebuilds it without that column.
 */
private const val VERSION_104_EVENT_CREATE = """
    CREATE TABLE event (
        id INTEGER PRIMARY KEY NOT NULL,
        area_id INTEGER,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        name TEXT NOT NULL,
        website TEXT,
        starts_at TEXT NOT NULL,
        ends_at TEXT,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
    );
"""

/**
 * The `event` table as it shipped through schema version 111, before events
 * cached their OpenStreetMap place link. Migration 111 adds the column.
 */
private const val VERSION_110_EVENT_CREATE = """
    CREATE TABLE event (
        id INTEGER PRIMARY KEY NOT NULL,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        name TEXT NOT NULL,
        website TEXT,
        starts_at TEXT NOT NULL,
        ends_at TEXT,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
    );
"""

/**
 * The `event` table as it shipped through schema version 112, before events
 * cached the API's description. Migration 112 adds the column.
 */
private const val VERSION_111_EVENT_CREATE = """
    CREATE TABLE event (
        id INTEGER PRIMARY KEY NOT NULL,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        name TEXT NOT NULL,
        website TEXT,
        starts_at TEXT NOT NULL,
        ends_at TEXT,
        place_osm_id TEXT,
        updated_at TEXT NOT NULL,
        deleted_at TEXT
    );
"""

/**
 * The `place` table as it shipped through schema version 106, before
 * `localized_opening_hours` was dropped. Migration 106 rebuilds it without the
 * column. The earlier version helpers use it too: those releases shipped the
 * same columns (only 102 adds the legacy `bundled` flag, which has its own
 * constant), so a rebuilt table proves the column was actually removed.
 */
private const val VERSION_106_PLACE_CREATE = """
    CREATE TABLE place (
        id INTEGER PRIMARY KEY NOT NULL,
        updated_at TEXT NOT NULL,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        icon TEXT NOT NULL,
        name TEXT,
        localized_name TEXT,
        verified_at TEXT,
        address TEXT,
        opening_hours TEXT,
        localized_opening_hours TEXT,
        phone TEXT,
        website TEXT,
        email TEXT,
        twitter TEXT,
        facebook TEXT,
        instagram TEXT,
        line TEXT,
        required_app_url TEXT,
        boosted_until TEXT,
        comments INTEGER,
        telegram TEXT,
        osm_id TEXT,
        deleted_at TEXT
    );
"""

/** The note table as of version 110: after `icon`, before `deleted_at`. */
private const val VERSION_110_NOTE_CREATE = """
    CREATE TABLE note (
        id INTEGER PRIMARY KEY NOT NULL,
        lat REAL NOT NULL,
        lon REAL NOT NULL,
        text TEXT NOT NULL,
        icon TEXT NOT NULL DEFAULT 'notes',
        is_public INTEGER NOT NULL,
        created_at TEXT NOT NULL,
        updated_at TEXT NOT NULL
    );
"""

class DatabaseTest {

    @Test
    fun newDatabase_createsTheSchemaAtTheCurrentVersion() = runBlocking<Unit> {
        val db = Database(BundledSQLiteDriver(), newPath()).apply { connect() }

        try {
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertEquals(
                listOf("area", "comment", "event", "note", "place", "pref"),
                tables(db.conn),
            )
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun staleDatabase_isDiscardedAndRecreated() = runBlocking<Unit> {
        val path = existingPath()
        createStaleDatabase(path, version = 1)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // The stale table is gone because the file was deleted rather than
            // migrated, and the fresh schema was created in its place.
            Assert.assertFalse(hasTable(db.conn, "stale"))
            Assert.assertTrue(hasTable(db.conn, "place"))
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version100Database_isMigratedWithTheAreaTable() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before areas were cached: version 100 with
        // the then-current tables, and a row worth preserving.
        createVersion100Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // Our own databases are upgraded in place, not discarded: the
            // schema reaches the current version and the area table is added by
            // migration. If someone bumps VERSION without adding a step, this
            // database is not discarded and the assertion on `area` fails.
            // The place cache ends up empty because the final migration empties
            // it so the bundled snapshot re-seeds it.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertEquals(
                listOf("area", "comment", "event", "note", "place", "pref"),
                tables(db.conn),
            )
            Assert.assertEquals(0L, db.place.selectCount())
            Assert.assertEquals(0L, db.area.selectCount())
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version101Database_isMigratedWithGeoJson() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before geo_json was cached: version 101
        // with the area table, but no geo_json column on it.
        createVersion101Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // Migration 101 adds the geo_json column. This opens at the current
            // VERSION, so the later area migrations run too: 105 clears the
            // cache to force a re-seed, leaving the table empty at the end.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(areaColumns(db.conn).contains("geo_json"))
            Assert.assertEquals(0L, db.area.selectCount())
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version102Database_isMigratedWithoutTheBundledColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before the bundled flag was dropped:
        // version 102 with a place table that still carries the column.
        createVersion102Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // The table is rebuilt without the `bundled` column. The place
            // cache ends up empty because the final migration empties it so the
            // bundled snapshot re-seeds it.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertFalse(placeColumns(db.conn).contains("bundled"))
            Assert.assertEquals(0L, db.place.selectCount())
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version103Database_isMigratedWithTheNewIndexes() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before the place, event and area indexes
        // were added: version 103 with the current tables but only the comment
        // indexes.
        createVersion103Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_updated_at"))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_osm_id"))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_bounds"))
            Assert.assertTrue(indexes(db.conn, "event").contains("event_updated_at"))
            Assert.assertTrue(indexes(db.conn, "event").contains("event_bounds"))
            Assert.assertTrue(indexes(db.conn, "area").contains("area_updated_at"))
            // The place cache ends up empty because the final migration empties
            // it so the bundled snapshot re-seeds it; the recreated indexes are
            // still in place.
            Assert.assertEquals(0L, db.place.selectCount())
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version104Database_isMigratedWithoutTheLegacyEventAreaIdColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before the event area_id column was
        // dropped: version 104 with event still carrying the column.
        createVersion104Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // The table is rebuilt without the column in place, keeping the
            // existing row and recreating the indexes the rebuild dropped.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertFalse(eventColumns(db.conn).contains("area_id"))
            val event = db.event.selectById(1L)
            Assert.assertNotNull(event)
            Assert.assertEquals("Meetup", event!!.name)
            Assert.assertTrue(indexes(db.conn, "event").contains("event_updated_at"))
            Assert.assertTrue(indexes(db.conn, "event").contains("event_bounds"))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version105Database_isMigratedByClearingTheAreaCache() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before areas cached per-language names and
        // descriptions: version 105 with the area table but without the
        // localized columns.
        createVersion105Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // The migration adds the columns and empties the cache, so the next
            // sync re-seeds it from the refreshed bundled snapshot (which now
            // carries the per-language fields) instead of re-downloading every
            // area's polygon. An empty table also resets the delta cursor.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(areaColumns(db.conn).contains("localized_name"))
            Assert.assertTrue(areaColumns(db.conn).contains("localized_description"))
            Assert.assertEquals(0L, db.area.selectCount(includeDeleted = true))
            Assert.assertNull(db.area.selectMaxUpdatedAt())
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version106Database_isMigratedWithoutTheLocalizedOpeningHoursColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before the per-language opening-hours map
        // was dropped: version 106 with place still carrying the column.
        createVersion106Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // The table is rebuilt without the column and emptied, so the
            // bundled snapshot re-seeds it on the next sync; the rebuild drops
            // the indexes, which are recreated.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertFalse(placeColumns(db.conn).contains("localized_opening_hours"))
            Assert.assertEquals(0L, db.place.selectCount(includeDeleted = true))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_updated_at"))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_osm_id"))
            Assert.assertTrue(indexes(db.conn, "place").contains("place_bounds"))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version110Database_isMigratedWithTheNoteTombstoneColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before notes synced incrementally: version
        // 110 with the note table but without its deleted_at column.
        createVersion110Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // Migration 110 adds the tombstone column and the cursor index,
            // leaving the rows in place; the next sync backfills tombstones.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(noteColumns(db.conn).contains("deleted_at"))
            Assert.assertTrue(indexes(db.conn, "note").contains("note_updated_at"))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version111Database_isMigratedWithThePlaceOsmIdColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before events cached their OpenStreetMap
        // place link: version 111 with the event table but without the column.
        createVersion111Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // Migration 111 adds the column and rewinds the delta cursor, so the
            // next sync re-reads every event and fills the link instead of
            // leaving the cached rows looking unlinked.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(eventColumns(db.conn).contains("place_osm_id"))
            Assert.assertEquals(
                Instant.parse("2000-01-01T00:00:00Z"),
                db.event.selectMaxUpdatedAt(),
            )
            Assert.assertEquals("Meetup", db.event.selectById(1L)!!.name)
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun version112Database_isMigratedWithTheDescriptionColumn() = runBlocking<Unit> {
        val path = existingPath()
        // Reproduces the last schema before events cached their description:
        // version 112 with the event table but without the column.
        createVersion112Database(path)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // Migration 112 adds the column and rewinds the delta cursor, so the
            // next sync re-reads every event and fills the description instead
            // of leaving the cached rows looking undescribed, which the edit
            // form would then submit as an explicit null and clear.
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
            Assert.assertTrue(eventColumns(db.conn).contains("description"))
            Assert.assertEquals(
                Instant.parse("2000-01-01T00:00:00Z"),
                db.event.selectMaxUpdatedAt(),
            )
            Assert.assertEquals("node/14385962692", db.event.selectById(1L)!!.placeOsmId)
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun newerDatabase_isDiscardedAndRecreated() = runBlocking<Unit> {
        val path = existingPath()
        createStaleDatabase(path, version = Database.VERSION + 1)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            // A database from a newer build cannot be read safely, so it is
            // recreated like a foreign one instead of being opened as-is.
            Assert.assertFalse(hasTable(db.conn, "stale"))
            Assert.assertTrue(hasTable(db.conn, "place"))
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun databaseWithoutAVersion_isDiscardedAndRecreated() = runBlocking<Unit> {
        val path = existingPath()
        createStaleDatabase(path, version = null)

        val db = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            Assert.assertFalse(hasTable(db.conn, "stale"))
            Assert.assertTrue(hasTable(db.conn, "place"))
            Assert.assertEquals(Database.VERSION, userVersion(db.conn))
        } finally {
            db.conn.close()
        }
    }

    @Test
    fun needsMigration_isTrueForAnOlderOwnVersion() = runBlocking<Unit> {
        val path = existingPath()
        createVersion100Database(path)

        Assert.assertTrue(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun needsMigration_isTrueForTheNewestMigratableVersion() = runBlocking<Unit> {
        val path = existingPath()
        createVersion106Database(path)

        Assert.assertTrue(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun needsMigration_isFalseForACurrentDatabase() = runBlocking<Unit> {
        val path = existingPath()
        Database(BundledSQLiteDriver(), path).apply { connect() }.conn.close()

        Assert.assertFalse(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun needsMigration_isFalseForAMissingDatabase() = runBlocking<Unit> {
        // A missing file is created rather than migrated, so it is cheap enough
        // to open on the main thread.
        val path = newPath()

        Assert.assertFalse(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun needsMigration_isFalseForADatabaseThatIsDiscarded() = runBlocking<Unit> {
        // A file from an unrelated app is deleted and recreated, not migrated.
        val path = existingPath()
        createStaleDatabase(path, version = 1)

        Assert.assertFalse(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun needsMigration_isFalseForANewerDatabase() = runBlocking<Unit> {
        // A newer database is recreated, not migrated, so it is cheap enough to
        // open on the main thread.
        val path = existingPath()
        createStaleDatabase(path, version = Database.VERSION + 1)

        Assert.assertFalse(Database.needsMigration(BundledSQLiteDriver(), path))
    }

    @Test
    fun unreadableDatabase_isKeptRatherThanDeleted() = runBlocking<Unit> {
        val path = existingPath()
        val bytes = byteArrayOf(1, 2, 3, 4)
        File(path).writeBytes(bytes)

        // The version cannot be read, so the file must not be mistaken for a
        // foreign one and deleted; the open fails instead and the bytes survive.
        runCatching { Database(BundledSQLiteDriver(), path).apply { connect() } }

        Assert.assertArrayEquals(bytes, File(path).readBytes())
    }

    @Test
    fun lockedDatabase_isKeptRatherThanDeleted() = runBlocking<Unit> {
        val path = existingPath()

        // A current database carrying a sentinel setting.
        val original = Database(BundledSQLiteDriver(), path).apply { connect() }
        try {
            original.preference.upsert("sentinel", "kept")
        } finally {
            original.conn.close()
        }

        // Hold an exclusive lock the way a second process briefly would, so the
        // version read fails while the lock is held. The open must throw rather
        // than quietly recreating the file.
        val lock = BundledSQLiteDriver().open(path)
        try {
            lock.execSQL("BEGIN EXCLUSIVE;")
            Assert.assertThrows(Exception::class.java) {
                runBlocking { Database(BundledSQLiteDriver(), path).connect() }
            }
        } finally {
            runCatching { lock.execSQL("ROLLBACK;") }
            lock.close()
        }

        // The database survived the failed open with its data intact.
        val reopened = Database(BundledSQLiteDriver(), path).apply { connect() }
        try {
            Assert.assertEquals("kept", reopened.preference.select("sentinel"))
        } finally {
            reopened.conn.close()
        }
    }

    @Test
    fun currentDatabase_isReopenedWithoutLosingData() = runBlocking<Unit> {
        val path = existingPath()

        val first = Database(BundledSQLiteDriver(), path).apply { connect() }
        first.preference.upsert("mapStyle", "dark")
        first.conn.close()

        val second = Database(BundledSQLiteDriver(), path).apply { connect() }

        try {
            Assert.assertEquals("dark", second.preference.select("mapStyle"))
            Assert.assertEquals(Database.VERSION, userVersion(second.conn))
        } finally {
            second.conn.close()
        }
    }

    private fun newPath(): String {
        val file = File(existingPath())
        Assert.assertTrue(file.delete())
        return file.absolutePath
    }

    private fun existingPath(): String {
        val file = Files.createTempFile("btcmap-test", ".db").toFile()
        file.deleteOnExit()
        return file.absolutePath
    }

    private fun createStaleDatabase(path: String, version: Int?) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE stale (id INTEGER PRIMARY KEY, tags TEXT NOT NULL);")
            conn.execSQL("INSERT INTO stale (id, tags) VALUES (1, '{}');")
            if (version != null) {
                conn.execSQL("PRAGMA user_version=$version;")
            }
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of the last own version before areas were cached: version
     * 100 with place, event, comment and pref, but no `area`.
     */
    private fun createVersion100Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_104_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(
                "INSERT INTO place (id, updated_at, lat, lon, icon) " +
                    "VALUES (1, '2024-01-01T00:00:00Z', 0.0, 0.0, 'coffee');"
            )
            conn.execSQL("PRAGMA user_version=100;")
        } finally {
            conn.close()
        }
    }

    private fun userVersion(conn: SQLiteConnection): Int {
        conn.prepare("SELECT user_version FROM pragma_user_version;").use {
            it.step()
            return it.getInt(0)
        }
    }

    /**
     * The schema as of the last release before geo_json was cached: version 101
     * with place, event, comment, area and pref. The area table predates the
     * geo_json column.
     */
    private fun createVersion101Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_104_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_101_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(
                "INSERT INTO area (id, name, type, url_alias, website_url, updated_at) " +
                    "VALUES (1, 'Grand Paris', 'community', 'grand-paris', " +
                    "'https://btcmap.org/community/grand-paris', '2024-01-01T00:00:00Z');"
            )
            conn.execSQL("PRAGMA user_version=101;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of the last release before the bundled flag was dropped:
     * version 102, with a place table that still carries the `bundled` column.
     */
    private fun createVersion102Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_102_PLACE_CREATE)
            conn.execSQL(VERSION_104_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_105_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(
                "INSERT INTO place (id, bundled, updated_at, lat, lon, icon, name) " +
                    "VALUES (1, 0, '2024-01-01T00:00:00Z', 0.0, 0.0, 'local_cafe', 'Cafe');"
            )
            conn.execSQL("PRAGMA user_version=102;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 103: the current tables and comment indexes,
     * before the place, event and area indexes were added.
     */
    private fun createVersion103Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_104_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_105_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO place (id, updated_at, lat, lon, icon) " +
                    "VALUES (1, '2024-01-01T00:00:00Z', 0.0, 0.0, 'coffee');"
            )
            conn.execSQL("PRAGMA user_version=103;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 104: the current tables with the event table
     * still carrying its legacy `area_id` column.
     */
    private fun createVersion104Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_104_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_105_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO event (id, area_id, lat, lon, name, starts_at, updated_at) " +
                    "VALUES (1, 42, 1.0, 2.0, 'Meetup', '2099-01-01T00:00:00Z', " +
                    "'2024-01-01T00:00:00Z');"
            )
            conn.execSQL("PRAGMA user_version=104;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 105: the current tables, with the area table
     * still missing the per-language name/description columns.
     */
    private fun createVersion105Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_110_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_105_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO area (id, name, type, url_alias, website_url, updated_at) " +
                    "VALUES (1, 'Grand Paris', 'community', 'grand-paris', " +
                    "'https://btcmap.org/community/grand-paris', '2024-01-01T00:00:00Z');"
            )
            conn.execSQL("PRAGMA user_version=105;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 106: the current tables, with the place table
     * still carrying the per-language opening-hours column.
     */
    private fun createVersion106Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_110_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_107_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO place (id, updated_at, lat, lon, icon, name, opening_hours, " +
                    "localized_opening_hours) VALUES (1, '2024-01-01T00:00:00Z', 0.0, 0.0, " +
                    "'local_cafe', 'Cafe', 'Mo-Fr 08:00-18:00', '{\"en\":\"Mo-Fr 08:00-18:00\"}');"
            )
            conn.execSQL("PRAGMA user_version=106;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 112: the current tables, with the event table
     * still missing its `description` column.
     */
    private fun createVersion112Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_111_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(org.btcmap.db.table.area.CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.note.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO event " +
                    "(id, lat, lon, name, starts_at, place_osm_id, updated_at) " +
                    "VALUES (1, 1.0, 2.0, 'Meetup', '2026-11-01T09:00:00Z', " +
                    "'node/14385962692', '2026-01-02T00:00:00Z');"
            )
            conn.execSQL("PRAGMA user_version=112;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 111: the current tables, with the event table
     * still missing its `place_osm_id` column.
     */
    private fun createVersion111Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_110_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(org.btcmap.db.table.area.CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(org.btcmap.db.table.note.CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(
                "INSERT INTO event " +
                    "(id, lat, lon, name, starts_at, updated_at) " +
                    "VALUES (1, 1.0, 2.0, 'Meetup', '2026-11-01T09:00:00Z', " +
                    "'2026-01-02T00:00:00Z');"
            )
            conn.execSQL("PRAGMA user_version=111;")
        } finally {
            conn.close()
        }
    }

    /**
     * The schema as of version 110: the current tables, with the note table
     * still missing its `deleted_at` tombstone column.
     */
    private fun createVersion110Database(path: String) {
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL(VERSION_106_PLACE_CREATE)
            conn.execSQL(VERSION_110_EVENT_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE)
            conn.execSQL(VERSION_107_AREA_CREATE)
            conn.execSQL(org.btcmap.db.table.preference.CREATE)
            conn.execSQL(VERSION_110_NOTE_CREATE)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_PLACE_ID_CREATED_AT)
            conn.execSQL(org.btcmap.db.table.comment.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_OSM_ID)
            conn.execSQL(org.btcmap.db.table.place.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_UPDATED_AT)
            conn.execSQL(org.btcmap.db.table.event.CREATE_INDEX_BOUNDS)
            conn.execSQL(org.btcmap.db.table.area.CREATE_INDEX_UPDATED_AT)
            conn.execSQL("PRAGMA user_version=110;")
        } finally {
            conn.close()
        }
    }

    private fun areaColumns(conn: SQLiteConnection): List<String> =
        columns(conn, "area")

    private fun noteColumns(conn: SQLiteConnection): List<String> =
        columns(conn, "note")

    private fun eventColumns(conn: SQLiteConnection): List<String> =
        columns(conn, "event")

    private fun placeColumns(conn: SQLiteConnection): List<String> =
        columns(conn, "place")

    private fun columns(conn: SQLiteConnection, table: String): List<String> {
        val names = mutableListOf<String>()
        conn.prepare("SELECT name FROM pragma_table_info('$table');").use {
            while (it.step()) {
                names.add(it.getText(0))
            }
        }
        return names
    }

    private fun hasTable(conn: SQLiteConnection, name: String): Boolean =
        tables(conn).contains(name)

    private fun indexes(conn: SQLiteConnection, table: String): List<String> {
        val names = mutableListOf<String>()
        conn.prepare("SELECT name FROM pragma_index_list('$table');").use {
            while (it.step()) {
                names.add(it.getText(0))
            }
        }
        return names
    }

    private fun tables(conn: SQLiteConnection): List<String> {
        val names = mutableListOf<String>()
        conn.prepare(
            """
            SELECT name FROM sqlite_master
            WHERE type = 'table' AND name NOT LIKE 'sqlite_%'
            ORDER BY name;
            """
        ).use {
            while (it.step()) {
                names.add(it.getText(0))
            }
        }
        return names
    }
}
