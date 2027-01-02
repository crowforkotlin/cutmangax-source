package com.crow.module_bookshelf.ui.compose

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.annotation.DimenRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.paging.isFullyLoaded
import com.crow.base.tools.paging.isOppositeOrderOf
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.ChapterUpdateIndex
import com.crow.mangax.tools.download.ComicDownloadStore
import com.crow.mangax.tools.download.DownloadKind
import com.crow.mangax.tools.download.DownloadNetwork
import com.crow.mangax.tools.download.DownloadQueue
import com.crow.mangax.tools.download.DownloadQueueItem
import com.crow.mangax.tools.download.DownloadStatus
import com.crow.mangax.tools.download.NovelDownloadStore
import com.crow.mangax.tools.extensions.POSTER_GRID_HORIZONTAL_PADDING_DP
import com.crow.mangax.tools.extensions.POSTER_GRID_SPACING_DP
import com.crow.mangax.ui.compose.BrowseGridContainer
import com.crow.mangax.ui.compose.BrowsePageRetry
import com.crow.mangax.ui.compose.LoadingSkeletonGrid
import com.crow.mangax.ui.compose.WorkView
import com.crow.mangax.ui.compose.animation.RetopOnRequest
import com.crow.mangax.ui.compose.animation.retainVisiblePosition
import com.crow.mangax.ui.compose.card.WorkGridPlaceholder
import com.crow.mangax.ui.compose.card.WorkListCardPlaceholder
import com.crow.mangax.ui.compose.card.rememberWorkGridCells
import com.crow.mangax.ui.compose.resourceTextSize
import com.crow.module_bookshelf.R
import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import com.crow.module_bookshelf.ui.viewmodel.BookshelfPager
import com.crow.module_bookshelf.ui.viewmodel.BookshelfViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.viewmodel.koinViewModel
import com.crow.base.R as baseR

internal enum class BookshelfLoadState { LOADING, CONTENT, ERROR, EMPTY }

internal fun bookshelfLoadState(
    hasItems: Boolean,
    states: LoadStates?,
): BookshelfLoadState =
    when {
        hasItems -> BookshelfLoadState.CONTENT
        states == null || states.refresh is LoadState.Loading -> BookshelfLoadState.LOADING
        states.refresh is LoadState.Error -> BookshelfLoadState.ERROR
        states.append.endOfPaginationReached && states.prepend.endOfPaginationReached -> BookshelfLoadState.EMPTY
        else -> BookshelfLoadState.LOADING
    }

@Composable
private fun collectBookshelf(
    pager: BookshelfPager?,
    connection: Long?,
): LazyPagingItems<MangaAdapterBean>? {
    if (pager == null) return null
    val items = pager.flow.collectAsLazyPagingItems()
    val refresh = items.loadState.source.refresh
    val hasItems = items.itemSnapshotList.items.isNotEmpty()
    LaunchedEffect(pager, connection, refresh, hasItems) {
        if (MangaXPreferencesConfig.mCopyToken.isNotEmpty() && pager.shouldRetry(connection, refresh, hasItems)) {
            items.retry()
        }
    }
    return items
}

private fun LazyPagingItems<MangaAdapterBean>?.shelfState() =
    bookshelfLoadState(this?.itemSnapshotList?.items?.isNotEmpty() == true, this?.loadState?.source)

// 筛选本身只展示已加载的匹配项，继续加载时再把新增匹配项纳入同一个顺序。
internal fun reversibleShelfSource(
    sourceOrder: String?,
    order: String,
    filtered: Boolean,
    complete: Boolean,
): String? = sourceOrder?.takeIf { (filtered || complete) && it.isOppositeOrderOf(order) }

private fun LazyPagingItems<MangaAdapterBean>.reversibleSource(
    order: String,
    filtered: Boolean,
): String? =
    reversibleShelfSource(
        itemSnapshotList.items.firstOrNull()?.sourceOrder,
        order,
        filtered,
        itemSnapshotList.isFullyLoaded(loadState.source),
    )

