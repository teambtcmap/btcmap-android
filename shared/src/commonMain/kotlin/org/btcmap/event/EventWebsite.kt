package org.btcmap.event

import io.ktor.http.Url
import org.btcmap.db.table.event.Event

/**
 * The address the add-event form sends when the submitter leaves the website
 * empty: the endpoint requires the field, so a link to the project's own site
 * stands in for "no page". Event pages and calendar entries hide it, since it
 * would send a visitor to BTC Map instead of the event.
 */
private const val PLACEHOLDER_WEBSITE = "https://btcmap.org"

/**
 * The event's own page, or null when the API only holds the submitter's
 * placeholder. Everything that shows or hands over the event's website should
 * read this rather than [Event.website].
 */
val Event.displayWebsite: Url?
    get() = website.withoutEventWebsitePlaceholder()

/**
 * [this] unless it is the submission placeholder. The review queue's
 * [org.btcmap.api.EventWithStatus] carries a bare [Url] rather than an [Event],
 * so the check is available on its own too.
 */
fun Url?.withoutEventWebsitePlaceholder(): Url? =
    this?.takeIf { !it.isEventWebsitePlaceholder() }

/**
 * Whether this is the placeholder the add-event form submits for an empty
 * website. Only the bare site counts: a deeper link on btcmap.org is a real
 * address the submitter chose.
 */
fun Url.isEventWebsitePlaceholder(): Boolean =
    toString().trimEnd('/').equals(PLACEHOLDER_WEBSITE, ignoreCase = true)
