package com.example.ui.previews

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.SavedMatch
import com.example.data.ganj.GanjSeedData
import com.example.data.ganj.PoetWithBooks
import com.example.domain.CloudSaveStatus
import com.example.domain.GamePhase
import com.example.domain.HintSuggestion
import com.example.domain.LetterSelectionMode
import com.example.domain.MoshaerehUiState
import com.example.domain.PlayerSide
import com.example.domain.PoetryTurn
import com.example.domain.SavedMatchesUiState
import com.example.domain.StarterRole
import com.example.domain.TtsPlaybackState
import com.example.domain.VoiceGender
import com.example.ui.screens.DuelScreen
import com.example.ui.screens.GanjPoetPickerScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.StartLetterSettingsSheetContent
import com.example.ui.screens.SummaryScreen
import com.example.ui.theme.MoshaerehTheme
import com.example.update.PlayUpdateUiState

private fun samplePoetsWithBooks(): List<PoetWithBooks> {
    val booksByPoet = GanjSeedData.buildSeedBooks().groupBy { it.poetId }
    return GanjSeedData.buildSeedPoets().map { poet ->
        PoetWithBooks(
            poet = poet.copy(imageUrl = ""),
            books = booksByPoet[poet.id].orEmpty()
        )
    }
}

private val sampleTurns = listOf(
    PoetryTurn(
        id = 1,
        player = PlayerSide.USER,
        verse = "بنی آدم اعضای یک پیکرند / که در آفرینش ز یک گوهرند",
        poet = "سعدی",
        book = "گلستان",
        startLetter = 'ب',
        endLetter = 'د',
        pointsEarned = 15,
        isFullCouplet = true,
        wasAutoCorrected = true,
        originalInput = "بنی آدم اعضای یک پیکرند"
    ),
    PoetryTurn(
        id = 2,
        player = PlayerSide.AI,
        verse = "دوش وقت سحر از غصه نجاتم دادند / واندر آن ظلمت شب آب حیاتم دادند",
        poet = "حافظ",
        book = "غزلیات حافظ",
        startLetter = 'د',
        endLetter = 'د',
        pointsEarned = 10,
        isFullCouplet = true
    ),
    PoetryTurn(
        id = 3,
        player = PlayerSide.USER,
        verse = "دل می‌رود ز دستم صاحبدلان خدا را / دردا که راز پنهان خواهد شد آشکارا",
        poet = "حافظ",
        book = "غزلیات حافظ",
        startLetter = 'د',
        endLetter = 'ا',
        pointsEarned = 15,
        isFullCouplet = true
    )
)

private val sampleMatches = listOf(
    SavedMatch(
        id = "local_1",
        startLetter = "ب",
        starterRole = "USER",
        userScore = 30,
        aiScore = 20,
        userVerseCount = 2,
        aiVerseCount = 2,
        hintsUsed = 0,
        surrendered = false,
        lastVersePreview = "دل می‌رود ز دستم صاحبدلان خدا را / دردا که راز پنهان خواهد شد آشکارا"
    ),
    SavedMatch(
        id = "local_2",
        startLetter = "ش",
        starterRole = "AI",
        userScore = 45,
        aiScore = 30,
        userVerseCount = 3,
        aiVerseCount = 3,
        hintsUsed = 1,
        surrendered = false,
        lastVersePreview = "بشنو از نی چون حکایت می‌کند / از جدایی‌ها شکایت می‌کند"
    )
)

@Preview(name = "HomeMainMenu", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun PreviewHomeMainMenu() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MoshaerehTheme(darkTheme = false) {
            SetupScreen(
                state = MoshaerehUiState(
                    phase = GamePhase.SETUP,
                    letterSelectionMode = LetterSelectionMode.MANUAL,
                    selectedStartLetter = 'ب',
                    starterRole = StarterRole.USER,
                    selectedPoetName = "حافظ",
                    selectedBookTitle = "غزلیات حافظ",
                    voiceGender = VoiceGender.FEMALE,
                    autoReadEnabled = true,
                    isOnlineMode = true
                ),
                isSignedIn = false,
                userDisplayName = "شاعر مهمان",
                poetsCount = GanjSeedData.buildSeedPoets().size,
                savedMatchesState = SavedMatchesUiState.Success(sampleMatches),
                playUpdateState = PlayUpdateUiState.IDLE,
                onOpenGanjPicker = {},
                onSelectAllPoets = {},
                onSetVoiceGender = {},
                onToggleAutoRead = {},
                onSelectLetterMode = {},
                onSelectManualLetter = {},
                onRollRandomLetter = {},
                onSelectStarter = {},
                onStartGame = {},
                onDeleteMatch = {},
                onOpenSignIn = {},
                onSignOut = {},
                onCheckForUpdate = {},
                onCompleteUpdate = {}
            )
        }
    }
}

