package com.crow.module_book.reader.novel

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelTapZonesTest {
    @Test fun defaultsFollowTheDominantAxisInBothOrientations() {
        val zones = NovelTapZones()
        assertEquals(-1, zones.direction(10f, 300f, 300, 600))
        assertEquals(1, zones.direction(290f, 300f, 300, 600))
        assertEquals(0, zones.direction(150f, 300f, 300, 600))
        assertEquals(-1, zones.direction(290f, 10f, 300, 600))
        assertEquals(1, zones.direction(590f, 10f, 600, 300))
        assertEquals(0, zones.direction(0f, 0f, 0, 0))
    }

    @Test fun missingOrCorruptBackupsCannotReplaceTheLocalLayout() {
        assertEquals(null, NovelTapZones.restore(null, false))
        assertEquals(null, NovelTapZones.restore("xxxxmxxxx", false))
        assertEquals(null, NovelTapZones.restore("aaaaaaaaa", true))
        assertEquals(null, NovelTapZones.restore("pan", false))
        val saved = NovelTapZones("panamanap", true)
        assertEquals(saved, NovelTapZones.restore(saved.pattern, saved.reversed))
    }

    @Test fun manualZonesAreIndependentOfReversalAndCannotLockOutSettings() {
        val normal = NovelTapZones(reversed = true)
        assertEquals(-1, normal.direction(270f, 150f, 300, 300))
        val next = normal.cycle(5)
        assertEquals(1, next.direction(270f, 150f, 300, 300))
        val previous = next.cycle(5)
        assertEquals(-1, previous.direction(270f, 150f, 300, 300))
        val menu = previous.cycle(5)
        assertEquals(0, menu.direction(270f, 150f, 300, 300))
        assertEquals(normal, menu.cycle(5))
        assertEquals(normal, normal.cycle(NovelTapZones.CENTER))
        assertEquals(0, NovelTapZones("nnnnnnnnn").direction(150f, 150f, 300, 300))
        assertEquals(NovelTapZones.Action.AUTO, NovelTapZones("?")[0])
    }
}
