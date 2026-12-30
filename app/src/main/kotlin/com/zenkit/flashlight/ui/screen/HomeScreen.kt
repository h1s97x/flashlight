package com.zenkit.flashlight.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.AutoOffTimer
import com.zenkit.flashlight.domain.BrightnessPresetKind
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SosPattern
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.components.BrightnessStage
import com.zenkit.flashlight.ui.components.ScreenColorPresetRow
import com.zenkit.flashlight.ui.components.SettingsGlyph
import com.zenkit.flashlight.ui.components.TimerGlyph
import com.zenkit.flashlight.ui.components.WarningGlyph
import com.zenkit.flashlight.ui.components.clickableWithBounce
import com.zenkit.flashlight.ui.components.pressBounce
import com.zenkit.flashlight.ui.components.rememberFlashlightHaptics
import com.zenkit.flashlight.ui.components.staggeredEntrance
import com.zenkit.flashlight.ui.labelRes
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import com.zenkit.flashlight.ui.theme.FlashlightPillShape
import com.zenkit.flashlight.ui.theme.FlashlightSmallShape

/** 国际摩尔斯 SOS 的 9 个符号：前 3 个点、中 3 个划、后 3 个点；true 为点、false 为划。 */
private val SosRhythmSymbols = listOf(true, true, true, false, false, false, true, true, true)

private val DarkSceneTop = Color(0xFF17181D)
private val DarkSceneBottom = Color(0xFF07080A)
private val DarkCardTop = Color(0xFF252529)
private val DarkCardBottom = Color(0xFF121214)
private val StageBeamWarm = Color(0xFFFFD9A6)
private val StageSosAccent = Color(0xFFFF7A6E)
private val StageStrobeAccent = Color(0xFFFF9F43)
private val StageTimerAccent = Color(0xFFFFC857)
private val StageTimerContent = Color(0xFF211600)

/**
 * 主界面：ColorOS 风格手电筒舞台。
 * 顶部居中状态大字，中央一张几乎占满屏的深灰大圆角卡片，卡片内自绘弧形滑杆、
 * 随亮度铺展的光束 / 光晕与底部居中的手电筒图标；保留 SOS、爆闪 / 信标、定时关闭（含倒计时）与设置入口。
 * 屏幕补光可作为独立光源使用：无闪光灯、单级闪光灯降级或手动切换后，卡片整体变为所选颜色补光面，
 * SOS 与爆闪通过补光面明暗交替呈现而不触碰硬件闪光灯。
 */
