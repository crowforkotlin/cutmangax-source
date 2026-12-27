package com.crow.module_book.ui.helper

import android.app.Activity
import android.view.WindowManager
import com.crow.module_book.model.entity.comic.reader.ReaderSetting

/**
 * 按阅读偏好切换窗口常亮。
 *
 * 在 onResume/onPause 调用：只在 onCreate 设置的话，页面退到后台仍会占着常亮标志位。
 */
internal fun Activity.syncReaderKeepScreenOn() {
    if (ReaderSetting.mKeepScreenOn) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

/** 阅读页离开前台时释放常亮标志，避免后台耗电。 */
internal fun Activity.clearReaderKeepScreenOn() {
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}
