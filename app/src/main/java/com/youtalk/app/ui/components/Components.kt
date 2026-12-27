package com.youtalk.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.youtalk.app.ui.theme.LocalYouTalkColors
import com.youtalk.app.ui.theme.YouTalkEasing

@Composable
fun pressScaleModifier(): Modifier {
    return Modifier
}

@Composable
fun PrimaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showProgress: Boolean = false
) {
    val colors = LocalYouTalkColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pillScale"
    )
    // The prototype's soft accent halo (box-shadow 0 10px 26px accent-glow). Compose's
    // coloured elevation shadow renders far too faint on the emulator, so the halo is
    // painted as stacked translucent capsules that fade outward, drawn behind the pill.
    Box(modifier = modifier.scale(scale)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    if (!enabled) return@drawBehind
                    val layers = 10
                    val step = 2.2.dp.toPx()
                    for (i in layers downTo 1) {
                        val grow = step * i
                        val alpha = 0.062f * (1f - (i - 1) / layers.toFloat())
                        drawRoundRect(
                            color = colors.accent.copy(alpha = alpha),
                            topLeft = Offset(-grow * 0.55f, grow * 0.45f),
                            size = Size(size.width + grow * 1.1f, size.height + grow * 1.05f),
                            cornerRadius = CornerRadius(size.height / 2f + grow * 0.5f)
                        )
                    }
                }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(if (enabled) colors.accent else colors.accent.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled && !showProgress,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (showProgress) "Please wait…" else text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onAccent
            )
        }
    }
}

@Composable
fun SecondaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = LocalYouTalkColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pillScale2"
    )
    Box(
        modifier = modifier
            .scale(scale)
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .border(BorderStroke(1.dp, colors.hairline), RoundedCornerShape(25.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun Chip(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.18f) else colors.surfaceVariant)
            .border(
                BorderStroke(1.dp, if (selected) colors.accent else colors.hairline),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.accent else colors.textSecondary
        )
    }
}

@Composable
fun AccentSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalYouTalkColors.current
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(
                BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) colors.accent else colors.hairline),
                CircleShape
            )
            .padding(6.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick)
    )
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalYouTalkColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.hairline)
    ) {
        Column(modifier = Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = LocalYouTalkColors.current.textSecondary
    )
}

@Composable
fun ConnectionDot(label: String, active: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalYouTalkColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (active) colors.accent else colors.textSecondary.copy(alpha = 0.5f))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalYouTalkColors.current.hairline)
    )
}

@Composable
fun CenteredHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalYouTalkColors.current.textSecondary,
        textAlign = TextAlign.Center
    )
}

@Composable
fun SpacerH(height: Int) = Spacer(modifier = Modifier.height(height.dp))

@Composable
fun SpacerW(width: Int) = Spacer(modifier = Modifier.width(width.dp))

/** Fade + gentle upward slide used for staggered card reveals. */
@Composable
fun StaggeredReveal(index: Int, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = true,
        enter = androidx.compose.animation.fadeIn(
            animationSpec = tween(durationMillis = 320, delayMillis = index * 60, easing = YouTalkEasing)
        ) + androidx.compose.animation.slideInVertically(
            animationSpec = tween(durationMillis = 320, delayMillis = index * 60, easing = YouTalkEasing),
            initialOffsetY = { it / 6 }
        )
    ) {
        content()
    }
}

/** Circular 58dp dock button with icon + label, from youtalk_prototype_v2.html. */
@Composable
fun DockButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    danger: Boolean = false,
    icon: @Composable () -> Unit
) {
    val colors = LocalYouTalkColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "dockScale"
    )
    val dangerColor = MaterialTheme.colorScheme.error
    val container = when {
        danger -> dangerColor.copy(alpha = 0.14f)
        active -> colors.accent.copy(alpha = 0.16f)
        else -> colors.surfaceVariant
    }
    val border = when {
        danger -> dangerColor.copy(alpha = 0.30f)
        active -> colors.accent.copy(alpha = 0.34f)
        else -> colors.hairline
    }
    val tint = when {
        danger -> dangerColor
        active -> colors.accent
        else -> MaterialTheme.colorScheme.onBackground
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = modifier
                .scale(scale)
                .size(58.dp)
                .clip(CircleShape)
                .background(container)
                .border(BorderStroke(1.dp, border), CircleShape)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides tint
            ) { icon() }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

/** Cohesive segmented pill with a sliding indicator (Home modes, Settings theme). */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeDark: Color = Color(0xFF24242A),
    accentActive: Boolean = false,
    matchParent: Boolean = true,
    labelSize: androidx.compose.ui.unit.TextUnit? = null
) {
    val colors = LocalYouTalkColors.current
    val isLight = com.youtalk.app.ui.theme.LocalSurfaceTheme.current ==
        com.youtalk.app.core.theme.SurfaceTheme.WARM_PAPER
    val trackColor = if (isLight) Color(0xFFEAE5DA) else Color(0xFF17171A)
    val activeColor = when {
        accentActive -> colors.accent
        isLight -> Color(0xFFFFFFFF)
        else -> activeDark
    }
    val activeText = if (accentActive) colors.onAccent else if (isLight) colors.accentOnLight else colors.accent
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .then(if (matchParent) Modifier.fillMaxWidth() else Modifier)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(trackColor)
            .padding(4.dp)
    ) {
        val segment = maxWidth / options.size
        val offset by androidx.compose.animation.core.animateDpAsState(
            targetValue = segment * selectedIndex,
            animationSpec = tween(280, easing = YouTalkEasing),
            label = "segIndicator"
        )
        Box(
            modifier = Modifier
                .offset(offset)
                .width(segment)
                .height(40.dp)
                .then(if (isLight) Modifier.shadow(1.dp, RoundedCornerShape(20.dp)) else Modifier)
                .clip(RoundedCornerShape(20.dp))
                .background(activeColor)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = labelSize ?: MaterialTheme.typography.labelLarge.fontSize
                        ),
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) activeText else colors.textSecondary
                    )
                }
            }
        }
    }
}


/** Soft elevated secondary pill (Settings actions): no harsh outline, clear contrast. */
@Composable
fun ElevatedPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false
) {
    val colors = LocalYouTalkColors.current
    val isLight = com.youtalk.app.ui.theme.LocalSurfaceTheme.current ==
        com.youtalk.app.core.theme.SurfaceTheme.WARM_PAPER
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "elevatedPill"
    )
    val container = when {
        filled -> colors.accent
        isLight -> Color(0xFFEFEAE0)
        else -> Color(0xFF202024)
    }
    val contentColor = when {
        filled -> colors.onAccent
        else -> MaterialTheme.colorScheme.onBackground
    }
    Box(
        modifier = modifier
            .scale(scale)
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (enabled) container else container.copy(alpha = 0.5f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}
