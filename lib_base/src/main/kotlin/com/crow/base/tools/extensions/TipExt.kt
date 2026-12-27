@file:Suppress("unused")

package com.crow.base.tools.extensions

import android.content.Context
import android.util.Log
import android.view.View
import android.widget.Toast
import com.crow.base.application.app
import com.google.android.material.snackbar.Snackbar
import com.orhanobut.logger.Logger

/*************************
 * @Machine: RedmiBook Pro 15
 * @RelativePath: cn\barry\base\extensions\TipExt.kt
 * @Path: D:\Barry\B_study\Android\Android_Project\JetpackApp\lib_base\src\main\java\cn\barry\base\extensions\TipExt.kt
 * @Author: CrowForKotlin
 * @Time: 2022/5/1 20:58 周日 下午
 * @Description: Tips Ext
 * @formatter:off
 *************************/

const val TIPS_TAG = "cutmangax"

// Original PRETTY LOGGER日志输出
fun Any?.error() = Logger.t(TIPS_TAG).e(this.toString())

fun Any?.debug() = Logger.t(TIPS_TAG).d(this.toString())

fun Any?.warning() = Logger.t(TIPS_TAG).w(this.toString())

fun Any?.info() = Logger.t(TIPS_TAG).i(this.toString())

fun Any.verbose() = Logger.t(TIPS_TAG).v(this.toString())

// 三方依赖Logger 有反射
@Deprecated("此函数包含反射，不建议在正式版中大量使用")
fun Any?.preetyLogger(level: Int = Logger.INFO) {
    if (this == null) {
        Logger.e("The loogger value is null.")
        return
    }
    val type = this::class.java.simpleName
    when (level) {
        Logger.ERROR -> Logger.e("$type : $this")
        Logger.DEBUG -> Logger.d("$type : $this")
        Logger.WARN -> Logger.w("$type : $this")
        Logger.INFO -> Logger.i("$type : $this")
        Logger.VERBOSE -> Logger.v("$type : $this")
    }
}

// Original Android Logger
fun logger(
    content: Any?,
    level: Int = Logger.INFO,
    tag: String = TIPS_TAG,
) {
    if (content == null) {
        Log.e(tag, NullPointerException("Value is null.").stackTraceToString())
        return
    }
    when (level) {
        Logger.ERROR -> Log.e(tag, "$content")
        Logger.DEBUG -> Log.d(tag, "$content")
        Logger.WARN -> Log.w(tag, "$content")
        Logger.INFO -> Log.i(tag, "$content")
        Logger.VERBOSE -> Log.v(tag, "$content")
    }
}

// Original Android Logger
fun Any?.log(
    level: Int = Logger.INFO,
    tag: String = TIPS_TAG,
) {
    if (this == null) {
        Log.e(tag, NullPointerException("Value is null.").stackTraceToString())
        return
    }
    when (level) {
        Logger.ERROR -> Log.e(tag, "$this")
        Logger.DEBUG -> Log.d(tag, "$this")
        Logger.WARN -> Log.w(tag, "$this")
        Logger.INFO -> Log.i(tag, "$this")
        Logger.VERBOSE -> Log.v(tag, "$this")
    }
}

private var mToast: Toast? = null
private var mToastHide: Boolean = false

// 所有 Toast 展示统一投递到主线程串行执行，避免主线程直调绕过队列导致旧消息覆盖新消息。
private val mToastMainHandler = android.os.Handler(android.os.Looper.getMainLooper())

// 同一内容 1.5 秒固定窗口去重，重复调用不刷新窗口起点，状态只保留最近一条。
private val mToastDedupPolicy =
    com.crow.base.tools.extensions
        .ToastDedupPolicy()

private fun postToastOnMainThread(
    appContext: Context,
    text: CharSequence,
    isShort: Boolean,
) {
    mToastMainHandler.post {
        if (!mToastHide) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (mToastDedupPolicy.shouldShow(text, now)) {
                mToast?.cancel()
                mToast = Toast.makeText(appContext, text, if (isShort) Toast.LENGTH_SHORT else Toast.LENGTH_LONG)
                mToast?.show()
            }
        }
    }
}

// String Toast
fun toast(
    msg: String,
    isShort: Boolean = true,
    context: Context = app.applicationContext,
) {
    if (mToastHide || msg.isBlank()) return
    // 只保留 applicationContext，避免排队任务持有 Activity 导致泄露。
    val appContext = context.applicationContext ?: app.applicationContext
    postToastOnMainThread(appContext, msg, isShort)
}

// CharSequence Toast
fun toast(
    charSequence: CharSequence,
    isShort: Boolean = true,
) {
    if (mToastHide || charSequence.isBlank()) return
    // 快照文本避免异步排队期间被外部修改，同时保留富文本样式。
    val text =
        if (charSequence is android.text.Spanned) {
            android.text.SpannedString(charSequence)
        } else {
            charSequence.toString()
        }
    postToastOnMainThread(app.applicationContext, text, isShort)
}

// SnackBar Show 字符串参数
fun View.showSnackBar(
    text: String,
    actionText: String? = null,
    duration: Int = Snackbar.LENGTH_SHORT,
    actionBlock: ((snackBar: Snackbar) -> Unit)? = null,
) {
    val snackBar = Snackbar.make(this, text, duration)
    if (actionText != null && actionBlock != null) snackBar.setAction(actionText) { actionBlock(snackBar) }
    snackBar.show()
}

// SnackBar Show 资源ID参数
fun View.showSnackBar(
    resId: Int,
    actionResId: Int? = null,
    duration: Int = Snackbar.LENGTH_SHORT,
    actionBlock: ((snackbar: Snackbar) -> Unit)? = null,
) {
    val snackBar = Snackbar.make(this, resId, duration)
    if (actionResId != null && actionBlock != null) snackBar.setAction(actionResId) { actionBlock(snackBar) }
    snackBar.show()
}

fun error(message: Any): Nothing = throw IllegalStateException(message.toString())
