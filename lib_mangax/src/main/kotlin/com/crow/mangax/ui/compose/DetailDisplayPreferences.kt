package com.crow.mangax.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crow.base.tools.extensions.baseMMKV
import com.crow.mangax.model.MangaXPreferencesConfig

// 漫画排序沿用旧配置，其余偏好使用按类型区分的稳定键，避免跨类型串用。
private const val COMIC_GRID_KEY = "detail_display_comic_grid"
private const val NOVEL_DESCENDING_KEY = "detail_display_novel_descending"
private const val NOVEL_GRID_KEY = "detail_display_novel_grid"
private const val ANIME_DESCENDING_KEY = "detail_display_anime_descending"
private const val ANIME_GRID_KEY = "detail_display_anime_grid"

public enum class DetailKind {
    COMIC,
    NOVEL,
    ANIME,
}

@Composable
public fun rememberDetailDisplayState(kind: DetailKind): DetailDisplayState {
    // 仅在首次进入或切换类型时同步读取一次，重组不触发写入。
    return remember(kind) { DetailDisplayState(kind, BaseDetailPreferenceStore) }
}

public class DetailDisplayState internal constructor(
    kind: DetailKind,
    private val store: DetailPreferenceStore,
) {
    private val sortKey: String? = sortKeyFor(kind)
    private val gridKey: String = gridKeyFor(kind)

    public var descending: Boolean by mutableStateOf(readDescending(sortKey))
        private set

    public var grid: Boolean by mutableStateOf(store.getBoolean(gridKey))
        private set

    public fun toggleSort() {
        val next = !descending
        if (sortKey == null) {
            store.saveComicChapterReverse(next)
        } else {
            store.putBoolean(sortKey, next)
        }
        // 同步写入成功后再更新界面状态，避免状态与持久化值不一致。
        descending = next
    }

    public fun toggleGrid() {
        val next = !grid
        store.putBoolean(gridKey, next)
        grid = next
    }

    private fun readDescending(key: String?): Boolean = if (key == null) store.getComicChapterReverse() else store.getBoolean(key)
}

private fun sortKeyFor(kind: DetailKind): String? =
    when (kind) {
        DetailKind.COMIC -> null
        DetailKind.NOVEL -> NOVEL_DESCENDING_KEY
        DetailKind.ANIME -> ANIME_DESCENDING_KEY
    }

private fun gridKeyFor(kind: DetailKind): String =
    when (kind) {
        DetailKind.COMIC -> COMIC_GRID_KEY
        DetailKind.NOVEL -> NOVEL_GRID_KEY
        DetailKind.ANIME -> ANIME_GRID_KEY
    }

// 隔离存储入口，便于 JVM 单测直接驱动生产状态读写路径。
internal interface DetailPreferenceStore {
    fun getBoolean(key: String): Boolean

    fun putBoolean(
        key: String,
        value: Boolean,
    )

    fun getComicChapterReverse(): Boolean

    fun saveComicChapterReverse(value: Boolean)
}

private object BaseDetailPreferenceStore : DetailPreferenceStore {
    override fun getBoolean(key: String): Boolean = baseMMKV.getBoolean(key, false)

    override fun putBoolean(
        key: String,
        value: Boolean,
    ) {
        baseMMKV.putBoolean(key, value)
    }

    override fun getComicChapterReverse(): Boolean = MangaXPreferencesConfig.mComicChapterReverse

    override fun saveComicChapterReverse(value: Boolean) {
        MangaXPreferencesConfig.saveComicChapterReverse(value)
    }
}
