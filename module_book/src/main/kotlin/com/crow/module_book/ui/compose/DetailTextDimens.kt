package com.crow.module_book.ui.compose

import androidx.annotation.DimenRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.TextUnit
import com.crow.mangax.ui.compose.resourceTextSize

/** 详情字号由统一的密度提供，资源尺寸保持与原布局一致。 */
@Composable
internal fun detailScreenMatchedSp(
    @DimenRes id: Int,
): TextUnit = resourceTextSize(id)
