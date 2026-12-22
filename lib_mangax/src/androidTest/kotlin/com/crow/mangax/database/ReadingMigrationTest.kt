package com.crow.mangax.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReadingMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            MangaXDatabase::class.java,
        )

    @Test
    fun migrateLegacyAccountsWithoutGuessingOwnership() {
        val name = "history-migration-test.db"
        // 旧版未导出结构。复用未改动的表，按旧版字段重建章节表，最终由 Room 校验整个库。
        helper.createDatabase(name, 6).use { db ->
            db.execSQL("DROP TABLE copymanga_book_chapter_table")
            db.execSQL(
                """
                CREATE TABLE copymanga_book_chapter_table (
                    book_uuid TEXT NOT NULL PRIMARY KEY, book_name TEXT NOT NULL, book_type INTEGER NOT NULL,
                    chapter_name TEXT NOT NULL, chapter_uuid TEXT NOT NULL, chapter_next_uuid TEXT,
                    chapter_prev_uuid TEXT, update_at INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO copymanga_book_chapter_table VALUES
                    ('a','A',1,'one','x',NULL,NULL,10),
                    ('b','B',1,'two','y',NULL,NULL,20),
                    ('c','C',2,'three','z',NULL,NULL,30)
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO copymanga_comic_reader_table VALUES
                    ('user','a','x',1,4,12,10,1), ('user','b','y',1,2,0,20,1),
                    ('other','b','y',1,3,0,20,1), ('other','c','z',1,5,0,30,1)
                """.trimIndent(),
            )
            db.version = 4
        }
        helper.runMigrationsAndValidate(name, 6, true, migration4To5, migration5To6).use { db ->
            db.query("SELECT account, update_at, path_word FROM copymanga_book_chapter_table ORDER BY book_uuid").use { rows ->
                assertEquals(3, rows.count)
                listOf("user", "", "").forEachIndexed { index, account ->
                    assertTrue(rows.moveToNext())
                    assertEquals(account, rows.getString(0))
                    assertEquals((index + 1) * 10L, rows.getLong(1))
                    assertTrue(rows.isNull(2))
                }
            }
        }
    }
}
