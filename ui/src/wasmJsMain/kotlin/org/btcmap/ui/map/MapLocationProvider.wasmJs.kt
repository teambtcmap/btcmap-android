package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import org.maplibre.compose.location.LocationProvider
import org.maplibre.compose.location.LocationRequest
import org.maplibre.compose.location.rememberDefaultLocationProvider

/** The browser uses the library's default provider, backed by the Geolocation API. */
@Composable
internal actual fun rememberLocationProvider(): LocationProvider = rememberDefaultLocationProvider()

/** The Geolocation API applies the standard request's intervals natively. */
internal actual fun platformLocationRequest(): LocationRequest = LocationRequest.Standard
