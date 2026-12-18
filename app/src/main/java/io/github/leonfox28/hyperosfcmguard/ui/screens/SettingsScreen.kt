package io.github.leonfox28.hyperosfcmguard.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.leonfox28.hyperosfcmguard.core.MilletGuardManager
import io.github.leonfox28.hyperosfcmguard.data.GuardSettings
import io.github.leonfox28.hyperosfcmguard.data.InstalledAppInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: GuardSettings,
    currentWhitelist: List<String>,
    rawWhitelist: String,
    installedApps: List<InstalledAppInfo>,
    loadingApps: Boolean,
    onRequestLoadApps: () -> Unit,
    onSetIntervalMinutes: (Int) -> Unit,
    onSetAlertOnFailure: (Boolean) -> Unit,
    onSetAutoHeartbeat: (Boolean) -> Unit,
    onTogglePinnedPackage: (String, Boolean) -> Unit,
    onRemoveFromWhitelist: (String) -> Unit,
    onProtectNow: () -> Unit,
) {
    val context = LocalContext.current
    var showAppPicker by remember { mutableStateOf(false) }

    val orderedWhitelist =
        remember(currentWhitelist, settings.pinnedPackages) {
            currentWhitelist.sortedWith(
                compareByDescending<String> { it == MilletGuardManager.GMS_PACKAGE }
                    .thenByDescending { settings.pinnedPackages.contains(it) }
                    .thenBy { it }
            )
        }

    val labelLookup =
        remember(orderedWhitelist, installedApps) {
            val map = installedApps.associate { it.packageName to it.label }.toMutableMap()
            val pm = context.packageManager
            orderedWhitelist.forEach { pkg ->
                if (!map.containsKey(pkg)) {
                    runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        val label = pm.getApplicationLabel(info).toString()
                        if (label.isNotBlank()) map[pkg] = label
                    }
                }
            }
            map
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "FCM 后台监控策略",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    val intervals = listOf(0 to "手动", 5 to "5分", 15 to "15分", 30 to "30分")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        intervals.forEachIndexed { index, (mins, text) ->
                            SegmentedButton(
                                selected = settings.monitorIntervalMinutes == mins,
                                onClick = { onSetIntervalMinutes(mins) },
                                shape =
                                    SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = intervals.size,
                                    ),
                                icon = {},
                            ) {
                                Text(text, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "FCM 异常断连通知告警",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Switch(
                            checked = settings.alertOnFcmFailure,
                            onCheckedChange = onSetAlertOnFailure,
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.MonitorHeart,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "定时触发 FCM 心跳",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Switch(
                            checked = settings.autoHeartbeatEnabled,
                            onCheckedChange = onSetAutoHeartbeat,
                        )
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Apps, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "无限制白名单",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                onRequestLoadApps()
                                showAppPicker = true
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加", maxLines = 1, softWrap = false)
                        }
                    }

                    if (orderedWhitelist.isEmpty()) {
                        Text(
                            text = "白名单为空",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(onClick = onProtectNow) { Text("立即写入 GMS") }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            orderedWhitelist.forEach { pkg ->
                                val isGms = pkg == MilletGuardManager.GMS_PACKAGE
                                val isPinned = settings.pinnedPackages.contains(pkg)
                                val displayName =
                                    when {
                                        isGms -> "Google Play 服务"
                                        labelLookup[pkg] != null -> labelLookup[pkg]!!
                                        else -> pkg
                                    }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color =
                                        if (isGms) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                        },
                                    modifier =
                                        Modifier.fillMaxWidth().clickable {
                                            MilletGuardManager.openAppDetails(context, pkg)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector =
                                                if (isGms) Icons.Rounded.Lock else Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = displayName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (isPinned) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                    ) {
                                                        Text(
                                                            text = if (isGms) "核心锁定" else "自动守护",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            color =
                                                                MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier =
                                                                Modifier.padding(
                                                                    horizontal = 6.dp,
                                                                    vertical = 1.dp,
                                                                ),
                                                        )
                                                    }
                                                }
                                            }
                                            if (displayName != pkg) {
                                                Text(
                                                    text = pkg,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (!isGms) {
                                            IconButton(onClick = { onRemoveFromWhitelist(pkg) }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "从白名单移出",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (rawWhitelist.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "原始键值 Settings.System.MILLET_NO_RESTRICT_APP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = rawWhitelist,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "HyperOS 快捷设置入口",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    ShortcutRow(
                        icon = Icons.Rounded.Settings,
                        title = "修改系统设置权限",
                        onClick = { MilletGuardManager.openWriteSettingsPage(context) },
                    )
                    HorizontalDivider()
                    ShortcutRow(
                        icon = Icons.Rounded.RocketLaunch,
                        title = "本应用自启动与省电策略",
                        onClick = { MilletGuardManager.openAppDetails(context, context.packageName) },
                    )
                    HorizontalDivider()
                    ShortcutRow(
                        icon = Icons.Rounded.Apps,
                        title = "HyperOS 自启动管理",
                        onClick = { MilletGuardManager.openHyperOsAutoStartSettings(context) },
                    )
                    HorizontalDivider()
                    ShortcutRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "忽略本应用电池优化",
                        onClick = { MilletGuardManager.requestIgnoreBatteryOptimizations(context) },
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showAppPicker) {
        AppPickerDialog(
            apps = installedApps,
            loading = loadingApps,
            onTogglePinned = onTogglePinnedPackage,
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
private fun ShortcutRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun AppPickerDialog(
    apps: List<InstalledAppInfo>,
    loading: Boolean,
    onTogglePinned: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered =
        remember(apps, query) {
            if (query.isBlank()) apps
            else {
                val q = query.trim().lowercase()
                apps.filter {
                    it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                }
            }
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择自动守护应用") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索应用名或包名") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                if (loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.packageName }) { app ->
                            val isGms = app.packageName == MilletGuardManager.GMS_PACKAGE
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable(enabled = !isGms) {
                                            onTogglePinned(app.packageName, !app.isPinnedByGuard)
                                        }
                                        .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = app.isPinnedByGuard,
                                    enabled = !isGms,
                                    onCheckedChange = { checked ->
                                        onTogglePinned(app.packageName, checked)
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}
