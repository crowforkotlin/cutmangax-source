package com.crow.module_book.ui.compose

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.crow.base.tools.extensions.baseMMKV
import com.crow.base.tools.extensions.toJson
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_book.R
import com.crow.module_book.model.entity.BookType
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.ui.activity.ComicActivity
import com.crow.module_book.ui.activity.NovelReaderActivity
import com.crow.module_book.ui.helper.NovelProgressStore
import com.crow.module_book.ui.helper.ReadingDay
import com.crow.module_book.ui.helper.ReadingJournal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 详情和书架只转换展示文字，保留原始卷名供旧阅读记录匹配。
@Composable
internal fun readingLabel(text: String): String {
    if (!MangaXPreferencesConfig.mChineseConvert || text.isBlank()) return text
    return key(text) {
        produceState(text) { value = MangaXChineseConverter.convert(text) }.value
    }
}

private data class ReadingDetails(
    val offline: Boolean,
    val number: Int?,
    val today: ReadingDay,
)

@Composable
fun RecentReadingCard(
    account: String,
    novel: Boolean,
) {
    // 固定保留漫画和小说两个续读槽位，切换标签只改变选中状态，避免卡片销毁重建引起排序栏跳动。
    key(account) {
        AccountRecentReading(account = account, novel = false, selected = !novel)
        AccountRecentReading(account = account, novel = true, selected = novel)
    }
}

@Composable
private fun AccountRecentReading(
    account: String,
    novel: Boolean,
    selected: Boolean,
) {
    val type = if (novel) BookType.NOVEL else BookType.COMIC
    val latest = remember { appMangaXDatabase.mChapterDao.observeLatest(account, type) }
    val chapter by latest.collectAsStateWithLifecycle(initialValue = null)
    val current = chapter?.takeIf { it.mAccount == account } ?: return
    if (account != MangaXPreferencesConfig.mCopyName) return
    // 只隐藏当前记录。切换标签或重启后保持隐藏，读过新章节后再次显示。
    val hideKey = "recent-hidden:${account.length}:$account:$type"
    var dismissed by remember(hideKey) { mutableStateOf(baseMMKV.getLong(hideKey, -1L)) }
    if (dismissed == current.mUpdatedAt.time) return
    key(current) {
        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val details by produceState<ReadingDetails?>(null, owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                value =
                    withContext(Dispatchers.IO) {
                        runCatching { current.details(context.applicationContext) }.getOrNull()
                    }
            }
        }
        // 详情状态先于选中判断保留，未选中的槽位继续按原生命周期收集，但不绘制旧书内容；内联 key 的 lambda 禁止 return，改用正向条件包裹文案与卡片。
        if (selected) {
            val extra = details
            val position =
                extra?.number?.let {
                    stringResource(if (novel) R.string.book_recent_chapter else R.string.book_recent_page, it)
                }
            val offline = if (extra?.offline == true) stringResource(R.string.book_recent_offline) else null
            val label = listOfNotNull(readingLabel(current.mChapterName).takeIf { it.isNotBlank() }, position, offline).joinToString(" · ")
            Surface(
                onClick = {
                    if (account == MangaXPreferencesConfig.mCopyName) current.openReader(context)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
                    Column(modifier = Modifier.weight(1f).padding(vertical = 9.dp)) {
                        Text(
                            stringResource(R.string.book_recent_continue, readingLabel(current.mBookName)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (extra != null) {
                                stringResource(R.string.book_today_stats, extra.today.elapsed / 60_000L, extra.today.sections.size)
                            } else {
                                // 详情未到时用空文本占位，保持统计行高度稳定。
                                ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.76f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = {
                            dismissed = current.mUpdatedAt.time
                            baseMMKV.putLong(hideKey, dismissed)
                        },
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.book_recent_hide))
                    }
                }
            }
        }
    }
}

private fun MangaXChapterEntity.details(context: Context): ReadingDetails {
    val id = mChapterCurrentUuid
    val path = mPathWord.orEmpty()
    val today = ReadingJournal.readDay(mAccount)
    return if (mChapterType == BookType.NOVEL) {
        val position = NovelProgressStore.load(path, id, mAccount)
        ReadingDetails(NovelDownloadStore.hasCachedText(context, path, id), position?.chapterIndex?.plus(1), today)
    } else {
        val position = appMangaXDatabase.mComicDao.getComic(mAccount, mBookUuid, id)
        ReadingDetails(ComicDownloadStore.isDownloaded(context, mBookUuid, id), position?.mChapterPagePosition, today)
    }
}

private fun MangaXChapterEntity.openReader(context: Context) {
    val path = mPathWord?.takeIf { it.isNotBlank() } ?: return
    val intent =
        if (mChapterType == BookType.NOVEL) {
            Intent(context, NovelReaderActivity::class.java).apply {
                putExtra(NovelReaderActivity.EXTRA_BOOK_UUID, mBookUuid)
                putExtra(NovelReaderActivity.EXTRA_BOOK_NAME, mBookName)
                putExtra(NovelReaderActivity.EXTRA_PATH_WORD, path)
                putExtra(NovelReaderActivity.EXTRA_VOLUME_ID, mChapterCurrentUuid)
                putExtra(NovelReaderActivity.EXTRA_VOLUME_NAME, mChapterName)
                putExtra(NovelReaderActivity.EXTRA_NEXT, mChapterNextUuid)
                putExtra(NovelReaderActivity.EXTRA_PREV, mChapterPrevUuid)
            }
        } else {
            val info =
                ComicActivityInfo(
                    mTitle = mBookName,
                    mSubTitle = mChapterName,
                    mPathword = path,
                    mComicUuid = mBookUuid,
                    mChapterCurrentUuid = mChapterCurrentUuid,
                    mChapterNextUuid = mChapterNextUuid.orEmpty(),
                    mChapterPrevUuid = mChapterPrevUuid.orEmpty(),
                )
            Intent(context, ComicActivity::class.java).putExtra(ComicActivity.INFO, toJson(info))
        }
    context.startActivity(intent)
}
