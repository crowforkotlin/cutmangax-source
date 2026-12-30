package com.crow.module_bookshelf.ui.compose

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 状态只在当前账号的读取或写入成功后发布。 */
internal class BookshelfGroupController(
    private val scope: CoroutineScope,
) {
    var account by mutableStateOf<String?>(null)
        private set
    var groups by mutableStateOf<BookshelfGroups?>(null)
        private set
    var failureCount by mutableIntStateOf(0)
        private set
    private var generation = 0
    private val mutex = Mutex()

    fun switchAccount(next: String?) {
        val valid = next?.takeIf { it.isNotBlank() }
        if (account == valid) return
        generation++
        account = valid
        groups = null
        failureCount = 0
        if (valid != null) load(valid, generation)
    }

    fun retry() {
        val current = account ?: return
        load(current, generation)
    }

    private fun load(
        current: String,
        version: Int,
    ) {
        scope.launch {
            mutex.withLock {
                if (generation != version) return@withLock
                try {
                    val loaded =
                        withContext(Dispatchers.IO) {
                            decodeBookshelfGroups(BookshelfAccountStorage.read(current, NAMESPACE))
                        }
                    if (generation == version) groups = loaded
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (generation == version) failureCount++
                }
            }
        }
    }

    fun change(
        expectedAccount: String,
        change: BookshelfGroupChange,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (account != expectedAccount || groups == null) {
            onResult(false)
            return
        }
        val version = generation
        scope.launch {
            mutex.withLock {
                if (generation != version) return@withLock
                val success =
                    try {
                        lateinit var updated: BookshelfGroups
                        BookshelfAccountStorage.update(expectedAccount, NAMESPACE) { raw ->
                            updated = changeBookshelfGroups(decodeBookshelfGroups(raw), change)
                            encodeBookshelfGroups(updated)
                        }
                        if (generation == version) {
                            groups = updated
                        }
                        true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        if (generation == version) {
                            failureCount++
                        }
                        false
                    }
                if (generation == version) onResult(success)
            }
        }
    }

    private companion object {
        const val NAMESPACE = "groups_v1"
    }
}
