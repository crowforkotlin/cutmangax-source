package com.crow.pastemanga.model.di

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
            .dns(OkHttpDNS())
            .sslSocketFactory(SSLSocketClient.sSLSocketFactory, SSLSocketClient.geX509tTrustManager())
            .hostnameVerifier(SSLSocketClient.hostnameVerifier)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
//            .retryOnConnectionFailure(true)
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
            .addConverterFactory(MoshiConverterFactory.create(baseMoshi))
            .build()
    }
}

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