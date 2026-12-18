package io.github.leonfox28.hyperosfcmguard.data

import java.io.File

enum class EventLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

data class GuardEvent(
    val timestampMs: Long,
    val level: EventLevel,
    val title: String,
    val detail: String,
)

data class GuardSettings(
    val autoGuardEnabled: Boolean = true,
    val pinnedPackages: Set<String> = setOf(GMS_PACKAGE),
    val monitorIntervalMinutes: Int = 15,
    val alertOnFcmFailure: Boolean = true,
    val autoHeartbeatEnabled: Boolean = false,
    val githubRepo: String = "",
) {
    companion object {
        const val GMS_PACKAGE = "com.google.android.gms"
    }
}

data class GuardStats(
    val repairCount: Int = 0,
    val lastRepairTimeMs: Long = 0L,
    val lastObservedRaw: String = "",
)

data class FcmEndpointResult(
    val host: String,
    val port: Int,
    val label: String,
    val isPrimary: Boolean,
    val reachable: Boolean,
    val latencyMs: Long,
    val resolvedIp: String?,
    val isFakeIp: Boolean,
    val certSubject: String?,
    val certIssuer: String?,
    val certValidGoogle: Boolean,
    val errorMessage: String?,
)

data class HijackCheckResult(
    val checked: Boolean,
    val suspectedHijack: Boolean,
    val httpStatusLine: String?,
    val serverHeader: String?,
    val detail: String?,
)

enum class OverallFcmHealth {
    UNKNOWN,
    HEALTHY,
    WARNING,
    ERROR,
}

data class FcmProbeReport(
    val timestampMs: Long,
    val networkAvailable: Boolean,
    val networkSummary: String,
    val vpnActive: Boolean,
    val endpoints: List<FcmEndpointResult>,
    val hijackCheck: HijackCheckResult,
    val overallHealth: OverallFcmHealth,
    val summaryText: String,
)

data class SystemEnvInfo(
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val hyperOsVersion: String,
    val gmsInstalled: Boolean,
    val gmsEnabled: Boolean,
    val gmsVersionName: String?,
    val hasWriteSettings: Boolean,
    val ignoringBatteryOptimizations: Boolean,
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean,
    val inSystemWhitelist: Boolean,
    val isPinnedByGuard: Boolean,
)

sealed interface RepairResult {
    data object AlreadyProtected : RepairResult
    data class Repaired(val addedPackages: List<String>, val newRawValue: String) : RepairResult
    data class PermissionMissing(val message: String) : RepairResult
    data class Failed(val message: String) : RepairResult
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String, val latestTag: String?) : UpdateCheckState
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(
        val fileName: String,
        val bytesRead: Long,
        val totalBytes: Long,
    ) : DownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Completed(
        val file: File,
        val fileName: String,
        val publicDisplayPath: String?,
    ) : DownloadState

    data class Error(val message: String) : DownloadState
}
