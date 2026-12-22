package com.crow.mangax.database.entity

import com.crow.base.tools.extensions.toJson
import com.crow.base.tools.extensions.toTypeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 回归：登录账号靠 `toJson` / `toTypeEntity` 在 DataStore 里存取。
 *
 * `MangaXMineAccountEntity` 同时是 Room 实体，容易在迁移到 kotlinx.serialization 时
 * 只保留 Room 注解而漏掉 `@Serializable`。漏掉的后果是 `serializer<T>()` 找不到
 * 序列化器，`toTypeEntity` 返回 null，登录 token 与用户名在冷启动时读空、
 * 表现为"已登录却显示未登录"，且不抛异常。
 */
class MangaXMineAccountEntitySerializationTest {
    @Test
    fun `账号实体往返后保留 token 与用户名`() {
        val original =
            MangaXMineAccountEntity(
                mUsername = "reader",
                mPassword = null,
                mNickname = "昵称",
                mGender = null,
                mToken = "token-abc",
                mIcon = null,
                mCreateDate = "2026-11-06",
            )

        val text = toJson(original)
        assertNotNull("toJson(MangaXMineAccountEntity) 返回了 null", text)

        val parsed = text.toTypeEntity<MangaXMineAccountEntity>()
        assertNotNull("MangaXMineAccountEntity 往返后解析失败：$text", parsed)
        assertEquals("reader", parsed!!.mUsername)
        assertEquals("token-abc", parsed.mToken)
        assertEquals("昵称", parsed.mNickname)
    }
}
