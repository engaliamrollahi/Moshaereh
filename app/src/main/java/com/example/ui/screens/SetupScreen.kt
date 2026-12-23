package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LetterSelectionMode
import com.example.domain.MoshaerehUiState
import com.example.domain.SavedMatchesUiState
import com.example.domain.StarterRole
import com.example.domain.VoiceGender
import com.example.ui.theme.GanjGold
import com.example.ui.theme.GanjGoldLight
import com.example.ui.theme.GanjInk
import com.example.ui.theme.GanjMuted
import com.example.ui.theme.GanjSurface
import com.example.ui.theme.GanjVermilion
import com.example.update.PlayUpdateUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    state: MoshaerehUiState,
    isSignedIn: Boolean,
    userDisplayName: String,
    poetsCount: Int,
    savedMatchesState: SavedMatchesUiState,
    playUpdateState: PlayUpdateUiState,
    onOpenGanjPicker: () -> Unit,
    onSelectAllPoets: () -> Unit,
    onSetVoiceGender: (VoiceGender) -> Unit,
    onToggleAutoRead: () -> Unit,
    onSelectLetterMode: (LetterSelectionMode) -> Unit,
    onSelectManualLetter: (Char) -> Unit,
    onRollRandomLetter: () -> Unit,
    onSelectStarter: (StarterRole) -> Unit,
    onStartGame: () -> Unit,
    onDeleteMatch: (String) -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onCompleteUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var activeSettingsSection by remember { mutableStateOf<SetupSettingsSection?>(null) }

    val savedMatchesCount = (savedMatchesState as? SavedMatchesUiState.Success)?.matches?.size ?: 0
    val poetSummary = when {
        state.selectedPoetName.isNullOrBlank() -> stringResource(R.string.settings_all_poets_short)
        state.selectedBookTitle.isNullOrBlank() -> state.selectedPoetName
        else -> "${state.selectedPoetName} • ${state.selectedBookTitle}"
    }
    val letterSummary = if (state.letterSelectionMode == LetterSelectionMode.MANUAL) {
        "${stringResource(R.string.settings_manual_short)} • «${state.selectedStartLetter}»"
    } else {
        "${stringResource(R.string.settings_random_short)} • «${state.selectedStartLetter}»"
    }
    val starterSummary = if (state.starterRole == StarterRole.USER) {
        stringResource(R.string.settings_starter_user_short)
    } else {
        stringResource(R.string.settings_starter_ai_short)
    }
    val voiceSummary = buildString {
        append(
            if (state.voiceGender == VoiceGender.FEMALE) {
                stringResource(R.string.tts_voice_female)
            } else {
                stringResource(R.string.tts_voice_male)
            }
        )
        append(" • ")
        append(
            if (state.autoReadEnabled) {
                stringResource(R.string.settings_tts_on)
            } else {
                stringResource(R.string.settings_tts_off)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 600.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Compact Clean Header Bar
            MainHubTopBar(
                isOnlineMode = state.isOnlineMode,
                onOpenAccountSettings = { activeSettingsSection = SetupSettingsSection.ACCOUNT }
            )

            // Play Flexible In-App Update Ready Banner
            if (playUpdateState == PlayUpdateUiState.DOWNLOADED) {
                PlayUpdateReadyBanner(onCompleteUpdate = onCompleteUpdate)
            }

            // Hero Card with Active Setup Overview Pills
            HeroOverviewCard(
                poetSummary = poetSummary,
                letterSummary = letterSummary,
                starterSummary = starterSummary,
                voiceSummary = voiceSummary,
                isOnlineMode = state.isOnlineMode
            )

            // Clean Main Menu Section Header (like Zaban-Eshareh organized hub)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.menu_section_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.menu_section_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Featured Poet Catalog Banner Entry (direct tab-free Ganj catalog)
            PoetCatalogMenuCard(
                poetSummary = poetSummary,
                poetsCount = poetsCount,
                isCustomScope = !state.selectedPoetName.isNullOrBlank(),
                onOpenGanjPicker = onOpenGanjPicker,
                onResetAllPoets = onSelectAllPoets
            )

            // Organized 2x2 Main Menu Category Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MenuGridTile(
                    title = stringResource(R.string.menu_letter_title),
                    valueText = letterSummary,
                    icon = if (state.letterSelectionMode == LetterSelectionMode.MANUAL) {
                        Icons.Filled.EditNote
                    } else {
                        Icons.Filled.Casino
                    },
                    accentColor = MaterialTheme.colorScheme.primary,
                    accentContainer = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { activeSettingsSection = SetupSettingsSection.START_LETTER },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_letter_settings_tile")
                )
                MenuGridTile(
                    title = stringResource(R.string.menu_starter_title),
                    valueText = starterSummary,
                    icon = if (state.starterRole == StarterRole.USER) {
                        Icons.Filled.Person
                    } else {
                        Icons.Filled.AutoAwesome
                    },
                    accentColor = MaterialTheme.colorScheme.secondary,
                    accentContainer = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { activeSettingsSection = SetupSettingsSection.STARTER },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_starter_settings_tile")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MenuGridTile(
                    title = stringResource(R.string.menu_voice_title),
                    valueText = voiceSummary,
                    icon = Icons.Filled.VolumeUp,
                    accentColor = MaterialTheme.colorScheme.primary,
                    accentContainer = MaterialTheme.colorScheme.primaryContainer,
                    onClick = { activeSettingsSection = SetupSettingsSection.VOICE },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_voice_settings_tile")
                )
                MenuGridTile(
                    title = stringResource(R.string.menu_history_title),
                    valueText = stringResource(R.string.settings_matches_count_fmt, savedMatchesCount),
                    icon = Icons.Filled.History,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    accentContainer = MaterialTheme.colorScheme.tertiaryContainer,
                    onClick = { activeSettingsSection = SetupSettingsSection.HISTORY },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_history_settings_tile")
                )
            }

            // Full-width Account & Updates Menu Row
            MenuListRowCard(
                title = stringResource(R.string.menu_account_title),
                subtitle = if (isSignedIn) userDisplayName else stringResource(R.string.auth_guest_label),
                badgeText = stringResource(R.string.version_label),
                icon = Icons.Filled.AccountCircle,
                onClick = { activeSettingsSection = SetupSettingsSection.ACCOUNT },
                modifier = Modifier.testTag("menu_account_settings_row")
            )

            Spacer(Modifier.height(6.dp))
        }

        // Pinned Primary Start CTA Bar
        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onStartGame,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_game_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.start_game_button)} با حرف «${state.selectedStartLetter}»",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }

    // Dedicated Modal Bottom Sheet for each settings category
    val section = activeSettingsSection
    if (section != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSettingsSection = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            when (section) {
                SetupSettingsSection.START_LETTER -> StartLetterSettingsSheetContent(
                    state = state,
                    onSelectLetterMode = onSelectLetterMode,
                    onSelectManualLetter = onSelectManualLetter,
                    onRollRandomLetter = onRollRandomLetter,
                    onDismiss = { activeSettingsSection = null }
                )

                SetupSettingsSection.STARTER -> StarterSettingsSheetContent(
                    state = state,
                    onSelectStarter = onSelectStarter,
                    onDismiss = { activeSettingsSection = null }
                )

                SetupSettingsSection.VOICE -> VoiceSettingsSheetContent(
                    voiceGender = state.voiceGender,
                    autoReadEnabled = state.autoReadEnabled,
                    onSetVoiceGender = onSetVoiceGender,
                    onToggleAutoRead = onToggleAutoRead,
                    onDismiss = { activeSettingsSection = null }
                )

                SetupSettingsSection.HISTORY -> HistorySettingsSheetContent(
                    savedMatchesState = savedMatchesState,
                    onDeleteMatch = onDeleteMatch,
                    onDismiss = { activeSettingsSection = null }
                )

                SetupSettingsSection.ACCOUNT -> AccountSettingsSheetContent(
                    isSignedIn = isSignedIn,
                    displayName = userDisplayName,
                    isOnlineMode = state.isOnlineMode,
                    playUpdateState = playUpdateState,
                    onOpenSignIn = onOpenSignIn,
                    onSignOut = onSignOut,
                    onCheckForUpdate = onCheckForUpdate,
                    onCompleteUpdate = onCompleteUpdate,
                    onDismiss = { activeSettingsSection = null }
                )
            }
        }
    }
}

