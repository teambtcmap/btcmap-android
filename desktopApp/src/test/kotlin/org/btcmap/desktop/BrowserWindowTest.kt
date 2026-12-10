package org.btcmap.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The parts of the browser-focus helper that do not need a KWin session: the
 * script it loads and the way its replies are read.
 */
class BrowserWindowTest {

    @Test
    fun parseScriptId_readsBothCliReplies() {
        // gdbus prints the reply as a tuple; qdbus prints the bare number.
        assertEquals(5, parseScriptId("(5,)\n"))
        assertEquals(5, parseScriptId("5"))
        assertEquals(0, parseScriptId("(0,)"))
    }

    @Test
    fun parseScriptId_rejectsMissingOrFailedReplies() {
        assertNull(parseScriptId(null))
        assertNull(parseScriptId(""))
        assertNull(parseScriptId("Error: no such method"))
        assertNull(parseScriptId("(-1,)"))
    }

    @Test
    fun raiseScript_matchesEitherWindowIdentifier() {
        val script = raiseScript("firefox")

        assertTrue(script.contains("""var target = "firefox";"""))
        assertTrue(script.contains("window.desktopFileName === target"))
        assertTrue(script.contains("window.resourceClass === target"))
        // Focuses the topmost match, then waits for a window the click creates.
        assertTrue(script.contains("workspace.stackingOrder"))
        assertTrue(script.contains("workspace.windowAdded.connect"))
    }

    @Test
    fun raiseScript_escapesTheTargetIntoAStringLiteral() {
        val script = raiseScript("""a"b\c""")

        assertTrue(script.contains("""var target = "a\"b\\c";"""))
    }
}
