package com.crow.module_main.ui.view

import com.crow.module_main.model.config.DownloadUrl
import com.crow.module_main.model.config.UpdateLaunch
import com.crow.module_main.model.config.isValidApkDigest
import com.crow.module_main.model.config.resolveUpdateLaunch

internal data class UpdateTarget(
    val url: String,
    val version: Long,
    val sha256: String?,
) {
    fun canStart(
        installedVersion: Long,
        enabled: Boolean,
    ): Boolean =
        version > installedVersion &&
            version in 1L..Int.MAX_VALUE.toLong() &&
            isValidApkDigest(sha256) &&
            resolveUpdateLaunch(online = true, inAppUpdate = enabled, url = url) == UpdateLaunch.IN_APP

    fun matches(
        code: Int,
        node: DownloadUrl,
    ): Boolean = version == code.toLong() && url == node.url && sha256.equals(node.sha256, ignoreCase = true)
}

internal enum class UpdateStage { DOWNLOADING, FAILED, INVALID_PACKAGE, READY }

internal data class UpdateTransferEstimate(
    val speedBytesPerSecond: Double,
    val remainingSeconds: Long,
)

internal fun UpdateTarget.downloadingStatus(
    bytes: Long,
    total: Long,
    sampler: UpdateTransferSampler,
): UpdateStatus {
    val estimate =
        if (sampler.hasSpeed && (total <= 0L || bytes < total)) {
            UpdateTransferEstimate(sampler.speedBytesPerSecond, sampler.remainingSeconds)
        } else {
            null
        }
    return UpdateStatus(this, UpdateStage.DOWNLOADING, bytes, total, estimate)
}

internal data class UpdateStatus(
    val target: UpdateTarget,
    val stage: UpdateStage,
    val bytes: Long = 0,
    val total: Long = -1,
    val estimate: UpdateTransferEstimate? = null,
) {
    val percent: Int?
        get() = if (total > 0) (100.0 * bytes / total).toInt().coerceIn(0, 100) else null
}
