package com.crow.cutmangax.model.integrity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.security.cert.CertificateFactory

/**
 * 签名指纹算法的一致性测试。
 *
 * 这条链路有两个独立实现：Gradle 配置阶段（注入期望值）与运行期（`AppIntegrity`）。
 * 只要两边的哈希算法不一致，所有正常安装都会被判成"被篡改"，而这是最容易漏的地方。
 *
 * 这里用 固定测试证书验证：算法必须与 `keytool` 的 SHA256 一致。
 */
class AppIntegrityHashTest {
    @Test
    fun `证书哈希与 keytool 的 SHA256 一致`() {
        val certificate =
            requireNotNull(javaClass.getResourceAsStream("/integrity-fixture.pem")).use {
                CertificateFactory.getInstance("X.509").generateCertificate(it)
            }
        val digest = AppIntegrity.certificateHash(certificate.encoded)

        // keytool -printcert -file app/src/test/resources/integrity-fixture.pem
        assertEquals(
            "运行期哈希算法必须与 keytool 一致",
            "3a6fbe1b8812190b8eeee5d212133611356450ce702a4a9bd2f0ac7e4ea841ec",
            digest,
        )
    }

    @Test
    fun `不同证书的哈希必须不同`() {
        // 两个空字节序列的哈希必然不同；这条防的是"算法写错导致永远相等"
        val a = AppIntegrity.certificateHash(byteArrayOf(1))
        val b = AppIntegrity.certificateHash(byteArrayOf(2))
        assertNotEquals(a, b)
    }
}