@Composable
fun BookshelfRoute(
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
    onSearch: () -> Unit,
    /** 顶栏头像按钮：与主页同款，点击仍打开侧滑栏（登录功能还没迁移） */
    avatar: android.graphics.drawable.Drawable? = null,
    onAvatarClick: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    /** 顶栏的下载入口 */
    onOpenDownload: () -> Unit = {},
    /** 顶栏的历史入口 */
    onOpenHistory: () -> Unit = {},
    /** 登录态由外壳按账号对象传入（token 可能残留，不能只看 token） */
    isLoggedIn: Boolean = false,
    readingAccount: String = MangaXPreferencesConfig.mCopyName,
    recent: @Composable (isNovel: Boolean) -> Unit = {},
    retopRequest: Int = 0,
    active: Boolean = true,
) {
    val vm: BookshelfViewModel = koinViewModel()
    val context = LocalContext.current

    // 标签页与排序都要跨返回/重建保留
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableStateOf(BookshelfSort.UPDATED) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    // 漫画与轻小说筛选各自按账号保存：切标签保留，换账号自动重置为全部
    var comicFilter by rememberSaveable(readingAccount) { mutableStateOf(BookshelfFilter.ALL) }
    var novelFilter by rememberSaveable(readingAccount) { mutableStateOf(BookshelfFilter.ALL) }
    var comicGroup by remember(readingAccount, isLoggedIn) { mutableStateOf<BookshelfGroupSelection>(BookshelfGroupSelection.All) }
    var novelGroup by remember(readingAccount, isLoggedIn) { mutableStateOf<BookshelfGroupSelection>(BookshelfGroupSelection.All) }
    var managingGroups by remember(readingAccount, isLoggedIn) { mutableStateOf(false) }
    val controller = vm.groupController
    val snackbar = remember { SnackbarHostState() }
    val undoOffer = controller.pendingUndo
    val undoMessage =
        stringResource(
            if (undoOffer?.undo is BookshelfGroupUndo.Deleted) R.string.bookshelf_groups_deleted else R.string.bookshelf_groups_removed,
        )
    val undoLabel = stringResource(R.string.bookshelf_groups_undo)
    DisposableEffect(active, tabIndex, readingAccount, isLoggedIn) {
        onDispose { controller.clearUndo() }
    }
    LaunchedEffect(undoOffer, active, managingGroups) {
        if (undoOffer != null && active && !managingGroups) {
            val result = snackbar.showSnackbar(undoMessage, undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) {
                controller.undo(undoOffer)
            } else if (controller.pendingUndo === undoOffer) {
                controller.clearUndo()
            }
        }
    }
    val annotationsController = vm.annotationsController
    val annotationState by annotationsController.state.collectAsState()
    LaunchedEffect(isLoggedIn, readingAccount) {
        annotationsController.setAccount(readingAccount.takeIf { isLoggedIn })
    }
    val annotations = annotationState.takeIf { isLoggedIn && it.account == readingAccount }
    val annotationReady = annotations?.load == AnnotationLoad.READY
    LaunchedEffect(annotations?.session, annotations?.load) {
        if (annotations?.load == AnnotationLoad.FAILED) {
            toast(context.getString(R.string.bookshelf_annotations_read_failed))
        }
    }
    var comicTag by rememberSaveable(readingAccount) { mutableStateOf<String?>(null) }
    var novelTag by rememberSaveable(readingAccount) { mutableStateOf<String?>(null) }
    val requestedTag = if (tabIndex == 0) comicTag else novelTag
    val currentTag =
        remember(requestedTag, annotationReady, annotations?.tagOptions) {
            requestedTag?.takeIf { tag ->
                annotationReady && annotations.tagOptions.any { it.equals(tag, ignoreCase = true) }
            }
        }
    LaunchedEffect(annotationReady, requestedTag, currentTag) {
        if (annotationReady && requestedTag != null && currentTag == null) {
            if (tabIndex == 0) comicTag = null else novelTag = null
        }
    }
    var tagPicker by remember(readingAccount, isLoggedIn, tabIndex) { mutableStateOf(false) }
    LaunchedEffect(active) { if (!active) tagPicker = false }
    var editor by remember(readingAccount, isLoggedIn, tabIndex) { mutableStateOf<AnnotationEditor?>(null) }
    var submittedRevision by remember(editor) { mutableStateOf<Long?>(null) }
    val groups = controller.groups?.takeIf { isLoggedIn && readingAccount.isNotBlank() && controller.account == readingAccount }

    fun effectiveGroup(selection: BookshelfGroupSelection): BookshelfGroupSelection =
        if (selection is BookshelfGroupSelection.Group && groups?.groups?.none { it.id == selection.id } != false) {
            BookshelfGroupSelection.All
        } else if (groups == null) {
            BookshelfGroupSelection.All
        } else {
            selection
        }
    val comicSelection = effectiveGroup(comicGroup)
    val novelSelection = effectiveGroup(novelGroup)
    val currentSelection = if (tabIndex == 0) comicSelection else novelSelection
    val failure = controller.failureCount
    LaunchedEffect(failure) {
        if (failure > 0) toast(context.getString(R.string.bookshelf_groups_failed))
    }
    val comicGridState = rememberSaveable(isLoggedIn, readingAccount, saver = LazyGridState.Saver) { LazyGridState() }
    val novelGridState = rememberSaveable(isLoggedIn, readingAccount, saver = LazyGridState.Saver) { LazyGridState() }

    // 请求号直接分发给当前可见标签的网格；切换标签不改变请求号，不会重放回顶
    val currentGrid = if (tabIndex == 0) comicGridState else novelGridState
    RetopOnRequest(retopRequest, currentGrid)

    // 同账号换序保留分页展示器，退出或换账号则立即撤下旧内容。
    val order = sort.order(ascending)
    val pages = vm.pages?.takeIf { isLoggedIn && it.account == readingAccount }
    val connection by DownloadNetwork.activeConnection.collectAsState()
    val activeConnection = if (active) connection else null
    val comicItems = collectBookshelf(pages?.comic, activeConnection.takeIf { tabIndex == 0 })
    val novelItems = collectBookshelf(pages?.novel, activeConnection.takeIf { tabIndex == 1 })
    val currentPager = if (tabIndex == 0) pages?.comic else pages?.novel
    val currentItems = if (tabIndex == 0) comicItems else novelItems
    val comicState = comicItems.shelfState()
    val novelState = novelItems.shelfState()
    val currentState = if (tabIndex == 0) comicState else novelState
    val comicAppliedFilter = if (isLoggedIn) comicFilter else BookshelfFilter.ALL
    val novelAppliedFilter = if (isLoggedIn) novelFilter else BookshelfFilter.ALL
    val currentFilter = if (tabIndex == 0) comicAppliedFilter else novelAppliedFilter
    val selectionUi =
        remember(active, isLoggedIn, readingAccount, tabIndex, sort, ascending, currentFilter, currentSelection, currentTag) {
            BookshelfSelectionUiState()
        }
    val selecting = active && isLoggedIn && selectionUi.selection.active

    fun updateSelection(next: BookshelfSelectionState) {
        if (!selectionUi.selection.active && next.active) {
            selectionUi.session = Any()
            selectionUi.available = emptySet()
        } else if (!next.active) {
            selectionUi.session = null
            selectionUi.saving = false
            selectionUi.available = emptySet()
            selectionUi.pickingKeys = null
            selectionUi.confirmRemove = false
        }
        selectionUi.selection = next
    }

    fun toggleSelection(key: String) {
        if (selectionUi.saving) return
        if (!selectionUi.selection.active) {
            updateSelection(BookshelfSelectionState(setOf(key)))
        } else if (selectionUi.available.isNotEmpty()) {
            updateSelection(selectionUi.selection.toggle(key, selectionUi.available))
        }
    }

    fun updateAvailable(keys: Set<String>) {
        selectionUi.available = keys
        val next = selectionUi.selection.reconcile(keys)
        if (!next.active) {
            updateSelection(next)
        } else {
            selectionUi.selection = next
        }
    }
    BackHandler(enabled = selecting) { updateSelection(BookshelfSelectionState()) }

    fun submit(change: BookshelfGroupChange) {
        val session = selectionUi.session ?: return
        if (!selecting || groups == null || selectionUi.saving) return
        selectionUi.saving = true
        controller.change(readingAccount, change) { success ->
            if (selectionUi.session === session) {
                selectionUi.saving = false
                if (success) updateSelection(BookshelfSelectionState())
            }
        }
    }

    LaunchedEffect(isLoggedIn, readingAccount) {
        vm.ensureLoaded(isLoggedIn, readingAccount, order)
    }

    val filtered = currentFilter != BookshelfFilter.ALL || currentSelection != BookshelfGroupSelection.All || currentTag != null

    // 筛选后的下标不代表服务器偏移。另一标签在变为可见时再决定是否需要请求。
    fun requestOffset() = if (filtered) 0 else currentGrid.firstVisibleItemIndex

    LaunchedEffect(active, currentPager, currentItems, order, filtered) {
        if (!active || currentPager == null || currentItems == null) return@LaunchedEffect
        if (currentItems.itemCount == 0 && currentItems.itemSnapshotList.isFullyLoaded(currentItems.loadState.source)) return@LaunchedEffect
        val reusable = currentItems.reversibleSource(order, filtered)
        if (currentPager.requestOrder(order, requestOffset(), reusable)) {
            currentPager.startUserRefresh(DownloadNetwork.activeConnection.value)
        }
    }

    fun retainShelfPositions() {
        comicGridState.retainVisiblePosition()
        novelGridState.retainVisiblePosition()
    }

    fun selectGroup(group: BookshelfGroupSelection) {
        if (group == currentSelection) return
        currentGrid.retainVisiblePosition()
        if (tabIndex == 0) comicGroup = group else novelGroup = group
    }

    fun selectTag(tag: String?) {
        if (tag == currentTag) return
        currentGrid.retainVisiblePosition()
        if (tabIndex == 0) comicTag = tag else novelTag = tag
    }

    fun canPullRefresh(): Boolean {
        if (!isLoggedIn || MangaXPreferencesConfig.mCopyToken.isEmpty()) {
            toast(context.getString(R.string.bookshelf_identity_expired))
            return false
        }
        return true
    }

    fun startPullRefresh(): Boolean {
        if (!active || currentPager == null || currentItems == null || !canPullRefresh()) return false
        currentPager.startUserRefresh(DownloadNetwork.activeConnection.value)
        // 本地反向后手动刷新以屏幕上的方向为准，新增条目可能使书架重新变成多页。
        if (!currentPager.requestOrder(order, requestOffset())) currentItems.refresh()
        return true
    }

    val refreshState = currentItems?.loadState?.source?.refresh
    LaunchedEffect(currentItems, refreshState, currentState, active, managingGroups, undoOffer) {
        if (!active || managingGroups || undoOffer != null || currentItems == null) return@LaunchedEffect
        if (currentState != BookshelfLoadState.CONTENT || refreshState !is LoadState.Error) return@LaunchedEffect
        if (currentPager?.takeRefreshFailure() != true) return@LaunchedEffect
        val result =
            snackbar.showSnackbar(
                context.getString(R.string.bookshelf_refresh_failed),
                context.getString(R.string.bookshelf_filter_retry),
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed && currentItems.loadState.source.refresh == refreshState && canPullRefresh()) {
            currentPager.startUserRefresh(DownloadNetwork.activeConnection.value)
            currentItems.retry()
        }
    }

    val canRemoveFromGroup =
        if (selecting) {
            val selectedKeys = selectionUi.selection.keys
            remember(selectedKeys, groups) { selectedKeys.any { groups?.assignments?.containsKey(it) == true } }
        } else {
            false
        }
    val selectionBar: @Composable () -> Unit = {
        BookshelfSelectionBar(
            count = selectionUi.selection.keys.size,
            busy = selectionUi.saving || selectionUi.available.isEmpty(),
            canMove = groups != null,
            canRemoveFromGroup = canRemoveFromGroup,
            canAnnotate = annotationReady && !annotations.saving,
            onAnnotation = {
                val selected = selectionUi.selection.keys
                if (annotationReady && selected.isNotEmpty() && selected.all { it in selectionUi.available }) {
                    editor = AnnotationEditor(annotations.session, selected, selectionUi.session)
                }
            },
            onClose = { updateSelection(BookshelfSelectionState()) },
            onSelectAll = { updateSelection(selectionUi.selection.selectAll(selectionUi.available)) },
            onInvert = { updateSelection(selectionUi.selection.invert(selectionUi.available)) },
            onMove = {
                if (groups != null) {
                    selectionUi.pickingKeys = selectionUi.selection.keys intersect selectionUi.available
                }
            },
            onRemoveFromGroup = { selectionUi.confirmRemove = true },
        )
    }
    BookshelfScreen(
        snackbarHostState = snackbar,
        tabIndex = tabIndex,
        onTabSelect = { tabIndex = it },
        sort = sort,
        ascending = ascending,
        onSortSelect = {
            if (sort != it) {
                retainShelfPositions()
                sort = it
            }
        },
        onToggleDirection = {
            retainShelfPositions()
            ascending = !ascending
        },
        selectionBar = if (selecting) selectionBar else null,
        filter = if (tabIndex == 0) comicAppliedFilter else novelAppliedFilter,
        onFilterSelect = { filter ->
            if (currentFilter != filter) {
                currentGrid.retainVisiblePosition()
                if (tabIndex == 0) comicFilter = filter else novelFilter = filter
            }
        },
        onTagFilter =
            if (annotationReady || annotations?.load == AnnotationLoad.FAILED) {
                {
                    if (annotationReady) tagPicker = true else annotationsController.retryLoad()
                }
            } else {
                null
            },
        tagFiltered = currentTag != null,
        tagReadFailed = annotations?.load == AnnotationLoad.FAILED,
        groupButton = {
            if (groups != null) {
                BookshelfGroupSelector(
                    groups = groups,
                    selection = currentSelection,
                    onSelect = ::selectGroup,
                    onManage = {
                        controller.clearUndo()
                        managingGroups = true
                    },
                )
            } else if (readingAccount.isNotBlank() && failure > 0) {
                TextButton(onClick = { controller.retry() }) { Text(stringResource(R.string.bookshelf_filter_retry)) }
            }
        },
        groupLabel = {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (groups != null && currentSelection != BookshelfGroupSelection.All) {
                    val label =
                        when (currentSelection) {
                            BookshelfGroupSelection.All -> ""
                            BookshelfGroupSelection.Ungrouped -> stringResource(R.string.bookshelf_groups_ungrouped)
                            is BookshelfGroupSelection.Group ->
                                groups.groups
                                    .firstOrNull { it.id == currentSelection.id }
                                    ?.name
                                    .orEmpty()
                        }
                    BookshelfActiveFilterChip(
                        stringResource(R.string.bookshelf_groups_selected, label),
                        stringResource(R.string.bookshelf_groups_clear),
                    ) { selectGroup(BookshelfGroupSelection.All) }
                }
                if (currentTag != null) {
                    BookshelfActiveFilterChip(
                        stringResource(R.string.bookshelf_annotations_selected, currentTag),
                        stringResource(R.string.bookshelf_annotations_clear),
                    ) { selectTag(null) }
                }
            }
        },
        isComicTab = tabIndex == 0,
        recent = { recent(tabIndex == 1) },
        isEmpty = currentState == BookshelfLoadState.EMPTY,
        isError = currentState == BookshelfLoadState.ERROR,
        isLoggedIn = isLoggedIn,
        onRetry = { if (canPullRefresh()) currentItems?.retry() },
        onSearch = onSearch,
        avatar = avatar,
        onAvatarClick = onAvatarClick,
        onOpenSettings = onOpenSettings,
        onOpenDownload = onOpenDownload,
        onOpenHistory = onOpenHistory,
        comicContent = {
            BookshelfList(
                isComic = true,
                active = active && tabIndex == 0,
                items = comicItems,
                gridState = comicGridState,
                localReadNames = vm.mLocalReadNames,
                order = order,
                filter = comicAppliedFilter,
                groups = groups,
                groupSelection = comicSelection,
                annotations = annotations?.annotations.orEmpty(),
                tag = comicTag.takeIf { annotationReady },
                selecting = selecting && tabIndex == 0,
                selection = selectionUi.selection,
                selectionEnabled = active && tabIndex == 0 && isLoggedIn && !selectionUi.saving,
                onToggle = ::toggleSelection,
                onAvailable = ::updateAvailable,
                readingAccount = readingAccount,
                isLoggedIn = isLoggedIn,
                showInitialLoading = comicState == BookshelfLoadState.LOADING,
                showFilterState = isLoggedIn && comicState == BookshelfLoadState.CONTENT,
                onPullRefresh = ::startPullRefresh,
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
        novelContent = {
            BookshelfList(
                isComic = false,
                active = active && tabIndex == 1,
                items = novelItems,
                gridState = novelGridState,
                localReadNames = vm.mLocalReadNames,
                order = order,
                filter = novelAppliedFilter,
                groups = groups,
                groupSelection = novelSelection,
                annotations = annotations?.annotations.orEmpty(),
                tag = novelTag.takeIf { annotationReady },
                selecting = selecting && tabIndex == 1,
                selection = selectionUi.selection,
                selectionEnabled = active && tabIndex == 1 && isLoggedIn && !selectionUi.saving,
                onToggle = ::toggleSelection,
                onAvailable = ::updateAvailable,
                readingAccount = readingAccount,
                isLoggedIn = isLoggedIn,
                showInitialLoading = novelState == BookshelfLoadState.LOADING,
                showFilterState = isLoggedIn && novelState == BookshelfLoadState.CONTENT,
                onPullRefresh = ::startPullRefresh,
                onComicInfo = onComicInfo,
                onNovelInfo = onNovelInfo,
            )
        },
    )
    if (active && groups != null && managingGroups) {
        BookshelfGroupManager(groups.groups, { managingGroups = false }) { change ->
            controller.change(readingAccount, change) { success ->
                if (success && change is BookshelfGroupChange.Delete) managingGroups = false
            }
        }
    }
    val keys = selectionUi.pickingKeys
    val validPicked = keys?.let { it intersect selectionUi.available intersect selectionUi.selection.keys }
    LaunchedEffect(validPicked) {
        if (keys != null && validPicked.isNullOrEmpty()) selectionUi.pickingKeys = null
    }
    if (selecting && groups != null && !validPicked.isNullOrEmpty()) {
        BookshelfGroupPicker(
            groups = groups.groups,
            currentGroupId = validPicked.singleOrNull()?.let { groups.assignments[it] },
            onDismiss = { selectionUi.pickingKeys = null },
            onAssign = { id ->
                val valid = validPicked intersect selectionUi.available intersect selectionUi.selection.keys
                if (id == null && valid.size > 1) {
                    selectionUi.confirmRemove = true
                } else if (valid.isNotEmpty()) {
                    submit(BookshelfGroupChange.Assign(valid, id))
                }
                selectionUi.pickingKeys = null
            },
            onCreateAndAssign = { name ->
                val valid = validPicked intersect selectionUi.available intersect selectionUi.selection.keys
                if (valid.isNotEmpty()) submit(BookshelfGroupChange.Create(name, valid))
                selectionUi.pickingKeys = null
            },
        )
    }
    if (selecting && selectionUi.confirmRemove) {
        AlertDialog(
            onDismissRequest = { selectionUi.confirmRemove = false },
            text = { Text(stringResource(R.string.bookshelf_selection_confirm_remove, selectionUi.selection.keys.size)) },
            confirmButton = {
                TextButton(onClick = {
                    selectionUi.confirmRemove = false
                    val valid = selectionUi.selection.keys intersect selectionUi.available
                    if (valid.isNotEmpty()) submit(BookshelfGroupChange.Assign(valid, null))
                }) { Text(stringResource(R.string.bookshelf_selection_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { selectionUi.confirmRemove = false }) { Text(stringResource(R.string.bookshelf_selection_cancel)) }
            },
        )
    }
    val editing = editor
    val validEditor =
        editing != null && active && selecting && annotationReady &&
            annotations.session == editing.session && selectionUi.session === editing.selectionSession &&
            selectionUi.selection.keys == editing.keys && editing.keys.all { it in selectionUi.available }
    LaunchedEffect(editing, validEditor) {
        if (editing != null && !validEditor) editor = null
    }
    LaunchedEffect(editing, annotations?.revision, annotations?.saving, annotations?.failure) {
        if (editing != null && submittedRevision != null && annotations != null &&
            annotations.session == editing.session && !annotations.saving && annotations.failure == null &&
            annotations.revision != submittedRevision
        ) {
            if (selectionUi.session === editing.selectionSession && selectionUi.selection.keys == editing.keys) {
                updateSelection(BookshelfSelectionState())
            }
            editor = null
        }
    }
    if (validEditor) {
        val dismiss = { editor = null }

        fun canSubmit(): Boolean =
            active && selectionUi.session === editing.selectionSession && selectionUi.selection.keys == editing.keys &&
                editing.keys.all { it in selectionUi.available } &&
                annotationsController.state.value.session == editing.session
        val single = editing.keys.singleOrNull()
        if (single != null) {
            BookshelfAnnotationDialog(
                initial = annotations.annotations[single] ?: BookshelfAnnotation(),
                options = annotations.tagOptions,
                onDismiss = dismiss,
                busy = annotations.saving,
                failure = annotations.failure.takeIf { submittedRevision != null },
                onSave = {
                    if (canSubmit()) {
                        submittedRevision = annotations.revision
                        annotationsController.edit(editing.session, single, it)
                    }
                },
            )
        } else {
            BookshelfAnnotationBatchDialog(
                options = annotations.tagOptions,
                onDismiss = dismiss,
                busy = annotations.saving,
                failure = annotations.failure.takeIf { submittedRevision != null },
                onApply = { tags, action ->
                    if (canSubmit()) {
                        submittedRevision = annotations.revision
                        annotationsController.tags(editing.session, editing.keys, tags, action)
                    }
                },
            )
        }
    }
    if (active && tagPicker && annotationReady) {
        BookshelfAnnotationFilterDialog(
            options = annotations.tagOptions,
            selected = currentTag,
            onDismiss = { tagPicker = false },
            onSelect = {
                selectTag(it)
                tagPicker = false
            },
        )
    }
}

private class BookshelfSelectionUiState {
    var selection by mutableStateOf(BookshelfSelectionState())
    var available by mutableStateOf(emptySet<String>())
    var pickingKeys by mutableStateOf<Set<String>?>(null)
    var confirmRemove by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var session: Any? = null
}

private data class AnnotationEditor(
    val session: Long,
    val keys: Set<String>,
    val selectionSession: Any?,
)

private data class BookshelfFilterKey(
    val filter: BookshelfFilter,
    val group: BookshelfGroupSelection,
    val tag: String?,
)

/**
 * 仅在首次订阅或新出现当前候选内同类型已完成任务时发出重扫信号。
 * 复用上一份不可变队列快照比较任务字段，不在主线程复制完成项集合；
 * 清理队列只会移除记录，不视为新完成项。
 */
private fun completedQueueChanges(
    kind: DownloadKind,
    candidates: Collection<String>,
): Flow<Unit> =
    flow {
        var previous: Map<String, DownloadQueueItem>? = null
        DownloadQueue.items.collect { queue ->
            val oldQueue = previous
            previous = queue
            val shouldScan =
                if (oldQueue == null) {
                    true
                } else {
                    queue.any { (taskKey, task) ->
                        task.kind == kind &&
                            task.status == DownloadStatus.COMPLETED &&
                            task.bookKey in candidates &&
                            oldQueue[taskKey].let { oldTask ->
                                oldTask == null ||
                                    oldTask.status != task.status ||
                                    oldTask.enqueuedAt != task.enqueuedAt ||
                                    oldTask.bookKey != task.bookKey
                            }
                    }
                }
            if (shouldScan) emit(Unit)
        }
    }.flowOn(Dispatchers.Default).conflate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookshelfList(
    isComic: Boolean,
    active: Boolean,
    items: LazyPagingItems<MangaAdapterBean>?,
    gridState: LazyGridState,
    localReadNames: Map<String, String>,
    order: String,
    filter: BookshelfFilter,
    groups: BookshelfGroups?,
    groupSelection: BookshelfGroupSelection,
    annotations: Map<String, BookshelfAnnotation>,
    tag: String?,
    selecting: Boolean,
    selection: BookshelfSelectionState,
    selectionEnabled: Boolean,
    onToggle: (String) -> Unit,
    onAvailable: (Set<String>) -> Unit,
    readingAccount: String,
    isLoggedIn: Boolean,
    showInitialLoading: Boolean,
    showFilterState: Boolean,
    onPullRefresh: () -> Boolean,
    onComicInfo: (name: String, pathword: String) -> Unit,
    onNovelInfo: (name: String, pathword: String) -> Unit,
) {
    if (items == null) {
        LaunchedEffect(selecting) {
            if (selecting) onAvailable(emptySet())
        }
        if (isLoggedIn && showInitialLoading) {
            LoadingSkeletonGrid(grid = WorkView.Bookshelf.grid)
        } else {
            Box(modifier = Modifier.fillMaxSize())
        }
        return
    }
    val filtered = filter != BookshelfFilter.ALL || groupSelection != BookshelfGroupSelection.All || tag != null

    val context = LocalContext.current
    var userRefreshing by remember(items) { mutableStateOf(false) }
    val downloadedActive = shouldScanDownloads(active, isLoggedIn, filter)
    var downloadedState by remember(items, isLoggedIn, readingAccount, isComic) {
        mutableStateOf(DownloadedFilterState())
    }
    var scanRetry by remember(items, readingAccount, isComic) { mutableIntStateOf(0) }
    if (downloadedActive) {
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(items, isComic, readingAccount, isLoggedIn, lifecycleOwner, scanRetry) {
            val kind = if (isComic) DownloadKind.COMIC else DownloadKind.NOVEL
            val candidatesFlow =
                snapshotFlow {
                    bookshelfDownloadCandidates(items.itemSnapshotList.items, isComic)
                }
            val refreshRescans =
                snapshotFlow { userRefreshing }
                    .drop(1)
                    .filter { !it }
                    .map { Unit }
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                collectDownloadScans(
                    candidatesFlow,
                    triggers = { candidates -> merge(completedQueueChanges(kind, candidates), refreshRescans) },
                ) { candidates ->
                    if (candidates.isEmpty()) {
                        downloadedState =
                            DownloadedFilterState(
                                matchedKeys = emptySet(),
                                hasResult = true,
                                scanning = false,
                            )
                        return@collectDownloadScans
                    }
                    downloadedState = downloadedState.start()
                    val matchedKeys =
                        try {
                            if (isComic) {
                                ComicDownloadStore.downloadedBookKeys(context, candidates)
                            } else {
                                NovelDownloadStore.downloadedBookKeys(context, candidates)
                            }
                        } catch (cancelled: CancellationException) {
                            downloadedState = downloadedState.cancel()
                            throw cancelled
                        } catch (_: Exception) {
                            downloadedState = downloadedState.fail()
                            return@collectDownloadScans
                        }
                    downloadedState =
                        downloadedState.complete(matchedKeys)
                }
            }
        }
    }
    val downloadPending =
        filter == BookshelfFilter.DOWNLOADED &&
            downloadedState.pending

    // 筛选只按已加载快照重算；全部模式仍沿用原 Paging 索引访问与占位
    val candidates: List<MangaAdapterBean> =
        when (filter) {
            BookshelfFilter.ALL ->
                if (!filtered) emptyList() else items.itemSnapshotList.items
            BookshelfFilter.DOWNLOADED -> {
                val snapshotItems = items.itemSnapshotList.items
                val downloadedKeys = downloadedState.matchedKeys
                remember(snapshotItems, isComic, downloadedKeys) {
                    filterDownloadedBookshelfItems(snapshotItems, isComic, downloadedKeys)
                }
            }
            else -> {
                val snapshotItems = items.itemSnapshotList.items
                remember(snapshotItems, filter, localReadNames, isLoggedIn) {
                    snapshotItems.filter { item ->
                        val state =
                            classifyBookshelfReadState(
                                item = item,
                                localReadNames = localReadNames,
                                loggedIn = isLoggedIn,
                            )
                        filter.matches(state)
                    }
                }
            }
        }
    val matches =
        remember(candidates, groupSelection, groups, annotations, tag) {
            val grouped =
                if (groupSelection == BookshelfGroupSelection.All || groups == null) {
                    candidates
                } else {
                    candidates.filter { matchesBookshelfGroup(bookshelfLocalKey(it), groupSelection, groups) }
                }
            filterBookshelfAnnotationTag(grouped, annotations, tag)
        }
    val snapshot = items.itemSnapshotList
    val sourceOrder = snapshot.items.firstOrNull()?.sourceOrder
    val complete = snapshot.isFullyLoaded(items.loadState.source)
    // 刷新或切换排序字段时先维持屏幕上的方向，新一批数据自带源顺序。
    var wasReversed by remember(items, sourceOrder, filtered) { mutableStateOf(false) }
    val reverse = sourceOrder != order && (reversibleShelfSource(sourceOrder, order, filtered, complete) != null || wasReversed)
    val reversedItems = remember(snapshot.items, reverse) { if (reverse) snapshot.items.asReversed() else null }
    val filteredItems = remember(matches, reverse) { if (reverse) matches.asReversed() else matches }
    val visibleSubset = filteredItems.takeIf { filtered }
    val filterKey = if (filtered) BookshelfFilterKey(filter, groupSelection, tag) else null
    val filterAnchor = remember(gridState, items) { BookshelfFilterAnchor(visibleSubset, filterKey) }
    var lastSourceOrder by remember(items) { mutableStateOf(sourceOrder) }
    SideEffect {
        wasReversed = reverse
        val position =
            filterAnchor.update(
                firstVisible = gridState.firstVisibleItemIndex,
                placeholdersBefore = snapshot.placeholdersBefore,
                loaded = reversedItems ?: snapshot.items,
                filtered = visibleSubset,
                filterKey = filterKey,
                filterPending = downloadPending,
            )
        if (position != null) {
            gridState.requestScrollToItem(position, gridState.firstVisibleItemScrollOffset)
        } else if (lastSourceOrder != null && sourceOrder != null && lastSourceOrder != sourceOrder) {
            gridState.retainVisiblePosition()
        }
        lastSourceOrder = sourceOrder
    }
    val availableKeys =
        if (selecting) {
            val loaded =
                if (!filtered) {
                    items.itemSnapshotList.items
                } else {
                    filteredItems
                }
            remember(loaded) { bookshelfSelectionKeys(loaded, ::bookshelfLocalKey) }
        } else {
            emptySet()
        }
    LaunchedEffect(selecting, availableKeys) {
        if (selecting) onAvailable(availableKeys)
    }
    val onItemClick = if (isComic) onComicInfo else onNovelInfo

    val changingOrder =
        active && !userRefreshing && sourceOrder != null && sourceOrder != order && items.loadState.refresh is LoadState.Loading

    // 只有"用户下拉"才显示顶部指示器：下拉时调用 items.refresh() 保留现有列表（无白屏闪烁），
    // 等待 loadState.refresh 真正经历 Loading 并完成后再收起，同时保证最短显示时长让用户看到反馈。
    LaunchedEffect(items, userRefreshing) {
        if (!userRefreshing) return@LaunchedEffect
        val startMs = SystemClock.elapsedRealtime()
        withTimeoutOrNull(1200L) {
            snapshotFlow { items.loadState.refresh }.first { it is LoadState.Loading }
        }
        if (items.loadState.refresh is LoadState.Loading) {
            withTimeoutOrNull(15000L) {
                snapshotFlow { items.loadState.refresh }.first { it !is LoadState.Loading }
            }
        }
        val remain = 450L - (SystemClock.elapsedRealtime() - startMs)
        if (remain > 0L) delay(remain)
        userRefreshing = false
    }
    PullToRefreshBox(
        isRefreshing = userRefreshing,
        onRefresh = {
            if (!active || userRefreshing || items.loadState.refresh is LoadState.Loading || !onPullRefresh()) return@PullToRefreshBox
            userRefreshing = true
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        if (showInitialLoading && items.itemCount == 0 && items.loadState.refresh is LoadState.Loading) {
            LoadingSkeletonGrid(grid = WorkView.Bookshelf.grid)
            return@PullToRefreshBox
        }
        BrowseGridContainer(waiting = changingOrder) {
            LazyVerticalGrid(
                columns = rememberWorkGridCells(WorkView.Bookshelf.grid),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = POSTER_GRID_HORIZONTAL_PADDING_DP.dp),
                verticalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(POSTER_GRID_SPACING_DP.dp),
            ) {
                val shown = visibleSubset ?: reversedItems
                items(
                    count = shown?.size ?: snapshot.size,
                    key = { index -> (shown?.get(index) ?: snapshot[index])?.let(::bookshelfItemKey) ?: "shelf-placeholder-$index" },
                ) { index ->
                    val item = shown?.get(index) ?: if (active && snapshot === items.itemSnapshotList) items[index] else snapshot[index]
                    if (item != null) {
                        BookshelfGridItem(
                            item = item,
                            annotations = annotations,
                            localReadNames = localReadNames,
                            loggedIn = isLoggedIn,
                            onOpen = onItemClick,
                            selectionEnabled = selectionEnabled,
                            selecting = selecting,
                            selection = selection,
                            onToggle = onToggle,
                        )
                    } else {
                        BookshelfPlaceholder(items)
                    }
                }
                if (!filtered) {
                    item(span = { GridItemSpan(maxLineSpan) }) { BookshelfFooter(items) }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        BookshelfFilterFooter(
                            items = items,
                            reverse = reverse,
                            filteredItemCount = filteredItems.size,
                            showFilterState = showFilterState,
                            downloadPending = downloadPending,
                            downloadFailed = downloadedState.failed && filter == BookshelfFilter.DOWNLOADED,
                            onDownloadRetry = { scanRetry++ },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookshelfGridItem(
    item: MangaAdapterBean,
    annotations: Map<String, BookshelfAnnotation>,
    localReadNames: Map<String, String>,
    loggedIn: Boolean,
    onOpen: (name: String, pathword: String) -> Unit,
    selectionEnabled: Boolean,
    selecting: Boolean,
    selection: BookshelfSelectionState,
    onToggle: (String) -> Unit,
) {
    val key = bookshelfLocalKey(item)
    val annotation = key?.let(annotations::get)
    BookshelfItem(
        item = item,
        annotation = annotation,
        readName = bookshelfReadName(item, localReadNames),
        loggedIn = loggedIn,
        onLongClick = if (selectionEnabled) key?.let { { onToggle(it) } } else null,
        selectionMode = selecting,
        isSelected = selecting && key != null && key in selection.keys,
    ) {
        if (selecting) {
            if (selectionEnabled && key != null) onToggle(key)
        } else {
            openDetail(onOpen, item.mName.orEmpty(), item.mPathword.orEmpty())
        }
    }
}

/**
 * 与 [BookshelfCard] 等高的占位卡片。
 *
 * 空槽高度和真实卡片一致才能避免网格一次性组合全部占位、连续触发 Prepend。
 * 向前加载失败时在占位中央给出重试按钮。
 */
@Composable
private fun BookshelfPlaceholder(
    items: LazyPagingItems<MangaAdapterBean>,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (WorkView.Bookshelf.grid) WorkGridPlaceholder() else WorkListCardPlaceholder()
        if (items.loadState.prepend is LoadState.Error) {
            BrowsePageRetry { items.retry() }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                strokeWidth = dimensionResource(baseR.dimen.base_dp3),
            )
        }
    }
}

@Composable
private fun bookshelfMatchedSp(
    @DimenRes id: Int,
): TextUnit = resourceTextSize(id)

/** 书架卡片：未登录没有「已读」信息，角标一律不显示；登录后读过最新话的也不显示 */
@Composable
private fun BookshelfItem(
    item: MangaAdapterBean,
    annotation: BookshelfAnnotation?,
    readName: String,
    loggedIn: Boolean,
    onLongClick: (() -> Unit)?,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    // NEW = 「读过、但还没读到最新那一卷 / 话」。
    // 本地进度优先：阅读器写进本地章节表后角标立刻消失，不必等下一次拉收藏列表。
    // 阅读名由 bookshelfReadName 统一合并，登录态由上层一次传入，避免逐项读取全局状态。
    val latest = item.mLastChapterName.orEmpty()
    val showNew = showUpdateBadge(loggedIn, latest, readName)
    val chapterUpdate =
        if (showNew) {
            val isComic = item.mIsComic == true
            val pathword = item.mPathword.orEmpty()
            // 仅在显示角标时按条目身份与目录修订号缓存，宽屏并排详情切换条目时不会复用旧结果。
            remember(isComic, pathword, latest, readName, ChapterUpdateIndex.revision) {
                val catalogCount = ChapterUpdateIndex.count(isComic, pathword, latest, readName)
                if (catalogCount != null) {
                    catalogCount to false
                } else {
                    // 目录数量缺失时只计算一次编号差，并标记为估算值。
                    bookshelfNumberGap(latest, readName)?.let { gap -> gap to true }
                }
            }
        } else {
            // 不显示角标时不读取目录，也不比较编号。
            null
        }
    BookshelfCard(
        state =
            BookshelfCardUiState(
                name = item.mName.orEmpty(),
                time = item.mDatetimeUpdated.orEmpty(),
                cover = item.mCover.orEmpty(),
                author = item.author,
                showNew = showNew,
                updateCount = chapterUpdate?.first,
                isEstimated = chapterUpdate?.second == true,
                hasNote = annotation?.note?.isNotEmpty() == true,
                hasTags = annotation?.tags?.isNotEmpty() == true,
                readName = readName,
                latest = latest,
            ),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        onLongClick = onLongClick,
        selectionMode = selectionMode,
        isSelected = isSelected,
        grid = WorkView.Bookshelf.grid,
    )
}

/** 分页页脚：加载中转圈 / 失败重试；没有加载中或失败时什么都不画 */
@Composable
private fun BookshelfFooter(items: LazyPagingItems<MangaAdapterBean>) {
    val append = items.loadState.append
    if (append !is LoadState.Loading && append !is LoadState.Error) return
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
        contentAlignment = Alignment.Center,
    ) {
        when (append) {
            is LoadState.Loading ->
                CircularProgressIndicator(
                    modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
                )
            is LoadState.Error ->
                BrowsePageRetry { items.retry() }
        }
    }
}

/**
 * 点击分页入口时重新读取最新快照与总数并校验加载状态，避免闭包持有旧下标与刷新竞态。
 */
private fun LazyPagingItems<MangaAdapterBean>.loadAdjacentPage(previous: Boolean): Boolean {
    val loadState = loadState
    if (loadState.refresh is LoadState.Loading) return false
    val state = if (previous) loadState.prepend else loadState.append
    if (state !is LoadState.NotLoading || state.endOfPaginationReached) return false
    val snapshot = itemSnapshotList
    val totalItemCount = itemCount
    val index =
        if (previous) {
            firstLoadedItemIndex(
                placeholdersBefore = snapshot.placeholdersBefore,
                loadedItemCount = snapshot.items.size,
                totalItemCount = totalItemCount,
            )
        } else {
            lastLoadedItemIndex(
                placeholdersBefore = snapshot.placeholdersBefore,
                loadedItemCount = snapshot.items.size,
                totalItemCount = totalItemCount,
            )
        } ?: return false
    if (index !in 0 until totalItemCount) return false
    this[index]
    return true
}

/** 两个入口都留在卡片下方，筛选只剩几本时切换方向也不会把封面挤到下一行。 */
@Composable
private fun BookshelfFilterFooter(
    items: LazyPagingItems<MangaAdapterBean>,
    reverse: Boolean,
    filteredItemCount: Int,
    showFilterState: Boolean,
    downloadPending: Boolean,
    downloadFailed: Boolean,
    onDownloadRetry: () -> Unit,
) {
    if (!showFilterState) return
    val snapshot = items.itemSnapshotList
    val state = items.loadState
    val prepend = snapshot.placeholdersBefore > 0 && !state.prepend.endOfPaginationReached
    val append = !state.append.endOfPaginationReached
    val hasPrevious = if (reverse) append else prepend
    val hasNext = if (reverse) prepend else append
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = dimensionResource(baseR.dimen.base_dp15)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        if (snapshot.items.isEmpty()) {
            if (state.refresh is LoadState.Loading) BookshelfFilterLoading()
            return@Column
        }
        if (downloadFailed) {
            com.crow.mangax.ui.compose
                .BrowseInlineError(onRetry = onDownloadRetry)
        } else if (filteredItemCount == 0 && state.append is LoadState.NotLoading && state.prepend is LoadState.NotLoading) {
            if (downloadPending) {
                BookshelfFilterLoading()
            } else {
                Text(
                    text =
                        stringResource(
                            if (hasPrevious || hasNext) {
                                R.string.bookshelf_filter_no_match_loaded
                            } else {
                                R.string.bookshelf_filter_no_match
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
                )
            }
        }
        if (hasPrevious) {
            BookshelfPagingAction(
                items = items,
                previous = !reverse,
                label = stringResource(R.string.bookshelf_filter_load_previous),
            )
        }
        if (hasNext) {
            BookshelfPagingAction(
                items = items,
                previous = reverse,
                label = stringResource(R.string.bookshelf_filter_continue),
            )
        }
    }
}

@Composable
private fun BookshelfPagingAction(
    items: LazyPagingItems<MangaAdapterBean>,
    previous: Boolean,
    label: String,
) {
    val state = if (previous) items.loadState.prepend else items.loadState.append
    when (state) {
        is LoadState.Loading -> BookshelfFilterLoading()
        is LoadState.Error -> BookshelfFilterLoadError { items.retry() }
        is LoadState.NotLoading -> {
            TextButton(
                onClick = { items.loadAdjacentPage(previous) },
                enabled = items.loadState.refresh !is LoadState.Loading,
            ) {
                Text(text = label, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BookshelfFilterLoading() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp24)),
        )
        Text(
            text = stringResource(R.string.bookshelf_filter_loading),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BookshelfFilterLoadError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
    ) {
        Text(
            text = stringResource(R.string.bookshelf_filter_load_failed),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = dimensionResource(baseR.dimen.base_dp20)),
        )
        TextButton(onClick = onRetry) {
            Text(text = stringResource(R.string.bookshelf_filter_retry), fontWeight = FontWeight.Bold)
        }
    }
}

private fun bookshelfItemKey(item: MangaAdapterBean): String {
    val id =
        item.mUuid?.takeIf { it.isNotBlank() }
            ?: item.mPathword?.takeIf { it.isNotBlank() }
            ?: item.hashCode().toString()
    return "bookshelf-$id"
}

/** 名称或 pathword 为空时详情页没有可展示的内容，直接不跳 */
private fun openDetail(
    onOpen: (name: String, pathword: String) -> Unit,
    name: String,
    pathword: String,
) {
    if (name.isEmpty() || pathword.isEmpty()) return
    onOpen(name, pathword)
}
