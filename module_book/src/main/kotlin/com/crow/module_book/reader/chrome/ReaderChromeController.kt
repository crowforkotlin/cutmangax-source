package com.crow.module_book.reader.chrome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * 阅读器控件层与 [com.crow.module_book.ui.activity.ComicActivity] 之间唯一的状态通道。
 *
 * 为什么用一个普通类而不是 ViewModel：控件的显隐、页码、亮度都只跟当前这一个
 * Activity 实例绑定，随 Activity 重建而重建，没有跨页面共享的需求；而 ViewModel 会
 * 把「工具栏是否展开」这种纯 UI 状态带过配置变更，反而与阅读位置恢复互相干扰。
 *
 * 字段用 Compose 的 [mutableStateOf]，Activity 直接写、Compose 直接读，不需要额外订阅。
 */
class ReaderChromeController {
    /** 控件是否可见。点击中央区域切换它。 */
    var visible by mutableStateOf(false)
        private set

    /**
     * 阅读设置页是否展开。
     *
     * 只作为控件层内部状态：设置页是 ModalBottomSheet，开合不碰 Activity / Fragment
     * 的生命周期，所以关掉之后阅读列表不会重建、不会回到顶部。
     */
    var settingsVisible by mutableStateOf(false)
        private set

    /** 设置页里四项的当前值，由 Activity 在初始化与每次修改后回填。 */
    var readingMode by mutableStateOf(0)
        private set
    var deviceDirection by mutableStateOf(2)
        private set
    var areaRatio by mutableStateOf(33)
        private set

    /** 双列模式的「首页单独显示」，只在双列模式下显示对应开关。 */
    var firstPageAlone by mutableStateOf(false)
        private set

    /** 音量键翻页开关（设置页展示用；实际拦截在 Activity）。 */
    var volumeKeyPage by mutableStateOf(false)
        private set

    /** 阅读时保持亮屏（设置页展示用；窗口标志在 Activity 里切换）。 */
    var keepScreenOn by mutableStateOf(true)
        private set

    /** 信息栏位置：0 左上、1 右上、2 左下、3 右下、4 关闭。 */
    var infoPosition by mutableStateOf(0)
        private set
    var infoShowPage by mutableStateOf(true)
        private set
    var infoShowTime by mutableStateOf(true)
        private set
    var infoShowProgress by mutableStateOf(true)
        private set
    var infoShowChapter by mutableStateOf(true)
        private set

    /** 信息栏数值，由 Activity 在进度回调里喂。 */
    var infoPage by mutableStateOf(1)
        private set
    var infoTotal by mutableStateOf(0)
        private set
    var infoPercent by mutableStateOf(0)
        private set
    var infoChapterIndex by mutableStateOf(0)
        private set
    var infoChapterCount by mutableStateOf(0)
        private set

    /** 翻页距离模式：1 自定义像素、2 屏幕高度一半、3 一页。 */
    var scrollMode by mutableStateOf(2)
        private set

    /** 自定义翻页距离（像素）。 */
    var scrollValue by mutableStateOf(500)
        private set

    /** 预加载页数（0..10），对应旧溢出菜单的「预加载页面个数」。 */
    var prefetchCount by mutableStateOf(2)
        private set

    /** 点击区域：0 关闭、1 自适应、2 左右、3 L 型。 */
    var area by mutableStateOf(1)
        private set

    /** 点击区域切换时是否播放提示动画。 */
    var areaAnimation by mutableStateOf(true)
        private set

    /** 阅读器主题：0 跟随应用、1 浅色、2 深色。 */
    var readerTheme by mutableStateOf(0)
        private set

    /** 当前是否右到左阅读：页码滑块与预览条要跟着反向。 */
    var reverse by mutableStateOf(false)
        private set

    /** 当前页码（1 基）与总页数。滑块用它决定取值范围。 */
    var page by mutableStateOf(1f)
        private set
    var total by mutableStateOf(1f)
        private set

    /** 顶栏两行文字。章节名的简繁转换在 Activity 侧完成，这里只存结果。 */
    var title by mutableStateOf("")
        private set
    var subtitle by mutableStateOf("")
        private set

