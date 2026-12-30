package com.crow.module_main.ui.compose.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.crow.mangax.ui.compose.theme.textOn
import com.crow.module_main.R
import com.crow.module_main.backup.BackupSnapshot

/**
 * 恢复弹窗的可滚动详细预览。
 *
 * 仅读取快照中的版本、计数、展示用名称与遗漏标记，不读取账户、路径或原始资源数据。
 */
@Composable
fun BackupRestorePreview(
    snapshot: BackupSnapshot,
    restorePrefs: Boolean,
    restoreHistory: Boolean,
    exportTime: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val model = buildBackupRestorePreviewModel(snapshot, restorePrefs, restoreHistory)
    // 滚动容器放在本文件内，调用片段无需额外导入 verticalScroll/rememberScrollState。
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BackupRestorePreviewDetails(model = model, exportTime = exportTime)
        content()
        BackupRestorePreviewScope(model = model)
    }
}

@Composable
private fun BackupRestorePreviewDetails(
    model: BackupRestorePreviewModel,
    exportTime: String,
) {
    val accentText = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerHigh)
    val unnamedBook = stringResource(R.string.backup_preview_unnamed_book)
    val unnamedChapter = stringResource(R.string.backup_preview_unnamed_chapter)
    val unnamedFont = stringResource(R.string.backup_preview_unnamed_font)
    val backgroundOmitted =
        stringResource(
            if (model.omittedBackground) {
                R.string.backup_preview_omitted_yes
            } else {
                R.string.backup_preview_omitted_no
            },
        )
    // 弹窗内容统一为三级：分组标题用 primary、主要信息用 bodyLarge/onSurface、次要说明用 bodySmall/onSurfaceVariant。
    Text(
        text = stringResource(R.string.backup_preview_version, model.version),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.backup_preview_exported_at, exportTime),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = stringResource(R.string.backup_preview_section_counts),
        style = MaterialTheme.typography.bodyLarge,
        color = accentText,
    )
    Text(
        text = stringResource(R.string.backup_preview_chapters_count, model.chapterCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.backup_preview_comics_count, model.comicPageCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.backup_preview_novels_count, model.novelPositionCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.backup_preview_downloads_count, model.downloadedBookCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = stringResource(R.string.backup_preview_fonts_count, model.fontCount),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text =
            stringResource(
                if (model.backgroundPresent) {
                    R.string.backup_preview_background_present
                } else {
                    R.string.backup_preview_background_absent
                },
            ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val hasOmissions = model.omittedFontCount > 0 || model.omittedBackground
    Text(
        text =
            stringResource(
                R.string.backup_preview_omissions,
                model.omittedFontCount,
                backgroundOmitted,
            ),
        style = MaterialTheme.typography.bodySmall,
        color =
            if (hasOmissions) {
                MaterialTheme.colorScheme.error
            } else {
                accentText
            },
    )
    if (model.chapterSamples.isNotEmpty() || model.downloadedBookSamples.isNotEmpty()) {
        Text(
            text = stringResource(R.string.backup_preview_section_samples),
            style = MaterialTheme.typography.bodyLarge,
            color = accentText,
        )
        model.chapterSamples.forEach { sample ->
            Text(
                text =
                    stringResource(
                        R.string.backup_preview_chapter_sample,
                        previewDisplayName(sample.bookName, unnamedBook),
                        previewDisplayName(sample.chapterName, unnamedChapter),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        model.downloadedBookSamples.forEach { name ->
            Text(
                text =
                    stringResource(
                        R.string.backup_preview_book_sample,
                        previewDisplayName(name, unnamedBook),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (model.fontSamples.isNotEmpty()) {
        Text(
            text = stringResource(R.string.backup_preview_section_fonts),
            style = MaterialTheme.typography.bodyLarge,
            color = accentText,
        )
        model.fontSamples.forEach { name ->
            Text(
                text =
                    stringResource(
                        R.string.backup_preview_font_sample,
                        previewDisplayName(name, unnamedFont),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupRestorePreviewScope(model: BackupRestorePreviewModel) {
    val accentText = MaterialTheme.colorScheme.primary.textOn(MaterialTheme.colorScheme.surfaceContainerHigh)
    Text(
        text = stringResource(R.string.backup_preview_scope_title),
        style = MaterialTheme.typography.bodyLarge,
        color = accentText,
    )
    Text(
        text =
            stringResource(
                if (model.restorePrefs) {
                    R.string.backup_preview_scope_prefs_on
                } else {
                    R.string.backup_preview_scope_prefs_off
                },
            ),
        style = MaterialTheme.typography.bodySmall,
        color =
            if (model.restorePrefs) {
                accentText
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    )
    Text(
        text =
            stringResource(
                if (model.restoreHistory) {
                    R.string.backup_preview_scope_history_on
                } else {
                    R.string.backup_preview_scope_history_off
                },
            ),
        style = MaterialTheme.typography.bodySmall,
        color =
            if (model.restoreHistory) {
                accentText
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    )
    Text(
        text = stringResource(R.string.backup_preview_downloads_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal data class BackupRestoreChapterSample(
    val bookName: String?,
    val chapterName: String?,
)

internal data class BackupRestorePreviewModel(
    val version: Int,
    val chapterCount: Int,
    val comicPageCount: Int,
    val novelPositionCount: Int,
    val downloadedBookCount: Int,
    val fontCount: Int,
    val backgroundPresent: Boolean,
    val omittedFontCount: Int,
    val omittedBackground: Boolean,
    val chapterSamples: List<BackupRestoreChapterSample>,
    val downloadedBookSamples: List<String?>,
    val fontSamples: List<String?>,
    val restorePrefs: Boolean,
    val restoreHistory: Boolean,
)

internal fun buildBackupRestorePreviewModel(
    snapshot: BackupSnapshot,
    restorePrefs: Boolean,
    restoreHistory: Boolean,
): BackupRestorePreviewModel =
    BackupRestorePreviewModel(
        version = snapshot.version,
        chapterCount = snapshot.chapters.size,
        comicPageCount = snapshot.comicPages.size,
        novelPositionCount = snapshot.novelPositions.size,
        downloadedBookCount = snapshot.downloadedBooks.size,
        fontCount = snapshot.importedFonts.size,
        backgroundPresent = snapshot.novelBackground != null,
        omittedFontCount = snapshot.omittedFonts,
        omittedBackground = snapshot.omittedBackground,
        // 只取前 3 项做展示，避免遍历或复制大列表；不读取账户、路径与原始资源字段。
        chapterSamples =
            snapshot.chapters.take(3).map { chapter ->
                BackupRestoreChapterSample(
                    bookName = previewOptionalText(chapter.bookName),
                    chapterName = previewOptionalText(chapter.chapterName),
                )
            },
        downloadedBookSamples =
            snapshot.downloadedBooks.take(3).map { book -> previewOptionalText(book.name) },
        fontSamples =
            snapshot.importedFonts.take(3).map { font -> previewOptionalText(font.name) },
        restorePrefs = restorePrefs,
        restoreHistory = restoreHistory,
    )

internal fun previewDisplayName(
    raw: String?,
    fallback: String,
): String = previewOptionalText(raw) ?: fallback

private fun previewOptionalText(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }
