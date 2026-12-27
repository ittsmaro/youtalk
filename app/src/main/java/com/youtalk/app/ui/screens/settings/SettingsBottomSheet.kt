package com.youtalk.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.youtalk.app.AppContainer
import com.youtalk.app.BuildConfig
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.Palette
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.data.prefs.AppPrefs
import com.youtalk.app.network.KeyValidationResult
import com.youtalk.app.ui.components.AccentSwatch
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.Chip
import com.youtalk.app.ui.components.Divider
import com.youtalk.app.ui.components.ElevatedPill
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.components.SegmentedControl
import com.youtalk.app.ui.theme.LocalYouTalkColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    container: AppContainer,
    prefs: AppPrefs,
    onDismiss: () -> Unit,
    onRedoPlacement: () -> Unit
) {
    val colors = LocalYouTalkColors.current
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val isLight = com.youtalk.app.ui.theme.LocalSurfaceTheme.current == SurfaceTheme.WARM_PAPER
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var maskedKey by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var keepApiKey by remember { mutableStateOf(true) }
    var keyDraft by remember { mutableStateOf("") }
    var keyError by remember { mutableStateOf<String?>(null) }
    var keyBusy by remember { mutableStateOf(false) }
    var voiceDraft by remember { mutableStateOf(prefs.voice) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        maskedKey = container.prefs.maskedApiKey()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(18.dp))

            // ---- API key ----
            CardLabel(text = "Gemini API Key")
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (prefs.hasApiKey) "Stored encrypted on this device · $maskedKey" else "No key saved",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ElevatedPill(
                    text = if (prefs.hasApiKey) "Edit / Replace Key" else "Add Key",
                    onClick = {
                        keyDraft = ""
                        keyError = null
                        showKeyDialog = true
                    },
                    modifier = Modifier.weight(1f)
                )
                ElevatedPill(
                    text = "Get free API key",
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
            if (prefs.hasApiKey) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { showRemoveDialog = true }) {
                    Text("Remove Key", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Your key stays encrypted on this device. Free-tier sessions may be used by Google to improve products.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Spacer(Modifier.height(18.dp))
            Divider()
            Spacer(Modifier.height(18.dp))

            // ---- Theme ----
            CardLabel(text = "Surface Theme")
            Spacer(Modifier.height(10.dp))
            SegmentedControl(
                options = listOf("Dark", "Warm Paper"),
                selectedIndex = if (prefs.theme == SurfaceTheme.DARK) 0 else 1,
                onSelect = { index ->
                    scope.launch {
                        container.prefs.setTheme(
                            if (index == 0) SurfaceTheme.DARK else SurfaceTheme.WARM_PAPER
                        )
                    }
                }
            )

            Spacer(Modifier.height(18.dp))
            CardLabel(text = "Accent Color")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentColor.entries.forEach { accent ->
                    AccentSwatch(
                        color = androidx.compose.ui.graphics.Color(Palette.accent(com.youtalk.app.ui.theme.LocalSurfaceTheme.current, accent).primary),
                        selected = prefs.accent == accent,
                        onClick = { scope.launch { container.prefs.setAccent(accent) } }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Divider()
            Spacer(Modifier.height(18.dp))

            // ---- Voice ----
            CardLabel(text = "Voice")
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(GeminiConfig.PREBUILT_VOICES.size) { index ->
                    val (name, tone) = GeminiConfig.PREBUILT_VOICES[index]
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (prefs.voice == name) colors.accent.copy(alpha = 0.16f) else colors.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (prefs.voice == name) colors.accent.copy(alpha = 0.34f) else colors.hairline
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .clickable {
                                voiceDraft = name
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                                )
                                scope.launch { container.prefs.setVoice(name) }
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$name · $tone",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                color = if (prefs.voice == name) colors.accent else colors.textSecondary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceVariant)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = voiceDraft,
                    onValueChange = { voiceDraft = it },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                    decorationBox = { inner ->
                        Box {
                            if (voiceDraft.isBlank()) {
                                Text(
                                    text = "Any prebuilt voice name",
                                    style = MaterialTheme.typography.bodyMedium,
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

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show Transcript by Default",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Off by default inside the Live Room.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = prefs.showTranscriptDefault,
                    onCheckedChange = { scope.launch { container.prefs.setShowTranscriptDefault(it) } },
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        uncheckedTrackColor = if (isLight) Color(0xFFD5CFC2) else Color(0xFF2A2A2F),
                        uncheckedThumbColor = if (isLight) Color.White else Color(0xFF8E8E99),
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            Spacer(Modifier.height(18.dp))
            SecondaryPill(
                text = "Redo Placement Check",
                onClick = onRedoPlacement,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(18.dp))
            Divider()
            Spacer(Modifier.height(18.dp))

            TextButton(onClick = { showClearDialog = true }) {
                Text("Clear Local Data", color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(22.dp))
            Divider()
            Spacer(Modifier.height(18.dp))

            // ---- About ----
            Text(
                text = "YouTalk · v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Local-only English speaking companion powered by Gemini Live.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Created by Maro",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Your API key, profile, and session history stay encrypted on this device. No accounts. No servers.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Typography: IBM Plex Sans (SIL OFL 1.1)",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(28.dp))
        }
    }

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text(if (prefs.hasApiKey) "Replace API key" else "Add API key") },
            text = {
                Column {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = {
                            keyDraft = it
                            keyError = null
                        },
                        singleLine = true,
                        label = { Text("Gemini API key") },
                        visualTransformation = PasswordVisualTransformation()
                    )
                    keyError?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !keyBusy,
                    onClick = {
                        keyBusy = true
                        scope.launch {
                            val result = container.keyValidator.validate(keyDraft)
                            when (result) {
                                is KeyValidationResult.Valid -> {
                                    container.prefs.saveApiKey(keyDraft)
                                    maskedKey = container.prefs.maskedApiKey()
                                    showKeyDialog = false
                                }
                                KeyValidationResult.EmptyKey ->
                                    keyError = "Paste your full Gemini API key first."
                                KeyValidationResult.Invalid ->
                                    keyError = "Invalid key — double-check that you copied the full key."
                                KeyValidationResult.RateLimited ->
                                    keyError = "Key accepted, but rate limit or quota was hit. Try again shortly."
                                KeyValidationResult.Offline ->
                                    keyError = "Couldn't reach Google. Check your connection and try again."
                                is KeyValidationResult.Failed ->
                                    keyError = "Couldn't validate the key. ${result.message}"
                            }
                            keyBusy = false
                        }
                    }
                ) { Text(if (keyBusy) "Checking…" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showKeyDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text("Remove API key?") },
            text = { Text("YouTalk will return to the setup screen. Your debrief history stays on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveDialog = false
                    scope.launch {
                        container.prefs.removeApiKey()
                        maskedKey = ""
                        onDismiss()
                    }
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) { Text("Cancel") }
            }
        )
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
                        Text("Keep my API key", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    scope.launch {
                        container.sessions.clearLocalData(keepApiKey)
                        onDismiss()
                    }
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}
