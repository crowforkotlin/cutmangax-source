package com.crow.module_bookshelf.ui.compose

import androidx.annotation.MainThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class AnnotationLoad { SIGNED_OUT, LOADING, READY, FAILED }

internal enum class AnnotationFailure { READ, TAG_LIMIT, WRITE }

internal data class BookshelfAnnotationsState(
    val account: String? = null,
    val session: Long = 0,
    val load: AnnotationLoad = AnnotationLoad.SIGNED_OUT,
    val revision: Long = 0,
    val saving: Boolean = false,
    val failure: AnnotationFailure? = null,
    val annotations: Map<String, BookshelfAnnotation> = emptyMap(),
    val tagOptions: List<String> = emptyList(),
)

/** 由页面生命周期持有，公开操作在主线程调用，存储和标签汇总在后台执行。 */
internal class BookshelfAnnotationsController(
    private val scope: CoroutineScope,
    private val store: BookshelfAnnotationStore = BookshelfAnnotationStore(),
) {
    private val mutableState = MutableStateFlow(BookshelfAnnotationsState())
    private val operations = Mutex()
    val state: StateFlow<BookshelfAnnotationsState> = mutableState.asStateFlow()

    @MainThread
    fun setAccount(authenticatedAccount: String?) {
        val account = authenticatedAccount?.takeIf { it.isNotBlank() }
        val previous = mutableState.value
        if (previous.account == account) return
        val session = previous.session + 1
        mutableState.value =
            BookshelfAnnotationsState(
                account = account,
                session = session,
                load = if (account == null) AnnotationLoad.SIGNED_OUT else AnnotationLoad.LOADING,
            )
        if (account != null) load(account, session)
    }

    @MainThread
    fun retryLoad() {
        val current = mutableState.value
        val account = current.account ?: return
        if (current.load != AnnotationLoad.FAILED) return
        mutableState.value = current.copy(load = AnnotationLoad.LOADING, failure = null)
        load(account, current.session)
    }

    private fun load(
        account: String,
        session: Long,
    ) {
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val annotations = operations.withLock { store.read(account) }
                val options = withContext(Dispatchers.Default) { annotations.annotationTagOptions() }
                val current = mutableState.value
                if (current.session == session) {
                    mutableState.value =
                        current.copy(
                            load = AnnotationLoad.READY,
                            revision = current.revision + 1,
                            annotations = annotations,
                            tagOptions = options,
                            failure = null,
                        )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val current = mutableState.value
                if (current.session == session) {
                    mutableState.value = current.copy(load = AnnotationLoad.FAILED, failure = AnnotationFailure.READ)
                }
            }
        }
    }

    @MainThread
    fun edit(
        session: Long,
        key: String,
        value: BookshelfAnnotation,
    ) {
        val current = mutableState.value
        if (!validBookshelfLocalKey(key)) return
        val tagsChanged = current.annotations[key]?.tags.orEmpty() != value.tags
        save(session, tagsChanged) { account -> store.edit(account, key, value) }
    }

    @MainThread
    fun tags(
        session: Long,
        keys: Set<String>,
        tags: List<String>,
        action: AnnotationTagAction,
    ) {
        if (keys.isEmpty() || !keys.all(::validBookshelfLocalKey)) return
        save(session, true) { account -> store.tags(account, keys, tags, action) }
    }

    @MainThread
    private fun save(
        session: Long,
        refreshOptions: Boolean,
        write: suspend (String) -> Map<String, BookshelfAnnotation>,
    ) {
        val current = mutableState.value
        val account = current.account ?: return
        if (session != current.session || current.load != AnnotationLoad.READY || current.saving) return
        mutableState.value = current.copy(saving = true, failure = null)
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val annotations = operations.withLock { write(account) }
                val options =
                    if (refreshOptions) {
                        withContext(Dispatchers.Default) { annotations.annotationTagOptions() }
                    } else {
                        current.tagOptions
                    }
                val latest = mutableState.value
                if (latest.session == session) {
                    mutableState.value =
                        latest.copy(
                            revision = latest.revision + 1,
                            saving = false,
                            failure = null,
                            annotations = annotations,
                            tagOptions = options,
                        )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val latest = mutableState.value
                if (latest.session == session) {
                    mutableState.value =
                        latest.copy(
                            saving = false,
                            failure =
                                if (failure is AnnotationTagLimitException) {
                                    AnnotationFailure.TAG_LIMIT
                                } else {
                                    AnnotationFailure.WRITE
                                },
                        )
                }
            }
        }
    }
}
