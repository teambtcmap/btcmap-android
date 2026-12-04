package org.btcmap.map

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import org.btcmap.db.table.place.Marker
import org.btcmap.db.table.place.MarkerCell

private const val OUTDATED_AFTER_YEARS = 1
private const val ESTIMATED_BYTES_PER_FEATURE = 320
const val MAX_COMMENT_BADGE = 9L
const val MERCHANT_MARKER_IMAGE_PREFIX = "merchant-marker-"
const val EXCHANGE_MARKER_ICON_PREFIX = "marker-icon-"
const val EVENT_MARKER_ICON_NAME = "marker-icon-event"
const val EVENT_ICON = "event"

/** The `kind` property each map feature carries, so one source can tell them apart. */
const val MAP_OBJECT_KIND_MERCHANT = "merchant"
const val MAP_OBJECT_KIND_EVENT = "event"
const val MAP_OBJECT_KIND_EXCHANGE = "exchange"
const val MAP_OBJECT_KIND_NOTE = "note"

fun Marker.isOutdated(now: Instant = Clock.System.now()): Boolean {
    val verifiedAt = verifiedAt
    return verifiedAt == null ||
        verifiedAt < now.minus(DateTimePeriod(years = OUTDATED_AFTER_YEARS), TimeZone.UTC)
}

fun Marker.isBoosted(now: Instant = Clock.System.now()): Boolean {
    return boostedUntil?.let { it > now } == true
}

fun Marker.markerImageName(now: Instant = Clock.System.now()): String {
    return merchantMarkerImageName(
        iconId = icon,
        boosted = isBoosted(now),
        outdated = isOutdated(now),
        comments = comments,
    )
}

fun merchantMarkerImageName(
    iconId: String,
    boosted: Boolean,
    outdated: Boolean,
    comments: Long,
): String {
    val variant = when {
        outdated -> "-outdated"
        boosted -> "-boosted"
        else -> ""
    }
    val badge = when {
        comments <= 0 -> ""
        comments > MAX_COMMENT_BADGE -> "-b9p"
        else -> "-b$comments"
    }
    return "$MERCHANT_MARKER_IMAGE_PREFIX$iconId$variant$badge"
}

fun exchangeMarkerIconImageName(iconId: String): String {
    return "$EXCHANGE_MARKER_ICON_PREFIX$iconId"
}

/**
 * The markers as a GeoJSON collection, one feature per place.
 */
fun Iterable<Marker>.toMarkerGeoJson(
    now: Instant = Clock.System.now(),
    kind: String = MAP_OBJECT_KIND_MERCHANT,
): String {
    val sizeHint = if (this is Collection<*>) size else 0
    val sb = StringBuilder(sizeHint * ESTIMATED_BYTES_PER_FEATURE + 64)

    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    forEachIndexed { index, place ->
        if (index > 0) sb.append(',')
        sb.appendMarkerFeature(place, kind, now)
    }
    sb.append("]}")

    return sb.toString()
}
