package com.crow.mangax.tools.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.crow.base.tools.extensions.baseMMKV
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class DownloadWait { OFFLINE, WIFI }

// 默认网络交接时，旧网络迟到的丢失通知不能覆盖新网络的状态。
internal class DefaultNetworkEvents<N : Any, C : Any>(
    private val publish: (C?) -> Unit,
) {
    private var current: N? = null

    fun available(network: N) {
        current = network
    }

    fun capabilities(
        network: N,
        caps: C,
    ) {
        if (current == network) publish(caps)
    }

    fun lost(network: N) {
        if (current != network) return
        current = null
        publish(null)
    }
}

object DownloadNetwork {
    private const val WIFI = "download.wifiOnly"
    private const val CLEAN = "download.cleanTemporaryNovels"
    private val clean = MutableStateFlow(false)
    val autoClean = clean.asStateFlow()
    private const val SAVER = "download.reduceMeteredPrefetch"
    private val wifi = MutableStateFlow(false)
    private val saver = MutableStateFlow(true)
    val wifiOnly = wifi.asStateFlow()
    val saveData = saver.asStateFlow()
    private var manager: ConnectivityManager? = null

    @Volatile private var metered = false

    @Synchronized
    internal fun watch(context: Context) {
        if (manager != null) return
        val service = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        manager = service
        clean.value = baseMMKV.getBoolean(CLEAN, false)
        wifi.value = baseMMKV.getBoolean(WIFI, false)
        saver.value = baseMMKV.getBoolean(SAVER, true)
        // Android 8 起，默认网络可用后会按序回调能力。回调中同步查询可能读到切换前的网络。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val events = DefaultNetworkEvents<Network, NetworkCapabilities>(::publish)
            service.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = events.available(network)

                    override fun onLost(network: Network) = events.lost(network)

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) = events.capabilities(network, networkCapabilities)
                },
            )
        } else {
            // 旧版回调可能来自非默认网络，合并一轮变动后再从工作线程核对实际路由。
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    private var pending: Job? = null

                    private fun schedule() {
                        pending?.cancel()
                        pending =
                            DownloadTasks.scope.launch {
                                delay(200)
                                refresh()
                            }
                    }

                    override fun onAvailable(network: Network) = schedule()

                    override fun onLost(network: Network) = schedule()

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) = schedule()
                }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                service.registerDefaultNetworkCallback(callback)
            } else {
                service.registerNetworkCallback(
                    NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                    callback,
                )
            }
        }
        refresh()
    }

    fun setAutoClean(value: Boolean) {
        baseMMKV.putBoolean(CLEAN, value)
        clean.value = value
    }

    fun setWifiOnly(value: Boolean) {
        baseMMKV.putBoolean(WIFI, value)
        wifi.value = value
        refresh()
    }

    fun setSaveData(value: Boolean) {
        baseMMKV.putBoolean(SAVER, value)
        saver.value = value
    }

    @Volatile private var allowed = true

    fun canDownload(): Boolean = allowed

    fun prefetchLimit(requested: Int): Int = if (metered && saver.value) requested.coerceAtMost(1) else requested

    @Synchronized
    internal fun refresh() {
        val service = manager ?: return
        publish(service.activeNetwork?.let(service::getNetworkCapabilities))
    }

    @Synchronized
    private fun publish(caps: NetworkCapabilities?) {
        metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        val available = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val wireless = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        allowed = available && (!wifi.value || wireless)
        DownloadQueue.setNetworkWait(
            when {
                !available -> DownloadWait.OFFLINE
                wifi.value && !wireless -> DownloadWait.WIFI
                else -> null
            },
        )
    }
}
