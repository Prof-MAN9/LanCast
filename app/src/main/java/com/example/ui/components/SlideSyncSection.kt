package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOutFromGoogle
import com.example.data.SlideSyncRepository
import com.example.model.BoardEmbedHelper
import com.example.model.SlideDeck
import com.example.model.SlideProvider
import com.example.model.SlideSyncFilter
import com.example.model.SlideSyncUiState
import com.example.model.UserSyncProfile
import com.example.ui.theme.JetBrainsMono
import com.example.viewmodel.SlideSyncViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SlideSyncCard(
    onCastDeckToBoard: (url: String, label: String) -> Unit,
    onOpenOneDrivePicker: () -> Unit,
    onOpenGoogleDrivePicker: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        SlideSyncSignedOutCard(
            onAuthSuccess = { onMessage("Signed in with Google. Slide sync active.") },
            onAuthError = { msg -> onMessage(msg) },
            modifier = modifier,
        )
    } else {
        key(user.uid) {
            SlideSyncAuthenticatedCard(
                user = user,
                onCastDeckToBoard = onCastDeckToBoard,
                onOpenOneDrivePicker = onOpenOneDrivePicker,
                onOpenGoogleDrivePicker = onOpenGoogleDrivePicker,
                onMessage = onMessage,
                modifier = modifier,
            )
        }
    }
}

