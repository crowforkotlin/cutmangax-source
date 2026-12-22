package com.crow.module_main.ui.compose.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 缓存与存储。
 *
 * 本机的阅读进度（章节 + 页码）只是缓存：清掉之后服务端历史还在，
 * 下次阅读会重新记录。所以确认弹窗里明确写清"服务端不受影响"，
 * 不然用户会以为这会删掉账号里的浏览历史。
 *
 * 漫画与小说拆成两个独立操作：两者的记录分布不同（漫画有页级表，小说只有章表），
 * 合成一个按钮时想只清小说也会把漫画进度一起清掉。
 * 页面上不再显示条数：条数要在组合阶段同步读库，既卡主线程，又要为"清完刷新"
 * 多维护一层状态；用户真正需要的是"能分别清掉哪一边"。
 *
 * [isClearing] 为 true 时两个入口都置灰，避免连点重复删除。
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

    SettingPageScaffold(title = "缓存与存储", onBack = onBack, embedded = embedded) {
        SettingSectionTitle("本地阅读缓存")
        SettingRow(
            title = ClearTarget.COMIC.mTitle,
            description = "清空本机记录的漫画页级与章节进度；服务端阅读历史不受影响",
            value = if (isClearing) "清除中…" else null,
            showArrow = false,
            onClick = { if (!isClearing) confirming = ClearTarget.COMIC },
        )
        SettingRow(
            title = ClearTarget.NOVEL.mTitle,
            description = "清空本机记录的轻小说章节进度；服务端阅读历史不受影响",
            value = if (isClearing) "清除中…" else null,
            showArrow = false,
            onClick = { if (!isClearing) confirming = ClearTarget.NOVEL },
        )
    }

    // 只渲染一个确认弹窗，文案跟着待确认的目标走，不会出现"点小说弹出漫画文案"
    val target = confirming
    if (target != null) {
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(text = target.mTitle) },
            text = {
                Text(
                    text = target.mMessage,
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
                        }
                    },
                ) {
                    Text(text = androidx.compose.ui.res.stringResource(com.crow.base.R.string.base_action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = null }) {
                    Text(text = androidx.compose.ui.res.stringResource(com.crow.base.R.string.base_action_cancel))
                }
            },
        )
    }
}

/**
 * 两个清除目标。
 *
 * 用枚举而不是两个 boolean：确认弹窗只有一个实例，目标与标题/正文绑在一起走，
 * 不会出现两个弹窗同时为真的状态。
 */
private enum class ClearTarget(val mTitle: String, val mMessage: String) {
    COMIC(
        mTitle = "清除本地漫画缓存",
        mMessage = "将清除本机记录的漫画页级与章节进度，服务端历史不会受影响。",
    ),
    NOVEL(
        mTitle = "清除本地轻小说缓存",
        mMessage = "将清除本机记录的轻小说章节进度，服务端历史不会受影响。",
    ),
}
