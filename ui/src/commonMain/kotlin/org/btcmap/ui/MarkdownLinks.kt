package org.btcmap.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import org.btcmap.util.parseMarkdownLinks

/**
 * [text] as the screen draws it: every markdown link is shown as its label, and
 * the label carries a link annotation that calls [onOpenUrl] with its target.
 * Without a callback the labels stay plain text, matching the website row, which
 * is only tappable when its host offers to open it. Text without links comes
 * back unchanged.
 */
internal fun annotatedDescription(
    text: String,
    linkStyles: TextLinkStyles,
    onOpenUrl: ((String) -> Unit)?,
): AnnotatedString {
    val links = parseMarkdownLinks(text)
    if (links.isEmpty()) return AnnotatedString(text)

    return buildAnnotatedString {
        var cursor = 0
        for (link in links) {
            append(text, cursor, link.start)
            val labelStart = length
            append(link.label)
            if (onOpenUrl != null) {
                addLink(
                    LinkAnnotation.Url(
                        url = link.url,
                        styles = linkStyles,
                        linkInteractionListener = UrlListener(link.url, onOpenUrl),
                    ),
                    labelStart,
                    length,
                )
            }
            cursor = link.end
        }
        append(text, cursor, text.length)
    }
}

/**
 * Opens a link's target through the screen's callback. Compose only calls this
 * for the link it belongs to; the target travels with it so the callback does
 * not have to be recovered from the annotation.
 */
private class UrlListener(
    private val url: String,
    private val onOpenUrl: (String) -> Unit,
) : LinkInteractionListener {
    override fun onClick(link: LinkAnnotation) = onOpenUrl(url)
}

/**
 * [description] as the event screens draw it, with its markdown links rendered
 * as tappable labels in the theme's link colour. The callback is read at click
 * time, so the rendered text survives recomposition and keeps working when the
 * host replaces its handler.
 */
@Composable
fun descriptionWithLinks(
    description: String,
    onOpenUrl: ((String) -> Unit)?,
): AnnotatedString {
    val currentOnOpenUrl = rememberUpdatedState(onOpenUrl)
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.secondary,
            textDecoration = TextDecoration.Underline,
        ),
    )
    // Keyed on whether there is a handler as well as on the text: a screen
    // without one draws the labels as plain text, not as links that go nowhere.
    return remember(description, linkStyles, onOpenUrl != null) {
        if (onOpenUrl == null) {
            annotatedDescription(description, linkStyles, onOpenUrl = null)
        } else {
            annotatedDescription(description, linkStyles) { url ->
                currentOnOpenUrl.value?.invoke(url)
            }
        }
    }
}
