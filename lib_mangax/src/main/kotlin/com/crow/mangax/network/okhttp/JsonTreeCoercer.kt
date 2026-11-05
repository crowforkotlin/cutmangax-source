package com.crow.mangax.network.okhttp

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import java.lang.reflect.Field
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.concurrent.ConcurrentHashMap

/**
 * Fills in object members that a response model requires but the server omitted.
 *
 * The live API answers an error envelope without a `results` key:
 *
 *     {"code":210,"message":"該作品已下架或已合并入其他同系列作品。…"}
 *
 * `MangaXResultResp.mResults` is a non-null `T`, so KotlinJsonAdapter treats the key
 * as required and the whole response fails to deserialize:
 *
 *     JsonDataException: Required value 'mResults' (JSON name 'results') missing at $
 *
 * The 210 path exists precisely to surface that message, so failing to parse it
 * loses the only useful information in the response. Rather than make `mResults`
 * nullable and touch the 60 call sites that read it, the tree is completed before
 * the second parse attempt: every declared member that is absent gets a
 * type-appropriate empty value, and explicit nulls are dropped so defaults apply.
 *
 * Only absent keys and nulls are replaced. Real values always survive.
 */
class JsonTreeCoercer(private val moshi: Moshi) {

    private val genericFields = ConcurrentHashMap<Class<*>, Map<String, Field>>()

    /** Builds a decode-ready copy of [tree] for [targetType]. */
    fun coerce(tree: Any?, targetType: Type): Any? = fill(tree, targetType)

    private fun fill(value: Any?, type: Type): Any? {
        if (type.isJsonPrimitive()) {
            // A primitive cannot hold an object; leave whatever arrived.
            return if (value == null) emptyValueFor(type) else value
        }
        if (value == null) return emptyValueFor(type)

        // Moshi builds its trees out of LinkedHashTreeMap, which is a java.util.Map
        // but does not satisfy Kotlin's `is MutableMap` check on every runtime, and
        // `is Map` returns a read-only view. The branch therefore works on the
        // java.util.Map interface and treats a null value like an absent key: the
        // model's default is what the caller expects either way.
        val asJavaMap = value as? java.util.Map<*, *>
        if (asJavaMap != null) {
            val declared = declaredFields(type)
            for ((key, field) in declared) {
                val present = asJavaMap.containsKey(key)
                val current = asJavaMap[key]
                if (!present || current == null) {
                    if (isPrimitiveType(field.genericType)) continue
                    writeEntry(asJavaMap, key, emptyValueFor(field.genericType))
                } else {
                    writeEntry(asJavaMap, key, fill(current, field.genericType))
                }
            }
            return asJavaMap
        }

        val asList = value as? java.util.List<*>
        if (asList != null) {
            val elementType = elementTypeOf(type) ?: return value
            for (index in asList.indices) {
                val current = asList[index]
                val filled = fill(current, elementType)
                if (filled !== current) writeEntry(asList, index, filled)
            }
            return asList
        }

        return value
    }

    /**
     * Writes into the raw collections Moshi produces.
     *
     * kotlin.collections.List exposes no indexed setter, so the list assignment goes
     * through java.util.List.set, which is what the tree implements. The Map branch
     * uses put for the same reason: the raw type is java.util.Map, and Kotlin's
     * indexed setter is not available for it.
     */
    @Suppress("UNCHECKED_CAST")
    private fun writeEntry(container: Any, key: Any?, value: Any?) {
        when (container) {
            is java.util.Map<*, *> -> {
                (container as java.util.Map<Any?, Any?>).put(key, value)
            }

            is java.util.List<*> -> {
                (container as java.util.List<Any?>).toMutableList()
                val list = container as java.util.List<Any?>
                list.set((key as Number).toInt(), value)
            }
        }
    }

    private fun isPrimitiveType(type: Type): Boolean {
        val raw = rawClassOf(type) ?: return false
        return raw in PRIMITIVE_WRAPPERS || raw == String::class.java ||
            raw.isPrimitive
    }

    private fun emptyValueFor(type: Type): Any? {
        val raw = rawClassOf(type)
        return when {
            raw == null -> linkedMapOf<String, Any?>()
            raw in PRIMITIVE_WRAPPERS -> false
            raw == String::class.java -> ""
            List::class.java.isAssignableFrom(raw) -> mutableListOf<Any?>()
            Map::class.java.isAssignableFrom(raw) -> linkedMapOf<String, Any?>()
            raw.isEnum -> raw.enumConstants?.firstOrNull()
            else -> {
                // A model: give it an instance with its own members filled in.
                val instance = runCatching { raw.getDeclaredConstructor().newInstance() }.getOrNull()
                if (instance != null) {
                    val tree = moshi.adapter(Any::class.java).toJson(instance)
                    val parsed: Any? = moshi.adapter(Any::class.java).fromJson(tree)
                    return if (parsed == null) null else fill(parsed, type)
                }
                linkedMapOf<String, Any?>()
            }
        }
    }

