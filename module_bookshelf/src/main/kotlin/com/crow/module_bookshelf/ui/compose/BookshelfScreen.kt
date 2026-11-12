package com.crow.module_bookshelf.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_bookshelf.R
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 书架页的显示内容。
 *
 * 对应原来的 `bookshelf_fragment.xml`：顶栏（标题 + "总数 / 999" 副标题 + 漫画/小说切换 +
 * 排序菜单）、两个列表（漫画 / 小说）与空状态 / 错误提示。
 *
 * 列表仍是 RecyclerView（分页与回收由 PagingDataAdapter 负责），由调用方通过 [list] 传入宿主，
 * 这里只负责外层框架。下拉刷新由列表宿主里的 SmartRefreshLayout（View 层）接管：
 * RecyclerView 在 AndroidView 里发不出 Compose 侧的嵌套滚动，PullToRefreshBox 收不到手势。
 */
data class BookshelfUiState(
    val title: String = "",
    val subtitle: String = "",
    /** 顶栏切换按钮的文案：当前是漫画就写"小说"，点了切到另一半 */
    val switchLabel: String = "",
    val isComic: Boolean = true,
    val comicTotal: Int = 0,
    val novelTotal: Int = 0,
    val isRefreshing: Boolean = false,
    /** 一条数据都没有且请求失败：盖一层可点重试的提示 */
    val isError: Boolean = false,
    /** 请求成功但收藏为空：盖一层"还没有收藏"的说明 */
    val isEmpty: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    state: BookshelfUiState,
    onRetry: () -> Unit,
    onToggleMode: () -> Unit,
    onSortByAdd: () -> Unit,
    onSortByUpdate: () -> Unit,
    onSortByRead: () -> Unit,
    list: @Composable () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = state.title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = state.subtitle,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                // 原来这里是 toolbar 的一个 always 菜单项，文字随当前模式在"漫画 / 小说"之间换
                TextButton(onClick = onToggleMode) {
                    Text(text = state.switchLabel, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.bookshelf_sort_add_time), fontWeight = FontWeight.Bold) },
                        onClick = { menuExpanded = false; onSortByAdd() },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.bookshelf_sort_update_time), fontWeight = FontWeight.Bold) },
                        onClick = { menuExpanded = false; onSortByUpdate() },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.bookshelf_sort_readed_time), fontWeight = FontWeight.Bold) },
                        onClick = { menuExpanded = false; onSortByRead() },
                    )
                }
            },
            colors = MangaXThemeDefaults.topAppBarColors(),
            // 本页嵌在 MainFragment 的导航宿主里，状态栏内边距由外层统一处理，
            // 这里再吃一次系统栏内边距会把标题顶下去一整条状态栏。
            windowInsets = WindowInsets(0, 0, 0, 0),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            list()
            // 空态与错误态叠在列表上而不是替换列表：两个列表都要留在视图树里，
            // 否则切回漫画 / 小说时滚动位置和分页数据都会丢。
            if (state.isEmpty) {
                Text(
                    text = stringResource(
                        if (state.isComic) R.string.bookshelf_empty_comic else R.string.bookshelf_empty_novel
                    ),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
            if (state.isError) {
                Text(
                    text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { onRetry() }
                        .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }
}
