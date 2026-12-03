package org.btcmap.ui

/**
 * The browser's localized formatting through `Intl.DateTimeFormat`, which is
 * the browser's CLDR data. [kind] picks the date, time or combined style.
 */
@JsFun(
    """(millis, timeZoneId, locale, kind) => {
        const options = kind === "date" ? { dateStyle: "medium" }
            : kind === "time" ? { timeStyle: "short" }
            : { dateStyle: "medium", timeStyle: "short" };
        // kotlinx-datetime reports the browser's zone as "SYSTEM"; Intl wants
        // the real IANA id, so leave the zone to the browser in that case.
        if (timeZoneId && timeZoneId !== "SYSTEM") options.timeZone = timeZoneId;
        return new Intl.DateTimeFormat(locale, options).format(new Date(millis));
    }""",
)
private external fun intlFormat(
    millis: Double,
    timeZoneId: String,
    locale: String,
    kind: String,
): String

internal actual fun localizedDate(epochMillis: Long, timeZoneId: String, locale: String): String =
    intlFormat(epochMillis.toDouble(), timeZoneId, locale, "date")

internal actual fun localizedTime(epochMillis: Long, timeZoneId: String, locale: String): String =
    intlFormat(epochMillis.toDouble(), timeZoneId, locale, "time")

internal actual fun localizedDateTime(epochMillis: Long, timeZoneId: String, locale: String): String =
    intlFormat(epochMillis.toDouble(), timeZoneId, locale, "datetime")
