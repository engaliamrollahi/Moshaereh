package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.PersianTtsManager
import com.example.data.AiPoetryRepository
import com.example.data.NetworkConnectivityHelper
import com.example.data.OfflinePoetryRepository
import com.example.data.SavedMatch
import com.example.data.SavedMatchRepository
import com.example.data.ganj.GanjRepository
import com.example.data.ganj.PoetWithBooks
import com.example.domain.AiCallState
import com.example.domain.CloudSaveStatus
import com.example.domain.GamePhase
import com.example.domain.HintSuggestion
import com.example.domain.LetterSelectionMode
import com.example.domain.MoshaerehUiState
import com.example.domain.PersianAlphabet
import com.example.domain.PersianSpellCorrector
import com.example.domain.PlayerSide
import com.example.domain.PoetryTurn
import com.example.domain.RetryAction
import com.example.domain.SavedMatchesUiState
import com.example.domain.StarterRole
import com.example.domain.TtsPlaybackState
import com.example.domain.VoiceGender
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "MoshaerehViewModel"
private const val STOP_TIMEOUT_MILLIS = 5_000L
private const val POINTS_SINGLE_HEMISTICH = 10
private const val POINTS_FULL_COUPLET = 15
private const val POINTS_AI_TURN = 10
private const val HINT_PENALTY = 3

