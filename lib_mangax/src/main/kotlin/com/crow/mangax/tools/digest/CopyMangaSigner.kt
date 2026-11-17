package com.crow.mangax.tools.digest

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Copy-manga request signing.
 *
 * Everything here comes from static analysis of the official 3.0.9 client and is
 * reimplemented in pure Kotlin, so the signing path no longer depends on the
 * native Digest library:
 *
 * - The key is not baked into the binary. It is read from the plaintext asset
 *   `assets/flutter_assets/.env` and interpolated by the dotenv syntax
 *   `APP_KEY_VALUE = "ggmxzqkjjrwmbptastlslb" + APP_BUILD_TIME`, giving a
 *   32-byte value.
 * - The signer is the only function that loads the strings "X-Auth-Timestamp"
 *   and "X-Auth-Signature" (libapp.so 0x308ac4, both call sites in one function).
 * - 0x308adc divides the wall clock by 1000 twice, so the timestamp is in
 *   seconds; 0x308c58 allocates the HMAC context and 0x6a31a4 seeds the SHA-256
 *   initial vector, so the digest is SHA-256. SHA-512 is excluded because none of
 *   its low 32-bit words appear anywhere in libapp.so.
 * - The output is lowercase hex, not base64: the base64 table at pool offset
 *   0x1220 is not loaded by the signing path, while "0123456789abcdef" is.
 *
 * The server currently does not verify these headers, but they are always sent
 * because the official client always sends them and the rule may be enabled.
 */
object CopyMangaSigner {

    /** Value of APP_BUILD_TIME in assets/flutter_assets/.env. */
    const val APP_BUILD_TIME = "2025.05.22"

    private const val APP_KEY_PREFIX = "ggmxzqkjjrwmbptastlslb"

    /** 16 bytes, present in .env but with no consumer on any analysed code path. */
    const val APP_KEY_VI = "bbrngggzbbrngggz"

    /** Full 32-byte signing key. */
    val APP_KEY_VALUE: String = APP_KEY_PREFIX + APP_BUILD_TIME

    /**
     * The `version` header the official interceptor sends.
     *
     * Follows the current official release (`/api/v3/system/appVersion/last` reports
     * 3.1.1). The server only enforces an upgrade window when `platform` is 3; on
     * `platform: 1` this value is accepted as-is and older values still work, so it
     * tracks "what the official client claims" rather than a strict gate.
     */
    const val CLIENT_VERSION = "3.1.1"

    /** Browser User-Agent; the value matters because the blacklist is case-sensitive. */
    const val SAFARI_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"

    private const val HMAC_SHA256 = "HmacSHA256"

    /** HMAC-SHA256 over [message], lowercase hex. */
    fun sign(message: String): String {
        val mac = Mac.getInstance(HMAC_SHA256)
        mac.init(SecretKeySpec(APP_KEY_VALUE.toByteArray(Charsets.UTF_8), HMAC_SHA256))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).toHex()
    }

    /** Value of the tapString header. */
    fun tapString(timestampSeconds: Long): String = timestampSeconds.toString()

    /**
     * The three auth headers for [timestampSeconds].
     *
     * X-Auth-Timestamp is the Unix second count, tapString repeats it, and
     * X-Auth-Signature is the HMAC of tapString.
     */
    fun authHeaders(timestampSeconds: Long = System.currentTimeMillis() / 1000L): Map<String, String> {
        val message = tapString(timestampSeconds)
        return mapOf(
            "X-Auth-Timestamp" to timestampSeconds.toString(),
            "tapString" to message,
            "X-Auth-Signature" to sign(message)
        )
    }

    /** MD5 lowercase hex; the login endpoint submits the password hashed this way. */
    fun md5Hex(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String {
        val digits = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = digits[v ushr 4]
            out[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(out)
    }
}
