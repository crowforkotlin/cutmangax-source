@file:Suppress("SameParameterValue")

package com.crow.mangax.tools.language

import android.content.Context
import com.crow.base.application.app
import com.crow.base.tools.extensions.copyFolder
import com.crow.base.tools.extensions.error
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import java.io.File
import java.util.concurrent.Executors

/**
 * 中文转化工具
 *
 * 2023-12-14 01:51:12 周四 上午
 * @author crowforkotlin
 */
object MangaXChineseConverter {
    /**
     * 转换协程作用域
     *
     * 2023-12-14 01:44:12 周四 上午
     * @author crowforkotlin
     */
    private val mConvertScope = CoroutineScope(Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    /**
     * 加载动态库
     *
     * 2023-12-14 01:46:59 周四 上午
     * @author crowforkotlin
     */
    init {
        System.loadLibrary("ChineseConverter")
    }

    /**
     * 初始化词典文件夹
     *
     * 2023-12-14 01:49:17 周四 上午
     * @author crowforkotlin
     */
    fun initialize(
        scope: CoroutineScope,
        context: Context,
    ) {
        // 词典首次启动时从 assets 复制到 filesDir；转换本身在 native 完成。
        // 这里曾有一段"5 秒后检查 DataStore 键、不匹配就 quitSafely()"的逻辑，
        // 它是原作者的反调试手段，对任何重打包的客户端都会杀掉进程，已移除。
        context.copyFolder("opencc_data")
    }

    /**
     * 清除词典数据文件夹，仅在更新词典数据时调用该方法。
     *
     * 2023-12-14 01:48:27 周四 上午
     * @author crowforkotlin
     */
    fun clearDictDataFolder(context: Context) {
        // native 侧按路径缓存了 converter，删掉词典后必须一并丢弃，否则旧 converter 还持有已删除的词典。
        nativeClearConverterCache()
        File(context.filesDir.toString(), "opencc_data").deleteRecursively()
    }

    /**
     * 转换文本
     *
     * 2023-12-14 01:47:43 周四 上午
     * @author crowforkotlin
     */
    suspend fun convert(
        text: String,
        mangaXConversionType: String = MangaXConversionType.HK2S,
    ): String =
        mConvertScope
            .async {
                runCatching { nativeConvert(text, "${app.filesDir.absolutePath}/opencc_data/$mangaXConversionType") }
                    .onFailure { cause -> cause.stackTraceToString().error() }
                    .getOrElse { text }
            }.await()

    // native 侧按配置文件路径缓存 converter，因此这里每次只传路径，重复加载不会发生。
    private external fun nativeConvert(
        text: String,
        filePath: String,
    ): String

    private external fun nativeClearConverterCache()

    fun cancel() {
        mConvertScope.cancel()
    }
}
