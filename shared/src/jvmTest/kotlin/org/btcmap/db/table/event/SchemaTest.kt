package org.btcmap.db.table.event

import org.junit.Assert.assertEquals
import org.junit.Test

class SchemaTest {
    @Test
    fun name() {
        assertEquals("event", TABLE)
    }

    @Test
    fun columns() {
        assertEquals("id", ID)
        assertEquals("lat", LAT)
        assertEquals("lon", LON)
        assertEquals("name", NAME)
        assertEquals("website", WEBSITE)
        assertEquals("description", DESCRIPTION)
        assertEquals("starts_at", STARTS_AT)
        assertEquals("ends_at", ENDS_AT)
        assertEquals("updated_at", UPDATED_AT)
        assertEquals("deleted_at", DELETED_AT)
    }

    @Test
    fun create() {
        assert(CREATE.contains(TABLE))
        assert(CREATE.contains(ID))
        assert(CREATE.contains(LAT))
        assert(CREATE.contains(LON))
        assert(CREATE.contains(NAME))
        assert(CREATE.contains(WEBSITE))
        assert(CREATE.contains(DESCRIPTION))
        assert(CREATE.contains(STARTS_AT))
        assert(CREATE.contains(ENDS_AT))
        assert(CREATE.contains(UPDATED_AT))
        assert(CREATE.contains(DELETED_AT))
    }
}
