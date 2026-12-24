package com.crow.mangax.font

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.crow.base.application.AppMessage
import com.crow.base.application.networkHint
import com.crow.mangax.model.MangaXPreferencesConfig
import com.crow.mangax.tools.signature.ConfigSignature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** 字体设置页要渲染的全部状态。 */
data class MangaXFontState(
    val catalog: List<MangaXFont> = MangaXFontCatalog.all(),
    val selectedId: String = MangaXFontCatalog.SYSTEM_ID,
    /** 已经拿到全部字重文件的字体；"跟随系统"恒在其中。 */
    val readyIds: Set<String> = setOf(MangaXFontCatalog.SYSTEM_ID),
    /** fontId 到 0f..1f 的下载进度；不在表里表示没在下载。 */
    val progress: Map<String, Float> = emptyMap(),
    /** fontId 到失败原因；重试成功后移除。 */
    val errors: Map<String, String> = emptyMap(),
)

/**
 * 字体的状态源、下载器与导入器。
 *
 * 只有一个 MutableStateFlow：设置页订阅它渲染列表，主题层订阅它拿 selectedId，
 * 进度也走同一条流 —— 拆成几条流之后，"刚下载完就选中"这种顺序问题会变得很难写。
 */
object MangaXFontRepository {
    private const val TAG = "MangaXFont"

    private val mState = MutableStateFlow(MangaXFontState())
    val state: StateFlow<MangaXFontState> = mState.asStateFlow()

    /**
     * 字体文件走独立的 OkHttpClient：不挂 API 的鉴权拦截器（字体 CDN 不认 PMXAPI 头），
     * 也不受应用内代理开关影响（那两个 MIRROR 是公网 raw 地址，代理开关只针对 API 主机）。
     */
    private val mClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val mCalls = ConcurrentHashMap<String, Call>()

    /** 清单同步互斥：启动协程与设置页可能同时触发。 */
    private val mManifestSync = Mutex()

    /** 从磁盘与偏好重建状态。启动时、进入设置页时、同步清单后、导入或删除字体后都要调。 */
    fun refresh(context: Context) {
        val app = context.applicationContext
        // 清单要连导入项一起取：只给内置清单的话，选中的导入字体在状态层里根本不存在
        val catalog = MangaXFontCatalog.all()
        val saved = MangaXPreferencesConfig.mFontFamilyId
        // 远程清单可能下架字体，或者用户删掉了某款导入字体；偏好里的 id 不在清单里时
        // 归位到「跟随系统」，否则设置页没有任何选中项，主题层还会继续找一份不存在的文件。
        val selected = catalog.firstOrNull { it.id == saved }?.id ?: MangaXFontCatalog.SYSTEM_ID
        if (selected != saved) MangaXPreferencesConfig.saveFontFamilyId(selected)
        mState.value =
            mState.value.copy(
                catalog = catalog,
                selectedId = selected,
                readyIds = MangaXFontStore.readyIds(app, catalog),
            )
    }

    /**
     * 拉取远程字体清单：先验签，再解析，最后落缓存。
     *
     * 失败一律静默（保留缓存/兜底）：字体列表不是核心功能，启动时网络不可用不该弹错误。
     * 签名与结构任何一步不过都不写入偏好，避免把一份坏清单带到下一次冷启动。
     *
     * 多入口（启动协程、设置页）可能同时触发，互斥保证只下载一份。
     */
    suspend fun syncManifest(context: Context): Boolean =
        mManifestSync.withLock {
            withContext(Dispatchers.IO) {
                val manifestBytes =
                    fetch(MangaXFontCatalog.MANIFEST_URL, MangaXFontManifest.MAX_BYTES)
                        ?: return@withContext false
                val manifestSignature =
                    signatureOf(fetch(MangaXFontCatalog.MANIFEST_SIGNATURE_URL, 1024))
                        ?: return@withContext false
                if (!ConfigSignature.verify(MangaXFontManifest.FILE_NAME, manifestBytes, manifestSignature)) {
                    Log.w(TAG, "字体配置验签失败，继续使用缓存")
                    return@withContext false
                }

                val lockBytes =
                    fetch(MangaXFontCatalog.LOCK_URL, MangaXFontManifest.MAX_LOCK_BYTES)
                        ?: return@withContext false
                val lockSignature =
                    signatureOf(fetch(MangaXFontCatalog.LOCK_SIGNATURE_URL, 1024))
                        ?: return@withContext false
                if (!ConfigSignature.verify(MangaXFontManifest.LOCK_FILE_NAME, lockBytes, lockSignature)) {
                    Log.w(TAG, "字体哈希清单验签失败，继续使用缓存")
                    return@withContext false
                }

                val manifestRaw = String(manifestBytes, Charsets.UTF_8)
                val lockRaw = String(lockBytes, Charsets.UTF_8)
                if (!MangaXFontCatalog.apply(manifestRaw, lockRaw)) {
                    Log.w(TAG, "字体配置结构不合法，继续使用缓存")
                    return@withContext false
                }
                MangaXPreferencesConfig.saveFontManifest(manifestRaw)
                MangaXPreferencesConfig.saveFontLock(lockRaw)
                MangaXFontProvider.invalidate()
                refresh(context)
                true
            }
        }

