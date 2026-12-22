package com.crow.base.model.bean

import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.LifecycleCoroutineScope

data class BaseActivityContextBean(
    val mActivity: AppCompatActivity,
    val mLayoutInflater: LayoutInflater,
    val mLifecycleScope: LifecycleCoroutineScope,
    val mValue: Any,
)
