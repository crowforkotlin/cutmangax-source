package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import com.crow.base.application.app
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.compose.successFeedback
import com.crow.mangax.tools.ImageCacheCleanup
import com.crow.mangax.tools.download.formatDownloadBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR
import com.crow.module_main.R as MainR

/**
 * 缓存与存储。
 *
 * 本机的阅读进度（章节 + 页码）只是缓存：清掉之后服务端历史还在，
 * 下次阅读会重新记录。所以确认弹窗里明确写清"服务端不受影响"，
 * 不然用户会以为这会删掉账号里的浏览历史。
 *
 * 漫画与小说拆成两个独立操作：两者的记录分布不同（漫画有页级表，小说只有章表），
 * 合成一个按钮时想只清小说也会把漫画进度一起清掉。
 * 图片缓存另起一组：清掉只影响封面与插图的本地副本，下次查看会重新下载，与阅读进度无关。
 * 页面上不再显示条数：条数要在组合阶段同步读库，既卡主线程，又要为"清完刷新"
 * 多维护一层状态；用户真正需要的是"能分别清掉哪一边"。
 *
 * [isClearing] 为 true 时两个进度入口都置灰，避免连点重复删除。
 */
@Composable
fun StorageSettingsScreen(
    isClearing: Boolean,
    onBack: () -> Unit,
    onClearComic: () -> Unit,
    onClearNovel: () -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
) {
    var confirming by remember { mutableStateOf<ClearTarget?>(null) }
    var imageCacheBytes by remember { mutableStateOf<Long?>(null) }
    var clearingImage by remember { mutableStateOf(false) }
    var thresholdMb by remember { mutableStateOf(ImageCacheCleanup.thresholdMb()) }
    var periodDays by remember { mutableStateOf(ImageCacheCleanup.periodDays()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        imageCacheBytes = readImageCacheBytes()
    }

    fun clearImageCache() {
        if (clearingImage) return
        clearingImage = true
        scope.launch {
            try {
                val cleared = clearImageCacheFiles()
                imageCacheBytes = readImageCacheBytes()
                if (cleared) {
                    successFeedback(app.getString(UiR.string.base_ui_image_cache_cleared))
                } else {
                    toast(app.getString(MainR.string.image_cache_cleanup_manual_failed))
                }
            } finally {
                clearingImage = false
            }
        }
    }

    val thresholdOptions =
        ImageCacheCleanup.THRESHOLD_MB_OPTIONS.map { value ->
            cleanupOptionLabel(value, MainR.string.image_cache_cleanup_mb)
        }
    val periodOptions =
        ImageCacheCleanup.PERIOD_DAYS_OPTIONS.map { value ->
            cleanupOptionLabel(value, MainR.string.image_cache_cleanup_days)
        }
    val thresholdIndex =
        ImageCacheCleanup.THRESHOLD_MB_OPTIONS.indexOf(thresholdMb).coerceAtLeast(0)
    val periodIndex =
        ImageCacheCleanup.PERIOD_DAYS_OPTIONS.indexOf(periodDays).coerceAtLeast(0)

    SettingPageScaffold(title = uiString(SettingsTab.STORAGE.titleRes), onBack = onBack, embedded = embedded) {
        SettingSectionTitle(uiString(UiR.string.base_ui_cache))
        SettingRow(
            title = uiString(ClearTarget.COMIC.mTitle),
            description = uiString(UiR.string.base_ui_clear_comic_hint),
            value = if (isClearing) uiString(UiR.string.base_ui_clearing) else null,
            showArrow = false,
            onClick = { if (!isClearing) confirming = ClearTarget.COMIC },
        )
        SettingRow(
            title = uiString(ClearTarget.NOVEL.mTitle),
            description = uiString(UiR.string.base_ui_clear_novel_hint),
            value = if (isClearing) uiString(UiR.string.base_ui_clearing) else null,
            showArrow = false,
            onClick = { if (!isClearing) confirming = ClearTarget.NOVEL },
        )

        SettingSectionTitle(uiString(UiR.string.base_ui_image_cache))
        SettingRow(
            title = uiString(ClearTarget.IMAGE.mTitle),
            description = uiString(UiR.string.base_ui_image_cache_hint),
            value =
                if (clearingImage) {
                    uiString(UiR.string.base_ui_clearing)
                } else {
                    imageCacheBytes?.let { formatDownloadBytes(it) }
                },
            showArrow = false,
            onClick = { if (!clearingImage) confirming = ClearTarget.IMAGE },
        )
        // 两项纵向显示当前值，窄屏和大字号下不挤压标题。
        SettingSelectRow(
            title = uiString(MainR.string.image_cache_cleanup_threshold_title),
            value = thresholdOptions[thresholdIndex],
            options = thresholdOptions,
            stackedValue = true,
            onSelect = { index ->
                val selected =
                    ImageCacheCleanup.THRESHOLD_MB_OPTIONS.getOrElse(index) { ImageCacheCleanup.OFF }
                ImageCacheCleanup.setThresholdMb(selected)
                thresholdMb = selected
            },
        )
        SettingSelectRow(
            title = uiString(MainR.string.image_cache_cleanup_period_title),
            value = periodOptions[periodIndex],
            options = periodOptions,
            stackedValue = true,
            onSelect = { index ->
                val selected =
                    ImageCacheCleanup.PERIOD_DAYS_OPTIONS.getOrElse(index) { ImageCacheCleanup.OFF }
                ImageCacheCleanup.setPeriodDays(selected)
                periodDays = selected
            },
        )
        Text(
            text = uiString(MainR.string.image_cache_cleanup_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 5.dp),
        )
    }

    // 只渲染一个确认弹窗，文案跟着待确认的目标走，不会出现"点小说弹出漫画文案"
    val target = confirming
    if (target != null) {
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(text = uiString(target.mTitle)) },
            text = {
                Text(
                    text = uiString(target.mMessage),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = null
                        when (target) {
                            ClearTarget.COMIC -> onClearComic()
                            ClearTarget.NOVEL -> onClearNovel()
                            ClearTarget.IMAGE -> clearImageCache()
                        }
                    },
                ) {
                    Text(
                        text =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_clear),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = null }) {
                    Text(
                        text =
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_cancel),
                    )
                }
            },
        )
    }
}

