package org.btcmap.ui.map

/**
 * [hanPinyin] on the browser.
 *
 * jpinyin is plain JVM code. The web target has no Han dictionary yet, so
 * [rubyPinyin] falls back to the plain name without ruby annotation.
 */
internal actual fun hanPinyin(text: String): List<String?> = List(text.length) { null }
