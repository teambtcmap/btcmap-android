package org.btcmap.ui

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Encodes [text] as a QR code in an [ImageBitmap] of [size] pixels, black on
 * white with a one-module quiet zone.
 *
 * The Android and desktop hosts render the same code through ZXing, which is
 * plain JVM code; the web target has its own implementation.
 */
expect fun qrBitmap(text: String, size: Int): ImageBitmap
