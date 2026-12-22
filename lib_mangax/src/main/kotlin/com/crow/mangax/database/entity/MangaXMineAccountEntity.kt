package com.crow.mangax.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.crow.base.tools.extensions.SecretStore
import kotlinx.serialization.Serializable

/**
 * MineComicInfoEntity
 *
 * 2024/2/6 21:04
 * @author crowforkotlin
 * @formatter:on
 */
@Serializable
@Entity(tableName = "copymanga_account_table")
data class MangaXMineAccountEntity(
    @PrimaryKey
    @ColumnInfo(name = "username") val mUsername: String,
    @ColumnInfo(name = "password") val mPassword: String?,
    @ColumnInfo(name = "nickname") val mNickname: String,
    @ColumnInfo(name = "gender") val mGender: String?,
    @ColumnInfo(name = "token") val mToken: String,
    @ColumnInfo(name = "icon") val mIcon: String?,
    @ColumnInfo(name = "create_date") val mCreateDate: String,
)

fun MangaXMineAccountEntity.forStorage() =
    copy(
        mPassword = null,
        mToken = SecretStore.seal("account:$mUsername", mToken),
    )

fun MangaXMineAccountEntity.forSession(): MangaXMineAccountEntity? =
    SecretStore.open("account:$mUsername", mToken)?.let { copy(mPassword = null, mToken = it) }
