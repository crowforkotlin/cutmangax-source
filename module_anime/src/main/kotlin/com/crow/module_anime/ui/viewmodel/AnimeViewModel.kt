package com.crow.module_anime.ui.viewmodel

import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.crow.base.application.AppMessage
import com.crow.base.tools.coroutine.LatestRequest
import com.crow.base.tools.extensions.DataStoreAgent
import com.crow.base.tools.extensions.asyncDecode
import com.crow.base.tools.extensions.error
import com.crow.base.tools.extensions.toTypeEntity
import com.crow.base.tools.paging.OffsetPage
import com.crow.base.tools.paging.OffsetPagingSource
import com.crow.base.tools.paging.PagingCacheScope
import com.crow.base.ui.viewmodel.mvi.BaseMviViewModel
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.model.MangaXStrings
import com.crow.mangax.model.resp.MangaXResultResp
import com.crow.mangax.model.resp.errorText
import com.crow.module_anime.model.entity.AccountEntity
import com.crow.module_anime.model.entity.AnimeCategory
import com.crow.module_anime.model.intent.AnimeIntent
import com.crow.module_anime.model.req.RegReq
import com.crow.module_anime.model.resp.chapter.AnimeChapterResult
import com.crow.module_anime.model.resp.discover.DiscoverPageResult
import com.crow.module_anime.model.resp.info.AnimeInfoResp
import com.crow.module_anime.model.resp.login.UserLoginResp
import com.crow.module_anime.model.resp.search.SearchResult
import com.crow.module_anime.network.AnimeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection

