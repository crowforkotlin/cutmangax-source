package com.crow.module_main.ui.adapter

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.IntRange
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import com.crow.base.application.app
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.setOnCheckedInterval
import com.crow.base.tools.extensions.toast
import com.crow.mangax.font.MangaXFontProvider
import com.crow.mangax.tools.extensions.MangaXThemeExt
import com.crow.module_main.model.entity.SettingContentEntity
import com.crow.module_main.model.entity.SettingSelectionEntity
import com.crow.module_main.model.entity.SettingSwitchEntity
import com.crow.module_main.model.entity.SettingTitleEntity
import com.google.android.material.divider.MaterialDivider
import com.google.android.material.materialswitch.MaterialSwitch
import com.crow.base.R as baseR
import com.crow.mangax.R as mangaR
import com.crow.module_home.R as homeR
import com.crow.module_main.R as mainR

class SettingsAdapter(
    private val onClick: (pos: Int) -> Unit,
    private val onChecked: (pos: Int, switch: MaterialSwitch) -> Unit
) : RecyclerView.Adapter<ViewHolder>() {

    companion object {
        private const val TITLE = 0
        private const val CONTENT = 1
        private const val BUTTON = 2
        private const val SELECTION = 3
    }

    data class TitleLayout(
        val mView: View,
        val mText: TextView,
        val mDiver: MaterialDivider
    )

    data class ContentLayout(
        val mView: View,
        val mImage: ImageView,
        val mText: TextView
    )

    data class SwitchLayout(
        val mView: View,
        val mImage: ImageView,
        val mText: TextView,
        val mSwitch: MaterialSwitch
    )

    data class SelectionLayout(
        val mView: View,
        val mImage: ImageView,
        val mText: TextView,
        val mValue: TextView,
        val mArrow: ImageView
    )

    inner class TitleVH(val mLayout: TitleLayout) : ViewHolder(mLayout.mView) {
        fun onBind(item: SettingTitleEntity) {
            mLayout.mText.text = item.mTitle
        }
    }

    inner class ContentVH(val mLayout: ContentLayout) : ViewHolder(mLayout.mView) {

        init {
            itemView.setClickListener {
                runCatching {
                    val position = absoluteAdapterPosition
                    if (position < getCurrentList().size && position >= 0) {
                        onClick((getItem(position) as SettingContentEntity).mID)
                    }
                }
            }
        }


        fun onBind(item: SettingContentEntity) {
            mLayout.mText.text = item.mContent
            // `mResource` is a non-null Int defaulting to 0, so the old `?: return`
            // could never fire and getDrawable(0) crashed the whole settings screen:
            //   Resources$NotFoundException: Resource ID #0x0
            // An entry without an icon is 0, not null.
            val icon = item.mResource
            if (icon == 0) {
                mLayout.mImage.isGone = true
            } else {
                mLayout.mImage.isGone = false
                mLayout.mImage.setImageDrawable(
                    runCatching { ContextCompat.getDrawable(itemView.context, icon) }.getOrNull()
                )
            }
        }
    }

    inner class SelectionVH(val mLayout: SelectionLayout) : ViewHolder(mLayout.mView) {

        init {
            itemView.setClickListener {
                runCatching {
                    val position = absoluteAdapterPosition
                    if (position < getCurrentList().size && position >= 0) {
                        onClick((getItem(position) as SettingSelectionEntity).mID)
                    }
                }
            }
        }

        fun onBind(item: SettingSelectionEntity) {
            mLayout.mText.text = item.mContent
            mLayout.mValue.text = item.mValue
            val icon = item.mResource
            if (icon == 0) {
                mLayout.mImage.isGone = true
            } else {
                mLayout.mImage.isGone = false
                mLayout.mImage.setImageDrawable(
                    runCatching { ContextCompat.getDrawable(itemView.context, icon) }.getOrNull()
                )
            }
        }
    }

    inner class SwitchVH(val mLayout: SwitchLayout) : ViewHolder(mLayout.mView) {

        init {

        }

        fun onBind(item: SettingSwitchEntity) {

            mLayout.mSwitch.setOnCheckedChangeListener(null)
            mLayout.mSwitch.isChecked = item.mEnable ?: false
            mLayout.mSwitch.setOnCheckedInterval {
                onChecked((getItem(absoluteAdapterPosition) as SettingSwitchEntity).mID, it.mType)
            }

//            mLayout.mSwitch.text = item.mContent
            mLayout.mText.text = item.mContent
            // `mResource` is a non-null Int defaulting to 0, so the old `?: return`
            // could never fire and getDrawable(0) crashed the settings screen:
            //   Resources$NotFoundException: Resource ID #0x0
            // An entry without an icon is 0, not null.
            val icon = item.mResource
            if (icon == 0) {
                mLayout.mImage.isGone = true
            } else {
                mLayout.mImage.isGone = false
                mLayout.mImage.setImageDrawable(
                    runCatching { ContextCompat.getDrawable(itemView.context, icon) }.getOrNull()
                )
            }
        }
    }

    private val mDiffCallback: DiffUtil.ItemCallback<Any> = object : DiffUtil.ItemCallback<Any>() {
        override fun areItemsTheSame(oldItem: Any, newItem: Any): Boolean {
            return when {
                oldItem is SettingTitleEntity && newItem is SettingTitleEntity -> oldItem.mID == newItem.mID
                oldItem is SettingContentEntity && newItem is SettingContentEntity -> (oldItem.mID == newItem.mID) && (oldItem.mContent == newItem.mContent)
                oldItem is SettingSwitchEntity && newItem is SettingSwitchEntity -> oldItem.mID == newItem.mID
                oldItem is SettingSelectionEntity && newItem is SettingSelectionEntity -> (oldItem.mID == newItem.mID) && (oldItem.mValue == newItem.mValue)
                else -> false
            }
        }

        override fun areContentsTheSame(oldItem: Any, newItem: Any): Boolean {
            return true
        }
    }

    private val mDiffer = AsyncListDiffer(this, mDiffCallback)

    private val mDp5 = app.resources.getDimensionPixelOffset(baseR.dimen.base_dp5)
    private val mDp10 = app.resources.getDimensionPixelOffset(baseR.dimen.base_dp10)
    private val mDp15 = app.resources.getDimensionPixelOffset(baseR.dimen.base_dp15)
    private val mDp20 = app.resources.getDimensionPixelOffset(baseR.dimen.base_dp20)
    private val mFontScale = com.crow.mangax.model.MangaXPreferencesConfig.mFontScaleSettings
    private val mSp12_5 = app.resources.getDimension(baseR.dimen.base_sp12_5) * mFontScale
    private val mSp14 = app.resources.getDimension(baseR.dimen.base_sp14) * mFontScale
    private val mGrey400 = ContextCompat.getColor(app, homeR.color.home_grey_400)


    override fun getItemCount(): Int = mDiffer.currentList.size

    override fun getItemViewType(position: Int): Int {
        return when(mDiffer.currentList[position]) {
            is SettingTitleEntity -> TITLE
            is SettingContentEntity -> CONTENT
            is SettingSwitchEntity -> BUTTON
            is SettingSelectionEntity -> SELECTION
            else -> error("parse unknow item type!")
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return when(viewType) {
            TITLE -> TitleVH(createTitle(parent.context))
            CONTENT -> ContentVH(createContent(parent.context))
            BUTTON -> SwitchVH(createSwitch(parent.context))
            SELECTION -> SelectionVH(createSelection(parent.context))
            else -> error("parse unknow item type!")
        }
    }

    override fun onBindViewHolder(vh: ViewHolder, position: Int) {
        when(vh) {
            is TitleVH -> vh.onBind(getItem(position) as SettingTitleEntity)
            is ContentVH -> vh.onBind(getItem(position) as SettingContentEntity)
            is SwitchVH -> vh.onBind(getItem(position) as SettingSwitchEntity)
            is SelectionVH -> vh.onBind(getItem(position) as SettingSelectionEntity)
        }
    }

    private fun createTitle(context: Context) : TitleLayout {
        val layoutParams: LayoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val linearLayout = LinearLayout(context)
        val textView = TextView(context)
        val diver = MaterialDivider(context)

        linearLayout.layoutParams = layoutParams
        linearLayout.orientation = LinearLayout.VERTICAL
        linearLayout.setPadding(mDp15, mDp5, mDp15, mDp5)

        textView.layoutParams = layoutParams
        textView.gravity = Gravity.CENTER_VERTICAL
        textView.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
        textView.maxLines = 2
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        textView.setPadding(mDp5, mDp10, 0, 0)
        textView.setTextColor(MangaXThemeExt.themeColor(context, com.google.android.material.R.attr.colorPrimary, ContextCompat.getColor(context, mangaR.color.mangax_primary)))

        diver.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = mDp10 }
        diver.alpha = 0.5f

        linearLayout.addView(textView)
        linearLayout.addView(diver)

        return TitleLayout(
            mView = linearLayout,
            mText = textView,
            mDiver = diver
        )
    }

    private fun createContent(context: Context) : ContentLayout {
        val layoutParams: LayoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val linearLayout = LinearLayout(context)
        val textView = TextView(context)
        val imageView = ImageView(context)

        linearLayout.layoutParams = layoutParams
        linearLayout.orientation = LinearLayout.HORIZONTAL
        linearLayout.setBackgroundResource(TypedValue().apply { app.theme.resolveAttribute(android.R.attr.selectableItemBackground, this, true) }.resourceId)
        linearLayout.setPadding(mDp15, mDp15, mDp15, mDp15)

        imageView.layoutParams = LinearLayout.LayoutParams(mDp20, mDp20).also {
            it.marginEnd = mDp20
            it.gravity = Gravity.CENTER
        }
        imageView.imageTintList = ContextCompat.getColorStateList(context, mangaR.color.mangax_color_asc)

        textView.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also {
            it.marginEnd = mDp5
            it.gravity = Gravity.CENTER
        }
        textView.gravity = Gravity.CENTER_VERTICAL
        textView.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
        textView.maxLines = 1
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        textView.setTextColor(ContextCompat.getColor(context, mangaR.color.mangax_color_asc))

        linearLayout.addView(imageView)
        linearLayout.addView(textView)

        return ContentLayout(
            mView = linearLayout,
            mImage = imageView,
            mText = textView
        )
    }

    private fun createSwitch(context: Context) : SwitchLayout {
        val layoutParams: LayoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val linearLayout = LinearLayout(context)
        val imageView = ImageView(context)
        val textView = TextView(context)
        val switch = MaterialSwitch(context)

        linearLayout.layoutParams = layoutParams
        linearLayout.orientation = LinearLayout.HORIZONTAL
        linearLayout.setPadding(mDp15, mDp15, mDp15, mDp15)

        imageView.layoutParams = LinearLayout.LayoutParams(mDp20, mDp20).also {
            it.marginEnd = mDp10
            it.gravity = Gravity.CENTER
        }
        imageView.imageTintList = ContextCompat.getColorStateList(context, mangaR.color.mangax_color_asc)
        textView.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also {
            it.marginEnd = mDp20
            it.weight = 1f
            it.gravity = Gravity.CENTER
        }
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        textView.setTextColor(ContextCompat.getColor(context, mangaR.color.mangax_color_asc))
        textView.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
        textView.maxLines = 1
        textView.ellipsize = TextUtils.TruncateAt.END
        switch.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also {
            it.gravity = Gravity.CENTER
        }
        switch.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
        switch.maxLines = 1
        switch.ellipsize = TextUtils.TruncateAt.END
        switch.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        switch.setTextColor(ContextCompat.getColor(context, mangaR.color.mangax_color_asc))

        linearLayout.addView(imageView)
        linearLayout.addView(textView)
        linearLayout.addView(switch)

        return SwitchLayout(
            mView = linearLayout,
            mImage = imageView,
            mText = textView,
            mSwitch = switch
        )
    }
    /**
     * 选择型行：图标 + 标题 + 当前值 + 箭头。
     *
     * 与内容行（[createContent]）的区别是有右侧值：用户不进二级页也能看到当前选的是什么，
     * 这与 Material 设置页的惯例一致，也减少"点进去才知道自己设过什么"的来回。
     */
    private fun createSelection(context: Context): SelectionLayout {
        val layoutParams: LayoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val linearLayout = LinearLayout(context)
        val imageView = ImageView(context)
        val textView = TextView(context)
        val valueView = TextView(context)
        val arrowView = ImageView(context)

        linearLayout.layoutParams = layoutParams
        linearLayout.orientation = LinearLayout.HORIZONTAL
        linearLayout.gravity = Gravity.CENTER_VERTICAL
        linearLayout.setBackgroundResource(TypedValue().apply { app.theme.resolveAttribute(android.R.attr.selectableItemBackground, this, true) }.resourceId)
        linearLayout.setPadding(mDp15, mDp15, mDp15, mDp15)

        imageView.layoutParams = LinearLayout.LayoutParams(mDp20, mDp20).also {
            it.marginEnd = mDp10
            it.gravity = Gravity.CENTER
        }
        imageView.imageTintList = ContextCompat.getColorStateList(context, mangaR.color.mangax_color_asc)
        imageView.visibility = View.GONE

        textView.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).also {
            it.marginEnd = mDp10
            it.gravity = Gravity.CENTER
        }
        textView.gravity = Gravity.CENTER_VERTICAL
        textView.typeface = MangaXFontProvider.viewTypeface(context, bold = true)
        textView.maxLines = 1
        textView.ellipsize = TextUtils.TruncateAt.END
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        textView.setTextColor(ContextCompat.getColor(context, mangaR.color.mangax_color_asc))

        valueView.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also {
            it.marginEnd = mDp5
            it.gravity = Gravity.CENTER
        }
        valueView.gravity = Gravity.CENTER_VERTICAL
        valueView.maxLines = 1
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_PX, mSp12_5)
        // 行尾当前值（如"初始页面 → 首页"）用最高强调色，与分区标题同级
        valueView.setTextColor(MangaXThemeExt.themeColor(context, com.google.android.material.R.attr.colorPrimary, ContextCompat.getColor(context, mangaR.color.mangax_primary)))

        arrowView.layoutParams = LinearLayout.LayoutParams(mDp15, mDp15).also { it.gravity = Gravity.CENTER }
        arrowView.setImageResource(mainR.drawable.main_ic_arrow_right_24dp)
        arrowView.imageTintList = ContextCompat.getColorStateList(context, mangaR.color.mangax_color_asc)
        arrowView.alpha = 0.55f

        linearLayout.addView(imageView)
        linearLayout.addView(textView)
        linearLayout.addView(valueView)
        linearLayout.addView(arrowView)

        return SelectionLayout(
            mView = linearLayout,
            mImage = imageView,
            mText = textView,
            mValue = valueView,
            mArrow = arrowView
        )
    }

    private fun getItem(@IntRange(from = 0) position: Int) = mDiffer.currentList[position]

    fun getCurrentList() = mDiffer.currentList

    fun submitList(contents: MutableList<Any>) = mDiffer.submitList(contents)

    /**
     * 按 ID 更新内容行。
     *
     * 旧实现按列表下标定位，插入或调整分区后会把"加入群组"的加载态画到别的行上，
     * 而且不会有任何编译期提示；改成按 ID 查，纯逻辑错误变成"找不到就不更新"。
     */
    fun updateContentById(id: Int, newContent: String): Boolean {
        val list = getCurrentList()
        val index = list.indexOfFirst { it is SettingContentEntity && it.mID == id }
        if (index < 0) return false
        val item = list[index] as SettingContentEntity
        if (item.mContent == newContent) return false
        submitList(list.toMutableList().also { it[index] = item.copy(mContent = newContent) })
        return true
    }

    /** 按 ID 更新选择行右侧的当前值。 */
    fun updateSelectionById(id: Int, newValue: String): Boolean {
        val list = getCurrentList()
        val index = list.indexOfFirst { it is SettingSelectionEntity && it.mID == id }
        if (index < 0) return false
        val item = list[index] as SettingSelectionEntity
        if (item.mValue == newValue) return false
        submitList(list.toMutableList().also { it[index] = item.copy(mValue = newValue) })
        return true
    }
}