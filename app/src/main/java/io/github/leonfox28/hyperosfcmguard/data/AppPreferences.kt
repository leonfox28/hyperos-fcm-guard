package io.github.leonfox28.hyperosfcmguard.data

import android.content.Context
import android.content.SharedPreferences
import io.github.leonfox28.hyperosfcmguard.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<GuardSettings> = _settings.asStateFlow()

    private val _stats = MutableStateFlow(loadStats())
    val stats: StateFlow<GuardStats> = _stats.asStateFlow()

    private val _events = MutableStateFlow(loadEvents())
    val events: StateFlow<List<GuardEvent>> = _events.asStateFlow()

    private val _latestProbe = MutableStateFlow<FcmProbeReport?>(null)
    val latestProbe: StateFlow<FcmProbeReport?> = _latestProbe.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private fun loadSettings(): GuardSettings {
        val savedPinned =
            prefs.getStringSet(KEY_PINNED_PACKAGES, null)?.toMutableSet()
                ?: mutableSetOf(GuardSettings.GMS_PACKAGE)
        savedPinned.add(GuardSettings.GMS_PACKAGE)
        val savedRepo =
            prefs.getString(KEY_GITHUB_REPO, null)?.trim().orEmpty().ifEmpty {
                BuildConfig.DEFAULT_GITHUB_REPO
            }
        return GuardSettings(
            autoGuardEnabled = prefs.getBoolean(KEY_AUTO_GUARD, true),
            pinnedPackages = savedPinned,
            monitorIntervalMinutes = prefs.getInt(KEY_MONITOR_INTERVAL, 15),
            alertOnFcmFailure = prefs.getBoolean(KEY_ALERT_ON_FAILURE, true),
            autoHeartbeatEnabled = prefs.getBoolean(KEY_AUTO_HEARTBEAT, false),
            githubRepo = savedRepo,
        )
    }

    private fun loadStats(): GuardStats =
        GuardStats(
            repairCount = prefs.getInt(KEY_REPAIR_COUNT, 0),
            lastRepairTimeMs = prefs.getLong(KEY_LAST_REPAIR_TIME, 0L),
            lastObservedRaw = prefs.getString(KEY_LAST_OBSERVED_RAW, "") ?: "",
        )

    private fun loadEvents(): List<GuardEvent> {
        val raw = prefs.getString(KEY_EVENTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val level =
                        runCatching { EventLevel.valueOf(obj.optString("level", "INFO")) }
                            .getOrDefault(EventLevel.INFO)
                    add(
                        GuardEvent(
                            timestampMs = obj.optLong("ts", 0L),
                            level = level,
                            title = obj.optString("title", ""),
                            detail = obj.optString("detail", ""),
                        )
                    )
                }
            }
        }
            .getOrDefault(emptyList())
    }

    fun setAutoGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_GUARD, enabled).apply()
        _settings.value = _settings.value.copy(autoGuardEnabled = enabled)
    }

    fun setMonitorIntervalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_MONITOR_INTERVAL, minutes).apply()
        _settings.value = _settings.value.copy(monitorIntervalMinutes = minutes)
    }

    fun setAlertOnFcmFailure(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ALERT_ON_FAILURE, enabled).apply()
        _settings.value = _settings.value.copy(alertOnFcmFailure = enabled)
    }

    fun setAutoHeartbeatEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_HEARTBEAT, enabled).apply()
        _settings.value = _settings.value.copy(autoHeartbeatEnabled = enabled)
    }

    fun setGithubRepo(repo: String) {
        val normalized = repo.trim().ifEmpty { BuildConfig.DEFAULT_GITHUB_REPO }
        prefs.edit().putString(KEY_GITHUB_REPO, normalized).apply()
        _settings.value = _settings.value.copy(githubRepo = normalized)
    }

    fun setPinnedPackage(packageName: String, pinned: Boolean) {
        if (packageName == GuardSettings.GMS_PACKAGE) return
        val updated = _settings.value.pinnedPackages.toMutableSet()
        if (pinned) updated.add(packageName) else updated.remove(packageName)
        updated.add(GuardSettings.GMS_PACKAGE)
        prefs.edit().putStringSet(KEY_PINNED_PACKAGES, updated).apply()
        _settings.value = _settings.value.copy(pinnedPackages = updated)
    }

    fun recordRepair(newRaw: String, timestampMs: Long = System.currentTimeMillis()) {
        val nextCount = _stats.value.repairCount + 1
        prefs
            .edit()
            .putInt(KEY_REPAIR_COUNT, nextCount)
            .putLong(KEY_LAST_REPAIR_TIME, timestampMs)
            .putString(KEY_LAST_OBSERVED_RAW, newRaw)
            .apply()
        _stats.value =
            GuardStats(
                repairCount = nextCount,
                lastRepairTimeMs = timestampMs,
                lastObservedRaw = newRaw,
            )
    }

    fun updateObservedRaw(raw: String) {
        if (raw == _stats.value.lastObservedRaw) return
        prefs.edit().putString(KEY_LAST_OBSERVED_RAW, raw).apply()
        _stats.value = _stats.value.copy(lastObservedRaw = raw)
    }

    @Synchronized
    fun addEvent(level: EventLevel, title: String, detail: String) {
        val entry =
            GuardEvent(
                timestampMs = System.currentTimeMillis(),
                level = level,
                title = title,
                detail = detail,
            )
        val updated = (listOf(entry) + _events.value).take(MAX_EVENTS)
        _events.value = updated
        val arr = JSONArray()
        updated.forEach { ev ->
            arr.put(
                JSONObject().apply {
                    put("ts", ev.timestampMs)
                    put("level", ev.level.name)
                    put("title", ev.title)
                    put("detail", ev.detail)
                }
            )
        }
        prefs.edit().putString(KEY_EVENTS_JSON, arr.toString()).apply()
    }

    @Synchronized
    fun clearEvents() {
        _events.value = emptyList()
        prefs.edit().remove(KEY_EVENTS_JSON).apply()
    }

    fun updateProbeReport(report: FcmProbeReport) {
        _latestProbe.value = report
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
    }

    companion object {
        private const val PREFS_NAME = "hyperos_fcm_guard_prefs"
        private const val KEY_AUTO_GUARD = "auto_guard_enabled"
        private const val KEY_PINNED_PACKAGES = "pinned_packages"
        private const val KEY_MONITOR_INTERVAL = "monitor_interval_minutes"
        private const val KEY_ALERT_ON_FAILURE = "alert_on_fcm_failure"
        private const val KEY_AUTO_HEARTBEAT = "auto_heartbeat_enabled"
        private const val KEY_GITHUB_REPO = "github_repo"
        private const val KEY_REPAIR_COUNT = "repair_count"
        private const val KEY_LAST_REPAIR_TIME = "last_repair_time"
        private const val KEY_LAST_OBSERVED_RAW = "last_observed_raw"
        private const val KEY_EVENTS_JSON = "events_json"
        private const val MAX_EVENTS = 80

        @Volatile private var instance: AppPreferences? = null

        fun get(context: Context): AppPreferences =
            instance
                ?: synchronized(this) {
                    instance ?: AppPreferences(context).also { instance = it }
                }
    }
}
