package com.crow.mangax.tools.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 下载任务的执行域：**不跟随页面生命周期**。
 *
 * 下载页在用户返回时会从返回栈弹出，Compose 里 `rememberCoroutineScope()` 得到的域随之取消，
 * 于是“点了下载、返回、再回来发现没下完”。把实际的抓取与落盘放进这个进程级域里，
 * 页面只是观察者：页面在就看进度，页面走开任务照跑。
 *
 * 只用于下载（写文件 + 网络），不要在这里放任何与界面生命周期强相关的工作。
 */
object DownloadTasks {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
