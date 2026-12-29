package com.maro.youtalk.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maro.youtalk.data.AccentKey
import com.maro.youtalk.data.ModelConfig
import com.maro.youtalk.data.SurfaceTheme
import com.maro.youtalk.ui.components.PrimaryGlowButton
import com.maro.youtalk.ui.components.SecondaryPillButton
import com.maro.youtalk.ui.components.WordmarkRow
import com.maro.youtalk.ui.theme.YouTalkTheme
import com.maro.youtalk.ui.theme.YouTalkType

@Composable
fun ApiSetupScreen(
    onSaveAndContinue: (String) -> Unit
) {
    // INTENTIONALLY LOCKED to Dark (#0D0D10) + Solar Yellow (#FFD60A) regardless of global theme
    YouTalkTheme(surfaceTheme = SurfaceTheme.DARK, accentKey = AccentKey.YELLOW) {
        val c = YouTalkTheme.colors
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        var apiKey by remember { mutableStateOf("") }
        var showKey by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WordmarkRow()
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                ) {
                    Text(
                        text = "Local-first",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(c.accentSoft, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = c.accentText,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Connect your Gemini key",
                    style = YouTalkType.SetupHeadline,
                    color = c.text,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Paste your free Google AI Studio key. It stays encrypted on this device.",
                    style = YouTalkType.Body,
                    color = c.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.borderStrong, RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (apiKey.isEmpty()) {
                        Text(
                            text = "AIzaSy...",
                            fontSize = 13.sp,
                            color = c.textDim
                        )
                    }
                    BasicTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = YouTalkType.BodyMedium.copy(color = c.text, fontSize = 13.sp),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showKey = !showKey },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = "Show or hide key",
                        tint = c.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.size(4.dp))
                Text(
                    text = "Paste",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.pillInactive)
                        .clickable {
                            val pasted = clipboard.getText()?.text.orEmpty()
                            if (pasted.isNotBlank()) apiKey = pasted.trim()
                        }
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SetupStepRow("1", "Open Google AI Studio and sign in")
                SetupStepRow("2", "Tap “Create API key” (free tier works)")
                SetupStepRow("3", "Paste the key above and start speaking")
            }

            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(18.dp))

            SecondaryPillButton(
                text = "Get free API key",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ModelConfig.AI_STUDIO_KEY_URL)))
                    }
                },
                trailing = {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = c.text,
                        modifier = Modifier.size(15.dp)
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            PrimaryGlowButton(
                text = "Save & Continue",
                onClick = { onSaveAndContinue(apiKey) },
                trailing = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = c.accentInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Your key stays encrypted on this device. Free-tier sessions may be used by Google to improve products.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = c.textDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun SetupStepRow(num: String, text: String) {
    val c = YouTalkTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(c.accentSoft, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = num,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = c.accentText
            )
        }
        Text(
            text = text,
            fontSize = 12.5.sp,
            color = c.textMuted
        )
    }
}
