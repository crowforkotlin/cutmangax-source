@file:Suppress("MemberVisibilityCanBePrivate")

package com.crow.module_book.model.entity.comic.reader

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.reader.novel.NOVEL_AUTO_SCROLL_SPEED_DEFAULT
import com.crow.module_book.reader.novel.NOVEL_AUTO_SCROLL_SPEED_MAX
import com.crow.module_book.reader.novel.NOVEL_AUTO_SCROLL_SPEED_MIN
import com.crow.module_book.reader.novel.NovelAutoScrollSpeed
import com.crow.module_book.reader.novel.NovelTapZones
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories

object ReaderSetting {
    /** 屏幕方向取值，与设置页的下标一致。 */
    const val DEVICE_FOLLOW_SYSTEM = 0
    const val DEVICE_LANDSCAPE = 1
    const val DEVICE_PORTRAIT = 2

    /** 小说字号可选范围与默认值（sp）。 */
    const val NOVEL_FONT_MIN = 12
    const val NOVEL_FONT_MAX = 32
    const val NOVEL_FONT_DEFAULT = 18

    /** 小说行高（百分比，180 = 1.8 倍字号）、段间距（dp）、两侧留白（dp）的取值范围。 */
    const val NOVEL_LINE_HEIGHT_MIN = 100
    const val NOVEL_LINE_HEIGHT_MAX = 300
    const val NOVEL_LINE_HEIGHT_DEFAULT = 180
    const val NOVEL_PARA_SPACING_MIN = 0
    const val NOVEL_PARA_SPACING_MAX = 32
    const val NOVEL_PARA_SPACING_DEFAULT = 10
    const val NOVEL_SIDE_PADDING_MIN = 8
    const val NOVEL_SIDE_PADDING_MAX = 48
    const val NOVEL_SIDE_PADDING_DEFAULT = 18
    const val NOVEL_BG_DIM_MIN = 0
    const val NOVEL_BG_DIM_MAX = 80
    const val NOVEL_BG_DIM_DEFAULT = 40

    /** 定时翻页间隔以整秒保存。 */
    const val NOVEL_TIMED_MIN = 1
    const val NOVEL_TIMED_MAX = 600
    const val NOVEL_TIMED_DEFAULT = 10

    /** 翻页距离：0 表示整屏，其余按行数（1..40）。 */
    const val NOVEL_PAGE_LINES_MIN = 0
    const val NOVEL_PAGE_LINES_MAX = 40
    const val NOVEL_PAGE_LINES_DEFAULT = 0

    /** 信息栏位置：0 左上、1 右上、2 左下、3 右下、4 关闭。 */
    const val INFO_TOP_START = 0
    const val INFO_TOP_END = 1
    const val INFO_BOTTOM_START = 2
    const val INFO_BOTTOM_END = 3
    const val INFO_OFF = 4

    /** 阅读器内部深浅主题：0 跟随应用/系统、1 浅色、2 深色。 默认亮度 100 = 不加遮罩（屏幕自身最亮）。 */
    const val DEFAULT_LIGHT = 100

    const val THEME_FOLLOW = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    /** 手势区域中区宽度的可选范围与默认值。 */
    const val MIN_AREA_RATIO = 20
    const val MAX_AREA_RATIO = 80
    const val DEFAULT_AREA_RATIO = 33