class MoshaerehViewModel(
    private val currentUserId: String?,
    private val savedMatchRepository: SavedMatchRepository?,
    private val ganjRepository: GanjRepository,
    private val ttsManager: PersianTtsManager,
    private val networkHelper: NetworkConnectivityHelper,
    private val repository: AiPoetryRepository = AiPoetryRepository(),
    private val offlineRepository: OfflinePoetryRepository = OfflinePoetryRepository(ganjRepository)
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MoshaerehUiState(isOnlineMode = networkHelper.isOnline())
    )
    val uiState: StateFlow<MoshaerehUiState> = _uiState.asStateFlow()

    val ttsPlaybackState: StateFlow<TtsPlaybackState> = ttsManager.playbackState

    val poetsWithBooks: StateFlow<List<PoetWithBooks>> =
        ganjRepository.allPoetsWithBooks
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val savedMatchesState: StateFlow<SavedMatchesUiState> =
        if (currentUserId != null && savedMatchRepository != null) {
            savedMatchRepository.observeMatches(currentUserId)
                .map<List<SavedMatch>, SavedMatchesUiState> { matches ->
                    SavedMatchesUiState.Success(matches)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing saved matches", rootError)
                    emit(
                        SavedMatchesUiState.Error(
                            rootError.localizedMessage ?: "خطا در دریافت تاریخچه مشاعره‌ها."
                        )
                    )
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = SavedMatchesUiState.Loading
                )
        } else {
            ganjRepository.localMatches
                .map<List<SavedMatch>, SavedMatchesUiState> { matches ->
                    SavedMatchesUiState.Success(matches)
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(SavedMatchesUiState.Success(emptyList()))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = SavedMatchesUiState.Loading
                )
        }

    init {
        viewModelScope.launch {
            try {
                ganjRepository.ensureSeeded()
                if (networkHelper.isOnline()) {
                    ganjRepository.syncGanjoorPoetImagesIfOnline()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed initializing Ganj database", e)
            }
        }
    }

    fun selectLetterMode(mode: LetterSelectionMode) {
        _uiState.update { current ->
            val updatedLetter = if (mode == LetterSelectionMode.RANDOM && current.letterSelectionMode != LetterSelectionMode.RANDOM) {
                PersianAlphabet.randomLetter(current.selectedStartLetter)
            } else {
                current.selectedStartLetter
            }
            current.copy(
                letterSelectionMode = mode,
                selectedStartLetter = updatedLetter
            )
        }
    }

    fun selectManualLetter(letter: Char) {
        _uiState.update {
            it.copy(
                letterSelectionMode = LetterSelectionMode.MANUAL,
                selectedStartLetter = letter
            )
        }
    }

    fun rollRandomLetter() {
        _uiState.update { current ->
            current.copy(
                letterSelectionMode = LetterSelectionMode.RANDOM,
                selectedStartLetter = PersianAlphabet.randomLetter(excluding = current.selectedStartLetter)
            )
        }
    }

    fun selectStarter(starter: StarterRole) {
        _uiState.update { it.copy(starterRole = starter) }
    }

    fun selectAllPoets() {
        _uiState.update {
            it.copy(
                selectedPoetId = null,
                selectedPoetName = null,
                selectedBookTitle = null
            )
        }
    }

    fun selectPoetScope(poetId: Int, poetName: String, bookTitle: String?) {
        _uiState.update {
            it.copy(
                selectedPoetId = poetId,
                selectedPoetName = poetName,
                selectedBookTitle = bookTitle?.takeIf { title -> title.isNotBlank() }
            )
        }
    }

    fun setVoiceGender(gender: VoiceGender) {
        if (_uiState.value.voiceGender != gender) {
            ttsManager.stop()
            _uiState.update { it.copy(voiceGender = gender) }
        }
    }

    fun toggleAutoRead() {
        _uiState.update { it.copy(autoReadEnabled = !it.autoReadEnabled) }
    }

    fun speakTurn(turn: PoetryTurn) {
        ttsManager.speakVerse(
            turnId = turn.id,
            verse = turn.verse,
            voiceGender = _uiState.value.voiceGender
        )
    }

    fun playAllVerses() {
        ttsManager.playAllVerses(
            turns = _uiState.value.turns,
            voiceGender = _uiState.value.voiceGender
        )
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    fun dismissTtsError() {
        ttsManager.clearError()
    }

    fun startGame() {
        ttsManager.stop()
        val startLetter = _uiState.value.selectedStartLetter
        val starter = _uiState.value.starterRole
        val onlineNow = networkHelper.isOnline()
        _uiState.update {
            it.copy(
                phase = GamePhase.PLAYING,
                isOnlineMode = onlineNow,
                currentRequiredLetter = startLetter,
                turns = emptyList(),
                userInput = "",
                inputError = null,
                userScore = 0,
                aiScore = 0,
                hintsUsed = 0,
                activeHint = null,
                isHintLoading = false,
                aiCallState = AiCallState.Idle,
                showSurrenderDialog = false,
                surrenderedByUser = false,
                cloudSaveStatus = CloudSaveStatus.Idle
            )
        }
        if (starter == StarterRole.AI) {
            fetchAiOpeningVerse(startLetter)
        }
    }

    private fun fetchAiOpeningVerse(startLetter: Char) {
        val snapshot = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(aiCallState = AiCallState.Thinking) }
            try {
                val online = networkHelper.isOnline()
                val result = if (online) {
                    try {
                        repository.generateOpeningVerse(
                            startLetter = startLetter,
                            selectedPoetName = snapshot.selectedPoetName,
                            selectedBookTitle = snapshot.selectedBookTitle
                        ).also {
                            _uiState.update { s -> s.copy(isOnlineMode = true) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Online opening failed, using offline Ganj DB fallback", e)
                        _uiState.update { s -> s.copy(isOnlineMode = false) }
                        offlineRepository.generateOpeningVerse(
                            startLetter = startLetter,
                            selectedPoetId = snapshot.selectedPoetId,
                            selectedBookTitle = snapshot.selectedBookTitle
                        )
                    }
                } else {
                    _uiState.update { s -> s.copy(isOnlineMode = false) }
                    offlineRepository.generateOpeningVerse(
                        startLetter = startLetter,
                        selectedPoetId = snapshot.selectedPoetId,
                        selectedBookTitle = snapshot.selectedBookTitle
                    )
                }

                val endLetter = PersianAlphabet.lastLetter(result.verse) ?: startLetter
                val actualStart = PersianAlphabet.firstLetter(result.verse) ?: startLetter
                val aiTurn = PoetryTurn(
                    id = 1,
                    player = PlayerSide.AI,
                    verse = result.verse,
                    poet = result.poet,
                    book = result.book,
                    startLetter = actualStart,
                    endLetter = endLetter,
                    pointsEarned = POINTS_AI_TURN,
                    isFullCouplet = result.verse.contains("/") || result.verse.contains("\n")
                )
                _uiState.update { state ->
                    state.copy(
                        turns = listOf(aiTurn),
                        currentRequiredLetter = endLetter,
                        aiScore = POINTS_AI_TURN,
                        aiCallState = AiCallState.Idle
                    )
                }
                if (_uiState.value.autoReadEnabled) {
                    speakTurn(aiTurn)
                } else {
                    ttsManager.prefetchVerse(aiTurn.verse, _uiState.value.voiceGender)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Opening verse failed", e)
                _uiState.update {
                    it.copy(
                        aiCallState = AiCallState.Error(
                            message = e.localizedMessage ?: "خطا در دریافت شعر آغازین.",
                            retryAction = RetryAction.AI_OPENING
                        )
                    )
                }
            }
        }
    }

    fun updateUserInput(text: String) {
        _uiState.update {
            it.copy(
                userInput = text,
                inputError = null
            )
        }
    }

    fun submitUserVerse() {
        val state = _uiState.value
        if (state.aiCallState is AiCallState.Thinking) return

        val trimmed = state.userInput.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(inputError = "لطفاً یک مصراع یا بیت شعر بنویسید.") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    inputError = null,
                    aiCallState = AiCallState.Thinking
                )
            }
            try {
                // 1. Run local Ganjoor database spell auto-correction FIRST
                val allDbVerses = ganjRepository.getAllVerses()
                val dbCorrection = PersianSpellCorrector.correctAgainstDatabase(trimmed, allDbVerses)
                var effectiveVerse = dbCorrection.correctedVerse
                var wasAutoCorrected = dbCorrection.wasAutoCorrected

                val firstChar = PersianAlphabet.firstLetter(effectiveVerse)
                if (firstChar == null) {
                    _uiState.update {
                        it.copy(
                            inputError = "لطفاً شعر را با حروف فارسی وارد کنید.",
                            aiCallState = AiCallState.Idle
                        )
                    }
                    return@launch
                }

                val required = state.currentRequiredLetter
                if (firstChar != required) {
                    _uiState.update {
                        it.copy(
                            inputError = "شعر شما با حرف «$firstChar» شروع شده، اما باید با حرف «$required» (${PersianAlphabet.displayName(required)}) شروع شود.",
                            aiCallState = AiCallState.Idle
                        )
                    }
                    return@launch
                }

                var endChar = PersianAlphabet.lastLetter(effectiveVerse)
                if (endChar == null) {
                    _uiState.update {
                        it.copy(
                            inputError = "حرف پایانی معتبری در شعر یافت نشد.",
                            aiCallState = AiCallState.Idle
                        )
                    }
                    return@launch
                }

                val normalizedInput = PersianAlphabet.normalizedForComparison(effectiveVerse)
                val isDuplicate = state.turns.any {
                    PersianAlphabet.normalizedForComparison(it.verse) == normalizedInput
                }
                if (isDuplicate) {
                    _uiState.update {
                        it.copy(
                            inputError = "این بیت قبلاً در همین مشاعره استفاده شده است! بیت دیگری بگویید.",
                            aiCallState = AiCallState.Idle
                        )
                    }
                    return@launch
                }

                val previousVerses = state.turns.map { it.verse }
                val online = networkHelper.isOnline()

                val aiResult = if (online) {
                    try {
                        repository.validateAndReply(
                            userVerse = effectiveVerse,
                            requiredStartLetter = required,
                            expectedAiStartLetter = endChar,
                            previousVerses = previousVerses,
                            selectedPoetName = state.selectedPoetName,
                            selectedBookTitle = state.selectedBookTitle
                        ).also {
                            _uiState.update { s -> s.copy(isOnlineMode = true) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Online AI reply failed, falling back to offline Ganj DB", e)
                        _uiState.update { s -> s.copy(isOnlineMode = false) }
                        offlineRepository.validateAndReply(
                            userVerse = effectiveVerse,
                            expectedAiStartLetter = endChar,
                            previousVerses = previousVerses,
                            detectedPoetFromDb = dbCorrection.matchedPoet,
                            detectedBookFromDb = dbCorrection.matchedBook,
                            selectedPoetId = state.selectedPoetId,
                            selectedBookTitle = state.selectedBookTitle
                        )
                    }
                } else {
                    _uiState.update { s -> s.copy(isOnlineMode = false) }
                    offlineRepository.validateAndReply(
                        userVerse = effectiveVerse,
                        expectedAiStartLetter = endChar,
                        previousVerses = previousVerses,
                        detectedPoetFromDb = dbCorrection.matchedPoet,
                        detectedBookFromDb = dbCorrection.matchedBook,
                        selectedPoetId = state.selectedPoetId,
                        selectedBookTitle = state.selectedBookTitle
                    )
                }

                if (!aiResult.isValidVerse) {
                    _uiState.update {
                        it.copy(
                            inputError = aiResult.validationMessage.ifBlank {
                                "متن واردشده به نظر یک مصراع یا بیت شعر معتبر فارسی نیست."
                            },
                            aiCallState = AiCallState.Idle
                        )
                    }
                    return@launch
                }

                // Apply online spell correction if DB didn't already replace it and AI returned a valid corrected spelling
                if (!wasAutoCorrected &&
                    aiResult.correctedUserVerse.isNotBlank() &&
                    PersianAlphabet.normalizedForComparison(aiResult.correctedUserVerse) != PersianAlphabet.normalizedForComparison(effectiveVerse) &&
                    PersianAlphabet.firstLetter(aiResult.correctedUserVerse) == required
                ) {
                    effectiveVerse = aiResult.correctedUserVerse
                    endChar = PersianAlphabet.lastLetter(effectiveVerse) ?: endChar
                    wasAutoCorrected = true
                }

                val isCouplet = aiResult.isFullCouplet || effectiveVerse.contains("/") || effectiveVerse.contains("\n")
                val earnedPoints = if (isCouplet) POINTS_FULL_COUPLET else POINTS_SINGLE_HEMISTICH

                val finalUserPoet = dbCorrection.matchedPoet?.takeIf { it.isNotBlank() }
                    ?: aiResult.detectedPoet.ifBlank { "سروده کاربر" }
                val finalUserBook = dbCorrection.matchedBook?.takeIf { it.isNotBlank() }
                    ?: aiResult.detectedBook

                val userTurnId = state.turns.size + 1
                val userTurn = PoetryTurn(
                    id = userTurnId,
                    player = PlayerSide.USER,
                    verse = effectiveVerse,
                    poet = finalUserPoet,
                    book = finalUserBook,
                    startLetter = PersianAlphabet.firstLetter(effectiveVerse) ?: firstChar,
                    endLetter = endChar,
                    pointsEarned = earnedPoints,
                    isFullCouplet = isCouplet,
                    wasAutoCorrected = wasAutoCorrected,
                    originalInput = if (wasAutoCorrected) trimmed else ""
                )

                if (aiResult.aiVerse.isBlank()) {
                    _uiState.update { current ->
                        current.copy(
                            turns = current.turns + userTurn,
                            userScore = current.userScore + earnedPoints,
                            userInput = "",
                            activeHint = null,
                            aiCallState = AiCallState.Error(
                                message = "بیتی با حرف «$endChar» یافت نشد.",
                                retryAction = RetryAction.NONE
                            )
                        )
                    }
                    return@launch
                }

                val aiStart = PersianAlphabet.firstLetter(aiResult.aiVerse) ?: endChar
                val aiEnd = PersianAlphabet.lastLetter(aiResult.aiVerse) ?: endChar
                val aiTurn = PoetryTurn(
                    id = userTurnId + 1,
                    player = PlayerSide.AI,
                    verse = aiResult.aiVerse,
                    poet = aiResult.aiPoet,
                    book = aiResult.aiBook,
                    startLetter = aiStart,
                    endLetter = aiEnd,
                    pointsEarned = POINTS_AI_TURN,
                    isFullCouplet = aiResult.aiVerse.contains("/") || aiResult.aiVerse.contains("\n")
                )

                _uiState.update { current ->
                    current.copy(
                        turns = current.turns + userTurn + aiTurn,
                        currentRequiredLetter = aiEnd,
                        userScore = current.userScore + earnedPoints,
                        aiScore = current.aiScore + POINTS_AI_TURN,
                        userInput = "",
                        inputError = null,
                        activeHint = null,
                        aiCallState = AiCallState.Idle
                    )
                }
                if (_uiState.value.autoReadEnabled) {
                    speakTurn(aiTurn)
                } else {
                    ttsManager.prefetchVerse(aiTurn.verse, _uiState.value.voiceGender)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Submit verse failed", e)
                _uiState.update {
                    it.copy(
                        aiCallState = AiCallState.Error(
                            message = e.localizedMessage ?: "خطا در پردازش بیت.",
                            retryAction = RetryAction.USER_SUBMIT
                        )
                    )
                }
            }
        }
    }

    fun requestHint() {
        val state = _uiState.value
        if (state.isHintLoading || state.aiCallState is AiCallState.Thinking) return

        val requiredLetter = state.currentRequiredLetter
        val previousVerses = state.turns.map { it.verse }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isHintLoading = true,
                    aiCallState = AiCallState.Idle
                )
            }
            try {
                val online = networkHelper.isOnline()
                val hint = if (online) {
                    try {
                        repository.generateHint(
                            requiredLetter = requiredLetter,
                            previousVerses = previousVerses,
                            selectedPoetName = state.selectedPoetName,
                            selectedBookTitle = state.selectedBookTitle
                        ).also {
                            _uiState.update { s -> s.copy(isOnlineMode = true) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Online hint failed, using offline Ganj DB hint", e)
                        _uiState.update { s -> s.copy(isOnlineMode = false) }
                        offlineRepository.generateHint(
                            requiredLetter = requiredLetter,
                            previousVerses = previousVerses,
                            selectedPoetId = state.selectedPoetId,
                            selectedBookTitle = state.selectedBookTitle
                        )
                    }
                } else {
                    _uiState.update { s -> s.copy(isOnlineMode = false) }
                    offlineRepository.generateHint(
                        requiredLetter = requiredLetter,
                        previousVerses = previousVerses,
                        selectedPoetId = state.selectedPoetId,
                        selectedBookTitle = state.selectedBookTitle
                    )
                }

                _uiState.update { current ->
                    current.copy(
                        isHintLoading = false,
                        hintsUsed = current.hintsUsed + 1,
                        userScore = maxOf(0, current.userScore - HINT_PENALTY),
                        activeHint = HintSuggestion(
                            letter = requiredLetter,
                            clue = hint.clue,
                            suggestedVerse = hint.suggestedVerse,
                            poet = hint.poet,
                            book = hint.book
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Hint failed", e)
                _uiState.update {
                    it.copy(
                        isHintLoading = false,
                        aiCallState = AiCallState.Error(
                            message = e.localizedMessage ?: "خطا در دریافت راهنمایی.",
                            retryAction = RetryAction.HINT
                        )
                    )
                }
            }
        }
    }

    fun applyHintVerse() {
        val hint = _uiState.value.activeHint ?: return
        if (hint.suggestedVerse.isNotBlank()) {
            _uiState.update {
                it.copy(
                    userInput = hint.suggestedVerse,
                    inputError = null
                )
            }
        }
    }

    fun dismissHint() {
        _uiState.update { it.copy(activeHint = null) }
    }

    fun retryLastAction() {
        val errorState = _uiState.value.aiCallState as? AiCallState.Error ?: return
        when (errorState.retryAction) {
            RetryAction.AI_OPENING -> fetchAiOpeningVerse(_uiState.value.selectedStartLetter)
            RetryAction.USER_SUBMIT -> submitUserVerse()
            RetryAction.HINT -> requestHint()
            RetryAction.NONE -> _uiState.update { it.copy(aiCallState = AiCallState.Idle) }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(aiCallState = AiCallState.Idle) }
    }

    fun promptSurrender() {
        _uiState.update { it.copy(showSurrenderDialog = true) }
    }

    fun cancelSurrender() {
        _uiState.update { it.copy(showSurrenderDialog = false) }
    }

    fun confirmSurrender() {
        ttsManager.stop()
        _uiState.update {
            it.copy(
                showSurrenderDialog = false,
                surrenderedByUser = true,
                phase = GamePhase.SUMMARY,
                aiCallState = AiCallState.Idle,
                isHintLoading = false
            )
        }
        saveCurrentMatch()
    }

    fun saveCurrentMatch() {
        val snapshot = _uiState.value
        if (snapshot.turns.isEmpty() || snapshot.cloudSaveStatus is CloudSaveStatus.Saving || snapshot.cloudSaveStatus is CloudSaveStatus.Saved) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(cloudSaveStatus = CloudSaveStatus.Saving) }

            if (currentUserId != null && savedMatchRepository != null && networkHelper.isOnline()) {
                val result = savedMatchRepository.saveMatch(
                    startLetter = snapshot.selectedStartLetter,
                    starterRole = snapshot.starterRole.name,
                    userScore = snapshot.userScore,
                    aiScore = snapshot.aiScore,
                    userVerseCount = snapshot.userVerseCount,
                    aiVerseCount = snapshot.aiVerseCount,
                    hintsUsed = snapshot.hintsUsed,
                    surrendered = snapshot.surrenderedByUser,
                    lastVersePreview = snapshot.lastTurn?.verse.orEmpty()
                )
                _uiState.update { current ->
                    result.fold(
                        onSuccess = { current.copy(cloudSaveStatus = CloudSaveStatus.Saved) },
                        onFailure = { error ->
                            current.copy(
                                cloudSaveStatus = CloudSaveStatus.Error(
                                    error.localizedMessage ?: "خطا در ذخیره امتیاز."
                                )
                            )
                        }
                    )
                }
            } else {
                try {
                    ganjRepository.saveLocalMatch(
                        startLetter = snapshot.selectedStartLetter,
                        starterRole = snapshot.starterRole.name,
                        userScore = snapshot.userScore,
                        aiScore = snapshot.aiScore,
                        userVerseCount = snapshot.userVerseCount,
                        aiVerseCount = snapshot.aiVerseCount,
                        hintsUsed = snapshot.hintsUsed,
                        surrendered = snapshot.surrenderedByUser,
                        lastVersePreview = snapshot.lastTurn?.verse.orEmpty()
                    )
                    _uiState.update { it.copy(cloudSaveStatus = CloudSaveStatus.Saved) }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            cloudSaveStatus = CloudSaveStatus.Error(
                                e.localizedMessage ?: "خطا در ذخیره محلی امتیاز."
                            )
                        )
                    }
                }
            }
        }
    }

    fun deleteSavedMatch(matchId: String) {
        viewModelScope.launch {
            if (currentUserId != null && savedMatchRepository != null && !matchId.startsWith("local_")) {
                savedMatchRepository.deleteMatch(matchId)
            } else {
                ganjRepository.deleteLocalMatch(matchId)
            }
        }
    }

    fun backToSetup() {
        ttsManager.stop()
        _uiState.update {
            it.copy(
                phase = GamePhase.SETUP,
                isOnlineMode = networkHelper.isOnline(),
                turns = emptyList(),
                userInput = "",
                inputError = null,
                activeHint = null,
                aiCallState = AiCallState.Idle,
                showSurrenderDialog = false,
                cloudSaveStatus = CloudSaveStatus.Idle
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsManager.release()
    }
}
