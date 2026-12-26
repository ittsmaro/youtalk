package com.youtalk.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.youtalk.app.network.LiveDiagnostics
import com.youtalk.app.ui.theme.LocalYouTalkColors

/**
 * Exact, sanitised connection failure with Retry and Copy Error.
 * The API key is already stripped by the client before it reaches this card.
 */
@Composable
fun ConnectionErrorCard(
    diagnostics: LiveDiagnostics,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    val clipboard = LocalClipboardManager.current
    SectionCard(modifier) {
        CardLabel(text = "Connection error")
        Spacer(Modifier.height(8.dp))
        Text(
            text = diagnostics.headline(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        DetailLine("Stage", diagnostics.stage.label)
        diagnostics.httpCode?.let { DetailLine("HTTP", "$it ${diagnostics.httpMessage.orEmpty()}".trim()) }
        diagnostics.closeCode?.let { DetailLine("WS close", "$it ${diagnostics.closeReason.orEmpty()}".trim()) }
        diagnostics.exception?.let { DetailLine("Exception", it) }
        diagnostics.jsonError?.let { DetailLine("JSON", it) }
        DetailLine("Attempts", diagnostics.attempts.toString())
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryPill(
                text = "Retry",
                onClick = onRetry,
                modifier = Modifier.weight(1f)
            )
            SecondaryPill(
                text = "Copy Error",
                onClick = {
                    clipboard.setText(AnnotatedString(diagnostics.render()))
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = LocalYouTalkColors.current
    if (value.isBlank()) return
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