@Preview(name = "GanjPoetCatalog", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun PreviewGanjPoetCatalog() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MoshaerehTheme(darkTheme = true) {
            GanjPoetPickerScreen(
                poetsWithBooks = samplePoetsWithBooks(),
                selectedPoetId = 801,
                selectedBookTitle = "غزلیات حافظ",
                onSelectAllPoets = {},
                onSelectPoetScope = { _, _, _ -> },
                onClose = {}
            )
        }
    }
}

@Preview(name = "DuelScreen", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun PreviewDuelScreen() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MoshaerehTheme(darkTheme = false) {
            DuelScreen(
                state = MoshaerehUiState(
                    phase = GamePhase.PLAYING,
                    selectedStartLetter = 'ب',
                    currentRequiredLetter = 'ا',
                    selectedPoetName = "حافظ",
                    selectedBookTitle = "غزلیات حافظ",
                    voiceGender = VoiceGender.FEMALE,
                    autoReadEnabled = true,
                    isOnlineMode = true,
                    userScore = 30,
                    aiScore = 10,
                    turns = sampleTurns,
                    activeHint = HintSuggestion(
                        letter = 'ا',
                        clue = "بیتی از حافظ (غزلیات حافظ) که با «الا یا...» آغاز می‌شود.",
                        suggestedVerse = "الا یا ایها الساقی ادر کاسا و ناولها / که عشق آسان نمود اول ولی افتاد مشکل‌ها",
                        poet = "حافظ",
                        book = "غزلیات حافظ"
                    )
                ),
                ttsPlaybackState = TtsPlaybackState(speakingTurnId = 2),
                onSetVoiceGender = {},
                onToggleAutoRead = {},
                onSpeakTurn = {},
                onPlayAllVerses = {},
                onStopSpeaking = {},
                onDismissTtsError = {},
                onUserInputChange = {},
                onSubmitVerse = {},
                onRequestHint = {},
                onApplyHintVerse = {},
                onDismissHint = {},
                onPromptSurrender = {},
                onCancelSurrender = {},
                onConfirmSurrender = {},
                onRetryAction = {},
                onDismissError = {}
            )
        }
    }
}

@Preview(name = "SummaryScreen", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
fun PreviewSummaryScreen() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MoshaerehTheme(darkTheme = false) {
            SummaryScreen(
                state = MoshaerehUiState(
                    phase = GamePhase.SUMMARY,
                    selectedStartLetter = 'ب',
                    userScore = 30,
                    aiScore = 10,
                    hintsUsed = 1,
                    turns = sampleTurns,
                    surrenderedByUser = false,
                    cloudSaveStatus = CloudSaveStatus.Saved
                ),
                ttsPlaybackState = TtsPlaybackState(),
                onSetVoiceGender = {},
                onSpeakTurn = {},
                onPlayAllVerses = {},
                onStopSpeaking = {},
                onRetryCloudSave = {},
                onPlayAgain = {},
                onBackToSetup = {}
            )
        }
    }
}

@Preview(name = "StartLetterSettings", widthDp = 412, heightDp = 720, showBackground = true)
@Composable
fun PreviewStartLetterSettings() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MoshaerehTheme(darkTheme = false) {
            Surface(modifier = Modifier.fillMaxSize()) {
                StartLetterSettingsSheetContent(
                    state = MoshaerehUiState(
                        letterSelectionMode = LetterSelectionMode.MANUAL,
                        selectedStartLetter = 'ح'
                    ),
                    onSelectLetterMode = {},
                    onSelectManualLetter = {},
                    onRollRandomLetter = {},
                    onDismiss = {}
                )
            }
        }
    }
}
