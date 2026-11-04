package com.crow.module_mine.model.entity

import androidx.annotation.DrawableRes

data class MineItem(
    @DrawableRes
    val mDrawableId: Int,
    val mContent: String,
    inline val mCallback: () -> Unit,
)