package com.jm3.app.miuix.ui.coui.component

import androidx.compose.ui.graphics.Color
import com.itos.coui.dialog.CouiDialogActionStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CouiActionComponentsTest {

    @Test
    fun `couiDestructiveSecondaryAction 在亮暗与有无材质四组合下保持次级表面与破坏性文字色`() {
        val destructive = Color(0xFFD32F2F)
        val lightSolid = couiDestructiveSecondaryAction("忽略", destructive, dark = false, hasMaterial = false) {}
        val lightMaterial = couiDestructiveSecondaryAction("忽略", destructive, dark = false, hasMaterial = true, enabled = false) {}
        val darkSolid = couiDestructiveSecondaryAction("忽略", destructive, dark = true, hasMaterial = false) {}
        val darkMaterial = couiDestructiveSecondaryAction("忽略", destructive, dark = true, hasMaterial = true, enabled = false) {}

        listOf(lightSolid, lightMaterial, darkSolid, darkMaterial).forEach { action ->
            assertEquals("忽略", action.text)
            assertEquals(CouiDialogActionStyle.Secondary, action.style)
            val colors = assertNotNull(action.colors)
            assertEquals(destructive, colors.content)
            assertEquals(destructive.copy(alpha = 0.38f), colors.disabledContent)
        }
        assertTrue(lightSolid.enabled)
        assertTrue(!lightMaterial.enabled)
        assertTrue(darkSolid.enabled)
        assertTrue(!darkMaterial.enabled)

        // 四种组合拥有各自明确的表面色，实色表面不透明，材质表面半透明
        val surfaces = listOf(
            assertNotNull(lightSolid.colors).surface,
            assertNotNull(lightMaterial.colors).surface,
            assertNotNull(darkSolid.colors).surface,
            assertNotNull(darkMaterial.colors).surface,
        )
        assertEquals(4, surfaces.toSet().size)
        assertEquals(1f, assertNotNull(lightSolid.colors).surface.alpha)
        assertEquals(1f, assertNotNull(darkSolid.colors).surface.alpha)
        assertTrue(assertNotNull(lightMaterial.colors).surface.alpha < 1f)
        assertTrue(assertNotNull(darkMaterial.colors).surface.alpha < 1f)

        // 亮/暗禁用表面区分且均使用半透明遮罩
        val lightDisabled = assertNotNull(lightSolid.colors).disabledSurface
        val darkDisabled = assertNotNull(darkSolid.colors).disabledSurface
        assertEquals(lightDisabled, assertNotNull(lightMaterial.colors).disabledSurface)
        assertEquals(darkDisabled, assertNotNull(darkMaterial.colors).disabledSurface)
        assertTrue(lightDisabled != darkDisabled)
        assertTrue(lightDisabled.alpha < 1f && darkDisabled.alpha < 1f)
    }
}
