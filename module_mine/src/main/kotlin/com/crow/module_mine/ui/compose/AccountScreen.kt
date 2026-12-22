package com.crow.module_mine.ui.compose

import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_mine.R

/**
 * 账户页的显示内容。
 *
 * 账号信息来自两个地方：本地账户实体（全局 StateFlow）与「获取账号信息」接口，
 * 后者会覆盖昵称 / 性别等可能被别的设备改过的字段。
 */
data class AccountUiState(
    val icon: String? = null,
    val username: String = "",
    val nickname: String = "",
    val gender: String = "",
    val createdDate: String = "",
    val isRefreshing: Boolean = false,
)

/**
 * 个人信息页（Compose 版）。
 *
 * 对应原来的 `mine_fragment_info.xml`：头像、四行账号信息、底部提示、右下退出按钮。
 * 颜色全部取 [MaterialTheme]，换主题色不需要 recreate。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    state: AccountUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAvatarClick: () -> Unit,
    onExit: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.mine_info),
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
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.mine_exit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(4.dp))
                FloatingActionButton(
                    onClick = onExit,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 1.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mine_ic_exit_24dp),
                        contentDescription = stringResource(R.string.mine_exit),
                    )
                }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
            ) {
                Avatar(
                    icon = state.icon,
                    onClick = onAvatarClick,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Spacer(Modifier.height(20.dp))

                AccountRow(stringResource(R.string.mine_username, state.username))
                RowDivider()
                AccountRow(stringResource(R.string.mine_nickname, state.nickname))
                RowDivider()
                AccountRow(stringResource(R.string.mine_gender, state.gender))
                RowDivider()
                AccountRow(stringResource(R.string.mine_datetime_created, state.createdDate))
                RowDivider()

                Text(
                    text = stringResource(R.string.mine_info_blank_tips),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp, bottom = 96.dp),
                )
            }
        }
    }
}

@Composable
private fun AccountRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * 圆形头像。
 *
 * 直接复用 [loadIcon]：它会处理"接口既可能给相对路径、也可能给完整 URL"的差异，
 * 还会做圆形裁剪与尺寸缩放。自己拼 URL 很容易把完整地址再拼一次域名。
 */
@Composable
private fun Avatar(
    icon: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        },
        update = { imageView ->
            loadIcon(icon, 108f) { drawable -> imageView.setImageDrawable(drawable) }
        },
        modifier =
            modifier
                .size(108.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
    )
}
