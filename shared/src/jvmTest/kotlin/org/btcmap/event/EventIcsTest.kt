package org.btcmap.event

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant
import org.btcmap.db.table.event.Event
import org.btcmap.util.toUrl

/**
 * The iCalendar document the "Add to calendar" button hands to a calendar app:
 * a stable UID, UTC timestamps, escaped text and RFC 5545 folding.
 */
class EventIcsTest {

    private val now = Instant.parse("2026-12-10T08:00:00Z")

    private val event = Event(
        id = 193,
        lat = 7.9853408,
        lon = 98.3014101,
        name = "Bangtao Bitcoin Meetup",
        website = "https://example.com/bangtao".toUrl(),
        startsAt = Instant.parse("2026-12-14T12:00:00Z"),
        endsAt = Instant.parse("2026-12-14T14:00:00Z"),
        description = "Meet us at [Taste Bar & Restaurant](https://example.com/taste), all welcome.",
    )

    private fun Event.icsLines(): List<String> =
        toIcs(now).removeSuffix("\r\n").split("\r\n")

    @Test
    fun writesTheCalendarAndTheEvent() {
        val lines = event.icsLines()

        assertEquals("BEGIN:VCALENDAR", lines.first())
        assertEquals("END:VCALENDAR", lines.last())
        assertTrue(lines.contains("BEGIN:VEVENT"))
        assertTrue(lines.contains("END:VEVENT"))
        assertEquals("VERSION:2.0", lines[1])
        assertEquals("UID:event-193@btcmap.org", lines.single { it.startsWith("UID:") })
        assertEquals("DTSTAMP:20261210T080000Z", lines.single { it.startsWith("DTSTAMP:") })
        assertEquals("DTSTART:20261214T120000Z", lines.single { it.startsWith("DTSTART:") })
        assertEquals("DTEND:20261214T140000Z", lines.single { it.startsWith("DTEND:") })
        assertEquals("SUMMARY:Bangtao Bitcoin Meetup", lines.single { it.startsWith("SUMMARY:") })
    }

    @Test
    fun usesUtcAndTheStandardForm() {
        val late = event.copy(
            startsAt = Instant.parse("2026-12-14T19:30:45+07:00"),
            endsAt = null,
        )

        assertEquals(
            "DTSTART:20261214T123045Z",
            late.icsLines().single { it.startsWith("DTSTART:") },
        )
    }

    @Test
    fun anEventWithoutAnEndCarriesNoEndTime() {
        val openEnded = event.copy(endsAt = null)

        val lines = openEnded.icsLines()

        assertTrue(lines.none { it.startsWith("DTEND:") })
        assertEquals(
            "DTSTART:20261214T120000Z",
            lines.single { it.startsWith("DTSTART:") },
        )
    }

    @Test
    fun escapesTextValues() {
        val quirky = event.copy(
            name = "Meetup; with, commas\\slashes",
            description = "Line one\nline two",
        )

        val lines = quirky.icsLines()

        assertEquals(
            """SUMMARY:Meetup\; with\, commas\\slashes""",
            lines.single { it.startsWith("SUMMARY:") },
        )
        assertEquals(
            """DESCRIPTION:Line one\nline two""",
            lines.single { it.startsWith("DESCRIPTION:") },
        )
    }

    @Test
    fun reducesMarkdownLinksInTheDescription() {
        val description = event.icsLines().single { it.startsWith("DESCRIPTION:") }

        assertTrue(description.contains("Taste Bar & Restaurant"))
        assertTrue(!description.contains("]("))
        assertTrue(!description.contains("example.com"))
    }

    @Test
    fun pointsAtThePlaceAndTheWebsite() {
        val lines = event.icsLines()

        assertEquals("GEO:7.9853408;98.3014101", lines.single { it.startsWith("GEO:") })
        assertEquals("LOCATION:7.9853408\\,98.3014101", lines.single { it.startsWith("LOCATION:") })
        assertEquals("URL:https://example.com/bangtao", lines.single { it.startsWith("URL:") })
    }

    @Test
    fun omitsThePlaceholderWebsite() {
        val placeholder = event.copy(website = "https://btcmap.org".toUrl())

        assertTrue(placeholder.icsLines().none { it.startsWith("URL:") })
    }

    @Test
    fun foldsLongLinesAtSeventyFiveOctets() {
        val long = event.copy(description = "word ".repeat(80).trim())

        val lines = long.toIcs(now).removeSuffix("\r\n").split("\r\n")

        for (line in lines) {
            assertTrue(
                "line is ${line.encodeToByteArray().size} octets: $line",
                line.encodeToByteArray().size <= 75,
            )
        }
        // Continuation lines carry the leading space RFC 5545 strips on reading.
        assertTrue(lines.any { it.startsWith(" ") })

        val unfolded = lines
            .foldIndexed(mutableListOf<String>()) { index, acc, line ->
                if (index > 0 && line.startsWith(" ")) {
                    acc[acc.lastIndex] += line.substring(1)
                } else {
                    acc += line
                }
                acc
            }
            .single { it.startsWith("DESCRIPTION:") }
        assertEquals("DESCRIPTION:${"word ".repeat(80).trim()}", unfolded)
    }

    @Test
    fun usesCrlfLineEndings() {
        val ics = event.toIcs(now)

        assertTrue(ics.endsWith("\r\n"))
        assertTrue(!Regex("(?<!\r)\n").containsMatchIn(ics))
    }

    @Test
    fun namesTheFileAfterTheEvent() {
        assertEquals("btc-map-event-193.ics", event.calendarFileName())
    }
}
