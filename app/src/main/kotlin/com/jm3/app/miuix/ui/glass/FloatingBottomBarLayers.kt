// SPDX-License-Identifier: Apache-2.0
// FloatingBottomBar 的三层渲染子组件，移植自 pixez-flutter-MIUIX。
//
// 1. BottomBarBaseLayer：未选中状态底层外壳，承载毛玻璃 / 实色 / 液态玻璃折射底衬与点击容器；
// 2. BottomBarActiveTabsLayer：激活状态隐藏层，供 tabsBackdrop 录制高亮状态；
// 3. BottomBarIndicatorLayer：双重背景采样透镜折射滑块，含 Blur / None 降级滑块分支。

package com.jm3.app.miuix.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.edgeStroke

/**
 * Layer 1：底层外壳。记录尺寸、按压缩放、拖拽面板位移、阴影；
 * 底衬本身交给 [glassSurface] 的角色表与降级矩阵，这里不再自写三态。
 */
@Composable
internal fun BottomBarBaseLayer(
    colors: FloatingBottomBarColors,
    pillShape: Shape,
    panelOffsetState: State<Float>,
    isDark: Boolean,
    isLiquidGlassMode: Boolean,
    tier: GlassTier,
    containerColor: Color,
    backdrop: Backdrop?,
    dampedDragAnimation: DampedDragAnimation,
    baseHighlight: State<EdgeStroke>,
    interactiveHighlight: InteractiveHighlight?,
    onSizeChanged: (IntSize) -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = LocalGlassBottomBarTokens.current
    CompositionLocalProvider(LocalFloatingBottomBarContentColor provides colors.contentColor) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .onSizeChanged(onSizeChanged)
                .graphicsLayer { translationX = panelOffsetState.value }
                .then(
                    if (tokens.floating) {
                        Modifier.dropShadow(
                            shape = pillShape,
                            shadow = Shadow(
                                radius = 10.dp,
                                color = Color.Black,
                                alpha = if (isDark) tokens.shadowAlphaDark else tokens.shadowAlphaLight,
                            ),
                        )
                    } else {
                        Modifier
                    },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .glassSurface(
                    backdrop = backdrop,
                    role = GlassRole.BottomBar,
                    tint = containerColor,
                    shape = pillShape,
                    // 档位由 FloatingBottomBar 在组合期判一次再传下来，这里不再重判。
                    tier = tier,
                    highlight = { baseHighlight.value },
                    layerBlock = {
                        val width = size.width.coerceAtLeast(1f)
                        val s = lerp(1f, 1f + 16.dp.toPx() / width, dampedDragAnimation.pressProgress)
                        scaleX = s
                        scaleY = s
                    },
                )
                .then(if (isLiquidGlassMode && interactiveHighlight != null) interactiveHighlight.modifier else Modifier)
                .height(tokens.height)
                .padding(tokens.innerPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Layer 2：激活状态隐藏层。仅液态玻璃模式下存在，以 alpha=0 隐藏渲染，
 * 供 tabsBackdrop 录制选中态内容；自身也采一次页面背景并铺胶囊材质，
 * 使 Layer 3 的 CombinedBackdrop 采到的是「材质 + 高亮文字」而不是裸页面。
 */
@Composable
internal fun BottomBarActiveTabsLayer(
    isLiquidGlassMode: Boolean,
    backdrop: Backdrop?,
    pillShape: Shape,
    containerColor: Color,
    panelOffsetState: State<Float>,
    dampedDragAnimation: DampedDragAnimation,
    colors: FloatingBottomBarColors,
    interactiveHighlight: InteractiveHighlight?,
    tabsBackdrop: LayerBackdrop,
    content: @Composable RowScope.() -> Unit,
) {
    if (backdrop != null && isLiquidGlassMode) {
        val tokens = LocalGlassBottomBarTokens.current
        CompositionLocalProvider(
            LocalFloatingBottomBarTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            },
            LocalFloatingBottomBarContentColor provides colors.activeContentColor,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffsetState.value }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { pillShape },
                        effects = {
                            vibrancy()
                            blur(4.dp.toPx(), 4.dp.toPx())
                            lens(
                                refractionHeight = 24.dp.toPx(),
                                refractionAmount = 24.dp.toPx(),
                            )
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(interactiveHighlight?.modifier ?: Modifier)
                    .height(tokens.height)
                    .padding(tokens.innerPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * Layer 3：指示器滑块。液态玻璃模式下使用双重背景采样透镜折射；
 * 否则降级为普通着色滑块 + 横向滚动内容。
 */
@Composable
internal fun BottomBarIndicatorLayer(
    tabWidthPx: Float,
    totalWidthPx: Float,
    density: Density,
    isLiquidGlassMode: Boolean,
    combinedBackdrop: Backdrop?,
    dampedDragAnimation: DampedDragAnimation,
    panelOffsetState: State<Float>,
    interactiveHighlight: InteractiveHighlight?,
    pillHighlight: State<EdgeStroke>,
    pillShape: Shape,
    colors: FloatingBottomBarColors,
    isDark: Boolean,
    isLtr: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    if (tabWidthPx > 0f) {
        val tokens = LocalGlassBottomBarTokens.current
        val tabWidthDp = with(density) { tabWidthPx.toDp() }
        if (isLiquidGlassMode && combinedBackdrop != null) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        val progressOffset = dampedDragAnimation.value * tabWidthPx
                        translationX = if (isLtr) progressOffset + panelOffsetState.value else -progressOffset + panelOffsetState.value
                    }
                    .then(interactiveHighlight?.gestureModifier ?: Modifier)
                    .then(dampedDragAnimation.modifier)
                    .drawBackdrop(
                        backdrop = combinedBackdrop,
                        shape = { pillShape },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            lens(
                                refractionHeight = 10.dp.toPx() * progress,
                                refractionAmount = 14.dp.toPx() * progress,
                                depthEffect = true,
                                chromaticAberration = 0.5f,
                            )
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val progress = dampedDragAnimation.pressProgress
                            drawRect(
                                color = if (!isDark) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f),
                                alpha = 1f - progress,
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        },
                    )
                    .edgeStroke(
                        shape = pillShape,
                        stroke = { pillHighlight.value },
                        alpha = { dampedDragAnimation.pressProgress },
                    )
                    .innerShadow(shape = pillShape) {
                        InnerShadow(
                            radius = 8.dp * dampedDragAnimation.pressProgress,
                            color = Color.Black.copy(alpha = 0.15f),
                            alpha = dampedDragAnimation.pressProgress,
                        )
                    }
                    .height(tokens.indicatorHeight)
                    .width(tabWidthDp),
            )
        } else {
            // Blur / None 降级模式滑块
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .graphicsLayer {
                        val progressOffset = dampedDragAnimation.value * tabWidthPx
                        translationX = if (isLtr) progressOffset + panelOffsetState.value else -progressOffset + panelOffsetState.value
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                    }
                    .then(dampedDragAnimation.modifier)
                    .clip(pillShape)
                    .background(colors.indicatorColor.copy(alpha = 0.15f), pillShape)
                    .height(tokens.indicatorHeight)
                    .width(tabWidthDp),
                contentAlignment = Alignment.CenterStart,
            ) {
                CompositionLocalProvider(LocalFloatingBottomBarContentColor provides colors.activeContentColor) {
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .wrapContentWidth(align = Alignment.Start, unbounded = true)
                            .requiredWidth(with(density) { (totalWidthPx - 8.dp.toPx()).toDp() })
                            .height(tokens.indicatorHeight)
                            .graphicsLayer {
                                val progressOffset = dampedDragAnimation.value * tabWidthPx
                                translationX = if (isLtr) -progressOffset else progressOffset
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                }
            }
        }
    }
}
