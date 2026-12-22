package com.crow.mangax.tools.signature

/**
 * 远程配置文件的签名校验。
 *
 * 校验在 native 完成，公钥编译进 `libSignature.so`，无需在客户端保存签名私钥。
 * 验签保护未被修改的客户端；修改调用方仍可跳过验签，不能替代安装包签名自检。
 *
 * 签名域由 native 拼接（`cutmangax.config.v1\0<fileId>\0<payload>`），
 * 调用方不能自己拼消息，否则两边实现容易漂移。
 */
object ConfigSignature {
    init {
        System.loadLibrary("Signature")
    }

    /**
     * 校验一份配置载荷。
     *
     * @param fileId 配置文件名，例如 `site.json`；参与签名，防止把 A 文件的签名挪给 B 文件用。
     * @param payload 密文原文（签名覆盖的是仓库里那份字节，不是解密后的 JSON）。
     * @param signature 64 字节 Ed25519 签名。
     */
    fun verify(
        fileId: String,
        payload: ByteArray,
        signature: ByteArray,
    ): Boolean {
        if (payload.isEmpty() || signature.size != 64) return false
        return nativeVerify(fileId, payload, signature)
    }

    /**
     * 解密一份已验签的配置。
     *
     * 流程固定为「先 [verify] 再 [open]」：签名保证密文没被替换，
     * 解密时的 Poly1305 标签保证密文没被篡改、且文件名没被动过。
     *
     * @return 明文字节；标签校验失败返回 null，调用方必须当作"没有配置"。
     */
    fun open(
        fileId: String,
        sealed: ByteArray,
    ): ByteArray? {
        if (sealed.size <= MAC_SIZE) return null
        return nativeOpen(fileId, sealed)
    }

    /** 内嵌公钥，仅用于诊断与密钥轮换时的人工比对。 */
    fun publicKey(): ByteArray = nativePublicKey()

    private external fun nativeVerify(
        fileId: String,
        payload: ByteArray,
        signature: ByteArray,
    ): Boolean

    private external fun nativeOpen(
        fileId: String,
        sealed: ByteArray,
    ): ByteArray?

    private external fun nativePublicKey(): ByteArray

    /** Poly1305 标签长度；密文长度必须大于它才有明文。 */
    private const val MAC_SIZE = 16
}
