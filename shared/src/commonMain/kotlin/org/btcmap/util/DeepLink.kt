package org.btcmap.util

import io.ktor.http.Url

private val DEEP_LINK_HOSTS = setOf("btcmap.org", "app.btcmap.org")
private const val MERCHANT_PATH_SEGMENT = "merchant"
private const val EVENT_PATH_SEGMENT = "event"
private const val EVENTS_PATH_SEGMENT = "events"

sealed interface DeepLink {
    data class Place(val id: Long) : DeepLink
    data class Event(val id: Long) : DeepLink
}

/**
 * Parses a btcmap.org or app.btcmap.org URL, such as
 * `https://btcmap.org/merchant/6556` or `https://app.btcmap.org/events/5`.
 */
fun Url.deepLink(): DeepLink? {
    if (host !in DEEP_LINK_HOSTS) return null

    return deepLinkForSegments(pathSegments)
}

/**
 * Parses a URL path on its own, without a host. The web host only knows the
 * path it is served from (the browser's `location.pathname`), and resolving a
 * link there must not depend on which host name the site was reached by.
 */
fun deepLinkForPath(path: String): DeepLink? = deepLinkForSegments(path.split('/'))

private fun deepLinkForSegments(segments: List<String>): DeepLink? {
    val parts = segments.filter { it.isNotEmpty() }
    if (parts.size != 2) return null

    val id = parts[1].toLongOrNull() ?: return null

    return when (parts[0]) {
        MERCHANT_PATH_SEGMENT -> DeepLink.Place(id)
        EVENT_PATH_SEGMENT, EVENTS_PATH_SEGMENT -> DeepLink.Event(id)
        else -> null
    }
}
