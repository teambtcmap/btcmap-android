package org.btcmap.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The inline markdown parser shared by the event screen (which draws the links)
 * and the calendar hand-off (which needs the text without them).
 */
class MarkdownLinksTest {

    /** The description cached for the Dec 14 2026 Bangtao event. */
    private val bangtao = "Join us for the Bangtao Bitcoin Meetup on December 14, 2026, " +
        "starting at 19:00 at [Taste Bar & Restaurant]" +
        "(https://www.google.com/maps/place/Taste+Bar+%26+Restaurant/@7.9853408,98.2988352," +
        "1285m/data=!3m2!1e3!4b1!4m6!3m5!1s0x305039dd90284865:0x40a1d79d9662f5f3!8m2!3d7." +
        "9853408!4d98.3014101!16s%2Fg%2F11cs6c35nw?entry=ttu) in Bangtao, whether you're a " +
        "seasoned Bitcoiner or a curious beginner.\n\nWe look forward to seeing you there!"

    @Test
    fun parse_findsTheInlineLinkInTheRealDescription() {
        val link = parseMarkdownLinks(bangtao).single()

        assertEquals("Taste Bar & Restaurant", link.label)
        assertTrue(link.url.startsWith("https://www.google.com/maps/place/"))
        val source = bangtao.substring(link.start, link.end)
        assertTrue(source.startsWith("[Taste Bar & Restaurant]("))
        assertTrue(source.endsWith(")"))
    }

    @Test
    fun parse_findsEveryLinkInOrder() {
        val links = parseMarkdownLinks("a [one](https://one.example) b [two](http://two.example)")

        assertEquals(listOf("one", "two"), links.map { it.label })
        assertEquals(listOf("https://one.example", "http://two.example"), links.map { it.url })
    }

    @Test
    fun parse_keepsParenthesesInsideTheTarget() {
        val text = "see [Bitcoin (disambiguation)]" +
            "(https://en.wikipedia.org/wiki/Bitcoin_(disambiguation)) now"

        val link = parseMarkdownLinks(text).single()

        assertEquals("Bitcoin (disambiguation)", link.label)
        assertEquals(
            "https://en.wikipedia.org/wiki/Bitcoin_(disambiguation)",
            link.url,
        )
        assertEquals(" now", text.substring(link.end))
    }

    @Test
    fun parse_acceptsMailtoLinks() {
        val link = parseMarkdownLinks("[write us](mailto:hi@example.com)").single()

        assertEquals("mailto:hi@example.com", link.url)
    }

    @Test
    fun parse_leavesImagesAlone() {
        assertTrue(parseMarkdownLinks("![map](https://example.com/map.png)").isEmpty())
        assertTrue(parseMarkdownLinks("logo ![map](https://example.com/m.png) here").isEmpty())
    }

    @Test
    fun parse_skipsTargetsTheAppCannotOpen() {
        assertTrue(parseMarkdownLinks("[click](javascript:alert(1))").isEmpty())
        assertTrue(parseMarkdownLinks("[files](ftp://example.com/share)").isEmpty())
        assertTrue(parseMarkdownLinks("[app](io.btcmap.app://events/1)").isEmpty())
    }

    @Test
    fun parse_skipsMalformedLinks() {
        assertTrue(parseMarkdownLinks("[missing bracket(https://example.com)").isEmpty())
        assertTrue(parseMarkdownLinks("[no target] (https://example.com)").isEmpty())
        assertTrue(parseMarkdownLinks("[unclosed](https://example.com").isEmpty())
        assertTrue(parseMarkdownLinks("[](https://example.com)").isEmpty())
        assertTrue(parseMarkdownLinks("[space](https://example.com/a b)").isEmpty())
    }

    @Test
    fun asText_reducesLinksToTheirLabels() {
        assertEquals(
            "Join us at Taste Bar & Restaurant in Bangtao.",
            markdownLinksAsText("Join us at [Taste Bar & Restaurant](https://example.com/t) in Bangtao."),
        )
    }

    @Test
    fun asText_leavesEverythingElseAlone() {
        assertEquals("**big** news", markdownLinksAsText("**big** news"))

        val text = markdownLinksAsText(bangtao)
        assertTrue(text.contains("at Taste Bar & Restaurant in Bangtao"))
        assertTrue(!text.contains("]("))
        assertTrue(!text.contains("https://www.google.com"))
    }
}
