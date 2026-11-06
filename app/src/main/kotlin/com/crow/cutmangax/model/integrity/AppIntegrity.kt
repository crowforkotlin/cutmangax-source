package com.crow.cutmangax.model.integrity

import com.crow.base.application.app
import com.crow.cutmangax.BuildConfig
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * 应用签名自检。
 *
 * 校验当前安装包的签名证书是否与构建时的一致。期望值由 Gradle 在配置阶段
 * 从 keystore 算出、经 `buildConfigField` 注入，**不需要打包后手工回填**。
 *
 * 为什么不是校验 `classes.dex` 的 CRC：那个值只有打包末尾才生成，校验值又必须编进
 * 产物本身，只能靠"打包 → 回填 → 再打包"打破循环。原实现就是这么做的，代价是
 * 每次发版都要跑两遍打包、且漏填就会崩溃。而签名证书在打包前就由 keystore 决定，
 * 编译期可算，一次构建即可闭合。
 *
 * 能挡什么：下载 apk、改内容、重新签名分发的批量重打包。
 * 挡不住：用 frida hook 掉本对象返回值、或直接改 `verify()` 的调用点。
 * 这是本地自校验的固有上限——真正有效的校验必须在服务端做。
 */
object AppIntegrity {

    /** 构建时注入的签名证书 SHA-256；空串表示本次构建未配置 keystore。 */
    private val expectedSigningHash: String? =
        BuildConfig.SIGNING_SHA256.takeIf { it.isNotBlank() }

    /** 读取当前安装包签名证书的 SHA-256，失败返回 null。 */
    private fun actualSigningHash(): String? = runCatching {
        val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        val info = app.packageManager.getPackageInfo(app.packageName, flags)
        val signer = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(signer.toByteArray().inputStream()) as X509Certificate
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded).toHex()
    }.getOrNull()

    /**
     * 校验签名。
     *
     * @return true 通过；期望值未配置（本地调试构建）返回 null；读取失败或不匹配返回 false。
     */
    fun verify(): Boolean? {
        val expected = expectedSigningHash ?: return null
        val actual = actualSigningHash() ?: return false
        return actual.equals(expected, ignoreCase = true)
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte) }
}
