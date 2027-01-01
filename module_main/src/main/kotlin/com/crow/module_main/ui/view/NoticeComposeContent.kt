package com.crow.module_main.ui.view

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.R
import com.crow.module_main.model.config.Notice
import kotlinx.coroutines.delay

private const val NOTICE_COMPACT_HEIGHT_DP = 480
private const val NOTICE_COMPACT_WIDTH_DP = 360
private const val NOTICE_COMPACT_FONT_SCALE = 1.3f

@Stable
internal class NoticeUiController {
    var state: NoticeUiState by mutableStateOf(NoticeUiState.Loading(closeAllowed = true))
        private set

    private var dismissAction: () -> Unit = {}
    private var retryAction: () -> Unit = {}
    private var retryAttempt = 0
    private var dismissed = false

    fun configure(
        onDismiss: () -> Unit,
        onRetry: () -> Unit,
    ) {
        dismissAction = onDismiss
        retryAction = onRetry
    }

    fun showLoading(closeAllowed: Boolean) {
        state = NoticeUiState.Loading(closeAllowed = closeAllowed)
    }

    fun showContent(
        notice: Notice,
        skipForce: Boolean,
        cached: Boolean = false,
    ) {
        state = state.afterContentLoaded(notice = notice, skipForce = skipForce, cached = cached)
    }

    fun showFailure() {
        state = state.afterLoadFailed()
    }

    fun dismiss() {
        // 点击关闭只回调一次，避免快速重复点击重复处理已读或关闭逻辑。
        if (dismissed) return
        dismissed = true
        dismissAction()
    }

    fun clickRetry() {
        if (state !is NoticeUiState.Failure) return
        val attemptBefore = retryAttempt
        retryAction()
        if (retryAttempt == attemptBefore) {
            // 兼容外部未同步调用 initRetryView 的情况，点击后立即进入加载态，避免重复请求。
            state = state.afterRetryRequested() ?: state
        }
    }

    fun initRetry(endAction: () -> Unit) {
        val nextState = state.afterRetryRequested() ?: return
        retryAttempt++
        state = nextState
        endAction()
    }
}

