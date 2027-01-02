package com.crow.module_main.ui.compose.update

import com.crow.module_main.model.config.Release

internal data class ReleaseEntry(
    val key: String,
    val release: Release,
)

// 旧记录可能缺少版本号或沿用同一编号，不能让列表键冲突或共用展开状态。
internal fun releaseEntries(releases: List<Release>): List<ReleaseEntry> {
    val occurrences = mutableMapOf<Int, Int>()
    return releases.map { release ->
        val code = release.versionCode
        val index = occurrences[code] ?: 0
        occurrences[code] = index + 1
        ReleaseEntry("$code/$index", release)
    }
}
