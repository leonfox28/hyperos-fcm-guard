package io.github.leonfox28.hyperosfcmguard.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.leonfox28.hyperosfcmguard.core.MilletGuardManager
import io.github.leonfox28.hyperosfcmguard.data.EventLevel
import io.github.leonfox28.hyperosfcmguard.data.FcmEndpointResult
import io.github.leonfox28.hyperosfcmguard.data.FcmProbeReport
import io.github.leonfox28.hyperosfcmguard.data.GuardEvent
import io.github.leonfox28.hyperosfcmguard.data.GuardSettings
import io.github.leonfox28.hyperosfcmguard.data.GuardStats
import io.github.leonfox28.hyperosfcmguard.data.OverallFcmHealth
import io.github.leonfox28.hyperosfcmguard.data.SystemEnvInfo
import io.github.leonfox28.hyperosfcmguard.ui.theme.StatusPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    envInfo: SystemEnvInfo,
    settings: GuardSettings,
    stats: GuardStats,
    currentWhitelist: List<String>,
    serviceRunning: Boolean,
    latestProbe: FcmProbeReport?,
    probingFcm: Boolean,
    events: List<GuardEvent>,
    onProtectNow: () -> Unit,
    onToggleAutoGuard: (Boolean) -> Unit,
    onRunFcmProbe: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val context = LocalContext.current
    val gmsProtected = currentWhitelist.contains(MilletGuardManager.GMS_PACKAGE)
    val darkTheme = isSystemInDarkTheme()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            HeroStatusCard(
                gmsProtected = gmsProtected,
                hasWritePermission = envInfo.hasWriteSettings,
                probe = latestProbe,
                probing = probingFcm,
                darkTheme = darkTheme,
                onProtectNow = onProtectNow,
                onGrantPermission = { MilletGuardManager.openWriteSettingsPage(context) },
                onRefreshProbe = onRunFcmProbe,
            )
        }

        item {
            GuardControlCard(
                envInfo = envInfo,
                settings = settings,
                stats = stats,
                whitelistCount = currentWhitelist.size,
                serviceRunning = serviceRunning,
                onToggleAutoGuard = onToggleAutoGuard,
                onOpenWriteSettings = { MilletGuardManager.openWriteSettingsPage(context) },
                onRequestBatteryIgnore = {
                    MilletGuardManager.requestIgnoreBatteryOptimizations(context)
                },
            )
        }

        item {
            FcmMonitorCard(
                probe = latestProbe,
                probing = probingFcm,
                darkTheme = darkTheme,
                onRefresh = onRunFcmProbe,
                onOpenDiagnostics = { MilletGuardManager.openFcmDiagnostics(context) },
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "最近守护与监控日志",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClearLogs) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("清空")
                    }
                }
            }
        }

        if (events.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ),
                ) {
                    Text(
                        text = "暂无日志",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(events.take(25)) { event ->
                EventLogRow(event = event, darkTheme = darkTheme)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroStatusCard(
    gmsProtected: Boolean,
    hasWritePermission: Boolean,
    probe: FcmProbeReport?,
    probing: Boolean,
    darkTheme: Boolean,
    onProtectNow: () -> Unit,
    onGrantPermission: () -> Unit,
    onRefreshProbe: () -> Unit,
) {
    val (containerColor, accentColor, icon, headline, subtitle) =
        when {
            !hasWritePermission ->
                Tuple5(
                    if (darkTheme) StatusPalette.WarningContainerDark else StatusPalette.WarningContainerLight,
                    if (darkTheme) StatusPalette.WarningDark else StatusPalette.WarningLight,
                    Icons.Rounded.WarningAmber,
                    "需要「修改系统设置」权限",
                    null,
                )
            !gmsProtected ->
                Tuple5(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.error,
                    Icons.Rounded.GppMaybe,
                    "GMS 未受白名单保护",
                    null,
                )
            probe?.overallHealth == OverallFcmHealth.ERROR ->
                Tuple5(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.error,
                    Icons.Rounded.ErrorOutline,
                    "FCM 网络异常",
                    probe.summaryText,
                )
            probe?.overallHealth == OverallFcmHealth.WARNING ->
                Tuple5(
                    if (darkTheme) StatusPalette.WarningContainerDark else StatusPalette.WarningContainerLight,
                    if (darkTheme) StatusPalette.WarningDark else StatusPalette.WarningLight,
                    Icons.Rounded.WarningAmber,
                    "GMS 已保护 · 存在警告",
                    probe.summaryText,
                )
            else -> {
                val healthyList =
                    probe?.endpoints?.filter { it.reachable && it.certValidGoogle }.orEmpty()
                val best =
                    healthyList.firstOrNull { it.isPrimary }
                        ?: healthyList.minByOrNull { it.latencyMs }
                Tuple5(
                    if (darkTheme) StatusPalette.HealthyContainerDark else StatusPalette.HealthyContainerLight,
                    if (darkTheme) StatusPalette.HealthyDark else StatusPalette.HealthyLight,
                    Icons.Rounded.GppGood,
                    "GMS 白名单守护正常",
                    best?.let { ep ->
                        val total = probe?.endpoints?.size ?: healthyList.size
                        "${ep.host}:${ep.port} · ${ep.latencyMs} ms（${healthyList.size}/$total 可用）"
                    },
                )
            }
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!hasWritePermission) {
                    Button(
                        onClick = onGrantPermission,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Security, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("授予权限", maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(
                        onClick = onProtectNow,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Shield, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (gmsProtected) "校验保护" else "保护 GMS", maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = onRefreshProbe,
                    enabled = !probing,
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (probing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (probing) "探测中" else "检测 FCM", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuardControlCard(
    envInfo: SystemEnvInfo,
    settings: GuardSettings,
    stats: GuardStats,
    whitelistCount: Int,
    serviceRunning: Boolean,
    onToggleAutoGuard: (Boolean) -> Unit,
    onOpenWriteSettings: () -> Unit,
    onRequestBatteryIgnore: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "后台自动守护",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color =
                            if (serviceRunning) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                    ) {
                        Text(
                            text = if (serviceRunning) "运行中" else "已停止",
                            style = MaterialTheme.typography.labelSmall,
                            color =
                                if (serviceRunning) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Switch(
                    checked = settings.autoGuardEnabled,
                    onCheckedChange = onToggleAutoGuard,
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatPill(
                    label = "白名单应用",
                    value = "$whitelistCount 个",
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    label = "累计自愈",
                    value = "${stats.repairCount} 次",
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    label = "最近修复",
                    value =
                        if (stats.lastRepairTimeMs > 0L) formatShortTime(stats.lastRepairTimeMs)
                        else "未触发",
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = onOpenWriteSettings,
                    label = {
                        Text(
                            text = if (envInfo.hasWriteSettings) "系统设置已授权" else "授予系统设置权限",
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector =
                                if (envInfo.hasWriteSettings) Icons.Rounded.CheckCircle
                                else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                AssistChip(
                    onClick = onRequestBatteryIgnore,
                    label = {
                        Text(
                            text =
                                if (envInfo.ignoringBatteryOptimizations) "电池优化已忽略" else "忽略电池优化",
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector =
                                if (envInfo.ignoringBatteryOptimizations) Icons.Rounded.CheckCircle
                                else Icons.Rounded.BatteryAlert,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FcmMonitorCard(
    probe: FcmProbeReport?,
    probing: Boolean,
    darkTheme: Boolean,
    onRefresh: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        imageVector = Icons.Rounded.NetworkCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FCM 通道实时监控",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (probe != null) {
                            Text(
                                text = "${formatShortTime(probe.timestampMs)} · ${probe.networkSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(onClick = onRefresh, enabled = !probing) {
                    if (probing) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新探测")
                    }
                }
            }

            if (probe != null && probe.hijackCheck.suspectedHijack) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text =
                                "${probe.hijackCheck.detail}\n建议在代理软件中将「谷歌 FCM」规则设为 DIRECT，或切换到不劫持 *.google.com 的节点。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            if (probe == null) {
                Text(
                    text = "正在探测…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (probe.endpoints.isEmpty()) {
                Text(
                    text = probe.summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    probe.endpoints.forEach { ep ->
                        EndpointStatusRow(ep = ep, darkTheme = darkTheme)
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (probe?.vpnActive == true) {
                        Icon(
                            imageVector = Icons.Rounded.VpnKey,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "VPN 代理",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onOpenDiagnostics,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("FCM 官方诊断", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun EndpointStatusRow(ep: FcmEndpointResult, darkTheme: Boolean) {
    val ok = ep.reachable && ep.certValidGoogle
    val badgeColor =
        if (ok) {
            if (darkTheme) StatusPalette.HealthyDark else StatusPalette.HealthyLight
        } else {
            MaterialTheme.colorScheme.error
        }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ep.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (ep.isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (ep.isFakeIp) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "Fake-IP",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                val detail =
                    if (ok) {
                        buildString {
                            append(ep.resolvedIp ?: ep.host)
                            ep.certSubject?.let { append(" · $it") }
                        }
                    } else {
                        ep.errorMessage ?: "连接失败"
                    }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else badgeColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (ok) "${ep.latencyMs} ms" else "失败",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                color = badgeColor,
            )
        }
    }
}

@Composable
private fun EventLogRow(event: GuardEvent, darkTheme: Boolean) {
    val dotColor =
        when (event.level) {
            EventLevel.SUCCESS -> if (darkTheme) StatusPalette.HealthyDark else StatusPalette.HealthyLight
            EventLevel.WARNING -> if (darkTheme) StatusPalette.WarningDark else StatusPalette.WarningLight
            EventLevel.ERROR -> MaterialTheme.colorScheme.error
            EventLevel.INFO -> MaterialTheme.colorScheme.primary
        }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = dotColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatShortTime(event.timestampMs),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (event.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E,
)

private fun formatShortTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "-"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
}
