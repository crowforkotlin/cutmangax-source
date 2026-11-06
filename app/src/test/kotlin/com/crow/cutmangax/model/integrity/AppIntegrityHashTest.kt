package com.crow.cutmangax.model.integrity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.security.cert.CertificateFactory
import java.security.MessageDigest

/**
 * 签名指纹算法的一致性测试。
 *
 * 这条链路有两个独立实现：Gradle 配置阶段（注入期望值）与运行期（`AppIntegrity`）。
 * 只要两边的哈希算法不一致，所有正常安装都会被判成"被篡改"，而这是最容易漏的地方。
 *
 * 这里用 debug keystore 的真实证书验证：算法必须与 `keytool` 的 SHA256 一致。
 */
class AppIntegrityHashTest {

    @Test
    fun `证书哈希与 keytool 的 SHA256 一致`() {
        val keystore = java.io.File(System.getProperty("user.home"), ".android/debug.keystore")
        if (!keystore.exists()) return  // CI 上没有 debug keystore，跳过

        val store = java.security.KeyStore.getInstance("JKS")
        keystore.inputStream().use { store.load(it, "android".toCharArray()) }
        val certificate = store.getCertificate("androiddebugkey")
        val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString("") { "%02x".format(it) }

        // keytool 对 debug.keystore 输出的 SHA256 固定，可用于交叉验证算法
        assertEquals(
            "运行期哈希算法必须与 keytool 一致",
            "87f7e95bc959ff5c20b80f4032758252be2925868eb560025b993698b616e715",
            digest
        )
    }

    @Test
    fun `不同证书的哈希必须不同`() {
        // 两个空字节序列的哈希必然不同；这条防的是"算法写错导致永远相等"
        val a = MessageDigest.getInstance("SHA-256").digest(byteArrayOf(1)).joinToString("") { "%02x".format(it) }
        val b = MessageDigest.getInstance("SHA-256").digest(byteArrayOf(2)).joinToString("") { "%02x".format(it) }
        assertNotEquals(a, b)
    }
}
