package com.crow.module_book.reader.mode

import com.crow.base.tools.extensions.baseMMKV

/** 读取本书覆盖模式；未保存或值非法时返回 null，由调用方回退全局模式。 */
fun readPerComicReaderMode(key: String): Int? = storedPerComicReaderMode(baseMMKV.getInt(key, -1))

/** 仅写入 0..7 的合法模式，避免脏值进入本地存储。 */
fun savePerComicReaderMode(
    key: String,
    mode: Int,
) {
    if (isValidReaderMode(mode)) {
        baseMMKV.putInt(key, mode)
    }
}

/** 关闭本书记忆时删除覆盖，使后续读取立即回退全局设置。 */
fun clearPerComicReaderMode(key: String) {
    baseMMKV.removeValueForKey(key)
}