/**
 * 三个清除目标。
 *
 * 用枚举而不是多个 boolean：确认弹窗只有一个实例，目标与标题/正文绑在一起走，
 * 不会出现两个弹窗同时为真的状态。
 */
private enum class ClearTarget(
    @androidx.annotation.StringRes val mTitle: Int,
    @androidx.annotation.StringRes val mMessage: Int,
) {
    COMIC(
        mTitle = UiR.string.base_ui_clear_comic,
        mMessage = UiR.string.base_ui_clear_comic_ask,
    ),
    NOVEL(
        mTitle = UiR.string.base_ui_clear_novel,
        mMessage = UiR.string.base_ui_clear_novel_ask,
    ),
    IMAGE(
        mTitle = UiR.string.base_ui_clear_image_cache,
        mMessage = UiR.string.base_ui_image_cache_ask,
    ),
}

/** 选项文案由选项值与共用格式生成，关闭项复用同一文案。 */
@Composable
private fun cleanupOptionLabel(
    value: Int,
    @androidx.annotation.StringRes formatRes: Int,
): String =
    if (value == ImageCacheCleanup.OFF) {
        uiString(MainR.string.image_cache_cleanup_off)
    } else {
        uiString(formatRes, value)
    }

/** 磁盘缓存占用；内存缓存不参与展示，它是可被系统回收的临时数据。 */
private suspend fun readImageCacheBytes(): Long =
    withContext(Dispatchers.IO) {
        runCatching { app.imageLoader.diskCache?.size ?: 0L }.getOrDefault(0L)
    }

private suspend fun clearImageCacheFiles(): Boolean =
    withContext(Dispatchers.IO) {
        ImageCacheCleanup.clearManually(app)
    }
