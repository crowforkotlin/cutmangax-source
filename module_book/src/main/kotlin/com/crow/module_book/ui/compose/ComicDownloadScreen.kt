package com.crow.module_book.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_book.R
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR

/**
 * 一个章节分组。
 *
 * @param pathWord 请求该分组章节时用的键
 * @param name 分组名，接口给的是原文，显示前还要做一次繁简转换
 */
data class ComicGroupTab(
    val pathWord: String,
    val name: String,
)

/**
 * 下载漫画页的显示内容。
 *
 * 对应原来的 `book_fragment_comic_download.xml`：顶栏（返回 / 全选 / 下载所选）、
 * 分组 Tab、页码范围 Tab 与章节列表。章节列表仍是 RecyclerView + ListAdapter
 * （选择态、下载进度都挂在条目上），由调用方通过 [list] 传入宿主。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicDownloadScreen(
    groups: List<ComicGroupTab>,
    groupIndex: Int,
    chapterTabs: List<String>,
    /** 当前选中的页码范围下标（0 表示第一段） */
    pageIndex: Int = 0,
    onPageSelect: (Int) -> Unit = {},
    /** 是否已全选，决定工具栏那项显示"全选"还是"取消全选" */
    selectAll: Boolean,
    actionsEnabled: Boolean,
    onBack: () -> Unit,
    onGroupSelect: (Int) -> Unit,
    onToggleSelectAll: () -> Unit,
    onDownload: () -> Unit,
    list: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            // 标题沿用旧布局里写死的文案，没有对应的字符串资源
            title = {
                Text(
                    text = uiString(UiR.string.base_ui_download_comic),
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
                TextButton(onClick = onToggleSelectAll, enabled = actionsEnabled) {
                    Text(
                        text =
                            stringResource(
                                if (selectAll) R.string.book_select_none_bold else R.string.book_select_all_bold,
                            ),
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onDownload, enabled = actionsEnabled) {
                    Text(
                        text = stringResource(R.string.book_download_selected),
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 状态栏内边距由宿主统一给根视图（外壳的内容内边距 / Fragment 的沉浸内边距）
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        if (groups.isNotEmpty()) {
            ScrollableTabRow(
                selectedTabIndex = groupIndex,
                edgePadding = dimensionResource(baseR.dimen.base_dp10),
                // 去掉 TabRow 底部那条细分隔线
                divider = {},
            ) {
                groups.forEachIndexed { index, group ->
                    Tab(
                        selected = index == groupIndex,
                        onClick = { onGroupSelect(index) },
                        text = { GroupTabText(name = group.name) },
                    )
                }
            }
        }

        if (chapterTabs.isNotEmpty()) {
            // 页码范围切的是同一批章节的不同段：选中态与过滤都由宿主（Route）持有
            ScrollableTabRow(
                selectedTabIndex = pageIndex,
                edgePadding = dimensionResource(baseR.dimen.base_dp10),
                // 去掉 TabRow 底部那条细分隔线
                divider = {},
            ) {
                chapterTabs.forEachIndexed { index, label ->
                    Tab(
                        selected = index == pageIndex,
                        onClick = { onPageSelect(index) },
                        text = { Text(text = label, fontWeight = FontWeight.Bold) },
                    )
                }
            }
        }

        // 列表占满剩下的高度：Tab 的条数由接口决定，不能写死高度
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            list()
        }
    }
}

/**
 * 分组名。
 *
 * 繁简转换是 native 调用，只能放在协程里做；转换失败时 [MangaXChineseConverter.convert]
 * 会退回原文，所以这里不需要额外的兜底。
 */
@Composable
private fun GroupTabText(name: String) {
    var text by remember(name) { mutableStateOf(name) }
    LaunchedEffect(name) {
        text =
            if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(name)
            } else {
                name
            }
    }
    Text(text = text, fontWeight = FontWeight.Bold)
}
