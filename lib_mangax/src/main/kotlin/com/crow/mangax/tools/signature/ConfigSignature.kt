package com.crow.mangax.tools.signature

/**
 * 远程配置文件的签名校验。
 *
 * 校验在 native 完成，公钥只存在于 `libSignature.so` 里，Kotlin 侧拿不到也不需要。
 * 这样改 Kotlin 无法伪造一份"验签通过"的结果；要绕过必须重新打包 so，成本高一个量级。
 *
 * 签名域由 native 拼接（`cutmangax.config.v1\0<fileId>\0<payload>`），
 * 调用方不能自己拼消息，否则两边实现容易漂移。
 */
object ConfigSignature {

    init { System.loadLibrary("Signature") }

    /**
     * 校验一份配置载荷。
     *
     * @param fileId 配置文件名，例如 `site.json`；参与签名，防止把 A 文件的签名挪给 B 文件用。
     * @param payload 密文原文（签名覆盖的是仓库里那份字节，不是解密后的 JSON）。
     * @param signature 64 字节 Ed25519 签名。
     */
    fun verify(fileId: String, payload: ByteArray, signature: ByteArray): Boolean {
        if (payload.isEmpty() || signature.size != 64) return false
        return nativeVerify(fileId, payload, signature)
    }

    /** 内嵌公钥，仅用于诊断与密钥轮换时的人工比对。 */
    fun publicKey(): ByteArray = nativePublicKey()

    private external fun nativeVerify(fileId: String, payload: ByteArray, signature: ByteArray): Boolean

    private external fun nativePublicKey(): ByteArray
}
