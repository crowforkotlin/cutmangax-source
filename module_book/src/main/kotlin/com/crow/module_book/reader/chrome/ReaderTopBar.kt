package com.crow.module_book.reader.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import com.crow.module_book.reader.novel.NovelBookmarkGlyph
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 阅读器顶栏：返回 + 书名 / 章节名 + 评论 + 设置。
 *
 * 只留两个动作：旋转与亮度都已进设置页（「显示」分组），溢出菜单的内容全部迁移完
 * 之后也一并删掉了，所以顶栏不再需要更多图标——书名因此有足够宽度。
 *
 * 系统栏内边距在这里自己吃：Activity 已 `setDecorFitsSystemWindows(false)`，
 * 顶栏必须让出状态栏与刘海，否则文字会压在状态栏下面。
 */
@Composable
fun ReaderTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onComment: () -> Unit,
    onSettings: () -> Unit,
    onPositioned: (androidx.compose.ui.geometry.Rect) -> Unit,
    modifier: Modifier = Modifier,
    onBookmarks: () -> Unit = {},
) {
    Surface(
        color = MangaXThemeDefaults.pageBackground,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .onGloballyPositioned { onPositioned(it.boundsInWindow()) }
                    .padding(
                        start = dimensionResource(baseR.dimen.base_dp5),
                        end = dimensionResource(baseR.dimen.base_dp5),
                        top = dimensionResource(baseR.dimen.base_dp2_5),
                        bottom = dimensionResource(baseR.dimen.base_dp2_5),
                    ),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription =
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_back),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(
                verticalArrangement = Arrangement.Center,
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = dimensionResource(baseR.dimen.base_dp2_5)),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ReaderActionIcon(
                painter = R.drawable.book_comment_24dp,
                onClick = onComment,
                label = stringResource(UiR.string.base_action_comments),
            )
            ReaderActionIcon(
                label = stringResource(R.string.book_bookmarks_title),
                onClick = onBookmarks,
                customIcon = { iconModifier, tint ->
                    NovelBookmarkGlyph(tint = tint, modifier = iconModifier)
                },
            )
            ReaderActionIcon(
                imageVector = Icons.Filled.Settings,
                onClick = onSettings,
                label = stringResource(UiR.string.base_action_settings),
            )
        }
    }
}

/**
 * 顶栏里的一个图标动作。
 *
 * 用 40dp 的点击区而不是默认 48dp：顶栏要同时容纳书名与图标，
 * 窄屏上图标越少越宽裕，但点击区不宜小于 40dp。
 */
@Composable
private fun ReaderActionIcon(
    @androidx.annotation.DrawableRes painter: Int = 0,
    imageVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    label: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    customIcon: (@Composable (Modifier, androidx.compose.ui.graphics.Color) -> Unit)? = null,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp40)),
    ) {
        val iconModifier = Modifier.size(dimensionResource(baseR.dimen.base_dp20))
        when {
            customIcon != null -> {
                customIcon(
                    iconModifier.semantics { contentDescription = label },
                    tint,
                )
            }
            imageVector != null -> {
                Icon(
                    imageVector = imageVector,
                    contentDescription = label,
                    tint = tint,
                    modifier = iconModifier,
                )
            }
            else -> {
                Icon(
                    painter = painterResource(painter),
                    contentDescription = label,
                    tint = tint,
                    modifier = iconModifier,
                )
            }
        }
    }
}
