package com.crow.module_home.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import com.crow.base.tools.extensions.BASE_ANIM_300L
import com.crow.base.tools.extensions.animateFadeIn
import com.crow.base.tools.extensions.animateFadeOutInVisibility
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.notNull
import com.crow.base.tools.extensions.onCollect
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.extensions.toast
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.view.BaseErrorViewStub
import com.crow.base.ui.view.baseErrorViewStub
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.language.MangaXChineseConverter
import com.crow.module_home.databinding.HomeFragmentTopicBinding
import com.crow.module_home.model.intent.TopicIntent
import com.crow.module_home.model.resp.homepage.Topices
import com.crow.module_home.ui.adapter.TopicListAdapter
import com.crow.module_home.ui.viewmodel.TopicViewModel
import kotlinx.coroutines.delay
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR

/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Package: com.crow.module_home.ui.fragment
 * @Time: 2023/10/29 14:46
 * @Author: CrowForKotlin
 * @Description: TopicFragment
 * @formatter:on
 **************************/
class TopicFragment : BaseMviFragment<HomeFragmentTopicBinding>() {

    /**
     * 主题内容
     *
     * 2023-10-29 16:01:28 周日 下午
     * @author crowforkotlin
     */
    private lateinit var mTopic: Topices

    /**
     * 直接共享使用主页VM即可 数据量不多
     *
     * 2023-10-29 16:01:10 周日 下午
     * @author crowforkotlin
     */
    private val mVm by viewModel<TopicViewModel>()

    /**
     * Topic Rv Adapter
     *
     * 2023-11-01 00:09:12 周三 上午
     * @author crowforkotlin
     */
    private var mAdapter: TopicListAdapter? = null

    /**
     * Error ViewStub
     *
     * 2023-11-01 00:23:39 周三 上午
     * @author crowforkotlin
     */
    private var mError: BaseErrorViewStub? = null
    private var mExited: Boolean = false

    /**
     * 获取VB
     *
     * 2023-10-29 16:02:22 周日 下午
     * @author crowforkotlin
     */
    override fun getViewBinding(inflater: LayoutInflater) = HomeFragmentTopicBinding.inflate(layoutInflater)

