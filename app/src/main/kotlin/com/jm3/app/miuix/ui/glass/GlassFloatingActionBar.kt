// SPDX-License-Identifier: Apache-2.0
// 液态玻璃操作胶囊：一枚胶囊内并排若干图标按钮，用于首页右下角的快捷动作。
//
// 三态降级交给 glassSurface 的 FloatingActionBar 角色：LiquidGlass 走 backdrop 折射 + 透镜，
// Blur 只采样模糊，实色退回不透明底衬加细边框；没有采样源时不会出现无法阅读的透明浮层。

package com.jm3.app.miuix.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 胶囊内的一枚图标动作。
 *
 * @param rotationDegrees 图标顺时针旋转角度；用于把库里已有的方向图标（如 Back）转到需要的朝向。
 */
data class GlassFabItem(
    val icon: VariableSymbol,
    val contentDescription: String,
    val onClick: () -> Unit,
    val rotationDegrees: Float = 0f,
)

/** 胶囊高度：比贴底栏的 56dp 矮一档，右下角不抢底栏的视觉重心。 */
private val GlassFabCapsuleHeight = 52.dp

/** 上下内边距：52dp 高度减去它是 44dp 点击区。 */
private val GlassFabVerticalPadding = 4.dp

/** 左右内边距与按钮间距。 */
private val GlassFabHorizontalPadding = 4.dp
private val GlassFabItemGap = 4.dp

/** 图标尺寸：比底栏图标小一档，保持层级。 */
private val GlassFabIconSize = 20.dp

/** 无障碍最小点击区下限。 */
private const val GLASS_FAB_MIN_ITEM_SIZE_DP = 44f

/** 单枚按钮的边长：铺满胶囊高度减去上下内边距，但不低于无障碍下限。 */
internal fun glassFabItemSizeDp(
    capsuleHeightDp: Float,
    verticalPaddingDp: Float,
): Float = (capsuleHeightDp - 2f * verticalPaddingDp).coerceAtLeast(GLASS_FAB_MIN_ITEM_SIZE_DP)

/** 胶囊宽度：左右内边距 + 各按钮边长 + 按钮间距；没有动作时宽度为 0（不渲染）。 */
internal fun glassFabCapsuleWidthDp(
    itemCount: Int,
    itemSizeDp: Float,
    gapDp: Float,
    horizontalPaddingDp: Float,
): Float {
    if (itemCount <= 0) return 0f
    return 2f * horizontalPaddingDp + itemCount * itemSizeDp + (itemCount - 1) * gapDp
}

/**
 * 右下角液态玻璃操作胶囊。
 *
 * 采样源来自 [LocalGlassBackdrop]（由 GlassScaffold 提供）：FAB 槽与内容层不是同一棵子树，
 * 只有拿到同一份 backdrop 才能对内容做模糊与折射。脱离 GlassScaffold 时降级为实色。
 *
 * @param items 动作列表；为空时不渲染任何内容，FAB 槽保持空位。
 * @param modifier 调用方定位用（Scaffold 不会给 FAB 加内边距）。
 */
@Composable
fun GlassFloatingActionBar(
    items: List<GlassFabItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    val backdrop = LocalGlassBackdrop.current
    val colorScheme = MiuixTheme.colorScheme
    // 与底栏同款容器色；不透明度由 FloatingActionBar 角色表决定（液态 40%、模糊 65%、实色不透明）。
    val containerColor = colorScheme.surfaceContainer
    val isDark = colorScheme.surface.luminance() < 0.5f
    val itemSize = glassFabItemSizeDp(
        capsuleHeightDp = GlassFabCapsuleHeight.value,
        verticalPaddingDp = GlassFabVerticalPadding.value,
    ).dp
    val capsuleWidth = glassFabCapsuleWidthDp(
        itemCount = items.size,
        itemSizeDp = itemSize.value,
        gapDp = GlassFabItemGap.value,
        horizontalPaddingDp = GlassFabHorizontalPadding.value,
    ).dp

    val surfaceModifier = Modifier.glassSurface(
        backdrop = backdrop,
        role = GlassRole.FloatingActionBar,
        tint = containerColor,
        shape = CircleShape,
        borderColor = colorScheme.onSurface.copy(alpha = 0.08f),
    )

    Row(
        modifier = modifier
            .width(capsuleWidth)
            .height(GlassFabCapsuleHeight)
            .dropShadow(
                shape = CircleShape,
                shadow = Shadow(
                    radius = 10.dp,
                    color = Color.Black,
                    alpha = if (isDark) 0.2f else 0.1f,
                ),
            )
            .then(surfaceModifier)
            .padding(horizontal = GlassFabHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(GlassFabItemGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            IconButton(
                onClick = item.onClick,
                modifier = Modifier.size(itemSize),
            ) {
                Icon(
                    painter = rememberSymbolPainter(item.icon),
                    contentDescription = item.contentDescription,
                    modifier = Modifier.size(GlassFabIconSize).rotate(item.rotationDegrees),
                    tint = colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
