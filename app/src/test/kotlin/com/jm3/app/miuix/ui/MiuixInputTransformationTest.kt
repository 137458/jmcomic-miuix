package com.jm3.app.miuix.ui

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class MiuixInputTransformationTest {

    @Test
    fun `max length transformation clips inserted text and preserves the untouched suffix`() {
        val state = TextFieldState("abc")
        val limit = InputTransformation.maxLengthTrim(5)

        state.edit {
            replace(1, 1, "123456")
            selection = TextRange(7)
            with(limit) { transformInput() }
        }

        assertEquals("a12bc", state.text.toString())
        assertEquals(TextRange(3), state.selection)
    }

    @Test
    fun `max length transformation accepts text at the limit`() {
        val state = TextFieldState("12345")
        val limit = InputTransformation.maxLengthTrim(5)

        state.edit {
            with(limit) { transformInput() }
        }

        assertEquals("12345", state.text.toString())
    }
}
