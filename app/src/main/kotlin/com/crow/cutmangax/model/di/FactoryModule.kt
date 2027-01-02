@file:Suppress("UNCHECKED_CAST")

package com.crow.cutmangax.model.di

import android.os.Build
import android.os.SystemClock
import com.crow.base.application.app
import com.crow.base.application.type.BaseValue
import com.crow.base.model.bean.BaseActivityContextBean
import com.crow.base.tools.extensions.baseJson
import com.crow.base.tools.extensions.getCurrentVersionCode
import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.factory.IMangaXFactory
import com.crow.module_anime.network.AnimeRepository
import com.crow.module_book.network.BookRepository
import com.crow.module_bookshelf.network.BookShelfRepository
import com.crow.module_discover.network.DiscoverRepository
import com.crow.module_home.network.HomeRepository
import com.crow.module_main.model.config.Notice
import com.crow.module_main.network.AppRepository
import com.crow.module_main.network.GitHubReleaseSource
import com.crow.module_main.network.MainRepository
import com.crow.module_main.network.UpdateRepository
import com.crow.module_main.ui.view.NoticeDialog
import com.crow.module_main.ui.viewmodel.UpdateMonitor
import com.crow.module_mine.network.MineRepository
import okhttp3.OkHttpClient
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * ⦁ 工厂模块
 *
 * ⦁ 2024-10-26 23:50:35 周六 下午
 * @author crowforkotlin
 */
val factoryModule =
    module {
        factory { HomeRepository(get()) }
        single { ConfigRepository(get(publicHttp), baseJson, MangaXStrings.Repository.MIRRORS) }
        single { AppRepository(get(), File(app.cacheDir, "verified-notice-v1.bin")) }
        single {
            val client = get<OkHttpClient>(publicHttp)
            // 单独限制版本请求的耗时，避免某个镜像阻塞另一个来源的结果。
            val signedClient = client.newBuilder().callTimeout(5, TimeUnit.SECONDS).build()
            UpdateRepository(
                ConfigRepository(signedClient, baseJson, MangaXStrings.Repository.MIRRORS),
                GitHubReleaseSource(client, Build.SUPPORTED_ABIS.toList()),
                getCurrentVersionCode(),
            )
        }
        single { UpdateMonitor(get<UpdateRepository>()::check, SystemClock::elapsedRealtime) }
        factory { MainRepository(get()) }
        factory { BookRepository(get()) }
        factory { MineRepository(get()) }
        factory { BookShelfRepository(get()) }
        factory { DiscoverRepository(get()) }
        factory { AnimeRepository(get()) }

        factory<Any>(named(MangaXStrings.FactoryImpl)) { (baseValue: BaseValue) ->
            when (baseValue.mName) {

                MangaXStrings.FactoryImpl -> {
                    (baseValue.mValue as IMangaXFactory<Any, Any>).transform()
                }

                MangaXStrings.NoticeDialog -> {
                    (baseValue.mValue as BaseActivityContextBean).also {
                        NoticeDialog(it.mActivity, it.mLayoutInflater, it.mLifecycleScope, it.mValue as Notice)
                    }
                }

                else -> {
                    error("unknown name!")
                }
            }
        }
    }
