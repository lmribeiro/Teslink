package com.teslahub.app

import org.junit.Assert.*
import org.junit.Test
import com.teslahub.app.HotspotSwitchTransaction.Decision.*
import com.teslahub.app.LockedHotspotPolicy.PanelAction

class HotspotSwitchTransactionTest {
    @Test fun panelThatRemainsOpenAfterDismissGetsOnlyOneBack() {
        fun next(attempts: Int) = LockedHotspotPolicy.panelAction(attempts, locked = true,
            sameWindow = true, shortcutVisible = true)
        assertEquals(PanelAction.DISMISS, next(0))
        assertEquals(PanelAction.BACK, next(1))
        assertEquals(PanelAction.FINISH, next(2))
    }

    @Test fun closedPanelUnlockOrChangedWindowPreventsNavigation() {
        for (attempts in 0..1) {
            assertEquals(PanelAction.FINISH, LockedHotspotPolicy.panelAction(attempts, true, true, false))
            assertEquals(PanelAction.FINISH, LockedHotspotPolicy.panelAction(attempts, false, true, true))
            assertEquals(PanelAction.FINISH, LockedHotspotPolicy.panelAction(attempts, true, false, true))
        }
    }

    @Test fun automaticLockedStopRequiresOwnershipAndStopAfterDisconnect() {
        assertTrue(LockedHotspotPolicy.allowStop(true, true, true, false, false))
        assertFalse(LockedHotspotPolicy.allowStop(true, false, true, false, false))
        assertFalse(LockedHotspotPolicy.allowStop(true, true, false, false, false))
        assertFalse(LockedHotspotPolicy.allowStop(true, true, true, true, false))
        assertFalse(LockedHotspotPolicy.allowStop(true, true, true, false, true))
    }

    @Test fun lockedStopWaitsForTheWholeDelayAndCancelsIfTheTeslaReturnsBeforeTheTap() {
        val trip = ConnectionSession()
        val connected = ConnectionSession.Observation.CONNECTED
        val disconnected = ConnectionSession.Observation.DISCONNECTED
        fun stopAllowed() = LockedHotspotPolicy.allowStop(automatic = true, owned = true, stopOnDisconnect = true,
            connected = false, tripActive = trip.active)
        trip.update(connected, 0, 60_000)
        trip.update(disconnected, 1_000, 60_000)
        assertFalse(stopAllowed())
        assertEquals(75_000L, DirectHotspotPolicy.shutdownWakeMillis(trip.remainingSeconds(1_000, 60_000), true, true, true))
        trip.update(connected, 60_999, 60_000)
        assertNull(trip.remainingSeconds(61_000, 60_000))
        trip.update(disconnected, 62_000, 60_000)
        assertFalse(stopAllowed())
        assertEquals(ConnectionSession.Effect.STOP, trip.update(disconnected, 122_000, 60_000))
        assertTrue(stopAllowed())
        trip.update(connected, 122_100, 60_000)
        trip.update(disconnected, 122_300, 60_000)
        assertFalse(stopAllowed())
    }

    @Test fun explicitStopTestRequiresTheCarToBeDisconnectedAndTheTripToHaveEnded() {
        assertTrue(LockedHotspotPolicy.allowStop(false, false, false, false, false))
        assertFalse(LockedHotspotPolicy.allowStop(false, false, false, true, false))
        assertFalse(LockedHotspotPolicy.allowStop(false, false, false, false, true))
    }

    @Test fun lockedTileRejectsContradictorySwitchStatesInBothDirections() {
        assertTrue(LockedHotspotPolicy.tileMatchesSource(enable = false, checkable = true, checked = true))
        assertFalse(LockedHotspotPolicy.tileMatchesSource(enable = false, checkable = true, checked = false))
        assertTrue(LockedHotspotPolicy.tileMatchesSource(enable = true, checkable = true, checked = false))
        assertFalse(LockedHotspotPolicy.tileMatchesSource(enable = true, checkable = true, checked = true))
        // On HyperOS tethering broadcasts provide the missing state of the non-checkable switch.
        assertTrue(LockedHotspotPolicy.tileMatchesSource(enable = false, checkable = false, checked = false))
        assertTrue(LockedHotspotPolicy.tileMatchesSource(enable = true, checkable = false, checked = false))
    }

