package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.slides.ActivePresentationState
import com.example.slides.CloudDeckItem
import com.example.slides.CloudSlidesUiState
import com.example.slides.PresentationControlMode
import com.example.slides.PresentationScreenState
import com.example.slides.RemoteDeckProvider
import com.example.slides.SharedPresentationLinkClient
import com.example.slides.SharedPresentationLoadResult
import com.example.slides.SlidePdfRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates zero-account presentation loading from publicly shared
 * ("Anyone with the link") Google Slides, PowerPoint/OneDrive, and PDF links,
 * plus local PDF decks and live phone presenter remote control.
 */
class CloudSlidesViewModel(application: Application) : AndroidViewModel(application) {

    private val sharedLinkClient = SharedPresentationLinkClient()

    private val _uiState = MutableStateFlow(CloudSlidesUiState())
    val uiState: StateFlow<CloudSlidesUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var autoAdvanceJob: Job? = null

    fun clearSharedLinkError() {
        _uiState.update { it.copy(sharedLinkError = null) }
    }

    fun startSharedLinkPresentation(
        rawUrl: String,
        customTitle: String = "",
        onNotice: (String) -> Unit = {},
        onError: (String) -> Unit,
        onBroadcastReady: (ActivePresentationState) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingSharedLink = true,
                    sharedLinkError = null,
                    presentation = ActivePresentationState(
                        isActive = true,
                        isPreparing = true,
                        preparingMessage = "Loading shared slides…",
                        title = customTitle.trim().ifBlank { "Shared Presentation" },
                    ),
                )
            }
            val result = sharedLinkClient.loadPresentation(
                context = getApplication(),
                rawUrl = rawUrl,
                customTitle = customTitle,
                onProgress = { msg ->
                    _uiState.update { s ->
                        s.copy(presentation = s.presentation.copy(preparingMessage = msg))
                    }
                },
            )
            result.onSuccess { loaded ->
                when (loaded) {
                    is SharedPresentationLoadResult.RenderedSlides -> {
                        val r = loaded.resolved
                        recordRecentDeck(
                            CloudDeckItem(
                                id = r.deckKey,
                                provider = r.provider,
                                title = r.title,
                                webUrl = r.normalizedUrl,
                                embedUrl = r.embedUrl,
                                slideCountHint = loaded.slides.size,
                            ),
                        )
                        val ready = ActivePresentationState(
                            isActive = true,
                            isPreparing = false,
                            deckId = r.deckKey,
                            deckKey = r.deckKey,
                            title = r.title,
                            provider = r.provider,
                            slides = loaded.slides,
                            currentIndex = 0,
                            screenState = PresentationScreenState.SLIDE,
                            controlMode = PresentationControlMode.SLIDE_IMAGES,
                            embedBaseUrl = r.embedUrl,
                            webUrl = r.normalizedUrl,
                            timerRunning = true,
                            elapsedSeconds = 0,
                            revision = System.currentTimeMillis(),
                        )
                        _uiState.update {
                            it.copy(
                                isLoadingSharedLink = false,
                                sharedLinkError = null,
                                presentation = ready,
                            )
                        }
                        restartPresenterTimer()
                        onBroadcastReady(ready)
                    }
                    is SharedPresentationLoadResult.LiveEmbedFallback -> {
                        val r = loaded.resolved
                        recordRecentDeck(
                            CloudDeckItem(
                                id = r.deckKey,
                                provider = r.provider,
                                title = r.title,
                                webUrl = r.normalizedUrl,
                                embedUrl = r.embedUrl,
                            ),
                        )
                        val ready = ActivePresentationState(
                            isActive = true,
                            isPreparing = false,
                            deckId = r.deckKey,
                            deckKey = r.deckKey,
                            title = r.title,
                            provider = r.provider,
                            slides = emptyList(),
                            currentIndex = 0,
                            screenState = PresentationScreenState.SLIDE,
                            controlMode = PresentationControlMode.LIVE_EMBED,
                            embedBaseUrl = r.embedUrl,
                            webUrl = r.normalizedUrl,
                            timerRunning = true,
                            elapsedSeconds = 0,
                            revision = System.currentTimeMillis(),
                        )
                        _uiState.update {
                            it.copy(
                                isLoadingSharedLink = false,
                                sharedLinkError = null,
                                presentation = ready,
                            )
                        }
                        restartPresenterTimer()
                        onNotice(loaded.notice)
                        onBroadcastReady(ready)
                    }
                }
            }.onFailure { err ->
                val msg = err.localizedMessage
                    ?: "Could not load slides. Make sure sharing is set to 'Anyone with the link'."
                _uiState.update {
                    it.copy(
                        isLoadingSharedLink = false,
                        sharedLinkError = msg,
                        presentation = ActivePresentationState(),
                    )
                }
                onError(msg)
            }
        }
    }

    fun startLocalPdfPresentation(
        uri: Uri,
        onError: (String) -> Unit,
        onBroadcastReady: (ActivePresentationState) -> Unit,
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val title = resolveDisplayName(ctx, uri).substringBeforeLast('.').ifBlank { "Local PDF" }
            val key = "pdf_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            _uiState.update {
                it.copy(
                    presentation = ActivePresentationState(
                        isActive = true,
                        isPreparing = true,
                        preparingMessage = "Rendering $title…",
                        deckId = key,
                        deckKey = key,
                        title = title,
                        provider = RemoteDeckProvider.LOCAL_PDF,
                    ),
                )
            }
            val result = SlidePdfRenderer.renderPdfUri(
                context = ctx,
                uri = uri,
                deckKey = key,
                deckTitle = title,
                onProgress = { idx, total ->
                    _uiState.update { s ->
                        s.copy(presentation = s.presentation.copy(preparingMessage = "Rendering page $idx of $total…"))
                    }
                },
            )
            result.onSuccess { slides ->
                val ready = ActivePresentationState(
                    isActive = true,
                    isPreparing = false,
                    deckId = key,
                    deckKey = key,
                    title = title,
                    provider = RemoteDeckProvider.LOCAL_PDF,
                    slides = slides,
                    currentIndex = 0,
                    screenState = PresentationScreenState.SLIDE,
                    controlMode = PresentationControlMode.SLIDE_IMAGES,
                    timerRunning = true,
                    elapsedSeconds = 0,
                    revision = System.currentTimeMillis(),
                )
                _uiState.update { it.copy(presentation = ready) }
                restartPresenterTimer()
                onBroadcastReady(ready)
            }.onFailure { err ->
                _uiState.update { it.copy(presentation = ActivePresentationState()) }
                onError(err.localizedMessage ?: "Could not open PDF.")
            }
        }
    }

    private fun recordRecentDeck(deck: CloudDeckItem) {
        _uiState.update { s ->
            val updated = (listOf(deck) + s.recentSharedDecks.filterNot { it.webUrl == deck.webUrl }).take(6)
            s.copy(recentSharedDecks = updated)
        }
    }

    fun goToSlide(index: Int, onBroadcast: (ActivePresentationState) -> Unit) {
        val current = _uiState.value.presentation
        if (!current.isActive || current.slides.isEmpty()) return
        val bounded = index.coerceIn(0, current.slides.lastIndex)
        val next = current.copy(
            currentIndex = bounded,
            screenState = PresentationScreenState.SLIDE,
            revision = System.currentTimeMillis(),
        )
        _uiState.update { it.copy(presentation = next) }
        onBroadcast(next)
    }

    fun nextSlide(onBroadcast: (ActivePresentationState) -> Unit) {
        val cur = _uiState.value.presentation
        if (!cur.isActive || cur.currentIndex >= cur.slides.lastIndex) return
        goToSlide(cur.currentIndex + 1, onBroadcast)
    }

    fun previousSlide(onBroadcast: (ActivePresentationState) -> Unit) {
        val cur = _uiState.value.presentation
        if (!cur.isActive || cur.currentIndex <= 0) return
        goToSlide(cur.currentIndex - 1, onBroadcast)
    }

    fun toggleScreenState(target: PresentationScreenState, onBroadcast: (ActivePresentationState) -> Unit) {
        val cur = _uiState.value.presentation
        if (!cur.isActive) return
        val nextState = if (cur.screenState == target) PresentationScreenState.SLIDE else target
        val next = cur.copy(screenState = nextState, revision = System.currentTimeMillis())
        _uiState.update { it.copy(presentation = next) }
        onBroadcast(next)
    }

    fun setControlMode(mode: PresentationControlMode, onBroadcast: (ActivePresentationState) -> Unit) {
        val cur = _uiState.value.presentation
        if (!cur.isActive) return
        if (mode == PresentationControlMode.LIVE_EMBED && !cur.canUseEmbedMode) return
        val next = cur.copy(controlMode = mode, screenState = PresentationScreenState.SLIDE, revision = System.currentTimeMillis())
        _uiState.update { it.copy(presentation = next) }
        onBroadcast(next)
    }

    fun toggleTimer() {
        val cur = _uiState.value.presentation
        if (!cur.isActive) return
        val nextRunning = !cur.timerRunning
        _uiState.update { it.copy(presentation = cur.copy(timerRunning = nextRunning)) }
        if (nextRunning) restartPresenterTimer() else timerJob?.cancel()
    }

    fun resetTimer() {
        _uiState.update { s ->
            s.copy(presentation = s.presentation.copy(elapsedSeconds = 0))
        }
    }

    fun toggleAutoAdvance(onBroadcast: (ActivePresentationState) -> Unit) {
        val cur = _uiState.value.presentation
        if (!cur.isActive) return
        val nextEnabled = !cur.autoAdvanceEnabled
        _uiState.update { it.copy(presentation = cur.copy(autoAdvanceEnabled = nextEnabled)) }
        autoAdvanceJob?.cancel()
        if (nextEnabled) {
            autoAdvanceJob = viewModelScope.launch {
                while (isActive) {
                    val waitSec = _uiState.value.presentation.autoAdvanceSeconds.coerceIn(3, 120)
                    delay(waitSec * 1000L)
                    val p = _uiState.value.presentation
                    if (!p.isActive || !p.autoAdvanceEnabled || p.slides.isEmpty()) break
                    if (p.screenState != PresentationScreenState.SLIDE) continue
                    val nextIdx = if (p.currentIndex < p.slides.lastIndex) p.currentIndex + 1 else 0
                    goToSlide(nextIdx, onBroadcast)
                }
            }
        }
    }

    fun cycleAutoAdvanceSeconds() {
        val options = listOf(5, 10, 15, 30)
        _uiState.update { s ->
            val cur = s.presentation.autoAdvanceSeconds
            val idx = options.indexOf(cur)
            val next = options[(idx + 1) % options.size]
            s.copy(presentation = s.presentation.copy(autoAdvanceSeconds = next))
        }
    }

    fun endPresentation(onStopBroadcast: () -> Unit) {
        timerJob?.cancel()
        autoAdvanceJob?.cancel()
        val key = _uiState.value.presentation.deckKey
        if (key.isNotBlank()) {
            SlidePdfRenderer.clearDeckCache(getApplication(), key)
        }
        _uiState.update { it.copy(presentation = ActivePresentationState()) }
        onStopBroadcast()
    }

    private fun restartPresenterTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val p = _uiState.value.presentation
                if (!p.isActive || !p.timerRunning) break
                _uiState.update { s ->
                    s.copy(presentation = s.presentation.copy(elapsedSeconds = s.presentation.elapsedSeconds + 1))
                }
            }
        }
    }

    private fun resolveDisplayName(app: Application, uri: Uri): String {
        var name = ""
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !c.isNull(idx)) name = c.getString(idx).orEmpty()
                }
            }
        }
        return name.ifBlank { uri.lastPathSegment?.substringAfterLast('/').orEmpty() }
    }

    override fun onCleared() {
        timerJob?.cancel()
        autoAdvanceJob?.cancel()
        super.onCleared()
    }
}
