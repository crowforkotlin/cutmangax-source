package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelTypographyRestoreTest {
    @Test
    fun singleRestoreOnlyInvokesTargetChangedItem() {
        val calls = mutableListOf<String>()
        val items = sampleItems(calls)
        val changed = restoreNovelTypographyItem(items.first { it.label == "字号" })
        assertTrue(changed)
        assertEquals(listOf("fontSize"), calls)
    }

    @Test
    fun singleRestoreSkipsDefaultItem() {
        val calls = mutableListOf<String>()
        val item = sampleItems(calls).first { it.label == "行高" }
        assertFalse(item.changed)
        assertFalse(restoreNovelTypographyItem(item))
        assertTrue(calls.isEmpty())
    }

    @Test
    fun restoreAllOnlyInvokesChangedItemsOnce() {
        val calls = mutableListOf<String>()
        val items = sampleItems(calls)
        assertEquals(3, restoreNovelTypographyItems(items))
        assertEquals(listOf("fontId", "fontSize", "justify"), calls)
    }

    @Test
    fun restoreAllDoesNothingWhenDefaultsUnchanged() {
        val calls = mutableListOf<String>()
        val items =
            listOf(
                novelTypographyRestoreItem("字体", "system", "system", { calls += "fontId" }, "系统", "系统"),
                novelTypographyRestoreItem("字号", 18, 18, { calls += "fontSize" }),
                novelTypographyRestoreItem("行高", 180, 180, { calls += "lineHeight" }),
                novelTypographyRestoreItem("段距", 10, 10, { calls += "paragraphSpacing" }),
                novelTypographyRestoreItem("边距", 18, 18, { calls += "sidePadding" }),
                novelTypographyRestoreItem("首行缩进", true, true, { calls += "firstLineIndent" }),
                novelTypographyRestoreItem("两端对齐", true, true, { calls += "justify" }),
            )
        assertEquals(0, restoreNovelTypographyItems(items))
        assertTrue(calls.isEmpty())
    }

    private fun sampleItems(calls: MutableList<String>): List<NovelTypographyRestoreItem> =
        listOf(
            novelTypographyRestoreItem(
                "字体",
                "serif",
                "system",
                { calls += "fontId" },
                currentText = "衬线体",
                defaultText = "系统",
            ),
            novelTypographyRestoreItem("字号", 22, 18, { calls += "fontSize" }),
            novelTypographyRestoreItem("行高", 180, 180, { calls += "lineHeight" }),
            novelTypographyRestoreItem("段距", 10, 10, { calls += "paragraphSpacing" }),
            novelTypographyRestoreItem("边距", 18, 18, { calls += "sidePadding" }),
            novelTypographyRestoreItem("首行缩进", true, true, { calls += "firstLineIndent" }),
            novelTypographyRestoreItem("两端对齐", false, true, { calls += "justify" }),
        )
}
