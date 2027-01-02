package com.crow.module_main.model.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新弹窗的提示规则。
 *
 * 后台 `MainService` 每分钟轮询一次 `update.json`，所以"同一版本不重复提示"必须是
 * 明确的数据规则，不能靠界面层的 dialog tag 去凑——tag 只能挡住同一时刻的两个弹窗，
 * 挡不住一分钟后又来一个。
 */
class UpdatePolicyTest {
    @Test fun settingsResultAdvancesOnlyAfterPermissionIsGranted() {
        assertEquals(UpdateAction.NOTIFICATIONS, nextUpdateAction(false, false))
        assertEquals(UpdateAction.INSTALL_PERMISSION, nextUpdateAction(true, false, UpdateAction.NOTIFICATIONS))
        assertEquals(UpdateAction.DOWNLOAD, nextUpdateAction(true, true, UpdateAction.INSTALL_PERMISSION))
        assertEquals(UpdateAction.DOWNLOAD, nextUpdateAction(true, true, UpdateAction.NOTIFICATIONS))
        assertEquals(UpdateAction.DOWNLOAD, nextUpdateAction(true, true))
    }

    @Test fun deniedPermissionsDoNotReopenSettings() {
        assertEquals(UpdateAction.NOTIFICATIONS_DENIED, nextUpdateAction(false, true, UpdateAction.NOTIFICATIONS))
        assertEquals(UpdateAction.NOTIFICATIONS_DENIED, nextUpdateAction(false, true, UpdateAction.INSTALL_PERMISSION))
        assertEquals(UpdateAction.INSTALL_DENIED, nextUpdateAction(true, false, UpdateAction.INSTALL_PERMISSION))
        assertEquals(UpdateAction.INSTALL_PERMISSION, nextUpdateAction(true, false))
    }

    @Test fun `开关与节点类型共同决定是否应用内下载`() {
        val link = "https://example.com/app.apk"
        assertEquals(UpdateLaunch.IN_APP, resolveUpdateLaunch(online = true, inAppUpdate = true, url = link))
        assertEquals(UpdateLaunch.EXTERNAL, resolveUpdateLaunch(online = true, inAppUpdate = false, url = link))
        assertEquals(UpdateLaunch.EXTERNAL, resolveUpdateLaunch(online = false, inAppUpdate = true, url = link))
        assertEquals(UpdateLaunch.EXTERNAL, resolveUpdateLaunch(online = false, inAppUpdate = false, url = link))
    }

    @Test fun `只接受带主机且无凭据的 http 与 https 绝对地址`() {
        assertTrue(isValidUpdateUrl("http://example.com"))
        assertTrue(isValidUpdateUrl("HTTPS://example.com:8443/path/app.apk?token=1#top"))
        assertTrue(isValidUpdateUrl("http://127.0.0.1:8080/update"))
        assertTrue(isValidUpdateUrl("http://[::1]:8080/update"))

        assertFalse(isValidUpdateUrl(null))
        assertFalse(isValidUpdateUrl(""))
        assertFalse(isValidUpdateUrl("   "))
        assertFalse(isValidUpdateUrl("example.com/app.apk"))
        assertFalse(isValidUpdateUrl("/app.apk"))
        assertFalse(isValidUpdateUrl("//example.com/app.apk"))
        assertFalse(isValidUpdateUrl("ftp://example.com/app.apk"))
        assertFalse(isValidUpdateUrl("javascript:alert(1)"))
        assertFalse(isValidUpdateUrl("file:///sdcard/app.apk"))
        assertFalse(isValidUpdateUrl("http://"))
        assertFalse(isValidUpdateUrl("http:///app.apk"))
        assertFalse(isValidUpdateUrl("http:example.com"))
        assertFalse(isValidUpdateUrl("http://user@example.com/app.apk"))
        assertFalse(isValidUpdateUrl("http://user:pass@example.com/app.apk"))
        assertFalse(isValidUpdateUrl("http://@example.com/app.apk"))
        assertFalse(isValidUpdateUrl("http://example.com:0/app.apk"))
        assertFalse(isValidUpdateUrl("http://example.com:99999/app.apk"))
        assertFalse(isValidUpdateUrl("http://exa mple.com/app.apk"))
        assertFalse(isValidUpdateUrl("http://[::1/app.apk"))
        assertFalse(isValidUpdateUrl("http://example.com/\n"))
    }

    @Test fun `非法地址在任何开关和节点状态下都不启动`() {
        assertEquals(UpdateLaunch.INVALID, resolveUpdateLaunch(online = true, inAppUpdate = true, url = ""))
        assertEquals(UpdateLaunch.INVALID, resolveUpdateLaunch(online = true, inAppUpdate = false, url = "ftp://example.com/app.apk"))
        assertEquals(
            UpdateLaunch.INVALID,
            resolveUpdateLaunch(online = false, inAppUpdate = true, url = "http://user:pass@example.com/app.apk"),
        )
    }

