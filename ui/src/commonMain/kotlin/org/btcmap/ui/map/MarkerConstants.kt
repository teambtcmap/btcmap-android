package org.btcmap.ui.map

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** The style image id the plain pin is registered under. */
const val MARKER_PIN_IMAGE_ID = "btcmap-marker"

/**
 * The style image id an event's pin is registered under. Events wear the
 * boosted marker colours so they stand out from places and exchanges.
 */
const val EVENT_PIN_IMAGE_ID = "btcmap-event-marker"

/**
 * The style image id the cluster bubble is registered under. A circle layer
 * draws a hard, stair-stepped edge on this backend, so the bubble is a bitmap
 * like the pins, which is antialiased by the same renderer.
 */
const val CLUSTER_BUBBLE_IMAGE_ID = "btcmap-cluster-bubble"

/** The cluster bubble's radius in dp, shared by the bitmap and its layout. */
const val CLUSTER_BUBBLE_RADIUS_DP = 23f

/**
 * The style image id a personal note's pin is registered under, one image per
 * note icon: [noteMarkerImageName] appends the icon name.
 */
const val NOTE_MARKER_IMAGE_PREFIX = "btcmap-note-marker-"

/** The style image id a note's pin carrying [icon] is registered under. */
fun noteMarkerImageName(icon: String): String = "$NOTE_MARKER_IMAGE_PREFIX$icon"

/**
 * Opacity of an outdated marker's glyph, matching the alpha the Views marker
 * builder gave it.
 */
const val OUTDATED_ICON_ALPHA = 0.6f

/**
 * How far a count badge is nudged in from its button's top-end corner, so it
 * hugs the button rather than hanging off it. Shared by the area chip badges and
 * the review queue badge so they sit identically.
 */
val MAP_BADGE_OFFSET = DpOffset(x = (-4).dp, y = 4.dp)
