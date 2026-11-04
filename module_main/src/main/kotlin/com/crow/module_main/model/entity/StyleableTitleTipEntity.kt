package com.crow.module_main.model.entity

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

data class StyleableTitleTipEntity(

    @StringRes
    val mTitleRes: Int,

    var mTip: String,

    @DrawableRes
    val mIconIdRes: Int? = null,
)