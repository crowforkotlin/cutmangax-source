package com.crow.mangax.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import java.util.Date

/**
 * MineComicInfoEntity
 *
 * 2024/2/6 21:04
 * @author crowforkotlin
 * @formatter:on
 */
@Entity(
    tableName = "copymanga_comic_reader_table",
    indices = [
        Index(value = ["comic_uuid"]),
        Index(
            value = ["account", "update_at", "comic_uuid"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.ASC],
        ),
    ],
    primaryKeys = ["account", "comic_uuid"],
)
data class MangaXMineReaderComicEntity(
    @ColumnInfo(name = "account") val mAccount: String,
    @ColumnInfo(name = "comic_uuid") val mComicUUID: String,
    @ColumnInfo(name = "chapter_uuid") val mChapterUUID: String,
    @ColumnInfo(name = "chapter_id") val mChapterId: Int,
    @ColumnInfo(name = "chapter_page_position") val mChapterPagePosition: Int,
    @ColumnInfo(name = "chapter_page_position_offset") val mChapterPagePositionOffset: Int,
    @ColumnInfo(name = "update_at") val mUpdatedAt: Date,
    @ColumnInfo(name = "created_at") val mCreatedAt: Date,
)
