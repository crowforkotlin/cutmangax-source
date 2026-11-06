package com.crow.base.tools.extensions

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer

/**
 * 全项目唯一的 JSON 配置。
 *
 * 三个开关都是被线上接口逼出来的，不是随手加上的：
 *
 * - `ignoreUnknownKeys`：服务端字段只增不减，模型滞后于接口。
 * - `coerceInputValues`：接口把非空字段发成 `null`（`prev`、`free_type`、`img_type`），
 *   打开后这类值退回属性默认值，而不是让整个响应解析失败。
 * - `explicitNulls = false`：编码时省略 null 成员，发出去的请求体不带一堆 `"x": null`。
 *
 * `isLenient` 不开：它会让 JSON 解析接受单引号和裸标识符，掩盖真正格式错误的响应。
 */
val baseJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    isLenient = false
}

/**
 * 把 JSON 文本解析成 [T]。
 *
 * 注意这里**不再**有 Moshi 时代的 `JsonDataException`；解析失败抛 [SerializationException]
 * 或 [IllegalArgumentException]，调用方只要捕获 `Throwable` 即可。
 */
inline fun <reified T> String.toTypeEntity(json: Json = baseJson): T? =
    runCatching { json.decodeFromString<T>(this) }.getOrNull()

/**
 * 把 JSON 文本解析成 [T]，失败返回 null。
 *
 * 保留 `value: Any?` 的旧签名是为了让那些把响应体先转成 `Any` 再解析的调用点不用改；
 * 传入 [String] 时按文本解析，其它类型先序列化再解析。
 */
inline fun <reified T> toTypeEntity(value: Any?, json: Json = baseJson): T? {
    if (value == null) return null
    return if (value is String) {
        runCatching { json.decodeFromString<T>(value) }.getOrNull()
    } else {
        // 调用方手里的往往是 Map/List 形态的树；先编码成文本再按类型解析，
        // 这样类型信息只在一处（反序列化器）生效，不依赖运行时反射。
        runCatching { json.decodeFromString<T>(json.encodeToString(JsonElement.serializer(), value.toJsonElement())) }
            .getOrNull()
    }
}

/** 把对象编码成 JSON 文本。 */
inline fun <reified T> toJson(value: T, json: Json = baseJson): String =
    json.encodeToString(serializer<T>(), value)

/**
 * 把 JSON 文本或树解析成 [JsonElement]。
 * 用于“先拿到树、再按需二次解析”的路径（章节页下载、离线数据回放）。
 */
fun Any?.toJsonElement(json: Json = baseJson): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is Boolean -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is String -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key.toString() to value.toJsonElement(json) })
    is Iterable<*> -> JsonArray(map { it.toJsonElement(json) })
    else -> runCatching { json.encodeToJsonElement(serializer(this::class.java), this) }
        .getOrDefault(JsonPrimitive(this.toString()))
}

/**
 * 去掉对象里的 null 成员，递归处理嵌套对象；数组元素**不删**。
 *
 * 服务端会把模型声明为非空的字段发成 null。`coerceInputValues` 只处理"有默认值且声明非空"
 * 的属性，对 `MangaXResultResp<T>` 这类泛型参数无能为力，所以在这之前把 null 成员删掉，
 * 让缺失（而不是 null）走到默认值分支——对象成员有默认值可退，数组元素没有。
 *
 * 数组里保留 null 是有意的：删元素会让后续元素前移，分页列表的索引与顺序会和
 * 服务端数据错位。原本声明成 `List<Any?>` 的那些字段已改成 `List<JsonElement>`，
 * 能容纳 `JsonNull`，不需要靠删除来绕过类型检查。
 */
fun JsonElement.withoutNulls(): JsonElement = when (this) {
    is JsonObject -> JsonObject(
        entries.mapNotNull { (key, value) ->
            if (value is JsonNull) null else key to value.withoutNulls()
        }.toMap()
    )

    is JsonArray -> JsonArray(map { it.withoutNulls() })

    else -> this
}

/**
 * 按模型补全缺失成员。
 *
 * 线上接口返回错误信封时完全没有 `results` 键：
 *
 *     {"code":210,"message":"該作品已下架或已合并入其他同系列作品。…"}
 *
 * `MangaXResultResp.mResults` 是非空泛型，缺键会让整个响应解析失败，
 * 恰好丢掉 210 里唯一有用的那句文案。这里按序列化描述符把缺失的成员补成
 * 类型对应的空值，使错误信封也能解析出来。
 */
fun JsonElement.completeFor(descriptor: SerialDescriptor): JsonElement {
    if (descriptor.kind != StructureKind.CLASS) return this
    if (this !is JsonObject) return this
    val out = LinkedHashMap<String, JsonElement>(this)
    for (index in 0 until descriptor.elementsCount) {
        val name = descriptor.getElementName(index)
        val existing = out[name]
        if (existing == null) {
            if (!descriptor.isElementOptional(index)) {
                // 非可选且缺失：给一个空值，让它以“空”的形式进入业务层，而不是抛异常
                out[name] = emptyFor(descriptor.getElementDescriptor(index))
            }
        } else {
            out[name] = existing.completeFor(descriptor.getElementDescriptor(index))
        }
    }
    return JsonObject(out)
}

/** 为缺失成员生成类型对应的空值。 */
private fun emptyFor(descriptor: SerialDescriptor): JsonElement = when (descriptor.kind) {
    StructureKind.LIST -> JsonArray(emptyList())
    StructureKind.MAP -> JsonObject(emptyMap())
    StructureKind.CLASS -> JsonObject(emptyMap())
    else -> JsonNull
}

/**
 * 解析一份可能不合约定的响应。
 *
 * 顺序固定：先删 null，再按描述符补缺失成员，最后才交给反序列化器。
 * 三步都是幂等的，对已经合规的载荷没有任何改动。
 */
inline fun <reified T> String.toTypeEntityRepaired(json: Json = baseJson): T? {
    val element = runCatching { json.parseToJsonElement(this) }.getOrNull() ?: return null
    val descriptor = serializer<T>().descriptor
    val repaired = element.withoutNulls().completeFor(descriptor)
    return runCatching { json.decodeFromJsonElement(serializer<T>(), repaired) }.getOrNull()
}

/**
 * 供需要“先看描述符再决定怎么补”的路径使用。
 * 抛出 [SerializationException] 由调用方决定是否降级。
 */
@Throws(SerializationException::class)
fun <T> String.decodeRepaired(serializer: KSerializer<T>, json: Json = baseJson): T {
    val element = json.parseToJsonElement(this)
    val repaired = element.withoutNulls().completeFor(serializer.descriptor)
    return json.decodeFromJsonElement(serializer, repaired)
}

/** 仅用于把树写回文本；null 成员会保留（调用方通常已经过 [withoutNulls]）。 */
fun JsonElement.encodeToString(json: Json = baseJson): String =
    json.encodeToString(JsonElement.serializer(), this)

/** 判断一个元素是否是空对象，供调试日志使用。 */
fun JsonElement.isEmptyObject(): Boolean = this is JsonObject && isEmpty()
