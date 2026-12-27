package com.crow.module_main.ui.compose.history

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.mangax.ui.compose.theme.MangaXTheme
import com.crow.module_main.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 只存在于本机的一条阅读记录。
 *
 * 服务端历史接口只到「章」，也不包含本 app 内的阅读；本机两张表里才有页级进度，
 * 所以这类记录单独成段排在服务端列表之上，卡片样式也与服务端卡片不同：
 * 本机记录没有作者 / 热度 / 封面，硬套 [HistoryCard] 会留下几行空白。
 */
data class LocalHistoryItem(
    /** 漫画为 comic_uuid，小说为 book_uuid；与服务端记录去重也用它 */
    val mUuid: String,
    val mName: String,
    val mChapterName: String,
    /** 页级进度：阅读器保存的页码，从 1 开始；-1 表示只有章级记录 */
    val mPage: Int,
    /** 毫秒时间戳：本地记录用它排序 */
    val mUpdatedAt: Long,
    val mPathWord: String? = null,
    val mAccount: String = "",
)

/** 链接作为单个路由参数使用；不接受空串、路径分隔符或查询片段。 */
internal fun historyPath(value: String?): String? =
    value?.trim()?.takeIf { path ->
        path.isNotEmpty() && path != "." && path != ".." &&
            path.none { it in "/\\?#%" || it.isWhitespace() || it.isISOControl() }
    }

internal fun needsHistoryRefresh(
    previous: List<LocalHistoryItem>?,
    current: List<LocalHistoryItem>?,
    cloudCount: Int,
): Boolean = cloudCount == 0 || (current != null && previous != current)

internal fun resolveHistoryPath(
    saved: String?,
    uuid: String,
    candidates: () -> Sequence<Pair<String?, String?>>,
): String? {
    historyPath(saved)?.let { return it }
    if (uuid.isBlank()) return null
    return candidates()
        .filter { it.first == uuid }
        .mapNotNull { historyPath(it.second) }
        .distinct()
        .take(2)
        .singleOrNull()
}

internal fun historyProgress(
    chapterName: String,
    page: Int,
    chapterOnly: String,
    pageLabel: (Int) -> String,
): String =
    when {
        page <= 0 -> chapterName.ifBlank { chapterOnly }
        chapterName.isBlank() -> pageLabel(page)
        else -> "$chapterName · ${pageLabel(page)}"
    }

/**
 * 本机记录卡片。
 *
 * 与 [HistoryCard] 保持同样的信息层级：标题一行、进度一行、时间一行，
 * 用「本机」角标说明它和服务端记录不是同一来源。
 */
@Composable
fun LocalHistoryCard(
    item: LocalHistoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
) {
    // 书名与章节名要跟随简繁转换设置（转换是 suspend 的，只能放协程里）
    var name by remember(item.mName) { mutableStateOf(item.mName) }
    var chapterName by remember(item.mChapterName) { mutableStateOf(item.mChapterName) }
    LaunchedEffect(item.mName, item.mChapterName) {
        val convert = MangaXPreferencesConfig.mChineseConvert
        name = if (convert) MangaXChineseConverter.convert(item.mName) else item.mName
        chapterName = if (convert) MangaXChineseConverter.convert(item.mChapterName) else item.mChapterName
    }
    val time =
        remember(item.mUpdatedAt) {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.mUpdatedAt))
        }
    val context = LocalContext.current
    val progress =
        historyProgress(chapterName, item.mPage, uiString(UiR.string.base_ui_chapter_only)) { page ->
            context.getString(UiR.string.base_ui_page, page)
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 5.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text =
                    androidx.compose.ui.res
                        .stringResource(com.crow.base.R.string.base_action_local),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = uiString(R.string.main_history_delete_local_desc),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = uiString(UiR.string.base_ui_read_to, progress),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = uiString(UiR.string.base_ui_read_time, time),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * 本机记录列表适配器。
 *
 * 条目视图是一个 [ComposeView]，卡片本身由 [LocalHistoryCard] 绘制；
 * 与历史页服务端列表用同一个 RecyclerView（ConcatAdapter 拼在一起），
 * 所以这里只负责把数据翻译成卡片状态。
 */
class LocalHistoryAdapter(
    private val onClick: (LocalHistoryItem) -> Unit,
) : ListAdapter<LocalHistoryItem, LocalHistoryAdapter.HistoryVH>(DiffCallback()) {
    inner class HistoryVH(
        view: ComposeView,
    ) : RecyclerView.ViewHolder(view) {
        /** 当前条目：点击时用它，避免回收期间 position 失效 */
        private var mItem: LocalHistoryItem? = null

        private var mState by mutableStateOf<LocalHistoryItem?>(null)

        init {
            // 条目会被 RecyclerView 回收再复用：默认策略在 detach 时销毁组合，
            // 复用回来时 setContent 已经执行过，卡片就会变成空白。
            view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            view.setContent {
                MangaXTheme {
                    val item = mState
                    if (item != null) {
                        LocalHistoryCard(item = item, onClick = { mItem?.let(onClick) })
                    }
                }
            }
        }

        fun bind(item: LocalHistoryItem) {
            mItem = item
            mState = item
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<LocalHistoryItem>() {
        override fun areItemsTheSame(
            oldItem: LocalHistoryItem,
            newItem: LocalHistoryItem,
        ): Boolean = oldItem.mUuid == newItem.mUuid

        override fun areContentsTheSame(
            oldItem: LocalHistoryItem,
            newItem: LocalHistoryItem,
        ): Boolean = oldItem == newItem
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): HistoryVH {
        val view =
            ComposeView(parent.context).apply {
                layoutParams =
                    RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
            }
        return HistoryVH(view)
    }

    override fun onBindViewHolder(
        holder: HistoryVH,
        position: Int,
    ) {
        holder.bind(getItem(position))
    }
}