@Composable
internal fun NoticeComposeContent(controller: NoticeUiController) {
    MangaXTheme {
        val state = controller.state
        val dismissIfCurrent: () -> Unit = {
            if (controller.state === state) controller.dismiss()
        }
        val retryIfCurrent: () -> Unit = {
            if (controller.state === state) controller.clickRetry()
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            when (state) {
                is NoticeUiState.Loading -> {
                    NoticePanelScaffold(
                        closeVisible = state.closeAllowed,
                        onClose = dismissIfCurrent,
                    ) {
                        NoticeLoadingBody()
                    }
                }
                is NoticeUiState.Failure -> {
                    NoticePanelScaffold(
                        closeVisible = state.closeAllowed,
                        onClose = dismissIfCurrent,
                    ) {
                        NoticeFailureBody(onRetry = retryIfCurrent)
                    }
                }
                is NoticeUiState.Content -> {
                    key(state.notice.version) {
                        NoticeContentPanel(
                            notice = state.notice,
                            skipForce = state.skipForce,
                            cached = state.cached,
                            onDismiss = dismissIfCurrent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticePanelScaffold(
    closeVisible: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val panelMaxHeight = (configuration.screenHeightDp * 2 / 3).dp
    val scrollState = remember { ScrollState(0) }
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // 按实际约束宽度判定窄宽，避免读取 API 24 才提供的区域设置列表，也不依赖屏幕宽度。
        // 短屏、大字号或窄宽下标题换行会挤占正文高度，此时标题、内容和按钮共用一个滚动区。
        val compactLayout =
            configuration.screenHeightDp <= NOTICE_COMPACT_HEIGHT_DP ||
                maxHeight <= NOTICE_COMPACT_HEIGHT_DP.dp ||
                configuration.fontScale >= NOTICE_COMPACT_FONT_SCALE ||
                maxWidth <= NOTICE_COMPACT_WIDTH_DP.dp
        val heightLimit = minOf(panelMaxHeight, maxHeight)
        Column(
            modifier =
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = heightLimit),
        ) {
            if (compactLayout) {
                NoticeScrollArea(scrollState = scrollState) {
                    NoticeHeader(closeVisible = closeVisible, onClose = onClose)
                    NoticePanelDivider()
                    content()
                }
            } else {
                NoticeHeader(closeVisible = closeVisible, onClose = onClose)
                NoticePanelDivider()
                NoticeScrollArea(
                    scrollState = scrollState,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun NoticePanelDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun NoticeScrollArea(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
    ) {
        content()
    }
}

@Composable
private fun NoticeHeader(
    closeVisible: Boolean,
    onClose: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    // 前景色与 primaryContainer 底色成对使用，保证深浅主题下的对比度。
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(id = R.string.main_notice_title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (closeVisible) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(id = com.crow.base.R.string.base_action_close),
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            // 强制倒计时期间隐藏关闭入口但保留标题右侧空间，避免标题区域跳动。
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
private fun NoticeLoadingBody() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(36.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun NoticeFailureBody(onRetry: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 32.dp),
    ) {
        Text(
            text = stringResource(id = R.string.main_notice_load_failed),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        NoticeActionButton(
            text = stringResource(id = com.crow.base.R.string.base_retry),
            enabled = true,
            onClick = onRetry,
            leadingIcon = Icons.Filled.Refresh,
        )
    }
}

@Composable
private fun NoticeContentPanel(
    notice: Notice,
    skipForce: Boolean,
    cached: Boolean,
    onDismiss: () -> Unit,
) {
    var countdown by remember(notice, skipForce) {
        mutableStateOf(initialNoticeCountdown(notice.forceSeconds, skipForce))
    }
    // 单个协程绑定当前组合；离开窗口销毁组合时自动取消，重组不会重启计时。
    LaunchedEffect(notice, skipForce) {
        while (true) {
            val current = countdown
            if (current !is NoticeCountdown.Counting) break
            delay(NOTICE_COUNTDOWN_TICK_MS)
            countdown = advanceNoticeCountdown(current)
        }
    }
    val unlocked = countdown is NoticeCountdown.Idle
    NoticePanelScaffold(
        closeVisible = unlocked,
        onClose = onDismiss,
    ) {
        NoticeBody(
            notice = notice,
            countdown = countdown,
            actionEnabled = unlocked,
            cached = cached,
            onAction = onDismiss,
        )
    }
}

@Composable
private fun NoticeBody(
    notice: Notice,
    countdown: NoticeCountdown,
    actionEnabled: Boolean,
    cached: Boolean,
    onAction: () -> Unit,
) {
    val actionText =
        when (val label = noticeActionLabel(countdown, notice.buttonText)) {
            is NoticeActionLabel.Countdown -> label.seconds.toString()
            is NoticeActionLabel.Ready -> {
                label.resolveRemoteText() ?: stringResource(id = R.string.main_settings_confirm)
            }
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            NoticeAvatar(avatar = notice.avatar)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val author = notice.author.orEmpty()
                if (author.isNotEmpty()) {
                    Text(
                        text = author,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                val time = notice.time.orEmpty()
                if (time.isNotEmpty()) {
                    if (author.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = time,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (cached) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(id = R.string.main_notice_cached_hint),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        val content = notice.content.orEmpty()
        if (content.isNotEmpty()) {
            SelectionContainer {
                Text(
                    text = content,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
        NoticeActionButton(
            text = actionText,
            enabled = actionEnabled,
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NoticeAvatar(avatar: String?) {
    val avatarUrl = avatar?.takeIf { it.isNotBlank() }
    val context = LocalContext.current
    val imageRequest =
        remember(avatarUrl, context) {
            avatarUrl?.let { url ->
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .build()
            }
        }
    var imageLoaded by remember(imageRequest) { mutableStateOf(false) }
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        // 头像为空或尚未加载成功时显示应用图标；失败后保持图标回退。
        if (!imageLoaded || imageRequest == null) {
            Image(
                painter = painterResource(id = com.crow.mangax.R.drawable.base_icon_app),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onState = { state ->
                    imageLoaded = state is AsyncImagePainter.State.Success
                },
            )
        }
    }
}

@Composable
private fun NoticeActionButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterEnd,
    ) {
        TextButton(
            onClick = onClick,
            modifier =
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp),
            enabled = enabled,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = LocalContentColor.current,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End,
            )
        }
    }
}