    private const val READER_LIGHT = "B-LIGHT"
    private const val READER_MODE = "B-MODE"
    private const val READER_AREA = "B-AREA"
    private const val READER_AREA_ANIMATION = "B-AREA-ANIMATION"
    private const val READER_PREFETCH_COUNT = "B-FETCH-COUNT"
    private const val READER_SCROLL_MODE = "B-SCROLL-MODE"
    private const val READER_SCROLL_VALUE = "B-SCROLL-VALUE"
    private const val READER_VOLUME_TOP_MODE = "B-VOLUME-TOP-MODE"
    private const val READER_VOLUME_BOTTOM_MODE = "B-VOLUME-BOTTOM-MODE"
    private const val READER_UPDATE_WHEN = "B-UPDATE-WHEN"
    private const val READER_DEVICE_DIRECTION = "B-DEVICE-DIRECTION"
    private const val READER_AREA_RATIO = "B-AREA-RATIO"
    private const val READER_FIRST_PAGE_ALONE = "B-FIRST-PAGE-ALONE"
    private const val READER_THEME = "B-READER-THEME"
    private const val READER_REVERSE_VOLUME_KEY_PAGE = "B-REVERSE-VOLUME-KEY-PAGE"
    private const val READER_VOLUME_KEY_PAGE = "B-VOLUME-KEY-PAGE"
    private const val READER_KEEP_SCREEN_ON = "B-KEEP-SCREEN-ON"
    private const val READER_INFO_POSITION = "B-INFO-POSITION"
    private const val READER_INFO_PAGE = "B-INFO-PAGE"
    private const val READER_INFO_TIME = "B-INFO-TIME"
    private const val READER_INFO_PROGRESS = "B-INFO-PROGRESS"
    private const val READER_INFO_CHAPTER = "B-INFO-CHAPTER"
    private const val NOVEL_FONT_ID = "B-NOVEL-FONT-ID"
    private const val NOVEL_FONT_SIZE = "B-NOVEL-FONT-SIZE"
    private const val NOVEL_BACKGROUND = "B-NOVEL-BACKGROUND"
    private const val NOVEL_THEME = "B-NOVEL-THEME"
    private const val NOVEL_LINE_HEIGHT = "B-NOVEL-LINE-HEIGHT"
    private const val NOVEL_PARAGRAPH_SPACING = "B-NOVEL-PARA-SPACING"
    private const val NOVEL_SIDE_PADDING = "B-NOVEL-SIDE-PADDING"
    private const val NOVEL_FIRST_LINE_INDENT = "B-NOVEL-INDENT"
    private const val NOVEL_AUTO_FORMAT = "B-NOVEL-AUTO-FORMAT"
    private const val NOVEL_JUSTIFY = "B-NOVEL-JUSTIFY"
    private const val NOVEL_BG_URI = "B-NOVEL-BG-URI"
    private const val NOVEL_BG_DIM = "B-NOVEL-BG-DIM"
    private const val NOVEL_TAP_ZONES = "B-NOVEL-TAP-ZONES"
    private const val NOVEL_REVERSE_TAP = "B-NOVEL-REVERSE-TAP"
    private const val NOVEL_TAP_PAGE = "B-NOVEL-TAP-PAGE"
    private const val NOVEL_REVERSE_VOLUME_KEY_PAGE = "B-NOVEL-REVERSE-VOLUME-KEY"
    private const val NOVEL_VOLUME_KEY_PAGE = "B-NOVEL-VOLUME-KEY"
    private const val NOVEL_PAGE_LINES = "B-NOVEL-PAGE-LINES"
    private const val NOVEL_PAGED = "B-NOVEL-PAGED"
    private const val NOVEL_AUTO_SCROLL_MODE = "B-NOVEL-AUTO-SCROLL-MODE"
    private const val NOVEL_AUTO_SCROLL_CUSTOM_SPEED = "B-NOVEL-AUTO-SCROLL-CUSTOM-SPEED"
    private const val NOVEL_TIMED_SECONDS = "B-NOVEL-TIMED-SECONDS"
    private const val NOVEL_DUAL_HALF_PAGE = "B-NOVEL-DUAL-HALF-PAGE"
    private const val NOVEL_DUAL_COLUMN = "B-NOVEL-DUAL-COLUMN"
    private const val NOVEL_BG_CUSTOM = "B-NOVEL-BG-CUSTOM"
    private const val NOVEL_TEXT_COLOR = "B-NOVEL-TEXT-COLOR"
    private const val READER_BREAK_REMINDER = "B-BREAK-REMINDER"
    private const val NOVEL_BREAK_REMINDER = "B-NOVEL-BREAK-REMINDER"

    /** 亮度 0..100。100 表示不加遮罩（屏幕自身最亮）。 */
    var mLight: Int = DEFAULT_LIGHT
        private set

    fun saveLight(value: Int) {
        baseMMKV.putInt(READER_LIGHT, value)
        mLight = value
    }

    var mReaderMode: Int = ComicCategories.READER_MODE_STRIPT
        private set

    fun saveReaderMode(value: Int) {
        baseMMKV.putInt(READER_MODE, value)
        mReaderMode = value
    }

    var mReaderPrefetchCount: Int = 2
        private set

    fun saveReaderPrefetchCount(value: Int) {
        baseMMKV.putInt(READER_PREFETCH_COUNT, value)
        mReaderPrefetchCount = value
    }

    var mReaderArea: Int = 1
        private set

    fun saveReaderArea(value: Int) {
        baseMMKV.putInt(READER_AREA, value)
        mReaderArea = value
    }

    var mReaderAreaAnimation: Boolean = true
        private set

    fun saveReaderAreaAnimation(value: Boolean) {
        baseMMKV.putBoolean(READER_AREA_ANIMATION, value)
        mReaderAreaAnimation = value
    }

    var mReaderScrollMode: Int = 2
        private set

