package com.crow.base.application.services.download

import android.os.Binder

class DownLoadBinder : Binder() {
    fun startDownLoad(
        fileName: String,
        link: String,
    ) {
    }
}
