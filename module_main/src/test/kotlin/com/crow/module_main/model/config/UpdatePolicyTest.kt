package com.crow.module_main.model.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `本机版本已到最新时不提示`() {
        assertFalse(
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 218, force = false, skippedVersionCode = 0),
        )
        assertFalse(
            "高于远端版本也不该提示",
            shouldPromptUpdate(currentVersionCode = 300, latestVersionCode = 218, force = false, skippedVersionCode = 0),
        )
    }

    @Test
    fun `新版本且未跳过时提示`() {
        assertTrue(
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 299, force = false, skippedVersionCode = 0),
        )
    }

    @Test
    fun `跳过该版本后同一版本不再提示`() {
        assertFalse(
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 299, force = false, skippedVersionCode = 299),
        )
    }

    @Test
    fun `跳过旧版本不影响新版本`() {
        assertTrue(
            "用户跳过 299 之后，远端发 300 必须重新提示",
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 300, force = false, skippedVersionCode = 299),
        )
    }

    @Test
    fun `强制更新无视跳过记录`() {
        assertTrue(
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 299, force = true, skippedVersionCode = 299),
        )
    }

    @Test
    fun `强制更新也只在本机确实落后时触发`() {
        assertFalse(
            shouldPromptUpdate(currentVersionCode = 218, latestVersionCode = 218, force = true, skippedVersionCode = 0),
        )
    }
}
