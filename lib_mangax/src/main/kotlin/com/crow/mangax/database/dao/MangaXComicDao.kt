package com.crow.mangax.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity

@Dao
interface MangaXComicDao {
    @Query("SELECT * FROM copymanga_comic_reader_table")
    fun getAllComic(): MutableList<MangaXMineReaderComicEntity>

    @Query("SELECT * FROM copymanga_comic_reader_table WHERE account LIKE :account")
    fun getComicsByAccount(account: String): MutableList<MangaXMineReaderComicEntity>

    @Query("SELECT * FROM copymanga_comic_reader_table WHERE account LIKE :account AND comic_uuid LIKE :comicUuid AND chapter_uuid LIKE :chapterUuid LIMIT 1")
    fun getComic(account: String, comicUuid: String, chapterUuid: String): MangaXMineReaderComicEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllComic(vararg comics: MangaXMineReaderComicEntity)

    @Delete
    fun deleteComic(comics: MangaXMineReaderComicEntity)

    @Update
    fun updateComic(vararg comics: MangaXMineReaderComicEntity): Int

    @Upsert
    fun upSertReaderComic(comics: MangaXMineReaderComicEntity)
}