package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SlideProvider(
    val label: String,
    val shortLabel: String,
    val placeholderUrl: String,
) {
    GOOGLE_SLIDES(
        label = "Google Slides",
        shortLabel = "Slides",
        placeholderUrl = "https://docs.google.com/presentation/d/…",
    ),
    ONEDRIVE_POWERPOINT(
        label = "PowerPoint (OneDrive)",
        shortLabel = "OneDrive",
        placeholderUrl = "https://onedrive.live.com/… or https://1drv.ms/…",
    ),
    ;

    companion object {
        fun fromRaw(raw: String?): SlideProvider =
            entries.firstOrNull { it.name == raw } ?: GOOGLE_SLIDES

        fun inferFromUrl(url: String): SlideProvider {
            val lower = url.lowercase()
            return if (
                lower.contains("onedrive.live.com") ||
                lower.contains("1drv.ms") ||
                lower.contains("sharepoint.com") ||
                lower.contains("office.com") ||
                lower.endsWith(".pptx") ||
                lower.endsWith(".ppt")
            ) {
                ONEDRIVE_POWERPOINT
            } else {
                GOOGLE_SLIDES
            }
        }
    }
}

enum class SlideSyncFilter(val label: String) {
    ALL("All"),
    GOOGLE_SLIDES("Google Slides"),
    ONEDRIVE_POWERPOINT("OneDrive"),
}

@Keep
@IgnoreExtraProperties
data class UserSyncProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val oneDriveAccountHint: String = "",
    val oneDriveEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SlideDeck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val provider: String = SlideProvider.GOOGLE_SLIDES.name,
    val url: String = "",
    val embedUrl: String = "",
    val notes: String = "",
    val fileName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedProvider(): SlideProvider = SlideProvider.fromRaw(provider)

    fun effectiveCastUrl(): String = embedUrl.ifBlank { url }
}

sealed interface SlideSyncUiState<out T> {
    data object Loading : SlideSyncUiState<Nothing>
    data class Success<T>(val data: T) : SlideSyncUiState<T>
    data class Error(val message: String) : SlideSyncUiState<Nothing>
}
