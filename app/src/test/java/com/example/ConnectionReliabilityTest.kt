package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.webrtc.CloudConnectionStep
import com.example.webrtc.CloudDiagnosticsLog
import com.example.webrtc.CloudReconnectPolicy
import com.example.webrtc.DeviceApprovalManager
import com.example.webrtc.PeerJsServerConfig
import com.example.webrtc.PeerJsSignalingClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConnectionReliabilityTest {

    @Test
    fun peerJsServerConfig_buildsUrlsHonoringAllFields() {
        val defaultUrl = PeerJsSignalingClient.buildWebSocketUrl("profman9cast-123456", "tok1")
        assertEquals("wss://0.peerjs.com/peerjs?key=peerjs&id=profman9cast-123456&token=tok1", defaultUrl)

        val custom = PeerJsServerConfig(
            host = "signal.example.org",
            port = 9000,
            path = "/custom/",
            key = "mykey",
            secure = false,
            peerPrefix = "lc-",
        )
        val customUrl = PeerJsSignalingClient.buildWebSocketUrl("lc-999999", "reuse99", custom)
        assertEquals("ws://signal.example.org:9000/custom/peerjs?key=mykey&id=lc-999999&token=reuse99", customUrl)
    }

    @Test
    fun peerJsSignalingClient_reusesTokenAndFormatsDenyPayload() {
        val client = PeerJsSignalingClient(object : PeerJsSignalingClient.Listener {
            override fun onOpen(peerId: String) {}
            override fun onOffer(srcPeerId: String, connectionId: String, mediaType: String, sdp: String, metadata: JSONObject?) {}
            override fun onAnswer(srcPeerId: String, connectionId: String, sdp: String) {}
            override fun onCandidate(srcPeerId: String, connectionId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int) {}
            override fun onPeerGone(srcPeerId: String, reason: String) {}
            override fun onError(errorType: String, message: String) {}
            override fun onDisconnected(code: Int, reason: String) {}
        })

        // Use a dummy token without requiring network completion (OkHttp connects asynchronously)
        client.connect("profman9cast-111222", reusableToken = "persistedTok42")
        assertEquals("persistedTok42", client.currentToken)
        client.disconnect()

        client.connect("profman9cast-111222", reusableToken = "persistedTok42")
        assertEquals("persistedTok42", client.currentToken)
        client.release()

        val denyPayload = PeerJsSignalingClient.buildDenyPayload("mc_abc", "denied")
        assertEquals("mc_abc", denyPayload.optString("connectionId"))
        assertEquals("denied", denyPayload.optString("reason"))
        assertTrue(denyPayload.optBoolean("denied"))

        val timeoutPayload = PeerJsSignalingClient.buildDenyPayload("mc_xyz", "timeout")
        assertEquals("timeout", timeoutPayload.optString("reason"))
        assertTrue(timeoutPayload.optBoolean("denied"))
    }

    @Test
    fun cloudReconnectPolicy_retriesSameCodeForTwoMinutesAndCapsBackoffAt30s() {
        val start = 1_000_000L
        assertTrue(CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(start, start))
        assertTrue(CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(start, start + 60_000L))
        assertTrue(CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(start, start + 119_999L))
        assertFalse(CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(start, start + 120_000L))
        assertFalse(CloudReconnectPolicy.shouldRetrySameCodeOnIdTaken(start, start + 180_000L))

        val b0 = CloudReconnectPolicy.nextBackoffMs(0)
        val b4 = CloudReconnectPolicy.nextBackoffMs(4)
        val b10 = CloudReconnectPolicy.nextBackoffMs(10)
        assertEquals(1_500L, b0)
        assertTrue(b4 in b0..30_000L)
        assertEquals(30_000L, b10)

        val id0 = CloudReconnectPolicy.nextIdTakenBackoffMs(0)
        val id10 = CloudReconnectPolicy.nextIdTakenBackoffMs(10)
        assertEquals(2_000L, id0)
        assertEquals(15_000L, id10)
    }

    @Test
    fun deviceApprovalManager_allowRememberForgetAndOutboundSkip() {
        var now = 10_000L
        val mgr = DeviceApprovalManager(clockMs = { now })

        assertFalse(mgr.requiresApprovalForOutbound())

        val d1 = mgr.handleIncomingOffer(
            requestId = "r1",
            srcPeerId = "peer_a",
            connectionId = "c1",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_1234567890abcdef",
            rawDeviceLabel = "Chrome Browser",
        )
        assertTrue(d1 is DeviceApprovalManager.IncomingDecision.PromptRequired)
        assertTrue(mgr.bufferIceCandidateIfPending("c1", "candidate:1 1 udp 123 192.168.1.5 5000 typ host", "0", 0))

        val approved = mgr.approve("r1")
        assertNotNull(approved)
        assertEquals(1, approved!!.bufferedIce.size)
        assertTrue(mgr.isAllowed("device_1234567890abcdef"))

        // Redial with a new ephemeral peerId + connectionId auto-allows
        val d2 = mgr.handleIncomingOffer(
            requestId = "r2",
            srcPeerId = "peer_b",
            connectionId = "c2",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_1234567890abcdef",
        )
        assertTrue(d2 is DeviceApprovalManager.IncomingDecision.AutoAllowed)

        // Forget clears remembered devices so next call prompts again
        assertEquals(1, mgr.forgetAllAllowedDevices())
        val d3 = mgr.handleIncomingOffer(
            requestId = "r3",
            srcPeerId = "peer_c",
            connectionId = "c3",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_1234567890abcdef",
        )
        assertTrue(d3 is DeviceApprovalManager.IncomingDecision.PromptRequired)
    }

    @Test
    fun deviceApprovalManager_denyCooldownTimeoutAndMissingDeviceId() {
        var now = 50_000L
        val mgr = DeviceApprovalManager(clockMs = { now })

        // Deny triggers 5-minute cooldown and drops buffered ICE
        val d1 = mgr.handleIncomingOffer(
            requestId = "r1",
            srcPeerId = "peer_x",
            connectionId = "cx",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_denied_987654",
        )
        assertTrue(d1 is DeviceApprovalManager.IncomingDecision.PromptRequired)
        assertTrue(mgr.bufferIceCandidateIfPending("cx", "candidate:1 1 udp 123 10.0.0.2 5000 typ srflx", "0", 0))
        assertNotNull(mgr.deny("r1"))
        assertFalse(mgr.bufferIceCandidateIfPending("cx", "candidate:2 1 udp 123 10.0.0.2 5001 typ host", "0", 0))

        // Repeat during cooldown is ignored
        now += 60_000L
        val d2 = mgr.handleIncomingOffer(
            requestId = "r2",
            srcPeerId = "peer_x2",
            connectionId = "cx2",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_denied_987654",
        )
        assertTrue(d2 is DeviceApprovalManager.IncomingDecision.DeniedCooldown)

        // After 5 min cooldown expires, it prompts again
        now += DeviceApprovalManager.DENY_COOLDOWN_MS
        val d3 = mgr.handleIncomingOffer(
            requestId = "r3",
            srcPeerId = "peer_x3",
            connectionId = "cx3",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_denied_987654",
        )
        assertTrue(d3 is DeviceApprovalManager.IncomingDecision.PromptRequired)

        // 60s timeout counts as Deny and starts cooldown
        now += DeviceApprovalManager.APPROVAL_TIMEOUT_MS
        val expired = mgr.expireTimedOut()
        assertEquals(1, expired.size)
        assertEquals("r3", expired[0].requestId)
        val afterTimeout = mgr.handleIncomingOffer(
            requestId = "r4",
            srcPeerId = "peer_x4",
            connectionId = "cx4",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "device_denied_987654",
        )
        assertTrue(afterTimeout is DeviceApprovalManager.IncomingDecision.DeniedCooldown)

        // Missing device ID prompts EVERY time and is never remembered even after Allow
        val m1 = mgr.handleIncomingOffer(
            requestId = "rm1",
            srcPeerId = "anon_1",
            connectionId = "cm1",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = null,
        )
        assertTrue(m1 is DeviceApprovalManager.IncomingDecision.PromptRequired)
        val approvedAnon = mgr.approve("rm1")
        assertNotNull(approvedAnon)
        assertNull(approvedAnon!!.request.deviceId)
        assertEquals(0, mgr.getAllowedDeviceIds().size)

        val m2 = mgr.handleIncomingOffer(
            requestId = "rm2",
            srcPeerId = "anon_2",
            connectionId = "cm2",
            mediaType = "media",
            sdpOffer = "v=0",
            isViewerDialIn = true,
            rawDeviceId = "   ",
        )
        assertTrue(m2 is DeviceApprovalManager.IncomingDecision.PromptRequired)
    }

    @Test
    fun cloudDiagnosticsLog_redactsSecretsFullIpsAndSdp() {
        val log = CloudDiagnosticsLog(clockMs = { 1_700_000_000_000L })
        log.recordIceCandidateType("local", "candidate:123 1 udp 2122260223 203.0.113.45 54321 typ relay raddr 192.168.1.9")
        log.record(
            step = CloudConnectionStep.RELAY_DETAILS,
            category = "ERR",
            detail = "fetch failed apiKey=secretKey123 credential=superPass token=tok999 url=turns:relay.example.com:443 ip=198.51.100.77 ipv6=2001:0db8:85a3:0000:0000:8a2e:0370:7334\nv=0\na=ice-pwd:verysecret",
        )

        val report = log.formatReport(
            currentStep = CloudConnectionStep.RELAY_DETAILS,
            routeLabel = "Relayed",
            relayWarning = CloudConnectionStep.RELAY_DETAILS.failureMessage,
            errorCode = "HTTP_503",
        )
        assertTrue(report.contains("type=relay"))
        assertTrue(report.contains("HTTP_503"))
        assertTrue(report.contains("Relay unavailable."))
        assertFalse(report.contains("secretKey123"))
        assertFalse(report.contains("superPass"))
        assertFalse(report.contains("tok999"))
        assertFalse(report.contains("203.0.113.45"))
        assertFalse(report.contains("198.51.100.77"))
        assertFalse(report.contains("2001:0db8:85a3"))
        assertFalse(report.contains("ice-pwd:verysecret"))
        assertFalse(report.contains("relay.example.com"))
    }

    @Test
    fun netlifyReceiverAsset_implementsReliabilityApprovalAndDiagnostics() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val html = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }

        // Single PeerJS config object
        assertTrue(html.contains("const PEERJS_CONFIG = {"))
        // No 4-attempt redial cap; capped at 30s
        assertFalse(html.contains("cloudReconnectAttempts >= 4"))
        assertTrue(html.contains("CLOUD_MAX_BACKOFF_MS = 30000"))
        // Immediate retry on online & visibilitychange
        assertTrue(html.contains("addEventListener('online'"))
        assertTrue(html.contains("addEventListener('visibilitychange'"))
        // Replaced restartIce with 5s disconnected redial (no executable restartIce calls)
        assertFalse(html.contains("pc.restartIce"))
        assertFalse(html.lineSequence().any { !it.trimStart().startsWith("//") && it.contains("restartIce(") })
        assertTrue(html.contains("ICE_DISCONNECTED_REDIAL_MS = 5000"))
        // Persistent deviceId & approval wait + deny message
        assertTrue(html.contains("lc_nf_device_id"))
        assertTrue(html.contains("Check your phone and tap Allow"))
        assertTrue(html.contains("Not allowed. Tap Connect to try again."))
        // All 7 named steps
        assertTrue(html.contains("Reaching the signaling server"))
        assertTrue(html.contains("Finding the other device"))
        assertTrue(html.contains("Waiting for approval"))
        assertTrue(html.contains("Getting relay details"))
        assertTrue(html.contains("Relay unavailable. This may not work across different networks."))
        assertTrue(html.contains("Couldn't connect. Try the same Wi-Fi or another network."))
        assertTrue(html.contains("Connected. Start Mirroring on your phone."))
        // Direct / Relayed & Copy diagnostics
        assertTrue(html.contains("isRelay ? 'Relayed' : 'Direct'"))
        assertTrue(html.contains("Copy diagnostics"))
        assertTrue(html.contains("sanitizeDiagText"))
    }
}
