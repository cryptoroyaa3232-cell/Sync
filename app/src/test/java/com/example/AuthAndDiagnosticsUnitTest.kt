package com.example

import com.example.ui.components.countUniqueLanPeers
import com.example.ui.screens.classifyGoogleSignInError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndDiagnosticsUnitTest {

    @Test
    fun classifyGoogleSignInError_identifiesSha1Mismatch() {
        val fa = classifyGoogleSignInError("ApiException: 10 DEVELOPER_ERROR", isCancellation = false, elapsedMs = 250L, isFa = true)
        assertTrue(fa.contains("SHA-1"))

        val code28444 = classifyGoogleSignInError("[28444] Developer console is not set up correctly", isCancellation = true, elapsedMs = 150L, isFa = true)
        assertTrue(code28444.contains("SHA-1"))
    }

    @Test
    fun classifyGoogleSignInError_identifiesTemporaryBlock() {
        val msg = classifyGoogleSignInError("[28436] Caller has been temporarily blocked", isCancellation = true, elapsedMs = 120L, isFa = true)
        assertTrue(msg.contains("28436"))
    }

    @Test
    fun classifyGoogleSignInError_identifiesNetworkAnd403() {
        val http403 = classifyGoogleSignInError("Error 403 <!DOCTYPE html>", isCancellation = false, elapsedMs = 400L, isFa = true)
        assertTrue(http403.contains("403"))

        val net = classifyGoogleSignInError("Unable to resolve host oauth2.googleapis.com", isCancellation = false, elapsedMs = 2000L, isFa = true)
        assertTrue(net.contains("شبکه") || net.contains("اینترنت"))
    }

    @Test
    fun classifyGoogleSignInError_identifiesPlayServicesUnavailable() {
        val msg = classifyGoogleSignInError("No provider available on device", isCancellation = false, elapsedMs = 100L, isFa = true)
        assertTrue(msg.contains("گوگل پلی"))
    }

    @Test
    fun classifyGoogleSignInError_distinguishesImmediateCancelFromUserCancel() {
        val instant = classifyGoogleSignInError("", isCancellation = true, elapsedMs = 200L, isFa = true)
        assertTrue(instant.contains("SHA-1") || instant.contains("فوراً"))

        val userCancel = classifyGoogleSignInError("", isCancellation = true, elapsedMs = 2500L, isFa = true)
        assertTrue(userCancel.contains("لغو شد"))
    }

    @Test
    fun countUniqueLanPeers_deduplicatesByHostWithPortsAndBidi() {
        val count = countUniqueLanPeers(
            discoveredHosts = listOf("192.168.1.42", "\u200F192.168.43.1 "),
            managedAddresses = listOf("192.168.1.42:47831", "192.168.43.1:51234", "192.168.1.99:47831")
        )
        assertEquals(3, count)
    }

    @Test
    fun countUniqueLanPeers_ignoresBlankEntries() {
        val count = countUniqueLanPeers(
            discoveredHosts = listOf("", "  "),
            managedAddresses = listOf("", "\u200F ")
        )
        assertEquals(0, count)
    }
}
