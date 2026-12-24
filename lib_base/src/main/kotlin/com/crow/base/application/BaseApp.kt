package com.crow.base.application

import android.annotation.SuppressLint
import android.app.Application
import com.orhanobut.logger.AndroidLogAdapter
import com.orhanobut.logger.Logger

val app = BaseApp.context

const val GLOBAL_EVENT = "I1liIlLiONXUWBO"

open class BaseApp : Application() {
    companion object {
        lateinit var context: Application

        internal val initialized: Boolean get() = ::context.isInitialized
    }

    @SuppressLint("RestrictedApi")
    override fun onCreate() {
        super.onCreate()
        context = this
        Logger.addLogAdapter(AndroidLogAdapter())
    }
}
