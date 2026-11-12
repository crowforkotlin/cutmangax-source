package com.crow.mangax.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.crow.base.component.BaseRoomDateConverter
import com.crow.base.tools.extensions.buildDatabase
import com.crow.mangax.database.dao.MangaXChapterDao
import com.crow.mangax.database.dao.MangaXComicDao
import com.crow.mangax.database.entity.MangaXChapterEntity
import com.crow.mangax.database.entity.MangaXComicChapterPageEntity
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import com.crow.mangax.database.dao.MangaXMineDao
import com.crow.mangax.database.entity.MangaXMineAccountEntity

@Database(
    entities = [
        MangaXMineAccountEntity::class,
        MangaXChapterEntity::class,
        MangaXMineReaderComicEntity::class,
        MangaXComicChapterPageEntity::class,
    ],
    // 4：copymanga_book_chapter_table 新增 update_at（历史页合并排序需要章级时间戳）。
    // 本库没有 migration 列表：buildDatabase 用 fallbackToDestructiveMigration，
    // 版本变化时重建表。代价是升级后本地阅读进度被清空，但进度可以重新产生，
    // 而服务端历史仍然在，所以这里不做逐版本迁移。
    version = 4
)
@TypeConverters(BaseRoomDateConverter::class)
abstract class MangaXDatabase : RoomDatabase() {

    val mMineDao by lazy { mangaXMineDao() }
    val mComicDao by lazy { mangaXComicDao() }
    val mChapterDao by lazy { mangaXChapterDao() }

    abstract fun mangaXMineDao(): MangaXMineDao
    abstract fun mangaXComicDao() : MangaXComicDao
    abstract fun mangaXChapterDao() : MangaXChapterDao
}

val appMangaXDatabase by lazy { buildDatabase<MangaXDatabase>("preference.mangax.db") }