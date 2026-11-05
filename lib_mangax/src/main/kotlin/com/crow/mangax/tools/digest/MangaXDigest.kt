package com.crow.mangax.tools.digest

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.datastore.preferences.core.stringPreferencesKey
import com.crow.base.application.app
import com.crow.base.tools.extensions.asyncEncode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.zip.ZipFile


object Digest {

    init { System.loadLibrary("Digest") }

    external fun getDigestA(context: Context?): String
    external fun getDigestB(context: Context?): String
    external fun isDigest(context: Context?): Boolean

    fun initialize(scope: CoroutineScope) {
        isDigest(app)
        scope.launch {
            apply {
                while (isActive) {
                    runCatching {
                        val key = "丨IillIi"
                        stringPreferencesKey(key).asyncEncode(key)
                    }
                        .onSuccess { return@apply }
                }
            }
        }
    }
}

fun getCrc(): Long {
    return ZipFile(app.packageCodePath).getEntry(Base64.decode("Y2xhc3Nlcy5kZXg=", Base64.DEFAULT).decodeToString()).crc
}
fun Context.getSignatureHashCode(): Int {
    // API 33 起 signingInfo 与 signatures 都被标注为可空；签名缺失时返回 0，
    // 与 native 侧把该值当整型使用保持一致。
    val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
    }
    return signatures?.firstOrNull()?.hashCode() ?: 0
}