    @Test
    fun `空地址列表没有可用更新节点`() {
        assertTrue(validUpdateUrls(emptyList()).isEmpty())
        assertNull(
            prepareUpdateInfo(
                currentVersionCode = 218,
                update = UpdateInfo(force = true, latest = Release(versionCode = 299)),
            ),
        )
    }

    @Test
    fun `全部地址无效时没有可用更新节点`() {
        val urls =
            listOf(
                DownloadUrl(name = "空白", url = "   "),
                DownloadUrl(name = "相对路径", url = "example.com/app.apk"),
                DownloadUrl(name = "协议不支持", url = "ftp://example.com/app.apk"),
                DownloadUrl(name = "带凭据", url = "http://user:pass@example.com/app.apk"),
            )
        assertTrue(validUpdateUrls(urls).isEmpty())
        assertNull(
            prepareUpdateInfo(
                currentVersionCode = 218,
                update = UpdateInfo(force = true, latest = Release(versionCode = 299, urls = urls)),
            ),
        )
    }

    @Test
    fun `混合地址只保留合法节点并保持原有顺序和强制策略`() {
        val urls =
            listOf(
                DownloadUrl(name = "空白", url = "  "),
                DownloadUrl(name = "合法一", url = "  https://example.com/one.apk  ", online = true),
                DownloadUrl(name = "非法", url = "javascript:alert(1)"),
                DownloadUrl(name = "合法二", url = "http://example.com/two.apk", online = false),
                DownloadUrl(name = "非法协议", url = "ftp://example.com/app.apk"),
            )
        val valid = validUpdateUrls(urls)
        assertEquals(listOf("合法一", "合法二"), valid.map { it.name })
        assertEquals(listOf("https://example.com/one.apk", "http://example.com/two.apk"), valid.map { it.url })
        assertTrue(valid.first().online)
        assertFalse(valid.last().online)

        val prepared =
            prepareUpdateInfo(
                currentVersionCode = 218,
                update = UpdateInfo(force = true, latest = Release(versionCode = 299, urls = urls)),
            )
        assertNotNull(prepared)
        assertTrue(prepared?.force == true)
        assertEquals(listOf("合法一", "合法二"), prepared?.latest?.urls?.map { it.name })

        val forcedByVersion =
            prepareUpdateInfo(
                currentVersionCode = 218,
                update =
                    UpdateInfo(
                        force = false,
                        forceVersionCode = 219,
                        latest = Release(versionCode = 299, urls = urls),
                    ),
            )
        assertNotNull(forcedByVersion)
        assertTrue(forcedByVersion?.force == true)
    }

    @Test fun `应用内流程中途关闭开关时权限回调直接中止`() {
        assertEquals(UpdateAction.IN_APP_DISABLED, nextUpdateAction(false, false, null, inAppUpdate = false))
        assertEquals(
            UpdateAction.IN_APP_DISABLED,
            nextUpdateAction(true, true, UpdateAction.NOTIFICATIONS, inAppUpdate = false),
        )
        assertEquals(
            UpdateAction.IN_APP_DISABLED,
            nextUpdateAction(true, true, UpdateAction.INSTALL_PERMISSION, inAppUpdate = false),
        )
        assertEquals(
            UpdateAction.IN_APP_DISABLED,
            nextUpdateAction(false, false, UpdateAction.NOTIFICATIONS, inAppUpdate = false),
        )
    }

    @Test
    fun `本机版本不低于远端时任何强制配置都不提示`() {
        assertFalse(shouldPromptUpdate(218, 218, false, 0))
        assertFalse(shouldPromptUpdate(218, 218, true, 0))
        assertFalse(shouldPromptUpdate(218, 218, false, 0, forceVersionCode = 999))
        assertFalse(shouldPromptUpdate(300, 218, true, 0))
    }

    @Test
    fun `新版本未被忽略或暂缓时提示`() {
        assertTrue(shouldPromptUpdate(218, 299, false, 0))
    }

    @Test
    fun `忽略与暂缓只抑制同版本且跨版本重新提示`() {
        assertFalse(shouldPromptUpdate(218, 299, false, skippedVersionCode = 299))
        assertFalse(shouldPromptUpdate(218, 299, false, skippedVersionCode = 0, deferredVersionCode = 299))
        assertTrue(shouldPromptUpdate(218, 300, false, skippedVersionCode = 299, deferredVersionCode = 299))
    }

    @Test
    fun `强制更新无视忽略与暂缓`() {
        assertTrue(shouldPromptUpdate(218, 299, true, skippedVersionCode = 299, deferredVersionCode = 299))
        assertTrue(
            shouldPromptUpdate(
                218,
                299,
                force = false,
                skippedVersionCode = 299,
                forceVersionCode = 250,
                deferredVersionCode = 299,
            ),
        )
    }

