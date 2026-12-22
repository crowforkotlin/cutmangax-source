package com.crow.base.ui.view

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/**
 * XML 侧的字体接管点。
 *
 * Compose 侧把 FontFamily 塞进 Typography 就够了，XML 侧没有等价入口：
 * 布局里的 TextView 在 LayoutInflater 构造它的时候就把字体定下来了，之后再遍历 View 树补一遍
 * 会漏掉 RecyclerView 复用出来的行、ViewPager 里还没创建的页；套 theme.applyStyle 也盖不住
 * 布局里显式写死字体的控件。所以这里直接在 LayoutInflater 上装一个 Factory2 ——
 * 从它手里造出来的每个 TextView 一出生就套上当前字体，包括之后 Adapter / Fragment 触发的每一次 inflate。
 *
 * 字体实现放在 lib_mangax，而 lib_base 不能反向依赖它，所以这里只留一个可插拔的钩子 [provider]：
 * lib_mangax 在 Application 启动时把自己的实现挂上来。钩子为空时不接管 LayoutInflater，一切照旧。
 */
object BaseViewTypefaceHook {
    private const val WEIGHT_NORMAL = 400
    private const val WEIGHT_BOLD = 700

    /**
     * (Context, 字重) -> Typeface；返回 null 表示"用系统默认字体"。
     *
     * 传的是字重而不是"要不要粗体"，因为一个字重档位对应磁盘上的一个文件，
     * 由字体实现决定用哪一档，钩子这边不关心。
     */
    @Volatile
    var provider: ((Context, Int) -> Typeface?)? = null

    /**
     * 让这个 Activity 之后创建的每个 TextView 都吃当前字体。
     *
     * **必须在 `super.onCreate(savedInstanceState)` 之前调用**：AppCompat 在它自己的
     * onCreate 里判断 `layoutInflater.factory` 是否为空，只有抢在那之前装上才不会被它跳过。
     *
     * 为了不丢掉 AppCompat 的控件替换（`app:srcCompat` / `app:tint` 这些只有
     * AppCompatImageView、AppCompatTextView 认），这里把它的 delegate 接成下游：
     * 控件仍然由 AppCompat 造，我们只在造完之后补一步字体。
     */
    fun install(activity: Activity) {
        if (provider == null) return
        val inflater = activity.layoutInflater
        if (inflater.factory2 is TypefaceFactory) return
        val downstream = (activity as? AppCompatActivity)?.delegate as? LayoutInflater.Factory2
        // 已经有人装过 factory 时 setFactory2 会抛 IllegalStateException；
        // 这里不冒这个风险，装不上就保持原样（View 侧字体不生效，其余功能不受影响）。
        runCatching { inflater.factory2 = TypefaceFactory(downstream) }
    }

    /**
     * 给一个已经建好的 View 套上当前字体；不是 TextView 就直接返回。
     *
     * 没有自定义字体时**显式写回系统字体**：控件上可能还留着上一款字体的 Typeface，
     * 不动它的话，从自定义字体切回"跟随系统"之后老控件不会变回去。
     */
    fun apply(view: View?) {
        val text = view as? TextView ?: return
        val current = text.typeface
        // 布局里写的 textStyle="bold" 在这一刻已经落到 typeface 上了，按它挑对应的字重档位，
        // 否则整页标题会被抹成常规体
        val weight = if (current?.isBold == true) WEIGHT_BOLD else WEIGHT_NORMAL
        val custom = provider?.invoke(text.context, weight)
        text.typeface = custom ?: Typeface.create(Typeface.DEFAULT, current?.style ?: Typeface.NORMAL)
    }

    /**
     * 装在 LayoutInflater 上的工厂。
     *
     * 只做一件事：把下游（AppCompat delegate）造出来的 View 过一遍 [apply] 再交回去。
     * 返回 null 一律照实返回 —— 框架收到 null 会继续走 mPrivateFactory 和反射，
     * 半路截住 `<fragment>` 这类特殊标签会直接把布局炸掉。
     */
    private class TypefaceFactory(
        private val mDownstream: LayoutInflater.Factory2?,
    ) : LayoutInflater.Factory2 {
        override fun onCreateView(
            parent: View?,
            name: String,
            context: Context,
            attrs: AttributeSet,
        ): View? {
            val view = mDownstream?.onCreateView(parent, name, context, attrs)
            BaseViewTypefaceHook.apply(view)
            return view
        }

        override fun onCreateView(
            name: String,
            context: Context,
            attrs: AttributeSet,
        ): View? = mDownstream?.onCreateView(name, context, attrs)?.also { BaseViewTypefaceHook.apply(it) }
    }
}
