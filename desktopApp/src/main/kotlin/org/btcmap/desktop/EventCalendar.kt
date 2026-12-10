package org.btcmap.desktop

import java.awt.Desktop
import java.io.File
import org.btcmap.db.table.event.Event
import org.btcmap.event.calendarFileName
import org.btcmap.event.toIcs

/**
 * Hands the event to the desktop's calendar.
 *
 * The desktop has no "insert event" protocol, so the event is written as an
 * `.ics` file and opened with whichever application is registered for
 * `text/calendar` — the same file a shared event link would produce. The file
 * lives in the temp directory and is removed when the app exits.
 *
 * Best effort: a session without a calendar app reports the failure, as opening
 * any other link does.
 */
internal fun openEventInCalendar(event: Event) {
    val file = runCatching {
        File.createTempFile("btc-map-", "-${event.calendarFileName()}").apply {
            writeText(event.toIcs())
            deleteOnExit()
        }
    }.getOrElse {
        println("desktop: could not write the event's calendar file: ${it.message}")
        return
    }

    println("desktop: opening ${file.absolutePath} in the calendar")
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(file)
            return
        }
    } catch (t: Throwable) {
        // No handler for text/calendar; fall through to xdg-open.
    }
    try {
        ProcessBuilder("xdg-open", file.absolutePath).start()
    } catch (t: Throwable) {
        println("desktop: could not open ${file.absolutePath}: ${t.message}")
    }
}
