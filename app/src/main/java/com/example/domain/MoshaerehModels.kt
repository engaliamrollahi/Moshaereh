package com.example.domain

import com.example.data.SavedMatch

enum class LetterSelectionMode {
    MANUAL,
    RANDOM
}

enum class StarterRole {
    USER,
    AI
}

enum class PlayerSide {
    USER,
    AI
}

enum class GamePhase {
    SETUP,
    PLAYING,
    SUMMARY
}

data class PoetryTurn(
    val id: Int,
    val player: PlayerSide,
    val verse: String,
    val poet: String,
    val startLetter: Char,
    val endLetter: Char,
    val pointsEarned: Int,
    val isFullCouplet: Boolean
)

data class HintSuggestion(
    val letter: Char,
    val clue: String,
    val suggestedVerse: String,
    val poet: String
)

sealed interface AiCallState {
    data object Idle : AiCallState
    data object Thinking : AiCallState
    data class Error(val message: String, val retryAction: RetryAction) : AiCallState
}

enum class RetryAction {
    NONE,
    AI_OPENING,
    USER_SUBMIT,
    HINT
}

sealed interface SavedMatchesUiState {
    data object Loading : SavedMatchesUiState
    data class Success(val matches: List<SavedMatch>) : SavedMatchesUiState
    data class Error(val message: String) : SavedMatchesUiState
}

sealed interface CloudSaveStatus {
    data object Idle : CloudSaveStatus
    data object Saving : CloudSaveStatus
    data object Saved : CloudSaveStatus
    data class Error(val message: String) : CloudSaveStatus
}

data class MoshaerehUiState(
    val phase: GamePhase = GamePhase.SETUP,
    val letterSelectionMode: LetterSelectionMode = LetterSelectionMode.MANUAL,
    val selectedStartLetter: Char = 'ا',
    val starterRole: StarterRole = StarterRole.USER,
    val currentRequiredLetter: Char = 'ا',
    val turns: List<PoetryTurn> = emptyList(),
    val userInput: String = "",
    val inputError: String? = null,
    val userScore: Int = 0,
    val aiScore: Int = 0,
    val hintsUsed: Int = 0,
    val activeHint: HintSuggestion? = null,
    val isHintLoading: Boolean = false,
    val aiCallState: AiCallState = AiCallState.Idle,
    val showSurrenderDialog: Boolean = false,
    val surrenderedByUser: Boolean = false,
    val cloudSaveStatus: CloudSaveStatus = CloudSaveStatus.Idle
) {
    val userVerseCount: Int get() = turns.count { it.player == PlayerSide.USER }
    val aiVerseCount: Int get() = turns.count { it.player == PlayerSide.AI }
    val lastTurn: PoetryTurn? get() = turns.lastOrNull()
}
