package org.btcmap.event

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.btcmap.db.table.event.Event
import org.btcmap.util.toUrl
import kotlin.time.Instant

/**
 * The add-event form submits `https://btcmap.org` for an empty website, because
 * the endpoint requires the field; that placeholder is not the event's page.
 */
class EventWebsiteTest {

    private fun event(website: String?) = Event(
        id = 1L,
        lat = 1.0,
        lon = 2.0,
        name = "Meetup",
        website = website?.toUrl(),
        startsAt = Instant.parse("2026-11-01T09:00:00Z"),
        endsAt = null,
    )

    @Test
    fun hidesThePlaceholder() {
        assertNull(event("https://btcmap.org").displayWebsite)
    }

    @Test
    fun hidesItWithATrailingSlash() {
        assertNull(event("https://btcmap.org/").displayWebsite)
    }

    @Test
    fun hidesItWhateverTheCase() {
        assertNull(event("HTTPS://BTCMAP.ORG").displayWebsite)
    }

    @Test
    fun keepsARealPage() {
        assertEquals(
            "https://example.com/meetup",
            event("https://example.com/meetup").displayWebsite.toString(),
        )
    }

    @Test
    fun keepsADeeperAddressOnTheProjectSite() {
        assertEquals(
            "https://btcmap.org/community/grand-paris",
            event("https://btcmap.org/community/grand-paris").displayWebsite.toString(),
        )
    }

    @Test
    fun keepsAnAbsentWebsiteAbsent() {
        assertNull(event(null).displayWebsite)
    }
}