class AnimeViewModel(
    val repository: AnimeRepository,
) : BaseMviViewModel<AnimeIntent>() {
    private val infoRequest = LatestRequest<List<String>>(viewModelScope)
    private val chapterRequest = LatestRequest<List<String>>(viewModelScope)
    private var selectedContext: List<String>? = null
    private var infoId: Any? = null
    private var chapterId: Any? = null

    fun isCurrentInfo(
        path: String,
        id: Any?,
    ): Boolean = id != null && id === infoId && selectedContext == requestContext(path)

    fun isCurrentChapters(
        path: String,
        id: Any?,
    ): Boolean = id != null && id === chapterId && selectedContext == requestContext(path)

    private fun requestContext(path: String): List<String> = listOf(path, currentHotHost, MangaXPreferencesConfig.mHotToken)

    fun hasInfoFor(path: String): Boolean = selectedContext == requestContext(path) && mInfoPathword == path

    private fun readRequest(
        request: LatestRequest<List<String>>,
        path: String,
        block: suspend () -> Unit,
    ) {
        val context = requestContext(path)
        if (selectedContext != context) {
            infoRequest.cancel()
            chapterRequest.cancel()
            infoId = null
            chapterId = null
            selectedContext = context
            mInfoPage = null
            mInfoPathword = null
            mChaptersCache = emptyList()
            chaptersLoaded = false
            mAnimeThemePaths = emptyMap()
        }
        request.launch(context) { block() }
    }

    suspend fun searchUpdateTime(pathword: String): String? {
        val response = repository.getAnimeInfoPage(pathword).first()
        if (response.mCode == 404) return null
        check(response.mCode == 200) { response.mMessage }
        return response.mResults.mCartoon.mDatetimeUpdated
    }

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

    internal var discoverQuery by mutableStateOf<AnimeDiscoverQuery?>(null)
        private set

    internal fun canReuseDiscover(fullyLoaded: Boolean): Boolean =
        discoverQuery?.canReuseFor(AnimeDiscoverQuery(mOrder, mYear, mTheme), fullyLoaded) == true

    /**
     * SearchPageFlow
     *
     * 2023-10-10 00:50:44 周二 上午
     */
    var mSearchPageFlow: Flow<PagingData<SearchResult>>? by mutableStateOf(null)
        private set

    private val mAnimeSearchScope = PagingCacheScope(viewModelScope)
    private val discoverScope = PagingCacheScope(viewModelScope)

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

    /** 类别筛选：筛选项接口返回的 path_word，空串表示"全部" */
    private var mTheme: String = ""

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
        when (intent) {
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
        mSearchPageFlow =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                pagingSourceFactory = {
                    OffsetPagingSource<SearchResult>(AppMessage.ANIME_SEARCH()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getSearchPage(
                                    query = intent.queryString,
                                    offset = position,
                                    limit = pageSize,
                                ),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.ANIME_SEARCH())
                                intent.copy(searchResp = value.mResults)
                            }
                        OffsetPage(items = result.mResults.mList, total = result.mResults.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(mAnimeSearchScope.replace())
    }

    /** 非 200 业务码不能当成空结果，抛出服务器原话让分页源落到 LoadResult.Error 显示重试。 */
    private fun requireEnvelopeOk(
        value: MangaXResultResp<*>?,
        source: String,
    ) {
        if (value == null || value.mCode != HttpURLConnection.HTTP_OK) {
            throw IllegalStateException(value?.errorText() ?: AppMessage.PAGE_EMPTY(source))
        }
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
            } else {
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
            } else {
                intent.copy(failureResp = (toTypeEntity(value.mResults) ?: return@flowResult intent))
            }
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
        readRequest(chapterRequest, intent.pathword) {
            val id = Any()
            chapterId = id
            loadChapterList(intent.copy(requestId = id))
        }
    }

    private suspend fun loadChapterList(intent: AnimeIntent.ChapterListIntent) {
        collectRequest(intent, { repository.getAnimeChapterList(intent.pathword) }) { resp ->
            requireEnvelopeOk(resp, AppMessage.ANIME_BROWSE())
            mChaptersCache = resp.mResults.mList
            chaptersLoaded = true
            intent.copy(chapters = resp.mResults)
        }
    }

    private fun onPageInfoIntent(intent: AnimeIntent.PageInfoIntent) {
        readRequest(infoRequest, intent.pathword) {
            val id = Any()
            infoId = id
            loadPageInfo(intent.copy(requestId = id))
        }
    }

    private suspend fun loadPageInfo(intent: AnimeIntent.PageInfoIntent) {
        collectRequest(intent, { repository.getAnimeInfoPage(intent.pathword) }) { resp ->
            requireEnvelopeOk(resp, AppMessage.ANIME_BROWSE())
            intent.copy(
                info =
                    resp.mResults.also {
                        mCover = it.mCartoon.mCover
                        // 记住本页题材的 path_word：详情页点标签时要带到分类结果页去
                        mInfoPathword = intent.pathword
                        mInfoPage = resp.mResults
                        mAnimeThemePaths =
                            it.mCartoon.mTheme
                                .mapNotNull { theme -> theme.mPathWord?.let { p -> theme.mName to p } }
                                .toMap()
                    },
            )
        }
    }

    private fun onDiscoverPageIntent(intent: AnimeIntent.DiscoverPageIntent) {
        // 每个分页源沿用创建时的查询条件，快速切换标签时取消旧的缓存请求。
        val order = mOrder
        val year = mYear
        val theme = mTheme
        discoverQuery = AnimeDiscoverQuery(order, year, theme)
        mAnimePagerFlow =
            Pager(
                config =
                    PagingConfig(
                        pageSize = 30,
                        initialLoadSize = 30,
                        enablePlaceholders = true,
                    ),
                initialKey = intent.initialOffset,
                pagingSourceFactory = {
                    OffsetPagingSource<DiscoverPageResult>(AppMessage.ANIME_BROWSE()) { position, pageSize ->
                        val result =
                            flowResult(
                                repository.getAnimeDiscoverPage(
                                    order = order,
                                    year = year,
                                    theme = theme,
                                    offset = position,
                                    limit = pageSize,
                                ),
                                intent,
                            ) { value ->
                                requireEnvelopeOk(value, AppMessage.ANIME_BROWSE())
                                mAnimeTotalCount = value.mResults.mTotal
                                intent.copy(pages = value.mResults)
                            }
                        OffsetPage(items = result.mResults.mList, total = result.mResults.mTotal)
                    }
                },
            ).flow.flowOn(Dispatchers.IO).cachedIn(discoverScope.replace())
    }

    private fun getRange36String(): StringBuffer {
        val maxLength = 36
        val minLength = 6
        val stringBuffer = StringBuffer()
        val time = System.currentTimeMillis().toString().toCharArray()
        val whichMethod = (0..1).random()
        val value =
            when (whichMethod) {
                0 -> {
                    time.shuffle()
                    time.concatToString()
                }
                1 -> time.concatToString()
                else -> error("Invalid vethod value!")
            }
        when {
            value.length > maxLength -> repeat(maxLength) { stringBuffer.append(value.random()) }
            value.length < minLength -> repeat(maxLength) { stringBuffer.append(value.random()) }
            else -> {
                val range = maxLength - value.length
                stringBuffer.append(value)
                repeat(range) { stringBuffer.append(value.random()) }
            }
        }
        return stringBuffer
    }

    fun getSite(index: Int): String? =
        runCatching {
            val listOf = getSiteList()
            Base64.decode(listOf[index], Base64.DEFAULT).decodeToString()
        }.getOrNull()

    fun getSiteList() =
        listOf(
            "d3d3LnJlbGFtYW5odWEuY29t",
            "bWFwaS5ob3RtYW5nYXNnLmNvbQ",
            "bWFwaS5ob3RtYW5nYXNkLmNvbQ",
            "bWFwaS5ob3RtYW5nYXNmLmNvbQ",
            "bWFwaS5lbGZnamZnaGtrLmNsdWI=",
            "bWFwaS5mZ2pmZ2hra2NlbnRlci5jbHVi",
            "bWFwaS5mZ2pmZ2hray5jbHVi",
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
    private fun apiHosts(): List<String> =
        listOf(
            "mapi.elfgjfghkk.club",
            "mapi.fgjfghkkcenter.club",
            "mapi.fgjfghkk.club",
            "mapi.hotmangasg.com",
            "mapi.hotmangasd.com",
            "mapi.hotmangasf.com",
        )

    /** 当前正在使用的番剧域名在 [apiHosts] 里的下标。 */
    private var mHostCursor: Int =
        apiHosts()
            .indexOfFirst {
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

    fun setTheme(theme: String) {
        mTheme = theme
    }

    fun setYear(year: String) {
        mYear = year
    }

    /**
     * 拉取番剧「类别」筛选项。
     *
     * 站点对漫画 / 轻小说用的是 `/api/v3/h5/filter/{comic|book}/tags`，番剧对应
     * `/api/v3/h5/filter/cartoon/tags`（已实测可用，20 项）。返回结构没有建模型，
     * 这里从 JSON 里挑出「元素都是带 name 字段的对象」的数组，按 name / path_word 组装。
     番剧类别：放 VM 里，从详情页返回时不会重新拉一遍、也不会闪一下空 chips 分类结果页当前的分页条件（theme|ordering|year）：返回本页时条件没变就不再重建分页源 */
    var mCategoryKey: String = ""

    /** 当前详情页的题材名 → path_word，供标签点击钻取 详情回包缓存：从分类页 / tag 页返回时直接复用，不必再请求一次（否则页面会闪一下重建） */
    var mInfoPathword: String? = null
    var mInfoPage: AnimeInfoResp? = null

    /** 章节列表缓存，配合 [mInfoPage] 一起复用 */
    var mChaptersCache: List<AnimeChapterResult> = emptyList()

    var chaptersLoaded: Boolean = false
        private set
    var mAnimeThemePaths: Map<String, String> = emptyMap()

    var mCategories by mutableStateOf<List<AnimeCategory>>(emptyList())
        private set

    suspend fun loadCategories(): List<AnimeCategory> {
        if (mCategories.isNotEmpty()) return mCategories
        val resp = repository.getAnimeTag(1).first()
        mCategories = parseCategories(resp.mResults)
        return mCategories
    }

    /** 从筛选项 JSON 里取出「类别」列表；结构不符时返回空表而不是抛异常 */
    private fun parseCategories(element: JsonElement?): List<AnimeCategory> {
        element ?: return emptyList()
        val arrays = ArrayList<JsonArray>()

        fun walk(node: JsonElement) {
            when (node) {
                is JsonArray -> {
                    arrays.add(node)
                    node.forEach { walk(it) }
                }
                is JsonObject -> node.values.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(element)
        val array =
            arrays.firstOrNull { list ->
                list.isNotEmpty() && list.all { it is JsonObject && (it as JsonObject)["name"] is JsonPrimitive }
            } ?: return emptyList()
        return array.map { item ->
            val obj = item as JsonObject
            AnimeCategory(
                name = obj["name"]!!.jsonPrimitive.content,
                pathWord = obj["path_word"]?.jsonPrimitive?.content.orEmpty(),
            )
        }
    }

    fun genReg(): RegReq {
        val content = getRange36String().toString()
        return RegReq(
            mUsername = content,
            mPassword = content,
        )
    }
}
