// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui.coui.component

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.theme.CouiTheme as CouiKitTheme

/**
 * 弹窗材质的可用性判定。
 *
 * 库侧对材质的契约是两项硬前提：系统 Android 13 及以上，且宿主窗口已提供不含弹窗自身的采样源。
 * 任一缺失都会在组合期直接抛异常，因此这里先判再用，缺源时退回不透明弹窗。
 */
internal object CouiDialogPolicy {

    fun shouldUseMaterial(sdkInt: Int, hasBackdrop: Boolean): Boolean = sdkInt >= 33 && hasBackdrop
}

/** 当前窗口是否满足材质前提；满足时返回材质，否则返回 null 让库走不透明弹窗。 */
@Composable
internal fun couiDialogMaterial(): CouiDialogMaterial? =
    if (CouiDialogPolicy.shouldUseMaterial(sdkInt = Build.VERSION.SDK_INT, hasBackdrop = rememberCouiWindowBackdrop() != null)) {
        CouiDialogDefaults.material(CouiKitTheme.isDark)
    } else {
        null
    }

/** 玻璃弹窗内输入区/列表行使用的半透明表面底色，直接承接弹窗玻璃而不叠不透明卡片。 */
@Composable
internal fun couiDialogSurfaceColor(elevated: Boolean = false): Color {
    val dark = CouiKitTheme.isDark
    val scheme = CouiKitTheme.colorScheme
    val alpha = when {
        elevated && dark -> 0.13f
        elevated -> 0.08f
        dark -> 0.09f
        else -> 0.055f
    }
    return scheme.onSurface.copy(alpha = alpha)
}

/** 玻璃弹窗内部控件的细腻轮廓边线，保证浅/深色下输入区与标签边界清晰。 */
@Composable
internal fun couiDialogSurfaceBorder(): BorderStroke {
    val dark = CouiKitTheme.isDark
    val scheme = CouiKitTheme.colorScheme
    return BorderStroke(
        width = 0.5.dp,
        color = scheme.onSurface.copy(alpha = if (dark) 0.14f else 0.08f),
    )
}
