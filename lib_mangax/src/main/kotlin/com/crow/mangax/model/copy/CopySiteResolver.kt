package com.crow.mangax.model.copy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * 远程站点列表的择优与存活探测。
 *
 * 背景：`site.json` 由持私钥者签名下发，签名本身就是信任根；而内置白名单只能挡住
 * "服务端换域名"这一类变化，挡不住配置变更。所以远程下发的地址**可以被采用**，
 * 但不能无条件采用——下过一个每个 `/api/v3` 路径都返回 HTML 的域名，采信它会让首页
 * 永久显示错误占位。这里补上采用前的唯一必要检查：该主机是否真的在按 API 协议回 JSON。
 *
 * 探测只做"活着且是 API"这一件事，不做语义校验：返回 `code` 是数字或字符串都算通过，
 * 因为不同线路的 `network2` 返回值本来就不同（`api.*` 与 `mapi.*` 各有自己的内容）。
 */
object CopySiteResolver {
    /** 探测用路径：两组主机都实现它，且响应体最小。 */
    private const val PROBE_PATH = "/api/v3/system/network2"

    /** 探测超时。站点选择在启动路径上，不能拖慢首屏。 */
    private const val PROBE_TIMEOUT_MS = 3_000L

    /**
     * 去掉协议、路径与结尾斜杠，只留主机名。
     *
     * 配置里可能写 `https://host`、`http://host/`、或裸 `host`，三者都要归一化成同一个值，
     * 否则同一个站点会以两种形式存进偏好，切换时命不中。
     */
    fun normalizeHost(url: String): String =
        url
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .substringBefore('/')

    /**
     * 主机名是否至少语法合法。
     *
     * 只接受字母数字、点、连字符，且至少含一个点、顶域长度 ≥ 2：
     * 这类地址进 `HttpUrl` 不会抛异常，也不需要 DNS 预检就能先排除明显的垃圾值。
     */
    fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        if (!host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return false
        val labels = host.split('.')
        if (labels.size < 2) return false
        if (labels.any { it.isEmpty() || it.startsWith('-') || it.endsWith('-') }) return false
        return labels.last().length >= 2
    }

    /**
     * 按优先级选出第一个探测通过的主机。
     *
     * @param candidates `(主机, level)`，level 越小越优先；同名主机只保留最小 level。
     * @param fallbacks 远程全部失败时依次尝试的内置主机。
     * @return 可用主机名（不含协议）；全部失败返回 null，调用方保留当前值。
     */
    suspend fun resolve(
        client: OkHttpClient,
        candidates: List<Pair<String, Int>>,
        fallbacks: List<String>,
    ): String? {
        val ordered =
            candidates
                .map { (url, level) -> normalizeHost(url) to level }
                .filter { isValidHost(it.first) }
                // 同名主机取最小 level：配置里重复写一条不会让顺序错乱
                .groupBy({ it.first }, { it.second })
                .map { (host, levels) -> host to (levels.minOrNull() ?: Int.MAX_VALUE) }
                .sortedBy { it.second }
                .map { it.first }

        for (host in (ordered + fallbacks.map(::normalizeHost)).distinct()) {
            if (probe(client, host)) return host
        }
        return null
    }

    /**
     * 该主机是否在按 API 协议响应。
     *
     * 只看三件事：HTTP 2xx、正文是 JSON 对象、带 `code` 成员。之所以不校验 `code == 200`，
     * 是因为限流与强制升级都会返回 210，而它们证明"这个主机是 API"这一点同样成立。
     */
    suspend fun probe(
        client: OkHttpClient,
        host: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!isValidHost(host)) return@withContext false
            val request =
                Request
                    .Builder()
                    .url("https://$host$PROBE_PATH")
                    // 探测同样走真实头表：UA/version 组合不对时，服务端可能直接返回裸 error，
                    // 那时"探不通"是正确结论，而不是误判。
                    //
                    // `accept` 与 `webp` 不能省：详情组（mapi.*）上缺任一项都回裸 `error`，
                    // 于是所有详情主机全被判死、`URL.CopyMangaDetail` 永远停在旧值。
                    // 2026-11-17 实测：mapi 缺 `webp` 返回 `error`，补上即 `code:200`。
                    .header("user-agent", CopyProbeHeaders.USER_AGENT)
                    .header("platform", CopyProbeHeaders.PLATFORM)
                    .header("version", CopyProbeHeaders.VERSION)
                    .header("accept", "*/*")
                    .header("webp", CopyProbeHeaders.WEBP)
                    .build()
            val clientWithTimeout =
                client
                    .newBuilder()
                    .callTimeout(PROBE_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .build()
            try {
                clientWithTimeout.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use false
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use false
                    val obj =
                        runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
                            ?: return@use false
                    obj.containsKey("code")
                }
            } catch (_: IOException) {
                // 连接被拒、TLS 断开、超时都归为"不可用"，这是探测的正常结果而非异常
                false
            } catch (_: IllegalArgumentException) {
                // HttpUrl 解析失败，同样是"不可用"
                false
            }
        }

    /**
     * 探测请求头。
     *
     * 与业务头表分开一份常量而不是复用它：站点选择发生在头表被远程补丁改写之前，
     * 而补丁可能把 `version` 改成服务端已拒绝的值——用被改坏的头去探测，
     * 会把所有站点都判成不可用。这里固定一组实测可用的值。
     */
    private object CopyProbeHeaders {
        const val USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) " +
                "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"
        const val PLATFORM = "1"
        const val VERSION = "3.1.1"

        /** 详情组主机的必需头之一；缺失时 mapi 直接回裸 `error`。 */
        const val WEBP = "1"
    }
}
