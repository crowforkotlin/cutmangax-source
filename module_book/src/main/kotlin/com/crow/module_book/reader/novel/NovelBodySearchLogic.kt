package com.crow.module_book.reader.novel

/** 正文搜索防抖时长，避免输入过程中频繁遍历已加载正文。 */
internal const val NOVEL_BODY_SEARCH_DEBOUNCE_MS = 250L

/** 单次正文搜索最多返回的命中数量，超出时提示截断。 */
internal const val NOVEL_BODY_SEARCH_LIMIT = 100

private const val NOVEL_BODY_SEARCH_CONTEXT = 18

/** 正文搜索命中：保留原段落与 UTF16 字符位置，展示文本仅截取命中附近上下文。 */
data class NovelBodySearchHit(
    val chapterIndex: Int,
    val chapterName: String,
    val paragraphIndex: Int,
    val charOffset: Int,
    val matchLength: Int,
    val snippet: String,
    val highlightStart: Int,
    val highlightLength: Int,
)

internal data class NovelBodySearchResult(
    val hits: List<NovelBodySearchHit>,
    val truncated: Boolean,
)

/**
 * 在已加载卷的正文中做忽略大小写的字面查找。
 *
 * 直接读取传入的段落引用，不复制正文；按章、段、段内 UTF16 偏移顺序收集命中，
 * 同段支持多处命中，达到上限后立即停止并标记截断。
 */
internal fun searchNovelBody(
    chapterNames: List<String>,
    chapterParagraphs: List<List<String>>,
    query: String,
    limit: Int = NOVEL_BODY_SEARCH_LIMIT,
    isActive: () -> Boolean = { true },
): NovelBodySearchResult {
    if (query.isBlank() || limit <= 0) return NovelBodySearchResult(emptyList(), false)
    val hits = ArrayList<NovelBodySearchHit>()
    for (chapterIndex in chapterParagraphs.indices) {
        if (!isActive()) return NovelBodySearchResult(emptyList(), false)
        val chapterName = chapterNames.getOrNull(chapterIndex).orEmpty()
        val paragraphs = chapterParagraphs[chapterIndex]
        for (paragraphIndex in paragraphs.indices) {
            if (!isActive()) return NovelBodySearchResult(emptyList(), false)
            val paragraph = paragraphs[paragraphIndex]
            var searchFrom = 0
            while (true) {
                if (!isActive()) return NovelBodySearchResult(emptyList(), false)
                val found = paragraph.indexOf(query, searchFrom, ignoreCase = true)
                if (found < 0) break
                if (hits.size >= limit) return NovelBodySearchResult(hits, true)
                hits.add(
                    buildBodySearchHit(
                        chapterIndex = chapterIndex,
                        chapterName = chapterName,
                        paragraphIndex = paragraphIndex,
                        paragraph = paragraph,
                        matchStart = found,
                        matchLength = query.length,
                    ),
                )
                searchFrom = found + query.length
            }
        }
    }
    return NovelBodySearchResult(hits, false)
}

private fun buildBodySearchHit(
    chapterIndex: Int,
    chapterName: String,
    paragraphIndex: Int,
    paragraph: String,
    matchStart: Int,
    matchLength: Int,
): NovelBodySearchHit {
    var snippetStart = (matchStart - NOVEL_BODY_SEARCH_CONTEXT).coerceAtLeast(0)
    var snippetEnd = (matchStart + matchLength + NOVEL_BODY_SEARCH_CONTEXT).coerceAtMost(paragraph.length)
    // 上下文边界落在代理对中间时向外让出一位，避免截断生僻字或表情
    if (snippetStart > 0 && Character.isLowSurrogate(paragraph[snippetStart])) {
        snippetStart -= 1
    }
    if (snippetEnd < paragraph.length && Character.isHighSurrogate(paragraph[snippetEnd - 1])) {
        snippetEnd += 1
    }
    val matchEnd = matchStart + matchLength
    while (snippetStart < matchStart && paragraph[snippetStart].isWhitespace()) {
        snippetStart++
    }
    while (snippetEnd > matchEnd && paragraph[snippetEnd - 1].isWhitespace()) {
        snippetEnd--
    }
    val prefix = if (snippetStart > 0) "…" else ""
    val suffix = if (snippetEnd < paragraph.length) "…" else ""
    val snippet = prefix + paragraph.substring(snippetStart, snippetEnd) + suffix
    return NovelBodySearchHit(
        chapterIndex = chapterIndex,
        chapterName = chapterName,
        paragraphIndex = paragraphIndex,
        charOffset = matchStart,
        matchLength = matchLength,
        snippet = snippet,
        highlightStart = prefix.length + (matchStart - snippetStart),
        highlightLength = matchLength,
    )
}
