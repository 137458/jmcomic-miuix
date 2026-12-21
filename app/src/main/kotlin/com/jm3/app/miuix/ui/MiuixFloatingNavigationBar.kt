// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.jm3.core.settings.BottomBarSize
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal data class MiuixFloatingNavItem(
    val label: String,
    val icon: ImageVector,
)

/**
 * HyperOS 悬浮底栏适配层：容器与导航项都使用 Miuix 官方组件。
 *
 * `FloatingNavigationBarItem` 只提供图标态，因此这里在官方浮动容器内复用
 * `NavigationBarItem`，保留现有的文字标签、角标和无障碍选中语义，不再维护自研
 * 的玻璃采样、拖拽预览和指示器动画。
 */
@Composable
internal fun MiuixFloatingNavigationBar(
    items: List<MiuixFloatingNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: BottomBarSize = BottomBarSize.STANDARD,
    color: Color = MiuixTheme.colorScheme.surfaceContainer,
    badge: ((Int) -> (@Composable () -> Unit)?)? = null,
) {
    val itemMinHeight = when (size) {
        BottomBarSize.STANDARD -> NavigationBarDefaults.ItemHeight
        BottomBarSize.GENEROUS -> 72.dp
    }

    FloatingNavigationBar(
        modifier = modifier,
        color = color,
        defaultWindowInsetsPadding = true,
    ) {
        // FloatingNavigationBar 的 content 槽不是 RowScope；用官方 Row + NavigationBarItem
        // 组合出带文字的导航项，避免退化成只有图标的浮动栏。
        Row(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
                NavigationBarItem(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    icon = item.icon,
                    label = item.label,
                    modifier = Modifier.heightIn(min = itemMinHeight),
                    colors = NavigationBarDefaults.navigationBarItemColors(),
                    badge = badge?.invoke(index),
                )
            }
        }
    }
}
