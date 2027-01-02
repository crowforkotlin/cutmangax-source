package com.crow.module_main.ui.view

import android.content.Context
import com.crow.module_main.R

private const val BYTES_PER_KB = 1024.0
private const val BYTES_PER_MB = 1048576.0
private const val MIN_DISPLAY_SPEED_BPS = 0.1

// 低速改用 B/s，避免四舍五入成 0.0 KB/s。
internal fun speedDisplay(speedBytesPerSecond: Double): Pair<Int, Double> {
    val speed = speedBytesPerSecond.coerceAtLeast(MIN_DISPLAY_SPEED_BPS)
    return when {
        speed >= BYTES_PER_MB -> R.string.main_update_speed_mb to speed / BYTES_PER_MB
        speed >= BYTES_PER_KB -> R.string.main_update_speed_kb to speed / BYTES_PER_KB
        else -> R.string.main_update_speed_b to speed
    }
}

internal fun Context.transferText(estimate: UpdateTransferEstimate?): String? {
    if (estimate == null) return null
    val (speedRes, speedValue) = speedDisplay(estimate.speedBytesPerSecond)
    val speed = getString(speedRes, speedValue)
    val remaining = estimate.remainingSeconds
    if (remaining < 0L) return speed
    val eta =
        when {
            remaining < 60L -> getString(R.string.main_update_eta_seconds, remaining)
            remaining < 3600L ->
                getString(R.string.main_update_eta_minutes, remaining / 60L, remaining % 60L)
            else ->
                getString(
                    R.string.main_update_eta_hours,
                    remaining / 3600L,
                    (remaining % 3600L) / 60L,
                )
        }
    return getString(R.string.main_update_transfer, speed, eta)
}
