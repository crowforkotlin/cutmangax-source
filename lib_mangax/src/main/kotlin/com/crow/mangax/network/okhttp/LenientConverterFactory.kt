package com.crow.mangax.network.okhttp

import com.crow.base.tools.extensions.repairFor
import com.crow.base.tools.extensions.withoutNulls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Converter
import retrofit2.Retrofit

/**
 * Retrofit 的 JSON 转换器：解析失败时修补一次再重试。
 *
 * 线上接口的模型漂移分三类，逐类对应一种修补：
 *
 * 1. 非空字段被发成 null（`prev`、`free_type`、`img_type`）→ 删掉 null 成员，
 *    让属性默认值生效。`Json.coerceInputValues` 也做这件事，但它只对“有默认值”的属性
 *    有效，泛型参数拿不到默认值，所以删 null 这步不能省。
 * 2. 错误信封缺少 `results` 键 → 补一个空值，保住 210 文案。
 * 3. 多余字段 → `ignoreUnknownKeys` 已在基础配置里处理，不需要重试。
 *
 * 修补只做加法与删 null，已经能解析的载荷不会被改动。
 */
class LenientConverterFactory(
    private val json: Json,
    private val delegateFactory: Converter.Factory,
) : Converter.Factory() {
    override fun responseBodyConverter(
        type: java.lang.reflect.Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit,
    ): Converter<ResponseBody, *>? {
        val delegate =
            delegateFactory.responseBodyConverter(type, annotations, retrofit)
                ?: return null
        return LenientConverter(json, delegate, resolveDescriptor(type))
    }

    override fun requestBodyConverter(
        type: java.lang.reflect.Type,
        parameterAnnotations: Array<out Annotation>,
        methodAnnotations: Array<out Annotation>,
        retrofit: Retrofit,
    ): Converter<*, RequestBody>? = delegateFactory.requestBodyConverter(type, parameterAnnotations, methodAnnotations, retrofit)

    override fun stringConverter(
        type: java.lang.reflect.Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit,
    ): Converter<*, String>? = delegateFactory.stringConverter(type, annotations, retrofit)
}

/**
 * 先交给 delegate，失败后修补文本再试一次。
 *
 * 修补失败时**抛出原始异常**：原始异常里带着"缺哪个字段、期望什么类型"，
 * 是排查模型与接口不一致的唯一线索。
 */
class LenientConverter(
    private val json: Json,
    private val delegate: Converter<ResponseBody, *>,
    private val descriptor: kotlinx.serialization.descriptors.SerialDescriptor?,
) : Converter<ResponseBody, Any?> {
    override fun convert(value: ResponseBody): Any? {
        val text = value.string()
        return try {
            delegate.convert(text.toJsonResponseBody())
        } catch (first: Exception) {
            if (first is kotlinx.coroutines.CancellationException) throw first
            val repaired = repair(text) ?: throw first
            try {
                delegate.convert(repaired.toJsonResponseBody())
            } catch (second: Exception) {
                if (second is kotlinx.coroutines.CancellationException) throw second
                // 保留原始解析位置，并附上修补失败信息；不将响应正文写入日志。
                if (second !== first) first.addSuppressed(second)
                throw first
            }
        }
    }

    /**
     * 删 null，再按模型描述符补全缺失成员。
     *
     * 线上错误信封完全没有 `results`：
     *
     *     {"code":210,"message":"請到官網更新最新APP…"}
     *
     * 而 `MangaXResultResp<T>.mResults` 是非空泛型，缺键会让整条响应解析失败，
     * 恰好丢掉 210 里唯一有用的文案。这里按真实类型的描述符补一个空值给缺失成员，
     * 让错误信封也能走通。
     */
    private fun repair(text: String): String? =
        runCatching {
            val element = json.parseToJsonElement(text)
            val withoutNulls = element.withoutNulls()
            val patched = if (descriptor != null) withoutNulls.repairFor(descriptor, json) else withoutNulls
            json.encodeToString(JsonElement.serializer(), patched)
        }.getOrNull()
}

/**
 * 从反射类型拿到序列化描述符。
 *
 * Retrofit 传进来的是 `java.lang.reflect.Type`（含泛型实参，如 `MangaXResultResp<ComicInfoResp>`），
 * `serializer(Type)` 能据此解析出 kotlinx 的序列化器。解析失败返回 null，
 * 此时只做删 null，不做补全——宁可少修补，也不要把错误的空值塞进业务模型。
 */
private fun resolveDescriptor(type: java.lang.reflect.Type): kotlinx.serialization.descriptors.SerialDescriptor? =
    runCatching { serializer(type).descriptor }.getOrNull()

private fun String.toJsonResponseBody(): ResponseBody = toResponseBody("application/json; charset=utf-8".toMediaType())
