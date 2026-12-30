package com.crow.mangax.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.crow.mangax.database.entity.MangaXMineReaderComicEntity
import java.util.Date

data class ComicHistoryRow(
    val comic_uuid: String,
    val book_name: String?,
    val path_word: String?,
    val chapter_name: String,
    val chapter_page_position: Int,
    val update_at: Date,
)

@Dao
interface MangaXComicDao {
    @Query("SELECT * FROM copymanga_comic_reader_table")
    fun getAllComic(): MutableList<MangaXMineReaderComicEntity>

    @Query("SELECT * FROM copymanga_comic_reader_table WHERE account = :account")
    fun getComicsByAccount(account: String): MutableList<MangaXMineReaderComicEntity>

    // 页级记录可能没有对应章，或章已变化，只有匹配时才能显示章名。
    @Query(
        """SELECT r.comic_uuid, c.book_name, c.path_word,
                  CASE WHEN c.chapter_uuid = r.chapter_uuid THEN c.chapter_name ELSE '' END AS chapter_name,
                  r.chapter_page_position, r.update_at
           FROM copymanga_comic_reader_table AS r
           LEFT JOIN copymanga_book_chapter_table AS c
             ON c.account = r.account AND c.book_type = :bookType AND c.book_uuid = r.comic_uuid
           WHERE r.account = :account
           ORDER BY r.update_at DESC, r.comic_uuid ASC""",
    )
    fun comicHistory(
        account: String,
        bookType: Int,
    ): List<ComicHistoryRow>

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
