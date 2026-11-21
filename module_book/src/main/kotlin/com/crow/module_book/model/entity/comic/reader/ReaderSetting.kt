@file:Suppress("MemberVisibilityCanBePrivate")

package com.crow.module_book.model.entity.comic.reader

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories

object ReaderSetting {

    /** 屏幕方向取值，与设置页的下标一致。 */
    const val DEVICE_FOLLOW_SYSTEM = 0
    const val DEVICE_LANDSCAPE = 1
    const val DEVICE_PORTRAIT = 2

    /** 信息栏位置：0 左上、1 右上、2 左下、3 右下、4 关闭。 */
    const val INFO_TOP_START = 0
    const val INFO_TOP_END = 1
    const val INFO_BOTTOM_START = 2
    const val INFO_BOTTOM_END = 3
    const val INFO_OFF = 4

    /** 阅读器内部深浅主题：0 跟随应用/系统、1 浅色、2 深色。 */
    /** 默认亮度 100 = 不加遮罩（屏幕自身最亮）。 */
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
    private const val READER_VOLUME_KEY_PAGE = "B-VOLUME-KEY-PAGE"
    private const val READER_INFO_POSITION = "B-INFO-POSITION"
    private const val READER_INFO_PAGE = "B-INFO-PAGE"
    private const val READER_INFO_TIME = "B-INFO-TIME"
    private const val READER_INFO_PROGRESS = "B-INFO-PROGRESS"
    private const val READER_INFO_CHAPTER = "B-INFO-CHAPTER"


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
     * 默认值刻意等于"三等分"：迁移前 [com.crow.module_book.ui.helper.ComicGestureTip]
     * 把屏幕按 1/3 切开，取 33 时算出来的中区边界与旧实现只差整数取整的 1px，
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

    /**
     * 阅读器内部的深浅主题。
     *
     * 与全站主题分开：漫画页用白底还是黑底是阅读偏好，不该被"设置里切了深色"绑架，
     * 也不该反过来影响别的页面。实现上只改本 Activity 的 localNightMode，
     * 不碰全局 AppCompatDelegate。
     */
    /**
     * 音量键翻页。
     *
     * 打开后音量上键翻上一页、音量下键翻下一页，并且不再改变系统音量。
     * 默认开：阅读时音量键翻页比调音量更常用。
     */
    var mVolumeKeyPage: Boolean = true
        private set
    fun saveVolumeKeyPage(value: Boolean) {
        baseMMKV.putBoolean(READER_VOLUME_KEY_PAGE, value)
        mVolumeKeyPage = value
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

    var mReaderTheme: Int = THEME_FOLLOW
        private set
    fun saveReaderTheme(value: Int) {
        baseMMKV.putInt(READER_THEME, value)
        mReaderTheme = value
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
        mAreaRatio = baseMMKV.getInt(READER_AREA_RATIO, DEFAULT_AREA_RATIO)
            .coerceIn(MIN_AREA_RATIO, MAX_AREA_RATIO)
        mDisplayFirstPageAlone = baseMMKV.getBoolean(READER_FIRST_PAGE_ALONE, false)
        mReaderTheme = baseMMKV.getInt(READER_THEME, THEME_FOLLOW)
        mVolumeKeyPage = baseMMKV.getBoolean(READER_VOLUME_KEY_PAGE, true)
        mInfoPosition = baseMMKV.getInt(READER_INFO_POSITION, INFO_TOP_START)
        mInfoShowPage = baseMMKV.getBoolean(READER_INFO_PAGE, true)
        mInfoShowTime = baseMMKV.getBoolean(READER_INFO_TIME, true)
        mInfoShowProgress = baseMMKV.getBoolean(READER_INFO_PROGRESS, true)
        mInfoShowChapter = baseMMKV.getBoolean(READER_INFO_CHAPTER, true)
    }

}