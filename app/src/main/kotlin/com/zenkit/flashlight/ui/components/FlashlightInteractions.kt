package com.zenkit.flashlight.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import kotlinx.coroutines.delay

/** 轻量触感反馈：通过 View 系统常量实现，不依赖 Compose 版本的 HapticFeedbackType 枚举。 */
class FlashlightHaptics(private val view: View) {
    /** 轻点 / 切换选中。 */
    fun tick() {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    /** 主开关切换等确认操作。 */
    fun confirm() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            } else {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    /** 普通按钮点击。 */
    fun click() {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
    }
}

@Composable
fun rememberFlashlightHaptics(): FlashlightHaptics {
    val view = LocalView.current
    return remember(view) { FlashlightHaptics(view) }
}

/** 按压时轻微缩小、松手回弹，给可点击组件统一的触感反馈。 */
@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.95f,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = FlashlightMotion.PressSpring,
        label = "pressBounce",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 点击 + 按压回弹 + 触感反馈的合并修饰符。
 * 请先 `.clip(shape)` 再调用，保证水波纹与缩放都留在圆角范围内。
 */
fun Modifier.clickableWithBounce(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    haptic: FlashlightHaptics? = null,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = FlashlightMotion.PressSpring,
        label = "clickableBounce",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = {
                haptic?.click()
                onClick()
            },
        )
}

/**
 * 错峰入场：首次进入组合时从下方 [offsetY] 处上移并淡入，
 * 第 [index] 项按 [FlashlightMotion.staggerDelayMs] 延迟出现；[trigger] 变化时重播。
 * 只影响绘制层（graphicsLayer），不触发布局重排。
 */
@Composable
fun Modifier.staggeredEntrance(
    index: Int,
    trigger: Any? = Unit,
    offsetY: Dp = 18.dp,
): Modifier {
    val progress = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger, index) {
        progress.snapTo(0f)
        delay(FlashlightMotion.staggerDelayMs(index).toLong())
        progress.animateTo(1f, FlashlightMotion.enterTween())
    }
    return this.graphicsLayer {
        val value = progress.value
        alpha = value
        translationY = (1f - value) * offsetY.toPx()
    }
}
