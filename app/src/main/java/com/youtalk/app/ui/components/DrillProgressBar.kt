package com.youtalk.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.TabularNumbers
import com.youtalk.app.ui.theme.YouTalkType

/**
 * The horizontal 4/3/2 progress card that replaces the old circular timer ring:
 * round label + tabular countdown on top, a 3.5 dp accent-filled track underneath.
 */
@Composable
fun DrillProgressBar(
    roundIndex: Int,
    remainingMs: Long,
    totalMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    val progress = if (totalMs <= 0L) 0f else ((totalMs - remainingMs).toFloat() / totalMs).coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(400),
        label = "drillProgress"
    )
    val seconds = (remainingMs / 1000L).coerceAtLeast(0L)
    val clock = "%02d:%02d".format(seconds / 60, seconds % 60)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Round ${roundIndex + 1} of 3",
                style = YouTalkType.segmented.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                color = colors.textSecondary
            )
            Text(
                text = clock,
                style = YouTalkType.timer.merge(TabularNumbers),
                color = colors.accentOnLight
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .clip(CircleShape)
                .background(colors.pillInactive)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(3.5.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
        }
    }
}
