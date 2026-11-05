package com.crow.module_mine.model.entity

import androidx.annotation.DrawableRes

data class MineItem(
    @DrawableRes
    val mDrawableId: Int = 0,
    val mContent: String = "",
    val mCallback: (() -> Unit)? = null,
)