@Composable
fun HomeScreen(
    state: FlashlightUiState,
    onPowerClick: () -> Unit,
    onSosEnabledChange: (Boolean) -> Unit,
    onStrobeEnabledChange: (Boolean) -> Unit,
    onScreenFillEnabledChange: (Boolean) -> Unit,
    onScreenLightPresetChange: (ScreenLightPreset) -> Unit,
    onStrobeModeChange: (StrobeMode) -> Unit,
    onStrobeFrequencyStep: (Int) -> Unit,
    onBrightnessPreview: (Int) -> Unit,
    onBrightnessCommit: (Int) -> Unit,
    onBrightnessPreset: (BrightnessPresetKind) -> Unit,
    onBrightnessMax: () -> Unit,
    onBrightnessReset: () -> Unit,
    onTimerChange: (Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val preset = state.screenLightPreset
    val fillBase = Color(preset.baseArgb)
    val fillHighlight = Color(preset.highlightArgb)
    val fillActive = state.usesScreenFill && state.isOn && (!state.isBlinking || state.isLit)
    val fillP = state.brightnessPercent.coerceIn(0, 100) / 100f
    val fillColor = if (fillActive) lerp(fillBase, fillHighlight, fillP) else DarkSceneTop
    val contentColor = if (fillActive) Color(preset.contentArgb) else Color.White
    val cardTop = if (fillActive) lerp(fillBase, fillHighlight, 0.25f + 0.75f * fillP) else DarkCardTop
    val cardBottom = if (fillActive) lerp(fillBase, fillHighlight, fillP) else DarkCardBottom
    val cardBorder = if (fillActive) Color(0x14000000) else Color(0x18FFFFFF)
    val fillNoticeRes = when {
        !state.hasFlash -> R.string.stage_screen_fill_notice_no_flash
        !state.capabilities.supportsBrightness -> R.string.stage_screen_fill_notice
        state.settings.screenFillEnabled -> R.string.stage_screen_fill_notice_manual
        else -> null
    }
    val cardShape = RoundedCornerShape(36.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        StageSceneBackground(
            fillActive = fillActive,
            fillColor = fillColor,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(cardShape)
                .background(Brush.verticalGradient(listOf(cardTop, cardBottom)))
                .border(1.dp, cardBorder, cardShape)
                .staggeredEntrance(index = 0),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StageHeader(
                    state = state,
                    contentColor = contentColor,
                    onOpenSettings = onOpenSettings,
                )

                // 被相机或其他应用占用时的提示：出现与恢复都带展开 / 收起过渡。
                AnimatedVisibility(
                    visible = state.hasFlash && !state.torchAvailable && !state.usesScreenOnly,
                    enter = fadeIn(FlashlightMotion.mediumTween()) +
                        expandVertically(FlashlightMotion.mediumTween()),
                    exit = fadeOut(FlashlightMotion.fastTween()) +
                        shrinkVertically(FlashlightMotion.fastTween()),
                ) {
                    UnavailableBanner(
                        contentColor = contentColor,
                        fillActive = fillActive,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (fillNoticeRes != null) {
                    Text(
                        text = stringResource(fillNoticeRes),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fillActive) contentColor.copy(alpha = 0.72f) else StageBeamWarm,
                        textAlign = TextAlign.Center,
                    )
                }
                if (state.brightnessFallback && !state.usesScreenFill) {
                    Text(
                        text = stringResource(R.string.stage_brightness_fallback_notice),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fillActive) contentColor.copy(alpha = 0.72f) else StageBeamWarm,
                        textAlign = TextAlign.Center,
                    )
                }

                if (state.hasFlash && state.capabilities.supportsBrightness) {
                    LightSourceSelector(
                        screenFillEnabled = state.settings.screenFillEnabled,
                        contentColor = contentColor,
                        onScreenFillEnabledChange = onScreenFillEnabledChange,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (state.usesScreenFill) {
                    ScreenColorPresetRow(
                        selected = state.screenLightPreset,
                        onSelect = onScreenLightPresetChange,
                        contentColor = contentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))
                StageControls(
                    state = state,
                    contentColor = contentColor,
                    onSosEnabledChange = onSosEnabledChange,
                    onStrobeEnabledChange = onStrobeEnabledChange,
                    onTimerChange = onTimerChange,
                )
                BrightnessPresetRow(
                    state = state,
                    contentColor = contentColor,
                    fillActive = fillActive,
                    onSelect = onBrightnessPreset,
                    modifier = Modifier.padding(top = 2.dp),
                )
                AnimatedVisibility(
                    visible = state.isStrobe,
                    enter = fadeIn(FlashlightMotion.mediumTween()) +
                        expandVertically(FlashlightMotion.mediumTween()),
                    exit = fadeOut(FlashlightMotion.fastTween()) +
                        shrinkVertically(FlashlightMotion.fastTween()),
                ) {
                    StrobeControlRow(
                        state = state,
                        contentColor = contentColor,
                        fillActive = fillActive,
                        onModeChange = onStrobeModeChange,
                        onFrequencyStep = onStrobeFrequencyStep,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                AnimatedVisibility(
                    visible = state.isSos,
                    enter = fadeIn(FlashlightMotion.mediumTween()) +
                        expandVertically(FlashlightMotion.mediumTween()),
                    exit = fadeOut(FlashlightMotion.fastTween()) +
                        shrinkVertically(FlashlightMotion.fastTween()),
                ) {
                    SosRhythmRow(
                        sosStep = state.sosStep,
                        isLit = state.isLit,
                        contentColor = contentColor,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                BrightnessValueLabel(
                    state = state,
                    contentColor = contentColor,
                    modifier = Modifier.padding(top = 8.dp),
                )
                BrightnessStage(
                    state = state,
                    contentColor = contentColor,
                    fillModeActive = fillActive,
                    beamColor = if (fillActive) {
                        lerp(fillBase, fillHighlight, 0.9f)
                    } else {
                        StageBeamWarm
                    },
                    onPowerClick = onPowerClick,
                    onBrightnessPreview = onBrightnessPreview,
                    onBrightnessCommit = onBrightnessCommit,
                    onBrightnessMax = onBrightnessMax,
                    onBrightnessReset = onBrightnessReset,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                )
                if (state.isSos) {
                    Text(
                        text = stringResource(R.string.stage_sos_hint),
                        modifier = Modifier.padding(bottom = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.52f),
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    text = stringResource(R.string.stage_hint),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.46f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 顶部标题：状态大字居中，右上角设置入口；文案切换带淡入与轻微滑动。 */
@Composable
private fun StageHeader(
    state: FlashlightUiState,
    contentColor: Color,
    onOpenSettings: () -> Unit,
) {
    val title = stringResource(
        when {
            state.isStrobe && state.strobeMode == StrobeMode.BEACON -> R.string.stage_state_beacon
            state.isStrobe -> R.string.stage_state_strobe
            state.isOn -> R.string.stage_state_on
            else -> R.string.stage_state_off
        },
    )
    val settingsDescription = stringResource(R.string.action_settings)
    val haptics = rememberFlashlightHaptics()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                (
                    fadeIn(FlashlightMotion.mediumTween()) +
                        slideInVertically(FlashlightMotion.mediumTween()) { it / 5 }
                    ) togetherWith
                    (
                        fadeOut(FlashlightMotion.fastTween()) +
                            slideOutVertically(FlashlightMotion.fastTween()) { -it / 5 }
                        )
            },
            contentAlignment = Alignment.Center,
            label = "stageTitle",
        ) { text ->
            Text(
                text = text,
                fontSize = 27.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = contentColor,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(48.dp)
                .clip(CircleShape)
                .background(contentColor.copy(alpha = 0.08f))
                .semantics { contentDescription = settingsDescription }
                .clickableWithBounce(
                    interactionSource = interaction,
                    pressedScale = 0.9f,
                    haptic = haptics,
                    role = Role.Button,
                    onClick = onOpenSettings,
                ),
            contentAlignment = Alignment.Center,
        ) {
            SettingsGlyph(modifier = Modifier.size(21.dp), tint = contentColor.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun UnavailableBanner(
    contentColor: Color,
    fillActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val warningTint = if (fillActive) Color(0xFF8A4B00) else StageBeamWarm
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FlashlightSmallShape)
            .background(warningTint.copy(alpha = if (fillActive) 0.16f else 0.13f))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WarningGlyph(modifier = Modifier.size(18.dp), tint = warningTint)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.unavailable_notice_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
            Text(
                text = stringResource(R.string.unavailable_notice_desc),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.68f),
            )
        }
    }
}

/** SOS、爆闪 / 信标与定时关闭的紧凑胶囊按钮：保留原有功能，与新卡片协同。 */
@Composable
private fun StageControls(
    state: FlashlightUiState,
    contentColor: Color,
    onSosEnabledChange: (Boolean) -> Unit,
    onStrobeEnabledChange: (Boolean) -> Unit,
    onTimerChange: (Int) -> Unit,
) {
    var timerMenuExpanded by remember { mutableStateOf(false) }
    val timerEnabled = (state.canUseTorch && state.isOn) || state.hasActiveTimer
    LaunchedEffect(timerEnabled) {
        if (!timerEnabled) timerMenuExpanded = false
    }
    val haptics = rememberFlashlightHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StagePillButton(
            text = stringResource(
                if (state.isSos) R.string.stage_sos_active else R.string.sos_title,
            ),
            active = state.isSos,
            enabled = state.canUseTorch,
            contentColor = contentColor,
            activeColor = StageSosAccent,
            activeContentColor = Color.White,
            onClick = { onSosEnabledChange(!state.isSos) },
        )
        Spacer(Modifier.width(8.dp))
        val strobeLabel = stringResource(
            when {
                state.isStrobe && state.strobeMode == StrobeMode.BEACON -> R.string.stage_beacon_active
                state.isStrobe -> R.string.stage_strobe_active
                state.strobeMode == StrobeMode.BEACON -> R.string.strobe_mode_beacon
                else -> R.string.strobe_mode_strobe
            },
        )
        StagePillButton(
            text = strobeLabel,
            active = state.isStrobe,
            enabled = state.canUseTorch,
            contentColor = contentColor,
            activeColor = StageStrobeAccent,
            activeContentColor = StageTimerContent,
            onClick = { onStrobeEnabledChange(!state.isStrobe) },
        )
        Spacer(Modifier.width(8.dp))
        Box {
            StagePillButton(
                text = if (state.hasActiveTimer) {
                    stringResource(
                        R.string.stage_timer_remaining,
                        state.timerRemainingSeconds / 60,
                        state.timerRemainingSeconds % 60,
                    )
                } else {
                    stringResource(R.string.stage_timer_button)
                },
                active = state.hasActiveTimer,
                enabled = timerEnabled,
                contentColor = contentColor,
                activeColor = StageTimerAccent,
                activeContentColor = StageTimerContent,
                leadingIcon = { tint ->
                    TimerGlyph(modifier = Modifier.size(16.dp), tint = tint)
                },
                onClick = {
                    if (timerEnabled) {
                        timerMenuExpanded = true
                        haptics.tick()
                    }
                },
            )
            DropdownMenu(
                expanded = timerMenuExpanded,
                onDismissRequest = { timerMenuExpanded = false },
            ) {
                AutoOffTimer.entries.forEach { timer ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(timer.labelRes()),
                                fontWeight = if (
                                    timer == AutoOffTimer.OFF && !state.hasActiveTimer ||
                                    state.hasActiveTimer && timer.totalSeconds == state.timerTotalSeconds
                                ) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                            )
                        },
                        enabled = timerEnabled && (timer == AutoOffTimer.OFF || state.isOn),
                        onClick = {
                            timerMenuExpanded = false
                            haptics.tick()
                            onTimerChange(timer.minutes)
                        },
                    )
                }
            }
        }
    }
}

/** 多级调光设备上的光源切换：在闪光灯与屏幕补光之间独立选择。 */
@Composable
private fun LightSourceSelector(
    screenFillEnabled: Boolean,
    contentColor: Color,
    onScreenFillEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberFlashlightHaptics()
    val description = stringResource(R.string.stage_source_selector_desc)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StagePillButton(
            text = stringResource(R.string.stage_source_flash),
            active = !screenFillEnabled,
            enabled = true,
            contentColor = contentColor,
            activeColor = StageBeamWarm,
            activeContentColor = StageTimerContent,
            onClick = {
                if (screenFillEnabled) {
                    haptics.tick()
                    onScreenFillEnabledChange(false)
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        StagePillButton(
            text = stringResource(R.string.stage_source_screen),
            active = screenFillEnabled,
            enabled = true,
            contentColor = contentColor,
            activeColor = StageBeamWarm,
            activeContentColor = StageTimerContent,
            onClick = {
                if (!screenFillEnabled) {
                    haptics.tick()
                    onScreenFillEnabledChange(true)
                }
            },
        )
    }
}

@Composable
private fun StagePillButton(
    text: String,
    active: Boolean,
    enabled: Boolean,
    contentColor: Color,
    activeColor: Color,
    activeContentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Color) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (active) activeColor else contentColor.copy(alpha = 0.09f),
        animationSpec = FlashlightMotion.fastTween(),
        label = "stagePillContainer",
    )
    val content by animateColorAsState(
        targetValue = if (active) {
            activeContentColor
        } else {
            contentColor.copy(alpha = if (enabled) 0.92f else 0.38f)
        },
        animationSpec = FlashlightMotion.fastTween(),
        label = "stagePillContent",
    )
    Box(
        modifier = modifier
            // 外层保留 48dp 触控热区，内层仍是 38dp 高的紧凑胶囊视觉。
            .height(48.dp)
            .clip(FlashlightPillShape)
            .pressBounce(interaction, pressedScale = 0.94f, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(38.dp)
                .clip(FlashlightPillShape)
                .background(container)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                leadingIcon(content)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = content,
                maxLines = 1,
            )
        }
    }
}

/** 爆闪 / 信标运行时的模式切换与频率步进控件，并附带强光闪烁安全提示。 */
@Composable
private fun StrobeControlRow(
    state: FlashlightUiState,
    contentColor: Color,
    fillActive: Boolean,
    onModeChange: (StrobeMode) -> Unit,
    onFrequencyStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberFlashlightHaptics()
    val enabled = state.canUseTorch
    val mode = state.strobeMode
    val frequency = state.strobeFrequencyTenths
    val decreaseEnabled = enabled && frequency > StrobePattern.minTenths(mode)
    val increaseEnabled = enabled && frequency < StrobePattern.maxTenths(mode)
    val frequencyText = StrobePattern.formatHz(frequency)
    val frequencyDescription = stringResource(R.string.strobe_frequency_value, frequencyText)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StrobeModePill(
                text = stringResource(R.string.strobe_mode_strobe),
                active = mode == StrobeMode.STROBE,
                enabled = enabled,
                contentColor = contentColor,
                onClick = {
                    if (mode != StrobeMode.STROBE) {
                        haptics.tick()
                        onModeChange(StrobeMode.STROBE)
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
            StrobeModePill(
                text = stringResource(R.string.strobe_mode_beacon),
                active = mode == StrobeMode.BEACON,
                enabled = enabled,
                contentColor = contentColor,
                onClick = {
                    if (mode != StrobeMode.BEACON) {
                        haptics.tick()
                        onModeChange(StrobeMode.BEACON)
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            StrobeFrequencyButton(
                symbol = "−",
                description = stringResource(R.string.strobe_frequency_decrease),
                enabled = decreaseEnabled,
                contentColor = contentColor,
                onClick = {
                    haptics.tick()
                    onFrequencyStep(-1)
                },
            )
            Column(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .semantics { contentDescription = frequencyDescription },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.strobe_frequency_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.52f),
                    maxLines = 1,
                )
                Text(
                    text = frequencyText,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor.copy(alpha = if (enabled) 0.88f else 0.38f),
                    maxLines = 1,
                )
            }
            StrobeFrequencyButton(
                symbol = "+",
                description = stringResource(R.string.strobe_frequency_increase),
                enabled = increaseEnabled,
                contentColor = contentColor,
                onClick = {
                    haptics.tick()
                    onFrequencyStep(1)
                },
            )
        }
        Text(
            text = stringResource(R.string.stage_strobe_warning),
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (fillActive) Color(0xFF8A4B00) else StageTimerAccent,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StrobeModePill(
    text: String,
    active: Boolean,
    enabled: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (active) StageStrobeAccent else contentColor.copy(alpha = 0.09f),
        animationSpec = FlashlightMotion.fastTween(),
        label = "strobeModeContainer",
    )
    val content by animateColorAsState(
        targetValue = if (active) {
            StageTimerContent
        } else {
            contentColor.copy(alpha = if (enabled) 0.88f else 0.38f)
        },
        animationSpec = FlashlightMotion.fastTween(),
        label = "strobeModeContent",
    )
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(FlashlightPillShape)
            .pressBounce(interaction, pressedScale = 0.94f, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            modifier = Modifier
                .height(34.dp)
                .clip(FlashlightPillShape)
                .background(container)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
private fun StrobeFrequencyButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(FlashlightPillShape)
            .pressBounce(interaction, pressedScale = 0.9f, enabled = enabled)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(contentColor.copy(alpha = if (enabled) 0.10f else 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor.copy(alpha = if (enabled) 0.90f else 0.30f),
                maxLines = 1,
            )
        }
    }
}

/** SOS 节奏进度：3 组共 9 个摩尔斯符号，已完成的符号着强调色，当前点亮步放大。 */
@Composable
private fun SosRhythmRow(
    sosStep: Int,
    isLit: Boolean,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val progress = if (sosStep >= 0) sosStep + 1 else 0
    val description = stringResource(R.string.sos_rhythm_desc, progress, SosPattern.STEPS_PER_CYCLE)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "SOS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = StageSosAccent,
            modifier = Modifier.padding(end = 8.dp),
        )
        SosRhythmSymbols.forEachIndexed { index, isDot ->
            if (index == 3 || index == 6) Spacer(Modifier.width(8.dp))
            val litStep = index * 2
            val passed = sosStep >= 0 && litStep <= sosStep
            val current = passed && isLit && litStep == sosStep
            val color by animateColorAsState(
                targetValue = if (passed) StageSosAccent else contentColor.copy(alpha = 0.20f),
                animationSpec = FlashlightMotion.fastTween(),
                label = "stageRhythmColor",
            )
            val scale by animateFloatAsState(
                targetValue = if (current) 1.25f else 1f,
                animationSpec = FlashlightMotion.BounceSpring,
                label = "stageRhythmScale",
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(width = if (isDot) 7.dp else 17.dp, height = 7.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(FlashlightPillShape)
                    .background(color),
            )
        }
    }
}

/** 快捷亮度档位：低 / 中 / 高，一键提交并高亮当前档位；每个按钮保持 48dp 触控热区。 */
@Composable
private fun BrightnessPresetRow(
    state: FlashlightUiState,
    contentColor: Color,
    fillActive: Boolean,
    onSelect: (BrightnessPresetKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberFlashlightHaptics()
    val enabled = state.canUseTorch
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.brightnessPresets.forEach { preset ->
            val label = stringResource(preset.kind.labelRes())
            val active = state.brightnessPercent == preset.percent
            val container by animateColorAsState(
                targetValue = when {
                    active && fillActive -> Color(0xFF2B2418)
                    active -> StageBeamWarm
                    else -> contentColor.copy(alpha = 0.08f)
                },
                animationSpec = FlashlightMotion.fastTween(),
                label = "presetContainer",
            )
            val content by animateColorAsState(
                targetValue = when {
                    active && fillActive -> Color.White
                    active -> StageTimerContent
                    else -> contentColor.copy(alpha = if (enabled) 0.88f else 0.38f)
                },
                animationSpec = FlashlightMotion.fastTween(),
                label = "presetContent",
            )
            val interaction = remember { MutableInteractionSource() }
            val description = stringResource(R.string.brightness_preset_desc, label, preset.percent)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(FlashlightPillShape)
                    .pressBounce(interaction, pressedScale = 0.94f, enabled = enabled)
                    .semantics { contentDescription = description }
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            haptics.tick()
                            onSelect(preset.kind)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.brightness_preset_label, label, preset.percent),
                    modifier = Modifier
                        .height(34.dp)
                        .clip(FlashlightPillShape)
                        .background(container)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BrightnessValueLabel(
    state: FlashlightUiState,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val label = if (state.usesScreenFill) {
        stringResource(R.string.stage_fill_value, state.brightnessPercent)
    } else {
        stringResource(R.string.stage_brightness_value, state.brightnessPercent)
    }
    AnimatedContent(
        targetState = label,
        modifier = modifier,
        transitionSpec = {
            (
                fadeIn(FlashlightMotion.fastTween()) +
                    slideInVertically(FlashlightMotion.fastTween()) { it / 3 }
                ) togetherWith
                (
                    fadeOut(FlashlightMotion.fastTween()) +
                        slideOutVertically(FlashlightMotion.fastTween()) { -it / 3 }
                    )
        },
        contentAlignment = Alignment.Center,
        label = "stageBrightnessLabel",
    ) { text ->
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = contentColor.copy(alpha = 0.62f),
            textAlign = TextAlign.Center,
        )
    }
}

/** 虚化的暗色场景背景：深色渐变打底 + 几团柔和径向色块，营造锁屏式暗景氛围。 */
@Composable
private fun StageSceneBackground(
    fillActive: Boolean,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.background(
            if (fillActive) {
                Brush.verticalGradient(listOf(fillColor, fillColor))
            } else {
                Brush.verticalGradient(listOf(DarkSceneTop, DarkSceneBottom))
            },
        ),
    ) {
        if (!fillActive) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val blobs = listOf(
                    Triple(
                        Offset(size.width * 0.16f, size.height * 0.20f),
                        Color(0x38FFB469),
                        size.maxDimension * 0.56f,
                    ),
                    Triple(
                        Offset(size.width * 0.88f, size.height * 0.74f),
                        Color(0x332F6BD8),
                        size.maxDimension * 0.62f,
                    ),
                    Triple(
                        Offset(size.width * 0.52f, size.height * 0.48f),
                        Color(0x22FFFFFF),
                        size.maxDimension * 0.48f,
                    ),
                )
                blobs.forEach { (center, color, radius) ->
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(color, Color.Transparent),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
            }
        }
    }
}
