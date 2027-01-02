package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioQualityPreset
import com.example.model.BoardPreset
import com.example.model.CastStreamMode
import com.example.model.FrameRatePreset
import com.example.model.GraceWindowPreset
import com.example.model.ReceiverDevice
import com.example.model.ReceiverType
import com.example.model.ResilienceConfig
import com.example.model.ResolutionPreset
import com.example.model.SecurityConfig
import com.example.model.SlideshowIntervalPreset
import com.example.model.TransportMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lanCastDataStore: DataStore<Preferences> by preferencesDataStore(name = "lancast_prefs")

class LanCastPreferences(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FRAME_RATE = stringPreferencesKey("frame_rate")
        val BITRATE_MBPS = floatPreferencesKey("bitrate_mbps")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val SOFT_LIMITER = booleanPreferencesKey("soft_limiter")
        val RECEIVER_OFFLOAD = booleanPreferencesKey("receiver_offload")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val ACCESS_PIN = stringPreferencesKey("access_pin")
        val MANUAL_DEVICES = stringSetPreferencesKey("manual_devices")
        val RECENT_URLS = stringPreferencesKey("recent_urls")

        // Resilience & multi-device settings
        val REDUNDANT_STREAMING = booleanPreferencesKey("redundant_streaming")
        val TRANSPORT_MODE = stringPreferencesKey("transport_mode")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val GRACE_WINDOW = stringPreferencesKey("grace_window")
        val KEEP_WIFI_AWAKE = booleanPreferencesKey("keep_wifi_awake")
        val AUTO_FAILOVER_CAST = booleanPreferencesKey("auto_failover_cast")
        val STUN_FALLBACK = booleanPreferencesKey("stun_fallback")
        val MULTI_DEVICE_OPT = booleanPreferencesKey("multi_device_opt")

        // Diagnostics & dual cast mode
        val DIAGNOSTICS_ENABLED = booleanPreferencesKey("diagnostics_enabled")
        val CAST_STREAM_MODE = stringPreferencesKey("cast_stream_mode")
        val DEFAULTS_V7_MIGRATED = booleanPreferencesKey("defaults_v7_migrated")

        // Playback & session extras
        val SLIDESHOW_INTERVAL = stringPreferencesKey("slideshow_interval")
        val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val DEFAULT_LOOP = booleanPreferencesKey("default_loop")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val BOARD_PRESETS_JSON = stringPreferencesKey("board_presets_json")

        // Weekly yt-dlp auto-update
        val YTDLP_AUTO_UPDATE = booleanPreferencesKey("ytdlp_auto_update")
        val YTDLP_LAST_UPDATE_MS = longPreferencesKey("ytdlp_last_update_ms")
        val YTDLP_VERSION = stringPreferencesKey("ytdlp_version")

        // Cloud signaling persistence & device approval
        val CLOUD_PAIRING_CODE = stringPreferencesKey("cloud_pairing_code")
        val CLOUD_SIGNALING_TOKEN = stringPreferencesKey("cloud_signaling_token")
        val ALLOWED_CLOUD_DEVICES = stringSetPreferencesKey("allowed_cloud_devices")

        // Stage 2: Playback history, favourites, continue watching & subtitles
        val HISTORY_ITEMS_JSON = stringPreferencesKey("history_items_json")
        val SUBTITLE_ENABLED = booleanPreferencesKey("subtitle_enabled")
        val SUBTITLE_SIZE = stringPreferencesKey("subtitle_size")

        // Stage 3: Saved TVs & first-run guide
        val SAVED_SCREENS_JSON = stringPreferencesKey("saved_screens_json")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")

        // Stage 4: Run of show & scheduled Boards
        val RUN_OF_SHOW_JSON = stringPreferencesKey("run_of_show_json")
        val SCHEDULED_BOARDS_JSON = stringPreferencesKey("scheduled_boards_json")
    }

    suspend fun runV7DefaultsMigrationIfNeeded() {
        context.lanCastDataStore.edit { prefs ->
            if (prefs[Keys.DEFAULTS_V7_MIGRATED] != true) {
                prefs[Keys.TRANSPORT_MODE] = TransportMode.MJPEG_LEGACY.name
                prefs[Keys.RECEIVER_OFFLOAD] = false
                prefs[Keys.DEFAULTS_V7_MIGRATED] = true
            }
        }
    }

    val savedResolution: Flow<ResolutionPreset> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.RESOLUTION] ?: ResolutionPreset.HD_720.name
        ResolutionPreset.entries.firstOrNull { it.name == raw } ?: ResolutionPreset.HD_720
    }

    val savedFrameRate: Flow<FrameRatePreset> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.FRAME_RATE] ?: FrameRatePreset.FPS_30.name
        FrameRatePreset.entries.firstOrNull { it.name == raw } ?: FrameRatePreset.FPS_30
    }

    val savedBitrate: Flow<Float> = context.lanCastDataStore.data.map { prefs ->
        (prefs[Keys.BITRATE_MBPS] ?: 4.0f).coerceIn(1.0f, 12.0f)
    }

    val savedAudioQuality: Flow<AudioQualityPreset> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.AUDIO_QUALITY] ?: AudioQualityPreset.HIFI_48K_STEREO.name
        AudioQualityPreset.entries.firstOrNull { it.name == raw } ?: AudioQualityPreset.HIFI_48K_STEREO
    }

    val savedSoftLimiter: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.SOFT_LIMITER] ?: true
    }

    val savedReceiverOffload: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.RECEIVER_OFFLOAD] ?: false
    }

    val savedDiagnosticsEnabled: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.DIAGNOSTICS_ENABLED] ?: false
    }

    val savedCastStreamMode: Flow<CastStreamMode> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.CAST_STREAM_MODE] ?: CastStreamMode.PHONE_AND_CAST.name
        CastStreamMode.entries.firstOrNull { it.name == raw } ?: CastStreamMode.PHONE_AND_CAST
    }

    val savedSlideshowInterval: Flow<SlideshowIntervalPreset> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.SLIDESHOW_INTERVAL] ?: SlideshowIntervalPreset.SEC_5.name
        SlideshowIntervalPreset.entries.firstOrNull { it.name == raw } ?: SlideshowIntervalPreset.SEC_5
    }

    val savedKeepScreenAwake: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.KEEP_SCREEN_AWAKE] ?: true
    }

    val savedDefaultLoop: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.DEFAULT_LOOP] ?: false
    }

    val savedDefaultSpeed: Flow<Float> = context.lanCastDataStore.data.map { prefs ->
        (prefs[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.5f, 2.5f)
    }

    val savedSecurityConfig: Flow<SecurityConfig> = context.lanCastDataStore.data.map { prefs ->
        SecurityConfig(
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            accessPin = prefs[Keys.ACCESS_PIN].orEmpty(),
        )
    }

    /**
     * Enables a random 6-digit access PIN on first launch (when `PIN_ENABLED` has never
     * been saved). Users who have already explicitly turned the PIN off keep their choice.
     */
    suspend fun ensureDefaultPinIfUnset(
        pinGenerator: () -> String = { SecurityConfig.generateRandomSixDigitPin() },
    ): SecurityConfig {
        var resolved = SecurityConfig()
        context.lanCastDataStore.edit { prefs ->
            val hasExplicitChoice = prefs.contains(Keys.PIN_ENABLED)
            if (!hasExplicitChoice) {
                val pin = pinGenerator()
                prefs[Keys.PIN_ENABLED] = true
                prefs[Keys.ACCESS_PIN] = pin
                resolved = SecurityConfig(pinEnabled = true, accessPin = pin)
            } else {
                val enabled = prefs[Keys.PIN_ENABLED] ?: false
                val savedPin = prefs[Keys.ACCESS_PIN].orEmpty()
                if (enabled && !SecurityConfig(pinEnabled = true, accessPin = savedPin).isPinValid) {
                    val pin = pinGenerator()
                    prefs[Keys.ACCESS_PIN] = pin
                    resolved = SecurityConfig(pinEnabled = true, accessPin = pin)
                } else {
                    resolved = SecurityConfig(pinEnabled = enabled, accessPin = savedPin)
                }
            }
        }
        return resolved
    }

    val savedResilienceConfig: Flow<ResilienceConfig> = context.lanCastDataStore.data.map { prefs ->
        val transportRaw = prefs[Keys.TRANSPORT_MODE] ?: TransportMode.MJPEG_LEGACY.name
        val mappedMode = when (transportRaw) {
            "WEBRTC_AUTO" -> TransportMode.WEBRTC_AUTO
            "WEBRTC_ONLY" -> TransportMode.WEBRTC_ONLY
            else -> TransportMode.MJPEG_LEGACY
        }
        val graceRaw = prefs[Keys.GRACE_WINDOW] ?: GraceWindowPreset.MEDIUM_30.name
        ResilienceConfig(
            redundantStreamingEnabled = prefs[Keys.REDUNDANT_STREAMING] ?: true,
            transportMode = mappedMode,
            autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
            graceWindow = GraceWindowPreset.entries.firstOrNull { it.name == graceRaw } ?: GraceWindowPreset.MEDIUM_30,
            keepWifiAwake = prefs[Keys.KEEP_WIFI_AWAKE] ?: true,
            autoFailoverCast = prefs[Keys.AUTO_FAILOVER_CAST] ?: true,
            stunFallbackEnabled = prefs[Keys.STUN_FALLBACK] ?: false,
            multiDeviceOptimizerEnabled = prefs[Keys.MULTI_DEVICE_OPT] ?: true,
        )
    }

    val savedManualDevices: Flow<List<ReceiverDevice>> = context.lanCastDataStore.data.map { prefs ->
        val entries = prefs[Keys.MANUAL_DEVICES].orEmpty()
        entries.mapNotNull { encoded ->
            val parts = encoded.split("|")
            if (parts.size < 3) return@mapNotNull null
            val ip = parts[0]
            val port = parts[1].toIntOrNull() ?: 8080
            val name = parts[2]
            ReceiverDevice(
                id = "manual_${ip}_$port",
                name = name,
                ip = ip,
                port = port,
                type = ReceiverType.MANUAL_IP,
                manufacturer = "Manual LAN Target",
                model = "TV / Receiver",
            )
        }.sortedBy { it.name }
    }

    val recentUrls: Flow<List<String>> = context.lanCastDataStore.data.map { prefs ->
        val raw = prefs[Keys.RECENT_URLS].orEmpty()
        raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.take(6)
    }

    val savedBoardPresets: Flow<List<BoardPreset>> = context.lanCastDataStore.data.map { prefs ->
        BoardPreset.deserializeList(prefs[Keys.BOARD_PRESETS_JSON].orEmpty())
    }

    val savedYtDlpAutoUpdate: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.YTDLP_AUTO_UPDATE] ?: true
    }

    val savedYtDlpLastUpdateMs: Flow<Long> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.YTDLP_LAST_UPDATE_MS] ?: 0L
    }

    val savedYtDlpVersion: Flow<String> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.YTDLP_VERSION].orEmpty()
    }

    val savedCloudPairingCode: Flow<String> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.CLOUD_PAIRING_CODE].orEmpty()
    }

    val savedCloudSignalingToken: Flow<String> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.CLOUD_SIGNALING_TOKEN].orEmpty()
    }

    val savedAllowedCloudDevices: Flow<Set<String>> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.ALLOWED_CLOUD_DEVICES].orEmpty()
    }

    val savedPlaybackHistory: Flow<List<com.example.model.HistoryItem>> = context.lanCastDataStore.data.map { prefs ->
        val rawJson = prefs[Keys.HISTORY_ITEMS_JSON].orEmpty()
        if (rawJson.isNotBlank()) {
            com.example.model.HistoryItem.deserializeList(rawJson)
        } else {
            val legacy = prefs[Keys.RECENT_URLS].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() }
            com.example.model.HistoryItem.fromLegacyRecentUrls(legacy)
        }
    }

    val savedSubtitlePreferences: Flow<com.example.model.SubtitlePreferences> = context.lanCastDataStore.data.map { prefs ->
        val sizeRaw = prefs[Keys.SUBTITLE_SIZE] ?: com.example.model.SubtitleSize.NORMAL.name
        val size = com.example.model.SubtitleSize.entries.firstOrNull { it.name == sizeRaw }
            ?: com.example.model.SubtitleSize.NORMAL
        com.example.model.SubtitlePreferences(
            enabled = prefs[Keys.SUBTITLE_ENABLED] ?: false,
            size = size,
        )
    }

    val savedScreens: Flow<List<com.example.model.SavedScreen>> = context.lanCastDataStore.data.map { prefs ->
        com.example.model.SavedScreen.deserializeList(prefs[Keys.SAVED_SCREENS_JSON].orEmpty())
    }

    val hasCompletedOnboarding: Flow<Boolean> = context.lanCastDataStore.data.map { prefs ->
        prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false
    }

    val savedRunOfShow: Flow<List<com.example.model.ShowItem>> = context.lanCastDataStore.data.map { prefs ->
        com.example.model.ShowItem.deserializeList(prefs[Keys.RUN_OF_SHOW_JSON].orEmpty())
    }

    val savedScheduledBoards: Flow<List<com.example.model.ScheduledBoardEntry>> = context.lanCastDataStore.data.map { prefs ->
        com.example.model.ScheduledBoardEntry.deserializeList(prefs[Keys.SCHEDULED_BOARDS_JSON].orEmpty())
    }

    suspend fun saveResolution(preset: ResolutionPreset) {
        context.lanCastDataStore.edit { it[Keys.RESOLUTION] = preset.name }
    }

    suspend fun saveFrameRate(preset: FrameRatePreset) {
        context.lanCastDataStore.edit { it[Keys.FRAME_RATE] = preset.name }
    }

    suspend fun saveBitrate(mbps: Float) {
        context.lanCastDataStore.edit { it[Keys.BITRATE_MBPS] = mbps.coerceIn(1.0f, 12.0f) }
    }

    suspend fun saveAudioQuality(preset: AudioQualityPreset) {
        context.lanCastDataStore.edit { it[Keys.AUDIO_QUALITY] = preset.name }
    }

    suspend fun saveSoftLimiter(enabled: Boolean) {
        context.lanCastDataStore.edit { it[Keys.SOFT_LIMITER] = enabled }
    }

    suspend fun saveReceiverOffload(enabled: Boolean) {
        context.lanCastDataStore.edit { it[Keys.RECEIVER_OFFLOAD] = enabled }
    }

    suspend fun saveDiagnosticsEnabled(enabled: Boolean) {
        context.lanCastDataStore.edit { it[Keys.DIAGNOSTICS_ENABLED] = enabled }
    }

    suspend fun saveCastStreamMode(mode: CastStreamMode) {
        context.lanCastDataStore.edit { it[Keys.CAST_STREAM_MODE] = mode.name }
    }

    suspend fun saveSlideshowInterval(preset: SlideshowIntervalPreset) {
        context.lanCastDataStore.edit { it[Keys.SLIDESHOW_INTERVAL] = preset.name }
    }

    suspend fun saveKeepScreenAwake(enabled: Boolean) {
        context.lanCastDataStore.edit { it[Keys.KEEP_SCREEN_AWAKE] = enabled }
    }

    suspend fun saveDefaultLoop(enabled: Boolean) {
        context.lanCastDataStore.edit { it[Keys.DEFAULT_LOOP] = enabled }
    }

    suspend fun saveDefaultSpeed(speed: Float) {
        context.lanCastDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.5f, 2.5f) }
    }

    suspend fun saveSecurityConfig(cfg: SecurityConfig) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.PIN_ENABLED] = cfg.pinEnabled
            prefs[Keys.ACCESS_PIN] = cfg.accessPin
        }
    }

    suspend fun saveResilienceConfig(cfg: ResilienceConfig) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.REDUNDANT_STREAMING] = cfg.redundantStreamingEnabled
            prefs[Keys.TRANSPORT_MODE] = cfg.transportMode.name
            prefs[Keys.AUTO_RECONNECT] = cfg.autoReconnectEnabled
            prefs[Keys.GRACE_WINDOW] = cfg.graceWindow.name
            prefs[Keys.KEEP_WIFI_AWAKE] = cfg.keepWifiAwake
            prefs[Keys.AUTO_FAILOVER_CAST] = cfg.autoFailoverCast
            prefs[Keys.STUN_FALLBACK] = cfg.stunFallbackEnabled
            prefs[Keys.MULTI_DEVICE_OPT] = cfg.multiDeviceOptimizerEnabled
        }
    }

    suspend fun addManualDevice(name: String, ip: String, port: Int) {
        val cleanName = name.replace("|", " ").trim().ifBlank { "Smart TV ($ip)" }
        val encoded = "${ip.trim()}|$port|$cleanName"
        context.lanCastDataStore.edit { prefs ->
            val current = prefs[Keys.MANUAL_DEVICES].orEmpty().toMutableSet()
            current.removeAll { it.startsWith("${ip.trim()}|$port|") }
            current.add(encoded)
            prefs[Keys.MANUAL_DEVICES] = current
        }
    }

    suspend fun removeManualDevice(ip: String, port: Int) {
        context.lanCastDataStore.edit { prefs ->
            val current = prefs[Keys.MANUAL_DEVICES].orEmpty().toMutableSet()
            current.removeAll { it.startsWith("${ip.trim()}|$port|") }
            prefs[Keys.MANUAL_DEVICES] = current
        }
    }

    suspend fun pushRecentUrl(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        context.lanCastDataStore.edit { prefs ->
            val existing = prefs[Keys.RECENT_URLS].orEmpty()
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotBlank() && it != clean }
            val updated = (listOf(clean) + existing).take(6)
            prefs[Keys.RECENT_URLS] = updated.joinToString("\n")
        }
    }

    suspend fun saveBoardPresets(presets: List<BoardPreset>) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.BOARD_PRESETS_JSON] = BoardPreset.serializeList(presets)
        }
    }

    suspend fun saveYtDlpAutoUpdate(enabled: Boolean) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.YTDLP_AUTO_UPDATE] = enabled
        }
    }

    suspend fun saveYtDlpUpdateMeta(timestampMs: Long, version: String) {
        context.lanCastDataStore.edit { prefs ->
            if (timestampMs > 0L) prefs[Keys.YTDLP_LAST_UPDATE_MS] = timestampMs
            if (version.isNotBlank()) prefs[Keys.YTDLP_VERSION] = version
        }
    }

    suspend fun saveCloudPairingIdentity(code: String, token: String) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.CLOUD_PAIRING_CODE] = code
            prefs[Keys.CLOUD_SIGNALING_TOKEN] = token
        }
    }

    suspend fun saveAllowedCloudDevices(deviceIds: Set<String>) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.ALLOWED_CLOUD_DEVICES] = deviceIds
        }
    }

    suspend fun savePlaybackHistory(items: List<com.example.model.HistoryItem>) {
        context.lanCastDataStore.edit { prefs ->
            val trimmed = items.take(com.example.model.HistoryItem.MAX_HISTORY_ITEMS)
            prefs[Keys.HISTORY_ITEMS_JSON] = com.example.model.HistoryItem.serializeList(trimmed)
        }
    }

    suspend fun clearPlaybackHistory(keepFavorites: Boolean = true) {
        context.lanCastDataStore.edit { prefs ->
            val existing = com.example.model.HistoryItem.deserializeList(prefs[Keys.HISTORY_ITEMS_JSON].orEmpty())
            val remaining = if (keepFavorites) existing.filter { it.isFavorite } else emptyList()
            prefs[Keys.HISTORY_ITEMS_JSON] = com.example.model.HistoryItem.serializeList(remaining)
            if (!keepFavorites) prefs[Keys.RECENT_URLS] = ""
        }
    }

    suspend fun saveSubtitlePreferences(subPrefs: com.example.model.SubtitlePreferences) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.SUBTITLE_ENABLED] = subPrefs.enabled
            prefs[Keys.SUBTITLE_SIZE] = subPrefs.size.name
        }
    }

    suspend fun saveSavedScreens(items: List<com.example.model.SavedScreen>) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.SAVED_SCREENS_JSON] = com.example.model.SavedScreen.serializeList(items)
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun saveRunOfShow(items: List<com.example.model.ShowItem>) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.RUN_OF_SHOW_JSON] = com.example.model.ShowItem.serializeList(items)
        }
    }

    suspend fun saveScheduledBoards(items: List<com.example.model.ScheduledBoardEntry>) {
        context.lanCastDataStore.edit { prefs ->
            prefs[Keys.SCHEDULED_BOARDS_JSON] = com.example.model.ScheduledBoardEntry.serializeList(items)
        }
    }
}
