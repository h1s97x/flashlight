package com.zenkit.flashlight.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenkit.flashlight.ui.theme.FlashlightCardShape
import com.zenkit.flashlight.ui.theme.FlashlightDesign
import com.zenkit.flashlight.ui.theme.FlashlightMotion
import com.zenkit.flashlight.ui.theme.FlashlightSmallShape

/** 白色 / 深色大圆角卡片，统一圆角、描边、内边距与轻阴影；可覆写容器色与描边用于高亮态。 */
@Composable
fun FlashlightCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    containerColor: Color = FlashlightDesign.palette.card,
    borderColor: Color = FlashlightDesign.palette.cardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = FlashlightDesign.palette
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = FlashlightCardShape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (palette.isDark) 0.dp else 1.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = FlashlightDesign.palette.mutedText,
        modifier = modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
    )
}

/** 圆底图标按钮（顶部设置、设置页返回），48dp 触控目标 + 按压回弹 + 点击触感。 */
@Composable
fun CircleIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    icon: @Composable (Color) -> Unit,
) {
    val palette = FlashlightDesign.palette
    val haptics = rememberFlashlightHaptics()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, CircleShape)
            .clickableWithBounce(
                interactionSource = interaction,
                pressedScale = 0.9f,
                haptic = haptics,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        icon(MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * 分段选择器：浅色内槽 + 主色选中块，选中块用弹簧动画平滑滑动到目标分段。
 * 整体高度 48dp，每个分段都是独立可点的 Tab，并带选中语义。
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFlashlightHaptics()
    val count = options.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, count - 1)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(FlashlightSmallShape)
            .background(palette.innerTile),
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * safeIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            label = "segmentIndicator",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                // 选中块保留 4dp 内缩视觉，外层分段仍占满 48dp 触控高度。
                .padding(4.dp)
                .clip(FlashlightSmallShape)
                .background(colors.primary),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val selected = index == safeIndex
                val contentColor by animateColorAsState(
                    targetValue = if (selected) colors.onPrimary else palette.mutedText,
                    animationSpec = FlashlightMotion.fastTween(),
                    label = "segmentContent",
                )
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(FlashlightSmallShape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (!selected) {
                                haptics.tick()
                                onSelect(index)
                            }
                        }
                        .semantics { this.selected = selected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 设置项开关行：整行可点并可切换，带按压回弹与触感；右侧 Switch 仅作视觉呈现。 */
@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFlashlightHaptics()
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressBounce(interaction, pressedScale = 0.985f)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Switch,
                onValueChange = { value ->
                    haptics.tick()
                    onCheckedChange(value)
                },
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedText,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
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

/** 设置 / 关于页的键值信息行。 */
@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(84.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.mutedText,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 闪光灯暂不可用时的暖色提示条。 */
@Composable
fun NoticeCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FlashlightSmallShape)
            .background(palette.warningContainer)
            .border(1.dp, palette.warningContent.copy(alpha = 0.16f), FlashlightSmallShape)
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        WarningGlyph(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp),
            tint = palette.warningContent,
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.warningContent,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.warningContent.copy(alpha = 0.85f),
            )
        }
    }
}

/** 无闪光灯设备的空态卡片：居中图标 + 标题 + 说明，替代冷冰冰的纯文字提示。 */
@Composable
fun FlashEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val palette = FlashlightDesign.palette
    val colors = MaterialTheme.colorScheme
    FlashlightCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(palette.innerTile),
                contentAlignment = Alignment.Center,
            ) {
                FlashlightGlyph(
                    modifier = Modifier.size(32.dp),
                    tint = palette.mutedText,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = palette.mutedText,
                textAlign = TextAlign.Center,
            )
        }
    }
}
