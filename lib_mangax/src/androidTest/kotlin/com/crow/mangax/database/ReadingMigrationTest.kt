package com.crow.mangax.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Date

class ReadingMigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            MangaXDatabase::class.java,
        )

    @Test
    fun migrateTimeIndexesWithoutChangingRecords() {
        val name = "history-index-migration-test.db"
        helper.createDatabase(name, 6).use { db ->
            db.execSQL(
                """INSERT INTO copymanga_book_chapter_table
                   (book_uuid, book_name, book_type, chapter_name, chapter_uuid, update_at, account, path_word)
                   VALUES ('book','Book',1,'Chapter','chapter',42,'user',NULL)""",
            )
            db.execSQL(
                """INSERT INTO copymanga_comic_reader_table
                   VALUES ('user','book','chapter',1,4,0,43,1)""",
            )
        }
        helper.runMigrationsAndValidate(name, 7, true, migration6To7).use { db ->
            db.query("SELECT account, update_at, path_word FROM copymanga_book_chapter_table").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals("user", rows.getString(0))
                assertEquals(42L, rows.getLong(1))
                assertTrue(rows.isNull(2))
            }
            db.query("SELECT chapter_page_position FROM copymanga_comic_reader_table").use { rows ->
                assertTrue(rows.moveToFirst())
                assertEquals(4, rows.getInt(0))
            }
        }
    }

    @Test
    fun historyQueriesKeepAccountTypeAndChapterScope() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MangaXDatabase::class.java).allowMainThreadQueries().build()
        try {
            val chapter =
                MangaXChapterEntity(
                    mBookUuid = "book",
                    mBookName = "Book",
                    mChapterType = 1,
                    mChapterName = "Chapter",
                    mChapterCurrentUuid = "chapter",
                    mChapterNextUuid = null,
                    mChapterPrevUuid = null,
                    mUpdatedAt = Date(42),
                    mAccount = "user",
                )
            db.mChapterDao.insertAll(
                chapter,
                chapter.copy(mAccount = "other", mBookName = "Private"),
                chapter.copy(mChapterType = 2, mBookName = "Novel"),
            )
            val reader = MangaXMineReaderComicEntity("user", "book", "chapter", 1, 4, 0, Date(43), Date(1))
            db.mComicDao.insertAllComic(
                reader,
                reader.copy(mAccount = "other", mChapterUUID = "changed"),
                reader.copy(mComicUUID = "missing"),
            )
            val comics = db.mComicDao.comicHistory("user", 1).associateBy { it.comic_uuid }
            assertEquals("Book", comics["book"]?.book_name)
            assertEquals("Chapter", comics["book"]?.chapter_name)
            assertEquals(null, comics["missing"]?.book_name)
            assertEquals("", comics["missing"]?.chapter_name)
            assertEquals(
                "",
                db.mComicDao
                    .comicHistory("other", 1)
                    .single()
                    .chapter_name,
            )
            assertEquals(
                "Novel",
                db.mChapterDao
                    .historyByType("user", 2)
                    .single()
                    .book_name,
            )
        } finally {
            db.close()
        }
    }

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
