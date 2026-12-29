package com.zenkit.flashlight.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/**
 * 手写 Canvas 图标（24dp 网格、圆头描边），沿用 clock 的做法，
 * 不引入 material-icons 扩展包，颜色统一由 tint 控制。
 */
@Composable
fun FlashlightGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 1.9f * u
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)

        // 灯头梯形
        val head = Path().apply {
            moveTo(8.4f * u, 5.4f * u)
            lineTo(15.6f * u, 5.4f * u)
            lineTo(14.2f * u, 9.6f * u)
            lineTo(9.8f * u, 9.6f * u)
            close()
        }
        drawPath(head, tint, style = stroke)

        // 手柄
        drawLine(tint, p(9.8f, 9.6f), p(9.8f, 18.6f), sw, StrokeCap.Round)
        drawLine(tint, p(14.2f, 9.6f), p(14.2f, 18.6f), sw, StrokeCap.Round)
        val foot = Path().apply {
            moveTo(9.8f * u, 18.6f * u)
            quadraticBezierTo(9.8f * u, 20.2f * u, 12f * u, 20.2f * u)
            quadraticBezierTo(14.2f * u, 20.2f * u, 14.2f * u, 18.6f * u)
        }
        drawPath(foot, tint, style = stroke)

        // 开关横线
        drawLine(tint, p(10.2f, 15.4f), p(13.8f, 15.4f), 1.8f * u, StrokeCap.Round)

        // 光束
        drawLine(tint, p(12f, 3.2f), p(12f, 1.6f), sw, StrokeCap.Round)
        drawLine(tint, p(7.9f, 3.9f), p(6.4f, 2.4f), sw, StrokeCap.Round)
        drawLine(tint, p(16.1f, 3.9f), p(17.6f, 2.4f), sw, StrokeCap.Round)
    }
}

@Composable
fun SettingsGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 1.9f * u
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        // 第一行滑杆：旋钮位于 9
        drawLine(tint, p(3.5f, 8f), p(6.4f, 8f), sw, StrokeCap.Round)
        drawLine(tint, p(11.6f, 8f), p(20.5f, 8f), sw, StrokeCap.Round)
        drawCircle(tint, radius = 2.5f * u, center = p(9f, 8f), style = Stroke(sw))
        // 第二行滑杆：旋钮位于 15
        drawLine(tint, p(3.5f, 16f), p(12.4f, 16f), sw, StrokeCap.Round)
        drawLine(tint, p(17.6f, 16f), p(20.5f, 16f), sw, StrokeCap.Round)
        drawCircle(tint, radius = 2.5f * u, center = p(15f, 16f), style = Stroke(sw))
    }
}

@Composable
fun BackGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 2f * u
        val path = Path().apply {
            moveTo(14.5f * u, 5f * u)
            lineTo(7.5f * u, 12f * u)
            lineTo(14.5f * u, 19f * u)
        }
        drawPath(path, tint, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun WarningGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 1.9f * u
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        val triangle = Path().apply {
            moveTo(12f * u, 4f * u)
            lineTo(20.4f * u, 19f * u)
            lineTo(3.6f * u, 19f * u)
            close()
        }
        drawPath(triangle, tint, style = stroke)
        drawLine(tint, p(12f, 9.4f), p(12f, 13.8f), sw, StrokeCap.Round)
        drawCircle(tint, radius = 1.05f * u, center = p(12f, 16.4f))
    }
}

@Composable
fun TimerGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 1.9f * u
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val center = Offset(12f * u, 13f * u)
        drawCircle(tint, radius = 8f * u, center = center, style = stroke)
        // 顶部按钮与铭牌
        drawLine(tint, Offset(12f * u, 5f * u), Offset(12f * u, 2.4f * u), sw, StrokeCap.Round)
        drawLine(tint, Offset(8.6f * u, 2.4f * u), Offset(15.4f * u, 2.4f * u), sw, StrokeCap.Round)
        // 指针
        drawLine(tint, center, Offset(12f * u, 8.2f * u), sw, StrokeCap.Round)
        drawLine(tint, center, Offset(16f * u, 14.6f * u), sw, StrokeCap.Round)
    }
}

@Composable
fun BrightnessGlyph(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val sw = 1.8f * u
        val center = Offset(12f * u, 12f * u)
        drawCircle(tint, radius = 3.5f * u, center = center, style = Stroke(sw))
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val inner = 6.2f * u
            val outer = 8.6f * u
            drawLine(
                color = tint,
                start = Offset(center.x + cosA * inner, center.y + sinA * inner),
                end = Offset(center.x + cosA * outer, center.y + sinA * outer),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        }
    }
}
