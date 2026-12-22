package com.crow.mangax.font

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.crow.mangax.model.MangaXPreferencesConfig
import java.io.File
import kotlin.math.abs
import androidx.compose.ui.res.stringResource as uiString
import com.crow.base.R as UiR

/**
 * 把"当前选中的字体"翻译成 Compose 与 View 两侧各自能用的对象。
 *
 * 两侧各缓存一份，因为 FontFamily 与 android.graphics.Typeface 不是同一个类型，
 * 而且都持有 native 字形表：每次重组、每个 TextView 都 createFromFile 一遍会明显掉帧。
 *
 * 缓存的失效只有一个入口 —— [invalidate]。切换字体、删除字体之后必须调用它。
 */
object MangaXFontProvider {
    /** 常规字重，也是清单里 weight 缺省时的取值 */
    const val WEIGHT_NORMAL = 400

    /** 粗体字重 */
    const val WEIGHT_BOLD = 700

    @Volatile private var mFilesResolved = false

    @Volatile private var mFiles: List<Pair<File, Int>> = emptyList()

    @Volatile private var mFontFamily: FontFamily? = null

    @Volatile private var mFontFamilyResolved = false

    /**
     * 字重 -> Typeface。
     *
     * Typeface.createFromFile 没有框架级缓存，所以这里自己留一份：
     * LayoutInflater 每造一个 TextView 就会问一次，直接建会掉帧。
     */
    private val mTypefaces = HashMap<Int, Typeface?>()

    /** 切换字体、删除字体之后调用；下一次取用会重新从磁盘加载。 */
    fun invalidate() {
        mFilesResolved = false
        mFiles = emptyList()
        mFontFamily = null
        mFontFamilyResolved = false
        synchronized(mTypefaces) { mTypefaces.clear() }
    }

    /** 当前选中的字体；偏好里的 id 失效时回退到uiString(UiR.string.base_ui_system)。 */
    fun selectedFont(): MangaXFont = MangaXFontCatalog.findOrSystem(MangaXPreferencesConfig.mFontFamilyId)

    /** 磁盘上确实存在的字重文件及其字重，按字重升序；uiString(UiR.string.base_ui_system)或文件缺失时为空。 */
    private fun files(context: Context): List<Pair<File, Int>> {
        if (mFilesResolved) return mFiles
        val font = selectedFont()
        val loaded =
            if (font.isSystem) {
                emptyList()
            } else {
                font.files
                    .mapNotNull { entry ->
                        val file = MangaXFontStore.fileOf(context, font.id, entry.fileName)
                        if (file.length() > 0L) file to entry.weight else null
                    }.sortedBy { it.second }
            }
        mFiles = loaded
        mFilesResolved = true
        return loaded
    }

    /**
     * View 侧要的 Typeface；返回 null 表示"用系统默认字体"。
     *
     * [weight] 传清单里声明的字重（[WEIGHT_NORMAL] / [WEIGHT_BOLD]），没有完全相同的那一档时
     * 取最接近的一档：只有常规体的字体被要求显示粗体时，用它的常规体，比整段掉回系统字体合理。
     *
     * 拿到 null 的调用方必须显式把 typeface 置回 Typeface.DEFAULT ——
     * 从自定义字体切回「跟随系统」时，控件上还留着上一次的 Typeface，不动它就不会变。
     */
    fun typeface(
        context: Context,
        weight: Int = WEIGHT_NORMAL,
    ): Typeface? {
        synchronized(mTypefaces) { if (mTypefaces.containsKey(weight)) return mTypefaces[weight] }
        val file = files(context).minByOrNull { abs(it.second - weight) }?.first
        val loaded = file?.let { runCatching { Typeface.createFromFile(it) }.getOrNull() }
        synchronized(mTypefaces) { mTypefaces[weight] = loaded }
        return loaded
    }

    /**
     * View 侧取字的兜底入口，永远返回一个能用的 Typeface。
     *
     * 与 [typeface] 的区别只有一点：没装自定义字体（或文件读不出来）时给的是系统默认字体，
     * 于是调用方不必再写 `?: Typeface.DEFAULT_BOLD` 这种兜底，硬编码字体的地方换成它即可。
     */
    fun viewTypeface(
        context: Context,
        bold: Boolean = false,
    ): Typeface =
        typeface(context, if (bold) WEIGHT_BOLD else WEIGHT_NORMAL)
            ?: Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)

    /** Compose 侧要的 FontFamily；返回 null 表示"用系统默认字体"。 */
    fun fontFamily(context: Context): FontFamily? {
        if (mFontFamilyResolved) return mFontFamily
        val entries =
            files(context).map { (file, weight) ->
                Font(file = file, weight = FontWeight(weight), style = FontStyle.Normal)
            }
        val loaded = if (entries.isEmpty()) null else FontFamily(entries)
        mFontFamily = loaded
        mFontFamilyResolved = true
        return loaded
    }

    /**
     * 指定字体的 FontFamily（不是当前选中的那款），只给设置页的逐行预览用。
     *
     * 每行都拿当前选中字体渲染的话，列表上每一行长得一模一样，等于没有预览。
     * 文件不齐或就是「跟随系统」时返回 null，调用方走默认字体即可。
     */
    fun fontFamilyOf(
        context: Context,
        font: MangaXFont,
    ): FontFamily? {
        if (font.isSystem) return null
        val entries =
            font.files.mapNotNull { entry ->
                val file = MangaXFontStore.fileOf(context, font.id, entry.fileName)
                if (file.length() <= 0L) {
                    null
                } else {
                    Font(file = file, weight = FontWeight(entry.weight), style = FontStyle.Normal)
                }
            }
        return if (entries.isEmpty()) null else FontFamily(entries)
    }

    /**
     * 重组里用的版本。
     *
     * 以 [selectedId] 作为 remember 的 key：Provider 的失效是被动的（invalidate 本身
     * 不触发重组），只有状态层把新的选中 id 送进来，这里才会重新取一次。
     */
    @Composable
    fun rememberFontFamily(selectedId: String): FontFamily? {
        val context = LocalContext.current
        return remember(context, selectedId) { fontFamily(context) }
    }
}
