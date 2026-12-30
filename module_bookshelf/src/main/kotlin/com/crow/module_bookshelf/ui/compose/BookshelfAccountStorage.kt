package com.crow.module_bookshelf.ui.compose

import com.crow.base.tools.extensions.baseMMKV
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/** 账号数据的读写串行执行，更新始终基于最新内容。 */
internal object BookshelfAccountStorage {
    private val mutex = Mutex()

    internal fun key(
        account: String,
        namespace: String,
    ): String {
        require(account.isNotBlank())
        val digest = MessageDigest.getInstance("SHA-256").digest(account.toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it.toInt() and 255) }
        return "bookshelf_${namespace}_$hash"
    }

    suspend fun read(
        account: String,
        namespace: String,
    ): String? =
        withContext(Dispatchers.IO) {
            mutex.withLock { baseMMKV.getString(key(account, namespace), null) }
        }

    suspend fun update(
        account: String,
        namespace: String,
        transform: (String?) -> String,
    ): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val key = key(account, namespace)
                val updated = transform(baseMMKV.getString(key, null))
                check(baseMMKV.encode(key, updated))
                updated
            }
        }
}
