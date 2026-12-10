package org.btcmap.ui

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The annotated text the event screens draw: markdown links become their labels,
 * and each label carries the link annotation that opens its target.
 *
 * The parser itself is shared and covered by `org.btcmap.util.MarkdownLinksTest`.
 */
class MarkdownLinksTest {

    private val linkStyles = TextLinkStyles(
        style = SpanStyle(textDecoration = TextDecoration.Underline),
    )

    /** The description cached for the Dec 14 2026 Bangtao event. */
    private val bangtao = "Join us for the Bangtao Bitcoin Meetup on December 14, 2026, " +
        "starting at 19:00 at [Taste Bar & Restaurant]" +
        "(https://www.google.com/maps/place/Taste+Bar+%26+Restaurant/@7.9853408,98.2988352," +
        "1285m/data=!3m2!1e3!4b1!4m6!3m5!1s0x305039dd90284865:0x40a1d79d9662f5f3!8m2!3d7." +
        "9853408!4d98.3014101!16s%2Fg%2F11cs6c35nw?entry=ttu) in Bangtao, whether you're a " +
        "seasoned Bitcoiner or a curious beginner.\n\nWe look forward to seeing you there!"

    @Test
    fun annotated_replacesTheSyntaxWithTheLabel() {
        val annotated = annotatedDescription(bangtao, linkStyles, onOpenUrl = {})

        assertTrue(annotated.text.contains("at Taste Bar & Restaurant in Bangtao"))
        assertTrue(!annotated.text.contains("](https://"))
        assertTrue(!annotated.text.contains("google.com"))
    }

    @Test
    fun annotated_linksTheLabelToItsTarget() {
        var opened: String? = null
        val annotated = annotatedDescription("say [hi](https://example.com)", linkStyles) {
            opened = it
        }

        val link = annotated.getLinkAnnotations(0, annotated.text.length).single()
        val annotation = link.item as LinkAnnotation.Url
        assertEquals("https://example.com", annotation.url)
        assertEquals("hi", annotated.text.substring(link.start, link.end))

        // What Compose does when the label is tapped: the annotation carries the
        // handler, so the screen never has to recover the target from the text.
        annotation.linkInteractionListener?.onClick(annotation)
        assertEquals("https://example.com", opened)
    }

    @Test
    fun annotated_withoutACallbackKeepsTheLabelButDropsTheLink() {
        val annotated = annotatedDescription("say [hi](https://example.com)", linkStyles, null)

        assertEquals("say hi", annotated.text)
        assertTrue(annotated.getLinkAnnotations(0, annotated.text.length).isEmpty())
    }

    @Test
    fun annotated_textWithoutLinksIsUnchanged() {
        val annotated = annotatedDescription("just a meetup", linkStyles) {}

        assertEquals("just a meetup", annotated.text)
        assertTrue(annotated.getLinkAnnotations(0, annotated.text.length).isEmpty())
    }

    @Test
    fun annotated_keepsUnsupportedMarkdownVisible() {
        // Bold is not rendered, so its syntax stays rather than half-applying.
        val annotated = annotatedDescription("**big** news", linkStyles) {}

        assertEquals("**big** news", annotated.text)
        assertTrue(annotated.getLinkAnnotations(0, annotated.text.length).isEmpty())
    }
}
