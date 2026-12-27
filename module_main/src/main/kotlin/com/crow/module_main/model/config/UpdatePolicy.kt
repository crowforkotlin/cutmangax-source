package com.crow.module_main.model.config

/**
 * 决定是否要把更新弹窗推到用户面前。
 *
 * 三条规则，顺序不能反：
 * 1. 当前版本已不低于远端最新版本 → 没有可提示的内容。
 * 2. 强制更新 → 无条件提示，`force` 由发布方控制，用户不能跳过。
 * 3. 非强制且远端版本号正好是用户点过"暂不更新"的那个版本 → 不再打扰；
 *    远端把版本号调大（发新版）后比较自然失效，重新开始提示。
 *
 * 为什么用"跳过版本号"而不是布尔开关：布尔开关会让用户点一次"暂不更新"之后
 * 再也收不到任何升级提示，等于把更新通道关掉。
 *
 * @param currentVersionCode 本机 APK 的 versionCode
 * @param latestVersionCode 远端 `update.json` 的 `latest.version_code`
 * @param force 远端 `update.json` 的 `force`
 * @param skippedVersionCode 用户点过暂不更新的版本号，0 表示没跳过
 */
fun shouldPromptUpdate(
    currentVersionCode: Long,
    latestVersionCode: Int,
    force: Boolean,
    skippedVersionCode: Int,
): Boolean {
    if (currentVersionCode >= latestVersionCode) return false
    if (force) return true
    return latestVersionCode != skippedVersionCode
}

internal enum class UpdateAction { NOTIFICATIONS, INSTALL_PERMISSION, NOTIFICATIONS_DENIED, INSTALL_DENIED, DOWNLOAD }

/** 设置页的返回码无法说明是否授权。只按当前权限继续，拒绝后等待用户再次主动点击。 */
internal fun nextUpdateAction(
    notifications: Boolean,
    canInstall: Boolean,
    returnedFrom: UpdateAction? = null,
): UpdateAction =
    when {
        !notifications && returnedFrom != null -> UpdateAction.NOTIFICATIONS_DENIED
        !notifications -> UpdateAction.NOTIFICATIONS
        !canInstall && returnedFrom == UpdateAction.INSTALL_PERMISSION -> UpdateAction.INSTALL_DENIED
        !canInstall -> UpdateAction.INSTALL_PERMISSION
        else -> UpdateAction.DOWNLOAD
    }
