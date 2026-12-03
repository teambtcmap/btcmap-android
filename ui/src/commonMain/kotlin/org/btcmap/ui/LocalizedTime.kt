package org.btcmap.ui

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.btcmap.platform.currentLocale

/**
 * Localized date and time text for the screens: a medium date, a short time,
 * or both, rendered in [timeZoneId] and the app's chosen language rather than
 * the device's — an English app on a Russian device must not show a Russian
 * date.
 *
 * The JVM host formats with `java.time`; the browser uses the `Intl` API. Both
 * take an epoch millisecond and an IANA zone id, so they stay platform-neutral
 * here.
 */
internal expect fun localizedDate(epochMillis: Long, timeZoneId: String, locale: String): String

internal expect fun localizedTime(epochMillis: Long, timeZoneId: String, locale: String): String

internal expect fun localizedDateTime(epochMillis: Long, timeZoneId: String, locale: String): String

/** The device zone's id, the zone the screens display instants in. */
internal fun deviceTimeZoneId(): String = TimeZone.currentSystemDefault().id

/** [this] as a medium date in the device zone and the app's language. */
internal fun Instant.localizedDate(): String =
    localizedDate(toEpochMilliseconds(), deviceTimeZoneId(), currentLocale())

/** [this] as a short time in the device zone and the app's language. */
internal fun Instant.localizedTime(): String =
    localizedTime(toEpochMilliseconds(), deviceTimeZoneId(), currentLocale())

/** [this] as a medium date and short time in the device zone and the app's language. */
internal fun Instant.localizedDateTime(): String =
    localizedDateTime(toEpochMilliseconds(), deviceTimeZoneId(), currentLocale())

/**
 * A floating wall-clock time (an event's local time, with no zone of its own)
 * as a medium date and short time. It is read in UTC so the text shows exactly
 * the wall-clock value the event carries.
 */
internal fun LocalDateTime.localizedDateTime(): String =
    localizedDateTime(toInstant(TimeZone.UTC).toEpochMilliseconds(), "UTC", currentLocale())
