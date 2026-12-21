package com.jm3.app.miuix.ui.coui.component

import kotlin.test.Test
import kotlin.test.assertEquals

class CouiInputTransformationsTest {

    @Test
    fun `length limit keeps normal text and clips pasted text`() {
        assertEquals(8, couiInputAllowedLength(currentLength = 8, maxLength = 20))
        assertEquals(20, couiInputAllowedLength(currentLength = 32, maxLength = 20))
    }

    @Test
    fun `negative limit rejects all input`() {
        assertEquals(0, couiInputAllowedLength(currentLength = 4, maxLength = -1))
    }
}
