package com.example.server

import com.example.model.SecurityConfig
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages access PIN validation, rate limiting, and session tokens for [LanStreamServer].
 */
class ServerAuthManager(
    private val proxyGuard: ProxyAuthAndUrlGuard,
    private val onEvent: (level: String, category: String, message: String) -> Unit = { _, _, _ -> },
) {
    private data class AuthAttempt(
        val failures: Int,
        val lockedUntilMs: Long,
    )

    private val secureRandom = SecureRandom()
    private val validTokens = ConcurrentHashMap<String, Long>()
    private val failedAuthByIp = ConcurrentHashMap<String, AuthAttempt>()

    @Volatile
    private var internalLoopbackToken: String? = null

    @Volatile
    var securityConfig: SecurityConfig = SecurityConfig()
        private set

    fun updateConfig(config: SecurityConfig): Boolean {
        val changed = this.securityConfig != config
        this.securityConfig = config
        if (changed) {
            validTokens.clear()
            failedAuthByIp.clear()
            internalLoopbackToken = null
            onEvent(
                "INFO",
                "AUTH",
                if (config.isLockActive) "PIN lock enabled; sessions reset" else "PIN lock disabled",
            )
        }
        return changed
    }

    fun isRateLimited(ip: String): Boolean {
        val a = failedAuthByIp[ip] ?: return false
        return System.currentTimeMillis() < a.lockedUntilMs
    }

    fun clearAuthFailures(ip: String) {
        failedAuthByIp.remove(ip)
    }

    fun recordAuthFailure(ip: String) {
        val prev = failedAuthByIp[ip]
        val fails = (prev?.failures ?: 0) + 1
        val lockedUntil = if (fails >= MAX_FAILURES_BEFORE_LOCKOUT) {
            System.currentTimeMillis() + LOCKOUT_DURATION_MS
        } else {
            0L
        }
        failedAuthByIp[ip] = AuthAttempt(
            failures = if (fails >= MAX_FAILURES_BEFORE_LOCKOUT) 0 else fails,
            lockedUntilMs = lockedUntil,
        )
        if (lockedUntil > 0L) {
            onEvent("WARN", "AUTH", "Rate-limited $ip for 30s after $MAX_FAILURES_BEFORE_LOCKOUT failed PIN attempts")
        }
    }

    fun verifyPinConstantTime(submitted: String): Boolean {
        val expected = securityConfig.accessPin
        if (!securityConfig.isLockActive) return true
        if (submitted.isEmpty()) return false
        return ProxyAuthAndUrlGuard.constantTimeEquals(submitted, expected)
    }

    fun issueSessionToken(): String {
        val bytes = ByteArray(18)
        secureRandom.nextBytes(bytes)
        val token = toHex(bytes)
        validTokens[token] = System.currentTimeMillis()
        return token
    }

    fun getOrCreateInternalToken(): String {
        val existing = internalLoopbackToken
        if (!existing.isNullOrBlank()) {
            validTokens[existing] = System.currentTimeMillis()
            return existing
        }
        val token = issueSessionToken()
        internalLoopbackToken = token
        return token
    }

    fun isAuthorized(headers: Map<String, String>, params: Map<String, String>): Boolean {
        if (!securityConfig.isLockActive) return true
        val queryToken = params["token"]
        if (!queryToken.isNullOrBlank() && validTokens.containsKey(queryToken)) return true

        val cookieHeader = headers["cookie"].orEmpty()
        if (cookieHeader.isNotBlank()) {
            cookieHeader.split(";").forEach { part ->
                val trimmed = part.trim()
                if (trimmed.startsWith("lc_token=")) {
                    val tok = trimmed.removePrefix("lc_token=").trim()
                    if (validTokens.containsKey(tok)) return true
                }
            }
        }
        return false
    }

    fun isMediaAuthorized(
        path: String,
        query: String,
        headers: Map<String, String>,
        params: Map<String, String>,
    ): Boolean {
        if (isAuthorized(headers, params)) return true
        val dlnaSig = params[ProxyAuthAndUrlGuard.DLNA_SIG_PARAM]
        return proxyGuard.verifyDlnaMediaSignature(path, query, dlnaSig)
    }

    fun pruneExpired(now: Long = System.currentTimeMillis()) {
        validTokens.entries.removeIf { now - it.value > 86_400_000L }
        failedAuthByIp.entries.removeIf { now > it.value.lockedUntilMs && it.value.failures == 0 }
    }

    fun clearAll() {
        validTokens.clear()
        failedAuthByIp.clear()
        internalLoopbackToken = null
    }

    private fun toHex(bytes: ByteArray): String {
        val hex = CharArray(bytes.size * 2)
        val alphabet = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = alphabet[v ushr 4]
            hex[i * 2 + 1] = alphabet[v and 0x0F]
        }
        return String(hex)
    }

    companion object {
        private const val MAX_FAILURES_BEFORE_LOCKOUT = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
    }
}
