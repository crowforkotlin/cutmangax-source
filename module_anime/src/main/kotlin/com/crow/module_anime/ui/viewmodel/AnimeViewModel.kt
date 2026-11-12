package com.crow.module_anime.ui.viewmodel

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.util.Base64
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.error
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.module_anime.model.entity.AccountEntity
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.req.RegReq
import com.crow.module_anime.model.resp.discover.DiscoverPageResult
import com.crow.module_anime.model.resp.login.UserLoginResp
import com.crow.module_anime.model.resp.search.SearchResult
import com.crow.module_anime.model.source.DiscoverPageDataSource
import com.crow.module_anime.model.source.SearchPageDataSource
import com.crow.module_anime.network.AnimeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.net.HttpURLConnection

class AnimeViewModel(val repository: AnimeRepository) : BaseMviViewModel<AnimeIntent>() {

    var mAnimeTotalCount: Int = 0
        private set

    /**
     * 封面
     *
     * 2024-01-08 22:55:28 周一 下午
     * @author crowforkotlin
     */
    var mCover: String? = null
        private set

    /**
     * PagingFlow
     *
     * 2023-10-10 00:50:44 周二 上午
     */
    var mAnimePagerFlow: Flow<PagingData<DiscoverPageResult>>? by mutableStateOf(null)
        private set

    /**
     * SearchPageFlow
     *
     * 2023-10-10 00:50:44 周二 上午
     */
    var mSearchPageFlow: Flow<PagingData<SearchResult>>? by mutableStateOf(null)
        private set

    /**
     * 排序方式
     *
     * 2023-10-10 00:50:54 周二 上午
     */
    private var mOrder: String = "-datetime_updated"

    /**
     * 年份 不填则默认 选填 20xx
     *
     * 2023-10-10 01:52:48 周二 上午
     */
    private var mYear: String = ""

    /**
     * 是否登录
     *
     * 2023-10-15 02:31:37 周日 上午
     */
    var mIsLogin: Boolean = false
        private set

    /**
     * 用户数据
     *
     * 2023-10-15 02:40:26 周日 上午
     */
    var mAccount: AccountEntity? = null
        private set

    /**
     * 本轮初始化已经注册成功的凭据。
     *
     * 注册成功但登录失败时，重试必须复用这套凭据走登录；再调 [genReg] 会生成
     * 一个全新用户名，等于重新注册一个账号，白白多一次往返。番剧初始化慢主要
     * 就是这个原因：一次失败之后每一轮都在注册新号。
     */
    var mRegisteredUsername: String? = null
        private set

    var mRegisteredPassword: String? = null
        private set

    /** 番剧初始化是否正在进行，避免重复点击叠加多次注册。 */
    var mHotInitInFlight: Boolean = false

    init {
        viewModelScope.launch {
            toTypeEntity<AccountEntity>(DataStoreAgent.DATA_USER_RELA.asyncDecode())?.also { user ->
                mAccount = user
                user.mToken?.let { token -> MangaXPreferencesConfig.saveHotToken(token) }
            }
        }
    }

    override fun dispatcher(intent: AnimeIntent) {
        when(intent) {
            is AnimeIntent.DiscoverPageIntent -> onDiscoverPageIntent(intent)
            is AnimeIntent.PageInfoIntent -> onPageInfoIntent(intent)
            is AnimeIntent.ChapterListIntent -> onChapterListIntent(intent)
            is AnimeIntent.RegIntent -> onRegIntent(intent)
            is AnimeIntent.LoginIntent -> onLoginIntent(intent)
            is AnimeIntent.AnimeVideoIntent -> onAnimeVideoIntent(intent)
            is AnimeIntent.AnimeSiteIntent -> onAnimeSiteIntent(intent)
            is AnimeIntent.AnimeSearchIntent -> onAnimeSearchIntent(intent)
        }
    }

