package com.zenkit.flashlight.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.flashlight.R
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.components.BrightnessGlyph
import com.zenkit.flashlight.ui.components.CircleIconButton
import com.zenkit.flashlight.ui.components.FlashlightCard
import com.zenkit.flashlight.ui.components.NoticeCard
import com.zenkit.flashlight.ui.components.PowerButton
import com.zenkit.flashlight.ui.components.SettingsGlyph
import com.zenkit.flashlight.ui.labelRes
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import kotlin.math.roundToInt

/** 主界面：大开关按钮 + SOS 卡片 + 亮度卡片，顶部可进入设置。 */
@Composable
fun HomeScreen(
    state: FlashlightUiState,
    onPowerClick: () -> Unit,
    onSosEnabledChange: (Boolean) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme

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
                modifier = Modifier.fillMaxWidth(),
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

            Spacer(Modifier.height(16.dp))
            if (!state.hasFlash) {
                NoticeCard(
                    title = stringResource(R.string.no_flash_title),
                    description = stringResource(R.string.no_flash_desc),
                )
                Spacer(Modifier.height(8.dp))
            } else if (!state.torchAvailable) {
                NoticeCard(
                    title = stringResource(R.string.unavailable_notice_title),
                    description = stringResource(R.string.unavailable_notice_desc),
                )
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                PowerButton(
                    isOn = state.isOn,
                    isLit = state.isLit,
                    isSos = state.isSos,
                    enabled = state.hasFlash,
                    contentDescription = stringResource(
                        when {
                            !state.hasFlash -> R.string.power_unavailable
                            state.isOn -> R.string.power_on
                            else -> R.string.power_off
                        },
                    ),
                    onClick = onPowerClick,
                )
            }
            Spacer(Modifier.height(4.dp))

            val stateTitle = stringResource(
                when {
                    !state.hasFlash -> R.string.state_no_flash
                    state.isSos -> R.string.state_sos
                    state.isOn -> R.string.state_on
                    else -> R.string.state_off
                },
            )
            val stateSubtitle = when {
                !state.hasFlash -> stringResource(R.string.state_sub_no_flash)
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
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stateTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stateSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedText,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(22.dp))
            SosCard(
                state = state,
                onSosEnabledChange = onSosEnabledChange,
            )
            Spacer(Modifier.height(12.dp))
            BrightnessCard(
                state = state,
                onBrightnessChange = onBrightnessChange,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.home_footer),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedText,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun SosCard(
    state: FlashlightUiState,
    onSosEnabledChange: (Boolean) -> Unit,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val enabled = state.canUseTorch
    FlashlightCard(contentPadding = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, role = Role.Switch) {
                    onSosEnabledChange(!state.isSos)
                }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (state.isSos) colors.primary else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "SOS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isSos) colors.onPrimary else colors.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sos_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.sos_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText,
                )
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = state.isSos,
                onCheckedChange = onSosEnabledChange,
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
    }
}

@Composable
private fun BrightnessCard(
    state: FlashlightUiState,
    onBrightnessChange: (Int) -> Unit,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    FlashlightCard {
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
                Text(
                    text = stringResource(
                        R.string.brightness_level_value,
                        state.brightnessLevel,
                        state.capabilities.maxBrightnessLevel,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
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
            Slider(
                value = state.brightnessLevel.coerceIn(1, maxLevel).toFloat(),
                onValueChange = { onBrightnessChange(it.roundToInt()) },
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
