package com.crow.module_book.ui.compose

internal data class ShelfKey(
    val account: String,
    val book: String,
    val revision: String,
)

internal data class ShelfMutation(
    val id: Long,
    val key: ShelfKey,
    val collect: Boolean,
)

internal data class ShelfUndoPolicy(
    val pending: ShelfMutation? = null,
    val offer: ShelfMutation? = null,
) {
    fun begin(request: ShelfMutation): ShelfUndoPolicy =
        if (pending != null || request.key.account.isBlank() || request.key.book.isBlank()) {
            this
        } else {
            ShelfUndoPolicy(pending = request)
        }

    fun finish(
        id: Long,
        current: ShelfKey?,
        success: Boolean,
    ): ShelfUndoPolicy {
        val request = pending?.takeIf { it.id == id } ?: return this
        return ShelfUndoPolicy(offer = request.takeIf { success && !it.collect && it.key == current })
    }

    fun canUndo(
        snapshot: ShelfMutation,
        current: ShelfKey?,
        collected: Boolean,
    ): Boolean = pending == null && offer == snapshot && snapshot.key == current && !collected
}
