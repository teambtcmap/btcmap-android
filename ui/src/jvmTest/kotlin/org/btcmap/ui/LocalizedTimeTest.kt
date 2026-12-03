package org.btcmap.ui

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.btcmap.platform.languageOverride

class LocalizedTimeTest {

    @Test
    fun localizedDate_doesNotThrow() {
        localizedDate(Instant.parse("2026-03-15T09:30:00Z").toEpochMilliseconds(), "UTC", "en")
    }

    @Test
    fun localizedDate_usesTheAppLanguageNotTheDeviceLocale() {
        val instant = Instant.parse("2026-03-15T09:30:00Z")
        val previous = languageOverride
        try {
            // The device locale is whatever the test JVM runs under; the app's
            // chosen language must win over it.
            languageOverride = "en"
            val english = instant.localizedDate()

            languageOverride = "ru"
            val russian = instant.localizedDate()

            assertTrue("Mar" in english, "expected an English date, got: $english")
            assertTrue("мар" in russian, "expected a Russian date, got: $russian")
        } finally {
            languageOverride = previous
        }
    }

    @Test
    fun localizedDateTime_usesTheAppLanguage() {
        val instant = Instant.parse("2026-03-15T09:30:00Z")
        val previous = languageOverride
        try {
            languageOverride = "en"
            assertEquals(
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                    .withLocale(Locale.ENGLISH)
                    .format(
                        java.time.Instant.ofEpochMilli(instant.toEpochMilliseconds())
                            .atZone(ZoneId.systemDefault()),
                    ),
                instant.localizedDateTime(),
            )
        } finally {
            languageOverride = previous
        }
    }
}
