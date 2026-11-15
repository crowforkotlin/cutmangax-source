package com.crow.mangax.font

import android.content.Context
import android.util.Log
import com.crow.mangax.model.MangaXPreferencesConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** 字体设置页要渲染的全部状态。 */
data class MangaXFontState(
    val catalog: List<MangaXFont> = MangaXFontCatalog.FONTS,
    val selectedId: String = MangaXFontCatalog.SYSTEM_ID,
    /** 已经拿到全部字重文件的字体；"跟随系统"恒在其中。 */
    val readyIds: Set<String> = setOf(MangaXFontCatalog.SYSTEM_ID),
    /** fontId 到 0f..1f 的下载进度；不在表里表示没在下载。 */
    val progress: Map<String, Float> = emptyMap(),
    /** fontId 到失败原因；重试成功后移除。 */
    val errors: Map<String, String> = emptyMap(),
)

/**
 * 字体的状态源与下载器。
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
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val mCalls = ConcurrentHashMap<String, Call>()

    /** 从磁盘与偏好重建状态。启动时、进入设置页时、删除字体后都要调。 */
    fun refresh(context: Context) {
        val app = context.applicationContext
        mState.value = mState.value.copy(
            catalog = MangaXFontCatalog.FONTS,
            selectedId = MangaXPreferencesConfig.mFontFamilyId,
            readyIds = MangaXFontStore.readyIds(app, MangaXFontCatalog.FONTS),
        )
    }

    /**
     * 选中一款字体。
     *
     * 文件没下齐时只更新状态、不落偏好：否则主题层会拿一个不存在的文件去加载，
     * 表现成"点了没反应"，而下一次启动还会照着这个坏 id 去加载。
     */
    fun select(context: Context, fontId: String) {
        val font = MangaXFontCatalog.findOrSystem(fontId)
        if (!MangaXFontStore.isReady(context.applicationContext, font)) return
        MangaXPreferencesConfig.saveFontFamilyId(font.id)
        MangaXFontProvider.invalidate()
        mState.value = mState.value.copy(selectedId = font.id)
    }

    /** 中止某款字体的下载。读写中的流会因为 OkHttp 抛 IOException 而结束。 */
    fun cancel(fontId: String) {
        mCalls.remove(fontId)?.cancel()
        mState.value = mState.value.copy(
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
    suspend fun download(context: Context, font: MangaXFont): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (font.isSystem) return@withContext Result.success(Unit)
            val app = context.applicationContext
            val dir = MangaXFontStore.dirOf(app, font.id)
            if (!dir.exists() && !dir.mkdirs()) {
                return@withContext fail(font.id, "无法创建字体目录：" + dir.absolutePath)
            }
            mState.value = mState.value.copy(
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
                            throw IOException(entry.fileName + " 校验失败：期望 " + entry.sha256 + "，实际 " + actual)
                        }
                    } else {
                        Log.w(TAG, "清单未填 " + entry.fileName + " 的 sha256，跳过完整性校验")
                    }
                    if (entry.size > 0L && part.length() != entry.size) {
                        val actual = part.length()
                        part.delete()
                        throw IOException(entry.fileName + " 长度不符：期望 " + entry.size + "，实际 " + actual)
                    }
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) throw IOException("无法重命名 " + part.absolutePath)
                    finished += target.length()
                }
            } catch (t: Throwable) {
                mCalls.remove(font.id)
                return@withContext fail(font.id, t.message ?: t.javaClass.simpleName)
            }
            mCalls.remove(font.id)
            MangaXFontProvider.invalidate()
            mState.value = mState.value.copy(
                readyIds = mState.value.readyIds + font.id,
                progress = mState.value.progress - font.id,
                errors = mState.value.errors - font.id,
            )
            Result.success(Unit)
        }

    /** 删除一款字体的文件。删的正好是当前选中的那款时，一并切回"跟随系统"。 */
    fun remove(context: Context, font: MangaXFont): Boolean {
        val app = context.applicationContext
        cancel(font.id)
        val deleted = MangaXFontStore.remove(app, font.id)
        if (MangaXPreferencesConfig.mFontFamilyId == font.id) {
            MangaXPreferencesConfig.saveFontFamilyId(MangaXFontCatalog.SYSTEM_ID)
        }
        MangaXFontProvider.invalidate()
        refresh(app)
        return deleted
    }

    private fun fail(fontId: String, message: String): Result<Unit> {
        Log.w(TAG, "下载失败 " + fontId + "：" + message)
        mState.value = mState.value.copy(
            progress = mState.value.progress - fontId,
            errors = mState.value.errors + (fontId to message),
        )
        return Result.failure(IOException(message))
    }

    /**
     * 下载单个文件：裸路径按 [MangaXFontCatalog.MIRRORS] 顺序回退，完整地址直连。
     * 进度按"已下字节 / 声明总字节"算。
     */
    private fun downloadOne(fontId: String, entry: MangaXFontFile, part: File, finished: Long, declared: Long) {
        val urls = if (entry.path.startsWith("http://") || entry.path.startsWith("https://")) {
            listOf(entry.path)
        } else {
            MangaXFontCatalog.MIRRORS.map { it + entry.path }
        }
        var last: Throwable? = null
        for (url in urls) {
            val call = mClient.newCall(Request.Builder().url(url).get().build())
            mCalls[fontId] = call
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException(url + " 返回 HTTP " + response.code)
                    val body = response.body ?: throw IOException(url + " 响应体为空")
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
                    if (written <= 0L) throw IOException(url + " 下到 0 字节")
                    return
                }
            } catch (t: Throwable) {
                last = t
                if (part.exists()) part.delete()
                Log.w(TAG, "镜像失败 " + url + "：" + (t.message ?: t.javaClass.simpleName))
            }
        }
        throw IOException(last?.message ?: "全部地址都下载失败")
    }

    private fun report(fontId: String, done: Long, total: Long) {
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
