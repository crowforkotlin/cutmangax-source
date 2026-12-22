package com.crow.mangax.network.okhttp

fun interface MangaXProgressListener {
    fun onProgress(
        url: String,
        isComplete: Boolean,
        percentage: Int,
        bytesRead: Long,
        totalBytes: Long,
    )
}
