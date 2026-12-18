package io.github.leonfox28.hyperosfcmguard.core

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.leonfox28.hyperosfcmguard.data.AppPreferences
import io.github.leonfox28.hyperosfcmguard.data.EventLevel
import io.github.leonfox28.hyperosfcmguard.data.InstalledAppInfo
import io.github.leonfox28.hyperosfcmguard.data.RepairResult
import io.github.leonfox28.hyperosfcmguard.data.SystemEnvInfo

object MilletGuardManager {

    const val SETTING_KEY = MilletWhitelistLogic.SETTING_KEY
    const val GMS_PACKAGE = MilletWhitelistLogic.GMS_PACKAGE

    fun hasWriteSettingsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(context)

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun readRawWhitelist(context: Context): String =
        runCatching { Settings.System.getString(context.contentResolver, SETTING_KEY) ?: "" }
            .getOrDefault("")

    fun readWhitelistPackages(context: Context): List<String> =
        MilletWhitelistLogic.parsePackages(readRawWhitelist(context))

    fun isGmsProtected(context: Context): Boolean =
        readWhitelistPackages(context).contains(GMS_PACKAGE)

    fun ensureProtected(
        context: Context,
        requiredPackages: Collection<String>,
        reason: String,
    ): RepairResult {
        val prefs = AppPreferences.get(context)
        val rawBefore = readRawWhitelist(context)
        prefs.updateObservedRaw(rawBefore)

        val outcome =
            MilletWhitelistLogic.mergeRequiredPackages(
                raw = rawBefore,
                requiredPackages = requiredPackages,
                ensureGms = true,
            )

        if (!outcome.changed) {
            return RepairResult.AlreadyProtected
        }

        if (!hasWriteSettingsPermission(context)) {
            val msg = "缺少「修改系统设置」权限，无法写入 $SETTING_KEY"
            prefs.addEvent(EventLevel.WARNING, "无法写入白名单", "$msg（触发原因：$reason）")
            return RepairResult.PermissionMissing(msg)
        }

        return try {
            val ok =
                Settings.System.putString(
                    context.contentResolver,
                    SETTING_KEY,
                    outcome.formatted,
                )
            val verifiedRaw = readRawWhitelist(context)
            val verifiedPackages = MilletWhitelistLogic.parsePackages(verifiedRaw)
            val allAddedPresent = outcome.added.all { verifiedPackages.contains(it) }

            if (ok && allAddedPresent) {
                prefs.recordRepair(verifiedRaw)
                prefs.addEvent(
                    EventLevel.SUCCESS,
                    "白名单已自动保护",
                    "补回 ${outcome.added.joinToString(", ")}（触发：$reason）",
                )
                RepairResult.Repaired(outcome.added, verifiedRaw)
            } else {
                val msg = "系统拒绝或回滚了写入（返回值=$ok）"
                prefs.addEvent(EventLevel.ERROR, "白名单写入未生效", "$msg（触发：$reason）")
                RepairResult.Failed(msg)
            }
        } catch (t: Throwable) {
            val msg = "${t.javaClass.simpleName}: ${t.message ?: "写入异常"}"
            prefs.addEvent(EventLevel.ERROR, "白名单写入异常", "$msg（触发：$reason）")
            RepairResult.Failed(msg)
        }
    }

    fun removeFromSystemWhitelist(context: Context, packageName: String): Result<String> {
        if (!hasWriteSettingsPermission(context)) {
            return Result.failure(IllegalStateException("缺少「修改系统设置」权限"))
        }
        return runCatching {
            val raw = readRawWhitelist(context)
            val updated = MilletWhitelistLogic.removePackage(raw, packageName)
            val ok = Settings.System.putString(context.contentResolver, SETTING_KEY, updated)
            if (!ok) error("Settings.System.putString 返回 false")
            val verified = readRawWhitelist(context)
            AppPreferences.get(context).apply {
                updateObservedRaw(verified)
                addEvent(EventLevel.INFO, "从白名单移出应用", "已移出 $packageName")
            }
            verified
        }
    }

    fun collectSystemEnvInfo(context: Context): SystemEnvInfo {
        val pm = context.packageManager
        val gmsInfo =
            runCatching { pm.getPackageInfo(GMS_PACKAGE, 0) }.getOrNull()
        val gmsEnabled =
            runCatching { pm.getApplicationInfo(GMS_PACKAGE, 0).enabled }.getOrDefault(false)

        return SystemEnvInfo(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            hyperOsVersion = readHyperOsVersion(),
            gmsInstalled = gmsInfo != null,
            gmsEnabled = gmsEnabled,
            gmsVersionName = gmsInfo?.versionName,
            hasWriteSettings = hasWriteSettingsPermission(context),
            ignoringBatteryOptimizations = isIgnoringBatteryOptimizations(context),
        )
    }

    fun loadInstalledApps(context: Context, pinnedPackages: Set<String>): List<InstalledAppInfo> {
        val pm = context.packageManager
        val systemWhitelist = readWhitelistPackages(context).toSet()
        val installed =
            runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }
                .getOrDefault(emptyList())

        val items =
            installed
                .mapNotNull { app ->
                    val pkg = app.packageName ?: return@mapNotNull null
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isLaunchable = pm.getLaunchIntentForPackage(pkg) != null
                    val include =
                        pkg == GMS_PACKAGE ||
                            systemWhitelist.contains(pkg) ||
                            pinnedPackages.contains(pkg) ||
                            !isSystem ||
                            isLaunchable
                    if (!include) return@mapNotNull null
                    val label =
                        runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(pkg)
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        isSystemApp = isSystem,
                        inSystemWhitelist = systemWhitelist.contains(pkg),
                        isPinnedByGuard = pinnedPackages.contains(pkg),
                    )
                }
                .sortedWith(
                    compareByDescending<InstalledAppInfo> { it.packageName == GMS_PACKAGE }
                        .thenByDescending { it.isPinnedByGuard }
                        .thenByDescending { it.inSystemWhitelist }
                        .thenBy { it.label.lowercase() }
                )

        return items
    }

    @SuppressLint("PrivateApi")
    private fun readHyperOsVersion(): String {
        val keys =
            listOf(
                "ro.mi.os.version.incremental",
                "ro.mi.os.version.name",
                "ro.miui.ui.version.name",
            )
        return runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val getMethod = clazz.getMethod("get", String::class.java, String::class.java)
            for (k in keys) {
                val value = getMethod.invoke(null, k, "") as? String
                if (!value.isNullOrBlank()) return value
            }
            Build.DISPLAY ?: "Unknown"
        }
            .getOrDefault(Build.DISPLAY ?: "Unknown")
    }

    fun openWriteSettingsPage(context: Context) {
        val intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                )
            } else {
                Intent(Settings.ACTION_SETTINGS)
            }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val intent =
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            openAppDetails(context, context.packageName)
        }
    }

    fun openAppDetails(context: Context, packageName: String) {
        val intent =
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openHyperOsAutoStartSettings(context: Context) {
        val candidates =
            listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity",
                    )
                ),
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (started) return
        }
    }

    fun openFcmDiagnostics(context: Context) {
        val directIntent =
            Intent().apply {
                component =
                    ComponentName(
                        GMS_PACKAGE,
                        "com.google.android.gms.gcm.GcmDiagnostics",
                    )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        val openedDirect = runCatching { context.startActivity(directIntent) }.isSuccess
        if (openedDirect) return

        // Fallback: open dialer pre-filled with *#*#426#*#*
        val dialIntent =
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode("*#*#426#*#*"))).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        runCatching { context.startActivity(dialIntent) }
    }
}
