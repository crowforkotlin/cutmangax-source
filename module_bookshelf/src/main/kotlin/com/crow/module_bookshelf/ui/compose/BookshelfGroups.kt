package com.crow.module_bookshelf.ui.compose

import com.crow.module_bookshelf.model.bean.MangaAdapterBean
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

internal const val MAX_GROUPS = 64
private const val MAX_GROUP_NAME = 40
internal const val MAX_ASSIGNMENTS = 20_000
private const val MAX_KEY_LENGTH = 512
private const val MAX_JSON_LENGTH = 12_000_000

internal fun bookshelfLocalKey(item: MangaAdapterBean): String? {
    val type =
        when (item.mIsComic) {
            true -> "comic"
            false -> "novel"
            null -> return null
        }
    val uuid = item.mUuid?.takeIf { it.isNotBlank() }
    val path = item.mPathword?.takeIf { it.isNotBlank() }
    val key =
        when {
            uuid != null -> "$type:uuid:$uuid"
            path != null -> "$type:path:$path"
            else -> return null
        }
    return key.takeIf { it.length <= MAX_KEY_LENGTH }
}

@Serializable
internal data class BookshelfGroup(
    val id: String,
    val name: String,
)

@Serializable
internal data class BookshelfGroups(
    val groups: List<BookshelfGroup> = emptyList(),
    val assignments: Map<String, String> = emptyMap(),
)

internal sealed interface BookshelfGroupSelection {
    data object All : BookshelfGroupSelection

    data object Ungrouped : BookshelfGroupSelection

    data class Group(
        val id: String,
    ) : BookshelfGroupSelection
}

internal fun matchesBookshelfGroup(
    key: String?,
    selection: BookshelfGroupSelection,
    groups: BookshelfGroups,
): Boolean =
    when (selection) {
        BookshelfGroupSelection.All -> true
        BookshelfGroupSelection.Ungrouped -> key == null || key !in groups.assignments
        is BookshelfGroupSelection.Group -> key != null && groups.assignments[key] == selection.id
    }

private val groupsJson = Json { ignoreUnknownKeys = true }

private val bookshelfKeyPrefixes = arrayOf("comic:uuid:", "comic:path:", "novel:uuid:", "novel:path:")

internal fun validBookshelfLocalKey(key: String): Boolean =
    key.length <= MAX_KEY_LENGTH &&
        bookshelfKeyPrefixes.any {
            key.startsWith(it) && key.removePrefix(it).isNotBlank()
        }

internal fun decodeBookshelfGroups(raw: String?): BookshelfGroups {
    if (raw == null) return BookshelfGroups()
    require(raw.length <= MAX_JSON_LENGTH)
    val decoded = groupsJson.decodeFromString<BookshelfGroups>(raw)
    require(decoded.groups.size <= MAX_GROUPS && decoded.assignments.size <= MAX_ASSIGNMENTS)
    val names = mutableSetOf<String>()
    val ids = mutableSetOf<String>()
    val groups =
        decoded.groups.filter {
            it.id.isNotBlank() && it.id.length <= 64 && it.name.isNotBlank() &&
                it.name == it.name.trim() && it.name.length <= MAX_GROUP_NAME &&
                it.id !in ids && it.name.lowercase() !in names &&
                ids.add(it.id) && names.add(it.name.lowercase())
        }
    return BookshelfGroups(groups, decoded.assignments.filter { (key, id) -> validBookshelfLocalKey(key) && id in ids })
}

internal fun encodeBookshelfGroups(groups: BookshelfGroups): String =
    groupsJson.encodeToString(groups).also { require(it.length <= MAX_JSON_LENGTH) }

internal fun changeBookshelfGroups(
    current: BookshelfGroups,
    change: BookshelfGroupChange,
): BookshelfGroups {
    fun nameOf(
        raw: String,
        except: String? = null,
    ): String {
        val name = raw.trim()
        require(name.isNotEmpty() && name.length <= MAX_GROUP_NAME)
        require(current.groups.none { it.id != except && it.name.equals(name, ignoreCase = true) })
        return name
    }
    return when (change) {
        is BookshelfGroupChange.Create -> {
            require(current.groups.size < MAX_GROUPS)
            require(change.id.isNotBlank() && change.id.length <= 64 && current.groups.none { it.id == change.id })
            val group = BookshelfGroup(change.id, nameOf(change.name))
            assignBookshelfGroups(current.copy(groups = current.groups + group), change.keys, group.id)
        }
        is BookshelfGroupChange.Rename -> {
            require(current.groups.any { it.id == change.id })
            val name = nameOf(change.name, change.id)
            current.copy(groups = current.groups.map { if (it.id == change.id) it.copy(name = name) else it })
        }
        is BookshelfGroupChange.Delete ->
            current.copy(
                groups = current.groups.filterNot { it.id == change.id },
                assignments = current.assignments.filterValues { it != change.id },
            )
        is BookshelfGroupChange.Assign -> assignBookshelfGroups(current, change.keys, change.id)
    }
}

private fun assignBookshelfGroups(
    current: BookshelfGroups,
    keys: Set<String>,
    id: String?,
): BookshelfGroups {
    require(id == null || current.groups.any { it.id == id })
    require(keys.all(::validBookshelfLocalKey))
    val assignments = current.assignments.toMutableMap()
    keys.forEach { if (id == null) assignments.remove(it) else assignments[it] = id }
    require(assignments.size <= MAX_ASSIGNMENTS)
    return current.copy(assignments = assignments)
}

internal sealed interface BookshelfGroupChange {
    data class Create(
        val name: String,
        val keys: Set<String> = emptySet(),
        val id: String = UUID.randomUUID().toString(),
    ) : BookshelfGroupChange

    data class Rename(
        val id: String,
        val name: String,
    ) : BookshelfGroupChange

    data class Delete(
        val id: String,
    ) : BookshelfGroupChange

    data class Assign(
        val keys: Set<String>,
        val id: String?,
    ) : BookshelfGroupChange
}
