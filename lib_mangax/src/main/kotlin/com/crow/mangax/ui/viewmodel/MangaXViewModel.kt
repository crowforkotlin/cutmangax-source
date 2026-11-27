package com.crow.mangax.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.asyncRemove
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.entity.MangaXMineAccountEntity
import com.crow.mangax.database.appMangaXDatabase
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MangaXViewModel : BaseMviViewModel<BaseMviIntent>() {

    // 粘性
    private var _mAccount = MutableStateFlow<MangaXMineAccountEntity?>(null)
    val mAccount: StateFlow<MangaXMineAccountEntity?> get() = _mAccount

    private val _mEvent: MutableSharedFlow<Pair<Int, Any?>> = MutableSharedFlow()
    val mEvent: SharedFlow<Pair<Int, Any?>> get() = _mEvent

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val account = toTypeEntity<MangaXMineAccountEntity>(DataStoreAgent.DATA_USER.asyncDecode())
            MangaXPreferencesConfig.saveCopyToken(account?.mToken ?: "")
            MangaXPreferencesConfig.saveCopyName(account?.mUsername ?: "")
            _mAccount.value = account
        }
    }

    /**
     * 重新读取本地账号并同步到 [mAccount]。
     *
     * 登录 / 退出登录改的是 DataStore 与偏好；只改那两处时，AppRoot 手里的
     * MangaXViewModel 收不到新值，顶栏头像与书架登录态都会停在旧状态。
     * 外壳在回到一级页面时调用它重新同步。
     */
    fun reloadAccount() {
        viewModelScope.launch(Dispatchers.IO) {
            // 优先读数据库里的账号：登录成功只把账号写进 copymanga_account_table，
            // DataStore 里的那份要等"个人信息"页拉过一次才更新——这正是头像迟迟不出现的原因
            val fromDb = runCatching {
                appMangaXDatabase.mMineDao.findAccount(MangaXPreferencesConfig.mCopyName)
            }.getOrNull()
            val account = fromDb ?: toTypeEntity<MangaXMineAccountEntity>(DataStoreAgent.DATA_USER.asyncDecode())
            MangaXPreferencesConfig.saveCopyToken(account?.mToken ?: "")
            MangaXPreferencesConfig.saveCopyName(account?.mUsername ?: "")
            withContext(Dispatchers.Main) { _mAccount.value = account }
        }
    }
    fun sendEvent(eventId: Int, value: Any? = null) {
        viewModelScope.launch { _mEvent.emit(eventId to value) }
    }

    fun updateAccount(account: MangaXMineAccountEntity) {
        MangaXPreferencesConfig.saveCopyToken(account.mToken)
        MangaXPreferencesConfig.saveCopyName(account.mUsername)
        _mAccount.value = account
    }

    /**
     * 登录后清空旧的本机阅读进度表（漫画页级表 + 漫画/轻小说章表），
     * 让详情页「继续阅读」与书架 NEW 角标立即以新账号的服务端记录为准。
     */
    fun clearLocalReadingProgressOnLogin() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                appMangaXDatabase.mComicDao.clearAllComic()
                appMangaXDatabase.mChapterDao.clearByType(1)
                appMangaXDatabase.mChapterDao.clearByType(2)
            }
        }
    }

    fun asyncClearAccountCacheData() {
        viewModelScope.launch(Dispatchers.IO) {
            DataStoreAgent.DATA_USER.asyncRemove()
            withContext(Dispatchers.Main) {
                MangaXPreferencesConfig.saveCopyToken("")
                MangaXPreferencesConfig.saveCopyName("")
                _mAccount.value = null
            }
        }
    }

    suspend fun clearAccountCacheData() {
        DataStoreAgent.DATA_USER.asyncRemove()
        withContext(Dispatchers.Main) {
            MangaXPreferencesConfig.saveCopyToken("")
            MangaXPreferencesConfig.saveCopyName("")
            _mAccount.value = null
        }
    }
}