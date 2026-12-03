package org.btcmap.ui.map

import androidx.compose.ui.unit.dp
import org.maplibre.compose.map.MapUiOptions

/** The browser keeps the default render mode. */
internal actual fun platformMapUiOptions(): MapUiOptions = MapUiOptions.Standard

/** The browser has no system inset; match the desktop's Material 3 margin. */
internal actual val mapSearchBarMargin = 24.dp
