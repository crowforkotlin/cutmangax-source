@file:Suppress(
    "unused",
    "SpellCheckingInspection",
)

package com.crow.mangax.tools.extensions

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.LinearLayoutCompat
import androidx.core.view.setPadding
import androidx.lifecycle.LifecycleCoroutineScope
import coil3.asDrawable
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowConversionToBitmap
import coil3.request.placeholder
import coil3.request.transformations
import coil3.size.Scale
import coil3.transform.CircleCropTransformation
import com.crow.base.application.app
import com.crow.base.application.type.BaseValue
import com.crow.base.tools.extensions.dp2px
import com.crow.base.tools.extensions.newMaterialDialog
import com.crow.base.tools.extensions.px2dp
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.view.event.BaseEvent
import com.crow.base.ui.viewmodel.BaseViewState
import com.crow.mangax.R
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.factory.IMangaXFactory
import com.crow.mangax.model.resp.MangaXContentInvalidResp
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.divider.MaterialDivider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import org.koin.java.KoinJavaComponent.getKoin
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR

const val MODE_COPY = 0
const val MODE_HOT = 1

/**
 * 列表卡片的像素尺寸。
 *
 * 原公式 `width / (3 - width/height)` 只在**竖屏**成立（width/height≈0.45）。
 * 现在应用支持横屏，横屏下 width/height≈2.2，分母变成 0.78，
 * 算出来的高度会是 4000+ px —— 卡片被放大到整屏，列表里只看得到一张封面。
 *
 * 这里固定用「短边当宽、长边当高」：竖屏结果与原来完全一致，
 * 横屏也不会因为方向变化把尺寸算飞。
 */
val appComicCardHeight: Int by lazy {
    val metrics = app.resources.displayMetrics
    val shortSide = minOf(metrics.widthPixels, metrics.heightPixels).toFloat()
    val longSide = maxOf(metrics.widthPixels, metrics.heightPixels).toFloat()
    (shortSide / (3.0 - shortSide / longSide)).toInt()
}
val appComicCardWidth: Int by lazy { (appComicCardHeight / 1.25).toInt() }
val appDp10 by lazy { app.px2dp(app.resources.getDimensionPixelSize(baseR.dimen.base_dp10).toFloat()).toInt() }
val appEvent by lazy { BaseEvent.newInstance(BaseEvent.BASE_FLAG_TIME_1000 shl 1) }

private val formatter by lazy { DecimalFormat("###,###.##", DecimalFormatSymbols(Locale.US).also { it.groupingSeparator = '.' }) }

/**
 * 格式化热度字符串
 *
 * 2023-12-14 21:31:10 周四 下午
 * @author crowforkotlin
 */
@SuppressLint("DefaultLocale")
fun formatHotValue(value: Int): String {
    return if (!MangaXPreferencesConfig.mHotAccurateDisplay) {
        return when {
            value >= 10_000_000 -> {
                String.format("%.1fW", value / 10_000.0)
            }
            value >= 1_000_000 -> {
                String.format("%.1fW", value / 10_000.0)
            }
            value >= 100_000 -> {
                String.format("%.1fW", value / 10_000.0)
            }
            value >= 10_000 -> {
                String.format("%.1fW", value / 10_000.0)
            }
            value >= 1000 -> {
                String.format("%.1fK", value / 1000.0)
            }
            else -> value.toString()
        }
    } else {
        when {
            value >= 10000 -> {
                formatter.applyPattern("#,#### W")
                formatter.format(value)
            }

            value >= 1000 -> {
                formatter.applyPattern("#,### K")
                formatter.format(value)
            }

            else -> value.toString()
        }
    }
}

/**
 * 可扩展字符串
 *
 * 2023-12-14 21:30:25 周四 下午
 * @author crowforkotlin
 */
