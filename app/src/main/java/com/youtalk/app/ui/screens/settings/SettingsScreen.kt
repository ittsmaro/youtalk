package com.youtalk.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youtalk.app.AppContainer
import com.youtalk.app.BuildConfig
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.core.theme.label
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.network.KeyValidationResult
import com.youtalk.app.ui.components.AccentSwatch
import com.youtalk.app.ui.components.ElevatedPill
import com.youtalk.app.ui.components.SegmentedControl
import com.youtalk.app.ui.theme.LocalSurfaceTheme
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkType
import kotlinx.coroutines.launch

/**
 * Settings is a full screen, not a sheet. Order, spacing and type follow
 * youtalk_prototype_v2_thread.html exactly.
 */
@Composable
fun SettingsScreen(
    container: AppContainer,
    prefs: AppPrefs,
    onBack: () -> Unit,
    onRedoPlacement: () -> Unit
) {
    val colors = LocalYouTalkColors.current
    val theme = LocalSurfaceTheme.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isLight = theme == SurfaceTheme.WARM_PAPER
    val scope = rememberCoroutineScope()

    var maskedKey by remember { mutableStateOf("") }
    var editingKey by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var keyError by remember { mutableStateOf<String?>(null) }
    var keyBusy by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf(prefs.voice) }
    var primaryModelDraft by remember { mutableStateOf(prefs.evalPrimaryModel) }
    var fallbackModelDraft by remember { mutableStateOf(prefs.evalFallbackModel) }
    var catalogLine by remember { mutableStateOf("") }
    var catalogBusy by remember { mutableStateOf(false) }
    var catalogModels by remember { mutableStateOf<List<String>>(emptyList()) }
    val catalog = remember { com.youtalk.app.network.ModelCatalog() }
    var clearArmed by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var keepApiKey by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) { maskedKey = container.prefs.maskedApiKey() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 40.dp)
    ) {
        // ---- top bar ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.pillInactive)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Settings",
                style = YouTalkType.settingsHeader,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(22.dp))

        // ---- 1. appearance + accent, one card as in the prototype ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Appearance",
                        style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Dark charcoal or warm paper",
                        style = YouTalkType.body.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                SegmentedControl(
                    options = listOf("Dark", "Warm Paper"),
                    selectedIndex = if (prefs.theme == SurfaceTheme.DARK) 0 else 1,
                    onSelect = { index ->
                        scope.launch {
                            container.prefs.setTheme(if (index == 0) SurfaceTheme.DARK else SurfaceTheme.WARM_PAPER)
                        }
                    },
                    activeDark = Color(0xFF26262C),
                    matchParent = false,
                    labelSize = 12.5.sp,
                    modifier = Modifier.width(156.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.hairline)
            )
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Accent Color",
                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accentSoft)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = prefs.accent.label,
                        style = YouTalkType.microTag,
                        color = colors.accentOnLight
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentColor.entries.forEach { accent ->
                    val selected = prefs.accent == accent
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) colors.accentSoft else colors.pillInactive)
                            .border(
                                1.5.dp,
                                if (selected) colors.accent else colors.hairline,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch { container.prefs.setAccent(accent) }
                            }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(Palette.accent(theme, accent).primary))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (accent) {
                                AccentColor.YELLOW -> "Yellow"
                                AccentColor.TEAL -> "Teal"
                                AccentColor.COBALT -> "Blue"
                                AccentColor.CORAL -> "Coral"
                            },
                            style = YouTalkType.microTag,
                            color = if (selected) colors.accentOnLight else colors.textSecondary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---- 3. api key ----
        SettingsCard {
            Text(
                text = "Gemini API Key",
                style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (prefs.hasApiKey) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.success)
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = if (prefs.hasApiKey) "Stored encrypted" else "No key saved yet",
                    style = YouTalkType.body,
                    color = colors.textSecondary
                )
                if (prefs.hasApiKey) {
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Encrypted",
                            style = YouTalkType.microTag,
                            color = colors.accentOnLight
                        )
                    }
                }
            }
            if (prefs.hasApiKey && maskedKey.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = maskedKey,
                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ElevatedPill(
                    text = if (prefs.hasApiKey) "Edit / Replace" else "Add Key",
                    onClick = {
                        keyDraft = ""
                        keyError = null
                        editingKey = true
                    },
                    modifier = Modifier.weight(1f)
                )
                ElevatedPill(
                    text = "Get free key ↗",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(GeminiConfig.AI_STUDIO_URL))
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (editingKey) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant)
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = keyDraft,
                        onValueChange = {
                            keyDraft = it
                            keyError = null
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        textStyle = YouTalkType.body.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(colors.accent),
                        decorationBox = { inner ->
                            Box {
                                if (keyDraft.isBlank()) {
                                    Text(
                                        text = "Paste your Gemini API key",
                                        style = YouTalkType.body,
                                        color = colors.textSecondary
                                    )
                                }
                                inner()
                            }
                        }
                    )
                    ElevatedPill(
                        text = if (keyBusy) "Checking…" else "Save",
                        filled = keyDraft.isNotBlank() && !keyBusy,
                        onClick = {
                            keyBusy = true
                            scope.launch {
                                when (val result = container.keyValidator.validate(keyDraft)) {
                                    is KeyValidationResult.Valid -> {
                                        container.prefs.saveApiKey(keyDraft)
                                        maskedKey = container.prefs.maskedApiKey()
                                        editingKey = false
                                    }
                                    KeyValidationResult.EmptyKey ->
                                        keyError = "Paste your full Gemini API key first."
                                    KeyValidationResult.Invalid ->
                                        keyError = "Invalid key — check that you copied all of it."
                                    KeyValidationResult.RateLimited ->
                                        keyError = "Key accepted, but rate limit or quota was hit."
                                    KeyValidationResult.Offline ->
                                        keyError = "Couldn't reach Google. Check your connection."
                                    is KeyValidationResult.Failed ->
                                        keyError = "Couldn't validate the key. ${result.message}"
                                }
                                keyBusy = false
                            }
                        },
                        modifier = Modifier.width(104.dp)
                    )
                }
                keyError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = YouTalkType.body, color = colors.danger)
                }
            }
            if (prefs.hasApiKey) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    scope.launch {
                        container.prefs.removeApiKey()
                        maskedKey = ""
                        editingKey = false
                    }
                }) {
                    Text("Remove Key", color = colors.danger, style = YouTalkType.secondaryButton)
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---- evaluation models: literal ids, fetched list, live test ----
        SettingsCard {
            Text(
                text = "Evaluation Models",
                style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Primary: ${prefs.evalPrimaryModel.ifBlank { com.youtalk.app.core.config.GeminiConfig.EVAL_MODEL_ID }}",
                style = YouTalkType.body.copy(fontSize = 11.sp),
                color = colors.textSecondary
            )
            Text(
                text = "Fallback: ${prefs.evalFallbackModel.ifBlank { "(none)" }}",
                style = YouTalkType.body.copy(fontSize = 11.sp),
                color = colors.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = primaryModelDraft,
                    onValueChange = { primaryModelDraft = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
                    textStyle = YouTalkType.body.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        Box {
                            if (primaryModelDraft.isBlank()) {
                                Text(
                                    text = "Primary model id",
                                    style = YouTalkType.body.copy(fontSize = 12.sp),
                                    color = colors.textSecondary
                                )
                            }
                            inner()
                        }
                    }
                )
                ElevatedPill(
                    text = "Save",
                    filled = primaryModelDraft.trim().isNotEmpty(),
                    onClick = {
                        scope.launch { container.prefs.setEvalPrimaryModel(primaryModelDraft.trim()) }
                    },
                    modifier = Modifier.width(80.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceVariant)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = fallbackModelDraft,
                    onValueChange = { fallbackModelDraft = it },
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
                    textStyle = YouTalkType.body.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        Box {
                            if (fallbackModelDraft.isBlank()) {
                                Text(
                                    text = "Fallback model id (optional)",
                                    style = YouTalkType.body.copy(fontSize = 12.sp),
                                    color = colors.textSecondary
                                )
                            }
                            inner()
                        }
                    }
                )
                ElevatedPill(
                    text = "Save",
                    filled = fallbackModelDraft.trim().isNotEmpty(),
                    onClick = {
                        scope.launch { container.prefs.setEvalFallbackModel(fallbackModelDraft.trim()) }
                    },
                    modifier = Modifier.width(80.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(colors.pillInactive)
                        .border(1.dp, colors.hairline, CircleShape)
                        .clickable {
                            scope.launch {
                                catalogBusy = true
                                val key = container.prefs.apiKey()
                                catalogLine = if (key == null) "Save an API key first" else {
                                    val list = catalog.listGenerateContent(key)
                                    catalogModels = list
                                    if (list.isEmpty()) "No generateContent models returned"
                                    else "${list.size} models: ${list.take(6).joinToString(", ")}"
                                }
                                catalogBusy = false
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (catalogBusy) "Fetching…" else "Fetch available models",
                        style = YouTalkType.body.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.pillInactive)
                        .border(1.dp, colors.hairline, CircleShape)
                        .clickable {
                            scope.launch {
                                catalogBusy = true
                                val key = container.prefs.apiKey()
                                val model = prefs.evalPrimaryModel.ifBlank {
                                    com.youtalk.app.core.config.GeminiConfig.EVAL_MODEL_ID
                                }
                                catalogLine = if (key == null) "Save an API key first"
                                else catalog.test(key, model).render()
                                catalogBusy = false
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Test model",
                        style = YouTalkType.body.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            if (catalogLine.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = catalogLine,
                    style = YouTalkType.body.copy(fontSize = 11.sp),
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include audio in Debrief",
                        style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Uses more data. Off sends the transcript only.",
                        style = YouTalkType.body.copy(fontSize = 11.sp),
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = prefs.includeAudioInEval,
                    onCheckedChange = { scope.launch { container.prefs.setIncludeAudioInEval(it) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedTrackColor = if (isLight) Color(0xFFD4CEC2) else Color(0x29FFFFFF),
                        uncheckedThumbColor = if (isLight) Color.White else Color(0xFF8E8E99),
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---- live diagnostics toggle ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show Live Diagnostics",
                        style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Overlay on Live Room and Placement: route, FX, signal, last eval.",
                        style = YouTalkType.body.copy(fontSize = 11.sp),
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = prefs.showLiveDiagnostics,
                    onCheckedChange = { scope.launch { container.prefs.setShowLiveDiagnostics(it) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedTrackColor = if (isLight) Color(0xFFD4CEC2) else Color(0x29FFFFFF),
                        uncheckedThumbColor = if (isLight) Color.White else Color(0xFF8E8E99),
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---- 4. voice ----
        SettingsCard {
            Text(
                text = "AI Voice",
                style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(GeminiConfig.PREBUILT_VOICES.size) { index ->
                val (name, tone) = GeminiConfig.PREBUILT_VOICES[index]
                val selected = prefs.voice == name
                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.accentSoft else colors.pillInactive)
                        .border(
                            BorderStroke(1.dp, if (selected) colors.accentBorder else colors.hairline),
                            CircleShape
                        )
                        .clickable {
                            voiceDraft = name
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch { container.prefs.setVoice(name) }
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$name · $tone",
                        style = YouTalkType.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                        maxLines = 1,
                        softWrap = false,
                        color = if (selected) colors.accentOnLight else colors.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceVariant)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = voiceDraft,
                onValueChange = { voiceDraft = it },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = YouTalkType.body.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(colors.accent),
                decorationBox = { inner ->
                    Box {
                        if (voiceDraft.isBlank()) {
                            Text(
                                text = "Any prebuilt voice name",
                                style = YouTalkType.body,
                                color = colors.textSecondary
                            )
                        }
                        inner()
                    }
                }
            )
            ElevatedPill(
                text = "Save",
                filled = voiceDraft.trim().isNotEmpty() && voiceDraft.trim() != prefs.voice,
                onClick = {
                    scope.launch {
                        container.prefs.setVoice(voiceDraft.trim().ifBlank { GeminiConfig.DEFAULT_VOICE })
                    }
                },
                modifier = Modifier.width(96.dp)
            )
        }
        }

        Spacer(Modifier.height(22.dp))

        // ---- 5-7. the row group: transcript, retake, clear (one card, dividers) ----
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show Transcript by default",
                        style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Keep off to train ear-first fluency",
                        style = YouTalkType.body,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = prefs.showTranscriptDefault,
                    onCheckedChange = { scope.launch { container.prefs.setShowTranscriptDefault(it) } },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedTrackColor = if (isLight) Color(0xFFD4CEC2) else Color(0x29FFFFFF),
                        uncheckedThumbColor = if (isLight) Color.White else Color(0xFF8E8E99),
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRedoPlacement),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Retake Level Check",
                        style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Re-run the 3-stage speaking calibration",
                        style = YouTalkType.body,
                        color = colors.textSecondary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (clearArmed) {
                            showClearDialog = true
                            clearArmed = false
                        } else {
                            clearArmed = true
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (clearArmed) "Tap again to clear everything" else "Clear Local Data",
                    style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.danger,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // ---- 8. about ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, colors.hairline, RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "YouTalk · v${BuildConfig.VERSION_NAME}",
                style = YouTalkType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Created by Maro",
                style = YouTalkType.body,
                color = colors.textSecondary
            )
            Text(
                text = "Local-only keys & debrief history.",
                style = YouTalkType.body,
                color = colors.textSecondary
            )
            Text(
                text = "Typography: Inter (SIL OFL 1.1)",
                style = YouTalkType.body,
                color = colors.textSecondary
            )
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear local data?") },
            text = {
                Column {
                    Text("This deletes your debrief history and placement profile from this device.")
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = keepApiKey, onCheckedChange = { keepApiKey = it })
                        Text("Keep my API key", style = YouTalkType.body)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    scope.launch { container.sessions.clearLocalData(keepApiKey) }
                }) { Text("Clear", color = colors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}


@Composable
private fun SettingsCard(
    title: String? = null,
    subtitle: String? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val colors = LocalYouTalkColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, colors.hairline, RoundedCornerShape(18.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = YouTalkType.cardLabel,
        color = LocalYouTalkColors.current.textSecondary
    )
}
