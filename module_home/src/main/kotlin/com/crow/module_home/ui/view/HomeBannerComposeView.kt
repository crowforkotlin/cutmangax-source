package com.crow.module_home.ui.view

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.AbstractComposeView
import androidx.core.view.get
import com.crow.base.tools.extensions.log

/**
 * ● HomeBanner
 *
 * ● 2024/5/18 11:55
 * @author crowforkotlin
 * @formatter:on
 */
class HomeBannerComposeView
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : AbstractComposeView(context, attrs, defStyleAttr) {
        private val content = mutableStateOf<(@Composable () -> Unit)?>(null)

        @Suppress("RedundantVisibilityModifier")
        protected override var shouldCreateCompositionOnAttachedToWindow: Boolean = false
            private set

        @Composable
        override fun Content() {
            content.value?.invoke()
        }

        override fun getAccessibilityClassName(): CharSequence = javaClass.name

        /**
         * Set the Jetpack Compose UI content for this view.
         * Initial composition will occur when the view becomes attached to a window or when
         * [createComposition] is called, whichever comes first.
         */
        fun setContent(content: @Composable () -> Unit) {
            shouldCreateCompositionOnAttachedToWindow = true
            this.content.value = content
            if (isAttachedToWindow) {
                createComposition()
            }
        }

        override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
            super.dispatchTouchEvent(ev)
            requestDisallowInterceptTouchEvent(true)
            return true
        }
    }
