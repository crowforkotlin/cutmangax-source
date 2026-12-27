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