    /** 128 位十六进制文本 -> 64 字节 Ed25519 签名；长度或字符不合法返回 null。 */
    private fun signatureOf(bytes: ByteArray?): ByteArray? {
        val text = bytes?.toString(Charsets.US_ASCII)?.trim() ?: return null
        if (text.length != 128) return null
        return runCatching {
            ByteArray(64) { index -> text.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        }.getOrNull()
    }

    /**
     * 小文件直取，带字节上限。
     *
     * 清单与签名都必须完整读入后再验签，不能边下边解析；上限同时挡住被替换成
     * 大文件时的内存占用。重定向由 OkHttp 默认跟随（gitee raw → giteeusercontent）。
     */
    private fun fetch(
        url: String,
        limit: Int,
    ): ByteArray? =
        runCatching {
            mClient
                .newCall(
                    Request
                        .Builder()
                        .url(url)
                        .get()
                        .build(),
                ).execute()
                .use { response ->
                    if (!response.isSuccessful) throw IOException(AppMessage.FONT_HTTP(response.code))
                    val body = response.body
                    if (body.contentLength() > limit) throw IOException(AppMessage.FONT_LIMIT(limit))
                    val output = ByteArrayOutputStream()
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > limit) throw IOException(AppMessage.FONT_LIMIT(limit))
                            output.write(buffer, 0, count)
                        }
                    }
                    output.toByteArray()
                }
        }.getOrNull()

    /**
     * 选中一款字体。
     *
     * 文件没下齐时只更新状态、不落偏好：否则主题层会拿一个不存在的文件去加载，
     * 表现成"点了没反应"，而下一次启动还会照着这个坏 id 去加载。
     */
    fun select(
        context: Context,
        fontId: String,
    ) {
        val font = MangaXFontCatalog.findOrSystem(fontId)
        if (!MangaXFontStore.isReady(context.applicationContext, font)) return
        MangaXPreferencesConfig.saveFontFamilyId(font.id)
        MangaXFontProvider.invalidate()
        mState.value = mState.value.copy(selectedId = font.id)
    }

    /** 中止某款字体的下载。读写中的流会因为 OkHttp 抛 IOException 而结束。 */
    fun cancel(fontId: String) {
        mCalls.remove(fontId)?.cancel()
        mState.value =
            mState.value.copy(
                progress = mState.value.progress - fontId,
                errors = mState.value.errors - fontId,
            )
    }

    /**
     * 下载一款字体的全部字重文件。
     *
     * 逐个文件下到同目录的 .part 再改名：中途断网或被系统 kill 掉留下的半个文件，
     * 不会让 [MangaXFontStore.isReady] 误判成已就绪 —— 它只看长度是否大于 0。
     */
    suspend fun download(
        context: Context,
        font: MangaXFont,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (font.isSystem) return@withContext Result.success(Unit)
            val app = context.applicationContext
            val dir = MangaXFontStore.dirOf(app, font.id)
            if (!dir.exists() && !dir.mkdirs()) {
                return@withContext fail(font.id, AppMessage.FONT_DIR())
            }
            mState.value =
                mState.value.copy(
                    progress = mState.value.progress + (font.id to 0f),
                    errors = mState.value.errors - font.id,
                )
            val declared = font.declaredBytes
            var finished = 0L
            try {
                for (entry in font.files) {
                    val target = MangaXFontStore.fileOf(app, font.id, entry.fileName)
                    val part = File(target.parentFile, target.name + ".part")
                    if (part.exists()) part.delete()
                    downloadOne(font.id, entry, part, finished, declared)
                    if (entry.sha256.isNotEmpty()) {
                        val actual = sha256(part)
                        if (!actual.equals(entry.sha256, ignoreCase = true)) {
                            part.delete()
                            throw IOException(AppMessage.FONT_HASH())
                        }
                    } else {
                        Log.w(TAG, "清单未填 " + entry.fileName + " 的 sha256，跳过完整性校验")
                    }
                    if (entry.size > 0L && part.length() != entry.size) {
                        val actual = part.length()
                        part.delete()
                        throw IOException(AppMessage.FONT_SIZE())
                    }
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) throw IOException(AppMessage.FONT_WRITE())
                    finished += target.length()
                }
            } catch (t: Throwable) {
                mCalls.remove(font.id)
                return@withContext fail(font.id, t.message ?: t.javaClass.simpleName)
            }
            mCalls.remove(font.id)
            MangaXFontProvider.invalidate()
            mState.value =
                mState.value.copy(
                    readyIds = mState.value.readyIds + font.id,
                    progress = mState.value.progress - font.id,
                    errors = mState.value.errors - font.id,
                )
            Result.success(Unit)
        }

    /** 删除一款字体的文件；导入项连记录一起删。删的正好是当前选中的那款时，一并切回"跟随系统"。 */
    fun remove(
        context: Context,
        font: MangaXFont,
    ): Boolean {
        val app = context.applicationContext
        cancel(font.id)
        val deleted = MangaXFontStore.remove(app, font.id)
        // 导入项的文件删了、记录还在的话，列表里会多出一行永远点不动的字体
        if (MangaXFontImports.isImported(font.id)) MangaXFontImports.remove(font.id)
        if (MangaXPreferencesConfig.mFontFamilyId == font.id) {
            MangaXPreferencesConfig.saveFontFamilyId(MangaXFontCatalog.SYSTEM_ID)
        }
        MangaXFontProvider.invalidate()
        refresh(app)
        return deleted
    }

    /**
     * 导入一个用户自己挑的字体文件。
     *
     * 必须把字节拷进应用私有目录：SAF 给的 Uri 只在这次授权内可读，把 Uri 记下来的话，
     * 下次启动就只剩一条读不到文件的记录。
     *
     * 只认 sfnt 容器（ttf / otf / ttc），并且落地后真让系统解析一次：文件选择器交出来的东西
     * 什么都有，光看后缀会全部放进来；而解析不了的字体是在渲染那一刻才炸的，表现成
     * "选了某款字体之后一进首页就闪退"。任一步不过，就把刚写进去的目录删干净。
     *
     * 导入后不自动选中：这是列表里多了一款可选项，不是立刻全站换字；换字要用户自己点一次。
     */
    suspend fun importFont(
        context: Context,
        uri: Uri,
    ): Result<MangaXFont> =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val fileName = resolveFileName(app, uri)
            val id = MangaXFontImports.ID_PREFIX + System.currentTimeMillis().toString(36)
            val dir = MangaXFontStore.dirOf(app, id)
            val target = MangaXFontStore.fileOf(app, id, fileName)
            try {
                if (!dir.exists() && !dir.mkdirs()) throw IOException(AppMessage.FONT_DIR())
                val copied =
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IOException(AppMessage.FONT_READ())
                if (copied <= 0L) throw IOException(AppMessage.FONT_EMPTY())
                if (!looksLikeFont(target)) throw IOException(AppMessage.FONT_TYPE())
                if (runCatching { Typeface.createFromFile(target) }.getOrNull() == null) {
                    throw IOException(AppMessage.FONT_PARSE())
                }
                MangaXFontImports.add(
                    MangaXFontImport(
                        id = id,
                        name = fileName.substringBeforeLast('.', fileName).take(24),
                        fileName = fileName,
                        size = copied,
                        importedAt = System.currentTimeMillis(),
                    ),
                )
                refresh(app)
                Result.success(MangaXFontCatalog.findOrSystem(id))
            } catch (t: Throwable) {
                target.delete()
                dir.delete()
                Log.w(TAG, "导入字体失败：" + (t.message ?: t.javaClass.simpleName))
                Result.failure(IOException(t.message ?: AppMessage.FONT_IMPORT()))
            }
        }

    /**
     * 取所选文件的落盘名。
     *
     * DISPLAY_NAME 可能带路径分隔符（部分文件管理器给的是完整路径），直接拼进目录就是一次
     * 目录穿越，所以只留最后一段，再剔掉文件系统不接受的字符。
     */
    private fun resolveFileName(
        context: Context,
        uri: Uri,
    ): String {
        val raw =
            runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment
        val cleaned =
            raw
                .orEmpty()
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .filterNot { it.isISOControl() || it in "\\/:*?\"<>|" }
                .trim()
        val usable =
            cleaned.takeIf { it.isNotEmpty() && it != "." && it != ".." }
                ?: ("imported-" + System.currentTimeMillis().toString(36) + ".ttf")
        // 文件名过长在个别文件系统上会创建失败，保留尾部以带上后缀
        return if (usable.length <= 96) usable else usable.takeLast(96)
    }

    /**
     * sfnt 容器的四种开头：0x00010000（TrueType 轮廓）、OTTO（CFF 轮廓）、true、ttcf（字体集合）。
     *
     * 这一层只是粗筛，真正的判据是随后的 [Typeface.createFromFile]：后缀可以随便改，
     * 开头四字节也能伪造，但"系统能解析"造不了假。
     */
    private fun looksLikeFont(file: File): Boolean {
        if (file.length() < 4L) return false
        val head = ByteArray(4)
        file.inputStream().use { if (it.read(head) != 4) return false }
        val tag = String(head, Charsets.US_ASCII)
        if (tag == "OTTO" || tag == "true" || tag == "ttcf") return true
        return head[0].toInt() == 0x00 && head[1].toInt() == 0x01 &&
            head[2].toInt() == 0x00 && head[3].toInt() == 0x00
    }

    private fun fail(
        fontId: String,
        message: String,
    ): Result<Unit> {
        Log.w(TAG, "下载失败 " + fontId + "：" + message)
        mState.value =
            mState.value.copy(
                progress = mState.value.progress - fontId,
                errors = mState.value.errors + (fontId to message),
            )
        return Result.failure(IOException(message))
    }

    /**
     * 下载单个文件。
     *
     * 清单只发 HTTPS 绝对地址（URL 已被签名覆盖），不再拼镜像前缀：路径不是 https 直接失败，
     * 避免明文回退把字体换成中间人给的文件。进度按"已下字节 / 声明总字节"算。
     */
    private fun downloadOne(
        fontId: String,
        entry: MangaXFontFile,
        part: File,
        finished: Long,
        declared: Long,
    ) {
        if (entry.urls.isEmpty()) throw IOException(AppMessage.FONT_URL())
        var last: Throwable? = null
        for (url in entry.urls) {
            if (!url.startsWith("https://")) {
                last = IOException(AppMessage.FONT_HTTPS())
                continue
            }
            val call =
                mClient.newCall(
                    Request
                        .Builder()
                        .url(url)
                        .get()
                        .build(),
                )
            mCalls[fontId] = call
            try {
                if (part.exists()) part.delete()
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException(AppMessage.FONT_HTTP(response.code))
                    val body = response.body
                    val grandTotal = if (declared > 0L) declared else finished + body.contentLength()
                    var written = 0L
                    body.byteStream().use { input ->
                        part.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count <= 0) break
                                output.write(buffer, 0, count)
                                written += count
                                report(fontId, finished + written, grandTotal)
                            }
                        }
                    }
                    if (written <= 0L) throw IOException(AppMessage.FONT_EMPTY())
                }
                return
            } catch (t: Throwable) {
                // 半截 .part 不会让 isReady 误判，但留着会占用几十 MB，失败即清掉。
                part.delete()
                if (t is kotlinx.coroutines.CancellationException) throw t
                last = t.networkHint()?.let { IOException(it, t) } ?: t
                Log.w(TAG, "镜像失败 " + url + "：" + (t.message ?: t.javaClass.simpleName))
            }
        }
        throw IOException(last?.message ?: AppMessage.FONT_MIRRORS())
    }

    private fun report(
        fontId: String,
        done: Long,
        total: Long,
    ) {
        val value = if (total <= 0L) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
        mState.value = mState.value.copy(progress = mState.value.progress + (fontId to value))
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hex = StringBuilder(64)
        for (b in digest.digest()) {
            hex.append(Character.forDigit((b.toInt() shr 4) and 0x0F, 16))
            hex.append(Character.forDigit(b.toInt() and 0x0F, 16))
        }
        return hex.toString()
    }
}
