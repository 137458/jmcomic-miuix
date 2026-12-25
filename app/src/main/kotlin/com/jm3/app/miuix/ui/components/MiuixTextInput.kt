package com.jm3.app.miuix.ui.components

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

internal val MiuixCommentInputTransformation =
    InputTransformation.maxLengthTrim(COMMENT_REPLY_MAX_LENGTH)

internal val MiuixPasswordOutputTransformation = OutputTransformation {
    replace(0, length, "•".repeat(length))
}

@Composable
internal fun rememberSyncedMiuixTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
    saveable: Boolean = true,
): TextFieldState {
    val editor = if (saveable) {
        rememberTextFieldState(initialText = value)
    } else {
        remember { TextFieldState(initialText = value) }
    }
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(editor) {
        snapshotFlow { editor.text.toString() }.collect { latestOnValueChange(it) }
    }
    LaunchedEffect(editor, value) {
        if (editor.text.toString() != value) {
            editor.setTextAndPlaceCursorAtEnd(value)
        }
    }

    return editor
}
