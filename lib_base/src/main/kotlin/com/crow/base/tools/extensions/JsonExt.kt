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
import kotlinx.serialization.serializer

/**
 * 全项目唯一的 JSON 配置。
 *
 * 四个开关都是被线上接口逼出来的，不是随手加上的：
 *
 * - `ignoreUnknownKeys`：服务端字段只增不减，模型滞后于接口。
 * - `coerceInputValues`：非空字段被发成 `null` 时退回属性默认值。
 * - `explicitNulls = false`：编码时省略 null 成员，请求体不带一堆 `"x": null`。
 * - `isLenient` 刻意不开：它会接受单引号和裸标识符，掩盖真正格式错误的响应。
 */
val baseJson =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = false
    }

/**
 * 把 JSON 文本解析成 [T]。
 *
 * 两步：先按原样解析；失败后按序列化描述符修复再试一次。返回 null 表示
 * 连修复都救不回来（不是 JSON、或根节点结构与模型对不上），调用方按"没有数据"处理。
 *
 * 为什么需要第二步：接口会漏字段、把非空字段发成 null，而 kotlinx.serialization
 * 对没有默认值的属性一律视为必填，缺一个就让整条响应解析失败——一条记录缺封面
 * 会表现成整个列表空白。
 */
inline fun <reified T> String.toTypeEntity(json: Json = baseJson): T? = decodeRepaired(serializer<T>(), this, json)

/**
 * 把对象或 JSON 文本解析成 [T]。
 *
 * 传入 [String] 按文本解析；其它类型先转成 JSON 树再解析，这样类型信息只在
 * 反序列化器一处生效，不依赖运行时反射。
 */
inline fun <reified T> toTypeEntity(
    value: Any?,
    json: Json = baseJson,
): T? {
    if (value == null) return null
    if (value is String) return decodeRepaired(serializer<T>(), value, json)
    val target = serializer<T>()
    val element = value.toJsonElement(json)
    runCatching { json.decodeFromJsonElement(target, element) }.getOrNull()?.let { return it }
    return runCatching { json.decodeFromJsonElement(target, element.repairFor(target.descriptor, json)) }.getOrNull()
}

/** 语义与 [toTypeEntity] 相同，保留旧名以免调用点改动。 */
inline fun <reified T> String.toTypeEntityRepaired(json: Json = baseJson): T? = toTypeEntity<T>(json)

/**
 * 用显式序列化器解析，失败后修复重试。
 *
 * 修复分两步且顺序固定：删掉对象里的显式 null，再按描述符补上缺失或为 null 的必填成员。
 * 已经有值的成员原样保留，因此合规载荷在这条路径上不会被改动。
 */
fun <T> decodeRepaired(
    serializer: KSerializer<T>,
    text: String,
    json: Json = baseJson,
): T? {
    val element = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return null
    runCatching { json.decodeFromJsonElement(serializer, element) }.getOrNull()?.let { return it }
    val repaired = element.withoutNulls().repairFor(serializer.descriptor, json)
    return runCatching { json.decodeFromJsonElement(serializer, repaired) }.getOrNull()
}

/** 把对象编码成 JSON 文本。 */
inline fun <reified T> toJson(
    value: T,
    json: Json = baseJson,
): String = json.encodeToString(serializer<T>(), value)

/**
 * 把任意值转成 JSON 树。
 * 用于"先拿到树、再按需二次解析"的路径（章节页下载、离线数据回放）。
 */
fun Any?.toJsonElement(json: Json = baseJson): JsonElement =
    when (this) {
        null -> JsonNull
        is JsonElement -> this
        is Boolean -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is String -> JsonPrimitive(this)
        is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key.toString() to value.toJsonElement(json) })
        is Iterable<*> -> JsonArray(map { it.toJsonElement(json) })
        else ->
            runCatching { json.encodeToJsonElement(serializer(this::class.java), this) }
                .getOrDefault(JsonPrimitive(this.toString()))
    }

