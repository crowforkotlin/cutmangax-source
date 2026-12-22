package com.crow.cutmangax.model.integrity

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.crow.cutmangax.BuildConfig
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * 只接受与构建时发布证书一致的安装包。
 *
 * 期望指纹由 Gradle 从 keystore 的证书计算，打包前即可确定。
 * 校验失败必须阻止后续初始化；修改校验代码或运行时 Hook 仍可绕过本地检查。
 */
object AppIntegrity {
    private val expectedSigningHash: String = BuildConfig.SIGNING_SHA256

    @Suppress("DEPRECATION")
    private fun actualSigningHash(context: Context): String? =
        runCatching {
            // signingInfo 只在 Android 9 及以上存在，旧系统必须使用 signatures。
            val signers =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    context.packageManager
                        .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                        .signingInfo
                        ?.apkContentsSigners
                } else {
                    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
                }
            // 构建只使用一个发布证书，不能只检查多个签名中的第一个。
            val signer = signers?.singleOrNull() ?: return null
            val certificate =
                CertificateFactory
                    .getInstance("X.509")
                    .generateCertificate(signer.toByteArray().inputStream()) as X509Certificate
            certificateHash(certificate.encoded)
        }.getOrNull()

    /**
     * 只有独立 debug 构建允许跳过；release 缺少指纹或读取失败均拒绝运行。
     */
    fun verify(context: Context): Boolean {
        if (expectedSigningHash.isBlank()) return BuildConfig.DEBUG
        val actual = actualSigningHash(context) ?: return false
        return actual.equals(expectedSigningHash, ignoreCase = true)
    }

    internal fun certificateHash(encoded: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(encoded).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { byte -> "%02x".format(byte) }
}
