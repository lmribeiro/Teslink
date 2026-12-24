package com.teslahub.app

import com.teslahub.app.HeadunitMenuTransaction.Decision.*
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException

class HeadunitLifecycleTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    @Test fun freePortIsReleasedBeforeTheServerStarts() {
        val port = ServerSocket(0, 1, loopback).use { it.localPort }
        assertTrue(headunitPortFree(port))
        ServerSocket(port, 1, loopback).use { assertEquals(port, it.localPort) }
    }
    @Test fun occupiedPortCheckDoesNotConsumeTheServerConnection() {
        ServerSocket(0, 1, loopback).use { server ->
            server.soTimeout = 100
            assertFalse(headunitPortFree(server.localPort))
            assertThrows(SocketTimeoutException::class.java) { server.accept().close() }
        }
    }
    @Test fun staleMenuCannotCauseASecondStartOrFalseConfirmation() {
        val r = HeadunitMenuTransaction(true)
        assertEquals(CLICK_ONCE, r.observe(true, false, false))
        repeat(10) { assertEquals(WAIT, r.observe(true, false, false)) }
        assertEquals(WAIT, r.observe(false, true, false))
        assertEquals(COMPLETE, r.observe(false, true, true))
        assertTrue(r.startedByThisRequest)
    }
    @Test fun preexistingServerIsNotClaimed() {
        val r = HeadunitMenuTransaction(true)
        assertEquals(COMPLETE, r.observe(false, true, false))
        assertFalse(r.clicked); assertFalse(r.startedByThisRequest)
    }
    @Test fun stopIsConfirmedOnlyFromReopenedMenu() {
        val r = HeadunitMenuTransaction(false)
        assertEquals(CLICK_ONCE, r.observe(false, true, false))
        assertEquals(WAIT, r.observe(true, false, false))
        assertEquals(COMPLETE, r.observe(true, false, true))
    }
    @Test fun unknownOrAmbiguousMenuCannotChangeAnything() {
        val r = HeadunitMenuTransaction(true)
        assertEquals(INVALID, r.observe(false, false, false))
        assertEquals(INVALID, r.observe(true, true, false))
        assertFalse(r.clicked)
    }
    @Test fun aManualSessionAndManualStartupSurviveDisconnect() {
        assertFalse(HeadunitSessionPolicy.automaticStop(false, false, true, false, true))
        assertFalse(HeadunitSessionPolicy.automaticStop(true, false, false, false, true))
        assertTrue(HeadunitSessionPolicy.automaticStop(true, true, false, false, false))
        assertTrue(HeadunitSessionPolicy.automaticStop(false, false, true, true, true))
    }
    @Test fun gracefulReceiverShutdownMustFinishBeforeServerStops() {
        assertFalse(HeadunitSessionPolicy.serverCanStop(true, false, false))
        assertFalse(HeadunitSessionPolicy.serverCanStop(false, true, true))
        assertFalse(HeadunitSessionPolicy.serverCanStop(false, false, true))
        assertTrue(HeadunitSessionPolicy.serverCanStop(false, false, false))
    }
    @Test fun keepReadyPreventsCleanupAfterReceiverShutdown() {
        assertFalse(HeadunitSessionPolicy.serverCanStop(false, false, false, keepReady = true))
    }
}
