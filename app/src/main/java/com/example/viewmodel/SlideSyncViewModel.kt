package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SlideSyncRepository
import com.example.model.SlideDeck
import com.example.model.SlideProvider
import com.example.model.SlideSyncUiState
import com.example.model.UserSyncProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SlideSyncViewModel(
    private val repository: SlideSyncRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profileState: StateFlow<SlideSyncUiState<UserSyncProfile?>> =
        repository.observeProfile(currentUserId)
            .map<UserSyncProfile?, SlideSyncUiState<UserSyncProfile?>> { SlideSyncUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing sync profile", rootError)
                emit(SlideSyncUiState.Error(rootError.message ?: "Unable to load sync profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SlideSyncUiState.Loading,
            )

    val decksState: StateFlow<SlideSyncUiState<List<SlideDeck>>> =
        repository.observeDecks(currentUserId)
            .map<List<SlideDeck>, SlideSyncUiState<List<SlideDeck>>> { SlideSyncUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing synced slide decks", rootError)
                emit(SlideSyncUiState.Error(rootError.message ?: "Unable to load synced slides."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = SlideSyncUiState.Loading,
            )

    fun ensureProfile(user: FirebaseUser) {
        viewModelScope.launch {
            repository.ensureProfile(user)
        }
    }

    fun saveOneDriveConnection(
        accountHint: String,
        enabled: Boolean,
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveOneDriveConnection(currentUserId, accountHint, enabled)
            _isBusy.value = false
            onResult(result)
        }
    }

    fun addDeck(
        title: String,
        provider: SlideProvider,
        rawUrl: String,
        notes: String,
        fileName: String = "",
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addDeck(currentUserId, title, provider, rawUrl, notes, fileName)
            _isBusy.value = false
            onResult(result)
        }
    }

    fun updateDeck(
        deckId: String,
        title: String,
        provider: SlideProvider,
        rawUrl: String,
        notes: String,
        fileName: String = "",
        onResult: (Result<Unit>) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateDeck(currentUserId, deckId, title, provider, rawUrl, notes, fileName)
            _isBusy.value = false
            onResult(result)
        }
    }

    fun deleteDeck(deckId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteDeck(currentUserId, deckId)
            _isBusy.value = false
            onResult(result)
        }
    }

    private companion object {
        const val TAG = "SlideSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
