package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale

internal const val ANNOTATION_NOTE_LIMIT = 1000
internal const val ANNOTATION_TAG_LIMIT = 24
internal const val ANNOTATION_TAG_COUNT = 12
private const val ANNOTATION_RECORD_LIMIT = 20000
private const val ANNOTATION_JSON_LIMIT = 8_000_000
private val annotationWhitespace = Regex("[\\s\\p{Z}]+")

internal class AnnotationTagLimitException : IllegalArgumentException()

@Serializable
internal data class BookshelfAnnotation(
    val note: String = "",
    val tags: List<String> = emptyList(),
)

internal fun annotationTagName(value: String): String =
    Normalizer.normalize(value.trim().replace(annotationWhitespace, " ").trim(), Normalizer.Form.NFC)

internal fun annotationTagKey(value: String): String = annotationTagName(value).lowercase(Locale.ROOT)

internal fun annotationTags(values: List<String>): List<String> =
    values
        .map(::annotationTagName)
        .filter { it.isNotEmpty() && it.length <= ANNOTATION_TAG_LIMIT }
        .distinctBy(::annotationTagKey)

internal fun annotationEdit(
    note: String,
    tags: List<String>,
): BookshelfAnnotation {
    require(note.length <= ANNOTATION_NOTE_LIMIT)
    val normalized = annotationTags(tags)
    if (normalized.size > ANNOTATION_TAG_COUNT) throw AnnotationTagLimitException()
    require(tags.none { annotationTagName(it).length > ANNOTATION_TAG_LIMIT })
    return BookshelfAnnotation(note.trim(), normalized)
}

internal fun Map<String, BookshelfAnnotation>.withAnnotation(
    key: String,
    value: BookshelfAnnotation,
): Map<String, BookshelfAnnotation> {
    require(validBookshelfLocalKey(key))
    val clean = annotationEdit(value.note, value.tags)
    if (clean.note.isEmpty() && clean.tags.isEmpty()) return this - key
    require(key in this || size < ANNOTATION_RECORD_LIMIT)
    return this + (key to clean)
}

internal enum class AnnotationTagAction { ADD, REMOVE }

internal fun Map<String, BookshelfAnnotation>.withAnnotationTags(
    keys: Set<String>,
    tags: List<String>,
    action: AnnotationTagAction,
): Map<String, BookshelfAnnotation> {
    val normalized = annotationEdit("", tags).tags
    require(keys.all(::validBookshelfLocalKey))
    if (normalized.isEmpty()) return this
    val removed = normalized.mapTo(HashSet(), ::annotationTagKey)
    val result = toMutableMap()
    keys.forEach { key ->
        val old = result[key] ?: BookshelfAnnotation()
        val updated =
            when (action) {
                AnnotationTagAction.ADD -> annotationTags(old.tags + normalized)
                AnnotationTagAction.REMOVE -> {
                    old.tags.filterNot { annotationTagKey(it) in removed }
                }
            }
        val clean = annotationEdit(old.note, updated)
        if (clean.note.isEmpty() && clean.tags.isEmpty()) {
            result.remove(key)
        } else {
            result[key] = clean
        }
    }
    require(result.size <= ANNOTATION_RECORD_LIMIT)
    return result
}

internal fun Map<String, BookshelfAnnotation>.annotationTagOptions(): List<String> {
    val names = LinkedHashMap<String, String>()
    values.forEach { annotation ->
        annotation.tags.forEach { tag -> names.getOrPut(tag.lowercase(Locale.ROOT)) { tag } }
    }
    return names.entries.sortedBy { it.key }.map { it.value }
}

internal fun filterBookshelfAnnotationTag(
    items: List<MangaAdapterBean>,
    annotations: Map<String, BookshelfAnnotation>,
    tag: String?,
): List<MangaAdapterBean> {
    if (tag == null) return items
    val target = annotationTagName(tag)
    return items.filter { item ->
        bookshelfLocalKey(item)?.let { annotations[it] }?.tags?.any { it.equals(target, ignoreCase = true) } == true
    }
}

private val annotationJson = Json { encodeDefaults = true }

internal fun decodeBookshelfAnnotations(raw: String?): Map<String, BookshelfAnnotation> {
    if (raw == null) return emptyMap()
    require(raw.length <= ANNOTATION_JSON_LIMIT)
    val decoded = annotationJson.decodeFromString<Map<String, BookshelfAnnotation>>(raw)
    require(decoded.size <= ANNOTATION_RECORD_LIMIT)
    decoded.forEach { (key, value) ->
        require(validBookshelfLocalKey(key) && value == annotationEdit(value.note, value.tags))
        require(value.note.isNotEmpty() || value.tags.isNotEmpty())
    }
    return decoded
}

internal fun encodeBookshelfAnnotations(annotations: Map<String, BookshelfAnnotation>): String {
    val encoded = annotationJson.encodeToString(annotations)
    require(encoded.length <= ANNOTATION_JSON_LIMIT)
    return encoded
}

internal class BookshelfAnnotationStore {
    private val namespace = "bookshelf_annotations_v1"

    suspend fun read(account: String): Map<String, BookshelfAnnotation> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            decodeBookshelfAnnotations(BookshelfAccountStorage.read(account, namespace))
        }

    suspend fun edit(
        account: String,
        key: String,
        value: BookshelfAnnotation,
    ): Map<String, BookshelfAnnotation> = update(account) { it.withAnnotation(key, value) }

    suspend fun tags(
        account: String,
        keys: Set<String>,
        tags: List<String>,
        action: AnnotationTagAction,
    ): Map<String, BookshelfAnnotation> = update(account) { it.withAnnotationTags(keys, tags, action) }

    private suspend fun update(
        account: String,
        transform: (Map<String, BookshelfAnnotation>) -> Map<String, BookshelfAnnotation>,
    ): Map<String, BookshelfAnnotation> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var updated: Map<String, BookshelfAnnotation>? = null
            BookshelfAccountStorage.update(account, namespace) { previous ->
                val next = transform(decodeBookshelfAnnotations(previous))
                val encoded = encodeBookshelfAnnotations(next)
                updated = next
                encoded
            }
            requireNotNull(updated)
        }
}