    /**
     * Lifecycle onCreate Init mTopic
     *
     * 2023-10-29 15:51:14 周日 下午
     * @author crowforkotlin
     */
    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        // Init mTopic, otherwise exit fragment
        runCatching { mTopic = toTypeEntity<Topices>(arguments?.getString(MangaXStrings.VALUE)) ?: error("topic is null!") }
            .onFailure {
                mExited = true
                toast(getString(mangaR.string.mangax_unknow_error))
                navigateBack()
            }
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        takeIf { !mExited } ?: return
        super.onViewCreated(view, savedInstanceState)
    }

    /**
     * Lifecycle DestroyView
     *
     * 2023-11-01 01:34:41 周三 上午
     * @author crowforkotlin
     */
    override fun onDestroyView() {
        super.onDestroyView()
        mError = null
        mAdapter = null
    }

    override fun initData(savedInstanceState: Bundle?) {
        mVm.input(TopicIntent.GetTopicInfo(mTopic.mPathWord))
        mVm.input(TopicIntent.GetTopic(mTopic.mPathWord)) {
            mVm.mTopicFlowPage?.onCollect(this@TopicFragment) { mAdapter?.submitData(it) }
        }
    }

    /**
     * 初始化观察者
     *
     * 2023-10-29 16:01:56 周日 下午
     * @author crowforkotlin
     */
    override fun initObserver(saveInstanceState: Bundle?) {
        mVm.onOutput { intent ->
            when(intent) {
                is TopicIntent.GetTopic -> {
                    intent.mViewState
                        .doOnError { _, _ ->
                            mBinding.refresh.finishRefresh()
                            if (mError?.isGone() == true) mError?.loadLayout(visible = true, animation = true)
                            if (mBinding.list.isVisible)  mBinding.list.animateFadeOutInVisibility()
                        }
                        .doOnSuccess {
                            mBinding.refresh.finishRefresh()
                            intent.topicResp.notNull {
                                if (mError?.isVisible() == true) mError?.loadLayout(visible = false, animation = true)
                                if (mBinding.list.isInvisible)  mBinding.list.animateFadeIn()
                            }
                        }
                }
                is TopicIntent.GetTopicInfo -> {
                    intent.mViewState
                        .doOnSuccess {
                            val brief = intent.result?.let { element ->
                                runCatching { element.jsonObject["brief"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                            }.orEmpty()
                            if (brief.isEmpty()) return@doOnSuccess
                            if (mBinding.headerText.text.isNullOrEmpty()) {
                                viewLifecycleScope {
                                    mBinding.headerText.text = MangaXChineseConverter.convert(brief)
                                    val transition = TransitionSet()
                                        .setDuration(BASE_ANIM_300L)
                                        .addTransition(ChangeBounds())
                                        .addTransition(Fade().addTarget(mBinding.baseHeader))
                                    TransitionManager.beginDelayedTransition(mBinding.root, transition)
                                    mBinding.baseHeader.isVisible = true
                                }
                            }
                        }
                }
            }
        }
    }

    /**
     * 初始化视图
     *
     * 2023-10-29 16:02:07 周日 下午
     * @author crowforkotlin
     */
    override fun initView(savedInstanceState: Bundle?) {

        // 沉浸式
        immersionRoot()

        // 刷新动画
        mBinding.refresh.autoRefreshAnimationOnly()

        // init topbar
        if (::mTopic.isInitialized) {
            mBinding.topbar.title =  "${mTopic.mJournal} ${mTopic.mPeriod}"
            mBinding.topbar.subtitle = mTopic.mDatetimeCreated
        }

        viewLifecycleScope {
            delay(3000)
            mBinding.refresh.finishRefresh()
        }

        // 初始化ErrorViewStub
        mError = baseErrorViewStub(mBinding.error, viewLifecycleOwner.lifecycle) { mBinding.refresh.autoRefresh() }

        // 设置刷新时不允许列表滚动
        mBinding.refresh.setDisableContentWhenRefresh(true)

        // 初始化Rv适配器
        mBinding.list.adapter = TopicListAdapter(viewLifecycleOwner.lifecycleScope) { name, pathword -> navigateComicInfo(name, pathword) }.also { mAdapter = it }

    }

    /**
     * 初始化事件
     *
     * 2023-11-01 01:23:07 周三 上午
     * @author crowforkotlin
     */
    override fun initListener() {

        // 返回
        mBinding.topbar.navigateIconClickGap { navigateBack() }

        // 刷新
        mBinding.refresh.setOnRefreshListener { _ ->
            mAdapter?.refresh()
            mVm.input(TopicIntent.GetTopicInfo(mTopic.mPathWord))
        }
    }

    /**
     * 导航
     *
     * 2023-10-04 17:00:33 周三 下午
     */
    private fun navigateComicInfo(name: String, pathword: String) {
        findNavController().navigate(
            resId = mangaR.id.appComicInfoFragment,
            args = bundleOf(MangaXStrings.NAME to name, MangaXStrings.PATH_WORD to pathword),
            navOptions = buildDefaultNavOption()
        )
    }
}

/*
{
  "title": "下一部人氣漫畫大賞2024(下) 必看熱門漫畫推薦第27期",
  "series": {
    "name": "copy熱門漫畫專題",
    "color": "light-green",
    "path_word": "remenmanhua-topic"
  },
  "journal": "2024",
  "cover": "https://s3.mangafunb.fun/topic/cover/remenmanhua202409/17275318601317.jpg.372x100.jpg",
  "period": "第27期",
  "brief": "本期必看熱門漫畫推薦為“下一部人氣漫畫大賞2024”網絡漫畫（web漫畫）類別獲獎作品的前20名。下一部人氣漫畫大賞分為紙媒漫畫及網絡漫畫，網絡漫畫類別評獎範圍是以網絡為主要刊登媒體、不超過5卷或2023年後開始連載的漫畫作品，由讀者推薦及票選出“下一部能大火出實體漫畫書的漫畫作品”。未收錄：3位：Vtuber草村しげみ，5位：サチ録～サチの黙示録～，6位：她爱上渣男的理由，8位：喜欢暴食的望月小姐，13位：年齢を詐称してるVtuber，15位：ニンゲンの飼い方，17位：嗚呼、たぬきはもうだめです。",
  "intro": "本期必看熱門漫畫推薦為“下一部人氣漫畫大賞2024”網絡漫畫（web漫畫）類別獲獎作品的前20名。下一部人氣漫畫大賞分為紙媒漫畫及網絡漫畫，網絡漫畫類別評獎範圍是以網絡為主要刊登媒體、不超過5卷或2023年後開始連載的漫畫作品，由讀者推薦及票選出“下一部能大火出實體漫畫書的漫畫作品”。未收錄：3位：Vtuber草村しげみ，5位：サチ録～サチの黙示録～，6位：她爱上渣男的理由，8位：喜欢暴食的望月小姐，13位：年齢を詐称してるVtuber，15位：ニンゲンの飼い方，17位：嗚呼、たぬきはもうだめです。",
  "type": "1.0",
  "ticket_pay": 0,
  "ticket_total": 0,
  "path": null,
  "path_word": "remenmanhua202409",
  "version": "2.0",
  "datetime_created": "2024-09-14",
  "last": {
    "path_word": "remenmanhua202408",
    "title": "下一部人氣漫畫大賞2024(上) 必看熱門漫畫推薦第26期"
  },
  "is_buy": false,
  "is_login": false
}
* */
