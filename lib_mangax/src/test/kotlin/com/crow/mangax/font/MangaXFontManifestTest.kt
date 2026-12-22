package com.crow.mangax.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 远程 fonts.json + fonts.lock.json 的解析边界。
 *
 * 配置由人维护，size/sha256 由发布工具写进 lock；解析器必须把两份文件当成一个整体，
 * 缺任何一侧都整份拒绝，否则客户端会拿一份没有完整性数据的字体列表去下载。
 */
class MangaXFontManifestTest {
    private fun manifest(
        id: String = "test-font",
        fileName: String = "Test.ttf",
        tag: String = "v1.0.0",
        mirrors: String = """["https://gitee.com/natsuki486/fonts/releases/download/{tag}/{file}"]""",
        schemaVersion: Int = 2,
    ) = """
        {
          "schemaVersion": $schemaVersion,
          "releaseUrl": "https://gitee.com/natsuki486/fonts/releases/tag/v1.0.0",
          "mirrors": $mirrors,
          "fonts": [
            {
              "id": "$id",
              "files": [
                { "fileName": "$fileName", "tag": "$tag" }
              ],
              "i18n": {
                "zh-Hans": { "name": "测试字体", "author": "作者", "desc": "简体描述" },
                "zh-Hant": { "name": "測試字體", "author": "作者", "desc": "繁體描述" },
                "en": { "name": "Test Font", "author": "Author", "desc": "English description" }
              }
            }
          ]
        }
        """.trimIndent()

    private fun lock(
        key: String = "test-font/Test.ttf",
        size: Long = 1024L,
        sha256: String = "a".repeat(64),
        weight: Int = 400,
        schemaVersion: Int = 2,
    ) = """
        {
          "schemaVersion": $schemaVersion,
          "files": {
            "$key": { "size": $size, "sha256": "$sha256", "weight": $weight }
          }
        }
        """.trimIndent()

    @Test
    fun `按调用方语言取文案并从 lock 取 size 与哈希`() {
        val zh = MangaXFontManifest.parse(manifest(), lock(), listOf("zh-Hans"))
        assertNotNull(zh)
        val font = zh!!.single()
        assertEquals("测试字体", font.name)
        assertEquals("简体描述", font.desc)
        assertEquals("Test.ttf", font.files.single().fileName)
        assertEquals(1024L, font.files.single().size)
        assertEquals("a".repeat(64), font.files.single().sha256)
        assertEquals(
            listOf("https://gitee.com/natsuki486/fonts/releases/download/v1.0.0/Test.ttf"),
            font.files.single().urls,
        )

        val hant = MangaXFontManifest.parse(manifest(), lock(), listOf("zh-Hant"))!!.single()
        assertEquals("測試字體", hant.name)
    }

    @Test
    fun `多镜像按配置顺序展开`() {
        val font =
            MangaXFontManifest
                .parse(
                    manifest(
                        mirrors = """[
                "https://gitee.com/natsuki486/fonts/releases/download/{tag}/{file}",
                "https://github.com/example/fonts/releases/download/{tag}/{file}"
            ]""",
                    ),
                    lock(),
                    listOf("en"),
                )!!
                .single()
        assertEquals(
            2,
            font.files
                .single()
                .urls.size,
        )
        assertEquals("https://github.com/example/fonts/releases/download/v1.0.0/Test.ttf", font.files.single().urls[1])
    }

    @Test
    fun `配置或 lock 任一侧不合法就整份拒绝`() {
        assertNull(MangaXFontManifest.parse(manifest(schemaVersion = 1), lock()))
        assertNull(MangaXFontManifest.parse(manifest(id = "../evil"), lock()))
        assertNull(MangaXFontManifest.parse(manifest(id = MangaXFontCatalog.SYSTEM_ID), lock()))
        assertNull(MangaXFontManifest.parse(manifest(tag = "../v1"), lock()))
        assertNull(
            MangaXFontManifest.parse(
                manifest(mirrors = """["http://gitee.com/natsuki486/fonts/releases/download/{tag}/{file}"]"""),
                lock(),
            ),
        )
        assertNull(MangaXFontManifest.parse(manifest(), lock(key = "other/Test.ttf")))
        assertNull(MangaXFontManifest.parse(manifest(), lock(size = 0L)))
        assertNull(MangaXFontManifest.parse(manifest(), lock(sha256 = "a".repeat(63))))
        assertNull(MangaXFontManifest.parse(manifest(), lock(schemaVersion = 1)))
        assertNull(MangaXFontManifest.parse(manifest(), lock(weight = 50)))
    }
}
