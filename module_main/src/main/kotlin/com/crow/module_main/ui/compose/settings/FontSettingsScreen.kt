package com.crow.module_main.ui.compose.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crow.mangax.font.MangaXFont
import com.crow.mangax.font.MangaXFontImports
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.font.MangaXFontRepository
import com.crow.mangax.font.MangaXFontStore
import com.crow.mangax.ui.compose.SettingDivider
import com.crow.mangax.ui.compose.theme.textOn
import kotlinx.coroutines.launch
import com.crow.base.R as UiR

/**
 * 预览句子。
 *
 * 挑的是常用字 + 数字 + 拉丁：圆体的转折、楷体的起收笔、等宽的方框字形，
 * 差别在这三种字形上最容易一眼看出来；只放几个汉字的话换字体像没换。
 */
private const val FONT_PREVIEW_TEXT = "永和九年，岁在癸丑。ABC 0123"

/**
 * 字体（Compose 版）。
 *
 * 字体文件不进 APK，用户在这里按需下载：清单见 [com.crow.mangax.font.MangaXFontCatalog]，
 * 下载地址来自清单里每个文件的 path：完整 URL 直连，裸路径才拼镜像前缀。下载进度、已下载集合、错误信息都在 [MangaXFontRepository.state]
 * 这一条流里，页面只订阅不自己维护副本。内置清单之外，用户还可以从本机导入字体文件
 * （[MangaXFontRepository.importFont]）：导入项与内置项在列表里长得一样，只是没有下载入口。
 *
 * 选中一款字体只改偏好与 Provider 缓存：Compose 页面靠 MangaXTheme 订阅同一条流自动重组，
 * XML 页面里已经创建好的 TextView 不会重新构造，所以选完要由宿主重建一次 Activity
 * （[onFontSelected]），这跟主题色改动走的是同一条路。
 */
@Composable
fun FontSettingsScreen(
    onBack: () -> Unit,
    /** 选中生效后由宿主重建 Activity，让 XML 页面里已建好的控件也换字 */
    onFontSelected: () -> Unit,
    /** 短提示（下载失败、无可删文件） */
    onNotify: (String) -> Unit,
    /** 宽屏双栏时内嵌到右栏：不画自己的顶栏，见 [SettingPageScaffold] */
    embedded: Boolean = false,
) {
    val title = LocalContext.current.getString(UiR.string.base_ui_font)
    SettingPageScaffold(title = title, onBack = onBack, embedded = embedded) {
        SettingSectionTitle(title)
        FontSettingsSection(onFontSelected = onFontSelected, onNotify = onNotify)
    }
}

/**
 * 字体设置的可复用段落：不含顶栏，「字体」这一行小标题。
 *
 * 界面设置页把它排在原有设置项后面，独立入口页也直接用同一份内容，
 * 两处行为因此只有一个实现。
 *
 * 支持导入的字体格式：ttf / otf / ttc
 */
@Composable
fun FontSettingsSection(
    onFontSelected: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fontState by MangaXFontRepository.state.collectAsStateWithLifecycle()

    // 进页面重扫一遍磁盘：可能在别处删过字体，也可能上次下载没走完就退出了。
    // 同时拉一次远程清单：这是「新增字体不装新版」的入口，失败静默沿用缓存。
    LaunchedEffect(Unit) {
        MangaXFontRepository.refresh(context)
        MangaXFontRepository.syncManifest(context)
    }

    var pendingDelete by remember { mutableStateOf<MangaXFont?>(null) }

    // 文件选择器各 ROM 报的 mime 五花八门（ttf 常常是 application/octet-stream 甚至 null），
    // 按具体 mime 过滤会把字体文件灰掉选不中，所以放开选，由导入时的校验拒掉非字体文件。
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                scope.launch {
                    MangaXFontRepository
                        .importFont(context, uri)
                        .onSuccess { onNotify(context.getString(UiR.string.base_ui_font_added, it.name)) }
                        .onFailure {
                            onNotify(
                                context.getString(
                                    UiR.string.base_ui_import_error,
                                    it.message ?: context.getString(UiR.string.base_ui_unknown),
                                ),
                            )
                        }
                }
            }
        }

    fontState.catalog.forEachIndexed { index, font ->
        if (index > 0) SettingDivider()
        FontRow(
            font = font,
            selected = font.id == fontState.selectedId,
            ready = fontState.readyIds.contains(font.id),
            progress = fontState.progress[font.id],
            error = fontState.errors[font.id],
            onSelect = {
                MangaXFontRepository.select(context, font.id)
                onFontSelected()
            },
            onDownload = {
                scope.launch {
                    MangaXFontRepository
                        .download(context, font)
                        .onFailure {
                            onNotify(
                                context.getString(
                                    UiR.string.base_ui_download_error,
                                    it.message ?: context.getString(UiR.string.base_ui_unknown),
                                ),
                            )
                        }
                }
            },
            onCancel = { MangaXFontRepository.cancel(font.id) },
            onDelete = { pendingDelete = font },
        )
    }

    SettingSectionTitle(context.getString(UiR.string.base_ui_font_import))
    // 支持导入的格式：ttf / otf / ttc（按文件头判定 sfnt 容器，不认扩展名）
    TextButton(
        onClick = { importLauncher.launch(arrayOf("*/*")) },
        modifier = Modifier.padding(start = 8.dp),
    ) { Text(context.getString(UiR.string.base_ui_font_select)) }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(context.getString(UiR.string.base_ui_font_delete)) },
            text = {
                Text(
                    context.getString(
                        if (MangaXFontImports.isImported(
                                target.id,
                            )
                        ) {
                            UiR.string.base_ui_delete_imported
                        } else {
                            UiR.string.base_ui_delete_downloaded
                        },
                        target.name,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    if (MangaXFontRepository.remove(context, target)) {
                        onFontSelected()
                    } else {
                        onNotify(context.getString(UiR.string.base_ui_font_missing))
                    }
                }) {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_delete),
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                ) {
                    Text(
                        androidx.compose.ui.res
                            .stringResource(com.crow.base.R.string.base_action_cancel),
                    )
                }
            },
        )
    }
}

