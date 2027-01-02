package com.crow.cutmangax.model.di

import android.text.TextUtils
import android.util.Log
import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.network.FlowCallAdapterFactory
import com.crow.cutmangax.BuildConfig
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings.PMXAPI
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.network.okhttp.MangaXProgressResponseBody
import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import org.koin.core.qualifier.named
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal val publicHttp = named("config-and-site-probes")

// 只记录请求类型和状态码，重定向地址可能携带临时签名。
private fun OkHttpClient.Builder.debugStatus() =
    apply {
        if (BuildConfig.DEBUG) {
            addInterceptor { chain ->
                val request = chain.request()
                val name = request.url.pathSegments.last()
                val label =
                    when {
                        name in
                            setOf(
                                "notice.json",
                                "update.json",
                                "notice.json.sig",
                                "update.json.sig",
                                "site.json",
                                "site.json.sig",
                            )
                        -> name
                        "bookshelf" in request.url.pathSegments || "subscribe" in request.url.pathSegments -> "bookshelf"
                        else -> request.url.host
                    }
                Log.d("CutmangaxHttp", "--> ${request.method} $label")
                chain.proceed(request).also { Log.d("CutmangaxHttp", "<-- ${it.code} $label") }
            }
        }
    }

val networkModule =
    module {

        single<OkHttpClient>(publicHttp) {
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .debugStatus()
                .build()
        }

        // 安装包沿用公开请求通道，禁止携带站点凭据或在重定向时降级到明文。
        single<Call.Factory> {
            get<OkHttpClient>(publicHttp).newBuilder().followSslRedirects(false).build()
        }

        /**
         * 默认Okhttp
         * 2023-06-16 21:39:31 周五 下午
         */
        single<OkHttpClient> {
            OkHttpClient
                .Builder()
                // 每次重定向都重新核对目标，避免代理凭据被转发给第三方。
                .addNetworkInterceptor { chain ->
                    val original = chain.request()
                    val url = original.url
                    val builder = original.newBuilder().removeHeader("x-api-key")
                    if (url.isHttps && url.port == 443 && url.host == URL.WUYA_API_IMAGE &&
                        MangaXPreferencesConfig.mApiImageProxyEnable
                    ) {
                        MangaXPreferencesConfig.mApiSecret
                            ?.takeIf { it.length >= 20 }
                            ?.let { builder.header("x-api-key", it) }
                    }
                    chain.proceed(builder.build())
                }.addInterceptor { chain ->
                    var request = chain.request()
                    val api = request.header(PMXAPI)
//                "pmx api [${api}] request url is ${request.url}".log()
                    when (api) {
                        "0" -> {
                            chain.proceed(request)
                        }
                        "1" -> {
                            // 时间戳必须每请求新鲜，所以三个鉴权头不能放进静态头表；
                            // 取值与算法来自官方客户端分析，见 CopyMangaSigner。
                            request =
                                request
                                    .newBuilder()
                                    .apply {
                                        com.crow.mangax.tools.digest.CopyMangaSigner
                                            .authHeaders()
                                            .forEach { (key, value) -> header(key, value) }
                                    }.build()
                            val useProxy =
                                MangaXPreferencesConfig.mApiProxyEnable &&
                                    (MangaXPreferencesConfig.mApiSecret?.length ?: 0) >= 20
                            val baseUrl = if (useProxy) URL.WUYA_API_ROUTE else URL.CopyManga
                            val httpUrl =
                                baseUrl
                                    .toHttpUrl()
                                    .newBuilder()
                                    .encodedPath(request.url.encodedPath)
                                    .encodedQuery(request.url.encodedQuery)
                                    .build()
                            chain.proceed(
                                request
                                    .newBuilder()
                                    .url(httpUrl)
                                    .headers(
                                        request.headers
                                            .newBuilder()
                                            .set("Host", httpUrl.host)
                                            .removeAll(PMXAPI)
                                            .removeAll("x-api-key")
                                            .build(),
                                    ).build(),
                            )
                        }
                        "2" -> {
                            val httpUrl =
                                URL.HotManga
                                    .toHttpUrl()
                                    .newBuilder()
                                    .encodedPath(request.url.encodedPath)
                                    .encodedQuery(request.url.encodedQuery)
                                    .build()
                            chain.proceed(
                                request
                                    .newBuilder()
                                    .url(httpUrl)
                                    .headers(
                                        request.headers
                                            .newBuilder()
                                            .removeAll(PMXAPI)
                                            .set("Host", httpUrl.host)
                                            .build(),
                                    ).build(),
                            )
                        }
                        "4" -> {
                            // 详情组：详情、章节表、章节图片只有 mapi.* 提供，见 URL.CANDIDATE_COPY_DETAIL_HOSTS。
                            // 与 "1" 一样先补签名头：这些请求同样走官方客户端的鉴权规则，
                            // 只是主机不同；服务端当前不校验，但保留可以让启用校验时不必再改。
                            request =
                                request
                                    .newBuilder()
                                    .apply {
                                        com.crow.mangax.tools.digest.CopyMangaSigner
                                            .authHeaders()
                                            .forEach { (key, value) -> header(key, value) }
                                    }.build()
                            val httpUrl =
                                URL.CopyMangaDetail
                                    .toHttpUrl()
                                    .newBuilder()
                                    .encodedPath(request.url.encodedPath)
                                    .encodedQuery(request.url.encodedQuery)
                                    .build()
                            chain.proceed(
                                request
                                    .newBuilder()
                                    .url(httpUrl)
                                    .headers(
                                        request.headers
                                            .newBuilder()
                                            .set("Host", httpUrl.host)
                                            .removeAll(PMXAPI)
                                            .removeAll("x-api-key")
                                            .build(),
                                    ).build(),
                            )
                        }
                        "3" -> {
                            val url = request.url
                            val imageRequest =
                                request
                                    .newBuilder()
                                    .headers(
                                        request.headers
                                            .newBuilder()
                                            .removeAll(PMXAPI)
                                            .build(),
                                    ).build()
                            if (url.encodedPath.endsWith(".apk")) {
                                val urlString = request.url.toString()
                                val progressListener = MangaXProgressFactory.takeProgressListener(urlString)
                                val response = chain.proceed(imageRequest)
                                if (progressListener == null) {
                                    response
                                } else {
                                    response
                                        .newBuilder()
                                        .body(
                                            MangaXProgressResponseBody(urlString, progressListener, response.body),
                                        ).build()
                                }
                            } else {
                                chain.proceed(imageRequest)
                            }
                        }
                        else -> {
                            // 图片或者其他
                            val urlString = request.url.toString()
                            val progressListener = MangaXProgressFactory.takeProgressListener(urlString)
                            val response = chain.proceed(request)
                            if (progressListener == null) {
                                response
                            } else {
                                response
                                    .newBuilder()
                                    .body(MangaXProgressResponseBody(urlString, progressListener, response.body))
                                    .build()
                            }
                        }
                    }
                }
                // 这里刻意使用 OkHttp 默认解析器：自定义的 OkHttpDNS 会拿解析结果里的
                // 最后一个地址再解析一次，把请求发到 API 主机不可达的地址，见类注释。
                .debugStatus()
                // 不覆盖 sslSocketFactory / hostnameVerifier：用 OkHttp 默认（系统信任链 + 主机名校验）。
                // 曾经这里挂的是"信任一切"的 TrustManager，等于允许任意自签证书冒充 API 与配置主机，
                // 明文读得到登录 token。实测所有在用的主机证书链都能通过系统根校验，不需要宽松策略。
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                // 官方 3.0.9 Flutter 客户端仅使用 HTTP/1.1：HTTP/2 HPACK 会把 X-Auth-* 等自定义头名强制小写化，
                // 锁定 HTTP/1.1 可保持请求头名与官方客户端逐字节一致，规避风控或大小写敏感中间件拦截。
                .protocols(listOf(Protocol.HTTP_1_1))
                .build()
        }

        /**
         * 默认Retrofit
         * 2023-06-16 21:40:42 周五 下午
         */
        single {
            Retrofit
                .Builder()
                .baseUrl("https://www.www.com")
                .client(get())
                .addCallAdapterFactory(FlowCallAdapterFactory.create())
                // 包一层转换器：响应体里出现非空成员的显式 null、或缺 results 信封时，
                // 修补后重试一次，见 lib_mangax 的 LenientConverterFactory。
                .addConverterFactory(
                    com.crow.mangax.network.okhttp.LenientConverterFactory(
                        baseJson,
                        baseJson.asConverterFactory("application/json".toMediaType()),
                    ),
                ).build()
        }
    }