fun String.getSpannableString(
    color: Int,
    start: Int,
    end: Int = length,
): SpannableString = SpannableString(this).also { it.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

/**
 * 处理Token错误
 *
 * 2023-12-14 21:27:10 周四 下午
 * @author crowforkotlin
 */
fun View.processTokenError(
    code: Int,
    msg: String?,
    onCancel: (MaterialAlertDialogBuilder) -> Unit = { },
    onConfirm: (MaterialAlertDialogBuilder) -> Unit,
) {
    runCatching { toTypeEntity<MangaXContentInvalidResp>(msg)?.mResults ?: throw IllegalStateException("parse exception!") }
        .onSuccess {
            context.newMaterialDialog { dialog ->
                dialog.setCancelable(false)
                val linear = LinearLayoutCompat(context)
                val divider = MaterialDivider(context)
                val textView = TextView(context)
                val dp10 = resources.getDimensionPixelSize(baseR.dimen.base_dp10)
                linear.layoutParams =
                    LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                linear.orientation = LinearLayoutCompat.VERTICAL
                divider.layoutParams =
                    LinearLayoutCompat
                        .LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            context.px2dp(resources.getDimensionPixelSize(baseR.dimen.base_dp1).toFloat()).toInt(),
                        ).also {
                            it.setMargins(0, dp10, 0, 0)
                        }
                textView.text = context.getString(R.string.mangax_token_error)
                textView.textSize = 18f
                textView.setPadding(context.resources.getDimensionPixelSize(baseR.dimen.base_dp20))
                textView.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
                textView.gravity = Gravity.CENTER or Gravity.CENTER_VERTICAL
                linear.addView(divider)
                linear.addView(textView)
                dialog.setView(linear)
                dialog.setTitle(context.getString(R.string.mangax_tips))
                dialog.setPositiveButton(context.getString(R.string.mangax_confirm)) { _, _ -> onConfirm(dialog) }
                dialog.setNegativeButton(context.getString(R.string.mangax_cancel)) { _, _ -> onCancel(dialog) }
            }
        }.onFailure {
            if (code == BaseViewState.Error.UNKNOW_HOST) {
                this.showSnackBar(msg ?: app.getString(mangaR.string.mangax_loading_error))
            } else {
                toast(app.getString(R.string.mangax_unknow_error))
            }
        }
}

inline fun LifecycleCoroutineScope.tryConvert(
    text: String,
    crossinline result: (String) -> Unit,
): Job? =
    if (MangaXPreferencesConfig.mChineseConvert) {
        launch { result(MangaXChineseConverter.convert(text)) }
    } else {
        result(text)
        null
    }

inline fun LifecycleCoroutineScope.convert(
    crossinline convert: suspend () -> Unit,
    default: () -> Unit,
) {
    if (MangaXPreferencesConfig.mChineseConvert) {
        launch { convert() }
    } else {
        default()
    }
}

fun getImageUrlByProxy(url: String): String =
    if ((MangaXPreferencesConfig.mApiSecret?.length ?: 0) >= 20 && MangaXPreferencesConfig.mApiImageProxyEnable &&
        url.isNotEmpty()
    ) {
        imageUrlForProxy(url, MangaXStrings.URL.WUYA_API_IMAGE)
    } else {
        url
    }

/** 异常封面无法经代理请求，返回空地址让现有占位处理。 */
internal fun imageUrlForProxy(
    url: String,
    proxyHost: String,
): String {
    val parsed = url.toHttpUrlOrNull() ?: return ""
    return with(parsed) { "$scheme://$proxyHost/${host}$encodedPath" }
}

private val ORIGINAL_COVER_REGEX = Regex("""\.(jpg|jpeg|png|gif|webp|jfif)(\.\d+x\d+\..+)""", RegexOption.IGNORE_CASE)

/** 去掉封面地址的尺寸后缀（`x.jpg.800x.1200.jpg` → `x.jpg`），取回原图。 */
fun getOriginalCover(url: String): String = url.replace(ORIGINAL_COVER_REGEX, ".$1")

/**
 * 把头像字段转成可直接请求的 URL。
 *
 * 服务端两个字段语义不同：`avatar` 是完整地址，`avatar_rp` 是相对路径。调用方可能把任一
 * 字段传进来，所以这里按前缀判断，已经是完整地址就不再拼域名。
 */
private fun String.toAbsoluteIconUrl(): String =
    when {
        isBlank() -> this
        startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true) -> this
        else -> MangaXStrings.URL.MangaFuna.plus(this)
    }

