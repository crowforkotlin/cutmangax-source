package com.crow.mangax.model.factory

/**
 * ● Interface MangaX Factory
 *
 * ● 2024/11/17 11:49
 * @author crowforkotlin
 * @formatter:on
 */
interface IMangaXFactory<T, R> {

    val mValue: T

    fun transform() : R
}