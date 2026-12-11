package org.btcmap.ui

import org.maplibre.compose.location.LocationBackendAvailability
import org.maplibre.compose.location.LocationTrackingStatus
import org.maplibre.compose.location.LocationUnavailableReason

/** Why the map could not show the user's location. */
internal sealed interface LocationFailure {
    /** The system answered and refused the app. */
    data object PermissionDenied : LocationFailure

    /** The system's location services are switched off. */
    data object ServicesDisabled : LocationFailure

    /** The system's location service did not answer. */
    data object ServiceUnavailable : LocationFailure

    /** The device has no location provider the app can use. */
    data object Unsupported : LocationFailure

    /** The service took the request but never delivered a fix. */
    data object NoFix : LocationFailure

    /** An unexpected failure, with the description its cause carried. */
    data class Other(val detail: String?) : LocationFailure
}

/**
 * The strings of the dialog the map shows when the location button cannot
 * produce a fix. The reasons are the dialog's own guess at what went wrong, so
 * a silent button becomes a message the user can act on.
 */
data class LocationErrorLabels(
    val title: String,
    val ok: String,
    val denied: String,
    val disabled: String,
    val serviceUnavailable: String,
    val unsupported: String,
    val noFix: String,
    /** The causes appended to a failure the service could not describe itself. */
    val reasons: String,
    /** Renders an unexpected failure's description, filling `%1$s`. */
    val other: (String) -> String,
)

/**
 * Classifies a location request that has finished (a fix arrived, the service
 * reported a failure) or run out of time, into what the dialog should say, or
 * null when there is nothing to report.
 *
 * The order matters: a fix wins over everything, the service's own verdict wins
 * over the map's guess, and a request that never even started is reported as an
 * unsupported backend rather than a missing fix.
 */
internal fun classifyLocationFailure(
    availability: LocationBackendAvailability,
    status: LocationTrackingStatus,
    hasLocation: Boolean,
): LocationFailure? = when {
    hasLocation -> null
    status is LocationTrackingStatus.Unavailable -> status.reason.toFailure(status.cause)
    availability is LocationBackendAvailability.Unsupported -> LocationFailure.Unsupported
    status is LocationTrackingStatus.Starting -> LocationFailure.NoFix
    else -> LocationFailure.ServiceUnavailable
}

private fun LocationUnavailableReason?.toFailure(cause: Throwable?): LocationFailure =
    when (this) {
        LocationUnavailableReason.PermissionDenied -> LocationFailure.PermissionDenied
        LocationUnavailableReason.ServicesDisabled -> LocationFailure.ServicesDisabled
        LocationUnavailableReason.TemporarilyUnavailable -> LocationFailure.ServiceUnavailable
        LocationUnavailableReason.Unsupported -> LocationFailure.Unsupported
        null -> LocationFailure.Other(cause?.message)
        else -> LocationFailure.Other(cause?.message)
    }

/** The dialog's body for [failure], with the guessed causes where they help. */
internal fun LocationErrorLabels.message(failure: LocationFailure): String =
    when (failure) {
        LocationFailure.PermissionDenied -> denied
        LocationFailure.ServicesDisabled -> disabled
        LocationFailure.Unsupported -> unsupported
        LocationFailure.NoFix -> "$noFix\n\n$reasons"
        LocationFailure.ServiceUnavailable -> "$serviceUnavailable\n\n$reasons"
        is LocationFailure.Other ->
            failure.detail?.let(other) ?: "$serviceUnavailable\n\n$reasons"
    }
