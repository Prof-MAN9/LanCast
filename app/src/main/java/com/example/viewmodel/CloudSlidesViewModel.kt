package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.slides.ActivePresentationState
import com.example.slides.CloudDeckItem
import com.example.slides.CloudSlidesUiState
import com.example.slides.GoogleSlidesClient
import com.example.slides.OAuthCallbackBus
import com.example.slides.OAuthPkceManager
import com.example.slides.OneDrivePowerPointClient
import com.example.slides.PresentationControlMode
import com.example.slides.PresentationScreenState
import com.example.slides.RemoteDeckProvider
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
 * Coordinates real Microsoft OneDrive (PowerPoint) and Google Slides OAuth 2.0 (PKCE)
 * syncing, local PDF deck rendering, and live remote presentation control.
 */
class CloudSlidesViewModel(application: Application) : AndroidViewModel(application) {

    private val oauthManager = OAuthPkceManager(application)
    val oneDriveClient = OneDrivePowerPointClient(application, oauthManager)
    val googleSlidesClient = GoogleSlidesClient(application, oauthManager)

    private val _uiState = MutableStateFlow(
        CloudSlidesUiState(
            oneDriveConfigured = oneDriveClient.isConfigured,
            googleSlidesConfigured = googleSlidesClient.isConfigured,
            oneDriveAccount = oneDriveClient.savedAccount(),
            googleAccount = googleSlidesClient.savedAccount(),
        ),
    )
    val uiState: StateFlow<CloudSlidesUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var autoAdvanceJob: Job? = null

    init {
        viewModelScope.launch {
            OAuthCallbackBus.callbacks.collect { uri ->
                when (uri.path) {
                    "/onedrive" -> completeOneDriveOAuth(uri)
                    "/google" -> completeGoogleOAuth(uri)
                }
            }
        }
        // Silently refresh deck lists if tokens are already stored locally.
        if (_uiState.value.oneDriveAccount != null && oneDriveClient.isConfigured) {
            refreshOneDriveDecks()
        }
        if (_uiState.value.googleAccount != null && googleSlidesClient.isConfigured) {
            refreshGoogleDecks()
        }
    }

    fun buildOneDriveSignInIntent(): Result<Intent> {
        _uiState.update { it.copy(oneDriveError = null, isAuthenticatingOneDrive = true) }
        return oneDriveClient.startSignInIntent().onFailure { err ->
            _uiState.update {
                it.copy(isAuthenticatingOneDrive = false, oneDriveError = err.localizedMessage)
            }
        }
    }

    fun buildGoogleSignInIntent(): Result<Intent> {
        _uiState.update { it.copy(googleError = null, isAuthenticatingGoogle = true) }
        return googleSlidesClient.startSignInIntent().onFailure { err ->
            _uiState.update {
                it.copy(isAuthenticatingGoogle = false, googleError = err.localizedMessage)
            }
        }
    }

    fun cancelOneDriveAuthPending() {
        _uiState.update { it.copy(isAuthenticatingOneDrive = false) }
    }

    fun cancelGoogleAuthPending() {
        _uiState.update { it.copy(isAuthenticatingGoogle = false) }
    }

