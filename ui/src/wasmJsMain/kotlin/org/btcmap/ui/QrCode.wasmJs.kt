package org.btcmap.ui

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint

/**
 * [qrBitmap] on the browser.
 *
 * ZXing is plain JVM code, so this target cannot use it. A pure-Kotlin QR
 * encoder (or a wasm-capable library such as qrose) still has to be chosen;
 * until then the invoice sheet gets the white quiet zone only.
 */
actual fun qrBitmap(text: String, size: Int): ImageBitmap {
    val bitmap = ImageBitmap(size, size)
    Canvas(bitmap).drawRect(
        left = 0f,
        top = 0f,
        right = size.toFloat(),
        bottom = size.toFloat(),
        paint = Paint().apply { color = Color.White },
    )
    return bitmap
}
