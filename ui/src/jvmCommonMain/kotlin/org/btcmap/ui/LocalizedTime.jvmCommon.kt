package org.btcmap.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The JVM host's localized formatting. `java.time` has the CLDR data, so the
 * text matches the platform's own date and time pickers.
 */
internal actual fun localizedDate(epochMillis: Long, timeZoneId: String, locale: String): String =
    format(epochMillis, timeZoneId, DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM), locale)

internal actual fun localizedTime(epochMillis: Long, timeZoneId: String, locale: String): String =
    format(epochMillis, timeZoneId, DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT), locale)

internal actual fun localizedDateTime(epochMillis: Long, timeZoneId: String, locale: String): String =
    format(
        epochMillis,
        timeZoneId,
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT),
        locale,
    )

private fun format(
    epochMillis: Long,
    timeZoneId: String,
    formatter: DateTimeFormatter,
    locale: String,
): String = formatter
    .withLocale(Locale.forLanguageTag(locale))
    .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.of(timeZoneId)))