    fun saveReaderScrollMode(value: Int) {
        baseMMKV.putInt(READER_SCROLL_MODE, value)
        mReaderScrollMode = value
    }

    var mReaderScrollValue: Int = 500
        private set

    fun saveReaderScrollValue(value: Int) {
        baseMMKV.putInt(READER_SCROLL_VALUE, value)
        mReaderScrollValue = value
    }

    var mReaderVolumeTopMode: Int = 0
        private set

    fun saveReaderVolumeTopMode(value: Int) {
        baseMMKV.putInt(READER_VOLUME_TOP_MODE, value)
        mReaderVolumeTopMode = value
    }

    var mReaderVolumeBottomMode: Int = 0
        private set

    fun saveReaderVolumeBottomMode(value: Int) {
        baseMMKV.putInt(READER_VOLUME_BOTTOM_MODE, value)
        mReaderVolumeBottomMode = value
    }

    var mReaderUpdateWhen: String = ""
        private set

    fun saveReaderUpdateWhen(value: String) {
        baseMMKV.putString(READER_UPDATE_WHEN, value)
        mReaderUpdateWhen = value
    }

    /**
     * 屏幕方向。
     *
     * 0 = 跟随系统、1 = 横屏、2 = 竖屏。默认跟随系统。
     */
    var mDeviceDirection: Int = DEVICE_FOLLOW_SYSTEM
        private set

    fun saveDeviceDirection(value: Int) {
        baseMMKV.putInt(READER_DEVICE_DIRECTION, value)
        mDeviceDirection = value
    }

    /**
     * 手势区域中区宽度百分比（20..80），默认 33。
     *
     * 默认值刻意等于"三等分"：与旧版按 1/3 切分屏幕的计算结果只差整数取整的 1px，
     * 所以不调这项的用户感知不到任何变化。
     */
    var mAreaRatio: Int = DEFAULT_AREA_RATIO
        private set

    fun saveAreaRatio(value: Int) {
        val safe = value.coerceIn(MIN_AREA_RATIO, MAX_AREA_RATIO)
        baseMMKV.putInt(READER_AREA_RATIO, safe)
        mAreaRatio = safe
    }

    /**
     * 双列模式下「首页单独显示」。
     *
     * 默认关：多数作品第一页就是正文，两页并排才对；只有跨页彩页或封面单独成页的
     * 作品才需要打开它，否则第 1、2 页挤在一面会让后面所有页都错位。
     * 只对双列模式有意义，其它模式读这个值也不会产生任何效果。
     */
    var mDisplayFirstPageAlone: Boolean = false
        private set

    fun saveDisplayFirstPageAlone(value: Boolean) {
        baseMMKV.putBoolean(READER_FIRST_PAGE_ALONE, value)
        mDisplayFirstPageAlone = value
    }

    /** 主开关与反转方向独立保存，关闭翻页时仍保留方向选择。 */
    var mVolumeKeyPage: Boolean = true
        private set

    fun saveVolumeKeyPage(value: Boolean) {
        baseMMKV.putBoolean(READER_VOLUME_KEY_PAGE, value)
        mVolumeKeyPage = value
    }

    var mReverseVolumeKeyPage: Boolean = false
        private set

    fun saveReverseVolumeKeyPage(value: Boolean) {
        baseMMKV.putBoolean(READER_REVERSE_VOLUME_KEY_PAGE, value)
        mReverseVolumeKeyPage = value
    }

    /** 阅读时保持屏幕常亮；默认开，长章节不会读到一半被系统熄屏。 */
    var mKeepScreenOn: Boolean = true
        private set

    fun saveKeepScreenOn(value: Boolean) {
        baseMMKV.putBoolean(READER_KEEP_SCREEN_ON, value)
        mKeepScreenOn = value
    }

    /** 设置变化时递增，避免切换后又恢复原值时沿用旧计时。 */
    var mComicBreakReminderRevision: Long = 0L
        private set

    /** 漫画阅读休息提醒间隔（分钟）：0 关闭，仅接受 15/30/45/60。 */
    var mComicBreakReminderMinutes: Int = ReadingBreakInterval.OFF
        private set(value) {
            if (field != value) {
                field = value
                mComicBreakReminderRevision++
            }
        }

    fun saveComicBreakReminderMinutes(value: Int) {
        val safe = ReadingBreakInterval.normalizeMinutes(value)
        baseMMKV.putInt(READER_BREAK_REMINDER, safe)
        mComicBreakReminderMinutes = safe
    }

    /** 设置变化时递增，避免切换后又恢复原值时沿用旧计时。 */
    var mNovelBreakReminderRevision: Long = 0L
        private set