/**
 * 把图片 URL 的尺寸档位换成用户设置的分辨率。
 *
 * 服务端有两套档位前缀，来源不同：
 * - `c800x/c1200x/c1500x`：封面与列表图（`.../cover/x.jpg.c800x.jpg`）；
 * - `h800x/h1200x/h1500x`：章节图（`.../1672668991030003.jpg.h1500x.jpg`）。
 *
 * 只匹配 `c` 前缀时，漫画阅读器里的分辨率设置完全不生效——章节图永远是服务端默认的
 * `h1500x`（实测 h800x 149KB / h1200x 203KB，差异真实存在）。
 *
 * 档位只允许 800/1200/1500：`h2048x`、`h300x`、`c2048x` 都是 404，
 * 所以这里不按设置值直接拼任意数字，越界值回退到 1500。
 */
fun getImageUrlByResolution(imageUrl: String): String = rewriteImageResolution(imageUrl, MangaXPreferencesConfig.mResolution)

/**
 * 档位改写的纯函数部分。
 *
 * 与读取偏好分开，是为了能在 JVM 单测里直接覆盖改写规则：`MangaXPreferencesConfig`
 * 走 MMKV，单元测试里拿不到 Android 运行时。
 */
internal fun rewriteImageResolution(
    imageUrl: String,
    resolution: Int,
): String {
    val target = resolution.takeIf { it in SUPPORTED_RESOLUTIONS } ?: DEFAULT_RESOLUTION
    return when {
        imageUrl.contains("c800x.") -> imageUrl.replace("c800x.", "c${target}x.")
        imageUrl.contains("c1200x.") -> imageUrl.replace("c1200x.", "c${target}x.")
        imageUrl.contains("c1500x.") -> imageUrl.replace("c1500x.", "c${target}x.")
        imageUrl.contains("h800x.") -> imageUrl.replace("h800x.", "h${target}x.")
        imageUrl.contains("h1200x.") -> imageUrl.replace("h1200x.", "h${target}x.")
        imageUrl.contains("h1500x.") -> imageUrl.replace("h1500x.", "h${target}x.")
        else -> imageUrl
    }
}

/** 服务端默认档位；越界设置回退到它。 */
internal const val DEFAULT_RESOLUTION = 1500

/** 服务端实际存在的尺寸档位；其余值返回 404，见 API 契约文档。 */
private val SUPPORTED_RESOLUTIONS = setOf(800, 1200, 1500)

fun loadIcon(
    icon: String?,
    size: Float = 48f,
    onReady: (resource: Drawable) -> Unit,
) {
    app.imageLoader.enqueue(
        ImageRequest
            .Builder(app)
            // 接口既可能给相对路径（`user/cover/x.png`），也可能给完整 URL。
            // 早先无条件拼域名，完整 URL 会变成 `https://域名/https://...`，必然加载失败并露出默认头像。
            .data(if (icon == null) R.drawable.base_icon_app else getImageUrlByProxy(icon.toAbsoluteIconUrl()))
            .allowConversionToBitmap(true)
            .placeholder(R.drawable.base_icon_app)
            .transformations(CircleCropTransformation())
            .scale(Scale.FIT)
            .decoderFactory { result, _, _ ->
                Decoder {
                    val size = app.dp2px(size).toInt()
                    DecodeResult(
                        image =
                            Bitmap
                                .createScaledBitmap(
                                    BitmapFactory.decodeStream(result.source.source().inputStream()),
                                    size,
                                    size,
                                    true,
                                ).asImage(),
                        false,
                    )
                }
            }.target { onReady(it.asDrawable(app.resources)) }
            .build(),
    )
}

fun <R> resolve(factory: IMangaXFactory<*, *>): R =
    getKoin().get<Any>(named(MangaXStrings.FactoryImpl)) {
        parametersOf(BaseValue(MangaXStrings.FactoryImpl, factory))
    } as R

fun fixEncodingIfNeeded(input: String): String {
    val regex = Regex("[\u4E00-\u9FFF]")
    if (regex.containsMatchIn(input)) {
        return input
    }
    return try {
        val decoded = input.toByteArray(Charsets.ISO_8859_1).decodeToString()
        if (regex.containsMatchIn(decoded)) decoded else input
    } catch (e: Exception) {
        input
    }
}
