package com.crow.mangax.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.crow.mangax.database.entity.MangaXChapterEntity

@Dao
interface MangaXChapterDao {
    @Query("SELECT * FROM copymanga_book_chapter_table")
    fun getAll(): MutableList<MangaXChapterEntity>

    @Query("SELECT * FROM copymanga_book_chapter_table WHERE book_uuid LIKE :bookUuid AND book_type LIKE :bookType LIMIT 1")
    fun find(bookUuid: String, bookType: Int): MangaXChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(vararg mangaXChapterEntity: MangaXChapterEntity)

    @Delete
    fun delete(mangaXChapterEntity: MangaXChapterEntity)

    @Update
    fun update(vararg mangaXChapterEntity: MangaXChapterEntity): Int

    @Upsert
    fun upSertChapter(mangaXChapterEntity: MangaXChapterEntity)
}