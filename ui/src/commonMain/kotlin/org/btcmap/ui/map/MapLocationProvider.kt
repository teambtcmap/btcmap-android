package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import org.maplibre.compose.location.LocationProvider
import org.maplibre.compose.location.LocationRequest

/**
 * The platform's own location provider, wrapped where the platform needs it.
 *
 * Android and the non-Linux desktops use the default provider as-is. Linux
 * desktop wraps it so the location button works around the XDG portal's
 * permission probe (see the JVM actual).
 */
@Composable
internal expect fun rememberLocationProvider(): LocationProvider

/**
 * The request the map asks [rememberLocationProvider] for.
 *
 * Only the Linux desktop differs: its portal drops every fix a non-zero minimum
 * interval asks it to throttle, and that includes the first one on a machine
 * whose only source is a one-shot IP lookup (see the JVM actual).
 */
internal expect fun platformLocationRequest(): LocationRequest
