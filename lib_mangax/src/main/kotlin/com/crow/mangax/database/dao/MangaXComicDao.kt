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

    @Query("SELECT * FROM copymanga_comic_reader_table WHERE account = :account")
    fun getComicsByAccount(account: String): MutableList<MangaXMineReaderComicEntity>

    /** 历史页要按最后阅读时间倒序展示本机记录 */
    @Query("SELECT * FROM copymanga_comic_reader_table WHERE account = :account ORDER BY update_at DESC")
    fun getComicsByAccountOrdered(account: String): MutableList<MangaXMineReaderComicEntity>

    @Query("SELECT COUNT(*) FROM copymanga_comic_reader_table")
    fun countAllComic(): Int

    /** 设置页「清除本地阅读缓存」用；返回删除条数，用于结果提示 */
    @Query("DELETE FROM copymanga_comic_reader_table WHERE account = :account")
    fun clearForAccount(account: String): Int

    /** 历史页删除单条本机记录：只删该账号下这一部漫画的页级进度。 */
    @Query(
        "DELETE FROM copymanga_comic_reader_table WHERE account = :account AND comic_uuid = :comicUuid",
    )
    fun deleteByComic(
        account: String,
        comicUuid: String,
    ): Int

    @Query(
        "SELECT * FROM copymanga_comic_reader_table WHERE account = :account AND comic_uuid = :comicUuid AND chapter_uuid = :chapterUuid LIMIT 1",
    )
    fun getComic(
        account: String,
        comicUuid: String,
        chapterUuid: String,
    ): MangaXMineReaderComicEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllComic(vararg comics: MangaXMineReaderComicEntity)

    @Delete
    fun deleteComic(comics: MangaXMineReaderComicEntity)

    @Update
    fun updateComic(vararg comics: MangaXMineReaderComicEntity): Int

    @Upsert
    fun upSertReaderComic(comics: MangaXMineReaderComicEntity)
}
