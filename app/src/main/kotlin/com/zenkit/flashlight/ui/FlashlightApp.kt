package com.zenkit.flashlight.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.zenkit.flashlight.domain.ThemeMode
import com.zenkit.flashlight.ui.screen.HomeScreen
import com.zenkit.flashlight.ui.screen.SettingsScreen
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import com.zenkit.flashlight.ui.theme.FlashlightTheme
import kotlinx.coroutines.delay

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
    val palette = FlashlightDesign.palette
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val view = LocalView.current

    // 状态栏 / 导航栏图标随浅色或深色主题切换。
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    // SOS 节奏循环放在根节点：进入设置页时也必须继续运行。
    val sosRunning = state.isSos
    val sosSpeed = state.settings.sosSpeed
    LaunchedEffect(sosRunning, sosSpeed) {
        if (!sosRunning) return@LaunchedEffect
        while (true) {
            val durationMs = viewModel.performNextSosStep()
            if (durationMs <= 0L) break
            delay(durationMs)
        }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.backgroundTop, palette.backgroundBottom))),
    ) {
        when (screen) {
            FlashlightScreen.MAIN -> HomeScreen(
                state = state,
                onPowerClick = viewModel::onPowerClick,
                onSosEnabledChange = viewModel::setSosEnabled,
                onBrightnessChange = viewModel::setBrightness,
                onOpenSettings = { screen = FlashlightScreen.SETTINGS },
            )

            FlashlightScreen.SETTINGS -> SettingsScreen(
                state = state,
                onThemeModeChange = viewModel::setThemeMode,
                onAutoOffOnExitChange = viewModel::setAutoOffOnExit,
                onSosSpeedChange = viewModel::setSosSpeed,
                onBack = { screen = FlashlightScreen.MAIN },
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
