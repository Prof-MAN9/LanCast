package com.example.server

import com.example.model.AudienceQuestion
import com.example.model.AudienceQuestionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

sealed class QaSubmitResult {
    data class Accepted(val question: AudienceQuestion) : QaSubmitResult()
    data class Rejected(val httpStatus: Int, val reason: String) : QaSubmitResult()
}

/**
 * Isolated LAN-only Audience Q&A controller.
 *
 * SECURITY INVARIANT:
 * - Guest tokens live exclusively in [guestQuestionTokens] and are NEVER stored in or checked by
 *   [ServerAuthManager]. They grant access ONLY to `GET /qa` and `POST /api/qa/submit`.
 * - Enforces max length, control-char stripping, per-IP rate limiting, and strict HTML escaping.
 */
class AudienceQaManager {

    companion object {
        const val MAX_QUESTION_LENGTH = 280
        const val MAX_AUTHOR_LENGTH = 40
        const val MIN_INTERVAL_MS = 15_000L
        const val WINDOW_MS = 60_000L
        const val MAX_PER_WINDOW = 5
        const val MAX_STORED_QUESTIONS = 100

        fun sanitizePlainText(raw: String, maxLength: Int): String {
            val cleaned = buildString(raw.length) {
                raw.forEach { ch ->
                    when {
                        ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                        ch.code < 0x20 || ch.code == 0x7F -> Unit // strip control chars
                        else -> append(ch)
                    }
                }
            }
            return cleaned.replace(Regex("""\s+"""), " ").trim().take(maxLength)
        }

        fun escapeHtml(raw: String): String = buildString(raw.length) {
            raw.forEach { ch ->
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }
    }

    private val random = SecureRandom()
    private val lock = Any()
    private val guestQuestionTokens = ConcurrentHashMap.newKeySet<String>()
    private val ipSubmissions = ConcurrentHashMap<String, MutableList<Long>>()

    @Volatile
    private var currentGuestToken: String = generateToken()

    @Volatile
    var submissionsOpen: Boolean = true
        private set

    private val _questions = MutableStateFlow<List<AudienceQuestion>>(emptyList())
    val questions: StateFlow<List<AudienceQuestion>> = _questions.asStateFlow()

    private val _activeQuestion = MutableStateFlow<AudienceQuestion?>(null)
    val activeQuestion: StateFlow<AudienceQuestion?> = _activeQuestion.asStateFlow()

    private val _openState = MutableStateFlow(true)
    val openState: StateFlow<Boolean> = _openState.asStateFlow()

    init {
        guestQuestionTokens.add(currentGuestToken)
    }

    fun getCurrentGuestToken(): String = currentGuestToken

    fun rotateGuestToken(): String {
        val next = generateToken()
        guestQuestionTokens.clear()
        guestQuestionTokens.add(next)
        currentGuestToken = next
        return next
    }

    fun isValidGuestToken(candidate: String?): Boolean {
        val clean = candidate?.trim().orEmpty()
        if (clean.length < 16) return false
        return guestQuestionTokens.any { constantTimeEquals(it, clean) }
    }

    fun setSubmissionsOpen(open: Boolean) {
        submissionsOpen = open
        _openState.value = open
    }

    fun submitQuestion(
        guestToken: String?,
        remoteIp: String,
        rawText: String,
        rawAuthor: String,
        nowMs: Long = System.currentTimeMillis(),
    ): QaSubmitResult {
        if (!isValidGuestToken(guestToken)) {
            return QaSubmitResult.Rejected(401, "Invalid or expired Q&A guest link.")
        }
        if (!submissionsOpen) {
            return QaSubmitResult.Rejected(403, "Questions are currently closed by the host.")
        }
        val cleanText = sanitizePlainText(rawText, MAX_QUESTION_LENGTH)
        if (cleanText.isEmpty()) {
            return QaSubmitResult.Rejected(400, "Please type a question before sending.")
        }
        if (rawText.trim().length > MAX_QUESTION_LENGTH) {
            return QaSubmitResult.Rejected(400, "Question is too long (max $MAX_QUESTION_LENGTH characters).")
        }
        val cleanAuthor = sanitizePlainText(rawAuthor, MAX_AUTHOR_LENGTH).ifBlank { "Guest" }

        synchronized(lock) {
            val safeIp = remoteIp.ifBlank { "unknown" }
            val timestamps = ipSubmissions.getOrPut(safeIp) { mutableListOf() }
            timestamps.removeAll { nowMs - it > WINDOW_MS }
            val last = timestamps.maxOrNull()
            if (last != null && nowMs - last < MIN_INTERVAL_MS) {
                return QaSubmitResult.Rejected(429, "Please wait a few seconds before sending another question.")
            }
            if (timestamps.size >= MAX_PER_WINDOW) {
                return QaSubmitResult.Rejected(429, "Rate limit reached. Please wait a minute.")
            }
            timestamps.add(nowMs)

            val q = AudienceQuestion(
                id = "qa_${nowMs}_${random.nextInt(99999)}",
                text = cleanText,
                author = cleanAuthor,
                submittedAtMs = nowMs,
                status = AudienceQuestionStatus.PENDING,
            )
            _questions.value = (listOf(q) + _questions.value).take(MAX_STORED_QUESTIONS)
            return QaSubmitResult.Accepted(q)
        }
    }

    fun approve(questionId: String) {
        synchronized(lock) {
            _questions.value = _questions.value.map {
                if (it.id == questionId && it.status == AudienceQuestionStatus.PENDING) {
                    it.copy(status = AudienceQuestionStatus.APPROVED)
                } else it
            }
        }
    }

    fun dismiss(questionId: String) {
        synchronized(lock) {
            if (_activeQuestion.value?.id == questionId) _activeQuestion.value = null
            _questions.value = _questions.value.filterNot { it.id == questionId }
        }
    }

    fun showOnTv(questionId: String): AudienceQuestion? {
        synchronized(lock) {
            val target = _questions.value.firstOrNull {
                it.id == questionId && it.status != AudienceQuestionStatus.PENDING
            } ?: return null
            _questions.value = _questions.value.map {
                when {
                    it.id == questionId -> it.copy(status = AudienceQuestionStatus.SHOWING)
                    it.status == AudienceQuestionStatus.SHOWING -> it.copy(status = AudienceQuestionStatus.APPROVED)
                    else -> it
                }
            }
            val showing = target.copy(status = AudienceQuestionStatus.SHOWING)
            _activeQuestion.value = showing
            return showing
        }
    }

    fun clearFromTv() {
        synchronized(lock) {
            _activeQuestion.value = null
            _questions.value = _questions.value.map {
                if (it.status == AudienceQuestionStatus.SHOWING) it.copy(status = AudienceQuestionStatus.APPROVED) else it
            }
        }
    }

    fun buildGuestSubmissionHtml(guestToken: String): String {
        val safeTok = escapeHtml(guestToken)
        val closedBanner = if (!submissionsOpen) {
            """<p class="closed">Questions are currently closed by the host.</p>"""
        } else ""
        val disabledAttr = if (!submissionsOpen) "disabled" else ""
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>Ask a Question</title>
<style>
  body{margin:0;padding:24px;font-family:system-ui,-apple-system,sans-serif;background:#0e1117;color:#eef2f7;display:flex;justify-content:center;}
  .card{width:100%;max-width:440px;background:#171c26;border:1px solid rgba(255,255,255,.1);border-radius:18px;padding:20px;}
  h1{margin:0 0 6px;font-size:22px;}
  p{margin:0 0 16px;color:#9aa4b2;font-size:14px;}
  .closed{background:#3b1e22;color:#ffb4ab;padding:10px 12px;border-radius:10px;font-size:13px;}
  label{display:block;font-size:12px;color:#9aa4b2;margin:12px 0 4px;}
  input,textarea{width:100%;box-sizing:border-box;border:1px solid rgba(255,255,255,.16);background:#0f131a;color:#fff;border-radius:12px;padding:12px;font-size:15px;}
  textarea{min-height:110px;resize:vertical;}
  button{margin-top:16px;width:100%;padding:14px;border:none;border-radius:12px;background:#6ee7b7;color:#06281e;font-weight:700;font-size:15px;cursor:pointer;}
  button:disabled{opacity:.45;cursor:not-allowed;}
  #msg{margin-top:12px;font-size:14px;}
</style>
</head>
<body>
<div class="card">
  <h1>Ask the Speaker</h1>
  <p>Your question goes to the host for review before appearing on the TV.</p>
  $closedBanner
  <form id="qaForm">
    <label for="author">Your name (optional)</label>
    <input id="author" maxlength="$MAX_AUTHOR_LENGTH" placeholder="Guest" $disabledAttr />
    <label for="question">Question (max $MAX_QUESTION_LENGTH chars)</label>
    <textarea id="question" maxlength="$MAX_QUESTION_LENGTH" required placeholder="Type your question..." $disabledAttr></textarea>
    <button type="submit" $disabledAttr>Send Question</button>
  </form>
  <div id="msg"></div>
</div>
<script>
const tok = "$safeTok";
document.getElementById('qaForm').addEventListener('submit', async (e) => {
  e.preventDefault();
  const msg = document.getElementById('msg');
  msg.textContent = 'Sending...';
  try {
    const res = await fetch('/api/qa/submit?g=' + encodeURIComponent(tok), {
      method: 'POST',
      headers: {'Content-Type':'application/json'},
      body: JSON.stringify({
        author: document.getElementById('author').value,
        text: document.getElementById('question').value
      })
    });
    const d = await res.json();
    if (res.ok && d.ok) {
      msg.style.color = '#6ee7b7';
      msg.textContent = 'Sent! The host will review your question.';
      document.getElementById('question').value = '';
    } else {
      msg.style.color = '#ffb4ab';
      msg.textContent = d.error || 'Could not send question.';
    }
  } catch (err) {
    msg.style.color = '#ffb4ab';
    msg.textContent = 'Network error. Check that you are on the same Wi-Fi.';
  }
});
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun generateToken(): String {
        val bytes = ByteArray(18)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}
