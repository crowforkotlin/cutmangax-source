package com.crow.cutmangax.model.di

import android.text.TextUtils
import android.util.Log
import androidx.multidex.BuildConfig
import com.crow.base.tools.extensions.baseMoshi
import com.crow.base.tools.extensions.log
import com.crow.base.tools.network.FlowCallAdapterFactory
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings.PMXAPI
import com.crow.mangax.model.MangaXStrings.URL
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.mangax.network.okhttp.MangaXProgressResponseBody
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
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
                        // Per-request auth headers: the timestamp must be fresh, so these
                        // cannot live in the static header map. Values and algorithm come
                        // from the official client analysis, see CopyMangaSigner.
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
            // OkHttp's default resolver is used on purpose: the custom OkHttpDNS
            // re-resolved the last address of the answer list, which sent requests
            // to an unreachable address for the API host. See the class comment.
            .addInterceptor(
                HttpLoggingInterceptor(object : HttpLoggingInterceptor.Logger {
                    override fun log(message: String) {
                        Log.d("CutmangaxHttp", message)
                    }
                }).apply {
                    // The app is pre-release and its responses failed to parse, so
                    // full bodies are logged while debugging. Drop to BASIC before
                    // shipping.
                    level = HttpLoggingInterceptor.Level.BODY
                }
            )
            .sslSocketFactory(SSLSocketClient.sSLSocketFactory, SSLSocketClient.geX509tTrustManager())
            .hostnameVerifier(SSLSocketClient.hostnameVerifier)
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
            // Wraps the Moshi converter so a body that carries an explicit null for
            // a non-null model property is retried with the nulls removed. See
            // LenientConverterFactory in lib_mangax.
            .addConverterFactory(
                com.crow.mangax.network.okhttp.LenientConverterFactory(
                    com.crow.base.tools.extensions.baseMoshi,
                    MoshiConverterFactory.create(com.crow.base.tools.extensions.baseMoshi)
                )
            )
            .build()
    }
}

/**
 * Kept for reference only; the client now uses OkHttp's default resolver.
 *
 * The original implementation resolved the host, then re-resolved the last
 * address of the returned list:
 *
 *     for (inetAddress in ips) { mIpString = inetAddress.hostAddress }
 *     return listOf(*InetAddress.getAllByName(mIpString))
 *
 * On the emulator the list ends with IPv6 addresses, and on the host it ended
 * with a Baidu Cloud address for api.copy202602.com, so connections went to an
 * address that answered nothing. There is also no synchronisation on
 * mIpString, which is shared across concurrent lookups for different hosts.
 *
 * The system resolver already returns a working address for the API host, so the
 * call site in [networkModule] was removed. See README.cutmangax.md section 3.6.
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