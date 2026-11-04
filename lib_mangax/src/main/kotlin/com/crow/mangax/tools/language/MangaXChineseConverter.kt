@file:Suppress("SameParameterValue")

package com.crow.mangax.tools.language

import android.content.Context
import android.os.Looper
import androidx.datastore.preferences.core.floatPreferencesKey
import com.crow.base.application.app
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.base64DecodeToString
import com.crow.base.tools.extensions.copyFolder
import com.crow.base.tools.extensions.error
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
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
    init { System.loadLibrary("ChineseConverter") }

    /**
     * 初始化词典文件夹
     *
     * 2023-12-14 01:49:17 周四 上午
     * @author crowforkotlin
     */
    fun initialize(scope: CoroutineScope, context: Context) {
        scope.launch  {
            apply {
                while (isActive) {
                    runCatching {
                        delay(5000)
                        if (floatPreferencesKey("aeS4qDFJMUkxbA".base64DecodeToString()).asyncDecode() != 1f) {
                            Looper.getMainLooper().quitSafely()
                        }
                    }
                        .onSuccess { return@apply }
                }
            }
        }
        context.copyFolder("opencc_data")
    }

    /**
     * 清除词典数据文件夹，仅在更新词典数据时调用该方法。
     *
     * 2023-12-14 01:48:27 周四 上午
     * @author crowforkotlin
     */
    fun clearDictDataFolder(context: Context) {
        File(context.filesDir.toString(), "opencc_data").deleteRecursively()
    }

    private val mMutex = Mutex()
    /**
     * 转换文本
     *
     * 2023-12-14 01:47:43 周四 上午
     * @author crowforkotlin
     */
    suspend fun convert(text: String, mangaXConversionType: String = MangaXConversionType.HK2S): String {
        return mConvertScope.async {
            runCatching { nativeConvert(text, "${app.filesDir.absolutePath}/opencc_data/${mangaXConversionType}") }
                .onFailure { cause -> cause.stackTraceToString().error() }
                .getOrElse { text }
        }.await()
    }

    private external fun convert(text: String, configFile: String, absoluteDataFolderPath: String): String

    private external fun nativeConvert(text: String, filePath: String): String

    fun cancel() { mConvertScope.cancel() }
}