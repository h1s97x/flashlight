package com.zenkit.flashlight.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.BrightnessArc
import com.zenkit.flashlight.domain.BrightnessScale
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private data class StageArcMetrics(
    val centerX: Float,
    val centerY: Float,
    val radiusX: Float,
    val radiusY: Float,
)

private fun stageArcMetrics(width: Float, height: Float, iconOffsetPx: Float): StageArcMetrics {
    val centerX = width / 2f
    val centerY = height - iconOffsetPx
    val radiusX = (width * 0.46f).coerceAtLeast(1f)
    val radiusY = min(
        radiusX * 2.35f,
        (centerY - height * 0.12f).coerceAtLeast(radiusX * 0.6f),
    )
    return StageArcMetrics(centerX, centerY, radiusX, radiusY)
}

/**
 * 主界面核心舞台：椭圆弧形亮度滑杆、按亮度铺展的光束与光晕、色散边缘，
 * 底部居中的手电筒图标同时作为电源开关。
 *
 * 交互：
 * - 在弧线区域拖动实时调整亮度，松手吸附到硬件档位 / 5% 步进；
 * - 长按滑杆直接调到最亮，双击回到默认亮度；
 * - 轻微触感反馈 + 平滑过渡动画；关闭状态图标仍可点击开启。
 */
