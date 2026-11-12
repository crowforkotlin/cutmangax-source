package com.crow.base.tools.extensions

import android.util.Base64

/**
 * Base64 与字符串互转。
 *
 * 这里只保留编解码。RSA/AES 的加解密函数已随配置签名方案一起删除：
 * 远程配置现在用 Ed25519 分离签名，app 内不再持有任何私钥，
 * 见 `lib_mangax` 的 `ConfigRepository` 与 native 的 `ConfigSignature.c`。
 */
/**
 * 解码 Base64 字符串。
 *
 * Android 的 `Base64.DEFAULT` 解码器不接受"长度不是 4 的倍数"的输入，
 * 而手写常量漏掉尾部 `=` 是常见笔误——直接 decode 会抛 `IllegalArgumentException: bad base-64`，
 * 在 Compose 组合期就是整页崩溃。这里先补齐 padding，再兜底：解不出来就返回原文，
 * 让界面显示一段可读的字符串而不是崩掉。
 */
fun String.base64DecodeToString(flag: Int = Base64.DEFAULT): String {
    val padded = this + "=".repeat((4 - length % 4) % 4)
    return runCatching { Base64.decode(padded, flag).decodeToString() }.getOrElse { this }
}

fun String.base64EncodeToString(flag: Int = Base64.DEFAULT) = Base64.encodeToString(this.toByteArray(), flag)
