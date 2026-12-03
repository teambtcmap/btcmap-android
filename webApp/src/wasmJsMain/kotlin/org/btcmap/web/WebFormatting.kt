package org.btcmap.web

import kotlin.time.Instant
import org.btcmap.platform.currentLocale

/**
 * The number, date and system-theme helpers the shared labels need on the
 * browser, backed by the browser's own `Intl` data.
 */

@JsFun("(value, digits, locale) => new Intl.NumberFormat(locale, { maximumFractionDigits: digits }).format(value)")
private external fun intlNumber(value: Double, digits: Int, locale: String): String

@JsFun("(millis, locale) => new Intl.DateTimeFormat(locale, { dateStyle: 'medium' }).format(new Date(millis))")
private external fun intlDate(millis: Double, locale: String): String

@JsFun("() => window.matchMedia('(prefers-color-scheme: dark)').matches")
private external fun prefersDark(): Boolean

fun formatNumber(value: Double, maximumFractionDigits: Int): String =
    intlNumber(value, maximumFractionDigits, currentLocale())

/** A feed row's ISO timestamp as a medium date, or the raw text when unparsable. */
fun formatFeedDate(iso: String): String = runCatching {
    intlDate(Instant.parse(iso).toEpochMilliseconds().toDouble(), currentLocale())
}.getOrDefault(iso)

/** Whether the browser currently prefers a dark colour scheme. */
fun systemDarkTheme(): Boolean = prefersDark()
