package com.crow.module_bookshelf.ui.compose

/** 更新角标的语义类型；无有效更新数时使用未知类型。 */
internal enum class BookshelfUpdateBadgeKind {
    EXACT,
    ESTIMATED,
    UNKNOWN,
}

/** 将展示文案、语义类型与完整原始数量分开，避免截断展示时丢失真实值。 */
internal data class BookshelfUpdateBadgeContent(
    val label: String,
    val kind: BookshelfUpdateBadgeKind,
    val count: Int?,
)

/** 生成角标：1 到 99 保留精确或估计前缀，超过 99 统一为三字符 99+。 */
internal fun bookshelfUpdateBadgeContent(
    updateCount: Int?,
    isEstimated: Boolean,
): BookshelfUpdateBadgeContent {
    if (updateCount == null || updateCount <= 0) {
        return BookshelfUpdateBadgeContent("NEW", BookshelfUpdateBadgeKind.UNKNOWN, null)
    }
    val kind =
        if (isEstimated) {
            BookshelfUpdateBadgeKind.ESTIMATED
        } else {
            BookshelfUpdateBadgeKind.EXACT
        }
    val label =
        when {
            updateCount > 99 -> "99+"
            isEstimated -> "≈$updateCount"
            else -> "+$updateCount"
        }
    return BookshelfUpdateBadgeContent(label, kind, updateCount)
}

private const val DIGIT_CLASS = "[0-9０-９]"
private const val MAX_DIGIT_COUNT = 32
private const val MIN_UNITLESS_REJECT_DIGIT_COUNT = 6

private val pureNumberPattern = Regex("${DIGIT_CLASS}{1,$MAX_DIGIT_COUNT}")
private val unitNumberPattern =
    Regex("第?(${DIGIT_CLASS}{1,$MAX_DIGIT_COUNT})([话話卷章回])")

// 仅无单位数字需要识别年份，避免把明确单位的编号误判为年份。
private val suspectedYearPattern =
    Regex("(?:[1１][9９]|[2２][0０])${DIGIT_CLASS}{2}")

private data class ParsedBookshelfNumber(
    val value: Int,
    val unit: String,
)

/** 直接按字符累加正整数，避免逐位建表再拼接，并在乘法前检查 Int 溢出。 */
private fun parsePositiveInt(rawDigits: String): Int? {
    var value = 0
    for (digitChar in rawDigits) {
        val digit =
            when (digitChar) {
                in '0'..'9' -> digitChar - '0'
                in '０'..'９' -> digitChar - '０'
                else -> return null
            }
        if (value > (Int.MAX_VALUE - digit) / 10) return null
        value = value * 10 + digit
    }
    return value.takeIf { it > 0 }
}

/** 解析单一单位或纯数字文本；繁简“话”归为同一单位，前缀“第”不影响单位。 */
private fun parseBookshelfNumber(text: String): ParsedBookshelfNumber? {
    val unitMatch = unitNumberPattern.matchEntire(text)
    val digits: String
    val unit: String
    if (unitMatch == null) {
        val pureMatch = pureNumberPattern.matchEntire(text) ?: return null
        digits = pureMatch.value
        unit = ""
    } else {
        digits = unitMatch.groupValues[1]
        val rawUnit = unitMatch.groupValues[2]
        unit = if (rawUnit == "話") "话" else rawUnit
    }
    val significantDigits = digits.trimStart('0', '０')
    // 仅无单位数字规避年份与六位以上疑似日期，明确单位的编号按正整数保留。
    if (unit.isEmpty()) {
        if (significantDigits.length >= MIN_UNITLESS_REJECT_DIGIT_COUNT) return null
        if (suspectedYearPattern.matches(significantDigits)) return null
    }
    val value = parsePositiveInt(digits) ?: return null
    return ParsedBookshelfNumber(value, unit)
}

/** 仅同单位且严格递增时返回差值；相等、倒序、跨单位及异常文本均返回 null。 */
internal fun bookshelfNumberGap(
    latest: String,
    read: String,
): Int? {
    val latestNumber = parseBookshelfNumber(latest) ?: return null
    val readNumber = parseBookshelfNumber(read) ?: return null
    if (latestNumber.unit != readNumber.unit) return null
    if (latestNumber.value <= readNumber.value) return null
    return latestNumber.value - readNumber.value
}
