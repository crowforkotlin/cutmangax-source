package com.crow.module_mine.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_mine.R
import com.crow.mangax.R as mangaR

/**
 * 注册页的显示内容。
 *
 * 输入值放在这里而不是 Compose 内部：注册失败后要保留用户已输入的内容，
 * 注册成功自动登录时也还要用账号密码再发一次登录请求。
 */
data class RegisterUiState(
    val username: String = "",
    val password: String = "",
    val repeatPassword: String = "",
    val isLoading: Boolean = false,
)

/**
 * 注册页（Compose 版）。
 *
 * 对应原来的 `mine_fragment_reg.xml`：提示、账号、密码、重复密码、注册按钮、底部说明。
 * 校验规则仍由 ViewModel 提供（长度 ≥ 6 且不含空格），这里只负责把结果画出来。
 *
 * 注册按钮下方多了一个「登录」按钮：旧实现只能从抽屉分别进登录 / 注册，
 * Route 化后需要一个就地跳转的去处，由 Route 的 onLogin 上抛。
 * 默认空实现，旧的 Fragment 宿主不受影响。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    state: RegisterUiState,
    onBack: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRepeatPasswordChange: (String) -> Unit,
    onRegister: () -> Unit,
    onLogin: () -> Unit = {},
) {
    var passwordVisible by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.mine_reg),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                androidx.compose.ui.res
                                    .stringResource(com.crow.base.R.string.base_action_back),
                        )
                    }
                },
                colors = MangaXThemeDefaults.topAppBarColors(),
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 30.dp),
        ) {
            if (state.isLoading) {
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(mangaR.drawable.base_ic_tips),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.mine_reg_tips),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = state.username,
                onValueChange = { if (it.length <= 36) onUsernameChange(it) },
                label = { Text(stringResource(R.string.mine_account)) },
                leadingIcon = {
                    Icon(painterResource(mangaR.drawable.mangax_ic_user_24dp), contentDescription = null)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.password,
                onValueChange = { if (it.length <= 36) onPasswordChange(it) },
                label = { Text(stringResource(R.string.mine_pwd)) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.mine_ic_pwd_24dp), contentDescription = null)
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription =
                                if (passwordVisible) {
                                    androidx.compose.ui.res.stringResource(
                                        com.crow.base.R.string.base_action_hide_password,
                                    )
                                } else {
                                    androidx.compose.ui.res
                                        .stringResource(com.crow.base.R.string.base_action_show_password)
                                },
                        )
                    }
                },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.repeatPassword,
                onValueChange = { if (it.length <= 36) onRepeatPasswordChange(it) },
                label = { Text(stringResource(R.string.mine_re_pwd)) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.mine_ic_pwd_24dp), contentDescription = null)
                },
                singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRegister,
                enabled = !state.isLoading,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.mine_reg),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            // 去登录：已有账号时就地切页，不必退出再从抽屉进来
            TextButton(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.mine_login),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.mine_blank_white_tips),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
