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

/**
 * 从 Fragment 发起导航。
 *
 * 优先用 Fragment 自己的 NavController；拿不到时退回到 Activity 级的导航图——
 * 弹层（BottomSheetDialogFragment 等）不在导航图里，直接 findNavController() 会抛
 * "View ... does not have a NavController set"，这里的回退就是为了兜住这种调用方。
 */
fun Fragment.navigate(@IdRes resId: Int, args: Bundle? = null, navOptions: NavOptions = buildDefaultNavOption()) {
    runCatching {
        findNavController().navigate(resId = resId, args = args, navOptions = navOptions)
    }.onFailure {
        // 独立 Activity（如 NovelActivity）里没有 NavHost，退回 Activity 级导航图；再失败就忽略
        val activity = activity ?: return
        runCatching { activity.navigate(resId, args, navOptions) }
    }
}

fun Activity.navigate(@IdRes resId: Int, args: Bundle? = null, navOptions: NavOptions = buildDefaultNavOption()) {
    findNavController(R.id.app_main_activity_fcv).navigate(
        resId = resId,
        args = args,
        navOptions = navOptions
    )
}

/**
 * 返回。
 *
 * 与 [navigate] 同理：弹层里没有 NavController，退回到 Activity 的返回派发器，
 * 效果等价于按返回键。
 */
fun Fragment.navigateBack() {
    runCatching {
        findNavController().popBackStack()
    }.onFailure {
        activity?.onBackPressedDispatcher?.onBackPressed()
    }
}
