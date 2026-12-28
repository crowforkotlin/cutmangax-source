package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.crow.mangax.ui.compose.animation.tabSwipe
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import com.crow.base.R as baseR

/**
 * 下载管理的显示内容。
 *
 * 对应原来的 `book_fragment_download_manager.xml`：顶栏、两个分栏 Tab、空状态与卡片网格。
 * 卡片网格仍是 RecyclerView + ListAdapter（条目是 XML 布局，回收与 Diff 交给它），
 * 由调用方通过 [list] 传入宿主；这里只负责版式与空状态。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
    /** 当前分栏：0 = 漫画，1 = 小说，2 = 队列 */
    tab: Int,
    /** 当前分栏没有任何条目 */
    isEmpty: Boolean,
    /** 活跃或待处理的队列任务数量，大于 0 时显示在「队列」标签上 */
    queueCount: Int = 0,
    onBack: () -> Unit,
    onTabChange: (Int) -> Unit,
    onSettings: () -> Unit,
    header: @Composable () -> Unit = {},
    list: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.book_download_manager),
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
            actions = {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.book_download_preferences))
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由宿主统一给根视图（外壳的内容内边距 / Fragment 的沉浸内边距），
            // 这里再吃一次会把顶栏顶下去一整条状态栏
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { onTabChange(0) },
                text = {
                    Text(
                        text = stringResource(R.string.book_download_tab_comic),
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            Tab(
                selected = tab == 1,
                onClick = { onTabChange(1) },
                text = {
                    Text(
                        text = stringResource(R.string.book_download_tab_novel),
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
            Tab(
                selected = tab == 2,
                onClick = { onTabChange(2) },
                text = {
                    val base = stringResource(R.string.book_download_tab_queue)
                    Text(
                        text = if (queueCount > 0) "$base ($queueCount)" else base,
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
        }

        header()

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .tabSwipe(
                        tabCount = 3,
                        selectedIndex = tab,
                        onTabSelect = onTabChange,
                    ),
        ) {
            list()
            // 空状态叠在列表上方而不是替换它：列表本身要保持可滚动，避免切换分栏后重建
            if (isEmpty) {
                Text(
                    text = stringResource(if (tab == 2) R.string.book_download_queue_empty else R.string.book_download_empty),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = dimensionResource(baseR.dimen.base_dp40)),
                )
            }
        }
    }
}