/**
 * 保留作参考，当前没有调用点，客户端使用 OkHttp 默认的 DNS 解析。
 *
 * 原实现先解析主机，再对返回列表里最后一个地址重新解析：
 *
 *     for (inetAddress in ips) { mIpString = inetAddress.hostAddress }
 *     return listOf(*InetAddress.getAllByName(mIpString))
 *
 * 列表末尾通常是 IPv6 地址，实测指向过 api.copy202602.com 的一个无法连通的地址，
 * 请求直接失败。另外 `mIpString` 被不同主机的并发查询共享，没有任何同步。
 * 系统解析器对本 API 主机返回的地址可用，因此 [networkModule] 里已去掉这个调用点。
 */
@Suppress("unused")
class OkHttpDNS : Dns {
    private var mIpString: String? = null

    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        Log.d("OkHttpDNS", "hostname----:$hostname")
        if (TextUtils.isEmpty(hostname)) return Dns.SYSTEM.lookup(hostname)

        // 根据域名获取IP
        val ips = InetAddress.getAllByName(hostname)
        for (inetAddress in ips) {
            mIpString = inetAddress.hostAddress
            Log.d("OkHttpDNS", "mIpString----:$mIpString")
        }

        return if (null != mIpString && !TextUtils.isEmpty(mIpString)) {
            listOf(*InetAddress.getAllByName(mIpString))
        } else {
            Dns.SYSTEM.lookup(hostname)
        }
    }
}
