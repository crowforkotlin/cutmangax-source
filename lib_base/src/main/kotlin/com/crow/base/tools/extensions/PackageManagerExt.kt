package com.crow.base.tools.extensions

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

fun Context.getInstallIntent(
    file: File,
    authority: String = "${this.packageName}.provider",
): Intent {
    // 安装包位于应用私有缓存，所有支持的系统都需要授予安装器临时读取权限。
    val apkUri = FileProvider.getUriForFile(this, authority, file)
    return Intent(Intent.ACTION_VIEW)
        .setDataAndType(apkUri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
