package com.crow.mangax.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.crow.mangax.R
import com.crow.mangax.model.MangaXPreferencesConfig

/** 各页面组使用固定标记，新增页面不会改变已有备份的含义。 */
enum class WorkView(
    internal val listBit: Int,
) {
    Search(0x01),
    Browse(0x02),
    Category(0x04),
    Bookshelf(0x08),
    Recommend(0x10),
    Downloads(0x20),
    ;

    val grid: Boolean get() = workViewIsGrid(MangaXPreferencesConfig.mWorkListMask, this)

    fun saveGrid(grid: Boolean) {
        MangaXPreferencesConfig.saveWorkGrid(this, grid)
    }
}

private const val WORK_VIEW_BITS = 0x3f

internal fun normalizeWorkListMask(mask: Int): Int = if (mask < 0) 0 else mask and WORK_VIEW_BITS

internal fun workViewIsGrid(
    mask: Int,
    view: WorkView,
): Boolean = (normalizeWorkListMask(mask) and view.listBit) == 0

internal fun updateWorkListMask(
    mask: Int,
    view: WorkView,
    grid: Boolean,
): Int {
    val current = normalizeWorkListMask(mask)
    return if (grid) current and view.listBit.inv() else current or view.listBit
}

/** 按页面组保存显示方式，详情章节设置保持独立。 */
@Composable
fun WorkViewButton(view: WorkView) {
    val grid = view.grid
    DisplayModeButton(
        grid = grid,
        description = stringResource(if (grid) R.string.mangax_detail_display_to_list else R.string.mangax_detail_display_to_grid),
        onClick = { view.saveGrid(!grid) },
    )
}
