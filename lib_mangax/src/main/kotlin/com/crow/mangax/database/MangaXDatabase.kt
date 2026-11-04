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
    ], version = 3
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