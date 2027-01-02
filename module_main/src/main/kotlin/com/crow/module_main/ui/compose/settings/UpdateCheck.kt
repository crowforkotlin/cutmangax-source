package com.crow.module_main.ui.compose.settings

import com.crow.base.tools.extensions.isLatestVersion
import com.crow.module_main.model.config.UpdateInfo
import com.crow.module_main.model.config.hasValidUpdateUrl

internal enum class UpdateCheck { IDLE, CHECKING, CURRENT, AVAILABLE, NO_CHANNEL, FAILED }

// 手动检查不受自动提醒的暂缓和忽略记录影响，缺失版本号也不能误报为最新。
internal fun updateCheckResult(
    installed: Long,
    response: UpdateInfo?,
): UpdateCheck {
    val latest = response?.latest ?: return UpdateCheck.FAILED
    return when {
        installed <= 0L || latest.versionCode <= 0 -> UpdateCheck.FAILED
        isLatestVersion(installed, latest.versionCode.toLong()) -> UpdateCheck.CURRENT
        !hasValidUpdateUrl(latest.urls) -> UpdateCheck.NO_CHANNEL
        else -> UpdateCheck.AVAILABLE
    }
}
