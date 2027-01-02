package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.webrtc.PeerJsSignalingClient
import com.example.webrtc.TurnCredentialProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PeerJsTurnTest {

    @Test
    fun turnCredentialProvider_decodesObfuscatedUrlAndParsesIceServers() {
        val url = TurnCredentialProvider.buildRequestUrl()
        assertTrue(url.startsWith("https://"))
        assertTrue(url.contains(".metered.live/api/v1/turn/credentials?apiKey="))
        assertEquals(60 + 49, url.length)

        val fallback = TurnCredentialProvider.fallbackIceServers()
        assertEquals(1, fallback.size)
        assertTrue(fallback[0].urls.contains("stun:stun.l.google.com:19302"))

        val sampleMeteredJson = """
            [
              {"urls": "turn:standard.relay.metered.ca:80", "username": "u1", "credential": "p1"},
              {"urls": ["turns:standard.relay.metered.ca:443?transport=tcp"], "username": "u2", "credential": "p2"}
            ]
        """.trimIndent()
        val parsed = TurnCredentialProvider.parseIceServersJson(sampleMeteredJson)
        // Automatically prepends fallback STUN when array only returned TURN servers
        assertEquals(3, parsed.size)
        assertTrue(parsed[0].urls.contains(TurnCredentialProvider.FALLBACK_STUN_URL))
        assertEquals("u1", parsed[1].username)
        assertEquals("p1", parsed[1].password)
        assertTrue(parsed[2].urls[0].contains(":443?transport=tcp"))

        assertTrue(TurnCredentialProvider.parseIceServersJson("").isEmpty())
        assertTrue(TurnCredentialProvider.parseIceServersJson("not json").isEmpty())

        val wrappedJson = """
            {"iceServers":[{"urls":"stun:stun.example.org:3478"},{"urls":"turn:relay.example.org:3478","username":"u","credential":"c"}]}
        """.trimIndent()
        val wrapped = TurnCredentialProvider.parseIceServersJson(wrappedJson)
        assertEquals(2, wrapped.size)
        assertEquals("u", wrapped[1].username)
        assertEquals("c", wrapped[1].password)
    }

    @Test
    fun peerJsSignalingClient_formatsIdsAndParsesSignalingMessages() {
        assertEquals("0.peerjs.com", PeerJsSignalingClient.BROKER_HOST)
        assertEquals(443, PeerJsSignalingClient.BROKER_PORT)
        assertEquals("/", PeerJsSignalingClient.BROKER_PATH)
        assertTrue(PeerJsSignalingClient.BROKER_SECURE)
        assertEquals("profman9cast-", PeerJsSignalingClient.PEER_PREFIX)

        val code = PeerJsSignalingClient.generateSixDigitCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })

        assertEquals("profman9cast-849201", PeerJsSignalingClient.peerIdForCode("849 201"))
        assertEquals("profman9cast-849201", PeerJsSignalingClient.peerIdForCode("profman9cast-849201"))
        assertNull(PeerJsSignalingClient.peerIdForCode("123"))

        val wsUrl = PeerJsSignalingClient.buildWebSocketUrl("profman9cast-849201", "tok99")
        assertEquals("wss://0.peerjs.com/peerjs?key=peerjs&id=profman9cast-849201&token=tok99", wsUrl)

        var openedId = ""
        var offerSrc = ""
        var offerSdp = ""
        var offerRole = ""
        var answerSdp = ""
        var candStr = ""
        var candMid = ""
        var candIdx = -1
        var errorType = ""

        val client = PeerJsSignalingClient(object : PeerJsSignalingClient.Listener {
            override fun onOpen(peerId: String) { openedId = peerId }
            override fun onOffer(srcPeerId: String, connectionId: String, mediaType: String, sdp: String, metadata: JSONObject?) {
                offerSrc = srcPeerId
                offerSdp = sdp
                offerRole = metadata?.optString("role").orEmpty()
            }
            override fun onAnswer(srcPeerId: String, connectionId: String, sdp: String) { answerSdp = sdp }
            override fun onCandidate(srcPeerId: String, connectionId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int) {
                candStr = candidate
                candMid = sdpMid
                candIdx = sdpMLineIndex
            }
            override fun onPeerGone(srcPeerId: String, reason: String) {}
            override fun onError(type: String, message: String) { errorType = type }
            override fun onDisconnected(code: Int, reason: String) {}
        })

        client.handleRawMessage("""{"type":"OPEN"}""")
        assertTrue(client.isOpen)
        assertEquals("", openedId)

        client.handleRawMessage("""
            {
              "type":"OFFER",
              "src":"profman9cast-web123",
              "payload":{
                "type":"media",
                "connectionId":"mc_1",
                "sdp":{"type":"offer","sdp":"v=0-offer"},
                "metadata":{"role":"viewer"}
              }
            }
        """.trimIndent())
        assertEquals("profman9cast-web123", offerSrc)
        assertEquals("v=0-offer", offerSdp)
        assertEquals("viewer", offerRole)

        client.handleRawMessage("""
            {
              "type":"ANSWER",
              "src":"profman9cast-849201",
              "payload":{"connectionId":"mc_1","sdp":{"type":"answer","sdp":"v=0-answer"}}
            }
        """.trimIndent())
        assertEquals("v=0-answer", answerSdp)

        client.handleRawMessage("""
            {
              "type":"CANDIDATE",
              "src":"profman9cast-849201",
              "payload":{"connectionId":"mc_1","candidate":{"candidate":"candidate:1 1 udp 21222 1.2.3.4 5000 typ host","sdpMid":"0","sdpMLineIndex":1}}
            }
        """.trimIndent())
        assertEquals("candidate:1 1 udp 21222 1.2.3.4 5000 typ host", candStr)
        assertEquals("0", candMid)
        assertEquals(1, candIdx)

        client.handleRawMessage("""{"type":"PEER-UNAVAILABLE","payload":{"msg":"Could not connect to peer"}}""")
        assertEquals("PEER-UNAVAILABLE", errorType)

        val goneEvents = mutableListOf<Pair<String, String>>()
        val leaveClient = PeerJsSignalingClient(object : PeerJsSignalingClient.Listener {
            override fun onOpen(peerId: String) {}
            override fun onOffer(srcPeerId: String, connectionId: String, mediaType: String, sdp: String, metadata: JSONObject?) {}
            override fun onAnswer(srcPeerId: String, connectionId: String, sdp: String) {}
            override fun onCandidate(srcPeerId: String, connectionId: String, candidate: String, sdpMid: String, sdpMLineIndex: Int) {}
            override fun onPeerGone(srcPeerId: String, reason: String) { goneEvents.add(srcPeerId to reason) }
            override fun onError(type: String, message: String) {}
            override fun onDisconnected(code: Int, reason: String) {}
        })
        leaveClient.handleRawMessage("""{"type":"LEAVE","src":"profman9cast-web123"}""")
        leaveClient.handleRawMessage("""{"type":"EXPIRE","src":"profman9cast-web456"}""")
        assertEquals(listOf("profman9cast-web123" to "LEAVE", "profman9cast-web456" to "EXPIRE"), goneEvents)
        leaveClient.release()
        client.release()
    }

    @Test
    fun netlifyReceiver_configuresPeerJsTurnAutoplayAndObfuscatedKey() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val html = ctx.assets.open("netlify_receiver.html").bufferedReader().use { it.readText() }

        assertTrue(html.contains("peerjs@1.5.4"))
        assertTrue(html.contains("host: '0.peerjs.com'"))
        assertTrue(html.contains("port: 443"))
        assertTrue(html.contains("profman9cast-"))
        assertTrue(html.contains("iceTransportPolicy: 'all'"))
        assertTrue(html.contains("stun:stun.l.google.com:19302"))
        assertTrue(html.contains("Waiting for device..."))
        assertTrue(html.contains("Connecting via P2P/Relay..."))
        assertTrue(html.contains("<video id=\"rtcVideo\" playsinline autoplay></video>"))
        assertTrue(html.contains("Click to Unmute Audio"))
        assertTrue(html.contains("rtcVideo.muted = false"))
        assertTrue(html.contains("rtcVideo.muted = true"))

        // Verify Metered API key & domain are obfuscated (never plain-text in HTML/JS)
        assertFalse(html.contains("metered.live"))
        assertFalse(html.contains("vtImC4_V5QlM"))

        // Verify receiver is strictly receive-only (no Share Screen / getDisplayMedia)
        assertFalse(html.contains("getDisplayMedia"))
        assertFalse(html.contains("cloudShareBtn"))

        // Verify receiver zoom controls are removed per user request
        assertFalse(html.contains("applyReceiverZoom"))
        assertFalse(html.contains("zoomGroup"))

        val watchHtml = com.example.server.WatchWebAssets.buildWatchReceiverHtml(false)
        assertFalse(watchHtml.contains("applyReceiverZoom"))
        assertFalse(watchHtml.contains("zoomGroup"))

        // Verify local WebRTC frame-arrival watchdog and connection-state handling in both receivers
        assertTrue(watchHtml.contains("rtcFrameWatchTimer"))
        assertTrue(watchHtml.contains("onconnectionstatechange"))
        assertTrue(html.contains("rtcFrameWatchTimer"))
        assertTrue(html.contains("onconnectionstatechange"))
        assertTrue(html.contains("screenFeed.onerror"))

        // Verify Cloud P2P / PeerJS resilience & auto-recovery in netlify_receiver.html
        assertTrue(html.contains("scheduleCloudRedial"))
        assertTrue(html.contains("peer.on('disconnected'"))
        assertFalse(html.contains("pc.restartIce"))
        assertTrue(html.contains("ICE_DISCONNECTED_REDIAL_MS"))
        assertTrue(html.contains("ICE_STALE_TTL_MS"))
    }

    @Test
    fun webRtcHostEngine_tuneLowLatencySdpMergesFmtpWithoutDuplicatesAndSafeRelease() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = com.example.webrtc.WebRtcHostEngine(
            appContext = ctx,
            onSignalIce = { _, _ -> },
            onSignalAnswer = { _, _ -> },
            onPeerStateChanged = { _, _ -> },
            onLog = { _, _ -> },
        )
        engine.targetBitrateMbps = 6.0f

        val sampleSdp = listOf(
            "v=0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 111",
            "a=rtpmap:111 opus/48000/2",
            "a=fmtp:111 minptime=10;useinbandfec=1",
            "m=video 9 UDP/TLS/RTP/SAVPF 96 102",
            "a=rtpmap:96 VP8/90000",
            "a=rtpmap:102 H264/90000",
            "a=fmtp:102 level-asymmetry-allowed=1;packetization-mode=1;profile-level-id=42001f",
        ).joinToString("\r\n") + "\r\n"

        val tuned = engine.tuneLowLatencySdp(sampleSdp)
        val lines = tuned.split("\r\n")
        // Verify each payload type has strictly ONE a=fmtp line (no duplicates that trigger SetLocalDescription failures)
        assertEquals(1, lines.count { it.startsWith("a=fmtp:111 ") })
        assertEquals(1, lines.count { it.startsWith("a=fmtp:96 ") })
        assertEquals(1, lines.count { it.startsWith("a=fmtp:102 ") })
        assertTrue(lines.first { it.startsWith("a=fmtp:102 ") }.contains("profile-level-id=42001f;x-google-start-bitrate="))
        assertTrue(lines.first { it.startsWith("a=fmtp:96 ") }.contains("x-google-max-bitrate=6000"))

        engine.handleRemoteIce("p1", "candidate:1 1 udp 21222 1.2.3.4 5000 typ host", "0", 0)
        engine.closePeer("p1")
        engine.release()
        assertFalse(engine.isAvailable())
    }
}

