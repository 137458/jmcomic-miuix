// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jm3.app.miuix.ui.components.edgeFadeMask
import com.jm3.app.miuix.ui.components.pressScale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏下方的筛选胶囊条：每个选项是一枚独立采样的液态玻璃胶囊，可横向滑动。
 *
 * 为什么每枚胶囊各自采样而不是整条套一层玻璃：选项宽度随文案变化、条内留白大于胶囊之间的
 * 8dp 间隙，整层玻璃会在间隙里露出实色底衬，看起来像一条灰带；逐枚采样则每枚只覆盖自身，
 * 间隙透出的是正文本身。胶囊底衬与降级见 [glassCapsuleSurface]，同一屏内的文字动作胶囊
 * （[GlassActionChip]）共用同一份实现。
 *
 * 采样源来自 GlassScaffold 的内容层，因此胶囊必须放在顶栏（或其 `bottomContent` 槽）里，
 * 与列表同处一棵子树时 drawBackdrop 会把胶囊自身也录进去，出现重影。
 *
 * @param tabs 选项文案
 * @param selectedTabIndex 当前选中项
 * @param onTabSelected 切换选中项回调（触觉反馈由调用方负责，与既有页签调用点一致）
 * @param modifier 调用方定位；横向留白交给 [contentPadding]，这样滑动时胶囊能贴到内容区边缘
 * @param contentPadding 胶囊条的内容内边距
 */
/** 胶囊条右缘的渐隐宽度。 */
private val ChipRowEndFadeWidth = 24.dp

/**
 * 胶囊条右缘渐隐：胶囊条横向滚动时会在右边界切出半枚胶囊，直接硬切像坏图；
 * 用 24dp 的 alpha 渐隐替代硬边，滚动中的半枚胶囊因此读作「右边还有内容」。
 * 遮罩底座与更新弹窗的竖向羽化共用 [edgeFadeMask]。
 */
internal fun Modifier.chipRowEndFade(): Modifier = edgeFadeMask {
    val fade = ChipRowEndFadeWidth.toPx().coerceAtMost(size.width)
    Brush.horizontalGradient(
        0f to Color.Black,
        (size.width - fade) / size.width to Color.Black,
        1f to Color.Transparent,
    )
}

@Composable
fun GlassChipRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
    isTabEnabled: (Int) -> Boolean = { true },
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(tabs.size, key = { index -> "$index:${tabs[index]}" }) { index ->
            val enabled = isTabEnabled(index)
            GlassChip(
                text = tabs[index],
                selected = index == selectedTabIndex,
                enabled = enabled,
                onClick = { if (index != selectedTabIndex) onTabSelected(index) },
            )
        }
    }
}

@Composable
private fun GlassChip(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colorScheme = MiuixTheme.colorScheme
    val baseColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface
    val textColor = if (enabled) baseColor else baseColor.copy(alpha = 0.38f)
    val tintAlpha = when {
        selected && enabled -> 0.92f
        selected -> 0.55f
        enabled -> 0.55f
        else -> 0.30f
    }

    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = textColor,
        maxLines = 1,
        modifier = Modifier
            .then(if (enabled) Modifier.pressScale(hapticFeedback = false) else Modifier)
            .glassCapsuleSurface(
                tint = if (selected) colorScheme.primary else colorScheme.surfaceContainer,
                tintAlpha = tintAlpha,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}
