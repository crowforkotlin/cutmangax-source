package com.crow.module_main.model.config

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * 决定是否要把更新弹窗推到用户面前。
 *
 * 规则顺序不能反：
 * 1. 当前版本已不低于远端最新版本 → 没有可提示的内容。
 * 2. 强制更新 → 无条件提示，忽略与进程内暂缓都不能跳过。
 * 3. 非强制且远端版本号等于用户显式忽略的版本或进程内暂缓的版本 → 不再打扰；
 *    远端把版本号调大（发新版）后比较自然失效，重新开始提示。
 *
 * 用版本号而不是布尔开关，避免用户操作一次后永久关闭后续版本的提示。
 *
 * @param currentVersionCode 本机 APK 的 versionCode
 * @param latestVersionCode 远端 `update.json` 的 `latest.version_code`
 * @param force 远端 `update.json` 的 `force`
 * @param skippedVersionCode 用户显式忽略并持久化的版本号，0 表示没忽略
 * @param forceVersionCode 远端要求强制更新的最低版本，非正数表示未启用
 * @param deferredVersionCode 当前进程内暂缓提示的版本号，0 表示没有
 */
fun shouldPromptUpdate(
    currentVersionCode: Long,
    latestVersionCode: Int,
    force: Boolean,
    skippedVersionCode: Int,
    forceVersionCode: Int = 0,
    deferredVersionCode: Int = deferredUpdateVersionCode,
): Boolean {
    if (currentVersionCode >= latestVersionCode) return false
    if (isForceUpdate(currentVersionCode, force, forceVersionCode)) return true
    return latestVersionCode != skippedVersionCode && latestVersionCode != deferredVersionCode
}

/** 只有本机版本低于正的 forceVersionCode 或发布方直接声明 force 时才算强制。 */
fun isForceUpdate(
    currentVersionCode: Long,
    force: Boolean,
    forceVersionCode: Int,
): Boolean = force || (forceVersionCode > 0 && currentVersionCode < forceVersionCode)

/** 进程内暂缓提示的版本号；只存在内存中，进程退出后自然失效。 */
@Volatile
private var deferredUpdateVersionCode: Int = 0

/** 记录当前进程内暂缓提示的版本号，0 可重置暂缓状态。 */
fun deferUpdatePrompt(versionCode: Int) {
    deferredUpdateVersionCode = versionCode
}

/** 读取当前进程内暂缓提示的版本号，供后台轮询过滤同一版本。 */
fun deferredUpdateVersion(): Int = deferredUpdateVersionCode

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

// 缺少摘要时兼容旧配置，错误摘要不能当成缺省值。
private val sha256Pattern = Regex("[a-fA-F0-9]{64}")

internal fun isValidApkDigest(value: String?): Boolean = value == null || sha256Pattern.matches(value)

private fun DownloadUrl.trimmedValidUrl(): String? {
    if (!isValidApkDigest(sha256)) return null
    val trimmed = url.trim()
    return if (isValidUpdateUrl(trimmed)) trimmed else null
}

/** 仅判断是否存在合法节点，命中即短路，不创建列表。 */
fun hasValidUpdateUrl(urls: List<DownloadUrl>): Boolean = urls.any { it.trimmedValidUrl() != null }

/** 按原值去除首尾空白后复用地址校验，仅保留合法节点并保持原有顺序；地址未变时复用原节点。 */
fun validUpdateUrls(urls: List<DownloadUrl>): List<DownloadUrl> =
    urls.mapNotNull { node ->
        val url = node.trimmedValidUrl() ?: return@mapNotNull null
        if (url == node.url) node else node.copy(url = url)
    }

/**
 * 展示前整理远端更新信息：没有合法节点时返回 null，避免创建无法继续的不可关闭弹窗；
 * 有合法节点时保留强制判定，并只携带合法节点。
 */
internal fun prepareUpdateInfo(
    currentVersionCode: Long,
    update: UpdateInfo,
): UpdateInfo? {
    val urls = validUpdateUrls(update.latest.urls)
    if (urls.isEmpty()) return null
    return update.copy(
        force = isForceUpdate(currentVersionCode, update.force, update.forceVersionCode),
        latest = update.latest.copy(urls = urls),
    )
}

/**
 * 统一决定节点点击后的去向：只有启用应用内更新时才从支持直连的 HTTPS 节点下载，
 * 其余合法节点一律交给浏览器，地址不合法时拒绝启动。
 */
internal fun resolveUpdateLaunch(
    online: Boolean,
    inAppUpdate: Boolean,
    url: String?,
): UpdateLaunch =
    when {
        !isValidUpdateUrl(url) -> UpdateLaunch.INVALID
        online && inAppUpdate && url?.startsWith("https://", ignoreCase = true) == true -> UpdateLaunch.IN_APP
        else -> UpdateLaunch.EXTERNAL
    }

internal data class UpdateOption(
    val nodeIndex: Int,
    val launch: UpdateLaunch,
)

// 回调保留原节点下标，选择浏览器只改变本次操作，不改写配置或应用内更新开关。
internal fun updateOptions(
    urls: List<DownloadUrl>,
    inAppUpdate: Boolean,
): List<UpdateOption> {
    val options =
        urls
            .mapIndexedNotNull { index, node ->
                val url = node.trimmedValidUrl() ?: return@mapIndexedNotNull null
                UpdateOption(index, resolveUpdateLaunch(node.online, inAppUpdate, url))
            }.distinctBy { it.launch to urls[it.nodeIndex].url.trim() }
    if (options.isEmpty() || options.any { it.launch == UpdateLaunch.EXTERNAL }) return options
    // 只有直链时也提供浏览器入口，拒绝权限或应用内下载失败后仍有选择。
    return options + UpdateOption(options.first().nodeIndex, UpdateLaunch.EXTERNAL)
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
