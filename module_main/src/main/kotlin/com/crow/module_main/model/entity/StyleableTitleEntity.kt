package com.crow.module_main.model.entity

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

data class StyleableTitleEntity(
    @StringRes
    val mTitleRes: Int,

    @DrawableRes
    val mIconIdRes: Int? = null,

    val mValue: String = ""
)