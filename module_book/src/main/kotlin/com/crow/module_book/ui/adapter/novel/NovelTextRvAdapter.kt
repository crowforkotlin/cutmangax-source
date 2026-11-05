package com.crow.module_book.ui.adapter.novel

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.crow.module_book.databinding.BookActivityNovelReaderItemBinding

/**
 * Renders one chapter as a title followed by its paragraphs.
 *
 * A novel chapter is plain text split on blank lines, so a simple list of text views
 * inside one item keeps scrolling smooth without a per-paragraph view holder.
 */
class NovelTextRvAdapter : RecyclerView.Adapter<NovelTextRvAdapter.VH>() {

    private var mTitle: String = ""
    private var mBody: String = ""

    fun submit(title: String, paragraphs: List<String>) {
        mTitle = title
        // Indent every paragraph so the text reads like a printed novel.
        mBody = paragraphs.joinToString("\n\n") { "\u3000\u3000$it" }
        notifyDataSetChanged()
    }

    inner class VH(val binding: BookActivityNovelReaderItemBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(BookActivityNovelReaderItemBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        ))

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.binding.title.text = mTitle
        holder.binding.body.text = mBody
    }

    override fun getItemCount(): Int = if (mBody.isEmpty()) 0 else 1
}
