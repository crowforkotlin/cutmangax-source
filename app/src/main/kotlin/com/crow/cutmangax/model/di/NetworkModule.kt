package com.crow.cutmangax.model.di

import android.text.TextUtils
import android.util.Log
import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.log
import com.crow.base.tools.network.FlowCallAdapterFactory
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings.PMXAPI
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.network.okhttp.MangaXProgressResponseBody
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit


val networkModule = module {

    /**
     * 默认Okhttp
     * 2023-06-16 21:39:31 周五 下午
     */
    single<OkHttpClient> {
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                var request = chain.request()
                val api = request.header(PMXAPI)
//                "pmx api [${api}] request url is ${request.url}".log()
                when(api) {
                    "0" -> { chain.proceed(request) }
                    "1" -> {
                        // 时间戳必须每请求新鲜，所以三个鉴权头不能放进静态头表；
                        // 取值与算法来自官方客户端分析，见 CopyMangaSigner。
                        request = request.newBuilder()
                            .apply {
                                com.crow.mangax.tools.digest.CopyMangaSigner.authHeaders()
                                    .forEach { (key, value) -> header(key, value) }
                            }
                            .build()
                        val httpUrl = if(!MangaXPreferencesConfig.mApiProxyEnable) {
                            URL.CopyManga
                                .toHttpUrl()
                                .newBuilder()
                                .encodedPath(request.url.encodedPath)
                                .encodedQuery(request.url.encodedQuery)
                                .build()
                        } else {
                            if ((MangaXPreferencesConfig.mApiSecret?.length ?: 0) >= 20) {
                                URL.WUYA_API_ROUTE
                                    .toHttpUrl()
                                    .newBuilder()
                                    .encodedPath(request.url.encodedPath)
                                    .encodedQuery(request.url.encodedQuery)
                                    .build()
                            } else {
                                URL.CopyManga
                                    .toHttpUrl()
                                    .newBuilder()
                                    .encodedPath(request.url.encodedPath)
                                    .encodedQuery(request.url.encodedQuery)
                                    .build()
                            }
                        }
                        chain.proceed(
                           request.newBuilder()
                               .url(httpUrl)
                               .headers(
                                   request.headers
                                       .newBuilder()
                                       .add("host", httpUrl.host)
                                       .removeAll(PMXAPI)
                                       .removeAll("x-api-key")
                                       .build()
                               )
                               .build()
                       )
                    }
                    "2" -> {
                        val httpUrl = URL.HotManga
                            .toHttpUrl()
                            .newBuilder()
                            .encodedPath(request.url.encodedPath)
                            .encodedQuery(request.url.encodedQuery)
                            .build()
                        chain.proceed(
                            request.newBuilder()
                                .url(httpUrl)
                                .headers(
                                    request.headers
                                        .newBuilder()
                                        .removeAll(PMXAPI)
                                        .add("Host", httpUrl.host)
                                        .build()
                                )
                                .build()
                        )
                    }
                    "3" -> {
                        val url = request.url
                        val _request = request.newBuilder()
                            .headers(
                                request.headers
                                    .newBuilder()
                                    .removeAll(PMXAPI)
                                    .build()
                            )
                            .build()
                        if(url.encodedPath.endsWith(".apk")) {
                            val urlString = request.url.toString()
                            val progressFactory = MangaXProgressFactory.getProgressFactory(urlString)
                            val response = chain.proceed(_request)
                            if (progressFactory == null) {
                                response
                            } else {
                                response
                                    .newBuilder()
                                    .body(MangaXProgressResponseBody(urlString, progressFactory.mRequestProgressListener, response.body))
                                    .build()
                            }
                        } else {
                            chain.proceed(_request)
                        }
                    }
                    else -> {
                        // 图片或者其他
                        request = if (MangaXPreferencesConfig.mApiImageProxyEnable) {
                            val secret = MangaXPreferencesConfig.mApiSecret
                            if ((secret?.length ?: 0) >= 20) {
                                request.newBuilder()
                                    .addHeader("x-api-key", secret ?: "")
                                    .build()
                            } else {
                                request
                            }
                        } else {
                            request
                        }
                        val urlString = request.url.toString()
                        val progressFactory = MangaXProgressFactory.getProgressFactory(urlString)
                        val response = chain.proceed(request)
                        if (progressFactory == null) {
                            response
                        } else {
                            response
                                .newBuilder()
                                .body(MangaXProgressResponseBody(urlString, progressFactory.mRequestProgressListener, response.body))
                                .build()
                        }
                    }
                }
            }
            // 这里刻意使用 OkHttp 默认解析器：自定义的 OkHttpDNS 会拿解析结果里的
            // 最后一个地址再解析一次，把请求发到 API 主机不可达的地址，见类注释。
            .addInterceptor(
                HttpLoggingInterceptor(object : HttpLoggingInterceptor.Logger {
                    override fun log(message: String) {
                        Log.d("CutmangaxHttp", message)
                    }
                }).apply {
                    // 客户端尚未发布且响应结构仍在调整，调试期记录完整响应体。
                    // 发版前改回 HttpLoggingInterceptor.Level.BASIC。
                    level = HttpLoggingInterceptor.Level.BODY
                }
            )
            // 不覆盖 sslSocketFactory / hostnameVerifier：用 OkHttp 默认（系统信任链 + 主机名校验）。
            // 曾经这里挂的是"信任一切"的 TrustManager，等于允许任意自签证书冒充 API 与配置主机，
            // 明文读得到登录 token。实测所有在用的主机证书链都能通过系统根校验，不需要宽松策略。
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        .build()
    }

    /**
     * 默认Retrofit
     * 2023-06-16 21:40:42 周五 下午
     */
    single {
        Retrofit.Builder()
            .baseUrl("https://www.www.com")
            .client(get())
            .addCallAdapterFactory(FlowCallAdapterFactory.create())
            // 包一层转换器：响应体里出现非空成员的显式 null、或缺 results 信封时，
            // 修补后重试一次，见 lib_mangax 的 LenientConverterFactory。
            .addConverterFactory(
                com.crow.mangax.network.okhttp.LenientConverterFactory(
                    baseJson,
                    baseJson.asConverterFactory("application/json".toMediaType())
                )
            )
            .build()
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

        //根据域名获取IP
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