    private fun onAnimeSearchIntent(intent: AnimeIntent.AnimeSearchIntent) {
        mSearchPageFlow = Pager(
            config = PagingConfig(
                pageSize = 30,
                initialLoadSize = 30,
                enablePlaceholders = true
            ),
            pagingSourceFactory = {
                SearchPageDataSource { position, pageSize ->
                    flowResult(
                        repository.getSearchPage(
                            query = intent.queryString,
                            offset = position,
                            limit = pageSize
                        ), intent
                    ) { value -> intent.copy(searchResp = value.mResults) }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun onAnimeSiteIntent(intent: AnimeIntent.AnimeSiteIntent) {
        flowResult(intent, repository.getSite()) { value -> intent.copy(siteResp = value.mResults) }
    }

    private fun onAnimeVideoIntent(intent: AnimeIntent.AnimeVideoIntent) {
        flowResult(intent, repository.getVideo(intent.pathword, intent.chapterUUID)) { value ->
            intent.copy(video = value.mResults)
        }
    }

    private fun onLoginIntent(intent: AnimeIntent.LoginIntent) {
        flowResult(intent, repository.login(intent.username, intent.password)) { value ->
            if (value.mCode == HttpURLConnection.HTTP_OK) {
                mIsLogin = true
                val user = toTypeEntity<UserLoginResp>(value.mResults)
                // 拿到 token 就说明初始化完成，凭据不再需要；没拿到则保留，
                // 让下一次重试仍然用同一套凭据登录，而不是重新注册。
                if (!user?.mToken.isNullOrEmpty()) clearCredential()
                intent.copy(user = user?.also { resp -> resp.mToken?.let { MangaXPreferencesConfig.saveHotToken(it) } })
            }
            else {
                intent.copy(failureResp = (toTypeEntity(value.mResults) ?: return@flowResult intent))
            }
        }
    }

    private fun onRegIntent(intent: AnimeIntent.RegIntent) {
        flowResult(intent, repository.reg(intent.reg)) { value ->
            if (value.mCode == HttpURLConnection.HTTP_OK) {
                // 记住这套凭据：接下来的登录以及任何重试都用它，不再生成新用户名。
                mRegisteredUsername = intent.reg.mUsername
                mRegisteredPassword = intent.reg.mPassword
                intent.copy(user = (toTypeEntity(value.mResults) ?: return@flowResult intent))
            }
            else intent.copy(failureResp = (toTypeEntity(value.mResults) ?: return@flowResult intent))
        }
    }

    /** 注册与登录都结束（成功或放弃）时清掉进行中标记。 */
    fun finishHotInit() {
        mHotInitInFlight = false
    }

    /** 登录成功后凭据已完成使命，下次初始化重新走注册。 */
    private fun clearCredential() {
        mRegisteredUsername = null
        mRegisteredPassword = null
    }

    private fun onChapterListIntent(intent: AnimeIntent.ChapterListIntent) {
        flowResult(intent, repository.getAnimeChapterList(intent.pathword)) { resp ->
            intent.copy(chapters = resp.mResults)
        }
    }

    private fun onPageInfoIntent(intent: AnimeIntent.PageInfoIntent) {
        flowResult(intent, repository.getAnimeInfoPage(intent.pathword)) { resp ->
            intent.copy(info = resp.mResults.also {
                mCover = it.mCartoon.mCover
            })
        }
    }

    private fun onDiscoverPageIntent(intent: AnimeIntent.DiscoverPageIntent) {
        mAnimePagerFlow = Pager(
            config = PagingConfig(
                pageSize = 30,
                initialLoadSize = 30,
                enablePlaceholders = true
            ),
            pagingSourceFactory = {
                DiscoverPageDataSource { position, pageSize ->
                    flowResult(
                        repository.getAnimeDiscoverPage(
                            order = mOrder,
                            year = mYear,
                            offset = position,
                            limit = pageSize
                        ), intent
                    ) { value ->
                        if (mAnimeTotalCount == 0) mAnimeTotalCount = value.mResults.mTotal
                        intent.copy(pages = value.mResults)
                    }.mResults
                }
            }
        ).flow.flowOn(Dispatchers.IO).cachedIn(viewModelScope)
    }

    private fun getRange36String(): StringBuffer {
        val MAX_LENGTH = 36
        val MIN_LENGTH = 6
        val stringBuffer = StringBuffer()
        val time = System.currentTimeMillis().toString().toCharArray()
        val whichMethod = (0..1).random()
        val value = when(whichMethod) {
            0 -> {
                time.shuffle()
                time.concatToString()
            }
            1 -> time.concatToString()
            else -> error("Invalid vethod value!")
        }
        when {
            value.length > MAX_LENGTH -> repeat(MAX_LENGTH) { stringBuffer.append(value.random()) }
            value.length < MIN_LENGTH -> repeat(MAX_LENGTH) { stringBuffer.append(value.random()) }
            else -> {
                val range = MAX_LENGTH - value.length
                stringBuffer.append(value)
                repeat(range) { stringBuffer.append(value.random()) }
            }
        }
        return stringBuffer
    }

    fun getSite(index: Int): String? {
        return runCatching {
            val listOf = getSiteList()
            Base64.decode(listOf[index], Base64.DEFAULT).decodeToString()
        }
            .getOrNull()
    }

    fun getSiteList() = listOf(
        "d3d3LnJlbGFtYW5odWEuY29t",
        "bWFwaS5ob3RtYW5nYXNnLmNvbQ",
        "bWFwaS5ob3RtYW5nYXNkLmNvbQ",
        "bWFwaS5ob3RtYW5nYXNmLmNvbQ",
        "bWFwaS5lbGZnamZnaGtrLmNsdWI=",
        "bWFwaS5mZ2pmZ2hra2NlbnRlci5jbHVi",
        "bWFwaS5mZ2pmZ2hray5jbHVi"
    )

    /**
     * 可用于 API 的番剧域名，按"换域名是否真的换了 IP"排序。
     *
     * 实测 hotmangasd / hotmangasg / hotmangasf 三个域名**解析到同一个 IP**
     * （171.244.199.146，腾讯云香港），在它们之间轮换等于没换；而 elfgjfghkk 系列
     * 走 Cloudflare，是另一批 IP。所以轮换优先用 Cloudflare 那组，再退回腾讯云那组。
     *
     * 第 0 项 `www.relamanhua.com` 是漫画网页站而不是 API 后端，请求 api/v3 会拿到
     * HTML，直接排除。
     */
    private fun apiHosts(): List<String> = listOf(
        "mapi.elfgjfghkk.club",
        "mapi.fgjfghkkcenter.club",
        "mapi.fgjfghkk.club",
        "mapi.hotmangasg.com",
        "mapi.hotmangasd.com",
        "mapi.hotmangasf.com",
    )

    /** 当前正在使用的番剧域名在 [apiHosts] 里的下标。 */
    private var mHostCursor: Int = apiHosts().indexOfFirst {
        it.equals(MangaXStrings.URL.HotManga.removePrefix("https://"), ignoreCase = true)
    }.coerceAtLeast(0)

    /** 当前使用的番剧域名，供日志与诊断用。 */
    val currentHotHost: String get() = MangaXStrings.URL.HotManga.removePrefix("https://")

    /**
     * 把番剧后端切到列表里的下一个域名。
     *
     * 这几个域名指向不同机房（腾讯云 / Cloudflare），单个后端在某条网络下不可达时
     * 换一个往往就通了。重试时轮换，比死守同一个地址重试有效得多。
     *
     * @return 是否真的切换了
     */
    fun rotateHotHost(): Boolean {
        val hosts = apiHosts()
        if (hosts.size <= 1) return false
        mHostCursor = (mHostCursor + 1) % hosts.size
        val host = hosts[mHostCursor]
        MangaXStrings.URL.setHotMangaUrl(host)
        return true
    }

    fun setOrder(order: String) {
        mOrder = order
    }

    fun setYear(year: String) {
        mYear = year
    }

    fun genReg(): RegReq {
        val content = getRange36String().toString()
        return RegReq(
            mUsername = content,
            mPassword = content,
        )
    }
}