package com.crow.module_discover.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXThemeDefaults
import com.crow.module_discover.R
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

/**
 * 发现页（漫画）的显示内容。
 *
 * 对应原来的 `discover_fragment_comic.xml`：顶栏（标题 + "全部 / 全部" 副标题 + 类别 / 地区 /
 * 排序菜单）、列表与错误提示。列表仍是 RecyclerView（分页与回收由
 * PagingDataAdapter 负责），由调用方通过 [list] 传入宿主。
 *
 * 下拉刷新不在这一层：RecyclerView 在 AndroidView 里发不出 Compose 侧的嵌套滚动，
 * 由列表宿主用 SmartRefreshLayout（View 层）自己接管，见 DiscoverComicFragment。
 *
 * 筛选芯片原本是"Material 对话框 + 运行期往里塞 Chip"，这里改成 Compose 的
 * [DiscoverFilterDialog]：芯片数量、选中态都由状态驱动，不用再手动 addView。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverComicScreen(
    title: String,
    subtitle: String,
    isError: Boolean,
    onRetry: () -> Unit,
    onSelectTag: () -> Unit,
    onSelectRegion: () -> Unit,
    onSortByUpdate: () -> Unit,
    onSortByPopular: () -> Unit,
    list: @Composable () -> Unit,
    dialogTitle: String?,
    dialogItems: List<String>,
    dialogSelected: Int,
    onDialogPick: (Int) -> Unit,
    onDialogDismiss: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            actions = {
                // 类别 / 地区原本是 toolbar 的两个 action，这里保留成两个文字按钮
                TextButton(onClick = {
                    menuExpanded = false
                    onSelectTag()
                }) {
                    Text(text = stringResource(R.string.discover_tag), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = {
                    menuExpanded = false
                    onSelectRegion()
                }) {
                    Text(text = stringResource(R.string.discover_location), fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(imageVector = Icons.Filled.MoreVert, contentDescription = uiString(UiR.string.base_ui_more))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.discover_update_time), fontWeight = FontWeight.Bold) },
                        onClick = {
                            menuExpanded = false
                            onSortByUpdate()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.discover_hot), fontWeight = FontWeight.Bold) },
                        onClick = {
                            menuExpanded = false
                            onSortByPopular()
                        },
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
            if (isError) {
                Text(
                    text = stringResource(mangaR.string.mangax_loading_error_need_refresh),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .clickable { onRetry() }
                            .padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
    }

    if (dialogTitle != null) {
        DiscoverFilterDialog(
            title = dialogTitle,
            items = dialogItems,
            selected = dialogSelected,
            onPick = onDialogPick,
            onDismiss = onDialogDismiss,
        )
    }
}

/**
 * 筛选对话框：标题 + 关闭按钮 + 一组可换行的芯片。
 *
 * 选项数量由接口决定（类别可能二十多个），所以用 [FlowRow] 自动换行、外层可滚动，
 * 而不是固定列数的网格。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverFilterDialog(
    title: String,
    items: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(dimensionResource(baseR.dimen.base_dp10)),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
        ) {
            Column(modifier = Modifier.padding(dimensionResource(baseR.dimen.base_dp10))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(start = dimensionResource(baseR.dimen.base_dp10)),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = uiString(UiR.string.base_action_close))
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(bottom = dimensionResource(baseR.dimen.base_dp10)),
                    thickness = dimensionResource(baseR.dimen.base_dp1),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                FlowRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(dimensionResource(baseR.dimen.base_dp5)),
                    horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                ) {
                    items.forEachIndexed { index, label ->
                        FilterChipItem(
                            label = label,
                            selected = index == selected,
                            onClick = { onPick(index) },
                        )
                    }
                }
            }
        }
    }
}

/** 单个筛选芯片：文案可能是繁体，转换是 suspend 的，只能放协程里做一次。 */
@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var text by remember(label) { mutableStateOf(label) }
    LaunchedEffect(label) {
        text =
            if (MangaXPreferencesConfig.mChineseConvert) {
                MangaXChineseConverter.convert(label)
            } else {
                label
            }
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = text,
                fontWeight = FontWeight.Bold,
                fontSize = discoverDimensionSp(baseR.dimen.base_sp12_5),
            )
        },
    )
}

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算成 Compose 的 sp。
 *
 * 同一份 dimens 在不同屏宽下取值不同（values-swXXXdp 各有一份），写死 sp 会和
 * 旁边仍是 XML 的控件差一截。
 */
@Composable
internal fun discoverDimensionSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
