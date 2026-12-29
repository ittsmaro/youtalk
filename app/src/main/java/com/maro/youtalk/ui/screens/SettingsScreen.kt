package com.maro.youtalk.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.BuildConfig
import com.maro.youtalk.data.AccentKey
import com.maro.youtalk.data.AudioRouteMode
import com.maro.youtalk.data.ModelConfig
import com.maro.youtalk.data.SurfaceTheme
import com.maro.youtalk.data.UserSettings
import com.maro.youtalk.data.VOICE_PRESETS
import com.maro.youtalk.network.AvailableModelInfo
import com.maro.youtalk.network.ModelTestResult
import com.maro.youtalk.ui.components.YouTalkToggle
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: UserSettings,
    maskedApiKey: String,
    availableModels: List<AvailableModelInfo>,
    modelsLoading: Boolean,
    modelsError: String?,
    testModelResult: ModelTestResult?,
    onBack: () -> Unit,
    onAccentChange: (AccentKey) -> Unit,
    onThemeChange: (SurfaceTheme) -> Unit,
    onUpdateApiKey: (String) -> Unit,
    onRemoveApiKey: () -> Unit,
    onVoiceSave: (String) -> Unit,
    onDefaultCaptionsChange: (Boolean) -> Unit,
    onRouteModeChange: (AudioRouteMode) -> Unit,
    onGainChange: (Float) -> Unit,
    onFxChange: (Boolean?, Boolean?, Boolean?) -> Unit,
    onPrimaryEvalModelChange: (String) -> Unit,
    onFallbackEvalModelChange: (String) -> Unit,
    onIncludeAudioChange: (Boolean) -> Unit,
    onFetchModels: () -> Unit,
    onTestModel: (String) -> Unit,
    onShowLiveDiagnosticsChange: (Boolean) -> Unit,
    onRetakePlacement: () -> Unit,
    onClearLocalData: () -> Unit
) {
    val c = YouTalkTheme.colors
    val context = LocalContext.current
    var editorOpen by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var customVoice by remember(settings.aiVoice) { mutableStateOf(settings.aiVoice) }
    var primaryDraft by remember(settings.primaryEvalModelId) { mutableStateOf(settings.primaryEvalModelId) }
    var fallbackDraft by remember(settings.fallbackEvalModelId) { mutableStateOf(settings.fallbackEvalModelId) }
    var clearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(clearConfirm) {
        if (clearConfirm) {
            delay(3000L)
            clearConfirm = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.border, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = c.text,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text("Settings", style = YouTalkType.SettingsHeader, color = c.text)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Accent Color & 2. Appearance
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Accent Color", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                    Text(
                        text = settings.accent.displayName,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accentText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentSoft)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentKey.entries.forEach { acc ->
                        val active = acc == settings.accent
                        val swatchColor = when (acc) {
                            AccentKey.YELLOW -> Color(0xFFFFD60A)
                            AccentKey.TEAL -> Color(0xFF2DD4BF)
                            AccentKey.BLUE -> Color(0xFF5EA0FF)
                            AccentKey.CORAL -> Color(0xFFFF7A59)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) c.accentSoft else c.bg)
                                .border(1.dp, if (active) c.accent else c.border, RoundedCornerShape(16.dp))
                                .clickable { onAccentChange(acc) }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(22.dp).background(swatchColor, CircleShape))
                            Text(
                                text = acc.shortLabel,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (active) c.text else c.textMuted
                            )
                        }
                    }
                }

                HorizontalDivider(color = c.border)

                // Appearance: Dark / Warm Paper with FULL unclipped description
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Appearance", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(
                                text = "Dark charcoal or warm paper",
                                fontSize = 11.5.sp,
                                color = c.textMuted
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(c.surfaceElevated)
                            .border(1.dp, c.border, CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SurfaceTheme.entries.forEach { t ->
                            val active = t == settings.theme
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (active) c.surface else Color.Transparent)
                                    .clickable { onThemeChange(t) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = t.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (active) c.text else c.textMuted
                                )
                            }
                        }
                    }
                }
            }

            // 3. Gemini API Key
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gemini API Key", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                    Text(
                        "Encrypted",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accentText,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.accentSoft)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(modifier = Modifier.size(7.dp).background(c.success, CircleShape))
                    Text(
                        text = "Stored encrypted · $maskedApiKey",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.text
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton("Edit / Replace", Modifier.weight(1f)) { editorOpen = !editorOpen }
                    SoftButton("Get free key ↗", Modifier.weight(1f)) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ModelConfig.AI_STUDIO_KEY_URL)))
                        }
                    }
                }
                if (editorOpen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (keyDraft.isEmpty()) Text("Paste new AIzaSy... key", fontSize = 12.sp, color = c.textDim)
                            BasicTextField(
                                value = keyDraft,
                                onValueChange = { keyDraft = it },
                                singleLine = true,
                                visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                                textStyle = YouTalkType.Body.copy(fontSize = 12.5.sp, color = c.text),
                                cursorBrush = SolidColor(c.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            if (showKeyText) "Hide" else "Show",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.textMuted,
                            modifier = Modifier.clickable { showKeyText = !showKeyText }.padding(horizontal = 6.dp)
                        )
                    }
                    SoftButton("Save Key", Modifier.fillMaxWidth(), accentFill = keyDraft.isNotBlank()) {
                        if (keyDraft.isNotBlank()) {
                            onUpdateApiKey(keyDraft)
                            keyDraft = ""
                            editorOpen = false
                        }
                    }
                }
                Text(
                    "Remove Key",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.danger,
                    modifier = Modifier.clickable(onClick = onRemoveApiKey)
                )
            }

            // 4. AI Voice (STRICTLY single-row horizontally scrollable strip with proper inner padding)
            SettingsCard {
                Text("AI Voice", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VOICE_PRESETS.forEach { preset ->
                        val active = preset.name.equals(settings.aiVoice, ignoreCase = true)
                        Text(
                            text = preset.label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (active) c.accentText else c.textMuted,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) c.accentSoft else c.bg)
                                .border(1.dp, if (active) c.accentBorder else c.border, CircleShape)
                                .clickable {
                                    customVoice = preset.name
                                    onVoiceSave(preset.name)
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        )
                    }
                }
                val voiceDirty = customVoice.trim().isNotEmpty() && customVoice.trim() != settings.aiVoice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.bg)
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        .padding(start = 13.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = customVoice,
                        onValueChange = { customVoice = it },
                        singleLine = true,
                        textStyle = YouTalkType.BodyMedium.copy(color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Save",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (voiceDirty) c.accentInk else c.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (voiceDirty) c.accent else c.surfaceElevated)
                            .clickable(enabled = voiceDirty) { onVoiceSave(customVoice) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            // 5. Show Transcript by default
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Transcript by default", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("Keep off to train ear-first fluency", fontSize = 11.sp, color = c.textMuted)
                    }
                    YouTalkToggle(settings.showTranscriptByDefault, onDefaultCaptionsChange)
                }
            }

            // 6. Audio & Playback
            SettingsCard {
                Text("Audio & Playback", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioRouteMode.entries.forEach { mode ->
                        val active = mode == settings.routeMode
                        Text(
                            text = if (mode == AudioRouteMode.CALL_SCO) "Call / SCO" else "Media / A2DP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) c.accentText else c.textMuted,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (active) c.accentSoft else c.bg)
                                .border(1.dp, if (active) c.accentBorder else c.border, CircleShape)
                                .clickable { onRouteModeChange(mode) }
                                .padding(vertical = 8.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Software Output Gain", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            String.format(Locale.US, "%.2fx", settings.outputGain),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.accentText,
                            style = YouTalkType.Body.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    Slider(
                        value = settings.outputGain,
                        onValueChange = onGainChange,
                        valueRange = 1.0f..2.5f,
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.borderStrong
                        )
                    )
                }
                ToggleRow("Echo Cancellation (AEC)", "Recommended ON", settings.aecEnabled) { onFxChange(it, null, null) }
                ToggleRow("Noise Suppression (NS)", "Recommended ON", settings.nsEnabled) { onFxChange(null, it, null) }
                ToggleRow("Auto Gain Control (AGC)", "Off by default (avoids pumping)", settings.agcEnabled) { onFxChange(null, null, it) }
            }

            // 7. Evaluation Models
            SettingsCard {
                Text("Evaluation Models", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.textMuted)
                Text(
                    "Live WS model: ${ModelConfig.LIVE_MODEL_ID}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = c.textMuted
                )
                LabeledModelInput("Primary Eval Model", primaryDraft, { primaryDraft = it }) {
                    onPrimaryEvalModelChange(primaryDraft)
                }
                LabeledModelInput("Fallback Eval Model (optional)", fallbackDraft, { fallbackDraft = it }) {
                    onFallbackEvalModelChange(fallbackDraft)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton(if (modelsLoading) "Fetching..." else "Fetch available models", Modifier.weight(1.1f)) {
                        onFetchModels()
                    }
                    SoftButton("Test model", Modifier.weight(0.9f)) {
                        onTestModel(primaryDraft)
                    }
                }
                if (!modelsError.isNullOrBlank()) {
                    Text(modelsError, fontSize = 11.sp, color = c.danger)
                }
                if (availableModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableModels.take(12).forEach { m ->
                            Text(
                                text = m.id,
                                fontSize = 11.sp,
                                color = if (m.id == primaryDraft) c.accentText else c.textMuted,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (m.id == primaryDraft) c.accentSoft else c.bg)
                                    .border(1.dp, if (m.id == primaryDraft) c.accentBorder else c.border, CircleShape)
                                    .clickable {
                                        primaryDraft = m.id
                                        onPrimaryEvalModelChange(m.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                if (testModelResult != null) {
                    Text(
                        text = "${testModelResult.modelId}: HTTP ${testModelResult.httpCode ?: "ERR"} · ${testModelResult.elapsedMs}ms · ${testModelResult.rawText.take(120)}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        color = if (testModelResult.isSuccess) c.success else c.danger
                    )
                }
                HorizontalDivider(color = c.border)
                ToggleRow(
                    "Include audio in Debrief",
                    "Uses more mobile data (default OFF)",
                    settings.includeAudioInDebrief,
                    onIncludeAudioChange
                )
            }

            // 8. Show Live Diagnostics
            SettingsCard {
                ToggleRow(
                    "Show Live Diagnostics",
                    "Overlay route, FX, RMS, queue & eval stats",
                    settings.showLiveDiagnostics,
                    onShowLiveDiagnosticsChange
                )
            }

            // 9. Retake Level Check
            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRetakePlacement),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Retake Level Check", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("Re-run the 3-stage speaking calibration", fontSize = 11.sp, color = c.textMuted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textMuted)
                }
            }

            // 10. Clear Local Data (two-tap danger row)
            SettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!clearConfirm) clearConfirm = true
                            else {
                                clearConfirm = false
                                onClearLocalData()
                            }
                        }
                ) {
                    Text(
                        text = if (clearConfirm) "Tap again to confirm" else "Clear Local Data",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.danger
                    )
                    Text("Erase saved profile & debrief history", fontSize = 11.sp, color = c.textMuted)
                }
            }

            // 11. About Footer Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "YouTalk · v${BuildConfig.VERSION_NAME.removeSuffix("-debug")}",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    style = YouTalkType.Body.copy(fontFeatureSettings = "tnum")
                )
                Text("Created by Maro", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textMuted)
                Text("Local-only keys & debrief history.", fontSize = 11.sp, color = c.textDim)
                Text("Typography: Inter (SIL OFL 1.1)", fontSize = 11.sp, color = c.textDim)
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val c = YouTalkTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = YouTalkTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Text(sub, fontSize = 11.sp, color = c.textMuted)
        }
        YouTalkToggle(checked, onChange)
    }
}

@Composable
private fun SoftButton(
    text: String,
    modifier: Modifier = Modifier,
    accentFill: Boolean = false,
    onClick: () -> Unit
) {
    val c = YouTalkTheme.colors
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (accentFill) c.accent else c.surfaceElevated)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (accentFill) c.accentInk else c.text,
            maxLines = 1
        )
    }
}

@Composable
private fun LabeledModelInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit
) {
    val c = YouTalkTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, color = c.textMuted)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.bg)
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = YouTalkType.Body.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = c.text),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.weight(1f)
            )
            Text(
                "Save",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = c.accentText,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft)
                    .clickable(onClick = onSave)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}
