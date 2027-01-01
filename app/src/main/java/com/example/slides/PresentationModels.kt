package com.example.slides

import java.util.Locale

enum class RemoteDeckProvider(
    val label: String,
    val shortLabel: String,
) {
    ONEDRIVE_POWERPOINT("OneDrive PowerPoint", "OneDrive"),
    GOOGLE_SLIDES("Google Slides", "Slides"),
    LOCAL_PDF("Local PDF", "PDF"),
    ;

    companion object {
        fun fromRaw(raw: String?): RemoteDeckProvider =
            entries.firstOrNull { it.name == raw } ?: LOCAL_PDF
    }
}

enum class PresentationControlMode(val label: String) {
    SLIDE_IMAGES("Slides"),
    LIVE_EMBED("Embed"),
}

enum class PresentationScreenState {
    SLIDE,
    BLACKOUT,
    WHITE_SCREEN,
}

data class CloudAccountInfo(
    val provider: RemoteDeckProvider,
    val displayName: String,
    val email: String,
    val isConnected: Boolean,
)

data class CloudDeckItem(
    val id: String,
    val provider: RemoteDeckProvider,
    val title: String,
    val webUrl: String,
    val embedUrl: String = "",
    val mimeType: String = "",
    val modifiedTime: String = "",
    val sizeBytes: Long = 0L,
    val fileName: String = "",
    val slideCountHint: Int = 0,
) {
    val safeCacheKey: String
        get() {
            val prefix = when (provider) {
                RemoteDeckProvider.ONEDRIVE_POWERPOINT -> "od"
                RemoteDeckProvider.GOOGLE_SLIDES -> "gs"
                RemoteDeckProvider.LOCAL_PDF -> "pdf"
            }
            val cleaned = id
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                .take(48)
                .ifBlank { "deck" }
            return "${prefix}_$cleaned"
        }

    fun isPdfFile(): Boolean {
        val lowerName = fileName.lowercase(Locale.US)
        val lowerTitle = title.lowercase(Locale.US)
        val lowerMime = mimeType.lowercase(Locale.US)
        return lowerMime == "application/pdf" || lowerName.endsWith(".pdf") || lowerTitle.endsWith(".pdf")
    }
}

data class PresentationSlide(
    val index: Int,
    val title: String,
    val imageFileName: String,
    val absoluteImagePath: String,
    val speakerNotes: String = "",
    val remoteObjectId: String = "",
)

data class ActivePresentationState(
    val isActive: Boolean = false,
    val isPreparing: Boolean = false,
    val preparingMessage: String = "",
    val deckId: String = "",
    val deckKey: String = "",
    val title: String = "",
    val provider: RemoteDeckProvider = RemoteDeckProvider.LOCAL_PDF,
    val slides: List<PresentationSlide> = emptyList(),
    val currentIndex: Int = 0,
    val screenState: PresentationScreenState = PresentationScreenState.SLIDE,
    val controlMode: PresentationControlMode = PresentationControlMode.SLIDE_IMAGES,
    val embedBaseUrl: String = "",
    val webUrl: String = "",
    val autoAdvanceEnabled: Boolean = false,
    val autoAdvanceSeconds: Int = 10,
    val timerRunning: Boolean = false,
    val elapsedSeconds: Int = 0,
    val revision: Long = 0L,
) {
    val currentSlide: PresentationSlide?
        get() = slides.getOrNull(currentIndex)

    val slideCount: Int
        get() = slides.size

    val canUseEmbedMode: Boolean
        get() = embedBaseUrl.isNotBlank() &&
            (embedBaseUrl.startsWith("https://", ignoreCase = true) || embedBaseUrl.startsWith("http://", ignoreCase = true))

    fun formattedElapsed(): String {
        val total = elapsedSeconds.coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun activeEmbedUrl(): String {
        if (!canUseEmbedMode) return ""
        val slideObjId = currentSlide?.remoteObjectId.orEmpty()
        return if (provider == RemoteDeckProvider.GOOGLE_SLIDES && slideObjId.isNotBlank()) {
            val base = embedBaseUrl.substringBefore("#")
            val sep = if (base.contains("?")) "&" else "?"
            if (base.contains("slide=")) base else "$base${sep}slide=id.$slideObjId"
        } else {
            embedBaseUrl
        }
    }
}

data class CloudSlidesUiState(
    val oneDriveConfigured: Boolean = false,
    val googleSlidesConfigured: Boolean = false,
    val oneDriveAccount: CloudAccountInfo? = null,
    val googleAccount: CloudAccountInfo? = null,
    val oneDriveDecks: List<CloudDeckItem> = emptyList(),
    val googleDecks: List<CloudDeckItem> = emptyList(),
    val isSyncingOneDrive: Boolean = false,
    val isSyncingGoogle: Boolean = false,
    val isAuthenticatingOneDrive: Boolean = false,
    val isAuthenticatingGoogle: Boolean = false,
    val oneDriveError: String? = null,
    val googleError: String? = null,
    val presentation: ActivePresentationState = ActivePresentationState(),
)