/**
 * 一款字体。
 *
 * 整行可点（等于选中），右侧按状态给"下载 / 取消 / 删除"：
 * 没下载过才有下载按钮，下载中换成取消，下好了才有删除。
 */
@Composable
private fun FontRow(
    font: MangaXFont,
    selected: Boolean,
    ready: Boolean,
    progress: Float?,
    error: String?,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    // 导入项与内置项在列表里只有两处差别：没有下载入口，「下载」
    val imported = MangaXFontImports.isImported(font.id)
    // 没下齐就不能选：选一个文件不存在的字体，主题层会加载失败，表现成"点了没反应"
    val usable = font.isSystem || ready
    // 预览用这款字体自己的 FontFamily，而不是全局那款，否则整个列表看起来是同一款字体
    // 没有字体文件的（跟随系统、还没下载的）显式给 FontFamily.Default：
    // 主题层现在会把选中的字体族塞进 LocalTextStyle，传 null 等于回退到全局，那一行就会画成
    // 当前选中的那款字体，看着像系统字体也被换掉了。
    val preview: FontFamily? =
        remember(font.id, ready) {
            if (ready) MangaXFontProvider.fontFamilyOf(context, font) else null
        }
    val size =
        remember(font.id, ready) {
            if (font.isSystem) 0L else MangaXFontStore.usedBytes(context, font.id)
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = usable, onClick = onSelect)
                .padding(start = 8.dp, end = 20.dp, top = SettingsCompactPadding, bottom = SettingsCompactPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect, enabled = usable)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = font.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = context.getString(UiR.string.base_ui_in_use),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerLowest),
                        )
                    }
                }
                val sub =
                    listOfNotNull(
                        font.author.takeIf { it.isNotBlank() },
                        font.desc.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                progress != null ->
                    TextButton(onClick = onCancel) {
                        Text(
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_cancel),
                        )
                    }
                // 跟随系统没有文件可删，这一格留空，「没有找到可删除的字体文件」
                font.isSystem -> Unit
                // 导入项没有下载地址，文件要是丢了只能删掉记录重导一次
                imported ->
                    TextButton(
                        onClick = onDelete,
                    ) {
                        Text(
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_delete),
                        )
                    }
                !usable -> TextButton(onClick = onDownload) { Text(context.getString(UiR.string.base_ui_download)) }
                else ->
                    TextButton(
                        onClick = onDelete,
                    ) {
                        Text(
                            androidx.compose.ui.res
                                .stringResource(com.crow.base.R.string.base_action_delete),
                        )
                    }
            }
        }

        Text(
            text = FONT_PREVIEW_TEXT,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = preview ?: FontFamily.Default,
            color =
                if (usable) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 48.dp, top = 2.dp),
        )

        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier =
                    Modifier
                        .padding(start = 48.dp, top = 8.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
            )
            Text(
                text = context.getString(UiR.string.base_ui_font_progress, (progress * 100).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp, top = 4.dp),
            )
        } else if (error != null) {
            Text(
                text = context.getString(UiR.string.base_ui_download_error, error),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 48.dp, top = 4.dp),
            )
        } else if (size > 0L) {
            Text(
                // 「下载」这一步，写"本机文件"才不会让人以为还得再下什么
                text =
                    context.getString(
                        if (imported) UiR.string.base_ui_local_file else UiR.string.base_ui_downloaded,
                        formatFontSize(size),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 48.dp, top = 4.dp),
            )
        }
    }
}

/** 字节数按 MB / KB 二选一显示；字体普遍十几 MB，不需要更细的分档。 */
private fun formatFontSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes.toFloat() / 1024f / 1024f
    return if (mb >= 1f) String.format("%.1f MB", mb) else (bytes / 1024L).toString() + " KB"
}
