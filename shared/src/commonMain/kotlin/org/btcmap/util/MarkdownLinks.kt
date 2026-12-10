package org.btcmap.util

/**
 * An inline markdown link `[label](url)` found in a free-form description.
 * [start] is the index of its opening `[` in the source and [end] is the index
 * just past its closing `)`, so replacing `[start] until [end]` with [label]
 * turns the source into the text a screen draws — or a calendar app stores.
 */
data class MarkdownLink(
    val start: Int,
    val end: Int,
    val label: String,
    val url: String,
)

/**
 * The inline links in [text], in the order they appear.
 *
 * Only `[label](url)` is recognised, which is all the API's descriptions use:
 * styling such as `**bold**` is left as-is rather than half-rendered. A link is
 * skipped, leaving its syntax visible, when it is malformed (an unmatched
 * bracket, a blank label, whitespace inside the target), when it is an image
 * (`![alt](src)`), or when the target is not a scheme a handler can open
 * ([isOpenableUrl]).
 */
fun parseMarkdownLinks(text: String): List<MarkdownLink> {
    val links = mutableListOf<MarkdownLink>()
    var index = 0
    while (index < text.length) {
        // `![alt](src)` is an image, which these descriptions do not have; an
        // image rendered as a link would also leave its `!` behind.
        if (text[index] != '[' || (index > 0 && text[index - 1] == '!')) {
            index++
            continue
        }

        val labelEnd = text.indexOf(']', startIndex = index + 1)
        if (labelEnd < 0) break
        if (labelEnd + 1 >= text.length || text[labelEnd + 1] != '(') {
            index = labelEnd + 1
            continue
        }

        val targetEnd = closingParen(text, labelEnd + 2)
        if (targetEnd < 0) {
            index = labelEnd + 1
            continue
        }

        val label = text.substring(index + 1, labelEnd)
        val url = text.substring(labelEnd + 2, targetEnd)
        if (label.isNotBlank() && isOpenableUrl(url)) {
            links += MarkdownLink(start = index, end = targetEnd + 1, label = label, url = url)
            index = targetEnd + 1
        } else {
            index = labelEnd + 1
        }
    }
    return links
}

/**
 * [text] with every inline markdown link reduced to its label, for places that
 * cannot draw a link: a calendar entry's description, or a share preview.
 */
fun markdownLinksAsText(text: String): String {
    val links = parseMarkdownLinks(text)
    if (links.isEmpty()) return text

    return buildString {
        var cursor = 0
        for (link in links) {
            append(text, cursor, link.start)
            append(link.label)
            cursor = link.end
        }
        append(text, cursor, text.length)
    }
}

/**
 * The index of the `)` closing the link target that starts at [from], counting
 * nested parentheses so a map or wiki URL may carry them unencoded, or -1 when
 * the target never closes.
 */
private fun closingParen(text: String, from: Int): Int {
    var depth = 1
    for (index in from until text.length) {
        when (text[index]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return index
            }
        }
    }
    return -1
}

/**
 * Whether the app's hosts can open [url]: a web address or an email address.
 * Anything else (a `javascript:` or app-specific scheme) would be dropped by
 * the platform's handler at best, so it is not turned into a link.
 */
private fun isOpenableUrl(url: String): Boolean {
    if (url.isBlank() || url.any { it.isWhitespace() }) return false
    val lower = url.lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:")
}
