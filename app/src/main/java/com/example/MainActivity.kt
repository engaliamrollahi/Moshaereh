package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.PersianTtsManager
import com.example.data.NetworkConnectivityHelper
import com.example.data.SavedMatchRepository
import com.example.data.ganj.GanjDatabase
import com.example.data.ganj.GanjRepository
import com.example.domain.GamePhase
import com.example.ui.MoshaerehViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.screens.DuelScreen
import com.example.ui.screens.GanjPoetPickerScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.SummaryScreen
import com.example.ui.theme.MoshaerehTheme
import com.example.update.PlayInAppUpdateManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MoshaerehTheme {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var showOptionalAuthScreen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(user) {
        if (user != null) {
            showOptionalAuthScreen = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        key(user?.uid ?: "guest") {
            MoshaerehAppContent(
                currentUserId = user?.uid,
                isSignedIn = user != null,
                userDisplayName = user?.displayName?.takeIf { it.isNotBlank() }
                    ?: user?.email?.takeIf { it.isNotBlank() }
                    ?: "شاعر مهمان",
                onOpenSignIn = { showOptionalAuthScreen = true }
            )
        }

        AnimatedVisibility(
            visible = showOptionalAuthScreen && user == null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AuthScreen(
                onAuthSuccess = { showOptionalAuthScreen = false },
                onDismiss = { showOptionalAuthScreen = false }
            )
        }
    }
}

@Composable
private fun MoshaerehAppContent(
    currentUserId: String?,
    isSignedIn: Boolean,
    userDisplayName: String,
    onOpenSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Lightweight Google Play Flexible In-App Updates
    val playUpdateManager = remember(context) { PlayInAppUpdateManager(context) }
    val playUpdateState by playUpdateManager.updateState.collectAsStateWithLifecycle()
    val updateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        playUpdateManager.resumeIfDownloaded()
    }

    DisposableEffect(playUpdateManager) {
        playUpdateManager.register()
        playUpdateManager.checkForFlexibleUpdate(updateLauncher)
        onDispose {
            playUpdateManager.unregister()
        }
    }

    val viewModel: MoshaerehViewModel = viewModel(
        key = currentUserId ?: "guest",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val networkHelper = NetworkConnectivityHelper(app)
                val savedMatchRepo = if (currentUserId != null) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    SavedMatchRepository(FirebaseFirestore.getInstance(databaseId))
                } else {
                    null
                }
                val ganjDao = GanjDatabase.getInstance(app).ganjDao()
                MoshaerehViewModel(
                    currentUserId = currentUserId,
                    savedMatchRepository = savedMatchRepo,
                    ganjRepository = GanjRepository(ganjDao),
                    ttsManager = PersianTtsManager(app, networkHelper),
                    networkHelper = networkHelper
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedMatchesState by viewModel.savedMatchesState.collectAsStateWithLifecycle()
    val poetsWithBooks by viewModel.poetsWithBooks.collectAsStateWithLifecycle()
    val ttsPlaybackState by viewModel.ttsPlaybackState.collectAsStateWithLifecycle()

    var showGanjPicker by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.phase,
            label = "game_phase_transition",
            modifier = Modifier.fillMaxSize()
        ) { phase ->
            when (phase) {
                GamePhase.SETUP -> SetupScreen(
                    state = state,
                    isSignedIn = isSignedIn,
                    userDisplayName = userDisplayName,
                    poetsCount = poetsWithBooks.size,
                    savedMatchesState = savedMatchesState,
                    playUpdateState = playUpdateState,
                    onOpenGanjPicker = { showGanjPicker = true },
                    onSelectAllPoets = viewModel::selectAllPoets,
                    onSetVoiceGender = viewModel::setVoiceGender,
                    onToggleAutoRead = viewModel::toggleAutoRead,
                    onSelectLetterMode = viewModel::selectLetterMode,
                    onSelectManualLetter = viewModel::selectManualLetter,
                    onRollRandomLetter = viewModel::rollRandomLetter,
                    onSelectStarter = viewModel::selectStarter,
                    onStartGame = viewModel::startGame,
                    onDeleteMatch = viewModel::deleteSavedMatch,
                    onOpenSignIn = onOpenSignIn,
                    onSignOut = {
                        signOut(credentialManager = credentialManager, scope = scope)
                    },
                    onCheckForUpdate = {
                        playUpdateManager.checkForFlexibleUpdate(updateLauncher)
                    },
                    onCompleteUpdate = {
                        playUpdateManager.completeUpdate()
                    }
                )

                GamePhase.PLAYING -> DuelScreen(
                    state = state,
                    ttsPlaybackState = ttsPlaybackState,
                    onSetVoiceGender = viewModel::setVoiceGender,
                    onToggleAutoRead = viewModel::toggleAutoRead,
                    onSpeakTurn = viewModel::speakTurn,
                    onPlayAllVerses = viewModel::playAllVerses,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onDismissTtsError = viewModel::dismissTtsError,
                    onUserInputChange = viewModel::updateUserInput,
                    onSubmitVerse = viewModel::submitUserVerse,
                    onRequestHint = viewModel::requestHint,
                    onApplyHintVerse = viewModel::applyHintVerse,
                    onDismissHint = viewModel::dismissHint,
                    onPromptSurrender = viewModel::promptSurrender,
                    onCancelSurrender = viewModel::cancelSurrender,
                    onConfirmSurrender = viewModel::confirmSurrender,
                    onRetryAction = viewModel::retryLastAction,
                    onDismissError = viewModel::dismissError
                )

                GamePhase.SUMMARY -> SummaryScreen(
                    state = state,
                    ttsPlaybackState = ttsPlaybackState,
                    onSetVoiceGender = viewModel::setVoiceGender,
                    onSpeakTurn = viewModel::speakTurn,
                    onPlayAllVerses = viewModel::playAllVerses,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onRetryCloudSave = viewModel::saveCurrentMatch,
                    onPlayAgain = viewModel::startGame,
                    onBackToSetup = viewModel::backToSetup
                )
            }
        }

        AnimatedVisibility(
            visible = showGanjPicker,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            GanjPoetPickerScreen(
                poetsWithBooks = poetsWithBooks,
                selectedPoetId = state.selectedPoetId,
                selectedBookTitle = state.selectedBookTitle,
                onSelectAllPoets = viewModel::selectAllPoets,
                onSelectPoetScope = viewModel::selectPoetScope,
                onClose = { showGanjPicker = false }
            )
        }
    }
}
