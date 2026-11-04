package com.crow.mangax.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.asyncRemove
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviIntent
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.database.entity.MangaXMineAccountEntity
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

    fun sendEvent(eventId: Int, value: Any? = null) {
        viewModelScope.launch { _mEvent.emit(eventId to value) }
    }

    fun updateAccount(account: MangaXMineAccountEntity) {
        MangaXPreferencesConfig.saveCopyToken(account.mToken)
        MangaXPreferencesConfig.saveCopyName(account.mUsername)
        _mAccount.value = account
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