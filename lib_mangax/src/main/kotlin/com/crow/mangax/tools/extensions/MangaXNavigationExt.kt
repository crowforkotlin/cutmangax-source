package com.crow.mangax.tools.extensions

import android.app.Activity
import android.os.Bundle
import androidx.annotation.IdRes
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.findNavController
import androidx.navigation.fragment.findNavController
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.mangax.R

fun Fragment.navigate(@IdRes resId: Int, args: Bundle? = null, navOptions: NavOptions = buildDefaultNavOption()) {
    findNavController().navigate(
        resId = resId,
        args = args,
        navOptions = navOptions
    )
}

fun Activity.navigate(@IdRes resId: Int, args: Bundle? = null, navOptions: NavOptions = buildDefaultNavOption()) {
    findNavController(R.id.app_main_activity_fcv).navigate(
        resId = resId,
        args = args,
        navOptions = navOptions
    )
}

fun Fragment.navigateBack() { findNavController().popBackStack() }