package com.zenkit.flashlight.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.BuildConfig
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.ScreenLightPreset
import com.zenkit.flashlight.domain.SosSpeed
import com.zenkit.flashlight.domain.ThemeMode
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.ui.components.BackGlyph
import com.zenkit.flashlight.ui.components.CircleIconButton
import com.zenkit.flashlight.ui.components.FlashlightCard
import com.zenkit.flashlight.ui.components.InfoRow
import com.zenkit.flashlight.ui.components.ScreenColorPresetRow
import com.zenkit.flashlight.ui.components.SectionLabel
import com.zenkit.flashlight.ui.components.SegmentedControl
import com.zenkit.flashlight.ui.components.ToggleRow
import com.zenkit.flashlight.ui.components.staggeredEntrance
import com.zenkit.flashlight.ui.labelRes
import com.zenkit.flashlight.ui.theme.FlashlightDesign

/** 设置页：深色模式、照明来源与屏幕补光颜色、离场自动关闭与常亮通知、SOS 节奏与关于 / 隐私说明。 */
@Composable
fun SettingsScreen(
    state: FlashlightUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onScreenFillEnabledChange: (Boolean) -> Unit,
    onScreenLightPresetChange: (ScreenLightPreset) -> Unit,
    onAutoOffOnExitChange: (Boolean) -> Unit,
    onSteadyNotificationChange: (Boolean) -> Unit,
    onSosSpeedChange: (SosSpeed) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val themeModes = ThemeMode.entries
    val speeds = SosSpeed.entries
    val themeLabels = themeModes.map { stringResource(it.labelRes()) }
    val speedLabels = speeds.map { stringResource(it.labelRes()) }
    val sourceLabels = listOf(
        stringResource(R.string.stage_source_flash),
        stringResource(R.string.stage_source_screen),
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .staggeredEntrance(index = 0),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                ) { tint ->
                    BackGlyph(modifier = Modifier.size(22.dp), tint = tint)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "appearance_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_section_appearance),
                        modifier = Modifier.staggeredEntrance(index = 1),
                    )
                }
                item(key = "appearance") {
                    FlashlightCard(modifier = Modifier.staggeredEntrance(index = 2)) {
                        Text(
                            text = stringResource(R.string.settings_theme_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_theme_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText,
                        )
                        Spacer(Modifier.height(12.dp))
                        SegmentedControl(
                            options = themeLabels,
                            selectedIndex = themeModes.indexOf(state.settings.themeMode),
                            onSelect = { onThemeModeChange(themeModes[it]) },
                        )
                    }
                }

                item(key = "light_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_section_light),
                        modifier = Modifier.staggeredEntrance(index = 3),
                    )
                }
                item(key = "light") {
                    FlashlightCard(modifier = Modifier.staggeredEntrance(index = 4)) {
                        Text(
                            text = stringResource(R.string.settings_light_source_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_light_source_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText,
                        )
                        Spacer(Modifier.height(12.dp))
                        if (state.hasFlash && state.capabilities.supportsBrightness) {
                            SegmentedControl(
                                options = sourceLabels,
                                selectedIndex = if (state.settings.screenFillEnabled) 1 else 0,
                                onSelect = { onScreenFillEnabledChange(it == 1) },
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.settings_light_source_forced),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.settings_screen_color_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_screen_color_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText,
                        )
                        Spacer(Modifier.height(8.dp))
                        ScreenColorPresetRow(
                            selected = state.screenLightPreset,
                            onSelect = onScreenLightPresetChange,
                            contentColor = colors.onSurface,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item(key = "behavior_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_section_behavior),
                        modifier = Modifier.staggeredEntrance(index = 5),
                    )
                }
                item(key = "behavior") {
                    FlashlightCard(
                        modifier = Modifier.staggeredEntrance(index = 6),
                        contentPadding = 0.dp,
                    ) {
                        ToggleRow(
                            title = stringResource(R.string.settings_auto_off_title),
                            subtitle = stringResource(R.string.settings_auto_off_desc),
                            checked = state.settings.autoOffOnExit,
                            onCheckedChange = onAutoOffOnExitChange,
                        )
                        HorizontalDivider(color = palette.divider, thickness = 1.dp)
                        ToggleRow(
                            title = stringResource(R.string.settings_steady_notification_title),
                            subtitle = stringResource(R.string.settings_steady_notification_desc),
                            checked = state.settings.steadyNotification,
                            onCheckedChange = onSteadyNotificationChange,
                        )
                    }
                }

                item(key = "sos_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_section_sos),
                        modifier = Modifier.staggeredEntrance(index = 7),
                    )
                }
                item(key = "sos") {
                    FlashlightCard(modifier = Modifier.staggeredEntrance(index = 8)) {
                        Text(
                            text = stringResource(R.string.settings_sos_speed_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_sos_speed_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText,
                        )
                        Spacer(Modifier.height(12.dp))
                        SegmentedControl(
                            options = speedLabels,
                            selectedIndex = speeds.indexOf(state.settings.sosSpeed),
                            onSelect = { onSosSpeedChange(speeds[it]) },
                        )
                    }
                }

                item(key = "about_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_section_about),
                        modifier = Modifier.staggeredEntrance(index = 9),
                    )
                }
                item(key = "about") {
                    FlashlightCard(
                        modifier = Modifier.staggeredEntrance(index = 10),
                        contentPadding = 8.dp,
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                            InfoRow(
                                label = stringResource(R.string.settings_about_name),
                                value = stringResource(R.string.app_name),
                            )
                            HorizontalDivider(color = palette.divider, thickness = 1.dp)
                            InfoRow(
                                label = stringResource(R.string.settings_about_version),
                                value = BuildConfig.VERSION_NAME,
                            )
                            HorizontalDivider(color = palette.divider, thickness = 1.dp)
                            InfoRow(
                                label = stringResource(R.string.settings_about_source),
                                value = stringResource(R.string.settings_about_source_value),
                            )
                        }
                    }
                }

                item(key = "privacy_label") {
                    SectionLabel(
                        text = stringResource(R.string.settings_privacy_title),
                        modifier = Modifier.staggeredEntrance(index = 11),
                    )
                }
                item(key = "privacy") {
                    FlashlightCard(modifier = Modifier.staggeredEntrance(index = 12)) {
                        Text(
                            text = stringResource(R.string.settings_privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText,
                        )
                    }
                }
            }
        }
    }
}
