package com.maro.youtalk

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.maro.youtalk.data.AppScreen
import com.maro.youtalk.data.AudioRouteMode
import com.maro.youtalk.ui.YouTalkViewModel
import com.maro.youtalk.ui.screens.ApiSetupScreen
import com.maro.youtalk.ui.screens.DebriefScreen
import com.maro.youtalk.ui.screens.HomeScreen
import com.maro.youtalk.ui.screens.LiveRoomScreen
import com.maro.youtalk.ui.screens.PlacementScreen
import com.maro.youtalk.ui.screens.SettingsScreen
import com.maro.youtalk.ui.theme.YouTalkTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: YouTalkViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val context = LocalContext.current
            val activity = this@MainActivity
            var lastBackPressMs by remember { mutableLongStateOf(0L) }

            val audioPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { /* Handled gracefully without crashing if denied */ }

            LaunchedEffect(Unit) {
                val perms = buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        add(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }
                audioPermissionLauncher.launch(perms.toTypedArray())
            }

            // Deterministic BackHandler rules (Section 12)
            BackHandler {
                when (state.currentScreen) {
                    AppScreen.API_SETUP, AppScreen.HOME -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs < 2000L) {
                            activity.finish()
                        } else {
                            lastBackPressMs = now
                            Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                        }
                    }
                    AppScreen.SETTINGS -> vm.navigateHome()
                    AppScreen.LIVE_ROOM -> vm.requestEndSessionDialog()
                    AppScreen.DEBRIEF -> vm.cancelDebriefAndGoHome()
                    AppScreen.PLACEMENT -> vm.handlePlacementBack()
                }
            }

            val copyText: (String) -> Unit = { txt ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("YouTalk", txt))
                vm.showToast("Copied (API key redacted)")
            }

            YouTalkTheme(
                surfaceTheme = state.settings.theme,
                accentKey = state.settings.accent
            ) {
                val c = YouTalkTheme.colors
                Box(modifier = Modifier.fillMaxSize()) {
                    when (state.currentScreen) {
                        AppScreen.API_SETUP -> ApiSetupScreen(
                            onSaveAndContinue = vm::saveApiKeyAndContinue
                        )
                        AppScreen.PLACEMENT -> PlacementScreen(
                            stageIndex = state.placementStage,
                            threadState = state.threadState,
                            profile = state.placementProfile,
                            micLevelProvider = vm::getLiveMicLevel,
                            aiLevelProvider = vm::getLiveAiLevel,
                            onActionClick = { vm.advancePlacement(activity) },
                            onSkip = vm::handlePlacementBack,
                            onEnterYouTalk = vm::enterYouTalkFromPlacement
                        )
                        AppScreen.HOME -> HomeScreen(
                            placementProfile = state.placementProfile,
                            selectedMode = state.selectedMode,
                            topicInput = state.topicInput,
                            lastDebrief = state.lastDebrief,
                            onLevelBadgeClick = { vm.openPlacement(fromSettings = false) },
                            onOpenSettings = vm::openSettings,
                            onSelectMode = vm::selectMode,
                            onTopicChange = vm::setTopicInput,
                            onPickForMe = vm::pickSampleTopic,
                            onLastDebriefClick = vm::openLastDebrief,
                            onStartSpeaking = { vm.startSpeakingSession(activity) }
                        )
                        AppScreen.LIVE_ROOM -> LiveRoomScreen(
                            mode = state.selectedMode,
                            activeTopic = state.activeTopic,
                            threadState = state.threadState,
                            isMuted = state.isMuted,
                            captionsVisible = state.captionsVisible,
                            captionSpeaker = state.lastCaptionSpeaker,
                            captionText = state.lastCaptionText,
                            hintVisible = state.hintVisible,
                            hintEyebrow = state.hintEyebrow,
                            hintText = state.hintText,
                            drillRound = state.drillRound,
                            drillRemainingSec = state.drillRemainingSec,
                            showDiagnostics = state.settings.showLiveDiagnostics,
                            diagnostics = state.diagnostics,
                            showEndDialog = state.showEndSessionDialog,
                            micLevelProvider = vm::getLiveMicLevel,
                            aiLevelProvider = vm::getLiveAiLevel,
                            onToggleCaptions = vm::toggleCaptions,
                            onToggleMute = vm::toggleMute,
                            onToggleHint = vm::toggleHint,
                            onDismissHint = vm::dismissHint,
                            onNextDrillRound = vm::nextDrillRound,
                            onEndClick = vm::requestEndSessionDialog,
                            onDismissEndDialog = vm::dismissEndSessionDialog,
                            onConfirmEndAndDebrief = vm::endLiveAndDebrief,
                            onCopyDiagnostics = copyText,
                            onToggleRouteMode = {
                                val next = if (state.settings.routeMode == AudioRouteMode.CALL_SCO) {
                                    AudioRouteMode.MEDIA_A2DP
                                } else {
                                    AudioRouteMode.CALL_SCO
                                }
                                vm.setRouteMode(activity, next)
                            },
                            onToggleAec = { vm.setAudioFx(aec = !state.settings.aecEnabled) },
                            onToggleNs = { vm.setAudioFx(ns = !state.settings.nsEnabled) },
                            onToggleAgc = { vm.setAudioFx(agc = !state.settings.agcEnabled) }
                        )
                        AppScreen.DEBRIEF -> DebriefScreen(
                            summaryChip = state.debriefSummaryChip,
                            paneState = state.debriefPane,
                            onDone = vm::cancelDebriefAndGoHome,
                            onPracticeAgain = { nextPrompt -> vm.practiceAgain(activity, nextPrompt) },
                            onRetry = { vm.retryDebrief(forceTranscriptOnly = !state.settings.includeAudioInDebrief) },
                            onTryTranscriptOnly = { vm.retryDebrief(forceTranscriptOnly = true) },
                            onCopyError = copyText
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            settings = state.settings,
                            maskedApiKey = state.maskedApiKey,
                            availableModels = state.availableModels,
                            modelsLoading = state.modelsLoading,
                            modelsError = state.modelsError,
                            testModelResult = state.testModelResult,
                            onBack = vm::navigateHome,
                            onAccentChange = vm::setAccent,
                            onThemeChange = vm::setTheme,
                            onUpdateApiKey = vm::updateApiKeyInSettings,
                            onRemoveApiKey = vm::removeApiKey,
                            onVoiceSave = vm::setAiVoice,
                            onDefaultCaptionsChange = vm::setShowTranscriptDefault,
                            onRouteModeChange = { vm.setRouteMode(activity, it) },
                            onGainChange = vm::setOutputGain,
                            onFxChange = vm::setAudioFx,
                            onPrimaryEvalModelChange = vm::setPrimaryEvalModel,
                            onFallbackEvalModelChange = vm::setFallbackEvalModel,
                            onIncludeAudioChange = vm::setIncludeAudioInDebrief,
                            onFetchModels = vm::fetchAvailableModels,
                            onTestModel = vm::testEvalModel,
                            onShowLiveDiagnosticsChange = vm::setShowLiveDiagnostics,
                            onRetakePlacement = { vm.openPlacement(fromSettings = true) },
                            onClearLocalData = vm::clearLocalData
                        )
                    }

                    if (state.showSkipPlacementDialog) {
                        AlertDialog(
                            onDismissRequest = vm::dismissSkipPlacementDialog,
                            containerColor = c.surface,
                            titleContentColor = c.text,
                            textContentColor = c.textMuted,
                            title = { Text("Skip placement?", fontWeight = FontWeight.Bold) },
                            text = { Text("You can retake the Quick Check anytime from Settings.") },
                            confirmButton = {
                                TextButton(onClick = vm::skipPlacementToHome) {
                                    Text("Skip to Home", color = c.accentText, fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = vm::dismissSkipPlacementDialog) {
                                    Text("Continue check", color = c.textMuted)
                                }
                            }
                        )
                    }

                    // Toast Pill
                    val msg = state.toastMessage
                    if (msg != null) {
                        LaunchedEffect(msg) {
                            delay(2100L)
                            vm.consumeToast()
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 12.dp)
                                .clip(CircleShape)
                                .background(c.surfaceElevated)
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        }
                    }
                }
            }
        }
    }
}
