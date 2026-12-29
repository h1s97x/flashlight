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
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.zenkit.flashlight.domain.BrightnessPresets
import com.zenkit.flashlight.domain.SosPattern
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.components.BrightnessGlyph
import com.zenkit.flashlight.ui.components.CircleIconButton
import com.zenkit.flashlight.ui.components.FlashEmptyState
import com.zenkit.flashlight.ui.components.FlashlightCard
import com.zenkit.flashlight.ui.components.NoticeCard
import com.zenkit.flashlight.ui.components.PowerButton
import com.zenkit.flashlight.ui.components.SettingsGlyph
import com.zenkit.flashlight.ui.components.TimerGlyph
import com.zenkit.flashlight.ui.components.pressBounce
import com.zenkit.flashlight.ui.components.rememberFlashlightHaptics
import com.zenkit.flashlight.ui.components.staggeredEntrance
import com.zenkit.flashlight.ui.labelRes
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import com.zenkit.flashlight.ui.theme.FlashlightPillShape
import kotlin.math.roundToInt

/** 国际摩尔斯 SOS 的 9 个符号：前 3 个点、中 3 个划、后 3 个点；true 为点、false 为划。 */
private val SosRhythmSymbols = listOf(true, true, true, false, false, false, true, true, true)

/**
 * 主界面：错峰入场的标题、大开关按钮（带光晕）、状态文案、SOS 卡片（含节奏进度）与亮度卡片。
 * 无闪光灯设备显示空态卡片；被占用时在顶部展开提示条。
 */