    /**
     * Maps each JSON member name to its Kotlin field.
     *
     * Kotlin places a property annotation on the constructor parameter by default
     * when the annotation allows it, so `@Json(name = "list") val mList` leaves the
     * field without the annotation and only the parameter carries it. Reading both
     * places is what keeps the JSON name (`list`) instead of the Kotlin name
     * (`mList`) as the lookup key.
     */
    private fun declaredFields(type: Type): Map<String, Field> {
        val raw = rawClassOf(type) ?: return emptyMap()
        return genericFields.computeIfAbsent(raw) {
            val out = HashMap<String, Field>()
            var current: Class<*>? = raw
            while (current != null && current != Any::class.java) {
                val namesFromParameters = HashMap<String, String>()
                current.declaredConstructors.forEach { constructor ->
                    constructor.parameters.forEach { parameter ->
                        val jsonName = parameter.getAnnotation(Json::class.java)?.name
                        if (jsonName != null) namesFromParameters[parameter.name] = jsonName
                    }
                }
                for (field in current.declaredFields) {
                    if (field.isSynthetic) continue
                    val name = field.getAnnotation(Json::class.java)?.name
                        ?: namesFromParameters[field.name]
                        ?: field.name
                    out[name] = field.apply { isAccessible = true }
                }
                current = current.superclass
            }
            out
        }
    }

    private fun Type.isJsonPrimitive(): Boolean {
        val raw = rawClassOf(this) ?: return false
        return raw in PRIMITIVE_WRAPPERS || raw == String::class.java
    }

    private fun elementTypeOf(type: Type): Type? =
        (type as? ParameterizedType)?.actualTypeArguments?.firstOrNull()

    private fun rawClassOf(type: Type): Class<*>? = when (type) {
        is Class<*> -> type
        is ParameterizedType -> type.rawType as? Class<*>
        else -> null
    }

    private companion object {
        val PRIMITIVE_WRAPPERS = setOf(
            Int::class.javaObjectType, Int::class.java,
            Long::class.javaObjectType, Long::class.java,
            Short::class.javaObjectType, Short::class.java,
            Byte::class.javaObjectType, Byte::class.java,
            Double::class.javaObjectType, Double::class.java,
            Float::class.javaObjectType, Float::class.java,
            Boolean::class.javaObjectType, Boolean::class.java,
            Char::class.javaObjectType, Char::class.java
        )
    }
}

/**
 * Shared entry point for the tree completion step.
 *
 * [LenientConverter] uses it while decoding, and `BookViewModel` uses it again when
 * the envelope's generic `results` field has already been turned into a raw tree:
 * in that path the converter never sees the chapter model itself, so a missing
 * member there would otherwise surface as "no chapters" instead of a parse error.
 */
object ModelTreeCoercer {

    private val moshi: Moshi = Moshi.Builder()
        .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
        .build()

    private val coercer = JsonTreeCoercer(moshi)

    /** Returns a copy of [tree] with absent required members filled in. */
    fun complete(tree: Any?, targetType: java.lang.reflect.Type): Any? =
        coercer.coerce(tree, targetType)

    /**
     * Serialises [tree] after dropping every member whose value is null.
     *
     * Moshi rejects an explicit null for a non-null Kotlin property even when that
     * property has a default, but it accepts an absent member and then applies the
     * default. Dropping the nulls is therefore the cheapest way to let defaults do
     * their job, and it needs no knowledge of the model's field names.
     */
    fun encodeWithoutNulls(tree: Any?): String? = runCatching {
        val anyAdapter = moshi.adapter(Any::class.java)
        anyAdapter.toJson(stripNulls(tree))
    }.getOrNull()

    private fun stripNulls(node: Any?): Any? = when (node) {
        is kotlin.collections.Map<*, *> -> {
            @Suppress("UNCHECKED_CAST")
            val source = node as kotlin.collections.Map<Any?, Any?>
            val out = LinkedHashMap<String, Any?>()
            for (key in source.keys) {
                val value = source[key]
                if (key is String && value != null) out[key] = stripNulls(value)
            }
            out
        }

        is kotlin.collections.List<*> -> {
            val out = ArrayList<Any?>(node.size)
            for (item in node) out.add(stripNulls(item))
            out
        }

        else -> node
    }
}
