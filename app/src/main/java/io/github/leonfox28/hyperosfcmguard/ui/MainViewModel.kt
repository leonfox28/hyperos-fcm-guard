package io.github.leonfox28.hyperosfcmguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.leonfox28.hyperosfcmguard.core.FcmMonitor
import io.github.leonfox28.hyperosfcmguard.core.MilletGuardManager
import io.github.leonfox28.hyperosfcmguard.data.AppPreferences
import io.github.leonfox28.hyperosfcmguard.data.DownloadState
import io.github.leonfox28.hyperosfcmguard.data.EventLevel
import io.github.leonfox28.hyperosfcmguard.data.FcmProbeReport
import io.github.leonfox28.hyperosfcmguard.data.GuardEvent
import io.github.leonfox28.hyperosfcmguard.data.GuardSettings
import io.github.leonfox28.hyperosfcmguard.data.GuardStats
import io.github.leonfox28.hyperosfcmguard.data.InstalledAppInfo
import io.github.leonfox28.hyperosfcmguard.data.ReleaseInfo
import io.github.leonfox28.hyperosfcmguard.data.RepairResult
import io.github.leonfox28.hyperosfcmguard.data.SystemEnvInfo
import io.github.leonfox28.hyperosfcmguard.data.UpdateCheckState
import io.github.leonfox28.hyperosfcmguard.service.GuardForegroundService
import io.github.leonfox28.hyperosfcmguard.update.GitHubUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = AppPreferences.get(appContext)

    val settings: StateFlow<GuardSettings> = prefs.settings
    val stats: StateFlow<GuardStats> = prefs.stats
    val events: StateFlow<List<GuardEvent>> = prefs.events
    val latestProbe: StateFlow<FcmProbeReport?> = prefs.latestProbe
    val serviceRunning: StateFlow<Boolean> = prefs.serviceRunning

    private val _envInfo = MutableStateFlow(MilletGuardManager.collectSystemEnvInfo(appContext))
    val envInfo: StateFlow<SystemEnvInfo> = _envInfo.asStateFlow()

    private val _currentWhitelist = MutableStateFlow<List<String>>(emptyList())
    val currentWhitelist: StateFlow<List<String>> = _currentWhitelist.asStateFlow()

    private val _rawWhitelist = MutableStateFlow("")
    val rawWhitelist: StateFlow<String> = _rawWhitelist.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _loadingApps = MutableStateFlow(false)
    val loadingApps: StateFlow<Boolean> = _loadingApps.asStateFlow()

    private val _probingFcm = MutableStateFlow(false)
    val probingFcm: StateFlow<Boolean> = _probingFcm.asStateFlow()

    private val _updateCheckState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateCheckState: StateFlow<UpdateCheckState> = _updateCheckState.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var downloadJob: Job? = null

    init {
        refreshSystemSnapshot()
        if (prefs.settings.value.autoGuardEnabled && !prefs.serviceRunning.value) {
            runCatching { GuardForegroundService.start(appContext) }
        }
        runFcmProbeNow()
    }

    fun refreshSystemSnapshot() {
        viewModelScope.launch(Dispatchers.IO) {
            val env = MilletGuardManager.collectSystemEnvInfo(appContext)
            val raw = MilletGuardManager.readRawWhitelist(appContext)
            val parsed = MilletGuardManager.readWhitelistPackages(appContext)
            prefs.updateObservedRaw(raw)
            _envInfo.value = env
            _rawWhitelist.value = raw
            _currentWhitelist.value = parsed
        }
    }

    fun loadInstalledAppsIfNeeded(force: Boolean = false) {
        if (!force && _installedApps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _loadingApps.value = true
            try {
                val pinned = prefs.settings.value.pinnedPackages
                _installedApps.value = MilletGuardManager.loadInstalledApps(appContext, pinned)
            } finally {
                _loadingApps.value = false
            }
        }
    }

    fun protectNow(reason: String = "用户手动触发") {
        viewModelScope.launch(Dispatchers.IO) {
            val result =
                MilletGuardManager.ensureProtected(
                    context = appContext,
                    requiredPackages = prefs.settings.value.pinnedPackages,
                    reason = reason,
                )
            refreshSystemSnapshot()
            if (_installedApps.value.isNotEmpty()) loadInstalledAppsIfNeeded(force = true)

            val toast =
                when (result) {
                    RepairResult.AlreadyProtected -> "GMS 及已选应用均已在白名单中"
                    is RepairResult.Repaired -> "已写入白名单：${result.addedPackages.joinToString(", ")}"
                    is RepairResult.PermissionMissing -> "请先授予「修改系统设置」权限"
                    is RepairResult.Failed -> "写入失败：${result.message}"
                }
            _snackbarMessages.tryEmit(toast)
        }
    }

    fun setAutoGuardEnabled(enabled: Boolean) {
        prefs.setAutoGuardEnabled(enabled)
        if (enabled) {
            runCatching { GuardForegroundService.start(appContext) }
            protectNow("开启自动守护")
        } else {
            GuardForegroundService.stop(appContext)
            _snackbarMessages.tryEmit("已暂停后台自动守护")
        }
    }

    fun setMonitorIntervalMinutes(minutes: Int) {
        prefs.setMonitorIntervalMinutes(minutes)
        _snackbarMessages.tryEmit(
            if (minutes == 0) "已切换为仅手动检测 FCM" else "已设置每 $minutes 分钟自动检测 FCM"
        )
    }

    fun setAlertOnFcmFailure(enabled: Boolean) {
        prefs.setAlertOnFcmFailure(enabled)
    }

    fun setAutoHeartbeatEnabled(enabled: Boolean) {
        prefs.setAutoHeartbeatEnabled(enabled)
        if (enabled) {
            triggerHeartbeatNow(source = "开启定时心跳")
        } else {
            _snackbarMessages.tryEmit("已关闭定时 FCM 心跳")
        }
    }

    fun triggerHeartbeatNow(source: String = "手动触发") {
        FcmMonitor.triggerGmsHeartbeat(appContext)
            .onSuccess {
                prefs.addEvent(EventLevel.SUCCESS, "已触发 FCM 心跳", "已向 GMS 发送 MCS_HEARTBEAT（$source）")
                _snackbarMessages.tryEmit("已发送 FCM 心跳信号")
            }
            .onFailure {
                prefs.addEvent(
                    EventLevel.ERROR,
                    "触发 FCM 心跳失败",
                    it.message ?: it.javaClass.simpleName,
                )
                _snackbarMessages.tryEmit("发送心跳失败：${it.message}")
            }
    }

    fun togglePinnedPackage(packageName: String, pinned: Boolean) {
        if (packageName == GuardSettings.GMS_PACKAGE) return
        prefs.setPinnedPackage(packageName, pinned)
        viewModelScope.launch(Dispatchers.IO) {
            if (pinned) {
                MilletGuardManager.ensureProtected(
                    context = appContext,
                    requiredPackages = prefs.settings.value.pinnedPackages,
                    reason = "添加自定义守护应用",
                )
            }
            refreshSystemSnapshot()
            loadInstalledAppsIfNeeded(force = true)
        }
    }

    fun removePackageFromWhitelist(packageName: String) {
        if (packageName == GuardSettings.GMS_PACKAGE) {
            _snackbarMessages.tryEmit("Google Play 服务为核心保护对象，不支持移除")
            return
        }
        prefs.setPinnedPackage(packageName, false)
        viewModelScope.launch(Dispatchers.IO) {
            val res = MilletGuardManager.removeFromSystemWhitelist(appContext, packageName)
            refreshSystemSnapshot()
            loadInstalledAppsIfNeeded(force = true)
            res.onSuccess { _snackbarMessages.tryEmit("已从白名单移出 $packageName") }
                .onFailure { _snackbarMessages.tryEmit("移出失败：${it.message}") }
        }
    }

    fun runFcmProbeNow() {
        if (_probingFcm.value) return
        viewModelScope.launch {
            _probingFcm.value = true
            try {
                val report = FcmMonitor.runFullProbe(appContext)
                prefs.updateProbeReport(report)
                prefs.addEvent(
                    level =
                        when (report.overallHealth) {
                            io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth.HEALTHY ->
                                EventLevel.SUCCESS
                            io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth.WARNING ->
                                EventLevel.WARNING
                            io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth.ERROR ->
                                EventLevel.ERROR
                            else -> EventLevel.INFO
                        },
                    title = "手动 FCM 探测",
                    detail = report.summaryText,
                )
            } finally {
                _probingFcm.value = false
            }
        }
    }

    fun clearLogs() {
        prefs.clearEvents()
        _snackbarMessages.tryEmit("事件日志已清空")
    }

    fun setGithubRepo(repo: String) {
        prefs.setGithubRepo(repo)
        _updateCheckState.value = UpdateCheckState.Idle
        _snackbarMessages.tryEmit("已更新 GitHub 仓库为 ${prefs.settings.value.githubRepo}")
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateCheckState.value = UpdateCheckState.Checking
            val repo = prefs.settings.value.githubRepo
            val state = GitHubUpdater.checkLatestRelease(repo)
            _updateCheckState.value = state
            when (state) {
                is UpdateCheckState.UpdateAvailable ->
                    prefs.addEvent(
                        EventLevel.INFO,
                        "发现新版本 ${state.release.tagName}",
                        "仓库 $repo 可下载更新",
                    )
                is UpdateCheckState.Error ->
                    _snackbarMessages.tryEmit(state.message)
                is UpdateCheckState.UpToDate ->
                    _snackbarMessages.tryEmit("当前已是最新版本")
                else -> Unit
            }
        }
    }

    fun startApkDownload(release: ReleaseInfo) {
        downloadJob?.cancel()
        downloadJob =
            viewModelScope.launch {
                GitHubUpdater.downloadReleaseApk(appContext, release).collect { state ->
                    _downloadState.value = state
                    when (state) {
                        is DownloadState.Completed -> {
                            prefs.addEvent(
                                EventLevel.SUCCESS,
                                "更新包下载完成",
                                state.publicDisplayPath ?: state.file.absolutePath,
                            )
                            _snackbarMessages.tryEmit("APK 已下载完成：${state.fileName}")
                        }
                        is DownloadState.Error -> _snackbarMessages.tryEmit(state.message)
                        else -> Unit
                    }
                }
            }
    }

    fun cancelApkDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = DownloadState.Idle
        _snackbarMessages.tryEmit("已取消下载")
    }

    fun installDownloadedApk() {
        val completed = _downloadState.value as? DownloadState.Completed ?: return
        GitHubUpdater.launchApkInstaller(appContext, completed.file).onFailure {
            _snackbarMessages.tryEmit("无法调起系统安装器：${it.message}")
        }
    }
}