@Composable
fun AccountSyncSettingsCard(
    onOpenSlidesLibrary: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isBusy by remember { mutableStateOf(false) }

    StudioCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Cloud Slide Sync",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        val user = currentUser
        if (user == null) {
            Text(
                text = stringResource(R.string.slide_sync_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    isBusy = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isBusy = false
                            onMessage("Signed in with Google. Slide sync active.")
                        },
                        onAuthError = { msg ->
                            isBusy = false
                            onMessage(msg)
                        },
                        onAuthCancelled = { isBusy = false },
                    )
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("settings_google_signin_button"),
            ) {
                Text(if (isBusy) "Signing in…" else stringResource(R.string.slide_sync_google_sign_in), maxLines = 1)
            }
        } else {
            Text(
                text = "Connected as ${user.email.orEmpty().ifBlank { user.displayName ?: "Google user" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onOpenSlidesLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_open_slides_library_button"),
                ) {
                    Text("Open Slides", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        signOutFromGoogle(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = { onMessage("Signed out of Google Slide Sync.") },
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_google_signout_button"),
                ) {
                    Text(stringResource(R.string.slide_sync_sign_out), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SlideSyncSignedOutCard(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }

    StudioCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = cs.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(R.string.slide_sync_title),
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.slide_sync_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                isSigningIn = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        isSigningIn = false
                        onAuthSuccess()
                    },
                    onAuthError = { msg ->
                        isSigningIn = false
                        onAuthError(msg)
                    },
                    onAuthCancelled = {
                        isSigningIn = false
                    },
                )
            },
            enabled = !isSigningIn,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("slide_sync_google_signin_button"),
        ) {
            if (isSigningIn) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = cs.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text("Signing in…", maxLines = 1)
            } else {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.slide_sync_google_sign_in), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Also supports syncing OneDrive PowerPoint links & Microsoft account references once signed in.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.85f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun SlideSyncAuthenticatedCard(
    user: FirebaseUser,
    onCastDeckToBoard: (url: String, label: String) -> Unit,
    onOpenOneDrivePicker: () -> Unit,
    onOpenGoogleDrivePicker: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val syncViewModel: SlideSyncViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SlideSyncViewModel(
                    repository = SlideSyncRepository(db),
                    currentUserId = user.uid,
                )
            }
        },
    )

    val profileState by syncViewModel.profileState.collectAsStateWithLifecycle()
    val decksState by syncViewModel.decksState.collectAsStateWithLifecycle()
    val isBusy by syncViewModel.isBusy.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf(SlideSyncFilter.ALL) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDeck by remember { mutableStateOf<SlideDeck?>(null) }
    var showOneDriveDialog by remember { mutableStateOf(false) }
    var defaultNewProvider by remember { mutableStateOf(SlideProvider.GOOGLE_SLIDES) }

    LaunchedEffect(user.uid) {
        syncViewModel.ensureProfile(user)
    }

    val profile = (profileState as? SlideSyncUiState.Success)?.data
    val oneDriveEnabled = profile?.oneDriveEnabled == true
    val oneDriveHint = profile?.oneDriveAccountHint.orEmpty()

    StudioCard(modifier = modifier) {
        // Header: Google Account + Sign Out
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cs.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Google account connected",
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName?.ifBlank { null } ?: "Google Account",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = user.email.orEmpty().ifBlank { "Cloud sync active" },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    signOutFromGoogle(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { onMessage("Signed out of Google Slide Sync.") },
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("slide_sync_sign_out_button"),
            ) {
                Text(stringResource(R.string.slide_sync_sign_out), maxLines = 1)
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
        Spacer(Modifier.height(12.dp))

        // OneDrive / PowerPoint Connection Card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = cs.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = stringResource(R.string.slide_sync_onedrive_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurface,
                    )
                    Text(
                        text = when {
                            oneDriveEnabled && oneDriveHint.isNotBlank() -> "Linked: $oneDriveHint"
                            oneDriveEnabled -> "OneDrive PowerPoint sync enabled"
                            else -> "Not linked yet · tap Link to configure"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (oneDriveEnabled) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = { showOneDriveDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("slide_sync_onedrive_link_button"),
                ) {
                    Text(if (oneDriveEnabled) "Manage" else "Link", maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Quick Add Actions (Google Slides + PowerPoint OneDrive)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    defaultNewProvider = SlideProvider.GOOGLE_SLIDES
                    showAddDialog = true
                },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("slide_sync_add_google_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Slides", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = {
                    defaultNewProvider = SlideProvider.ONEDRIVE_POWERPOINT
                    showAddDialog = true
                },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("slide_sync_add_onedrive_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add PPTX Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SlideSyncFilter.entries.forEach { filter ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter },
                    label = { Text(filter.label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("slide_sync_filter_${filter.name.lowercase(Locale.US)}"),
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Decks List
        when (val state = decksState) {
            is SlideSyncUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Syncing presentations…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            is SlideSyncUiState.Error -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            is SlideSyncUiState.Success -> {
                val filtered = remember(state.data, activeFilter) {
                    when (activeFilter) {
                        SlideSyncFilter.ALL -> state.data
                        SlideSyncFilter.GOOGLE_SLIDES -> state.data.filter {
                            it.resolvedProvider() == SlideProvider.GOOGLE_SLIDES
                        }
                        SlideSyncFilter.ONEDRIVE_POWERPOINT -> state.data.filter {
                            it.resolvedProvider() == SlideProvider.ONEDRIVE_POWERPOINT
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.slide_sync_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.forEach { deck ->
                            SyncedDeckItem(
                                deck = deck,
                                onCast = {
                                    onCastDeckToBoard(deck.effectiveCastUrl(), deck.title)
                                },
                                onOpenExternal = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(deck.url)),
                                        )
                                    }.onFailure {
                                        onMessage("Could not open link on this device.")
                                    }
                                },
                                onEdit = { editingDeck = deck },
                                onDelete = {
                                    syncViewModel.deleteDeck(deck.id) { result ->
                                        result.onSuccess { onMessage("Removed \"${deck.title}\".") }
                                            .onFailure { onMessage(it.localizedMessage ?: "Failed to delete deck.") }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        DeckEditorDialog(
            initialDeck = null,
            initialProvider = defaultNewProvider,
            isBusy = isBusy,
            onDismiss = { showAddDialog = false },
            onSave = { title, provider, url, notes ->
                syncViewModel.addDeck(title, provider, url, notes) { result ->
                    result.onSuccess {
                        showAddDialog = false
                        onMessage("Synced \"$title\".")
                    }.onFailure {
                        onMessage(it.localizedMessage ?: "Failed to save deck.")
                    }
                }
            },
        )
    }

    editingDeck?.let { deck ->
        DeckEditorDialog(
            initialDeck = deck,
            initialProvider = deck.resolvedProvider(),
            isBusy = isBusy,
            onDismiss = { editingDeck = null },
            onSave = { title, provider, url, notes ->
                syncViewModel.updateDeck(deck.id, title, provider, url, notes, deck.fileName) { result ->
                    result.onSuccess {
                        editingDeck = null
                        onMessage("Updated \"$title\".")
                    }.onFailure {
                        onMessage(it.localizedMessage ?: "Failed to update deck.")
                    }
                }
            },
        )
    }

    if (showOneDriveDialog) {
        OneDriveConnectionDialog(
            profile = profile,
            isBusy = isBusy,
            onDismiss = { showOneDriveDialog = false },
            onPickFromOneDrive = {
                showOneDriveDialog = false
                onOpenOneDrivePicker()
            },
            onSave = { hint, enabled ->
                syncViewModel.saveOneDriveConnection(hint, enabled) { result ->
                    result.onSuccess {
                        showOneDriveDialog = false
                        onMessage(
                            if (enabled) "OneDrive PowerPoint sync saved." else "OneDrive link disabled.",
                        )
                    }.onFailure {
                        onMessage(it.localizedMessage ?: "Failed to update OneDrive settings.")
                    }
                }
            },
        )
    }
}

@Composable
private fun SyncedDeckItem(
    deck: SlideDeck,
    onCast: () -> Unit,
    onOpenExternal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val provider = deck.resolvedProvider()
    val updatedLabel = remember(deck.updatedAt, deck.createdAt) {
        val ts = deck.updatedAt ?: deck.createdAt
        if (ts == null) "Syncing…"
        else SimpleDateFormat("MMM d, h:mm a", Locale.US).format(ts.toDate())
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("slide_deck_item_${deck.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (provider == SlideProvider.GOOGLE_SLIDES) {
                        cs.primaryContainer
                    } else {
                        cs.secondaryContainer
                    },
                ) {
                    Text(
                        text = provider.shortLabel.uppercase(Locale.US),
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (provider == SlideProvider.GOOGLE_SLIDES) {
                            cs.onPrimaryContainer
                        } else {
                            cs.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = updatedLabel,
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = cs.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = deck.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = deck.url,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (deck.notes.isNotBlank()) {
                    Text(
                        text = deck.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilledTonalButton(
                    onClick = onCast,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("slide_deck_cast_${deck.id}"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tv),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Cast", maxLines = 1)
                }
                IconButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.testTag("slide_deck_open_${deck.id}"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_in_new),
                        contentDescription = "Open ${deck.title}",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("slide_deck_edit_${deck.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit ${deck.title}",
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("slide_deck_delete_${deck.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete ${deck.title}",
                        tint = cs.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckEditorDialog(
    initialDeck: SlideDeck?,
    initialProvider: SlideProvider,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, provider: SlideProvider, url: String, notes: String) -> Unit,
) {
    var provider by remember(initialDeck, initialProvider) {
        mutableStateOf(initialDeck?.resolvedProvider() ?: initialProvider)
    }
    var title by remember(initialDeck) { mutableStateOf(initialDeck?.title.orEmpty()) }
    var url by remember(initialDeck) { mutableStateOf(initialDeck?.url.orEmpty()) }
    var notes by remember(initialDeck) { mutableStateOf(initialDeck?.notes.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialDeck == null) "Add Synced Deck" else "Edit Synced Deck") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SlideProvider.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = SlideProvider.entries.size,
                            ),
                            selected = provider == item,
                            onClick = { provider = item },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(item.shortLabel, maxLines = 1)
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(120)
                        errorText = null
                    },
                    label = { Text("Title") },
                    placeholder = { Text("Q4 Keynote") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slide_deck_dialog_title"),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it.take(2048)
                        errorText = null
                    },
                    label = { Text("Share Link (https://)") },
                    placeholder = { Text(provider.placeholderUrl) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slide_deck_dialog_url"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(1000) },
                    label = { Text("Presenter Notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slide_deck_dialog_notes"),
                )
                errorText?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanUrl = url.trim()
                    when {
                        cleanTitle.isEmpty() -> errorText = "Enter a deck title."
                        !BoardEmbedHelper.isSafeHttpUrl(cleanUrl) ->
                            errorText = "Enter a valid http:// or https:// link."
                        else -> onSave(cleanTitle, provider, cleanUrl, notes.trim())
                    }
                },
                modifier = Modifier.testTag("slide_deck_dialog_save"),
            ) {
                Text(if (isBusy) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun OneDriveConnectionDialog(
    profile: UserSyncProfile?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPickFromOneDrive: () -> Unit,
    onSave: (accountHint: String, enabled: Boolean) -> Unit,
) {
    var enabled by remember(profile) { mutableStateOf(profile?.oneDriveEnabled ?: true) }
    var accountHint by remember(profile) { mutableStateOf(profile?.oneDriveAccountHint.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.slide_sync_onedrive_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.slide_sync_onedrive_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Enable OneDrive Sync", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("onedrive_dialog_switch"),
                    )
                }
                OutlinedTextField(
                    value = accountHint,
                    onValueChange = { accountHint = it.take(254) },
                    label = { Text("Microsoft / OneDrive email") },
                    placeholder = { Text("name@outlook.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onedrive_dialog_email_input"),
                )
                OutlinedButton(
                    onClick = onPickFromOneDrive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("onedrive_dialog_picker_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_description),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Browse OneDrive Files", maxLines = 1)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = { onSave(accountHint.trim(), enabled) },
                modifier = Modifier.testTag("onedrive_dialog_save_button"),
            ) {
                Text(if (isBusy) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
