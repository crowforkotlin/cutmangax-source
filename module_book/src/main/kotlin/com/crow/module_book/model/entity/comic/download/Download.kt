package com.crow.module_book.model.entity.comic.download

import com.crow.module_book.model.resp.comic_chapter.ComicChapterResult
import com.crow.module_book.model.resp.comic_info.Group
import kotlinx.serialization.Serializable

/**
 * ● Download
 *
 * ● 2024/6/4 23:09
 * @author crowforkotlin
 * @formatter:on
 */
@Serializable
data class Download(
    val mGroups: Map<String, Group> = emptyMap(),
    val mChapterTabCount: Int? = 0,
)
