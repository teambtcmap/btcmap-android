package org.btcmap.event

import kotlin.time.Clock
import kotlin.time.Instant

import org.btcmap.db.table.event.Event
import org.btcmap.util.markdownLinksAsText

/**
 * The event as an iCalendar document (RFC 5545), the file the calendar apps on
 * the desktop and in the browser open from "Add to calendar".
 *
 * Times travel as UTC instants: the event's own zone is not part of the cached
 * model, and a UTC value is what every calendar resolves to the same instant in
 * the user's zone. An event without an end time carries no `DTEND`: the app
 * importing it then picks its own default, rather than the file inventing a
 * duration the submitter never gave.
 *
 * [now] stamps the document (`DTSTAMP`); tests pin it, callers take the clock.
 */
fun Event.toIcs(now: Instant = Clock.System.now()): String {
    val lines = buildList {
        add("BEGIN:VCALENDAR")
        add("VERSION:2.0")
        add("PRODID:-//BTC Map//BTC Map//EN")
        add("CALSCALE:GREGORIAN")
        add("METHOD:PUBLISH")
        add("BEGIN:VEVENT")
        // Stable per event, so a second import updates the same entry.
        add("UID:event-$id@btcmap.org")
        add("DTSTAMP:${now.icsTimestamp()}")
        add("DTSTART:${startsAt.icsTimestamp()}")
        endsAt?.let { add("DTEND:${it.icsTimestamp()}") }
        add("SUMMARY:${name.escapeText()}")
        // Calendar apps draw text, so the description's markdown links are
        // reduced to their labels instead of arriving as raw syntax.
        description?.takeIf { it.isNotBlank() }?.let {
            add("DESCRIPTION:${markdownLinksAsText(it).escapeText()}")
        }
        add("LOCATION:$lat,$lon".escapeTextValueOnly())
        add("GEO:$lat;$lon")
        displayWebsite?.let { add("URL:$it") }
        add("END:VEVENT")
        add("END:VCALENDAR")
    }

    return lines.joinToString(separator = "\r\n", postfix = "\r\n") { it.foldLine() }
}

/** The file name an "Add to calendar" download uses, stable per event. */
fun Event.calendarFileName(): String = "btc-map-event-$id.ics"

/** RFC 5545's date-time form for an instant: `20261214T190000Z`. */
private fun Instant.icsTimestamp(): String =
    toString()
        .substringBefore('.')
        .removeSuffix("Z")
        .replace("-", "")
        .replace(":", "") + "Z"

/** A TEXT value: backslash, semicolon, comma and newlines carry meaning. */
private fun String.escapeText(): String = buildString(length) {
    for (character in this@escapeText) {
        when (character) {
            '\\' -> append("\\\\")
            ';' -> append("\\;")
            ',' -> append("\\,")
            '\n' -> append("\\n")
            // A CRLF becomes the single `\n` escape through its LF half.
            '\r' -> Unit
            else -> append(character)
        }
    }
}

/** [this] as a property value: everything after the first colon is TEXT. */
private fun String.escapeTextValueOnly(): String {
    val colon = indexOf(':')
    if (colon < 0) return this
    return "${substring(0, colon + 1)}${substring(colon + 1).escapeText()}"
}

/**
 * Folds [this] so no line exceeds the 75 octets RFC 5545 allows: continuation
 * lines start with a single space, which counts toward their length. Folding by
 * octets rather than characters keeps multi-byte text intact, and a surrogate
 * pair is never split across the fold.
 */
private fun String.foldLine(): String {
    val maxOctets = 75
    if (encodeToByteArray().size <= maxOctets) return this

    val out = StringBuilder(length + length / 60 * 3)
    var octets = 0
    var limit = maxOctets
    var index = 0
    while (index < length) {
        val step = if (
            index + 1 < length &&
            this[index].isHighSurrogate() &&
            this[index + 1].isLowSurrogate()
        ) {
            2
        } else {
            1
        }
        val piece = substring(index, index + step)
        val size = piece.encodeToByteArray().size
        if (octets + size > limit) {
            out.append("\r\n ")
            octets = 0
            // The continuation's leading space is part of its length.
            limit = maxOctets - 1
        }
        out.append(piece)
        octets += size
        index += step
    }
    return out.toString()
}
