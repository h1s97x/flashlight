package com.zenkit.flashlight.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** 全局动效令牌：统一时长、缓动、弹簧与错峰节奏，避免各页面各写一套。 */
object FlashlightMotion {
    const val FAST_MS = 160
    const val MEDIUM_MS = 260
    const val SLOW_MS = 380

    /** 列表错峰入场：每项递增 55ms，封顶 330ms，避免长列表等待过久。 */
    const val STAGGER_STEP_MS = 55
    const val STAGGER_MAX_DELAY_MS = 330

    /** 标准减速曲线：起步快、收尾柔，贴近 ColorOS 的顺滑感。 */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 强调曲线：用于入场与转场，尾部更慢。 */
    val EmphasizedEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** 按压缩放弹簧（回弹轻微、跟手）。 */
    val PressSpring = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)

    /** 选中 / 点亮切换的弹性弹簧。 */
    val BounceSpring = spring<Float>(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium)

    fun <T> fastTween(delayMs: Int = 0): TweenSpec<T> = tween(FAST_MS, delayMs, easing = StandardEasing)

    fun <T> mediumTween(delayMs: Int = 0): TweenSpec<T> = tween(MEDIUM_MS, delayMs, easing = StandardEasing)

    fun <T> enterTween(delayMs: Int = 0): TweenSpec<T> = tween(SLOW_MS, delayMs, easing = EmphasizedEasing)

    /** 第 [index] 项的错峰入场延迟（毫秒）。 */
    fun staggerDelayMs(index: Int): Int =
        (index.coerceAtLeast(0) * STAGGER_STEP_MS).coerceAtMost(STAGGER_MAX_DELAY_MS)
}
