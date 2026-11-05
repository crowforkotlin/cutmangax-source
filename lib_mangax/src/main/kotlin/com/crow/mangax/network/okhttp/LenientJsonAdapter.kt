package com.crow.mangax.network.okhttp

import com.crow.mangax.BuildConfig
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import retrofit2.Converter
import retrofit2.Retrofit
import java.io.IOException
import java.lang.reflect.Type

/**
 * Moshi converter that absorbs the live API's model drift.
 *
 * The framework's response models were written against an older payload, and the
 * server now omits or nulls fields the models mark as non-null:
 *
 *     JsonDataException: Required value 'mImageType' (JSON name 'img_type')
 *                        missing at $.results.recComics.list[0].comic
 *     JsonDataException: Non-null value 'mFreeType' (JSON name 'free_type')
 *                        was null at $.results.finishComics.list[0].free_type
 *     JsonDataException: Required value 'mResults' (JSON name 'results') missing at $
 *
 * Three mechanisms cover those cases without touching 100+ model files or making
 * every property nullable (which would ripple into hundreds of call sites):
 *
 *   1. Missing model members. Every response property has a default value, so Moshi
 *      stops treating it as required. That edit keeps its type, so call sites are
 *      unaffected.
 *   2. Explicit nulls. Moshi refuses null for a non-null property even with a
 *      default, so a retry removes null-valued keys.
 *   3. Missing members that are still required because they are generic. The error
 *      envelope carries no `results` key, and `MangaXResultResp<T>.mResults` is a
 *      non-null `T`; [JsonTreeCoercer] fills such members with an empty value so the
 *      210 message itself stays parseable.
 *
 * The second and third mechanisms only ever add default values or drop nulls, so a
 * payload that already parses is returned untouched.
 */
class LenientConverterFactory(
    private val moshi: Moshi,
    private val delegateFactory: Converter.Factory
) : Converter.Factory() {

    private val coercer = JsonTreeCoercer(moshi)

    override fun responseBodyConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<ResponseBody, *>? {
        val delegate = delegateFactory.responseBodyConverter(type, annotations, retrofit)
            ?: return null
        return LenientConverter(moshi, coercer, type, delegate)
    }

    override fun requestBodyConverter(
        type: Type,
        parameterAnnotations: Array<out Annotation>,
        methodAnnotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<*, okhttp3.RequestBody>? =
        delegateFactory.requestBodyConverter(type, parameterAnnotations, methodAnnotations, retrofit)

    override fun stringConverter(
        type: Type,
        annotations: Array<out Annotation>,
        retrofit: Retrofit
    ): Converter<*, String>? = delegateFactory.stringConverter(type, annotations, retrofit)
}

/**
 * Runs the delegate converter, and on failure repairs the body and retries once.
 *
 * Repair order matters: dropping explicit nulls first lets model defaults apply,
 * then absent required members are filled from the declared Kotlin types.
 */
class LenientConverter(
    private val moshi: Moshi,
    private val coercer: JsonTreeCoercer,
    private val modelType: Type,
    private val delegate: Converter<ResponseBody, *>
) : Converter<ResponseBody, Any?> {

    override fun convert(value: ResponseBody): Any? {
        val text = value.string()
        return try {
            delegate.convert(text.toResponseBody())
        } catch (first: Throwable) {
            if (first !is IOException && first !is RuntimeException) throw first
            val repaired = repair(text)
            if (repaired == null) {
                log("repair failed, first error: ${first.message}")
                throw first
            }
            try {
                delegate.convert(repaired.toResponseBody())
            } catch (second: Throwable) {
                // The repaired body still did not fit the model. Log both so the
                // shape mismatch is diagnosable from a device log.
                log("first=${first.message} | second=${second.message}")
                log("repaired body head: ${repaired.take(400)}")
                throw second
            }
        }
    }

    private fun log(message: String) {
        if (BuildConfig.DEBUG) android.util.Log.d("CutmangaxLenient", message)
    }

    /** Returns a JSON string with nulls dropped and absent members filled, or null. */
    private fun repair(text: String): String? {
        val anyAdapter: JsonAdapter<Any?> = moshi.adapter(Any::class.java)
        val tree = runCatching { anyAdapter.fromJson(text) }.getOrNull() ?: return null
        val withoutNulls = removeNulls(tree)
        val completed = coercer.coerce(withoutNulls, modelType)
        return runCatching { anyAdapter.toJson(completed) }.getOrNull()
    }

    private fun removeNulls(node: Any?): Any? = when (node) {
        is Map<*, *> -> node.entries
            .filter { it.value != null }
            .associate { (key, value) -> key to removeNulls(value) }

        is List<*> -> node.map(::removeNulls)

        else -> node
    }
}

private fun String.toResponseBody(): ResponseBody =
    ResponseBody.create("application/json; charset=utf-8".toMediaType(), this)
