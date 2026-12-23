package com.teslahub.app

import org.junit.Assert.*
import org.junit.Test

class DiagnosticRedactionTest {
    @Test fun credentialsAreRedactedWithoutRemovingOrdinaryStatus() {
        assertTrue(DiagnosticRedaction.sensitiveField("refresh_token"))
        assertTrue(DiagnosticRedaction.sensitiveField("clientSecret"))
        assertFalse(DiagnosticRedaction.sensitiveField("receiverVersion"))
        assertFalse(DiagnosticRedaction.sensitiveField("headunitServerRequired"))
        val text = DiagnosticRedaction.text("HTTP 401 Bearer abc123 access_token=another-secret")
        assertEquals("HTTP 401 Bearer [redacted] access_token=[redacted]", text)
        assertFalse(DiagnosticRedaction.text("{\"refresh_token\": \"secret-value\"}").contains("secret-value"))
        assertFalse(DiagnosticRedaction.text("password='multi word secret'").contains("multi word secret"))
        assertEquals("Waiting for Tesla Bluetooth", DiagnosticRedaction.text("Waiting for Tesla Bluetooth"))
    }
}
