package com.crow.base.tools.extensions

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 只保存设备密钥的别名。字段名参与认证，防止不同凭据之间互换。 */
object SecretStore {
    private const val ALIAS = "cutmangax.private.v1"
    private const val PREFIX = "cmx-sec-v1:"
    private const val PROVIDER = "AndroidKeyStore"

    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        store.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance("AES", PROVIDER).run {
            init(
                KeyGenParameterSpec
                    .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    fun seal(
        field: String,
        value: String,
    ): String {
        if (value.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(field.toByteArray())
        return PREFIX + Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
    }

    fun open(
        field: String,
        stored: String,
    ): String? {
        if (!stored.startsWith(PREFIX)) return stored
        return runCatching {
            val bytes = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
            cipher.updateAAD(field.toByteArray())
            cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
        }.getOrNull()
    }

    @Synchronized
    fun read(field: String): String? {
        val stored = baseMMKV.getString(field, null) ?: return null
        if (stored.isNotEmpty() && !stored.startsWith(PREFIX)) {
            // 首次读取旧值时迁移。密钥暂不可用时保留原值，下次再试。
            runCatching { save(field, stored) }
        }
        return open(field, stored)
    }

    @Synchronized
    fun save(
        field: String,
        value: String?,
    ) {
        if (value.isNullOrEmpty()) {
            baseMMKV.removeValueForKey(field)
        } else {
            baseMMKV.putString(field, seal(field, value))
        }
    }

    fun isSealed(value: String) = value.startsWith(PREFIX)
}
