package com.crow.module_book.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit

/**
 * 把 XML 侧 screenMatch 生成的 sp 尺寸换算回 Compose 的 sp。
 *
 * screenMatch 按屏幕宽度生成 `values-swXXXdp`：同一份 `base_sp12` 在 411dp 宽的手机上
 * 实际是 13sp。详情页里书名、错误提示仍是 XML 控件，Compose 块如果直接写死 sp，
 * 会和紧挨着的那些文字差一截；读资源再按当前 density 反算才能对齐。
 *
 * 详情页的字号倍率（`MangaXUiScale.apply` 遍历视图树改 TextView）进不了 Compose 树，
 * 由调用方把倍率乘在返回值上。
 */
@Composable
internal fun detailScreenMatchedSp(
    @DimenRes id: Int,
): TextUnit {
    val px = LocalContext.current.resources.getDimension(id)
    val density = LocalDensity.current
    return with(density) { px.toSp() }
}
