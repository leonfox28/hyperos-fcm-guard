package io.github.leonfox28.hyperosfcmguard.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import io.github.leonfox28.hyperosfcmguard.MainActivity
import io.github.leonfox28.hyperosfcmguard.R
import io.github.leonfox28.hyperosfcmguard.core.FcmMonitor
import io.github.leonfox28.hyperosfcmguard.core.MilletGuardManager
import io.github.leonfox28.hyperosfcmguard.data.AppPreferences
import io.github.leonfox28.hyperosfcmguard.data.EventLevel
import io.github.leonfox28.hyperosfcmguard.data.FcmProbeReport
import io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GuardForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var prefs: AppPreferences
    private var settingsObserver: ContentObserver? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var periodicJob: Job? = null
    private var heartbeatJob: Job? = null
    private var debouncedRepairJob: Job? = null
    private var debouncedProbeJob: Job? = null
    private var lastAlertState: OverallFcmHealth = OverallFcmHealth.UNKNOWN

    override fun onCreate() {
        super.onCreate()
        prefs = AppPreferences.get(this)
        ensureNotificationChannels()
        startForeground(STATUS_NOTIFICATION_ID, buildStatusNotification())
        prefs.setServiceRunning(true)

        registerMilletObserver()
        registerNetworkCallback()
        observeSettingsForSchedule()

        prefs.addEvent(EventLevel.INFO, "守护服务已启动", "开始实时监听 MILLET_NO_RESTRICT_APP 与 FCM 状态")
        triggerRepair("服务启动")
        scheduleDebouncedProbe(delayMs = 800L, reason = "服务启动")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CHECK_NOW -> {
                triggerRepair("通知栏手动刷新")
                scheduleDebouncedProbe(delayMs = 100L, reason = "手动刷新")
            }
            ACTION_REPAIR_NOW -> {
                triggerRepair("手动立即修复")
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        settingsObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        networkCallback?.let { cb ->
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        prefs.setServiceRunning(false)
        prefs.addEvent(EventLevel.INFO, "守护服务已停止", "后台白名单监听已关闭")
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerMilletObserver() {
        val uri = Settings.System.getUriFor(MilletGuardManager.SETTING_KEY) ?: return
        val observer =
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    debouncedRepairJob?.cancel()
                    debouncedRepairJob =
                        serviceScope.launch {
                            delay(400L)
                            val raw = MilletGuardManager.readRawWhitelist(this@GuardForegroundService)
                            prefs.updateObservedRaw(raw)
                            if (!MilletGuardManager.isGmsProtected(this@GuardForegroundService)) {
                                prefs.addEvent(
                                    EventLevel.WARNING,
                                    "检测到系统覆盖白名单",
                                    "PowerKeeper 移除了 GMS，正在自动补回",
                                )
                            }
                            triggerRepair("ContentObserver 实时监测")
                        }
                }
            }
        settingsObserver = observer
        runCatching { contentResolver.registerContentObserver(uri, false, observer) }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request =
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
        val cb =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scheduleDebouncedProbe(delayMs = 2500L, reason = "网络切换")
                }

                override fun onLost(network: Network) {
                    scheduleDebouncedProbe(delayMs = 1500L, reason = "网络断开")
                }
            }
        networkCallback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
    }

    private fun observeSettingsForSchedule() {
        serviceScope.launch {
            var lastInterval = -1
            var lastHeartbeat: Boolean? = null
            prefs.settings.collect { settings ->
                val intervalChanged = settings.monitorIntervalMinutes != lastInterval
                val heartbeatChanged = settings.autoHeartbeatEnabled != lastHeartbeat
                if (intervalChanged) {
                    lastInterval = settings.monitorIntervalMinutes
                    restartPeriodicMonitor(lastInterval)
                }
                if (heartbeatChanged || intervalChanged) {
                    lastHeartbeat = settings.autoHeartbeatEnabled
                    restartHeartbeatLoop(
                        enabled = settings.autoHeartbeatEnabled,
                        intervalMinutes = settings.monitorIntervalMinutes,
                    )
                }
            }
        }
    }

    private fun restartHeartbeatLoop(enabled: Boolean, intervalMinutes: Int) {
        heartbeatJob?.cancel()
        if (!enabled) return
        val effectiveMinutes = if (intervalMinutes > 0) intervalMinutes else 10
        heartbeatJob =
            serviceScope.launch {
                val intervalMs = effectiveMinutes * 60_000L
                while (isActive) {
                    delay(intervalMs)
                    FcmMonitor.triggerGmsHeartbeat(this@GuardForegroundService)
                        .onSuccess {
                            prefs.addEvent(
                                EventLevel.INFO,
                                "定时触发 FCM 心跳",
                                "已发送 MCS_HEARTBEAT（间隔 ${effectiveMinutes} 分钟）",
                            )
                        }
                        .onFailure {
                            prefs.addEvent(
                                EventLevel.WARNING,
                                "定时心跳发送失败",
                                it.message ?: it.javaClass.simpleName,
                            )
                        }
                }
            }
    }

    private fun restartPeriodicMonitor(intervalMinutes: Int) {
        periodicJob?.cancel()
        if (intervalMinutes <= 0) return
        periodicJob =
            serviceScope.launch {
                val intervalMs = intervalMinutes * 60_000L
                while (isActive) {
                    delay(intervalMs)
                    triggerRepair("定时巡检")
                    runProbe("定时巡检")
                }
            }
    }

    private fun triggerRepair(reason: String) {
        serviceScope.launch {
            val required = prefs.settings.value.pinnedPackages
            MilletGuardManager.ensureProtected(
                context = this@GuardForegroundService,
                requiredPackages = required,
                reason = reason,
            )
            refreshStatusNotification()
        }
    }

    private fun scheduleDebouncedProbe(delayMs: Long, reason: String) {
        debouncedProbeJob?.cancel()
        debouncedProbeJob =
            serviceScope.launch {
                delay(delayMs)
                runProbe(reason)
            }
    }

    private suspend fun runProbe(reason: String) {
        val report = FcmMonitor.runFullProbe(this@GuardForegroundService)
        prefs.updateProbeReport(report)
        refreshStatusNotification()

        val prev = lastAlertState
        lastAlertState = report.overallHealth

        if (report.overallHealth == OverallFcmHealth.ERROR) {
            prefs.addEvent(EventLevel.ERROR, "FCM 探测异常（$reason）", report.summaryText)
            if (prefs.settings.value.alertOnFcmFailure && prev != OverallFcmHealth.ERROR) {
                postAlertNotification(report)
            }
        } else if (prev == OverallFcmHealth.ERROR && report.overallHealth == OverallFcmHealth.HEALTHY) {
            prefs.addEvent(EventLevel.SUCCESS, "FCM 通道已恢复（$reason）", report.summaryText)
            cancelAlertNotification()
        } else if (reason == "手动刷新" || reason == "服务启动") {
            val level =
                when (report.overallHealth) {
                    OverallFcmHealth.HEALTHY -> EventLevel.SUCCESS
                    OverallFcmHealth.WARNING -> EventLevel.WARNING
                    else -> EventLevel.INFO
                }
            prefs.addEvent(level, "FCM 探测完成（$reason）", report.summaryText)
        }
    }

    private fun refreshStatusNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(STATUS_NOTIFICATION_ID, buildStatusNotification())
    }

    private fun buildStatusNotification(): Notification {
        val gmsProtected = MilletGuardManager.isGmsProtected(this)
        val probe = prefs.latestProbe.value
        val healthyEndpoints =
            probe?.endpoints?.filter { it.reachable && it.certValidGoogle }.orEmpty()
        val bestEndpoint =
            healthyEndpoints.firstOrNull { it.isPrimary }
                ?: healthyEndpoints.minByOrNull { it.latencyMs }

        val title =
            when {
                !gmsProtected -> "GMS 未在白名单 · 需要权限或修复"
                probe == null -> "GMS 已受保护 · 等待检测 FCM"
                probe.overallHealth == OverallFcmHealth.HEALTHY ->
                    "GMS 已受保护 · FCM 正常 (${bestEndpoint?.latencyMs ?: 0}ms)"
                probe.overallHealth == OverallFcmHealth.WARNING -> "GMS 已受保护 · FCM 存在警告"
                else -> "FCM 全部端口不可达 · 点击查看"
            }

        val content =
            when {
                !gmsProtected -> "点击打开应用授予「修改系统设置」并立即保护"
                probe != null -> "${probe.networkSummary} · 已自动修复 ${prefs.stats.value.repairCount} 次"
                else -> "实时守护 MILLET_NO_RESTRICT_APP"
            }

        val openIntent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val checkNowIntent =
            PendingIntent.getService(
                this,
                1,
                Intent(this, GuardForegroundService::class.java).setAction(ACTION_CHECK_NOW),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "立即检测", checkNowIntent)
            .build()
    }

    private fun postAlertNotification(report: FcmProbeReport) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent =
            PendingIntent.getActivity(
                this,
                2,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notif =
            NotificationCompat.Builder(this, CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_shield)
                .setContentTitle("FCM 推送通道异常")
                .setContentText(report.summaryText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(report.summaryText))
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        nm.notify(ALERT_NOTIFICATION_ID, notif)
    }

    private fun cancelAlertNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(ALERT_NOTIFICATION_ID)
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val statusChannel =
            NotificationChannel(
                CHANNEL_STATUS,
                "守护与监控常驻状态",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "保持后台监听 MILLET_NO_RESTRICT_APP 并显示当前 FCM 状态"
                setShowBadge(false)
            }
        val alertChannel =
            NotificationChannel(
                CHANNEL_ALERTS,
                "FCM 断连与劫持告警",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "当检测到全部 FCM 端口均无法连通时提醒"
            }
        nm.createNotificationChannel(statusChannel)
        nm.createNotificationChannel(alertChannel)
    }

    companion object {
        const val CHANNEL_STATUS = "fcm_guard_status"
        const val CHANNEL_ALERTS = "fcm_guard_alerts"
        private const val STATUS_NOTIFICATION_ID = 1001
        private const val ALERT_NOTIFICATION_ID = 1002

        const val ACTION_START = "io.github.leonfox28.hyperosfcmguard.ACTION_START"
        const val ACTION_STOP = "io.github.leonfox28.hyperosfcmguard.ACTION_STOP"
        const val ACTION_CHECK_NOW = "io.github.leonfox28.hyperosfcmguard.ACTION_CHECK_NOW"
        const val ACTION_REPAIR_NOW = "io.github.leonfox28.hyperosfcmguard.ACTION_REPAIR_NOW"

        fun start(context: Context) {
            val intent = Intent(context, GuardForegroundService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GuardForegroundService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
