package com.crow.module_book.ui.compose

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

// 卡片横滑到边界后，剩余横向位移由卡片消费，不向父层标签分页继续传递。
private object RecentReadingHorizontalNestedScrollConnection : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.x != 0f) Offset(x = available.x, y = 0f) else Offset.Zero
}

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
    val recentFlow = remember(account, type) { appMangaXDatabase.mChapterDao.observeLatest(account, type) }
    val rows by recentFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries =
        remember(rows, account) {
            selectRecentReadingItems(
                expectedAccount = account,
                items = rows,
                accountOf = { it.mAccount },
                bookUuidOf = { it.mBookUuid },
            )
        }
    val latest = entries.firstOrNull()
    val hideKey = recentReadingHideKey(account, type)
    var dismissed by remember(hideKey) { mutableStateOf(baseMMKV.getLong(hideKey, -1L)) }
    if (account != MangaXPreferencesConfig.mCopyName) return
    if (latest == null) return
    val latestUpdatedAt = latest.mUpdatedAt.time
    // 隐藏整个续读栏只认最近一条的时间戳；读过新章节后时间戳变化会重新显示。
    if (shouldHideRecentReading(dismissed, latestUpdatedAt)) return
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // 最新一条的书目或时间变化时重建分页状态并回到最新一册；切换标签不改变 key，保留各槽位页码。
    key(RecentReadingStamp(bookUuid = latest.mBookUuid, updatedAt = latestUpdatedAt)) {
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { entries.size })
        // 只跟随停稳后的页码读取详情，滚动过程不反复触发数据库读取。
        val currentIndex = recentReadingPageIndex(pagerState.settledPage, entries.size)
        val current = entries[currentIndex]
        // 只为当前展示项读取详情，滚动换页时重建为 null，避免短暂显示上一本的统计。
        val detailsState = remember(current) { mutableStateOf<ReadingDetails?>(null) }
        LaunchedEffect(current, owner) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                detailsState.value =
                    withContext(Dispatchers.IO) {
                        runCatching { current.details(context.applicationContext) }.getOrNull()
                    }
            }
        }
        if (selected) {
            LaunchedEffect(currentIndex, entries.size) {
                if (pagerState.currentPage != currentIndex) pagerState.scrollToPage(currentIndex)
            }
            RecentReadingPager(
                account = account,
                novel = novel,
                entries = entries,
                pagerState = pagerState,
                currentIndex = currentIndex,
                details = detailsState.value,
                onHide = {
                    if (account == MangaXPreferencesConfig.mCopyName) {
                        dismissed = latestUpdatedAt
                        baseMMKV.putLong(hideKey, latestUpdatedAt)
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentReadingPager(
    account: String,
    novel: Boolean,
    entries: List<MangaXChapterEntity>,
    pagerState: PagerState,
    currentIndex: Int,
    details: ReadingDetails?,
    onHide: () -> Unit,
) {
    val context = LocalContext.current
    val multiple = entries.size > 1
    val pagerModifier =
        if (multiple) {
            Modifier.fillMaxWidth().nestedScroll(RecentReadingHorizontalNestedScrollConnection)
        } else {
            Modifier.fillMaxWidth()
        }
    HorizontalPager(
        state = pagerState,
        modifier = pagerModifier,
        key = { index -> entries.getOrNull(index)?.mBookUuid ?: "missing:$index" },
        userScrollEnabled = multiple,
    ) { page ->
        if (page in entries.indices) {
            val item = entries[page]
            RecentReadingCardItem(
                item = item,
                details = if (page == currentIndex) details else null,
                novel = novel,
                page = page,
                pageCount = entries.size,
                onClick = {
                    // 点击时再次核对账号与条目归属，拦截切换账号瞬间的旧组合误触。
                    if (account == MangaXPreferencesConfig.mCopyName && item.mAccount == account) {
                        item.openReader(context)
                    }
                },
                onHide = onHide,
            )
        }
    }
}

@Composable
private fun RecentReadingCardItem(
    item: MangaXChapterEntity,
    details: ReadingDetails?,
    novel: Boolean,
    page: Int,
    pageCount: Int,
    onClick: () -> Unit,
    onHide: () -> Unit,
) {
    val extra = details
    val position =
        extra?.number?.let {
            stringResource(if (novel) R.string.book_recent_chapter else R.string.book_recent_page, it)
        }
    val offline = if (extra?.offline == true) stringResource(R.string.book_recent_offline) else null
    val label =
        listOfNotNull(position, offline, readingLabel(item.mChapterName).takeIf { it.isNotBlank() })
            .joinToString(" · ")
    val stats =
        if (extra != null) {
            stringResource(R.string.book_today_stats, extra.today.elapsed / 60_000L, extra.today.sections.size)
        } else {
            // 详情未到时用空文本占位，保持统计行高度稳定。
            ""
        }
    val showPager = pageCount > 1
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
            Column(modifier = Modifier.weight(1f).padding(vertical = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.book_recent_continue, readingLabel(item.mBookName)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // 单条记录不显示页数提示也不启用横滑，避免出现多余控件和手势。
                    if (showPager) {
                        val pagerDescription =
                            stringResource(R.string.book_recent_pager_description, page + 1, pageCount)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.book_recent_pager_position, page + 1, pageCount),
                            modifier = Modifier.semantics { contentDescription = pagerDescription },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.76f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stats,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onHide) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.book_recent_hide))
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
