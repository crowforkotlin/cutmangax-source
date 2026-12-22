@file:Suppress("UNCHECKED_CAST")

package com.crow.cutmangax.model.di

import UpdateDialog
import android.content.Context
import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.LifecycleCoroutineScope
import com.crow.base.application.type.BaseValue
import com.crow.base.model.bean.BaseActivityContextBean
import com.crow.base.tools.extensions.log
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.mangax.config.ConfigRepository
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.factory.IMangaXFactory
import com.crow.mangax.network.okhttp.MangaXProgressFactory
import com.crow.module_anime.network.AnimeRepository
import com.crow.module_book.network.BookRepository
import com.crow.module_bookshelf.network.BookShelfRepository
import com.crow.module_discover.network.DiscoverRepository
import com.crow.module_home.network.HomeRepository
import com.crow.module_main.model.config.Notice
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.network.AppRepository
import com.crow.module_main.network.MainRepository
import com.crow.module_main.ui.view.NoticeDialog
import com.crow.module_mine.network.MineRepository
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * ⦁ 工厂模块
 *
 * ⦁ 2024-10-26 23:50:35 周六 下午
 * @author crowforkotlin
 */
val factoryModule =
    module {
        factory { HomeRepository(get()) }
        single { ConfigRepository(get(publicHttp), com.crow.base.tools.extensions.baseJson, MangaXStrings.Repository.MIRRORS) }
        single { AppRepository(get()) }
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

                MangaXStrings.UpdateDialog -> {
                    (baseValue.mValue as BaseActivityContextBean).also {
                        UpdateDialog.show(
                            it.mActivity.supportFragmentManager,
                            it.mValue as UpdateInfo,
                        )
                    }
                }

                BaseMviFragment.MVI_FRAGMENT_VIEW_DESTROY -> {
                    MangaXProgressFactory.clear()
                }

                else -> {
                    error("unknown name!")
                }
            }
        }
    }
