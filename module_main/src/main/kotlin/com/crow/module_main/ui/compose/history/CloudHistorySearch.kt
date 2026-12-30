package com.crow.module_main.ui.compose.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.module_main.R
import com.crow.module_main.model.resp.comic_history.ComicHistoryResult
import com.crow.module_main.model.resp.novel_history.NovelHistoryResult
import com.crow.module_main.network.MainRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

private const val CLOUD_SEARCH_PAGE_SIZE = 30
private const val CLOUD_SEARCH_DELAY_MS = 400L

internal suspend fun MainRepository.searchComicHistoryPage(offset: Int): List<ComicHistoryResult> {
    val response = getComicHistory(offset, CLOUD_SEARCH_PAGE_SIZE, "").first()
    if (response.mCode != 200) throw IOException("History request failed")
    return response.mResults.mList
}

internal suspend fun MainRepository.searchNovelHistoryPage(offset: Int): List<NovelHistoryResult> {
    val response = getNovelHistory(offset, CLOUD_SEARCH_PAGE_SIZE, "").first()
    if (response.mCode != 200) throw IOException("History request failed")
    return response.mResults.mList
}

private enum class CloudSearchStatus { IDLE, RUNNING, STOPPED, FAILED, FINISHED }

internal data class CloudSearchProgress(
    val pages: Int,
    val matches: Int,
    val end: CloudScanEnd?,
)

internal class CloudSearchSession<T>(
    private val scope: CoroutineScope,
    private val account: String,
    private val token: String,
    private val fetch: suspend (Int) -> List<T>,
    private val itemKey: (T) -> String,
    private val matches: (T) -> Boolean,
    initial: CloudHistoryScan<T>,
) {
    val scan = initial
    var progress by mutableStateOf(CloudSearchProgress(initial.pages, initial.matches.size, initial.end))
        private set
    private var status by mutableStateOf(
        when {
            initial.end != null -> CloudSearchStatus.FINISHED
            initial.pages > 0 -> CloudSearchStatus.STOPPED
            else -> CloudSearchStatus.IDLE
        },
    )
    private var job: Job? = null

    val available: Boolean get() = account.isNotBlank() && token.isNotBlank()
    val running: Boolean get() = status == CloudSearchStatus.RUNNING
    val failed: Boolean get() = status == CloudSearchStatus.FAILED
    val finished: Boolean get() = status == CloudSearchStatus.FINISHED
    val stopped: Boolean get() = status == CloudSearchStatus.STOPPED

    private fun sameAccount(): Boolean = account == MangaXPreferencesConfig.mCopyName && token == MangaXPreferencesConfig.mCopyToken

    fun start() {
        if (!available || !sameAccount() || running || scan.end != null) return
        status = CloudSearchStatus.RUNNING
        job =
            scope.launch {
                try {
                    runCloudHistoryScan(
                        initial = scan,
                        limit = CLOUD_SEARCH_PAGE_SIZE,
                        fetch = { offset ->
                            if (!sameAccount()) throw CancellationException()
                            fetch(offset)
                        },
                        key = itemKey,
                        matches = matches,
                        onPage = { next ->
                            if (!sameAccount()) throw CancellationException()
                            progress = CloudSearchProgress(next.pages, next.matches.size, next.end)
                        },
                        pause = { delay(CLOUD_SEARCH_DELAY_MS) },
                        isCurrent = ::sameAccount,
                    )
                    status = CloudSearchStatus.FINISHED
                } catch (cancelled: CancellationException) {
                    if (!sameAccount()) status = CloudSearchStatus.STOPPED
                    throw cancelled
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    status = if (sameAccount()) CloudSearchStatus.FAILED else CloudSearchStatus.STOPPED
                }
            }
    }

    fun stop() {
        job?.cancel()
        job = null
        status = CloudSearchStatus.STOPPED
    }
}

/** 搜索作用域随账号和关键词销毁，切换分类时由路由停止当前请求。 */
@Composable
internal fun <T> rememberCloudSearchSession(
    account: String,
    query: String,
    memory: CloudHistoryMemory<T>,
    fetch: suspend (Int) -> List<T>,
    itemKey: (T) -> String,
    matches: (T) -> Boolean,
): CloudSearchSession<T> {
    val token = MangaXPreferencesConfig.mCopyToken
    return key(account, token, query) {
        val scope = rememberCoroutineScope()
        remember {
            CloudSearchSession(scope, account, token, fetch, itemKey, matches, memory.load(account, token, query))
        }
    }
}

@Composable
internal fun <T> CloudSearchControls(session: CloudSearchSession<T>) {
    if (!session.available) {
        Text(stringResource(R.string.history_cloud_search_login))
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label =
            when {
                session.failed -> R.string.history_cloud_search_failed
                session.stopped -> R.string.history_cloud_search_stopped
                session.finished ->
                    if (session.progress.end == CloudScanEnd.EMPTY) {
                        R.string.history_cloud_search_done
                    } else {
                        R.string.history_cloud_search_partial
                    }
                else -> R.string.history_search_scope
            }
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (session.running || session.failed || session.stopped || session.finished) {
                Text(
                    stringResource(R.string.history_cloud_search_progress, session.progress.pages, session.progress.matches),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (!session.finished) {
            TextButton(
                onClick = if (session.running) session::stop else session::start,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    stringResource(
                        when {
                            session.running -> R.string.history_cloud_search_stop
                            session.failed -> R.string.history_cloud_search_retry
                            session.stopped -> R.string.history_cloud_search_resume
                            else -> R.string.history_cloud_search_start
                        },
                    ),
                )
            }
        }
    }
}
