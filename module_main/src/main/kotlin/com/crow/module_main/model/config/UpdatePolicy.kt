package com.crow.module_main.model.config

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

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

internal enum class UpdateAction {
    NOTIFICATIONS,
    INSTALL_PERMISSION,
    NOTIFICATIONS_DENIED,
    INSTALL_DENIED,
    DOWNLOAD,
    IN_APP_DISABLED,
}

internal enum class UpdateLaunch { IN_APP, EXTERNAL, INVALID }

/** 仅接受带 host 且不含用户名密码的 http/https 绝对地址，外部浏览器与应用内下载共用。 */
internal fun isValidUpdateUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    return try {
        val uri = URI(url)
        if (!uri.isAbsolute) return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        // 空用户名或 user:pass 都会进入 userInfo/authority，必须拒绝以免混淆真实主机。
        if (uri.rawUserInfo != null || uri.rawAuthority?.contains('@') == true) return false
        val host = uri.host
        if (host.isNullOrBlank()) return false
        val port = uri.port
        if (port != -1 && port !in 1..65535) return false
        true
    } catch (_: URISyntaxException) {
        false
    }
}

/**
 * 统一决定节点点击后的去向：只有在线节点且应用内更新开启才下载，
 * 其余合法节点一律交给浏览器，地址不合法时拒绝启动。
 */
internal fun resolveUpdateLaunch(
    online: Boolean,
    inAppUpdate: Boolean,
    url: String?,
): UpdateLaunch =
    when {
        !isValidUpdateUrl(url) -> UpdateLaunch.INVALID
        online && inAppUpdate -> UpdateLaunch.IN_APP
        else -> UpdateLaunch.EXTERNAL
    }

/** 设置页的返回码无法说明是否授权。只按当前权限继续，拒绝后等待用户再次主动点击。 */
internal fun nextUpdateAction(
    notifications: Boolean,
    canInstall: Boolean,
    returnedFrom: UpdateAction? = null,
    inAppUpdate: Boolean = true,
): UpdateAction =
    when {
        // 原应用内流程进行中开关被关闭时直接中止，不能借权限回调继续下载或转外部。
        !inAppUpdate -> UpdateAction.IN_APP_DISABLED
        !notifications && returnedFrom != null -> UpdateAction.NOTIFICATIONS_DENIED
        !notifications -> UpdateAction.NOTIFICATIONS
        !canInstall && returnedFrom == UpdateAction.INSTALL_PERMISSION -> UpdateAction.INSTALL_DENIED
        !canInstall -> UpdateAction.INSTALL_PERMISSION
        else -> UpdateAction.DOWNLOAD
    }
