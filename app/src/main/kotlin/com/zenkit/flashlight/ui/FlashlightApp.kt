package com.zenkit.flashlight.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.zenkit.flashlight.domain.ThemeMode
import com.zenkit.flashlight.domain.WidgetStateMapper
import com.zenkit.flashlight.service.FlashlightSessionService
import com.zenkit.flashlight.ui.screen.HomeScreen
import com.zenkit.flashlight.ui.screen.SettingsScreen
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import com.zenkit.flashlight.ui.theme.FlashlightSmallShape
import com.zenkit.flashlight.ui.theme.FlashlightTheme
import com.zenkit.flashlight.widget.FlashlightWidgetUpdater

private enum class FlashlightScreen {
    MAIN,
    SETTINGS,
}

/** 应用根 Composable：主题解析、SOS 计时循环、全局提示与主界面 / 设置页切换。 */
@Composable
fun FlashlightApp(viewModel: FlashlightViewModel) {
    val state by viewModel.uiState.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (state.settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    FlashlightTheme(darkTheme = darkTheme) {
        FlashlightContent(viewModel = viewModel, state = state, darkTheme = darkTheme)
    }
}

@Composable
private fun FlashlightContent(
    viewModel: FlashlightViewModel,
    state: FlashlightUiState,
    darkTheme: Boolean,
) {
    var screen by rememberSaveable { mutableStateOf(FlashlightScreen.MAIN) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val view = LocalView.current

    // 主界面始终是暗色舞台卡片，状态栏 / 导航栏使用浅色图标；设置页随主题切换。
    // 手电筒或 SOS 运行期间保持屏幕常亮，避免息屏直接掐断 SOS。
    val keepScreenOn = state.isOn || state.isSos
    val lightSystemBars = screen != FlashlightScreen.MAIN && !darkTheme
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightSystemBars
            isAppearanceLightNavigationBars = lightSystemBars
        }
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // 屏幕补光模式：手电筒开启时把当前窗口亮度拉到最高（不申请 WRITE_SETTINGS），
    // 补光面颜色与 SOS 明暗节奏由主界面绘制；关闭或离开时恢复系统默认亮度。
    val fillActive = state.usesScreenFill && state.isOn
    DisposableEffect(view, fillActive) {
        val window = (view.context as? Activity)?.window
        if (window == null || !fillActive) {
            onDispose { }
        } else {
            window.attributes = window.attributes.apply { screenBrightness = 1f }
            onDispose {
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    // SOS / 爆闪与定时关闭由前台服务驱动：进入设置页、切到后台或锁屏时都能继续运行。
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* 拒绝通知权限时仍启动服务，SOS / 爆闪 / 定时在系统任务管理器中可见 */ }
    // 通知权限只在会话开始需要时申请一次，避免运行中切换爆闪频率反复弹权限请求。
    LaunchedEffect(state.needsSession) {
        if (state.needsSession &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(
        state.needsSession,
        state.isOn,
        state.isSos,
        state.isStrobe,
        state.hasActiveTimer,
        state.strobeMode,
        state.strobeFrequencyTenths,
        state.settings.sosSpeed,
        state.settings.steadyNotification,
        state.brightnessPercent,
        state.usesScreenFill,
    ) {
        FlashlightSessionService.sync(context, state)
    }

    // 照明状态变化时同步桌面小组件（SOS / 爆闪点亮与熄灭间隔不触发刷新）。
    val widgetState = WidgetStateMapper.stateFor(
        hasFlash = state.hasFlash,
        torchAvailable = state.torchAvailable,
        isOn = state.isOn,
        isSos = state.isSos,
        isStrobe = state.isStrobe,
        strobeMode = state.strobeMode,
        screenOnly = state.usesScreenOnly,
    )
    LaunchedEffect(widgetState) {
        FlashlightWidgetUpdater.updateAll(context)
    }

    // 一次性提示 -> 底部 Snackbar。
    val message = state.message
    val messageId = state.messageId
    LaunchedEffect(messageId) {
        if (message == null) return@LaunchedEffect
        viewModel.dismissMessage(messageId)
        snackbarHostState.showSnackbar(
            message = context.getString(message.textRes()),
            duration = SnackbarDuration.Short,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FlashlightBackground(
            active = state.isOn,
            lit = state.isLit,
            isSos = state.isBlinking,
            modifier = Modifier.matchParentSize(),
        )
        AnimatedContent(
            targetState = screen,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState == FlashlightScreen.SETTINGS
                val enter = fadeIn(FlashlightMotion.mediumTween()) +
                    slideInHorizontally(FlashlightMotion.mediumTween()) { width ->
                        if (forward) width / 5 else -width / 5
                    }
                val exit = fadeOut(FlashlightMotion.fastTween()) +
                    slideOutHorizontally(FlashlightMotion.fastTween()) { width ->
                        if (forward) -width / 8 else width / 8
                    }
                enter togetherWith exit
            },
            label = "screenTransition",
        ) { target ->
            when (target) {
                FlashlightScreen.MAIN -> HomeScreen(
                    state = state,
                    onPowerClick = viewModel::onPowerClick,
                    onSosEnabledChange = viewModel::setSosEnabled,
                    onStrobeEnabledChange = viewModel::setStrobeEnabled,
                    onScreenFillEnabledChange = viewModel::setScreenFillEnabled,
                    onScreenLightPresetChange = viewModel::setScreenLightPreset,
                    onStrobeModeChange = viewModel::setStrobeMode,
                    onStrobeFrequencyStep = viewModel::adjustStrobeFrequency,
                    onBrightnessPreview = viewModel::previewBrightnessPercent,
                    onBrightnessCommit = viewModel::commitBrightnessPercent,
                    onBrightnessPreset = viewModel::selectBrightnessPreset,
                    onBrightnessMax = viewModel::setBrightnessMax,
                    onBrightnessReset = viewModel::resetBrightnessToDefault,
                    onTimerChange = viewModel::setAutoOffTimer,
                    onOpenSettings = { screen = FlashlightScreen.SETTINGS },
                )

                FlashlightScreen.SETTINGS -> SettingsScreen(
                    state = state,
                    onThemeModeChange = viewModel::setThemeMode,
                    onScreenFillEnabledChange = viewModel::setScreenFillEnabled,
                    onScreenLightPresetChange = viewModel::setScreenLightPreset,
                    onAutoOffOnExitChange = viewModel::setAutoOffOnExit,
                    onSteadyNotificationChange = viewModel::setSteadyNotification,
                    onSosSpeedChange = viewModel::setSosSpeed,
                    onBack = { screen = FlashlightScreen.MAIN },
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            snackbar = { data ->
                Snackbar(
                    snackbarData = data,
                    shape = FlashlightSmallShape,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.inversePrimary,
                )
            },
        )
    }
}

/**
 * 动态分层背景：垂直渐变打底，右上与左下各一团径向柔光；
 * 手电筒开启时柔光变强，SOS 时随点亮步呼吸，关闭时回到克制的静态底色。
 */
@Composable
private fun FlashlightBackground(
    active: Boolean,
    lit: Boolean,
    isSos: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val glowStrength by animateFloatAsState(
        targetValue = when {
            !active -> 0f
            isSos -> if (lit) 0.9f else 0.3f
            else -> 1f
        },
        animationSpec = if (isSos) tween(durationMillis = 120) else FlashlightMotion.mediumTween(),
        label = "backgroundGlow",
    )
    val topGlow by animateColorAsState(
        targetValue = palette.glow.copy(alpha = 0.055f + 0.15f * glowStrength),
        animationSpec = if (isSos) tween(durationMillis = 120) else FlashlightMotion.mediumTween(),
        label = "backgroundTopGlow",
    )
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(palette.backgroundTop, palette.backgroundBottom)),
        ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val topCenter = Offset(size.width * 0.86f, size.height * 0.1f)
            val topRadius = size.maxDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(topGlow, Color.Transparent),
                    center = topCenter,
                    radius = topRadius,
                ),
                radius = topRadius,
                center = topCenter,
            )
            val bottomCenter = Offset(size.width * 0.1f, size.height * 0.82f)
            val bottomRadius = size.maxDimension * 0.55f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.backgroundGlow, Color.Transparent),
                    center = bottomCenter,
                    radius = bottomRadius,
                ),
                radius = bottomRadius,
                center = bottomCenter,
            )
        }
    }
}
