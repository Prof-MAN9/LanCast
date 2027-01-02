package com.example.webrtc

import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Kotlin approval gate for incoming cloud WebRTC offers.
 *
 * Enforces:
 * - No incoming cloud call is answered or given media before Allow.
 * - Remembered device IDs bypass future prompts on reconnect/redial.
 * - Missing/blank device IDs prompt every time and are never remembered.
 * - Unanswered prompts expire after [APPROVAL_TIMEOUT_MS] (60s) and count as Deny.
 * - Denied device IDs enter a [DENY_COOLDOWN_MS] (5 min) cooldown so repeat dials are ignored.
 * - ICE candidates arriving while awaiting approval are buffered and flushed on Allow or dropped on Deny/timeout.
 * - Outbound calls started by the phone skip approval.
 */
class DeviceApprovalManager(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    val approvalTimeoutMs: Long = APPROVAL_TIMEOUT_MS,
    val denyCooldownMs: Long = DENY_COOLDOWN_MS,
    private val maxBufferedIcePerRequest: Int = 48,
) {
    companion object {
        const val APPROVAL_TIMEOUT_MS: Long = 60_000L
        const val DENY_COOLDOWN_MS: Long = 5L * 60_000L
    }

    data class BufferedIceCandidate(
        val candidate: String,
        val sdpMid: String,
        val sdpMLineIndex: Int,
    )

    data class PendingRequest(
        val requestId: String,
        val srcPeerId: String,
        val connectionId: String,
        val mediaType: String,
        val sdpOffer: String,
        val isViewerDialIn: Boolean,
        val deviceId: String?,
        val deviceLabel: String,
        val requestedAtMs: Long,
        val expiresAtMs: Long,
        val bufferedIce: MutableList<BufferedIceCandidate> = mutableListOf(),
    )

    sealed class IncomingDecision {
        data class AutoAllowed(val deviceId: String) : IncomingDecision()
        data class PromptRequired(val request: PendingRequest) : IncomingDecision()
        data class DeniedCooldown(val deviceId: String, val remainingMs: Long) : IncomingDecision()
    }

    data class ApprovedPayload(
        val request: PendingRequest,
        val bufferedIce: List<BufferedIceCandidate>,
    )

    private val lock = Any()
    private val allowedDeviceIds = LinkedHashSet<String>()
    private val denyCooldownUntil = ConcurrentHashMap<String, Long>()
    private val pendingById = LinkedHashMap<String, PendingRequest>()

    fun seedAllowedDevices(deviceIds: Set<String>) {
        synchronized(lock) {
            allowedDeviceIds.clear()
            deviceIds.mapNotNull { normalizeDeviceId(it) }.forEach { allowedDeviceIds.add(it) }
        }
    }

    fun getAllowedDeviceIds(): Set<String> = synchronized(lock) {
        allowedDeviceIds.toSet()
    }

    fun isAllowed(rawDeviceId: String?): Boolean {
        val clean = normalizeDeviceId(rawDeviceId) ?: return false
        return synchronized(lock) { clean in allowedDeviceIds }
    }

    /**
     * Outbound calls initiated by the phone never require user approval.
     */
    fun requiresApprovalForOutbound(): Boolean = false

    fun getPendingRequests(): List<PendingRequest> = synchronized(lock) {
        pendingById.values.toList()
    }

    fun getFirstPending(): PendingRequest? = synchronized(lock) {
        pendingById.values.firstOrNull()
    }

    fun hasPendingForConnection(connectionId: String): Boolean = synchronized(lock) {
        pendingById.values.any { it.connectionId == connectionId }
    }

    fun handleIncomingOffer(
        requestId: String,
        srcPeerId: String,
        connectionId: String,
        mediaType: String,
        sdpOffer: String,
        isViewerDialIn: Boolean,
        rawDeviceId: String?,
        rawDeviceLabel: String? = null,
    ): IncomingDecision {
        val now = clockMs()
        val deviceId = normalizeDeviceId(rawDeviceId)

        synchronized(lock) {
            pruneExpiredCooldownsLocked(now)

            // Remembered device IDs bypass the prompt automatically.
            if (deviceId != null && deviceId in allowedDeviceIds) {
                return IncomingDecision.AutoAllowed(deviceId)
            }

            // Denied device IDs are silently ignored during cooldown.
            if (deviceId != null) {
                val until = denyCooldownUntil[deviceId] ?: 0L
                if (until > now) {
                    return IncomingDecision.DeniedCooldown(deviceId, until - now)
                }
            }

            val label = buildDeviceLabel(rawDeviceLabel, srcPeerId, deviceId)
            val request = PendingRequest(
                requestId = requestId,
                srcPeerId = srcPeerId,
                connectionId = connectionId,
                mediaType = mediaType,
                sdpOffer = sdpOffer,
                isViewerDialIn = isViewerDialIn,
                deviceId = deviceId,
                deviceLabel = label,
                requestedAtMs = now,
                expiresAtMs = now + approvalTimeoutMs,
            )
            // Replace any older pending request from the exact same deviceId or srcPeerId.
            val staleKeys = pendingById.values
                .filter { (deviceId != null && it.deviceId == deviceId) || it.srcPeerId == srcPeerId }
                .map { it.requestId }
            staleKeys.forEach { pendingById.remove(it) }

            pendingById[requestId] = request
            return IncomingDecision.PromptRequired(request)
        }
    }

    /**
     * Holds an incoming ICE candidate if the given connection is still waiting for approval.
     * Returns true if the candidate was buffered here; false if no pending request matches.
     */
    fun bufferIceCandidateIfPending(
        connectionId: String,
        candidate: String,
        sdpMid: String,
        sdpMLineIndex: Int,
    ): Boolean = synchronized(lock) {
        val req = pendingById.values.firstOrNull { it.connectionId == connectionId } ?: return false
        if (req.bufferedIce.size < maxBufferedIcePerRequest) {
            req.bufferedIce.add(BufferedIceCandidate(candidate, sdpMid, sdpMLineIndex))
        }
        true
    }

    fun approve(requestId: String): ApprovedPayload? = synchronized(lock) {
        val req = pendingById.remove(requestId) ?: return null
        if (req.deviceId != null) {
            allowedDeviceIds.add(req.deviceId)
            denyCooldownUntil.remove(req.deviceId)
        }
        ApprovedPayload(req, req.bufferedIce.toList())
    }

    fun deny(requestId: String, applyCooldown: Boolean = true): PendingRequest? = synchronized(lock) {
        val req = pendingById.remove(requestId) ?: return null
        if (applyCooldown && req.deviceId != null) {
            denyCooldownUntil[req.deviceId] = clockMs() + denyCooldownMs
        }
        req
    }

    /**
     * Removes and returns all pending requests whose 60s timeout has elapsed.
     */
    fun expireTimedOut(): List<PendingRequest> = synchronized(lock) {
        val now = clockMs()
        pruneExpiredCooldownsLocked(now)
        val expired = pendingById.values.filter { now >= it.expiresAtMs }
        expired.forEach { req ->
            pendingById.remove(req.requestId)
            if (req.deviceId != null) {
                denyCooldownUntil[req.deviceId] = now + denyCooldownMs
            }
        }
        expired
    }

    /**
     * Cancels any pending requests originating from a peer that left/expired before approval.
     */
    fun removeByPeerId(srcPeerId: String): List<PendingRequest> = synchronized(lock) {
        val removed = pendingById.values.filter { it.srcPeerId == srcPeerId }
        removed.forEach { pendingById.remove(it.requestId) }
        removed
    }

    fun forgetAllAllowedDevices(): Int = synchronized(lock) {
        val count = allowedDeviceIds.size
        allowedDeviceIds.clear()
        count
    }

    fun clearPending() = synchronized(lock) {
        pendingById.clear()
    }

    private fun pruneExpiredCooldownsLocked(now: Long) {
        val it = denyCooldownUntil.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value <= now) {
                it.remove()
            }
        }
    }

    private fun normalizeDeviceId(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 8) return null
        return trimmed.take(128)
    }

    private fun buildDeviceLabel(rawLabel: String?, srcPeerId: String, deviceId: String?): String {
        val cleanLabel = rawLabel?.trim().orEmpty().take(48)
        if (cleanLabel.isNotEmpty()) return cleanLabel
        if (deviceId != null) return "Browser (${deviceId.takeLast(6)})"
        val suffix = srcPeerId.takeLast(6).ifBlank { "unknown" }
        return "Unidentified browser ($suffix)"
    }
}
