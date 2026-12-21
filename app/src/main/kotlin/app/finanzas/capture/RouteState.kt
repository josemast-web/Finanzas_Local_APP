package app.finanzas.capture

/** User-visible state of a capture route (docs/12 F02). "Observed" requires a real device capture. */
enum class RouteState { NO_PERMISSION, ACTIVE_DISCONNECTED, ACTIVE_UNTESTED, ACTIVE_OBSERVED }

object RouteStates {
    fun sms(permissionGranted: Boolean, lastEnrolledCaptureMs: Long?): RouteState = when {
        !permissionGranted -> RouteState.NO_PERMISSION
        lastEnrolledCaptureMs == null -> RouteState.ACTIVE_UNTESTED
        else -> RouteState.ACTIVE_OBSERVED
    }

    fun notification(accessEnabled: Boolean, listenerConnected: Boolean, lastEnrolledCaptureMs: Long?): RouteState =
        when {
            !accessEnabled -> RouteState.NO_PERMISSION
            !listenerConnected -> RouteState.ACTIVE_DISCONNECTED
            lastEnrolledCaptureMs == null -> RouteState.ACTIVE_UNTESTED
            else -> RouteState.ACTIVE_OBSERVED
        }

    /** True when the owner expects notification capture but no listener is bound in this process. */
    fun notificationStalled(accessEnabled: Boolean, listenerConnected: Boolean, hasEnrolledSource: Boolean): Boolean =
        accessEnabled && hasEnrolledSource && !listenerConnected

    fun isActive(state: RouteState): Boolean =
        state == RouteState.ACTIVE_UNTESTED || state == RouteState.ACTIVE_OBSERVED
}
