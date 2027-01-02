package com.crow.module_book.ui.compose

/** 作者标识来自详情，显示名转换时仍保留原始路径。 */
data class BookAuthor(
    val name: String,
    val pathWord: String?,
)

fun normalizeBookAuthors(authors: List<BookAuthor>): List<BookAuthor> =
    authors
        .mapNotNull { author ->
            author.name.trim().takeIf { it.isNotEmpty() }?.let { name ->
                BookAuthor(name, author.pathWord?.takeIf { it.isNotBlank() })
            }
        }.distinct()
