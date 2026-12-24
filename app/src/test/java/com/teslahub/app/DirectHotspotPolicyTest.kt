package com.teslahub.app

import org.junit.Assert.*
import org.junit.Test

class DirectHotspotPolicyTest {
    @Test fun lockedDenialDefersExactlyOneSettingsAttemptUntilUnlock() {
        val gate = DriveActionGate()
        val action = DriveActionGate.Action.HOTSPOT
        assertTrue(gate.claim(action, true, DirectHotspotPolicy.requiresUnlock(true, true), false))
        gate.deferUntilUnlock(action)
        assertFalse(gate.claim(action, true, DirectHotspotPolicy.requiresUnlock(true, false), false))
        gate.unlocked()
        assertTrue(gate.claim(action, true, DirectHotspotPolicy.requiresUnlock(false, false), false))
        assertFalse(gate.claim(action, true, false, false))
    }

    @Test fun lockedDirectStartRunsOnceWithoutDeferringUntilUnlock() {
        val gate = DriveActionGate()
        assertTrue(gate.claim(DriveActionGate.Action.HOTSPOT, true,
            DirectHotspotPolicy.requiresUnlock(locked = true, directReady = true), false))
        assertFalse(gate.awaitingUnlock)
        gate.unlocked()
        assertFalse(gate.claim(DriveActionGate.Action.HOTSPOT, true, false, false))
    }
    @Test fun missingOrRevokedDirectPermissionRetainsTheUnlockFallback() {
        val gate = DriveActionGate()
        assertFalse(gate.claim(DriveActionGate.Action.HOTSPOT, true,
            DirectHotspotPolicy.requiresUnlock(locked = true, directReady = false), false))
        assertTrue(gate.awaitingUnlock)
        gate.unlocked()
        assertTrue(gate.claim(DriveActionGate.Action.HOTSPOT, true,
            DirectHotspotPolicy.requiresUnlock(locked = false, directReady = false), false))
    }
    @Test fun automaticStartClaimsOnlyAnObservedOffToOnTransition() {
        assertTrue(DirectHotspotPolicy.ownedAfterConfirmation(true, true, false, false))
        assertFalse(DirectHotspotPolicy.ownedAfterConfirmation(true, true, true, false))
        assertFalse(DirectHotspotPolicy.ownedAfterConfirmation(true, true, null, false))
    }
    @Test fun duplicateStartDoesNotLoseOwnershipAndManualControlTakesItBack() {
        assertTrue(DirectHotspotPolicy.ownedAfterConfirmation(true, true, true, true))
        assertFalse(DirectHotspotPolicy.ownedAfterConfirmation(true, false, true, true))
        assertFalse(DirectHotspotPolicy.ownedAfterConfirmation(true, false, false, false))
    }
    @Test fun confirmedStopAlwaysReleasesOwnership() {
        for (automatic in listOf(true, false)) for (initial in listOf(true, false, null))
            assertFalse(DirectHotspotPolicy.ownedAfterConfirmation(false, automatic, initial, true))
    }
    @Test fun reconnectDuringStopCanStartAgainWithoutOverridingManualStop() {
        val gate = DriveActionGate()
        assertTrue(gate.claim(DriveActionGate.Action.HOTSPOT, true, false, false))
        assertTrue(DirectHotspotPolicy.restartAfterStop(true, true, true, false))
        gate.retryAfterSetupFailure(DriveActionGate.Action.HOTSPOT, false)
        assertTrue(gate.claim(DriveActionGate.Action.HOTSPOT, true, false, false))
        assertFalse(DirectHotspotPolicy.restartAfterStop(true, true, true, true))
        assertFalse(DirectHotspotPolicy.restartAfterStop(false, true, true, false))
        assertFalse(DirectHotspotPolicy.restartAfterStop(true, false, true, false))
        assertFalse(DirectHotspotPolicy.restartAfterStop(true, true, false, false))
    }
    @Test fun onlyAnOwnedDisconnectDeadlineKeepsTheCpuAwakeAndItIsBounded() {
        assertEquals(45_000L, DirectHotspotPolicy.shutdownWakeMillis(30, true, true, true))
        assertEquals(615_000L, DirectHotspotPolicy.shutdownWakeMillis(9999, true, true, true))
        assertNull(DirectHotspotPolicy.shutdownWakeMillis(null, true, true, true)) // Connected or waiting for the car.
        assertNull(DirectHotspotPolicy.shutdownWakeMillis(30, false, true, true)) // Preexisting/manual hotspot.
        assertNull(DirectHotspotPolicy.shutdownWakeMillis(30, true, false, true))
        assertNull(DirectHotspotPolicy.shutdownWakeMillis(30, true, true, false))
    }
}