/**
 * 删掉对象里的 null 成员，递归处理嵌套对象；数组元素**不删**。
 *
 * 数组里保留 null 是有意的：删元素会让后续元素前移，分页列表的索引与顺序会和服务端
 * 数据错位。能容纳 `JsonNull` 的字段请声明成 `JsonElement`。
 */
fun JsonElement.withoutNulls(): JsonElement =
    when (this) {
        is JsonObject ->
            JsonObject(
                entries
                    .mapNotNull { (key, value) ->
                        if (value is JsonNull) null else key to value.withoutNulls()
                    }.toMap(),
            )

        is JsonArray -> JsonArray(map { it.withoutNulls() })

        else -> this
    }

/**
 * 按序列化描述符修复一棵树。
 *
 * 处理四种会让解码失败、或让业务层拿到 null 的情况：
 *
 * 1. 必填成员缺失 → 补类型对应的空值，而不是抛 `MissingFieldException`。
 * 2. 必填成员是 `null` → 同样补空值。`coerceInputValues` 只对"有默认值"的属性生效，
 *    泛型参数（如 `MangaXResultResp<T>.mResults`）没有默认值，只能在这里处理。
 * 3. 可选成员缺失 → 不动，让属性默认值生效。
 * 4. 嵌套对象 / 对象数组 → 递归，因为深层缺字段同样会让整条解析失败。
 *
 * 根节点结构不匹配（协商返回数组、标量、HTML）**不修复**，直接让解码失败：
 * 那是真的接口异常，悄悄当成"全默认值的空对象"会把问题掩盖到用户看到空白界面。
 * 嵌套成员结构不匹配则降级为空对象，一条记录的子字段坏了不该拖垮整个列表。
 *
 * @param nested 由递归内部使用，调用方不要传。
 */
fun JsonElement.repairFor(
    descriptor: SerialDescriptor,
    json: Json = baseJson,
    nested: Boolean = false,
): JsonElement {
    if (descriptor.kind != StructureKind.CLASS) return this

    val source =
        when (this) {
            is JsonObject -> this
            else -> if (nested) JsonObject(emptyMap()) else return this
        }

    val out = LinkedHashMap<String, JsonElement>(source.size + descriptor.elementsCount)

    for (index in 0 until descriptor.elementsCount) {
        val name = descriptor.getElementName(index)
        val elementDescriptor = descriptor.getElementDescriptor(index)
        val value = source[name]

        out[name] =
            when {
                // 缺失：可选成员交给默认值，必填成员补空值
                value == null ->
                    if (descriptor.isElementOptional(index)) continue else emptyFor(elementDescriptor)

                // 显式 null：可空成员保留 null，非空必填成员补空值
                value is JsonNull ->
                    if (elementDescriptor.isNullable) JsonNull else emptyFor(elementDescriptor)

                else -> value.repairFor(elementDescriptor, json, nested = true)
            }
    }

    // 保留描述符之外的成员：调用方可能还要原样透传
    for ((key, value) in source) {
        if (key !in out) out[key] = value
    }

    return JsonObject(out)
}

/**
 * 为缺失或为 null 的成员生成空值。
 *
 * 基础类型给 `JsonNull` 而不是 `""`/`0`：字段缺失会被 coerce 成属性默认值，
 * 而"值为 0"和"没有这个字段"在业务上含义不同，这里不替调用方猜。
 */
private fun emptyFor(descriptor: SerialDescriptor): JsonElement =
    when (descriptor.kind) {
        StructureKind.LIST -> JsonArray(emptyList())
        StructureKind.MAP -> JsonObject(emptyMap())
        StructureKind.CLASS -> JsonObject(emptyMap())
        else -> JsonNull
    }

/** 严格版本：修复后仍失败就抛 [SerializationException]，供需要明确错误的路径使用。 */
@Throws(SerializationException::class)
fun <T> String.decodeRepairedStrict(
    serializer: KSerializer<T>,
    json: Json = baseJson,
): T {
    val element = json.parseToJsonElement(this).withoutNulls().repairFor(serializer.descriptor, json)
    return json.decodeFromJsonElement(serializer, element)
}