@Composable
fun HomeScreen(
    state: FlashlightUiState,
    onPowerClick: () -> Unit,
    onSosEnabledChange: (Boolean) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onTimerChange: (Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val hasFlash = state.hasFlash

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(index = 0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_title),
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = colors.onBackground,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText,
                    )
                }
                CircleIconButton(
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = onOpenSettings,
                ) { tint ->
                    SettingsGlyph(modifier = Modifier.size(22.dp), tint = tint)
                }
            }

            // 被相机或其他应用占用时的提示：出现与恢复都带展开 / 收起过渡。
            AnimatedVisibility(
                visible = hasFlash && !state.torchAvailable,
                enter = fadeIn(FlashlightMotion.mediumTween()) +
                    expandVertically(FlashlightMotion.mediumTween()),
                exit = fadeOut(FlashlightMotion.fastTween()) +
                    shrinkVertically(FlashlightMotion.fastTween()),
            ) {
                Box(modifier = Modifier.padding(top = 10.dp)) {
                    NoticeCard(
                        title = stringResource(R.string.unavailable_notice_title),
                        description = stringResource(R.string.unavailable_notice_desc),
                    )
                }
            }

            if (hasFlash) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .staggeredEntrance(index = 1),
                    contentAlignment = Alignment.Center,
                ) {
                    PowerButton(
                        isOn = state.isOn,
                        isLit = state.isLit,
                        isSos = state.isSos,
                        enabled = state.hasFlash,
                        contentDescription = stringResource(
                            if (state.isOn) R.string.power_on else R.string.power_off,
                        ),
                        onClick = onPowerClick,
                    )
                }
                Spacer(Modifier.height(4.dp))
                StateHeading(
                    state = state,
                    modifier = Modifier.staggeredEntrance(index = 2),
                )
                Spacer(Modifier.height(20.dp))
                SosCard(
                    state = state,
                    onSosEnabledChange = onSosEnabledChange,
                    modifier = Modifier.staggeredEntrance(index = 3),
                )
                Spacer(Modifier.height(12.dp))
                BrightnessCard(
                    state = state,
                    onBrightnessChange = onBrightnessChange,
                    modifier = Modifier.staggeredEntrance(index = 4),
                )
                Spacer(Modifier.height(12.dp))
                TimerCard(
                    state = state,
                    onTimerChange = onTimerChange,
                    modifier = Modifier.staggeredEntrance(index = 5),
                )
            } else {
                FlashEmptyState(
                    title = stringResource(R.string.no_flash_title),
                    description = stringResource(R.string.no_flash_desc),
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .staggeredEntrance(index = 1),
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.home_footer),
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(index = 6),
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedText,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

/** 状态标题与副标题：文案切换（关 / 常亮 / SOS / 亮度档位变化）时做淡入与轻微滑动。 */
@Composable
private fun StateHeading(
    state: FlashlightUiState,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val stateTitle = stringResource(
        when {
            state.isSos -> R.string.state_sos
            state.isOn -> R.string.state_on
            else -> R.string.state_off
        },
    )
    val stateSubtitle = when {
        state.isSos -> stringResource(
            R.string.state_sub_sos,
            stringResource(state.settings.sosSpeed.labelRes()),
        )
        state.isOn && state.supportsBrightness -> stringResource(
            R.string.state_sub_on_brightness,
            state.brightnessLevel,
            state.capabilities.maxBrightnessLevel,
        )
        state.isOn -> stringResource(R.string.state_sub_on)
        else -> stringResource(R.string.state_sub_off)
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = stateTitle,
            transitionSpec = {
                (fadeIn(FlashlightMotion.mediumTween()) +
                    slideInVertically(FlashlightMotion.mediumTween()) { it / 5 }) togetherWith
                    (fadeOut(FlashlightMotion.fastTween()) +
                        slideOutVertically(FlashlightMotion.fastTween()) { -it / 5 })
            },
            contentAlignment = Alignment.Center,
            label = "stateTitle",
        ) { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp, lineHeight = 26.sp),
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = stateSubtitle,
            transitionSpec = {
                fadeIn(FlashlightMotion.mediumTween(delayMs = 40)) togetherWith
                    fadeOut(FlashlightMotion.fastTween())
            },
            contentAlignment = Alignment.Center,
            label = "stateSubtitle",
        ) { subtitle ->
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.mutedText,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** SOS 卡片：运行中切换为柔和强调底色，并展开 9 个摩尔斯符号的节奏进度。 */
@Composable
private fun SosCard(
    state: FlashlightUiState,
    onSosEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFlashlightHaptics()
    val enabled = state.canUseTorch
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (state.isSos) palette.accentSoft else palette.card,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosContainer",
    )
    val border by animateColorAsState(
        targetValue = if (state.isSos) colors.primary.copy(alpha = 0.32f) else palette.cardBorder,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosBorder",
    )
    val badgeColor by animateColorAsState(
        targetValue = if (state.isSos) colors.primary else colors.primaryContainer,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosBadge",
    )
    val badgeContent by animateColorAsState(
        targetValue = if (state.isSos) colors.onPrimary else colors.onPrimaryContainer,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosBadgeContent",
    )
    val titleColor by animateColorAsState(
        targetValue = if (state.isSos) palette.onAccentSoft else colors.onSurface,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosTitle",
    )
    val descColor by animateColorAsState(
        targetValue = if (state.isSos) palette.onAccentSoft.copy(alpha = 0.78f) else palette.mutedText,
        animationSpec = FlashlightMotion.mediumTween(),
        label = "sosDesc",
    )

    FlashlightCard(
        modifier = modifier,
        contentPadding = 0.dp,
        containerColor = container,
        borderColor = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressBounce(interaction, pressedScale = 0.985f, enabled = enabled)
                .toggleable(
                    value = state.isSos,
                    interactionSource = interaction,
                    indication = ripple(),
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = { value ->
                        haptics.tick()
                        onSosEnabledChange(value)
                    },
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "SOS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeContent,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sos_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.sos_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = descColor,
                )
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = state.isSos,
                onCheckedChange = null,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = palette.mutedText,
                    uncheckedTrackColor = palette.innerTile,
                    uncheckedBorderColor = palette.cardBorder,
                ),
            )
        }
        // 节奏进度：仅 SOS 运行中展开，随 sosStep 逐符号点亮。
        AnimatedVisibility(
            visible = state.isSos,
            enter = fadeIn(FlashlightMotion.mediumTween()) +
                expandVertically(FlashlightMotion.mediumTween()),
            exit = fadeOut(FlashlightMotion.fastTween()) +
                shrinkVertically(FlashlightMotion.fastTween()),
        ) {
            SosRhythmIndicator(
                sosStep = state.sosStep,
                isLit = state.isLit,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}

/** SOS 节奏进度：3 组共 9 个摩尔斯符号（点 / 划），已完成的符号着主色，当前点亮步放大。 */
@Composable
private fun SosRhythmIndicator(
    sosStep: Int,
    isLit: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val progress = if (sosStep >= 0) sosStep + 1 else 0
    val description = stringResource(R.string.sos_rhythm_desc, progress, SosPattern.STEPS_PER_CYCLE)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.sos_rhythm_label),
                style = MaterialTheme.typography.labelMedium,
                color = palette.onAccentSoft.copy(alpha = 0.75f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$progress / ${SosPattern.STEPS_PER_CYCLE}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.onAccentSoft,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SosRhythmSymbols.forEachIndexed { index, isDot ->
                if (index == 3 || index == 6) Spacer(Modifier.width(12.dp))
                val litStep = index * 2
                val passed = sosStep >= 0 && litStep <= sosStep
                val current = passed && isLit && litStep == sosStep
                val color by animateColorAsState(
                    targetValue = if (passed) colors.primary else colors.primary.copy(alpha = 0.22f),
                    animationSpec = FlashlightMotion.fastTween(),
                    label = "rhythmColor",
                )
                val scale by animateFloatAsState(
                    targetValue = if (current) 1.25f else 1f,
                    animationSpec = FlashlightMotion.BounceSpring,
                    label = "rhythmScale",
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(width = if (isDot) 8.dp else 20.dp, height = 8.dp)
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
}

/** 亮度卡片：快捷档位（低 / 中 / 高）+ 滑块，档位数值变化带切换动画。 */
@Composable
private fun BrightnessCard(
    state: FlashlightUiState,
    onBrightnessChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFlashlightHaptics()
    FlashlightCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrightnessGlyph(modifier = Modifier.size(20.dp), tint = colors.onSurface)
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.brightness_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            if (state.supportsBrightness) {
                AnimatedContent(
                    targetState = state.brightnessLevel,
                    transitionSpec = {
                        (fadeIn(FlashlightMotion.fastTween()) +
                            slideInVertically(FlashlightMotion.fastTween()) { it / 3 }) togetherWith
                            (fadeOut(FlashlightMotion.fastTween()) +
                                slideOutVertically(FlashlightMotion.fastTween()) { -it / 3 })
                    },
                    label = "brightnessValue",
                ) { level ->
                    Text(
                        text = stringResource(
                            R.string.brightness_level_value,
                            level,
                            state.capabilities.maxBrightnessLevel,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.brightness_unsupported_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.mutedText,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.supportsBrightness) {
            val maxLevel = state.capabilities.maxBrightnessLevel.coerceAtLeast(2)
            val presets = remember(maxLevel) { BrightnessPresets.forMaxLevel(maxLevel) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    ChoiceChip(
                        label = stringResource(preset.kind.labelRes()),
                        selected = state.brightnessLevel == preset.level,
                        enabled = state.canUseTorch,
                        onClick = {
                            haptics.tick()
                            onBrightnessChange(preset.level)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Slider(
                value = state.brightnessLevel.coerceIn(1, maxLevel).toFloat(),
                onValueChange = { onBrightnessChange(it.roundToInt()) },
                onValueChangeFinished = { haptics.tick() },
                valueRange = 1f..maxLevel.toFloat(),
                steps = (maxLevel - 2).coerceAtLeast(0),
                enabled = state.canUseTorch,
                colors = SliderDefaults.colors(
                    thumbColor = colors.primary,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = palette.track,
                    activeTickColor = colors.onPrimary.copy(alpha = 0.55f),
                    inactiveTickColor = palette.mutedText.copy(alpha = 0.4f),
                    disabledThumbColor = palette.mutedText,
                    disabledActiveTrackColor = palette.track,
                    disabledInactiveTrackColor = palette.track,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.brightness_low),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText,
                )
                Text(
                    text = stringResource(R.string.brightness_high),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText,
                )
            }
            if (state.isSos) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.sos_brightness_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText,
                )
            }
        } else {
            Text(
                text = stringResource(R.string.brightness_unsupported_desc),
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedText,
            )
        }
    }
}

/** 定时关闭卡片：关闭 / 5 / 15 / 30 分钟胶囊，运行中显示 mm:ss 倒计时。 */
@Composable
private fun TimerCard(
    state: FlashlightUiState,
    onTimerChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFlashlightHaptics()
    val selectedTimer = if (state.hasActiveTimer) {
        AutoOffTimer.entries.firstOrNull {
            it.minutes > 0 && it.totalSeconds == state.timerTotalSeconds
        } ?: AutoOffTimer.OFF
    } else {
        AutoOffTimer.OFF
    }
    FlashlightCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimerGlyph(modifier = Modifier.size(20.dp), tint = colors.onSurface)
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.timer_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            if (state.hasActiveTimer) {
                Text(
                    text = stringResource(
                        R.string.timer_remaining,
                        state.timerRemainingSeconds / 60,
                        state.timerRemainingSeconds % 60,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = colors.primary,
                )
            } else {
                Text(
                    text = stringResource(R.string.timer_idle),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.mutedText,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AutoOffTimer.entries.forEach { timer ->
                ChoiceChip(
                    label = stringResource(timer.labelRes()),
                    selected = selectedTimer == timer,
                    enabled = state.canUseTorch && (timer == AutoOffTimer.OFF || state.isOn),
                    onClick = {
                        haptics.tick()
                        onTimerChange(timer.minutes)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (state.isOn) R.string.timer_desc else R.string.timer_desc_off,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = palette.mutedText,
        )
    }
}

/** 快捷档位胶囊：48dp 触控高度、选中主色填充、按压回弹与触感。 */
@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val container by animateColorAsState(
        targetValue = if (selected) colors.primary else palette.innerTile,
        animationSpec = FlashlightMotion.fastTween(),
        label = "presetContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else palette.mutedText,
        animationSpec = FlashlightMotion.fastTween(),
        label = "presetContent",
    )
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(FlashlightPillShape)
            .pressBounce(interaction, pressedScale = 0.94f, enabled = enabled)
            .background(container)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (enabled) content else content.copy(alpha = 0.4f),
        )
    }
}
