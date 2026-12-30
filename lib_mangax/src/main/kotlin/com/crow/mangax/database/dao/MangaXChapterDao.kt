package com.crow.mangax.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.crow.mangax.database.entity.MangaXChapterEntity
import kotlinx.coroutines.flow.Flow
import java.util.Date

data class ReadName(
    val book_type: Int,
    val book_uuid: String,
    val chapter_name: String,
)

data class ChapterHistoryRow(
    val book_uuid: String,
    val book_name: String,
    val chapter_name: String,
    val path_word: String?,
    val update_at: Date,
)

@Dao
interface MangaXChapterDao {
    @Query("SELECT book_type, book_uuid, chapter_name FROM copymanga_book_chapter_table WHERE account = :account")
    fun observeReadNames(account: String): Flow<List<ReadName>>

    // 续读栏沿用原有效筛选与稳定排序，只把读取条数放宽到最近 3 本，不新增表结构。
    @Query(
        """SELECT * FROM copymanga_book_chapter_table
           WHERE account = :account AND book_type = :bookType AND path_word IS NOT NULL
           AND TRIM(path_word) != '' AND TRIM(chapter_uuid) != ''
           ORDER BY update_at DESC, book_uuid LIMIT 3""",
    )
    fun observeLatest(
        account: String,
        bookType: Int,
    ): Flow<List<MangaXChapterEntity>>

    @Query("SELECT * FROM copymanga_book_chapter_table")
    fun getAll(): MutableList<MangaXChapterEntity>

    @Query(
        """SELECT book_uuid, book_name, chapter_name, path_word, update_at
           FROM copymanga_book_chapter_table
           WHERE account = :account AND book_type = :bookType
           ORDER BY update_at DESC, book_uuid ASC""",
    )
    fun historyByType(
        account: String,
        bookType: Int,
    ): List<ChapterHistoryRow>

    @Query(
        "SELECT * FROM copymanga_book_chapter_table WHERE account = :account AND book_uuid = :bookUuid AND book_type = :bookType LIMIT 1",
    )
    fun observeBook(
        account: String,
        bookUuid: String,
        bookType: Int,
    ): Flow<MangaXChapterEntity?>

    /**
     * 设置页按作品类型清除本机阅读记录。
     *
     * 漫画与小说分成两个独立入口：一个清漫画页级表 + 漫画章表，一个只清小说章表。
     * 返回删除条数，调用方据此决定提示语（现在页面上不显示条数，但结果提示要用）。
     */
    @Query("DELETE FROM copymanga_book_chapter_table WHERE account = :account AND book_type = :bookType")
    fun clearByType(
        account: String,
        bookType: Int,
    ): Int

    /** 历史页删除单条本机记录：只删该账号下这一本书的章级进度。 */
    @Query(
        "DELETE FROM copymanga_book_chapter_table WHERE account = :account AND book_uuid = :bookUuid AND book_type = :bookType",
    )
    fun deleteByBook(
        account: String,
        bookUuid: String,
        bookType: Int,
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(vararg mangaXChapterEntity: MangaXChapterEntity)

    @Delete
    fun delete(mangaXChapterEntity: MangaXChapterEntity)

    @Update
    fun update(vararg mangaXChapterEntity: MangaXChapterEntity): Int

    @Upsert
    fun upSertChapter(mangaXChapterEntity: MangaXChapterEntity)
}
