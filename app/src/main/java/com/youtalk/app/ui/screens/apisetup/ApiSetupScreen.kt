package com.youtalk.app.ui.screens.apisetup

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.youtalk.app.AppContainer
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.network.KeyValidationResult
import com.youtalk.app.ui.components.MorphingThreadVisualizer
import com.youtalk.app.ui.components.CardLabel
import com.youtalk.app.ui.components.PrimaryPill
import com.youtalk.app.ui.components.SectionCard
import com.youtalk.app.ui.components.SecondaryPill
import com.youtalk.app.ui.theme.LocalYouTalkColors
import kotlinx.coroutines.launch

class ApiSetupViewModel(private val container: AppContainer) : ViewModel() {

    var keyInput by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var success by mutableStateOf(false)
        private set

    fun onKeyChange(value: String) {
        keyInput = value
        error = null
    }

    fun submit(onSuccess: (Boolean) -> Unit) {
        if (loading) return
        val key = keyInput.trim()
        if (key.isBlank()) {
            error = "Paste your full Gemini API key first."
            return
        }
        viewModelScope.launch {
            loading = true
            error = null
            when (val result = container.keyValidator.validate(key)) {
                is KeyValidationResult.Valid -> {
                    val saved = container.prefs.saveApiKey(key)
                    if (!saved) {
                        error = "Couldn't store the key on this device. Try again."
                        loading = false
                        return@launch
                    }
                    success = true
                    val placementDone = container.prefs.current().placementCompleted
                    loading = false
                    onSuccess(placementDone)
                }
                KeyValidationResult.EmptyKey ->
                    error = "Paste your full Gemini API key first."
                KeyValidationResult.Invalid ->
                    error = "Invalid key — double-check that you copied the full key."
                KeyValidationResult.RateLimited ->
                    error = "Key accepted, but rate limit or quota was hit. Try again shortly."
                KeyValidationResult.Offline ->
                    error = "Couldn't reach Google. Check your connection and try again."
                is KeyValidationResult.Failed ->
                    error = "Couldn't validate the key. ${result.message}"
            }
            loading = false
        }
    }
}

@Composable
fun ApiSetupScreen(container: AppContainer, onDone: (Boolean) -> Unit) {
    val colors = LocalYouTalkColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val viewModel: ApiSetupViewModel = viewModel(
        factory = viewModelFactory { initializer { ApiSetupViewModel(container) } }
    )
    var reveal by remember { mutableStateOf(false) }
    com.youtalk.app.ui.components.DoubleBackToExit()

    val checkScale by animateFloatAsState(
        targetValue = if (viewModel.success) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "check"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(56.dp)
                .clip(CircleShape)
                .background(colors.accentSoft)
                .border(1.dp, colors.accentBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.VpnKey,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Connect your Gemini key",
            style = com.youtalk.app.ui.theme.YouTalkType.apiHeadline,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Enter your free Google AI Studio key to start speaking.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))
        SecondaryPill(
            text = "Get free API key",
            onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GeminiConfig.AI_STUDIO_URL)))
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(18.dp))
        SectionCard {
            CardLabel(text = "How?")
            Spacer(Modifier.height(10.dp))
            StepRow(number = "1", text = "Sign in with Google and tap Create API key.")
            StepRow(number = "2", text = "Copy the key and come back here.")
            StepRow(number = "3", text = "Tap Paste, then Continue.")
        }

        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = viewModel.keyInput,
            onValueChange = viewModel::onKeyChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Gemini API key") },
            placeholder = { Text("AIza…") },
            visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { reveal = !reveal }) {
                        Icon(
                            imageVector = if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (reveal) "Hide key" else "Show key",
                            tint = colors.textSecondary
                        )
                    }
                    TextButton(onClick = {
                        val pasted = clipboard.getText()?.text
                        if (!pasted.isNullOrBlank()) viewModel.onKeyChange(pasted.trim())
                    }) {
                        Text("Paste", color = colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        )

        AnimatedVisibility(visible = viewModel.error != null) {
            Text(
                text = viewModel.error.orEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        AnimatedVisibility(visible = viewModel.success) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .scale(checkScale),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Key saved",
                    tint = colors.accent,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PrimaryPill(
            text = "Continue",
            onClick = { viewModel.submit(onDone) },
            modifier = Modifier.fillMaxWidth(),
            enabled = viewModel.keyInput.isNotBlank(),
            showProgress = viewModel.loading
        )

        Spacer(Modifier.height(18.dp))
        Text(
            text = "Stored encrypted on this device only. Free-tier Gemini sessions may be used by Google to improve products — avoid sharing sensitive personal info.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun StepRow(number: String, text: String) {
    val colors = LocalYouTalkColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
    }
}
