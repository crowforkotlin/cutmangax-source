package com.crow.mangax.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import java.util.Date

@Entity(
    tableName = "copymanga_book_chapter_table",
    primaryKeys = ["account", "book_type", "book_uuid"],
    indices = [
        Index(
            value = ["account", "book_type", "update_at", "book_uuid"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.DESC, Index.Order.ASC],
        ),
    ],
)
data class MangaXChapterEntity(
    @ColumnInfo(name = "book_uuid") val mBookUuid: String,
    @ColumnInfo(name = "book_name") val mBookName: String,
    @ColumnInfo(name = "book_type") val mChapterType: Int,
    @ColumnInfo(name = "chapter_name") val mChapterName: String,
    @ColumnInfo(name = "chapter_uuid") val mChapterCurrentUuid: String,
    @ColumnInfo(name = "chapter_next_uuid") val mChapterNextUuid: String?,
    @ColumnInfo(name = "chapter_prev_uuid") val mChapterPrevUuid: String?,
    // 历史页要把本机记录和服务端记录放在一起按时间倒序排，这张表原来没有时间列就没法比较。
    // 写入方（阅读器换章、详情页登记）都是整行 upsert，所以默认取构造时刻即等于
    // "最后一次读这本书"的时间，调用点不需要逐个传值（阅读器不在本次改动范围内）。
    @ColumnInfo(name = "update_at") val mUpdatedAt: Date = Date(),
    @ColumnInfo(name = "account") val mAccount: String,
    @ColumnInfo(name = "path_word") val mPathWord: String? = null,
)
