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

// VPN 的能力可能比实际链路晚消失。只观察可联网的非 VPN 网络，不改变应用的默认路由。
internal class DownloadRoutes<N : Any> {
    private val upstreams = mutableMapOf<N, Boolean>()
    private var generation = 0L
    private val connection = MutableStateFlow<Long?>(generation)
    val activeConnection = connection.asStateFlow()

    fun update(
        network: N,
        wifi: Boolean?,
    ) {
        if (wifi == null) upstreams.remove(network) else upstreams[network] = wifi
    }

    fun evaluate(
        internet: Boolean,
        vpn: Boolean,
        wireless: Boolean,
        wifiOnly: Boolean,
    ): DownloadWait? {
        val wait =
            when {
                !internet || (vpn && upstreams.isEmpty()) -> DownloadWait.OFFLINE
                wifiOnly && (!wireless || (vpn && !upstreams.containsValue(true))) -> DownloadWait.WIFI
                else -> null
            }
        // 只在真正离线后递增。切换下载偏好或重复的能力回调不应触发书架重试。
        if (wait == DownloadWait.OFFLINE) {
            connection.value = null
        } else if (connection.value == null) {
            connection.value = ++generation
        }
        return wait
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
    private var current: NetworkCapabilities? = null
    private val routes = DownloadRoutes<Network>()
    private var observingUpstreams = false
    val activeConnection = routes.activeConnection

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
        observingUpstreams = observeUpstreams(service)
        refresh()
    }

    private fun observeUpstreams(service: ConnectivityManager): Boolean {
        val request =
            NetworkRequest
                .Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    // 旧系统不保证首次能力回调，先按非 Wi-Fi 链路处理。
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) updateUpstream(network, false)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) = updateUpstream(network, networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))

                override fun onLost(network: Network) = updateUpstream(network, null)
            }
        return try {
            service.registerNetworkCallback(request, callback)
            true
        } catch (_: RuntimeException) {
            // 部分系统限制回调数量，注册失败时仍按默认网络工作。
            false
        }
    }

    @Synchronized
    private fun updateUpstream(
        network: Network,
        wireless: Boolean?,
    ) {
        routes.update(network, wireless)
        if (current?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) publish(current)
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
        current = caps
        metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        val wait =
            routes.evaluate(
                internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                vpn = observingUpstreams && caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
                wireless = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
                wifiOnly = wifi.value,
            )
        allowed = wait == null
        DownloadQueue.setNetworkWait(wait)
    }
}
