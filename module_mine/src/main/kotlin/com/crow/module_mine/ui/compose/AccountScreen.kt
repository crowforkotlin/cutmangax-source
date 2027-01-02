package com.crow.module_mine.ui.compose

import android.widget.ImageView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.ui.compose.SettingsIdentityCard
import com.crow.mangax.ui.compose.SettingsInfoColumn
import com.crow.mangax.ui.compose.SettingsInfoGroup
import com.crow.module_mine.R
import com.crow.mangax.R as mangaR

private val AvatarSize = 84.dp
private val EditBadgeSize = 24.dp

internal data class AccountUiState(
    val icon: String?,
    val username: String,
    val nickname: String?,
    val gender: String?,
    val createdDate: String?,
    val isRefreshing: Boolean,
)

@Composable
internal fun GuestAccountScreen(onLogin: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SettingsInfoColumn {
            SettingsIdentityCard(
                title = stringResource(R.string.mine_guest_title),
                caption = stringResource(R.string.mine_guest_summary),
                image = {
                    Icon(
                        Icons.Filled.PersonOutline,
                        contentDescription = null,
                        modifier =
                            Modifier
                                .size(AvatarSize)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                action = {
                    Button(onClick = onLogin) {
                        Text(stringResource(R.string.mine_login))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountScreen(
    state: AccountUiState,
    scrollState: ScrollState,
    onRefresh: () -> Unit,
    onAvatarClick: () -> Unit,
    onExit: () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
            SettingsInfoColumn {
                SettingsIdentityCard(
                    title = state.nickname ?: state.username,
                    caption =
                        if (state.nickname == null) {
                            stringResource(R.string.mine_info)
                        } else {
                            stringResource(R.string.mine_username, state.username)
                        },
                    image = { Avatar(state.icon, onAvatarClick) },
                )
                SettingsInfoGroup(
                    first = { AccountField(Icons.Filled.Person, stringResource(R.string.mine_gender_label), state.gender) },
                    second = { AccountField(Icons.Filled.DateRange, stringResource(R.string.mine_created_label), state.createdDate) },
                )
                OutlinedButton(
                    onClick = onExit,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(painterResource(R.drawable.mine_ic_exit_24dp), contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.mine_exit), modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun AccountField(
    icon: ImageVector,
    label: String,
    value: String?,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 24.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(value ?: stringResource(R.string.mine_unknown_value), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
        }
    }
}

@Composable
private fun Avatar(
    icon: String?,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.mine_view_avatar)
    val colors = MaterialTheme.colorScheme
    // 四周各留 10 dp，角标与圆形头像之间仍有空隙，整个区域共用一个点击目标。
    Box(
        Modifier
            .size(AvatarSize + 20.dp)
            .clip(RoundedCornerShape(EditBadgeSize / 2))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        key(icon) {
            AndroidView(
                factory = { context ->
                    ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageResource(mangaR.drawable.base_icon_app)
                        if (icon != null) loadIcon(icon, AvatarSize.value) { setImageDrawable(it) }
                    }
                },
                modifier = Modifier.size(AvatarSize).clip(CircleShape),
            )
        }
        Icon(
            Icons.Filled.Edit,
            contentDescription = null,
            tint = colors.onPrimary,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(EditBadgeSize)
                    .background(colors.primary, CircleShape)
                    .padding(5.dp),
        )
    }
}
