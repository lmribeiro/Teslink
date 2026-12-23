package com.teslahub.app

import org.junit.Assert.*
import org.junit.Test

class PremiumLayoutTest {
    @Test fun smallPhoneStacksControlsAndSwatches() {
        val compact = PremiumLayout(320, 1f)
        assertFalse(compact.overlaidVehicle)
        assertFalse(compact.inlineQuickActions)
        assertEquals(3, compact.paintColumns)
        assertEquals(4, compact.modelYColorsPerRow)
    }

    @Test fun typicalPhoneUsesReferenceLayout() {
        val phone = PremiumLayout(393, 1f)
        assertTrue(phone.overlaidVehicle)
        assertTrue(phone.inlineQuickActions)
        assertEquals(6, phone.paintColumns)
        assertEquals(4, phone.modelYColorsPerRow)
        assertEquals(7, PremiumLayout(430, 1f).modelYColorsPerRow)
    }

    @Test fun standard360DpPhoneKeepsQuickActionsInline() {
        val phone = PremiumLayout(360, 1f)
        assertTrue(phone.overlaidVehicle)
        assertTrue(phone.inlineQuickActions)
    }

    @Test fun largeTextStacksEvenOnWideScreens() {
        val largeText = PremiumLayout(600, 1.5f)
        assertFalse(largeText.overlaidVehicle)
        assertFalse(largeText.inlineQuickActions)
        assertEquals(3, largeText.paintColumns)
        assertEquals(4, largeText.modelYColorsPerRow)
    }

    @Test fun showcaseUsesTheSavedNicknameWithoutRepeatingTheModel() {
        assertEquals("Your Tesla", vehicleDisplayName(null))
        assertEquals("Demo car", vehicleDisplayName("Tesla Model 3 Demo car"))
        assertEquals("Roadrunner", vehicleDisplayName("Tesla Model Y Roadrunner"))
        assertEquals("My electric car", vehicleDisplayName("My electric car"))
        assertEquals("Tesla Model 3", vehicleDisplayName("Tesla Model 3"))
    }
}
