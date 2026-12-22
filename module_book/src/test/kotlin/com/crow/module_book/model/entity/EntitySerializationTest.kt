package com.crow.module_book.model.entity

import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.module_book.model.entity.comic.ComicActivityInfo
import com.crow.module_book.model.entity.comic.download.Download
import com.crow.module_book.model.resp.comic_info.Group
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 回归：经 `serializer<T>()` 收发的实体必须带 `@Serializable`。
 *
 * `toJson` / `toTypeEntity` 都是 `inline reified`，泛型实参在编译期交给
 * `serializer<T>()`。缺 `@Serializable` 的类不生成 `$$serializer`，该调用在运行时
 * 退化成反射查找；R8 改写类名后必定失败，表现是 Bundle 参数丢空、下载页拿不到分组，
 * 而且不抛异常，只返回 null。
 */
class EntitySerializationTest {
    @Test
    fun `Download 往返后保留分组与章节数`() {
        val group =
            Group(
                mPathWord = "pw",
                mCount = 3,
                mName = "组",
            )
        val original = Download(mGroups = mapOf("pw" to group), mChapterTabCount = 7)

        val text = toJson(original)
        assertNotNull("toJson(Download) 返回了 null", text)

        val parsed = text.toTypeEntity<Download>()
        assertNotNull("Download 往返后解析失败：$text", parsed)
        assertEquals(7, parsed!!.mChapterTabCount)
        assertEquals(1, parsed.mGroups.size)
        assertEquals("组", parsed.mGroups["pw"]?.mName)
    }

    @Test
    fun `ComicActivityInfo 往返后保留全部章节指针`() {
        val original =
            ComicActivityInfo(
                mTitle = "标题",
                mSubTitle = "副标题",
                mPathword = "pw",
                mComicUuid = "cu",
                mChapterCurrentUuid = "cur",
                mChapterNextUuid = "next",
                mChapterPrevUuid = "prev",
            )

        val text = toJson(original)
        assertNotNull("toJson(ComicActivityInfo) 返回了 null", text)

        val parsed = text.toTypeEntity<ComicActivityInfo>()
        assertNotNull("ComicActivityInfo 往返后解析失败：$text", parsed)
        assertEquals("pw", parsed!!.mPathword)
        assertEquals("cur", parsed.mChapterCurrentUuid)
        assertEquals("next", parsed.mChapterNextUuid)
        assertEquals("prev", parsed.mChapterPrevUuid)
    }
}
