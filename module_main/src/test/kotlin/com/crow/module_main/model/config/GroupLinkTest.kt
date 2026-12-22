package com.crow.module_main.model.config

import com.crow.base.tools.extensions.baseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * `group.json` 反序列化与关于页回退合并规则测试。
 *
 * `ConfigRepository` 直接用 `baseJson.decodeFromString(serializer<GroupLink>(), ...)` 解码，
 * 字段缺省、显式 `null`、旧版无 `qq` 配置隔离以及协议校验都必须在不发版改配置的前提下稳定生效。
 */
class GroupLinkTest {
    private val defaultTitle = "闲聊、技术都可加群交流、非常欢迎^_^"
    private val defaultGroup = "Group : 554131516"
    private val defaultGroupUrl =
        "https://qun.qq.com/universal-share/share?ac=1&authKey=J%2FXqy%2BpQRJ53rofg7Bq4OZS0zsIgsjdwCiDY2CiF%2FfNZlpQ4SsR9rIv7SqTGhdRa&busi_data=eyJncm91cENvZGUiOiI1NTQxMzE1MTYiLCJ0b2tlbiI6Ilo0Nk9ORkkxRjZoa2N0WFlhREpFSlNyNW1BUVpnVkdhQXJDVWIxNFF4Z2JTMmo2bFBuSzV4R2RhL0MrWWNkeUoiLCJ1aW4iOiIzMDQ4NTA1OTExIn0%3D&data=nEffZdb70QToEyX_G2R2W1iKHjxvpiK_Rh7TF7Xi4OvLZRnHhgBzNtH_WCiW37DRXHW5nBrFPk-kAUrPueHAsw&svctype=4&tempid=h5_group_info"

    @Test
    fun `旧版仅含 url 与 name 的配置可正常反序列化且不覆盖本地新群号`() {
        val raw = """{"url":"https://pd.qq.com/s/4wvmiofi1?b=5","name":"PasteMangaX 交流群"}"""
        val parsed = baseJson.decodeFromString(GroupLink.serializer(), raw)
        assertEquals("https://pd.qq.com/s/4wvmiofi1?b=5", parsed.url)
        assertEquals("PasteMangaX 交流群", parsed.name)
        assertNull(parsed.qq)

        val resolved =
            resolveAboutGroup(
                remote = parsed,
                defaultGroupTitle = defaultTitle,
                defaultGroupValue = defaultGroup,
                defaultGroupUrl = defaultGroupUrl,
            )
        assertEquals(defaultTitle, resolved.groupTitle)
        assertEquals("Group : 554131516", resolved.groupValue)
        assertEquals(defaultGroupUrl, resolved.groupUrl)
        assertEquals("554131516", resolved.groupCopyText)
    }

    @Test
    fun `完整字段与未知扩展字段可正常反序列化`() {
        val raw =
            """
            {
              "name": "乌鸦交流二群",
              "qq": "987654321",
              "url": "https://qun.qq.com/universal-share/share?ac=1",
              "future_key": "ignored"
            }
            """.trimIndent()
        val parsed = baseJson.decodeFromString(GroupLink.serializer(), raw)
        assertEquals("乌鸦交流二群", parsed.name)
        assertEquals("987654321", parsed.qq)
        assertEquals("https://qun.qq.com/universal-share/share?ac=1", parsed.url)
    }

    @Test
    fun `空对象与显式 null 字段回退为属性默认值`() {
        val empty = baseJson.decodeFromString(GroupLink.serializer(), "{}")
        assertEquals(GroupLink(), empty)

        val explicitNulls =
            baseJson.decodeFromString(
                GroupLink.serializer(),
                """{"url":null,"name":null,"qq":null}""",
            )
        assertEquals(GroupLink(), explicitNulls)
    }

    @Test
    fun `远程未返回或全空时回退本地默认群组信息与默认加群链接`() {
        val expected =
            ResolvedAboutGroup(
                groupTitle = defaultTitle,
                groupValue = defaultGroup,
                groupUrl = defaultGroupUrl,
                groupCopyText = "554131516",
            )
        assertEquals(
            expected,
            resolveAboutGroup(null, defaultTitle, defaultGroup, defaultGroupUrl),
        )
        assertEquals(
            expected,
            resolveAboutGroup(GroupLink(), defaultTitle, defaultGroup, defaultGroupUrl),
        )
    }

    @Test
    fun `远程下发纯数字 qq 时自动拼装展示前缀并保留纯群号用于复制`() {
        val resolved =
            resolveAboutGroup(
                remote =
                    GroupLink(
                        name = " 乌鸦交流二群 ",
                        qq = " 987654321 ",
                        url = " https://qun.qq.com/universal-share/share?ac=1 ",
                    ),
                defaultGroupTitle = defaultTitle,
                defaultGroupValue = defaultGroup,
                defaultGroupUrl = defaultGroupUrl,
            )
        assertEquals("乌鸦交流二群", resolved.groupTitle)
        assertEquals("Group : 987654321", resolved.groupValue)
        assertEquals("https://qun.qq.com/universal-share/share?ac=1", resolved.groupUrl)
        assertEquals("987654321", resolved.groupCopyText)
    }

    @Test
    fun `远程换群但未配新链接时不再跳转旧默认群链接`() {
        val resolved =
            resolveAboutGroup(
                remote = GroupLink(qq = "二群：987654321", url = ""),
                defaultGroupTitle = defaultTitle,
                defaultGroupValue = defaultGroup,
                defaultGroupUrl = defaultGroupUrl,
            )
        assertEquals(defaultTitle, resolved.groupTitle)
        assertEquals("二群：987654321", resolved.groupValue)
        assertNull(resolved.groupUrl)
        assertEquals("二群：987654321", resolved.groupCopyText)
    }

    @Test
    fun `非法协议不作为外部跳转链接`() {
        val resolved =
            resolveAboutGroup(
                remote =
                    GroupLink(
                        url = "javascript:alert(1)",
                        qq = "123456789",
                    ),
                defaultGroupTitle = defaultTitle,
                defaultGroupValue = defaultGroup,
                defaultGroupUrl = defaultGroupUrl,
            )
        assertNull(resolved.groupUrl)
        assertEquals("Group : 123456789", resolved.groupValue)
        assertEquals("123456789", resolved.groupCopyText)
    }
}