    private fun completeOneDriveOAuth(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticatingOneDrive = true, oneDriveError = null) }
            val result = oneDriveClient.handleRedirect(uri)
            result.onSuccess { account ->
                _uiState.update {
                    it.copy(
                        oneDriveAccount = account,
                        isAuthenticatingOneDrive = false,
                        oneDriveError = null,
                    )
                }
                refreshOneDriveDecks()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthenticatingOneDrive = false,
                        oneDriveError = err.localizedMessage ?: "OneDrive sign-in failed.",
                    )
                }
            }
        }
    }

    private fun completeGoogleOAuth(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticatingGoogle = true, googleError = null) }
            val result = googleSlidesClient.handleRedirect(uri)
            result.onSuccess { account ->
                _uiState.update {
                    it.copy(
                        googleAccount = account,
                        isAuthenticatingGoogle = false,
                        googleError = null,
                    )
                }
                refreshGoogleDecks()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthenticatingGoogle = false,
                        googleError = err.localizedMessage ?: "Google Slides sign-in failed.",
                    )
                }
            }
        }
    }

    fun disconnectOneDrive() {
        oneDriveClient.disconnect()
        _uiState.update {
            it.copy(
                oneDriveAccount = null,
                oneDriveDecks = emptyList(),
                oneDriveError = null,
                isAuthenticatingOneDrive = false,
                isSyncingOneDrive = false,
            )
        }
    }

    fun disconnectGoogle() {
        googleSlidesClient.disconnect()
        _uiState.update {
            it.copy(
                googleAccount = null,
                googleDecks = emptyList(),
                googleError = null,
                isAuthenticatingGoogle = false,
                isSyncingGoogle = false,
            )
        }
    }

    fun refreshOneDriveDecks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingOneDrive = true, oneDriveError = null) }
            oneDriveClient.listPresentations()
                .onSuccess { decks ->
                    _uiState.update {
                        it.copy(oneDriveDecks = decks, isSyncingOneDrive = false, oneDriveError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSyncingOneDrive = false,
                            oneDriveError = err.localizedMessage ?: "Failed to sync OneDrive decks.",
                        )
                    }
                }
        }
    }

    fun refreshGoogleDecks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingGoogle = true, googleError = null) }
            googleSlidesClient.listPresentations()
                .onSuccess { decks ->
                    _uiState.update {
                        it.copy(googleDecks = decks, isSyncingGoogle = false, googleError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSyncingGoogle = false,
                            googleError = err.localizedMessage ?: "Failed to sync Google Slides decks.",
                        )
                    }
                }
        }
    }

    fun startCloudDeckPresentation(
        deck: CloudDeckItem,
        onError: (String) -> Unit,
        onBroadcastReady: (ActivePresentationState) -> Unit,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    presentation = ActivePresentationState(
                        isActive = true,
                        isPreparing = true,
                        preparingMessage = "Preparing ${deck.title}…",
                        deckId = deck.id,
                        deckKey = deck.safeCacheKey,
                        title = deck.title,
                        provider = deck.provider,
                        embedBaseUrl = deck.embedUrl,
                        webUrl = deck.webUrl,
                    ),
                )
            }
            val progressCb: (String) -> Unit = { msg ->
                _uiState.update { s ->
                    s.copy(presentation = s.presentation.copy(preparingMessage = msg))
                }
            }
            val result = when (deck.provider) {
                RemoteDeckProvider.ONEDRIVE_POWERPOINT -> oneDriveClient.syncDeckSlides(deck, progressCb)
                RemoteDeckProvider.GOOGLE_SLIDES -> googleSlidesClient.syncDeckSlides(deck, progressCb)
                RemoteDeckProvider.LOCAL_PDF -> Result.failure(IllegalArgumentException("Use local PDF loader."))
            }
            result.onSuccess { slides ->
                val ready = ActivePresentationState(
                    isActive = true,
                    isPreparing = false,
                    deckId = deck.id,
                    deckKey = deck.safeCacheKey,
                    title = deck.title,
                    provider = deck.provider,
                    slides = slides,
                    currentIndex = 0,
                    screenState = PresentationScreenState.SLIDE,
                    controlMode = PresentationControlMode.SLIDE_IMAGES,
                    embedBaseUrl = deck.embedUrl,
                    webUrl = deck.webUrl,
                    timerRunning = true,
                    elapsedSeconds = 0,
                    revision = System.currentTimeMillis(),
                )
                _uiState.update { it.copy(presentation = ready) }
                restartPresenterTimer()
                onBroadcastReady(ready)
            }.onFailure { err ->
                _uiState.update { it.copy(presentation = ActivePresentationState()) }
                onError(err.localizedMessage ?: "Could not prepare presentation.")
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
        val provider = _uiState.value.presentation.provider
        if (provider == RemoteDeckProvider.LOCAL_PDF && key.isNotBlank()) {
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
