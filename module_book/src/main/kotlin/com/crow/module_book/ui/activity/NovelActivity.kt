package com.crow.module_book.ui.activity

import android.os.Bundle
import androidx.fragment.app.commitNow
import com.crow.base.ui.activity.BaseMviActivity
import com.crow.mangax.model.MangaXStrings
import com.crow.module_book.R
import com.crow.module_book.databinding.BookActivityNovelBinding
import com.crow.module_book.ui.fragment.novel.NovelInfoFragment
import androidx.core.os.bundleOf

/**
 * Hosts the novel detail screen.
 *
 * The detail is a [com.crow.module_book.ui.fragment.BookInfoFragment], and two ways of
 * reaching it through the nav graph fail:
 *
 *   * as a destination of the activity graph, `navigate()` returns without changing
 *     the screen, because the caller sits in the nested fragment graph;
 *   * hosted by a launcher destination, the navigator tears the host down again.
 *
 * Opening it as an ordinary screen avoids the graph entirely — the same approach the
 * novel reader already uses.
 */
class NovelActivity : BaseMviActivity<BookActivityNovelBinding>() {

    override fun getViewBinding(): BookActivityNovelBinding =
        BookActivityNovelBinding.inflate(layoutInflater)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val pathWord = intent.getStringExtra(MangaXStrings.PATH_WORD).orEmpty()
            if (pathWord.isEmpty()) {
                finish()
                return
            }
            val name = intent.getStringExtra(MangaXStrings.NAME).orEmpty()
            supportFragmentManager.commitNow {
                replace(R.id.novel_host, NovelInfoFragment().apply {
                    arguments = bundleOf(
                        MangaXStrings.PATH_WORD to pathWord,
                        MangaXStrings.NAME to name
                    )
                })
            }
        }
    }
}