    @Test fun lockedStartRequiresAnEnabledConnectedTripWithoutManualStop() {
        assertTrue(LockedHotspotPolicy.allowStart(true, true, true, true, false))
        assertFalse(LockedHotspotPolicy.allowStart(true, false, true, true, false))
        assertFalse(LockedHotspotPolicy.allowStart(true, true, false, true, false))
        assertFalse(LockedHotspotPolicy.allowStart(true, true, true, false, false))
        assertFalse(LockedHotspotPolicy.allowStart(true, true, true, true, true))
    }

    @Test fun explicitLockedTestNeverRunsDuringATrip() {
        assertTrue(LockedHotspotPolicy.allowStart(false, true, true, false, false))
        assertFalse(LockedHotspotPolicy.allowStart(false, true, true, true, false))
    }

    @Test fun lockedReconnectAfterCancelledStartAllowsJustOneNewAttempt() {
        val trip = ConnectionSession()
        val gate = DriveActionGate()
        val action = DriveActionGate.Action.HOTSPOT
        val blocked = DirectHotspotPolicy.requiresUnlock(locked = true, directReady = true)
        assertEquals(ConnectionSession.Effect.START, trip.update(ConnectionSession.Observation.CONNECTED, 0, 30_000))
        assertTrue(gate.claim(action, true, blocked, false))
        trip.update(ConnectionSession.Observation.DISCONNECTED, 500, 30_000)
        gate.disconnected()
        assertFalse(LockedHotspotPolicy.allowStart(true, true, true, false, false))
        gate.retryAfterSetupFailure(action, locked = false)
        assertEquals(ConnectionSession.Effect.NONE, trip.update(ConnectionSession.Observation.CONNECTED, 2_000, 30_000))
        assertTrue(gate.claim(action, true, blocked, false))
        assertFalse(gate.claim(action, true, blocked, false))
        assertFalse(gate.awaitingUnlock)
    }

    @Test fun lockedShortcutNeedsTheExactPortugueseLabel() {
        assertTrue(LockedHotspotPolicy.labelMatches("PA Móvel"))
        assertFalse(LockedHotspotPolicy.labelMatches("PA Móvel, Desativado"))
        assertFalse(LockedHotspotPolicy.labelMatches("Dados móveis"))
        assertFalse(LockedHotspotPolicy.labelMatches("Configurar PA Móvel"))
        assertFalse(LockedHotspotPolicy.labelMatches("PA Móvel USB"))
        assertFalse(LockedHotspotPolicy.labelMatches(null))
    }

    @Test fun xiaomiSelectsOnlyTheMainHotspotRowOnItsSettingsPage() {
        val titles = listOf("Partilha USB", "Ponto de Acesso Móvel", "Configurar Ponto de Acesso Móvel",
            "Limite único de dados", "Desligar automaticamente o Ponto de Acesso Móvel")
        assertEquals(1, XiaomiHotspotPage.mainRow(titles))
        assertNull(XiaomiHotspotPage.mainRow(titles.drop(2)))
        assertNull(XiaomiHotspotPage.mainRow(titles.take(2)))
        assertNull(XiaomiHotspotPage.mainRow(titles + titles[1]))
        assertNull(XiaomiHotspotPage.mainRow(titles + titles[2]))
    }

    @Test fun staleEventsAfterClickNeverTurnTheHotspotBackOff() {
        val request = HotspotSwitchTransaction(true)
        assertEquals(CLICK_ONCE, request.observe(false))
        repeat(20) { assertEquals(WAIT, request.observe(false)) }
        assertEquals(COMPLETE, request.observe(true))
        assertTrue(request.startedByThisRequest)
    }
    @Test fun aPreexistingHotspotIsNotClaimedForAutomaticShutdown() {
        val request = HotspotSwitchTransaction(true)
        assertEquals(COMPLETE, request.observe(true))
        assertFalse(request.clicked)
        assertFalse(request.startedByThisRequest)
    }
    @Test fun delayedOffConfirmationDoesNotToggleBackOn() {
        val request = HotspotSwitchTransaction(false)
        assertEquals(CLICK_ONCE, request.observe(true))
        repeat(20) { assertEquals(WAIT, request.observe(true)) }
        assertEquals(COMPLETE, request.observe(false))
        assertFalse(request.startedByThisRequest)
    }
    @Test fun anAlreadyOffHotspotNeedsNoAction() {
        val request = HotspotSwitchTransaction(false)
        assertEquals(COMPLETE, request.observe(false))
        assertFalse(request.clicked)
    }
}
