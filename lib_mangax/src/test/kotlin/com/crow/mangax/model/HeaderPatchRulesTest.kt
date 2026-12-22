package com.crow.mangax.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 头补丁的应用规则。
 *
 * 这些断言对应的是"远程配置下发之后线上会怎样"，不是内部实现细节：
 * 撤销、覆盖、保留本地状态三件事任一失效，都会表现为服务端返回 `code:210`
 * 或请求打到错误的主机，而不会在客户端报错。
 */
class HeaderPatchRulesTest {
    private val base =
        mapOf(
            "user-agent" to "UA",
            "platform" to "1",
            "version" to "3.1.1",
            "webp" to "1",
            MangaXStrings.PMXAPI to "1",
        )

    @Test
    fun `没有补丁时原样返回`() {
        assertEquals(base, HeaderPatchRules.apply(base, emptyList(), emptyMap()))
    }

    @Test
    fun `append 覆盖同名键`() {
        val out = HeaderPatchRules.apply(base, emptyList(), mapOf("version" to "3.0.0"))
        assertEquals("3.0.0", out["version"])
        assertEquals("1", out["platform"])
    }

    @Test
    fun `append 新增的键在下次不带时消失`() {
        // 这是"重新建表再套用"的核心收益：旧实现直接在原表上 append，
        // 这个键会一直留着，直到再发一份显式 remove。
        val withExtra = HeaderPatchRules.apply(base, emptyList(), mapOf("x-test" to "1"))
        assertTrue(withExtra.containsKey("x-test"))

        val nextRound = HeaderPatchRules.apply(base, emptyList(), emptyMap())
        assertFalse("上一轮的键不应残留", nextRound.containsKey("x-test"))
    }

    @Test
    fun `remove 删除键且大小写不敏感`() {
        val out = HeaderPatchRules.apply(base, listOf("User-Agent"), emptyMap())
        assertFalse(out.keys.any { it.equals("user-agent", ignoreCase = true) })
    }

    @Test
    fun `authorization 不能被远程删除`() {
        val out = HeaderPatchRules.apply(base, listOf("authorization"), emptyMap())
        // base 里没有 authorization，规则只能"阻止注入"，删除时不能误删别的键
        assertFalse(out.containsKey("authorization"))
        val withToken = base + ("authorization" to "Token abc")
        assertEquals("Token abc", HeaderPatchRules.apply(withToken, listOf("authorization"), emptyMap())["authorization"])
    }

    @Test
    fun `authorization 不能被远程注入或改写`() {
        val out = HeaderPatchRules.apply(base, emptyList(), mapOf("Authorization" to "Token evil"))
        assertFalse("远程不能塞入登录态", out.keys.any { it.equals("authorization", ignoreCase = true) })
    }

    @Test
    fun `PmxApi 不能被远程改写`() {
        // 改成分流值别的数字会让请求打到默认域名或番剧主机
        val out = HeaderPatchRules.apply(base, emptyList(), mapOf(MangaXStrings.PMXAPI to "4"))
        assertEquals("1", out[MangaXStrings.PMXAPI])

        val removed = HeaderPatchRules.apply(base, listOf(MangaXStrings.PMXAPI), emptyMap())
        assertEquals("1", removed[MangaXStrings.PMXAPI])
    }

    @Test
    fun `不修改传入的 base`() {
        val mutable = LinkedHashMap(base)
        HeaderPatchRules.apply(mutable, emptyList(), mapOf("version" to "9.9.9"))
        assertEquals("3.1.1", mutable["version"])
    }
}
