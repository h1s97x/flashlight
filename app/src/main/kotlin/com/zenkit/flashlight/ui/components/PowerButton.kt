package com.zenkit.flashlight.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import com.zenkit.flashlight.ui.theme.FlashlightMotion

/**
 * 主开关大按钮：按压缩放到 0.92 并回弹，点亮时外围出现光晕和持续扩散的光环。
 * SOS 时熄灭步只留极弱余光，点亮步按节奏呼吸；光晕只改变明暗，不做整屏高频闪烁，避免刺眼。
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
    val haptics = rememberFlashlightHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = FlashlightMotion.PressSpring,
        label = "powerScale",
    )
    val background by animateColorAsState(
        targetValue = if (isOn) palette.buttonOn else palette.buttonOff,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "powerBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isOn) palette.onButtonOn else palette.buttonOn,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "powerContent",
    )
    val glowLevel by animateFloatAsState(
        targetValue = when {
            isOn && isLit -> 1f
            isOn -> 0.08f
            else -> 0f
        },
        animationSpec = if (isSos) tween(90) else FlashlightMotion.mediumTween(),
        label = "powerGlow",
    )
    val pulseTransition = rememberInfiniteTransition(label = "powerPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "powerPulseValue",
    )
    val ringTransition = rememberInfiniteTransition(label = "powerRing")
    val ringProgress by ringTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "powerRingProgress",
    )
    val glow = if (isSos) glowLevel * pulse else glowLevel
    val glowColor = palette.glow.copy(alpha = (palette.glow.alpha * glow).coerceIn(0f, 1f))
    val ringColor = palette.buttonOn
    val iconScale by animateFloatAsState(
        targetValue = if (isOn) 1f else 0.92f,
        animationSpec = FlashlightMotion.BounceSpring,
        label = "powerIconScale",
    )

    Box(
        modifier = modifier.size(232.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val centerPoint = center
            val outerRadius = size.minDimension / 2f
            if (glow > 0.01f && isOn) {
                if (!isSos || isLit) {
                    val haloColor = glowColor.copy(alpha = (glowColor.alpha * 0.85f).coerceIn(0f, 1f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(haloColor, Color.Transparent),
                            center = centerPoint,
                            radius = outerRadius,
                        ),
                        radius = outerRadius,
                        center = centerPoint,
                    )
                }
                // 两圈错开的扩散光环，营造光在向外散开的观感。
                val baseRadius = outerRadius * 0.43f
                val growth = outerRadius * 0.57f
                for (offset in 0..1) {
                    val progress = (ringProgress + offset * 0.5f) % 1f
                    val alpha = (1f - progress) * 0.42f * glow
                    drawCircle(
                        color = ringColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                        radius = baseRadius + growth * progress,
                        center = centerPoint,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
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
                    onClick = {
                        haptics.confirm()
                        onClick()
                    },
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            // 顶部柔和高光，让圆形按钮在浅色与深色下都有轻微立体感。
            Canvas(modifier = Modifier.matchParentSize()) {
                val highlightCenter = center.copy(y = size.height * 0.24f)
                val highlightRadius = size.minDimension * 0.62f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isOn) 0.22f else 0.35f),
                            Color.Transparent,
                        ),
                        center = highlightCenter,
                        radius = highlightRadius,
                    ),
                    radius = highlightRadius,
                    center = highlightCenter,
                )
            }
            FlashlightGlyph(
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
            )
        }
    }
}
