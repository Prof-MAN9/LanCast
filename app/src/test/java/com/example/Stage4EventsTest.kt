package com.example

import com.example.model.AudienceQuestionStatus
import com.example.model.LaserPoint
import com.example.model.ScheduledBoardEntry
import com.example.model.ShowItem
import com.example.model.ShowItemKind
import com.example.model.SecurityConfig
import com.example.server.AudienceQaManager
import com.example.server.ProxyAuthAndUrlGuard
import com.example.server.QaSubmitResult
import com.example.server.ServerAuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage4EventsTest {

    @Test
    fun runOfShowSerialization_roundTripsOrderedItems() {
        val items = listOf(
            ShowItem(id = "1", title = "Welcome Board", kind = ShowItemKind.BOARD, targetRef = "{}"),
            ShowItem(id = "2", title = "Keynote Deck", kind = ShowItemKind.PRESENTATION, targetRef = "https://slides.example.com/1"),
            ShowItem(id = "3", title = "Outro Video", kind = ShowItemKind.VIDEO, targetRef = "https://example.com/outro.mp4"),
        )
        val raw = ShowItem.serializeList(items)
        val restored = ShowItem.deserializeList(raw)
        assertEquals(items, restored)
    }

    @Test
    fun scheduledBoard_triggersOncePerMinuteAndRespectsEnabledFlag() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 15)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 12)
        }
        val entry = ScheduledBoardEntry(
            id = "s1",
            boardName = "Lunch Break",
            boardConfigJson = "{\"title\":\"Lunch\"}",
            hour = 14,
            minute = 30,
            enabled = true,
        )
        val (shouldFireFirst, key) = entry.shouldTriggerNow(cal.timeInMillis)
        assertTrue(shouldFireFirst)

        // Same minute after marking triggered must NOT fire again.
        val afterTriggered = entry.copy(lastTriggeredKey = key)
        assertFalse(afterTriggered.shouldTriggerNow(cal.timeInMillis + 15_000L).first)

        // Disabled schedule must NOT fire.
        assertFalse(entry.copy(enabled = false).shouldTriggerNow(cal.timeInMillis).first)

        // Wrong minute must NOT fire.
        assertFalse(entry.copy(minute = 31).shouldTriggerNow(cal.timeInMillis).first)

        val serialized = ScheduledBoardEntry.serializeList(listOf(afterTriggered))
        assertEquals(listOf(afterTriggered), ScheduledBoardEntry.deserializeList(serialized))
    }

    @Test
    fun laserPoint_clampsNormalizedCoordinates() {
        val p = LaserPoint(x = -0.5f, y = 1.8f, active = true).normalized()
        assertEquals(0f, p.x, 0.0001f)
        assertEquals(1f, p.y, 0.0001f)
        assertTrue(p.active)
    }

    @Test
    fun audienceQa_guestTokenIsStrictlyIsolatedFromSessionAuthManager() {
        val qa = AudienceQaManager()
        val auth = ServerAuthManager(
            proxyGuard = ProxyAuthAndUrlGuard(secretKeyBytes = ByteArray(32) { (it + 7).toByte() }),
        )
        auth.updateConfig(SecurityConfig(pinEnabled = true, accessPin = "1234"))
        val sessionToken = auth.issueSessionToken()
        assertTrue(auth.isAuthorized(emptyMap(), mapOf("token" to sessionToken)))

        val guestToken = qa.getCurrentGuestToken()
        assertTrue(qa.isValidGuestToken(guestToken))
        // CRITICAL: A Q&A guest token must NEVER be accepted as a LanCast session/stream token.
        assertFalse(auth.isAuthorized(emptyMap(), mapOf("token" to guestToken)))
        assertFalse(auth.isAuthorized(mapOf("cookie" to "lc_token=$guestToken"), emptyMap()))
        assertFalse(auth.isMediaAuthorized("/video", "", emptyMap(), mapOf("token" to guestToken)))

        // Rotating guest link invalidates old token immediately.
        val rotated = qa.rotateGuestToken()
        assertFalse(qa.isValidGuestToken(guestToken))
        assertTrue(qa.isValidGuestToken(rotated))
        assertFalse(auth.isAuthorized(emptyMap(), mapOf("token" to rotated)))
        assertFalse(auth.isAuthorized(mapOf("cookie" to "lc_token=$rotated"), emptyMap()))
        assertFalse(auth.isMediaAuthorized("/video", "", emptyMap(), mapOf("token" to rotated)))
    }

    @Test
    fun audienceQa_enforcesClosedToggleLengthLimitRateLimitAndHtmlEscaping() {
        val qa = AudienceQaManager()
        val tok = qa.getCurrentGuestToken()

        // Invalid guest token rejected with 401
        val badTok = qa.submitQuestion("not_the_token_1234567890", "192.168.1.5", "Hi?", "Alice", 100_000L)
        assertTrue(badTok is QaSubmitResult.Rejected && badTok.httpStatus == 401)

        // Length limit rejected with 400
        val tooLong = "x".repeat(AudienceQaManager.MAX_QUESTION_LENGTH + 1)
        val longRes = qa.submitQuestion(tok, "192.168.1.5", tooLong, "Alice", 100_000L)
        assertTrue(longRes is QaSubmitResult.Rejected && longRes.httpStatus == 400)

        // Valid question accepted and sanitized
        val accepted = qa.submitQuestion(tok, "192.168.1.5", "  Hello\u0007\n<script>alert(1)</script>  ", "<b>Eve</b>", 100_000L)
        assertTrue(accepted is QaSubmitResult.Accepted)
        val q = (accepted as QaSubmitResult.Accepted).question
        assertEquals(AudienceQuestionStatus.PENDING, q.status)
        assertFalse(q.text.contains("\u0007"))

        // HTML escaping neutralizes angle brackets and quotes
        val escaped = AudienceQaManager.escapeHtml(q.text)
        assertFalse(escaped.contains("<script>"))
        assertTrue(escaped.contains("&lt;script&gt;"))

        // Per-IP cooldown rate limit (within 15s) rejected with 429
        val tooFast = qa.submitQuestion(tok, "192.168.1.5", "Second?", "Alice", 105_000L)
        assertTrue(tooFast is QaSubmitResult.Rejected && tooFast.httpStatus == 429)

        // Submissions closed rejected with 403
        qa.setSubmissionsOpen(false)
        val closedRes = qa.submitQuestion(tok, "192.168.1.9", "Open?", "Bob", 200_000L)
        assertTrue(closedRes is QaSubmitResult.Rejected && closedRes.httpStatus == 403)

        // Host moderation flow: pending cannot be shown on TV until approved
        assertNull(qa.showOnTv(q.id))
        qa.approve(q.id)
        val showing = qa.showOnTv(q.id)
        assertNotNull(showing)
        assertEquals(AudienceQuestionStatus.SHOWING, showing?.status)
        qa.clearFromTv()
        assertNull(qa.activeQuestion.value)
    }
}
