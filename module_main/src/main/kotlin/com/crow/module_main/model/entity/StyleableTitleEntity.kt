package com.crow.module_main.model.entity

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

data class StyleableTitleEntity(
    @StringRes
    val mTitleRes: Int = 0,
    @DrawableRes
    val mIconIdRes: Int = 0,
    val mValue: String = "",
)
