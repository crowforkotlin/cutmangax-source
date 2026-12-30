package com.crow.mangax.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.crow.base.application.app
import com.crow.base.component.BaseRoomDateConverter
import com.crow.mangax.database.dao.MangaXChapterDao
import com.crow.mangax.database.dao.MangaXComicDao
import com.crow.mangax.database.dao.MangaXMineDao
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.database.entity.MangaXComicChapterPageEntity
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity

@Database(
    entities = [
        MangaXMineAccountEntity::class,
        MangaXChapterEntity::class,
        MangaXMineReaderComicEntity::class,
        MangaXComicChapterPageEntity::class,
    ],
    version = 7,
)
@TypeConverters(BaseRoomDateConverter::class)
abstract class MangaXDatabase : RoomDatabase() {
    val mMineDao by lazy { mangaXMineDao() }
    val mComicDao by lazy { mangaXComicDao() }
    val mChapterDao by lazy { mangaXChapterDao() }

    abstract fun mangaXMineDao(): MangaXMineDao

    abstract fun mangaXComicDao(): MangaXComicDao

    abstract fun mangaXChapterDao(): MangaXChapterDao
}

// v3 没有时间戳。用 0 标记未知时间，恢复备份时不会盖过较新的记录。
internal val migration3To4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE copymanga_book_chapter_table ADD COLUMN update_at INTEGER NOT NULL DEFAULT 0")
        }
    }

// v4 章表没有账号。仅归属到唯一匹配的漫画页账号，无法判定的旧记录保留在游客下。
internal val migration4To5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE chapter_v5 (
                    book_uuid TEXT NOT NULL, book_name TEXT NOT NULL, book_type INTEGER NOT NULL,
                    chapter_name TEXT NOT NULL, chapter_uuid TEXT NOT NULL, chapter_next_uuid TEXT,
                    chapter_prev_uuid TEXT, update_at INTEGER NOT NULL, account TEXT NOT NULL,
                    PRIMARY KEY(account, book_type, book_uuid)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO chapter_v5
                SELECT c.book_uuid, c.book_name, c.book_type, c.chapter_name, c.chapter_uuid,
                       c.chapter_next_uuid, c.chapter_prev_uuid, c.update_at,
                       CASE WHEN COUNT(p.account) = 1 THEN MAX(p.account) ELSE '' END
                FROM copymanga_book_chapter_table c
                LEFT JOIN copymanga_comic_reader_table p ON c.book_type = 1
                    AND p.comic_uuid = c.book_uuid AND p.chapter_uuid = c.chapter_uuid
                GROUP BY c.book_uuid
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE copymanga_book_chapter_table")
            db.execSQL("ALTER TABLE chapter_v5 RENAME TO copymanga_book_chapter_table")
        }
    }

// 旧记录没有可靠的作品链接，保留 NULL，点击时再尝试从缓存补齐。
internal val migration5To6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE copymanga_book_chapter_table ADD COLUMN path_word TEXT")
        }
    }

// 历史和续读按账号及时间取数，索引避免每次打开页面都排序。
internal val migration6To7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_copymanga_book_chapter_table_account_book_type_update_at_book_uuid " +
                    "ON copymanga_book_chapter_table (account ASC, book_type ASC, update_at DESC, book_uuid ASC)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_copymanga_comic_reader_table_account_update_at_comic_uuid " +
                    "ON copymanga_comic_reader_table (account ASC, update_at DESC, comic_uuid ASC)",
            )
        }
    }

val appMangaXDatabase by lazy {
    Room
        .databaseBuilder(app, MangaXDatabase::class.java, "preference.mangax.db")
        .addMigrations(migration3To4, migration4To5, migration5To6, migration6To7)
        .fallbackToDestructiveMigrationFrom(true, 1, 2)
        .build()
}
