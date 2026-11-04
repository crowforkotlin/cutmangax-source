package com.crow.module_book.ui.view.comic.recyclerview

fun interface IComicPreScroll {

    fun onPreScrollListener(dx: Int, dy: Int, position: Int)
}