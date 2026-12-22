package com.crow.module_main.ui.viewmodel

import android.graphics.Bitmap
import android.os.Environment
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.io.File
import java.io.FileOutputStream

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_main.ui.viewmodel
 * @Time: 2023/7/2 21:48
 * @Author: CrowForKotlin
 * @Description: ImageViewModel
 * @formatter:on
 **************************/
class ImageViewModel : BaseMviViewModel<BaseMviIntent>() {
    companion object {
        private const val DCIM_NAME = "PasteMangaX"
    }

    fun saveBitmapToDCIM(
        context: android.content.Context,
        bitmap: Bitmap,
        name: String,
    ): Flow<Pair<String?, BaseViewState>> =
        flow<Pair<String?, BaseViewState>> {
            val filename = "${name.substringAfterLast('/').take(80)}_${System.currentTimeMillis()}.png"
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val resolver = context.contentResolver
                val values =
                    android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename)
                        put("mime_type", "image/png")
                        put("relative_path", "DCIM/$DCIM_NAME")
                        put("is_pending", 1)
                    }
                val uri = checkNotNull(resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
                try {
                    checkNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    values.clear()
                    values.put("is_pending", 0)
                    check(resolver.update(uri, values, null, null) > 0)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                emit("DCIM/$DCIM_NAME/$filename" to BaseViewState.Success)
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), DCIM_NAME)
                dir.mkdirs()
                val file = File(dir, filename)
                FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                emit(file.absolutePath to BaseViewState.Success)
            }
        }.onStart { emit(null to BaseViewState.Loading) }
            .catch { cause -> emit(null to BaseViewState.Error(msg = cause.message)) }
            .flowOn(Dispatchers.IO)
}
