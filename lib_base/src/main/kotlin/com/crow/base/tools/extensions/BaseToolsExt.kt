package com.crow.base.tools.extensions

import android.content.pm.PackageManager
import android.os.Build
import com.crow.base.application.app

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: lib_base/src/main/kotlin/com/crow/base/tools/extensions
 * @Time: 2023/4/7 14:53
 * @Author: CrowForKotlin
 * @Description: BaseToolsExt
 * @formatter:on
 **************************/

fun isLatestVersion(
    current: Long = getCurrentVersionCode(),
    latest: Long,
): Boolean = current >= latest

fun getCurrentVersionCode(): Long {
    val packageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            app.packageManager.getPackageInfo(app.packageName, 0)
        }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo.longVersionCode
    } else {
        packageInfo.versionCode.toLong()
    }
}

fun getCurrentVersionName(): String {
    val packageInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            app.packageManager.getPackageInfo(app.packageName, 0)
        }
    // targetSdk 33 起 PackageInfo.versionName 被标注为可为空（可能返回 null），
    // 这里保留原有的非空约定，缺失时回退到空串。
    return packageInfo.versionName ?: ""
}
