@file:Suppress("MemberVisibilityCanBePrivate")

package com.crow.module_book.model.entity.comic.reader

import com.crow.base.tools.extensions.baseMMKV
import com.crow.module_book.ui.fragment.comic.reader.ComicCategories

object ReaderSetting {

    private const val READER_LIGHT = "B-LIGHT"
    private const val READER_MODE = "B-MODE"
    private const val READER_AREA = "B-AREA"
    private const val READER_AREA_ANIMATION = "B-AREA-ANIMATION"
    private const val READER_PREFETCH_COUNT = "B-FETCH-COUNT"
    private const val READER_SCROLL_MODE = "B-SCROLL-MODE"
    private const val READER_SCROLL_VALUE = "B-SCROLL-VALUE"
    private const val READER_VOLUME_TOP_MODE = "B-VOLUME-TOP-MODE"
    private const val READER_VOLUME_BOTTOM_MODE = "B-VOLUME-BOTTOM-MODE"
    private const val READER_UPDATE_WHEN = "B-UPDATE-WHEN"


    var mLight: Int = 0
        private set
    fun saveLight(value: Int) {
        baseMMKV.putInt(READER_LIGHT, value)
        mLight = value
    }

    var mReaderMode: Int = ComicCategories.READER_MODE_STRIPT
        private set
    fun saveReaderMode(value: Int) {
        baseMMKV.putInt(READER_MODE, value)
        mReaderMode = value
    }

    var mReaderPrefetchCount: Int = 2
        private set
    fun saveReaderPrefetchCount(value: Int) {
        baseMMKV.putInt(READER_PREFETCH_COUNT, value)
        mReaderPrefetchCount = value
    }

    var mReaderArea: Int = 1
        private set
    fun saveReaderArea(value: Int) {
        baseMMKV.putInt(READER_AREA, value)
        mReaderArea = value
    }

    var mReaderAreaAnimation: Boolean = true
        private set
    fun saveReaderAreaAnimation(value: Boolean) {
        baseMMKV.putBoolean(READER_AREA_ANIMATION, value)
        mReaderAreaAnimation = value
    }

    var mReaderScrollMode: Int = 2
        private set
    fun saveReaderScrollMode(value: Int) {
        baseMMKV.putInt(READER_SCROLL_MODE, value)
        mReaderScrollMode = value
    }

    var mReaderScrollValue: Int = 500
        private set
    fun saveReaderScrollValue(value: Int) {
        baseMMKV.putInt(READER_SCROLL_VALUE, value)
        mReaderScrollValue = value
    }

    var mReaderVolumeTopMode: Int = 0
        private set
    fun saveReaderVolumeTopMode(value: Int) {
        baseMMKV.putInt(READER_VOLUME_TOP_MODE, value)
        mReaderVolumeTopMode = value
    }

    var mReaderVolumeBottomMode: Int = 0
        private set
    fun saveReaderVolumeBottomMode(value: Int) {
        baseMMKV.putInt(READER_VOLUME_BOTTOM_MODE, value)
        mReaderVolumeBottomMode = value
    }

    var mReaderUpdateWhen: String = ""
        private set
    fun saveReaderUpdateWhen(value: String) {
        baseMMKV.putString(READER_UPDATE_WHEN, value)
        mReaderUpdateWhen = value
    }

    fun sync() {
        mLight = baseMMKV.getInt(READER_LIGHT, 100)
        mReaderMode = baseMMKV.getInt(READER_MODE, 0)
        mReaderPrefetchCount = baseMMKV.getInt(READER_PREFETCH_COUNT, 2)
        mReaderArea = baseMMKV.getInt(READER_AREA, 1)
        mReaderAreaAnimation = baseMMKV.getBoolean(READER_AREA_ANIMATION, true)
        mReaderScrollMode = baseMMKV.getInt(READER_SCROLL_MODE, 2)
        mReaderScrollValue = baseMMKV.getInt(READER_SCROLL_VALUE, 500)
        mReaderVolumeTopMode = baseMMKV.getInt(READER_VOLUME_TOP_MODE, 0)
        mReaderVolumeBottomMode = baseMMKV.getInt(READER_VOLUME_BOTTOM_MODE, 0)
        mReaderUpdateWhen = baseMMKV.getString(READER_UPDATE_WHEN, "") ?: ""
    }

}