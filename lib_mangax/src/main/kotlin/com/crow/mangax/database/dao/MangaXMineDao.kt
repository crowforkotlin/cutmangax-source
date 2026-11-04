package com.crow.mangax.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.crow.mangax.database.entity.MangaXMineAccountEntity

@Dao
interface MangaXMineDao {
    @Query("SELECT * FROM copymanga_account_table")
    fun getAccountList(): MutableList<MangaXMineAccountEntity>

    @Query("SELECT * FROM copymanga_account_table WHERE username LIKE :username")
    fun getAccountByUsername(username: String): MutableList<MangaXMineAccountEntity>

    @Query("SELECT * FROM copymanga_account_table WHERE username LIKE :usernam LIMIT 1")
    fun findAccount(usernam: String): MangaXMineAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllAccount(vararg accounts: MangaXMineAccountEntity)

    @Delete
    fun deleteAccount(account: MangaXMineAccountEntity)

    @Update
    fun updateAccount(vararg accounts: MangaXMineAccountEntity): Int

    @Upsert
    fun upSertAccount(account: MangaXMineAccountEntity)
}