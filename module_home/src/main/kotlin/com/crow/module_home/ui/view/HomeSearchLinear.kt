package com.crow.module_home.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.LinearLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.AbstractComposeView
import com.crow.base.tools.extensions.log

/**
 * ● HomeBanner
 *
 * ● 2024/5/18 11:55
 * @author crowforkotlin
 * @formatter:on
 */
class HomeSearchLinear
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : LinearLayout(context, attrs, defStyleAttr) {
        override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
            super.dispatchTouchEvent(ev)
            requestDisallowInterceptTouchEvent(true)
            return true
        }
    }
