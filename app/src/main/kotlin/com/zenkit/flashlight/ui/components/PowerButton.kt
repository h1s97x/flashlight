package com.zenkit.flashlight.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.ui.theme.FlashlightDesign

/**
 * 主开关大按钮：按压缩放到 0.93，点亮时外围出现随 SOS 节奏呼吸的光晕。
 * 光晕只改变明暗，不做整屏高频闪烁，避免刺眼。
 */
@Composable
fun PowerButton(
    isOn: Boolean,
    isLit: Boolean,
    isSos: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
        label = "powerScale",
    )
    val background by animateColorAsState(
        targetValue = if (isOn) palette.buttonOn else palette.buttonOff,
        animationSpec = tween(220),
        label = "powerBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isOn) palette.onButtonOn else palette.buttonOn,
        animationSpec = tween(220),
        label = "powerContent",
    )
    val glowLevel by animateFloatAsState(
        targetValue = when {
            isOn && isLit -> 1f
            isOn -> 0.35f
            else -> 0f
        },
        animationSpec = tween(110),
        label = "powerGlow",
    )
    val pulseTransition = rememberInfiniteTransition(label = "powerPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "powerPulseValue",
    )
    val glow = if (isSos) glowLevel * pulse else glowLevel
    val glowColor = palette.glow.copy(alpha = (palette.glow.alpha * glow).coerceIn(0f, 1f))

    Box(
        modifier = modifier.size(232.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val centerPoint = center
            val outerRadius = size.minDimension / 2f
            if (glow > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = centerPoint,
                        radius = outerRadius,
                    ),
                    radius = outerRadius,
                    center = centerPoint,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(186.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(background)
                .border(
                    width = 1.dp,
                    color = if (isOn) Color.Transparent else palette.buttonOffBorder,
                    shape = CircleShape,
                )
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            FlashlightGlyph(
                modifier = Modifier.size(88.dp),
                tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
            )
        }
    }
}
