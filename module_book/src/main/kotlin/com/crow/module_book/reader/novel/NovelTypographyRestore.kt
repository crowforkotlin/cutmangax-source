package com.crow.module_book.reader.novel

/** 一项排版恢复项：标签、当前值、默认值、变化标记与恢复动作同置，供单项与批量共用。 */
internal data class NovelTypographyRestoreItem(
    val label: String,
    val currentValue: String,
    val defaultValue: String,
    val changed: Boolean,
    val restore: () -> Unit,
)

/** 变化标记比较真实值而非展示文案，字体可传入名称但按 id 判断。 */
internal fun <T> novelTypographyRestoreItem(
    label: String,
    current: T,
    default: T,
    onRestore: (T) -> Unit,
    currentText: String = current.toString(),
    defaultText: String = default.toString(),
): NovelTypographyRestoreItem =
    NovelTypographyRestoreItem(
        label = label,
        currentValue = currentText,
        defaultValue = defaultText,
        changed = current != default,
        restore = { onRestore(default) },
    )

/** 单项与全部共用此判断：默认项不触发，批量在同一事件内只回调变化项。 */
internal fun restoreNovelTypographyItem(item: NovelTypographyRestoreItem): Boolean {
    if (!item.changed) return false
    item.restore()
    return true
}

internal fun restoreNovelTypographyItems(items: List<NovelTypographyRestoreItem>): Int {
    var restored = 0
    for (item in items) {
        if (restoreNovelTypographyItem(item)) restored++
    }
    return restored
}