    /** 小说阅读休息提醒间隔（分钟）：0 关闭，仅接受 15/30/45/60。 */
    var mNovelBreakReminderMinutes: Int = ReadingBreakInterval.OFF
        private set(value) {
            if (field != value) {
                field = value
                mNovelBreakReminderRevision++
            }
        }

    fun saveNovelBreakReminderMinutes(value: Int) {
        val safe = ReadingBreakInterval.normalizeMinutes(value)
        baseMMKV.putInt(NOVEL_BREAK_REMINDER, safe)
        mNovelBreakReminderMinutes = safe
    }

    /** 信息栏位置，取值见 `INFO_*`。 */
    var mInfoPosition: Int = INFO_TOP_START
        private set

    fun saveInfoPosition(value: Int) {
        baseMMKV.putInt(READER_INFO_POSITION, value)
        mInfoPosition = value
    }

    /** 信息栏显示页码。 */
    var mInfoShowPage: Boolean = true
        private set

    fun saveInfoShowPage(value: Boolean) {
        baseMMKV.putBoolean(READER_INFO_PAGE, value)
        mInfoShowPage = value
    }

    /** 信息栏显示时间。 */
    var mInfoShowTime: Boolean = true
        private set

    fun saveInfoShowTime(value: Boolean) {
        baseMMKV.putBoolean(READER_INFO_TIME, value)
        mInfoShowTime = value
    }

    /** 信息栏显示进度百分比。 */
    var mInfoShowProgress: Boolean = true
        private set

    fun saveInfoShowProgress(value: Boolean) {
        baseMMKV.putBoolean(READER_INFO_PROGRESS, value)
        mInfoShowProgress = value
    }

    /** 信息栏显示章节。 */
    var mInfoShowChapter: Boolean = true
        private set

    fun saveInfoShowChapter(value: Boolean) {
        baseMMKV.putBoolean(READER_INFO_CHAPTER, value)
        mInfoShowChapter = value
    }

    /**
     * 小说阅读器独立的字体 id，取值见 MangaXFontCatalog。
     *
     * 与全站字体分开：漫画/详情页用一套字体、小说正文用另一套是很常见的偏好，
     * 混在一起改一个地方全站都变，用户没法调。
     */
    var mNovelFontId: String = "system"
        private set

    fun saveNovelFontId(value: String) {
        baseMMKV.putString(NOVEL_FONT_ID, value)
        mNovelFontId = value
    }

    /** 小说正文字号（sp）。 */
    var mNovelFontSize: Int = NOVEL_FONT_DEFAULT
        private set

    fun saveNovelFontSize(value: Int) {
        val safe = value.coerceIn(NOVEL_FONT_MIN, NOVEL_FONT_MAX)
        baseMMKV.putInt(NOVEL_FONT_SIZE, safe)
        mNovelFontSize = safe
    }

    /** 小说阅读器背景：0 跟随主题，其余为预设色板下标。 */
    var mNovelBackground: Int = 0
        private set

    fun saveNovelBackground(value: Int) {
        baseMMKV.putInt(NOVEL_BACKGROUND, value)
        mNovelBackground = value
    }

    /** 小说阅读器深浅主题，取值与 THEME_* 一致。 行高百分比：180 表示行高为字号的 1.8 倍。 */
    var mNovelLineHeight: Int = NOVEL_LINE_HEIGHT_DEFAULT
        private set

    fun saveNovelLineHeight(value: Int) {
        val safe = value.coerceIn(NOVEL_LINE_HEIGHT_MIN, NOVEL_LINE_HEIGHT_MAX)
        baseMMKV.putInt(NOVEL_LINE_HEIGHT, safe)
        mNovelLineHeight = safe
    }

    /** 段间距（dp）。 */
    var mNovelParagraphSpacing: Int = NOVEL_PARA_SPACING_DEFAULT
        private set

    fun saveNovelParagraphSpacing(value: Int) {
        val safe = value.coerceIn(NOVEL_PARA_SPACING_MIN, NOVEL_PARA_SPACING_MAX)
        baseMMKV.putInt(NOVEL_PARAGRAPH_SPACING, safe)
        mNovelParagraphSpacing = safe
    }

    /** 两侧留白（dp）。 */
    var mNovelSidePadding: Int = NOVEL_SIDE_PADDING_DEFAULT
        private set

    fun saveNovelSidePadding(value: Int) {
        val safe = value.coerceIn(NOVEL_SIDE_PADDING_MIN, NOVEL_SIDE_PADDING_MAX)
        baseMMKV.putInt(NOVEL_SIDE_PADDING, safe)
        mNovelSidePadding = safe
    }

