// SPDX-License-Identifier: Apache-2.0

package com.jm3.app.miuix.ui.coui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.itos.coui.button.Button
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Footer
import com.itos.coui.layout.Group
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme as CouiKitTheme
import com.jm3.app.miuix.ui.coui.component.CouiScreenScaffold
import com.jm3.app.miuix.ui.coui.theme.CouiTheme
import com.jm3.app.miuix.ui.login.LOGIN_BUSY_LABEL
import com.jm3.app.miuix.ui.login.LOGIN_SUBMIT_LABEL
import com.jm3.app.miuix.ui.login.rememberLoginScaffoldState
import com.jm3.app.miuix.ui.readableWidth
import com.jm3.core.session.AccountManager

/**
 * COUI 登录页：沿用 [AccountManager.login] 会话入口与错误回传约定，
 * 使用分组输入框 + 主色胶囊动作键呈现 ColorOS 风格表单。
 */
@Composable
internal fun CouiLoginScreen(
    account: AccountManager,
    onBack: () -> Unit,
) {
    val login = rememberLoginScaffoldState(account, onBack)

    CouiTheme {
        val errorColor = CouiDialogDefaults.themeColors(CouiKitTheme.isDark).destructive
        val overscroll = rememberCouiOverscrollEffect()

        CouiScreenScaffold(
            title = "登录",
            onBack = onBack,
        ) { contentPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .readableWidth()
                    .consumeWindowInsets(contentPadding),
                contentPadding = contentPadding,
                overscrollEffect = overscroll,
            ) {
                item(key = "coui-login-form") {
                    Group(
                        title = "账号信息",
                        modifier = Modifier.padding(top = CouiPageDefaults.groupSpacing),
                    ) {
                        TextField(
                            value = login.username,
                            onValueChange = {
                                login.username = it
                                login.clearError()
                            },
                            title = "用户名",
                            placeholder = "请输入用户名",
                            enabled = !login.busy,
                            maxLines = 1,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "用户名" },
                        )
                        Divider()
                        TextField(
                            value = login.password,
                            onValueChange = {
                                login.password = it
                                login.clearError()
                            },
                            title = "密码",
                            placeholder = "请输入密码",
                            enabled = !login.busy,
                            maxLines = 1,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { login.submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "密码" },
                        )
                    }
                }

                login.error?.let { message ->
                    item(key = "coui-login-error") {
                        Footer(
                            text = message,
                            color = errorColor,
                        )
                    }
                }

                item(key = "coui-login-submit") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = CouiPageDefaults.horizontalMargin,
                                vertical = CouiPageDefaults.groupSpacing,
                            ),
                    ) {
                        Button(
                            text = if (login.busy) LOGIN_BUSY_LABEL else LOGIN_SUBMIT_LABEL,
                            enabled = !login.busy,
                            style = CouiButtonStyle.Primary,
                            onClick = { login.submit() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
