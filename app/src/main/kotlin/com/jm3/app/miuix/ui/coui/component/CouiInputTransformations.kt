// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui.coui.component

import androidx.compose.foundation.text.input.InputTransformation
import com.jm3.app.miuix.ui.components.COMMENT_REPLY_MAX_LENGTH

/** COUI 输入统一在编辑缓冲区内截断，粘贴超长内容也不会短暂越界。 */
internal fun couiInputAllowedLength(currentLength: Int, maxLength: Int): Int =
    currentLength.coerceAtMost(maxLength.coerceAtLeast(0))

internal fun couiInputLengthLimit(maxLength: Int): InputTransformation = InputTransformation {
    val limit = couiInputAllowedLength(length, maxLength)
    if (length > limit) {
        replace(limit, length, "")
    }
}

internal val CouiCommentLimitTransformation = couiInputLengthLimit(COMMENT_REPLY_MAX_LENGTH)
