package com.crow.module_book.reader.novel

import android.content.Context
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.crow.module_book.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Date

@Composable
internal fun NovelDeviceInfo(modifier: Modifier = Modifier) {
    val showTime = NovelInfoOptions.enabled(NovelInfoOptions.TIME)
    val showBattery = NovelInfoOptions.enabled(NovelInfoOptions.BATTERY)
    if (!showTime && !showBattery) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var timeText by remember { mutableStateOf<String?>(null) }
    var batteryPercent by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(lifecycleOwner, showTime, showBattery, context) {
        // 由生命周期驱动：进入前台立即采样，退到后台自动取消，无需手动维护状态。
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                // 按需独立采样：仅开电量时不调用时钟格式。
                if (showTime) timeText = DateFormat.getTimeFormat(context).format(Date())
                if (showBattery) batteryPercent = readBatteryPercent(context)
                // 对齐下一分钟；不引入额外任务，避免秒级轮询或常驻广播。
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }

    val shownTime = if (showTime) timeText else null
    val shownBattery = if (showBattery) batteryPercent else null
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.bodySmall
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        shownTime?.let { Text(text = it, style = textStyle, color = color) }
        shownBattery?.let { percent ->
            Icon(
                imageVector = Icons.Filled.BatteryStd,
                contentDescription = stringResource(R.string.book_novel_info_battery),
                modifier = Modifier.size(16.dp),
                tint = color,
            )
            Text(text = "$percent%", style = textStyle, color = color)
        }
    }
}

// 仅接受 0..100；服务缺失、越界或异常时返回空，由界面隐藏电量。
private fun readBatteryPercent(context: Context): Int? =
    try {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val capacity = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        capacity?.takeIf { it in 0..100 }
    } catch (_: Exception) {
        null
    }
