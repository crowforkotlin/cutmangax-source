package com.crow.module_main.ui.compose.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.crow.module_main.R
import com.crow.module_main.backup.RestorePointException
import com.crow.module_main.backup.RestorePointStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 设置页的恢复前安全副本入口。
 *
 * 进入页面只在 IO 线程读取固定副本的文件时间，不解码整份备份；
 * 不存在或不可用时隐藏箭头与点击，布局与配色复用同包 SettingRow。
 */
@Composable
fun RestorePointRow(
    refreshToken: Int = 0,
    enabled: Boolean = true,
    onClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val baseDescription = stringResource(R.string.restore_point_description)
    var savedAtMillis by remember { mutableStateOf<Long?>(null) }
    // 仅在副本刷新标记变化时重新读取，避免忙碌状态切换触发高频 IO 与重组。
    LaunchedEffect(appContext, refreshToken) {
        savedAtMillis =
            try {
                withContext(Dispatchers.IO) {
                    RestorePointStore(appContext).lastModifiedMillis()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
    }
    val exists = savedAtMillis != null
    val savedTime =
        remember(savedAtMillis) {
            savedAtMillis?.let {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(it))
            }
        }
    val description =
        if (exists && savedTime != null) {
            stringResource(R.string.restore_point_saved_description, savedTime)
        } else {
            baseDescription
        }
    val clickable = enabled && exists
    SettingRow(
        title = stringResource(R.string.restore_point_title),
        description = description,
        showArrow = clickable,
        onClick = if (clickable) onClick else null,
    )
}

/** 把恢复前安全副本异常原因映射到安全的本地化文案，不向界面暴露底层异常文本。 */
internal fun restorePointErrorResource(error: Throwable): Int =
    when ((error as? RestorePointException)?.reason) {
        RestorePointException.Reason.OMITTED_ASSETS -> R.string.restore_point_failed_omitted
        RestorePointException.Reason.TOO_LARGE -> R.string.restore_point_failed_too_large
        RestorePointException.Reason.INVALID -> R.string.restore_point_failed_invalid
        else -> R.string.restore_point_failed
    }
