@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.crow.module_book.reader.novel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.crow.base.R as baseR
import com.crow.mangax.font.MangaXFontCatalog
import com.crow.mangax.font.MangaXFontProvider
import com.crow.module_book.R
import com.crow.module_book.model.entity.comic.reader.ReaderSetting
import com.crow.module_book.reader.chrome.ReaderGroupTitle
import com.crow.module_book.reader.chrome.ReaderHint
import com.crow.module_book.reader.chrome.ReaderSectionTitle
import com.crow.module_book.reader.chrome.ReaderSliderRow
import androidx.compose.ui.platform.LocalContext

/**
 * 小说阅读设置。
 *
 * 结构与漫画阅读器的设置页保持一致（分组标题 + 条目标题 + 小字说明 + 两行滑块），
 * 只是把条目换成小说自己的：背景、阅读器主题、字体、字号。
 *
 * 用 [ModalBottomSheet] 而不是新页面：设置页只在阅读器内部开合，关掉时正文列表不重建、
 * 滚动位置不动。所有改动直接写 [ReaderSetting]，Activity 侧的 Compose 状态一改就重排，
 * 不需要重建 Activity，也不需要重新请求正文。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovelSettingsSheet(
    visible: Boolean,
    fontId: String,
    fontSize: Int,
    background: Int,
    readerTheme: Int,
    onDismiss: () -> Unit,
    onFontIdChange: (String) -> Unit,
    onFontSizeChange: (Int) -> Unit,
    onBackgroundChange: (Int) -> Unit,
    onReaderThemeChange: (Int) -> Unit,
) {
    if (!visible) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(
                    start = dimensionResource(baseR.dimen.base_dp15),
                    end = dimensionResource(baseR.dimen.base_dp15),
                    bottom = dimensionResource(baseR.dimen.base_dp15),
                ),
        ) {
            Text(
                text = stringResource(R.string.book_reader_settings),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            )

            // ===== 背景 =====
            ReaderGroupTitle(stringResource(R.string.book_novel_group_background))

            ReaderSectionTitle(stringResource(R.string.book_novel_background))
            ReaderHint(stringResource(R.string.book_novel_background_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp10)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (index in 0 until NovelAppearance.count) {
                    NovelBackgroundSwatch(
                        index = index,
                        selected = background == index,
                        onClick = { onBackgroundChange(index) },
                    )
                }
            }

            ReaderSectionTitle(stringResource(R.string.book_novel_theme))
            ReaderHint(stringResource(R.string.book_novel_theme_hint))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp5)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(baseR.dimen.base_dp2_5)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                novelThemes.forEach { (value, labelRes) ->
                    FilterChip(
                        selected = readerTheme == value,
                        onClick = { onReaderThemeChange(value) },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = FontWeight.Bold,
                            )
                        },
                    )
                }
            }

            // ===== 排版 =====
            ReaderGroupTitle(stringResource(R.string.book_novel_group_typography))

            NovelFontRow(
                fontId = fontId,
                onFontIdChange = onFontIdChange,
            )
            ReaderHint(stringResource(R.string.book_novel_font_hint))

            ReaderSectionTitle(stringResource(R.string.book_novel_font_size))
            ReaderHint(
                stringResource(
                    R.string.book_novel_font_size_hint,
                    fontSize,
                ),
            )
            ReaderSliderRow(
                value = fontSize.toFloat(),
                valueText = "$fontSize",
                range = ReaderSetting.NOVEL_FONT_MIN.toFloat()..ReaderSetting.NOVEL_FONT_MAX.toFloat(),
                onValueChange = { onFontSizeChange(it.toInt()) },
            )
        }
    }
}

/** 背景色块：圆形，选中时套一圈主色边框；「跟随主题」用对角斜纹表示"不是固定色"。 */
@Composable
private fun NovelBackgroundSwatch(
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = NovelAppearance.colorOf(index)
    val isFollowTheme = color == null
    val fill = NovelAppearance.backgroundColor(index)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(dimensionResource(baseR.dimen.base_dp36))
            .background(fill, CircleShape)
            .border(
                width = if (selected) dimensionResource(baseR.dimen.base_dp2_5) else dimensionResource(baseR.dimen.base_dp1),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
    ) {
        when {
            selected -> Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(dimensionResource(baseR.dimen.base_dp18)),
            )
            // 跟随主题：画一个"T"，表示由主题决定，而不是某个固定色
            isFollowTheme -> Text(
                text = "T",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 字体一行：左侧标题、右侧下拉；下拉里是系统字体 + 已安装的自定义字体。 */
@Composable
private fun NovelFontRow(
    fontId: String,
    onFontIdChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 只列「能真的渲染出来」的字体。
    // MangaXFontProvider.fontFamilyOf 在字体文件缺失时返回 null，此时正文会退回主题字体，
    // 用户看到的现象就是"换了字体没反应"——把没装的字体从列表里去掉，并给出说明。
    val installed = remember(fontId) {
        MangaXFontCatalog.all().filter { font ->
            font.isSystem || MangaXFontProvider.fontFamilyOf(context, font) != null
        }
    }
    val current = remember(fontId, installed) { MangaXFontCatalog.findOrSystem(fontId) }
    val currentInstalled = installed.any { it.id == current.id }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = dimensionResource(baseR.dimen.base_dp5)),
    ) {
        Text(
            text = stringResource(R.string.book_novel_font),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(
                    text = if (currentInstalled) {
                        current.name
                    } else {
                        stringResource(R.string.book_novel_font_missing, current.name)
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                installed.forEach { font ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = font.name,
                                // 每行用自己的字体渲染，下拉里才看得出差别
                                fontFamily = remember(font.id) {
                                    MangaXFontProvider.fontFamilyOf(context, font)
                                },
                            )
                        },
                        onClick = {
                            expanded = false
                            onFontIdChange(font.id)
                        },
                        trailingIcon = {
                            if (font.id == current.id) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 阅读器主题可选项：取值与 `ReaderSetting.THEME_*` 一致。 */
private val novelThemes = listOf(
    ReaderSetting.THEME_FOLLOW to R.string.book_reader_theme_follow,
    ReaderSetting.THEME_LIGHT to R.string.book_reader_theme_light,
    ReaderSetting.THEME_DARK to R.string.book_reader_theme_dark,
)
