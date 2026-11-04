package com.crow.mangax.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "copymanga_book_chapter_table")
data class MangaXChapterEntity(
    @PrimaryKey
    @ColumnInfo(name = "book_uuid") val mBookUuid: String,
    @ColumnInfo(name = "book_name") val mBookName: String,
    @ColumnInfo(name = "book_type") val mChapterType: Int,
    @ColumnInfo(name = "chapter_name") val mChapterName: String,
    @ColumnInfo(name = "chapter_uuid") val mChapterCurrentUuid: String,
    @ColumnInfo(name = "chapter_next_uuid") val mChapterNextUuid: String?,
    @ColumnInfo(name = "chapter_prev_uuid") val mChapterPrevUuid: String?,
)