    /** 首行缩进两字。 */
    var mNovelFirstLineIndent: Boolean = true
        private set

    fun saveNovelFirstLineIndent(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_FIRST_LINE_INDENT, value)
        mNovelFirstLineIndent = value
    }

    /**
     * 轻小说自动排版开关。
     *
     * 使用独立键保存，开启或关闭只切换开关本身，不覆盖用户原有的手动缩进与段距；
     * 手动调整缩进或段距时由设置页关闭本开关，从而恢复手动值。
     */
    var mNovelAutoFormat: Boolean = false
        private set

    fun saveNovelAutoFormat(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_AUTO_FORMAT, value)
        mNovelAutoFormat = value
    }

    /** 两端对齐。 */
    var mNovelJustify: Boolean = true
        private set

    fun saveNovelJustify(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_JUSTIFY, value)
        mNovelJustify = value
    }

    /** 背景图 URI，空串表示不用图。 */
    var mNovelBackgroundUri: String = ""
        private set

    fun saveNovelBackgroundUri(value: String) {
        baseMMKV.putString(NOVEL_BG_URI, value)
        mNovelBackgroundUri = value
    }

    /** 背景图遮罩不透明度（0..80 百分比）。 */
    var mNovelBackgroundDim: Int = NOVEL_BG_DIM_DEFAULT
        private set

    fun saveNovelBackgroundDim(value: Int) {
        val safe = value.coerceIn(NOVEL_BG_DIM_MIN, NOVEL_BG_DIM_MAX)
        baseMMKV.putInt(NOVEL_BG_DIM, safe)
        mNovelBackgroundDim = safe
    }

    /** 点击/音量键翻页的距离：0 = 整屏，1..40 = 按行数。 */
    var mNovelPageLines: Int = NOVEL_PAGE_LINES_DEFAULT
        private set

    fun saveNovelPageLines(value: Int) {
        val safe = value.coerceIn(NOVEL_PAGE_LINES_MIN, NOVEL_PAGE_LINES_MAX)
        baseMMKV.putInt(NOVEL_PAGE_LINES, safe)
        mNovelPageLines = safe
    }

    /**
     * 自定义背景色（ARGB）。只有 [mNovelBackground] 选到「自定义」时才用。
     * 默认米黄纸色，避免用户刚点开自定义时是纯黑。
     */
    var mNovelBackgroundCustom: Int = 0xFFF7F1E3.toInt()
        private set

    fun saveNovelBackgroundCustom(value: Int) {
        baseMMKV.putInt(NOVEL_BG_CUSTOM, value)
        mNovelBackgroundCustom = value
    }

    /**
     * 正文字体颜色（ARGB）。-1 表示跟随背景亮度自动取深/浅。
     */
    var mNovelTextColor: Int = -1
        private set

    fun saveNovelTextColor(value: Int) {
        baseMMKV.putInt(NOVEL_TEXT_COLOR, value)
        mNovelTextColor = value
    }

    /** 逐页模式：true 走左右翻页，false 走上下滚动。 */
    var mNovelPaged: Boolean = false
        private set

    fun saveNovelPaged(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_PAGED, value)
        mNovelPaged = value
    }

    /**
     * 逐页模式下是否允许分两栏。
     *
     * 只是"允许"：真正分不分还要看屏幕够不够宽、够不够高、每列能放几个字，
     * 竖屏或窄屏即使开着也是单栏。
     */
    var mNovelDualColumn: Boolean = true
        private set

    fun saveNovelDualColumn(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_DUAL_COLUMN, value)
        mNovelDualColumn = value
    }

    /** 速度和模式分开保存，切回预设时保留上次输入的自定义值。 */
    var mNovelAutoScrollMode: Int = NovelAutoScrollSpeed.NORMAL.id
        private set

    var mNovelAutoScrollCustomSpeed: Int = NOVEL_AUTO_SCROLL_SPEED_DEFAULT
        private set

    fun saveNovelAutoScrollMode(value: Int) {
        val mode = NovelAutoScrollSpeed.fromId(value).id
        baseMMKV.putInt(NOVEL_AUTO_SCROLL_MODE, mode)
        mNovelAutoScrollMode = mode
    }

    fun saveNovelAutoScrollCustomSpeed(value: Int) {
        val speed = value.coerceIn(NOVEL_AUTO_SCROLL_SPEED_MIN, NOVEL_AUTO_SCROLL_SPEED_MAX)
        baseMMKV.putInt(NOVEL_AUTO_SCROLL_CUSTOM_SPEED, speed)
        mNovelAutoScrollCustomSpeed = speed
    }

    /** 定时翻页只保存间隔，运行状态必须由用户重新开启。 */
    var mNovelTimedSeconds: Int = NOVEL_TIMED_DEFAULT
        private set

    fun saveNovelTimedSeconds(value: Int) {
        val seconds = value.coerceIn(NOVEL_TIMED_MIN, NOVEL_TIMED_MAX)
        baseMMKV.putInt(NOVEL_TIMED_SECONDS, seconds)
        mNovelTimedSeconds = seconds
    }

    /** 双栏翻页步长独立保存，关闭双栏后保留选择。 */
    var mNovelDualHalfPage: Boolean = false
        private set

    fun saveNovelDualHalfPage(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_DUAL_HALF_PAGE, value)
        mNovelDualHalfPage = value
    }

    /** 关闭后点击任意区域都只切换工具栏。 */
    var mNovelTapPage: Boolean = true
        private set

    var mNovelTapZones = NovelTapZones()
        private set

    fun saveNovelTapZones(value: NovelTapZones) {
        baseMMKV.putString(NOVEL_TAP_ZONES, value.pattern)
        baseMMKV.putBoolean(NOVEL_REVERSE_TAP, value.reversed)
        mNovelTapZones = value
    }

    fun saveNovelTapPage(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_TAP_PAGE, value)
        mNovelTapPage = value
    }

    /** 音量键翻页。 */
    var mNovelVolumeKeyPage: Boolean = true
        private set

    fun saveNovelVolumeKeyPage(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_VOLUME_KEY_PAGE, value)
        mNovelVolumeKeyPage = value
    }

    var mNovelReverseVolumeKeyPage: Boolean = false
        private set

    fun saveNovelReverseVolumeKeyPage(value: Boolean) {
        baseMMKV.putBoolean(NOVEL_REVERSE_VOLUME_KEY_PAGE, value)
        mNovelReverseVolumeKeyPage = value
    }

    var mNovelTheme: Int = THEME_FOLLOW
        private set

    fun saveNovelTheme(value: Int) {
        baseMMKV.putInt(NOVEL_THEME, value)
        mNovelTheme = value
    }

    var mReaderTheme: Int = THEME_FOLLOW
        private set

    fun saveReaderTheme(value: Int) {
        baseMMKV.putInt(READER_THEME, value)
        mReaderTheme = value
    }

    /**
     * 恢复漫画设置页的默认值。
     *
     * 只移除漫画页明确展示的键，不触碰小说专属键以及账号、历史、下载、背景图等其它数据；
     * 移除后调用 [sync] 重新读取默认值，保证内存字段与 MMKV 一致。
     */
    fun resetComicSettings() {
        baseMMKV.removeValueForKey(READER_MODE)
        baseMMKV.removeValueForKey(READER_FIRST_PAGE_ALONE)
        baseMMKV.removeValueForKey(READER_PREFETCH_COUNT)
        baseMMKV.removeValueForKey(READER_REVERSE_VOLUME_KEY_PAGE)
        baseMMKV.removeValueForKey(READER_VOLUME_KEY_PAGE)
        // 与小说页共用屏幕常亮键，属于本页展示项，重置后两页都会回到默认常亮
        baseMMKV.removeValueForKey(READER_KEEP_SCREEN_ON)
        baseMMKV.removeValueForKey(READER_BREAK_REMINDER)
        baseMMKV.removeValueForKey(READER_AREA)
        baseMMKV.removeValueForKey(READER_AREA_RATIO)
        baseMMKV.removeValueForKey(READER_AREA_ANIMATION)
        baseMMKV.removeValueForKey(READER_SCROLL_MODE)
        baseMMKV.removeValueForKey(READER_SCROLL_VALUE)
        baseMMKV.removeValueForKey(READER_LIGHT)
        baseMMKV.removeValueForKey(READER_THEME)
        baseMMKV.removeValueForKey(READER_DEVICE_DIRECTION)
        baseMMKV.removeValueForKey(READER_INFO_POSITION)
        baseMMKV.removeValueForKey(READER_INFO_PAGE)
        baseMMKV.removeValueForKey(READER_INFO_TIME)
        baseMMKV.removeValueForKey(READER_INFO_PROGRESS)
        baseMMKV.removeValueForKey(READER_INFO_CHAPTER)
        sync()
    }

    /**
     * 恢复小说设置页的默认值。
     *
     * 只移除小说页明确展示的键，保留背景图路径、小说字体与图片资源等其它数据；
     * 移除后调用 [sync] 重新读取默认值，保证内存字段与 MMKV 一致。
     */
    fun resetNovelSettings() {
        baseMMKV.removeValueForKey(NOVEL_PAGED)
        baseMMKV.removeValueForKey(NOVEL_AUTO_SCROLL_MODE)
        baseMMKV.removeValueForKey(NOVEL_AUTO_SCROLL_CUSTOM_SPEED)
        baseMMKV.removeValueForKey(NOVEL_TIMED_SECONDS)
        baseMMKV.removeValueForKey(NOVEL_DUAL_HALF_PAGE)
        baseMMKV.removeValueForKey(NOVEL_DUAL_COLUMN)
        baseMMKV.removeValueForKey(NOVEL_TAP_PAGE)
        baseMMKV.removeValueForKey(NOVEL_REVERSE_VOLUME_KEY_PAGE)
        baseMMKV.removeValueForKey(NOVEL_VOLUME_KEY_PAGE)
        // 与漫画页共用屏幕常亮键，属于本页展示项，重置后两页都会回到默认常亮
        baseMMKV.removeValueForKey(READER_KEEP_SCREEN_ON)
        baseMMKV.removeValueForKey(NOVEL_BREAK_REMINDER)
        baseMMKV.removeValueForKey(NOVEL_PAGE_LINES)
        baseMMKV.removeValueForKey(NOVEL_FONT_SIZE)
        baseMMKV.removeValueForKey(NOVEL_LINE_HEIGHT)
        baseMMKV.removeValueForKey(NOVEL_PARAGRAPH_SPACING)
        baseMMKV.removeValueForKey(NOVEL_SIDE_PADDING)
        baseMMKV.removeValueForKey(NOVEL_FIRST_LINE_INDENT)
        baseMMKV.removeValueForKey(NOVEL_AUTO_FORMAT)
        baseMMKV.removeValueForKey(NOVEL_JUSTIFY)
        baseMMKV.removeValueForKey(NOVEL_THEME)
        sync()
    }

    fun sync() {
        mLight = baseMMKV.getInt(READER_LIGHT, DEFAULT_LIGHT)
        mReaderMode = baseMMKV.getInt(READER_MODE, 0)
        mReaderPrefetchCount = baseMMKV.getInt(READER_PREFETCH_COUNT, 2)
        mReaderArea = baseMMKV.getInt(READER_AREA, 1)
        mReaderAreaAnimation = baseMMKV.getBoolean(READER_AREA_ANIMATION, true)
        mReaderScrollMode = baseMMKV.getInt(READER_SCROLL_MODE, 2)
        mReaderScrollValue = baseMMKV.getInt(READER_SCROLL_VALUE, 500)
        mReaderVolumeTopMode = baseMMKV.getInt(READER_VOLUME_TOP_MODE, 0)
        mReaderVolumeBottomMode = baseMMKV.getInt(READER_VOLUME_BOTTOM_MODE, 0)
        mReaderUpdateWhen = baseMMKV.getString(READER_UPDATE_WHEN, "") ?: ""
        mDeviceDirection = baseMMKV.getInt(READER_DEVICE_DIRECTION, DEVICE_FOLLOW_SYSTEM)
        mAreaRatio =
            baseMMKV
                .getInt(READER_AREA_RATIO, DEFAULT_AREA_RATIO)
                .coerceIn(MIN_AREA_RATIO, MAX_AREA_RATIO)
        mDisplayFirstPageAlone = baseMMKV.getBoolean(READER_FIRST_PAGE_ALONE, false)
        mReaderTheme = baseMMKV.getInt(READER_THEME, THEME_FOLLOW)
        mReverseVolumeKeyPage = baseMMKV.getBoolean(READER_REVERSE_VOLUME_KEY_PAGE, false)
        mVolumeKeyPage = baseMMKV.getBoolean(READER_VOLUME_KEY_PAGE, true)
        mKeepScreenOn = baseMMKV.getBoolean(READER_KEEP_SCREEN_ON, true)
        mComicBreakReminderMinutes =
            ReadingBreakInterval.normalizeMinutes(
                baseMMKV.getInt(READER_BREAK_REMINDER, ReadingBreakInterval.OFF),
            )
        mNovelBreakReminderMinutes =
            ReadingBreakInterval.normalizeMinutes(
                baseMMKV.getInt(NOVEL_BREAK_REMINDER, ReadingBreakInterval.OFF),
            )
        mInfoPosition = baseMMKV.getInt(READER_INFO_POSITION, INFO_TOP_START)
        mInfoShowPage = baseMMKV.getBoolean(READER_INFO_PAGE, true)
        mInfoShowTime = baseMMKV.getBoolean(READER_INFO_TIME, true)
        mInfoShowProgress = baseMMKV.getBoolean(READER_INFO_PROGRESS, true)
        mInfoShowChapter = baseMMKV.getBoolean(READER_INFO_CHAPTER, true)
        mNovelFontId = baseMMKV.getString(NOVEL_FONT_ID, "system") ?: "system"
        mNovelFontSize =
            baseMMKV
                .getInt(NOVEL_FONT_SIZE, NOVEL_FONT_DEFAULT)
                .coerceIn(NOVEL_FONT_MIN, NOVEL_FONT_MAX)
        mNovelBackground = baseMMKV.getInt(NOVEL_BACKGROUND, 0)
        mNovelTheme = baseMMKV.getInt(NOVEL_THEME, THEME_FOLLOW)
        mNovelLineHeight =
            baseMMKV
                .getInt(NOVEL_LINE_HEIGHT, NOVEL_LINE_HEIGHT_DEFAULT)
                .coerceIn(NOVEL_LINE_HEIGHT_MIN, NOVEL_LINE_HEIGHT_MAX)
        mNovelParagraphSpacing =
            baseMMKV
                .getInt(NOVEL_PARAGRAPH_SPACING, NOVEL_PARA_SPACING_DEFAULT)
                .coerceIn(NOVEL_PARA_SPACING_MIN, NOVEL_PARA_SPACING_MAX)
        mNovelSidePadding =
            baseMMKV
                .getInt(NOVEL_SIDE_PADDING, NOVEL_SIDE_PADDING_DEFAULT)
                .coerceIn(NOVEL_SIDE_PADDING_MIN, NOVEL_SIDE_PADDING_MAX)
        mNovelFirstLineIndent = baseMMKV.getBoolean(NOVEL_FIRST_LINE_INDENT, true)
        mNovelAutoFormat = baseMMKV.getBoolean(NOVEL_AUTO_FORMAT, false)
        mNovelJustify = baseMMKV.getBoolean(NOVEL_JUSTIFY, true)
        mNovelBackgroundUri = baseMMKV.getString(NOVEL_BG_URI, "") ?: ""
        mNovelBackgroundDim =
            baseMMKV
                .getInt(NOVEL_BG_DIM, NOVEL_BG_DIM_DEFAULT)
                .coerceIn(NOVEL_BG_DIM_MIN, NOVEL_BG_DIM_MAX)
        mNovelTapZones =
            NovelTapZones.restore(
                pattern = baseMMKV.getString(NOVEL_TAP_ZONES, null),
                reversed = baseMMKV.getBoolean(NOVEL_REVERSE_TAP, false),
            ) ?: NovelTapZones()
        mNovelTapPage = baseMMKV.getBoolean(NOVEL_TAP_PAGE, true)
        mNovelReverseVolumeKeyPage = baseMMKV.getBoolean(NOVEL_REVERSE_VOLUME_KEY_PAGE, false)
        mNovelVolumeKeyPage = baseMMKV.getBoolean(NOVEL_VOLUME_KEY_PAGE, true)
        mNovelBackgroundCustom = baseMMKV.getInt(NOVEL_BG_CUSTOM, 0xFFF7F1E3.toInt())
        mNovelTextColor = baseMMKV.getInt(NOVEL_TEXT_COLOR, -1)
        mNovelPaged = baseMMKV.getBoolean(NOVEL_PAGED, false)
        mNovelDualColumn = baseMMKV.getBoolean(NOVEL_DUAL_COLUMN, true)
        mNovelDualHalfPage = baseMMKV.getBoolean(NOVEL_DUAL_HALF_PAGE, false)
        mNovelAutoScrollMode =
            NovelAutoScrollSpeed
                .fromId(
                    baseMMKV.getInt(NOVEL_AUTO_SCROLL_MODE, NovelAutoScrollSpeed.NORMAL.id),
                ).id
        mNovelAutoScrollCustomSpeed =
            baseMMKV
                .getInt(NOVEL_AUTO_SCROLL_CUSTOM_SPEED, NOVEL_AUTO_SCROLL_SPEED_DEFAULT)
                .coerceIn(NOVEL_AUTO_SCROLL_SPEED_MIN, NOVEL_AUTO_SCROLL_SPEED_MAX)
        mNovelTimedSeconds = baseMMKV.getInt(NOVEL_TIMED_SECONDS, NOVEL_TIMED_DEFAULT).coerceIn(NOVEL_TIMED_MIN, NOVEL_TIMED_MAX)
        mNovelPageLines =
            baseMMKV
                .getInt(NOVEL_PAGE_LINES, NOVEL_PAGE_LINES_DEFAULT)
                .coerceIn(NOVEL_PAGE_LINES_MIN, NOVEL_PAGE_LINES_MAX)
    }
}