@Composable
private fun MainHubTopBar(
    isOnlineMode: Boolean,
    onOpenAccountSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (isOnlineMode) {
                        stringResource(R.string.mode_online_ai)
                    } else {
                        stringResource(R.string.mode_offline_ganj)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = stringResource(R.string.version_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            IconButton(
                onClick = onOpenAccountSettings,
                modifier = Modifier.testTag("top_bar_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.menu_account_title),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayUpdateReadyBanner(
    onCompleteUpdate: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.SystemUpdateAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(R.string.update_downloaded_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onCompleteUpdate,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("install_play_update_button")
            ) {
                Text(
                    text = stringResource(R.string.update_install_now),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroOverviewCard(
    poetSummary: String,
    letterSummary: String,
    starterSummary: String,
    voiceSummary: String,
    isOnlineMode: Boolean
) {
    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_poetry_banner),
                contentDescription = stringResource(R.string.app_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC06282D),
                                Color(0xA606282D),
                                Color(0xF0041E22)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isOnlineMode) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isOnlineMode) {
                                    stringResource(R.string.mode_online_ai)
                                } else {
                                    stringResource(R.string.mode_offline_ganj)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.app_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF6E7C6)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.setup_hero_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFDF7EA),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeroStatusChip(text = letterSummary)
                        HeroStatusChip(text = poetSummary)
                        HeroStatusChip(text = "شروع: $starterSummary")
                        HeroStatusChip(text = voiceSummary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatusChip(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFF6E7C6),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PoetCatalogMenuCard(
    poetSummary: String,
    poetsCount: Int,
    isCustomScope: Boolean,
    onOpenGanjPicker: () -> Unit,
    onResetAllPoets: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = GanjSurface),
        border = BorderStroke(1.5.dp, GanjGold),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onOpenGanjPicker)
            .testTag("open_ganj_picker_button")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(GanjVermilion.copy(alpha = 0.22f))
                        .border(1.5.dp, GanjGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (!isCustomScope) Icons.Filled.AllInclusive else Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = GanjGoldLight,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.menu_poet_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = GanjInk
                    )
                    Text(
                        text = "$poetSummary • ${stringResource(R.string.settings_poets_count_fmt, poetsCount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GanjMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCustomScope) {
                    IconButton(
                        onClick = onResetAllPoets,
                        modifier = Modifier.testTag("reset_all_poets_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AllInclusive,
                            contentDescription = stringResource(R.string.poet_scope_all),
                            tint = GanjGoldLight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.poet_scope_choose),
                    tint = GanjGoldLight
                )
            }
        }
    }
}

@Composable
private fun MenuGridTile(
    title: String,
    valueText: String,
    icon: ImageVector,
    accentColor: Color,
    accentContainer: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(126.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MenuListRowCard(
    title: String,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