@Composable
fun BrightnessStage(
    state: FlashlightUiState,
    contentColor: Color,
    fillModeActive: Boolean,
    beamColor: Color,
    onPowerClick: () -> Unit,
    onBrightnessPreview: (Int) -> Unit,
    onBrightnessCommit: (Int) -> Unit,
    onBrightnessMax: () -> Unit,
    onBrightnessReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberFlashlightHaptics()
    val density = LocalDensity.current
    val iconOffsetPx = with(density) { 56.dp.toPx() }
    val tickRadiusPx = with(density) { 1.9.dp.toPx() }
    val strokeBasePx = with(density) { 4.dp.toPx() }
    val strokeRangePx = with(density) { 10.dp.toPx() }
    val chromaOffsetPx = with(density) { 2.2.dp.toPx() }
    val beamBaseHalfPx = with(density) { 22.dp.toPx() }
    val iconInteraction = remember { MutableInteractionSource() }

    var dragPercent by remember { mutableStateOf<Int?>(null) }
    val lastHapticSnap = remember { mutableIntStateOf(-1) }

    val supportsBrightness = rememberUpdatedState(state.supportsBrightness)
    val maxLevel = rememberUpdatedState(state.capabilities.maxBrightnessLevel)
    val currentPreview = rememberUpdatedState(onBrightnessPreview)
    val currentCommit = rememberUpdatedState(onBrightnessCommit)
    val currentMax = rememberUpdatedState(onBrightnessMax)
    val currentReset = rememberUpdatedState(onBrightnessReset)

    val targetPercent = dragPercent ?: state.brightnessPercent
    val animatedPercent by animateFloatAsState(
        targetValue = targetPercent.toFloat(),
        animationSpec = if (dragPercent != null) {
            tween(durationMillis = 0)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 320f)
        },
        label = "stageBrightnessPercent",
    )
    val displayedPercent = if (dragPercent != null) {
        dragPercent!!.toFloat()
    } else {
        animatedPercent.coerceIn(0f, 100f)
    }
    val litAmount by animateFloatAsState(
        targetValue = when {
            !state.isOn -> 0f
            state.isSos -> if (state.isLit) 0.92f else 0.26f
            else -> 1f
        },
        animationSpec = if (state.isSos) tween(durationMillis = 120) else FlashlightMotion.mediumTween(),
        label = "stageLitAmount",
    )
    val enabled = state.canUseTorch
    val sliderDescription = stringResource(R.string.stage_arc_slider_desc, state.brightnessPercent)

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = sliderDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = state.brightnessPercent.toFloat(),
                        range = 0f..100f,
                    )
                    // 无障碍服务可直接按 0..100 设置进度，复用松手吸附与提交逻辑。
                    setProgress { targetValue ->
                        if (!enabled) return@setProgress false
                        val snapped = BrightnessScale.snapPercent(
                            targetValue.roundToInt(),
                            supportsBrightness.value,
                            maxLevel.value,
                        )
                        currentCommit.value(snapped)
                        true
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { position ->
                            val metrics = stageArcMetrics(size.width.toFloat(), size.height.toFloat(), iconOffsetPx)
                            val percent = BrightnessArc.percentForPoint(
                                position.x,
                                position.y,
                                metrics.centerX,
                                metrics.centerY,
                                metrics.radiusX,
                                metrics.radiusY,
                            )
                            dragPercent = percent
                            lastHapticSnap.intValue = -1
                            haptics.tick()
                            currentPreview.value(percent)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val metrics = stageArcMetrics(size.width.toFloat(), size.height.toFloat(), iconOffsetPx)
                            val percent = BrightnessArc.percentForPoint(
                                change.position.x,
                                change.position.y,
                                metrics.centerX,
                                metrics.centerY,
                                metrics.radiusX,
                                metrics.radiusY,
                            )
                            if (percent != dragPercent) {
                                dragPercent = percent
                                val snapped = BrightnessScale.snapPercent(
                                    percent,
                                    supportsBrightness.value,
                                    maxLevel.value,
                                )
                                if (snapped != lastHapticSnap.intValue) {
                                    lastHapticSnap.intValue = snapped
                                    haptics.tick()
                                }
                                currentPreview.value(percent)
                            }
                        },
                        onDragEnd = {
                            val percent = dragPercent
                            dragPercent = null
                            if (percent != null) {
                                val snapped = BrightnessScale.snapPercent(
                                    percent,
                                    supportsBrightness.value,
                                    maxLevel.value,
                                )
                                currentCommit.value(snapped)
                                haptics.confirm()
                            }
                        },
                        onDragCancel = {
                            val percent = dragPercent
                            dragPercent = null
                            if (percent != null) {
                                val snapped = BrightnessScale.snapPercent(
                                    percent,
                                    supportsBrightness.value,
                                    maxLevel.value,
                                )
                                currentCommit.value(snapped)
                            }
                        },
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            haptics.confirm()
                            currentReset.value()
                        },
                        onLongPress = {
                            haptics.confirm()
                            currentMax.value()
                        },
                    )
                },
        ) {
            val metrics = stageArcMetrics(size.width, size.height, iconOffsetPx)
            val center = Offset(metrics.centerX, metrics.centerY)
            val p = (displayedPercent / 100f).coerceIn(0f, 1f)
            val arcAlpha = if (enabled) 1f else 0.35f

            // 光束：从图标向上发散，覆盖高度与宽度随亮度增大。
            if (litAmount > 0.01f) {
                val beamSpread = size.width * (0.07f + 0.27f * p)
                val baseY = center.y - 14.dp.toPx()
                val topY = (baseY - (metrics.centerY - size.height * 0.10f) * (0.34f + 0.66f * p))
                    .coerceAtLeast(size.height * 0.06f)
                val baseHalf = beamBaseHalfPx * (0.62f + 0.38f * p)
                val beamPath = Path().apply {
                    moveTo(center.x - baseHalf, baseY)
                    lineTo(center.x - beamSpread, topY)
                    lineTo(center.x + beamSpread, topY)
                    lineTo(center.x + baseHalf, baseY)
                    close()
                }
                val beamTopAlpha = 0f
                val beamBottomAlpha = litAmount * (0.18f + 0.24f * p)
                drawPath(
                    path = beamPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            beamColor.copy(alpha = beamTopAlpha),
                            beamColor.copy(alpha = beamBottomAlpha * 0.62f),
                            beamColor.copy(alpha = beamBottomAlpha),
                        ),
                        startY = topY,
                        endY = baseY,
                    ),
                )
                // 高亮度时在光束两侧叠加淡青 / 暖粉色散边。
                val chroma = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f) * litAmount
                if (chroma > 0.01f && !fillModeActive) {
                    drawPath(
                        path = beamPath,
                        color = Color(0xFF7AD7FF).copy(alpha = 0.10f * chroma),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            // 光晕：随亮度放大 / 缩小，边缘带柔和的彩虹色散。
            if (litAmount > 0.01f) {
                val minDim = min(size.width, size.height)
                val haloRadius = minDim * (0.20f + 0.36f * p) * (0.55f + 0.45f * litAmount)
                val haloAlpha = (0.16f + 0.50f * p) * litAmount
                val haloStops = if (p > 0.5f) {
                    val chroma = (p - 0.5f) / 0.5f
                    arrayOf(
                        0f to Color.White.copy(alpha = haloAlpha),
                        0.42f to beamColor.copy(alpha = haloAlpha * 0.58f),
                        0.74f to Color(0xFFFFB0C0).copy(alpha = haloAlpha * 0.24f * chroma),
                        0.90f to Color(0xFF8AD8FF).copy(alpha = haloAlpha * 0.22f * chroma),
                        1f to Color.Transparent,
                    )
                } else {
                    arrayOf(
                        0f to beamColor.copy(alpha = haloAlpha),
                        0.55f to beamColor.copy(alpha = haloAlpha * 0.35f),
                        1f to Color.Transparent,
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = haloStops,
                        center = center,
                        radius = haloRadius.coerceAtLeast(1f),
                    ),
                    radius = haloRadius,
                    center = center,
                )
            }

            // 点状弧线刻度：外圈固定提示滑杆范围。
            val tickCount = 12
            for (index in 0..tickCount) {
                val angleDeg = BrightnessArc.START_ANGLE + BrightnessArc.SWEEP_ANGLE * index / tickCount
                val radians = Math.toRadians(angleDeg.toDouble())
                val point = Offset(
                    x = metrics.centerX + metrics.radiusX * cos(radians).toFloat(),
                    y = metrics.centerY + metrics.radiusY * sin(radians).toFloat(),
                )
                drawCircle(
                    color = contentColor.copy(alpha = if (fillModeActive) 0.30f else 0.34f),
                    radius = tickRadiusPx,
                    center = point,
                )
            }

            // 白色弧形滑杆：低亮度短而细、靠近图标；高亮度宽而粗、向卡片上方铺开。
            val sweep = BrightnessArc.SWEEP_ANGLE * (0.22f + 0.78f * p)
            val startAngle = BrightnessArc.CENTER_ANGLE - sweep / 2f
            val radiusFraction = BrightnessArc.radiusFraction(displayedPercent.roundToInt())
            val arcRx = metrics.radiusX * radiusFraction
            val arcRy = metrics.radiusY * radiusFraction
            val arcTopLeft = Offset(metrics.centerX - arcRx, metrics.centerY - arcRy)
            val arcSize = Size(arcRx * 2f, arcRy * 2f)
            val strokeWidth = strokeBasePx + strokeRangePx * p
            val chroma = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)

            if (chroma > 0.01f) {
                val dispersion = listOf(
                    Color(0xFFFF7A8A),
                    Color(0xFFFFD166),
                    Color(0xFF63E6FF),
                )
                dispersion.forEachIndexed { index, color ->
                    val offset = (index - 1) * chromaOffsetPx
                    drawArc(
                        color = color.copy(alpha = 0.18f * chroma * arcAlpha),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(arcTopLeft.x, arcTopLeft.y + offset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth * 1.12f, cap = StrokeCap.Round),
                    )
                }
            }
            // 弧线柔光与圆头主线。
            drawArc(
                color = contentColor.copy(alpha = 0.15f * arcAlpha),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth * 2.2f, cap = StrokeCap.Round),
            )
            drawArc(
                color = contentColor.copy(alpha = 0.96f * arcAlpha),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        // 底部居中手电筒图标：同时作为电源开关，白色带光晕，点击切换常亮 / 关闭。
        val iconDescription = stringResource(if (state.isOn) R.string.power_on else R.string.power_off)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .size(96.dp)
                .clip(CircleShape)
                .semantics { contentDescription = iconDescription }
                .clickableWithBounce(
                    interactionSource = iconInteraction,
                    enabled = state.canUseTorch,
                    pressedScale = 0.88f,
                    haptic = haptics,
                    role = Role.Button,
                    onClick = onPowerClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            FlashlightGlyph(
                modifier = Modifier.size(with(density) { 58.dp }),
                tint = if (enabled || state.isOn) contentColor else contentColor.copy(alpha = 0.55f),
            )
        }
    }
}
