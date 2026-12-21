package app.finanzas.capture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RouteStatesTest {
    @Test
    fun smsStateNeverClaimsObservationWithoutCapture() {
        assertEquals(RouteState.NO_PERMISSION, RouteStates.sms(false, 1L))
        assertEquals(RouteState.ACTIVE_UNTESTED, RouteStates.sms(true, null))
        assertEquals(RouteState.ACTIVE_OBSERVED, RouteStates.sms(true, 1L))
    }

    @Test
    fun notificationStateReportsDisconnectedListener() {
        assertEquals(RouteState.NO_PERMISSION, RouteStates.notification(false, true, 1L))
        assertEquals(RouteState.ACTIVE_DISCONNECTED, RouteStates.notification(true, false, 1L))
        assertEquals(RouteState.ACTIVE_UNTESTED, RouteStates.notification(true, true, null))
        assertEquals(RouteState.ACTIVE_OBSERVED, RouteStates.notification(true, true, 1L))
    }

    @Test
    fun stalledCaptureNeedsAccessAnEnrolledSourceAndNoConnection() {
        assertTrue(RouteStates.notificationStalled(true, false, true))
        assertFalse(RouteStates.notificationStalled(true, true, true))
        assertFalse(RouteStates.notificationStalled(false, false, true))
        assertFalse(RouteStates.notificationStalled(true, false, false))
    }

    @Test
    fun onlyPermittedConnectedRoutesAreActive() {
        assertFalse(RouteStates.isActive(RouteState.NO_PERMISSION))
        assertFalse(RouteStates.isActive(RouteState.ACTIVE_DISCONNECTED))
        assertTrue(RouteStates.isActive(RouteState.ACTIVE_UNTESTED))
        assertTrue(RouteStates.isActive(RouteState.ACTIVE_OBSERVED))
    }
}