    @Test
    fun `forceVersionCode 仅在本机版本低于正数阈值时强制`() {
        assertTrue(isForceUpdate(currentVersionCode = 218, force = false, forceVersionCode = 219))
        assertFalse(isForceUpdate(currentVersionCode = 218, force = false, forceVersionCode = 218))
        assertFalse(isForceUpdate(currentVersionCode = 218, force = false, forceVersionCode = 217))
        assertFalse(isForceUpdate(currentVersionCode = 218, force = false, forceVersionCode = 0))
        assertFalse(isForceUpdate(currentVersionCode = 218, force = false, forceVersionCode = -1))
        assertTrue(isForceUpdate(currentVersionCode = 218, force = true, forceVersionCode = 0))
        assertFalse(
            "阈值未达到时不覆盖忽略与暂缓",
            shouldPromptUpdate(
                218,
                299,
                force = false,
                skippedVersionCode = 299,
                forceVersionCode = 218,
                deferredVersionCode = 299,
            ),
        )
    }

    @Test
    fun `进程内暂缓状态记录最后版本并可重置`() {
        deferUpdatePrompt(299)
        assertEquals(299, deferredUpdateVersion())
        deferUpdatePrompt(300)
        assertEquals(300, deferredUpdateVersion())
        deferUpdatePrompt(0)
        assertEquals(0, deferredUpdateVersion())
    }

    @Test
    fun directLinkKeepsAnExplicitBrowserChoiceEvenWhenPermissionIsDenied() {
        val node = DownloadUrl(url = "https://example.com/app.apk", online = true)
        assertEquals(
            listOf(UpdateOption(0, UpdateLaunch.IN_APP), UpdateOption(0, UpdateLaunch.EXTERNAL)),
            updateOptions(listOf(node), inAppUpdate = true),
        )
        assertEquals(
            listOf(UpdateOption(0, UpdateLaunch.EXTERNAL)),
            updateOptions(listOf(node), inAppUpdate = false),
        )
        assertEquals(UpdateAction.INSTALL_DENIED, nextUpdateAction(true, false, UpdateAction.INSTALL_PERMISSION))
    }

    @Test
    fun explicitBrowserFallbackKeepsItsOwnIndexAndNoDuplicateButtons() {
        val direct = DownloadUrl(url = "https://example.com/asset.apk", online = true)
        val html = DownloadUrl(url = "https://example.com/releases", online = false)
        val nodes = listOf(DownloadUrl(url = "file:///bad"), direct, direct.copy(), html)
        assertEquals(
            listOf(UpdateOption(1, UpdateLaunch.IN_APP), UpdateOption(3, UpdateLaunch.EXTERNAL)),
            updateOptions(nodes, true),
        )
        assertEquals(
            listOf(UpdateOption(0, UpdateLaunch.IN_APP), UpdateOption(1, UpdateLaunch.EXTERNAL)),
            updateOptions(listOf(direct, direct.copy(online = false)), true),
        )
        assertEquals(
            listOf(UpdateOption(0, UpdateLaunch.EXTERNAL)),
            updateOptions(listOf(direct, direct.copy(online = false)), false),
        )
    }

    @Test
    fun browserOnlyAndNonTlsUrlsNeverStartAnInAppDownload() {
        val legacy = DownloadUrl(url = "https://example.com/file.apk", online = false)
        val insecure = DownloadUrl(url = "http://example.com/file.apk", online = true)
        assertEquals(
            listOf(UpdateOption(0, UpdateLaunch.EXTERNAL), UpdateOption(1, UpdateLaunch.EXTERNAL)),
            updateOptions(listOf(legacy, insecure), true),
        )
        assertTrue(updateOptions(listOf(DownloadUrl()), true).isEmpty())
    }

    @Test
    fun malformedDigestCannotSilentlyDisableVerificationOrBlockAnAlternative() {
        val node = DownloadUrl(url = "https://example.com/file.apk", online = true)
        val invalid = listOf("", "0".repeat(63), "f".repeat(65), "g".repeat(64), "a".repeat(64) + " ")
        val bad = invalid.map { node.copy(sha256 = it) }
        assertFalse(hasValidUpdateUrl(bad))
        assertTrue(updateOptions(bad, true).isEmpty())
        assertTrue(hasValidUpdateUrl(listOf(node)))
        val verified = node.copy(sha256 = "aF".repeat(32))
        assertEquals(listOf(verified), validUpdateUrls(bad + verified))
    }

    @Test
    fun oldUpdateConfigAndSignedDigestBothSurviveDialogSerialization() {
        val json = kotlinx.serialization.json.Json
        val legacy = json.decodeFromString<DownloadUrl>("""{"url":"https://example.com/app.apk","online":true}""")
        assertNull(legacy.sha256)
        val node = legacy.copy(sha256 = "01".repeat(32))
        val info = UpdateInfo(latest = Release(versionCode = 5, versionName = "1.1.0", urls = listOf(node)))
        val restored = json.decodeFromString<UpdateInfo>(json.encodeToString(info))
        assertEquals(node, prepareUpdateInfo(4, restored)?.latest?.urls?.single())
        assertFalse(restored.force)
        assertTrue(shouldPromptUpdate(4, 5, restored.force, 0, deferredVersionCode = 0))
        assertFalse(shouldPromptUpdate(5, 5, restored.force, 0))
    }
}
