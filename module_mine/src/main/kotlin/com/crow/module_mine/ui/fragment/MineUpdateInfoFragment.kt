package com.crow.module_mine.ui.fragment

import android.os.Bundle
import android.view.LayoutInflater
import androidx.navigation.fragment.findNavController
import com.crow.base.tools.extensions.buildDefaultNavOption
import com.crow.base.tools.extensions.globalViewModel
import com.crow.base.tools.extensions.log
import com.crow.base.tools.extensions.navigateIconClickGap
import com.crow.base.tools.extensions.setClickListener
import com.crow.base.tools.extensions.showSnackBar
import com.crow.base.tools.extensions.toast
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncEncode
import com.crow.mangax.database.appMangaXDatabase
import com.crow.base.tools.extensions.toJson
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.crow.base.ui.fragment.BaseMviFragment
import com.crow.base.ui.viewmodel.doOnError
import com.crow.base.ui.viewmodel.doOnLoading
import com.crow.base.ui.viewmodel.doOnSuccess
import com.crow.mangax.tools.extensions.loadIcon
import com.crow.mangax.tools.extensions.navigateBack
import com.crow.mangax.tools.extensions.processTokenError
import com.crow.mangax.ui.viewmodel.MangaXViewModel
import com.crow.module_mine.R
import com.crow.module_mine.databinding.MineFragmentInfoBinding
import com.crow.module_mine.databinding.MineFragmentInfoItemBinding
import com.crow.module_mine.databinding.MineFragmentInfoItemTopBinding
import com.crow.module_mine.model.MineIntent
import com.crow.module_mine.ui.viewmodel.MineViewModel
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.crow.mangax.R as mangaR


/*************************
 * @Machine: RedmiBook Pro 15 Win11
 * @Path: module_user/src/main/kotlin/com/crow/module_user/ui/fragment
 * @Time: 2023/3/20 23:02
 * @Author: CrowForKotlin
 * @Description: UserInfoFragment
 * @formatter:on
 **************************/
class MineUpdateInfoFragment : BaseMviFragment<MineFragmentInfoBinding>() {

    private val mMineVm by viewModel<MineViewModel>()
    private val mMangaXVm by globalViewModel<MangaXViewModel>()

    private var mBindingItem: MineFragmentInfoItemBinding? = null

    private fun getBindingItemTop(): MineFragmentInfoItemTopBinding {
        return MineFragmentInfoItemTopBinding.bind(mBinding.root)
    }
    private fun getBindingItem(): MineFragmentInfoItemBinding {
        if (mBindingItem == null) {
            mBindingItem = MineFragmentInfoItemBinding.bind(mBinding.root)
        }
        return mBindingItem!!
    }

    private fun exitAccount() {
        viewLifecycleScope {
            mMangaXVm.clearAccountCacheData()
            mBinding.root.showSnackBar(getString(R.string.mine_exit_success))
            navigateBack()
        }
    }

    override fun getViewBinding(inflater: LayoutInflater) = MineFragmentInfoBinding.inflate(inflater)

    override fun initView(savedInstanceState: Bundle?) {

        // 设置 内边距属性 实现沉浸式效果
        immersionRoot()

        mBinding.account.text = getString(R.string.mine_username, "")
        mBinding.nickname.text = getString(R.string.mine_nickname, "")
        mBinding.createtime.text = getString(R.string.mine_datetime_created, "")
        mBinding.gender.text = getString(R.string.mine_gender, "")
    }

    override fun initListener() {

        mBinding.toolbar.navigateIconClickGap { navigateBack() }

        // 头像 点击事件
        mBinding.userUpdateInfoIcon.setClickListener { findNavController().navigate("IconFragment", buildDefaultNavOption()) }

        // 退出账号 点击事件
         mBinding.exitAccount.setClickListener { exitAccount() }

        mBinding.refresh.setOnRefreshListener { mMineVm.input(MineIntent.GetAccountUpdateInfo()) }
    }

    override fun initObserver(saveInstanceState: Bundle?) {

        viewLifecycleScope {
            mMangaXVm.mAccount.collectLatest { account ->
                loadIcon(account?.mIcon, resources.getDimension(com.crow.base.R.dimen.base_dp24)) {
                    mBinding.userUpdateInfoIcon.setImageDrawable(it)
                    account?.apply {
                        mBinding.account.text = getString(R.string.mine_username, mUsername)
                        mBinding.nickname.text = getString(R.string.mine_nickname, mNickname)
                        mBinding.createtime.text = getString(R.string.mine_datetime_created, mMineVm.getDate(mCreateDate))
                    }
                }
            }
        }

        mMineVm.onOutput { intent ->
            if (intent is MineIntent.GetAccountUpdateInfo) {
                intent.mViewState
                    .doOnLoading { mBinding.refresh.autoRefreshAnimationOnly() }
                    .doOnError { code, msg ->
                        mBinding.refresh.finishRefresh(500)
                        mBinding.root.processTokenError(code, msg,
                            onCancel =  { exitAccount() },
                            onConfirm = { exitAccount() }
                        )
                    }
                    .doOnSuccess {
                        mBinding.refresh.finishRefresh(500)
                        val response = intent.resp
                        if (response == null) {
                            toast(getString(mangaR.string.mangax_unknow_error))
                        } else {
                            val info = response.mInfo
                            mBinding.account.text = getString(R.string.mine_username, info?.mUsername.orEmpty())
                            mBinding.nickname.text = getString(R.string.mine_nickname, info?.mNickname.orEmpty())
                            mBinding.gender.text = getString(R.string.mine_gender, info?.mGender?.mDisplay.orEmpty())
                            // 数据库已在数据层更新；同步内存与 DataStore，页面内与重启后都能拿到新头像。
                            syncAccountToMemory()
                        }
                    }
            }
        }
    }

    /**
     * 把数据库里的最新账号同步到内存状态与 DataStore。
     *
     * MangaXViewModel.mAccount 是 StateFlow，界面靠它渲染头像与昵称；
     * DataStore 决定下次启动读到的值。两处都要更新，否则页面内与重启后表现不一致。
     */
    private fun syncAccountToMemory() {
        viewLifecycleScope {
            val account = withContext(Dispatchers.IO) {
                MangaXPreferencesConfig.mCopyName.takeIf { it.isNotEmpty() }?.let {
                    appMangaXDatabase.mMineDao.findAccount(it)
                }
            } ?: return@viewLifecycleScope
            mMangaXVm.updateAccount(account)
            withContext(Dispatchers.IO) {
                DataStoreAgent.DATA_USER.asyncEncode(toJson(account))
            }
        }
    }

    override fun initData(savedInstanceState: Bundle?) {
        mMineVm.input(MineIntent.GetAccountUpdateInfo())
        // 进入页面即刷新一次：MangaXViewModel 的 mAccount 只在登录与读本地时赋值，
        // 不在这里把接口结果同步回去，改过头像的用户会一直看到旧图。
    }
}
