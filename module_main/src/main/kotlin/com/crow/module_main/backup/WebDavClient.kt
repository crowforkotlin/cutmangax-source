package com.crow.module_main.backup

import com.crow.base.application.AppMessage
import com.crow.base.tools.extensions.SecretStore
import com.crow.base.tools.extensions.baseMMKV
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

internal class WebDavHttpException(
    val code: Int,
    message: String,
) : IllegalStateException(message)

internal class WebDavMessageException(
    message: String,
) : IllegalArgumentException(message)

private const val APP_WEBDAV_URL = "A-WEBDAV-URL"
private const val APP_WEBDAV_USER = "A-WEBDAV-USER"
private const val APP_WEBDAV_PASS = "A-WEBDAV-PASS"
private const val APP_WEBDAV_FILE = "A-WEBDAV-FILE"

data class WebDavConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val remoteFileName: String = DEFAULT_REMOTE_FILE,
) {
    companion object {
        const val DEFAULT_REMOTE_FILE = "cutmangax-backup.json"
    }
}

/** 按持久化规则比较配置，密码必须逐字保留。 */
internal fun normalizeWebDavConfigForStorage(config: WebDavConfig): WebDavConfig =
    config.copy(
        serverUrl = config.serverUrl.trim(),
        username = config.username.trim(),
        remoteFileName = config.remoteFileName.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_FILE },
    )

/** WebDAV 凭据只在本机 MMKV 独立存放，不写进导出的 JSON，防止云端备份反向泄露账号密码。 */
object WebDavPrefs {
    fun load(): WebDavConfig =
        WebDavConfig(
            serverUrl = baseMMKV.getString(APP_WEBDAV_URL, "").orEmpty(),
            username = baseMMKV.getString(APP_WEBDAV_USER, "").orEmpty(),
            password = SecretStore.read(APP_WEBDAV_PASS).orEmpty(),
            remoteFileName =
                baseMMKV
                    .getString(APP_WEBDAV_FILE, WebDavConfig.DEFAULT_REMOTE_FILE)
                    .orEmpty()
                    .ifBlank { WebDavConfig.DEFAULT_REMOTE_FILE },
        )

    fun save(config: WebDavConfig) =
        synchronized(AutoBackupCloud) {
            val normalized = normalizeWebDavConfigForStorage(config)
            val previous = normalizeWebDavConfigForStorage(load())
            if (previous != normalized) {
                // 配置代际独立于密码，修改后改回也不能恢复旧任务授权。
                baseMMKV.putString(
                    "A-WEBDAV-REVISION",
                    java.util.UUID
                        .randomUUID()
                        .toString(),
                )
                AutoBackupRetry.interrupt()
            }
            baseMMKV.putString(APP_WEBDAV_URL, normalized.serverUrl)
            baseMMKV.putString(APP_WEBDAV_USER, normalized.username)
            SecretStore.save(APP_WEBDAV_PASS, normalized.password)
            baseMMKV.putString(APP_WEBDAV_FILE, normalized.remoteFileName)
        }

    fun revision(): String = baseMMKV.getString("A-WEBDAV-REVISION", "").orEmpty()
}

/**
 * 独立于主站点的 WebDAV HTTP 客户端。
 *
 * 必须单独构造 OkHttpClient 而不能复用注入的 API Client：主站拦截器会覆写 Host 并注入拷贝请求头与签名，
 * 发向个人 WebDAV 服务会泄露凭据且破坏地址路由。
 */
object WebDavClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val emptyBody = ByteArray(0).toRequestBody(null)

    private val client: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            // 备份可能包含自定义字体与背景图（Base64），体积比纯 JSON 大；上传/下载给更宽的超时。
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** 目录只接受无凭据、查询和片段的 HTTPS 地址。 */
    fun normalizeDirectoryUrl(rawUrl: String): Result<String> =
        runCatching {
            if (rawUrl.isBlank()) throw WebDavMessageException(AppMessage.DAV_REQUIRED())
            val directory = WebDavTargets.directory(rawUrl)
            (directory ?: throw WebDavMessageException(AppMessage.DAV_URL())).toString()
        }

    /** 恢复允许读取固定自动备份名，手动上传则必须与该名称隔离。 */
    fun resolveFileUrl(
        rawUrl: String,
        remoteFileName: String,
    ): Result<String> = resolveTargetUrl(rawUrl, remoteFileName, allowAutomatic = true)

    internal fun resolveManualUploadUrl(
        rawUrl: String,
        remoteFileName: String,
    ): Result<String> = resolveTargetUrl(rawUrl, remoteFileName, allowAutomatic = false)

    private fun resolveTargetUrl(
        rawUrl: String,
        remoteFileName: String,
        allowAutomatic: Boolean,
    ): Result<String> =
        runCatching {
            val url =
                WebDavTargets.directory(rawUrl) ?: throw WebDavMessageException(
                    if (rawUrl.isBlank()) AppMessage.DAV_REQUIRED() else AppMessage.DAV_URL(),
                )
            val name = WebDavTargets.fileName(remoteFileName, allowAutomatic) ?: throw WebDavMessageException(AppMessage.DAV_NAME())
            WebDavTargets.file(url, name).toString()
        }

    internal fun validateManualConfig(
        config: WebDavConfig,
        downloading: Boolean,
    ): Result<String> =
        if (downloading) {
            resolveFileUrl(config.serverUrl, config.remoteFileName)
        } else {
            resolveManualUploadUrl(config.serverUrl, config.remoteFileName)
        }

    suspend fun testConnection(config: WebDavConfig): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dirUrl = normalizeDirectoryUrl(config.serverUrl).getOrThrow()
                val propfind =
                    requestBuilder(dirUrl, config)
                        .method("PROPFIND", emptyBody)
                        .header("Depth", "0")
                        .build()
                val code =
                    client.newCall(propfind).execute().use { resp ->
                        if (resp.code != 405) return@use resp.code
                        val options =
                            requestBuilder(dirUrl, config)
                                .method("OPTIONS", null)
                                .build()
                        client.newCall(options).execute().use { it.code }
                    }
                ensureHttpOk(code, allowMultiStatus = true)
                AppMessage.DAV_CONNECTED(code)
            }
        }

    suspend fun upload(
        config: WebDavConfig,
        jsonContent: String,
    ): Result<String> = uploadBody(config, automatic = false, cancellation = null) { jsonContent.toRequestBody(jsonMediaType) }

    internal suspend fun upload(
        config: WebDavConfig,
        jsonContent: ByteArray,
        cancellation: AutoBackupCancellation,
    ): Result<String> = uploadBody(config, automatic = true, cancellation = cancellation) { jsonContent.toRequestBody(jsonMediaType) }

    private suspend fun uploadBody(
        config: WebDavConfig,
        automatic: Boolean,
        cancellation: AutoBackupCancellation?,
        body: () -> RequestBody,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dirUrl = normalizeDirectoryUrl(config.serverUrl).getOrThrow()
                val fileUrl =
                    if (!automatic) {
                        resolveManualUploadUrl(config.serverUrl, config.remoteFileName).getOrThrow()
                    } else {
                        require(config.remoteFileName == AUTO_BACKUP_CLOUD_REMOTE_FILE)
                        resolveFileUrl(config.serverUrl, AUTO_BACKUP_CLOUD_REMOTE_FILE).getOrThrow()
                    }
                // 首次使用子目录时先顺手建目录；服务端已有目录或不支持 MKCOL（405）均放行继续 PUT
                runCatching {
                    val mkcol = requestBuilder(dirUrl, config).method("MKCOL", emptyBody).build()
                    execute(mkcol, cancellation).close()
                }
                val put =
                    requestBuilder(fileUrl, config)
                        .put(body())
                        .build()
                val code = execute(put, cancellation).use { it.code }
                ensureHttpOk(code, allowMultiStatus = false)
                AppMessage.DAV_SAVED(code)
            }
        }

    suspend fun download(config: WebDavConfig): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileUrl = resolveFileUrl(config.serverUrl, config.remoteFileName).getOrThrow()
                val get = requestBuilder(fileUrl, config).get().build()
                client.newCall(get).execute().use { resp ->
                    if (resp.code == 404) throw WebDavMessageException(AppMessage.DAV_MISSING())
                    ensureHttpOk(resp.code, allowMultiStatus = false)
                    val body = resp.body
                    val text = body.byteStream().use { BackupCodec.readText(it, body.contentLength()) }
                    text.takeIf { it.isNotBlank() } ?: throw WebDavMessageException(AppMessage.DAV_EMPTY())
                }
            }
        }

    private fun requestBuilder(
        url: String,
        config: WebDavConfig,
    ): Request.Builder {
        val builder = Request.Builder().url(url)
        if (config.username.isNotBlank() || config.password.isNotEmpty()) {
            builder.header("Authorization", Credentials.basic(config.username.trim(), config.password))
        }
        return builder
    }

    private fun execute(
        request: Request,
        cancellation: AutoBackupCancellation?,
    ): okhttp3.Response {
        val call = client.newCall(request)
        if (cancellation != null && !cancellation.attach(call)) {
            call.cancel()
            throw java.io.InterruptedIOException()
        }
        return try {
            call.execute()
        } finally {
            cancellation?.detach(call)
        }
    }

    private fun ensureHttpOk(
        code: Int,
        allowMultiStatus: Boolean,
    ) {
        val ok = (code in 200..299) || (allowMultiStatus && code == 207)
        if (ok) return
        val message =
            when (code) {
                401, 403 -> AppMessage.DAV_AUTH(code)
                404 -> AppMessage.DAV_FOLDER()
                409 -> AppMessage.DAV_PARENT()
                else -> AppMessage.DAV_FAILED(code)
            }
        throw WebDavHttpException(code, message)
    }
}
