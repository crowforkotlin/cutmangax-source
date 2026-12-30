package com.crow.module_bookshelf.ui.compose

internal sealed interface BookshelfGroupUndo {
    data class Deleted(
        val group: BookshelfGroup,
        val index: Int,
        val nextId: String?,
        val previousId: String?,
        val keys: Set<String>,
    ) : BookshelfGroupUndo

    data class Removed(
        val assignments: Map<String, String>,
        val groups: Map<String, BookshelfGroup>,
    ) : BookshelfGroupUndo
}

internal fun captureBookshelfGroupUndo(
    before: BookshelfGroups,
    change: BookshelfGroupChange,
): BookshelfGroupUndo? =
    when (change) {
        is BookshelfGroupChange.Delete -> {
            val index = before.groups.indexOfFirst { it.id == change.id }
            if (index < 0) {
                null
            } else {
                BookshelfGroupUndo.Deleted(
                    before.groups[index],
                    index,
                    before.groups.getOrNull(index + 1)?.id,
                    before.groups.getOrNull(index - 1)?.id,
                    before.assignments.filterValues { it == change.id }.keys,
                )
            }
        }
        is BookshelfGroupChange.Assign ->
            if (change.id == null) {
                val removed = change.keys.mapNotNull { key -> before.assignments[key]?.let { key to it } }.toMap()
                if (removed.isEmpty()) {
                    null
                } else {
                    val ids = removed.values.toSet()
                    BookshelfGroupUndo.Removed(removed, before.groups.filter { it.id in ids }.associateBy { it.id })
                }
            } else {
                null
            }
        else -> null
    }

/** 只恢复仍处于删除后状态的条目，避免覆盖后来建立的分组或归属。 */
internal fun restoreBookshelfGroupUndo(
    current: BookshelfGroups,
    undo: BookshelfGroupUndo,
): BookshelfGroups =
    when (undo) {
        is BookshelfGroupUndo.Deleted -> {
            if (
                current.groups.size >= MAX_GROUPS ||
                current.groups.any { it.id == undo.group.id || it.name.equals(undo.group.name, ignoreCase = true) }
            ) {
                current
            } else {
                val groups = current.groups.toMutableList()
                val next = groups.indexOfFirst { it.id == undo.nextId }
                val previous = groups.indexOfFirst { it.id == undo.previousId }
                val index =
                    if (next >= 0) {
                        next
                    } else if (previous >= 0) {
                        previous + 1
                    } else {
                        undo.index.coerceIn(0, groups.size)
                    }
                groups.add(index, undo.group)
                val assignments = current.assignments.toMutableMap()
                undo.keys.forEach { if (it !in assignments) assignments[it] = undo.group.id }
                current.copy(groups = groups, assignments = assignments)
            }
        }
        is BookshelfGroupUndo.Removed -> {
            val validGroups =
                current.groups
                    .filter { undo.groups[it.id] == it }
                    .map { it.id }
                    .toSet()
            val assignments = current.assignments.toMutableMap()
            undo.assignments.forEach { (key, id) ->
                if (key !in assignments && id in validGroups) assignments[key] = id
            }
            current.copy(assignments = assignments)
        }
    }.also { require(it.assignments.size <= MAX_ASSIGNMENTS) }
