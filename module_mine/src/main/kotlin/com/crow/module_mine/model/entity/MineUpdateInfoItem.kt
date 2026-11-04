package com.crow.module_mine.model.entity

import androidx.annotation.DrawableRes

data class MineUpdateInfoItem(
    @DrawableRes
    val mDrawableId: Int,

    val mContent: String,
)