    /** 亮度 0..100，与 `ReaderSetting.mLight` 同义。 */
    var brightness by mutableStateOf(100f)
        private set

    /**
     * 当前章节每一页的图片地址，供页码上方的预览条使用。
     *
     * 只在章节真正换了的时候整表替换：`mPages` 的 size 在相邻章节之间可能相同，
     * 所以用章节 uuid 当 key，避免"换章后预览条还是上一章"的情况。
     */
    var pageUrls by mutableStateOf<List<String>>(emptyList())
        private set
    private var pageUrlsKey: String = ""

    fun setPages(
        chapterKey: String,
        urls: List<String>,
    ) {
        if (chapterKey == pageUrlsKey && urls.size == pageUrls.size) return
        pageUrlsKey = chapterKey
        pageUrls = urls
    }

    /**
     * 顶栏 / 底栏在**窗口坐标系**里的矩形。
     *
     * 只用于触摸命中测试：命中时不要把手势交给翻页判定。控件隐藏时为 null，
     * 这样隐藏状态下点击屏幕任意位置仍然按"显隐控件"处理。
     */
    private var topRect: Rect? = null
    private var bottomRect: Rect? = null

    fun setTitle(
        title: String,
        subtitle: String,
    ) {
        this.title = title
        this.subtitle = subtitle
    }

    fun setPage(
        current: Int,
        total: Int,
    ) {
        this.page = current.toFloat()
        this.total = total.toFloat().coerceAtLeast(1f)
    }

    fun setBrightness(value: Int) {
        brightness = value.toFloat().coerceIn(0f, 100f)
    }

    fun toggle() {
        visible = !visible
    }

    fun show() {
        visible = true
    }

    fun openSettings() {
        settingsVisible = true
    }

    fun closeSettings() {
        settingsVisible = false
    }

    fun updateReadingMode(value: Int) {
        readingMode = value
    }

    fun updateDeviceDirection(value: Int) {
        deviceDirection = value
    }

    fun updateAreaRatio(value: Int) {
        areaRatio = value
    }

    fun updateFirstPageAlone(value: Boolean) {
        firstPageAlone = value
    }

    fun updateReverse(value: Boolean) {
        reverse = value
    }

    fun updateReaderTheme(value: Int) {
        readerTheme = value
    }

    fun updatePrefetchCount(value: Int) {
        prefetchCount = value
    }

    fun updateVolumeKeyPage(value: Boolean) {
        volumeKeyPage = value
    }

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
    }

    fun updateInfoPosition(value: Int) {
        infoPosition = value
    }

    fun updateInfoContent(
        page: Boolean,
        time: Boolean,
        progress: Boolean,
        chapter: Boolean,
    ) {
        infoShowPage = page
        infoShowTime = time
        infoShowProgress = progress
        infoShowChapter = chapter
    }

    fun updateInfoValues(
        page: Int,
        total: Int,
        percent: Int,
        chapterIndex: Int,
        chapterCount: Int,
    ) {
        infoPage = page
        infoTotal = total
        infoPercent = percent
        infoChapterIndex = chapterIndex
        infoChapterCount = chapterCount
    }

    fun updateScrollMode(value: Int) {
        scrollMode = value
    }

    fun updateScrollValue(value: Int) {
        scrollValue = value
    }

    fun updateArea(value: Int) {
        area = value
    }

    fun updateAreaAnimation(value: Boolean) {
        areaAnimation = value
    }

    fun hide() {
        visible = false
    }

    fun updateTopRect(rect: Rect?) {
        topRect = rect
    }

    fun updateBottomRect(rect: Rect?) {
        bottomRect = rect
    }

    /** 控件隐藏时一律不命中，保证隐藏状态下不会吞掉翻页与显隐判定。 */
    fun hitTest(
        x: Float,
        y: Float,
    ): Boolean {
        if (!visible) return false
        val point = Offset(x, y)
        return topRect?.contains(point) == true || bottomRect?.contains(point) == true
    }
}
