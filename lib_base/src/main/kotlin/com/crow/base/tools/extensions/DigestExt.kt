package com.crow.base.tools.extensions

import android.util.Base64

/**
 * Base64 与字符串互转。
 *
 * 这里只保留编解码。RSA/AES 的加解密函数已随配置签名方案一起删除：
 * 远程配置现在用 Ed25519 分离签名，app 内不再持有任何私钥，
 * 见 `lib_mangax` 的 `ConfigRepository` 与 native 的 `ConfigSignature.c`。
 */
fun String.base64DecodeToString(flag: Int = Base64.DEFAULT) = Base64.decode(this, flag).decodeToString()

fun String.base64EncodeToString(flag: Int = Base64.DEFAULT) = Base64.encodeToString(this.toByteArray(), flag)
