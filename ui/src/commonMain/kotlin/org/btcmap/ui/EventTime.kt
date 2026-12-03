package org.btcmap.ui

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * An event's date and time text: [start] always, [end] only when the event
 * spans more than one day. A same-day range is folded into [start] by the
 * host's [dateRange] format, and an open-ended event has no [end].
 */
internal data class EventTimeText(val start: String, val end: String?)

/**
 * Formats an event's time the way every event surface shows it: one
 * "date, start - end" line for a same-day event, only the start's date and time
 * when the end is open, and two lines when it spans days. [dateRange] is the
 * host's localized same-day format, shared by the event, review and my-events
 * screens.
 */
internal fun eventTimeText(
    startsAt: Instant,
    endsAt: Instant?,
    dateRange: (date: String, start: String, end: String) -> String,
): EventTimeText {
    val zone = TimeZone.currentSystemDefault()

    return if (endsAt == null) {
        EventTimeText(startsAt.localizedDateTime(), null)
    } else if (startsAt.toLocalDateTime(zone).date == endsAt.toLocalDateTime(zone).date) {
        EventTimeText(
            dateRange(
                startsAt.localizedDate(),
                startsAt.localizedTime(),
                endsAt.localizedTime(),
            ),
            null,
        )
    } else {
        EventTimeText(
            startsAt.localizedDateTime(),
            endsAt.localizedDateTime(),
        )
    }
}

/** Parses the floating local date-time a duplicate pre-fill carries, or null. */
fun String.toLocalDateTimeOrNull(): LocalDateTime? =
    runCatching { LocalDateTime.parse(this) }.getOrNull()

/**
 * The device-zone wall-clock time of this instant. The event screen and the
 * map's event sheet display times in that zone, so the edit form is seeded with
 * it too.
 */
fun Instant.toDeviceLocalDateTime(): LocalDateTime =
    toLocalDateTime(TimeZone.currentSystemDefault())

/**
 * An event form's floating wall-clock time as the absolute RFC 3339 timestamp
 * the edit endpoint takes, resolved in the device zone. Resolution in the zone
 * the form was seeded with keeps an untouched time at the same instant; asking
 * the server to infer the zone from the coordinates (`timezone=auto`, as a
 * create does) would move a remote event across zones.
 */
fun String.toDeviceApiTimestamp(): String =
    LocalDateTime.parse(this).toInstant(TimeZone.currentSystemDefault()).toString()
