package io.github.leonfox28.hyperosfcmguard.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.leonfox28.hyperosfcmguard.BuildConfig
import io.github.leonfox28.hyperosfcmguard.data.DownloadState
import io.github.leonfox28.hyperosfcmguard.data.GuardSettings
import io.github.leonfox28.hyperosfcmguard.data.ReleaseInfo
import io.github.leonfox28.hyperosfcmguard.data.SystemEnvInfo
import io.github.leonfox28.hyperosfcmguard.data.UpdateCheckState
import io.github.leonfox28.hyperosfcmguard.update.GitHubUpdater
import java.util.Locale

@Composable
fun UpdateScreen(
    envInfo: SystemEnvInfo,
    settings: GuardSettings,
    updateCheckState: UpdateCheckState,
    downloadState: DownloadState,
    onCheckUpdates: () -> Unit,
    onStartDownload: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: () -> Unit,
    onChangeGithubRepo: (String) -> Unit,
) {
    val context = LocalContext.current
    var editingRepo by remember { mutableStateOf(false) }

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
                                Icons.Rounded.SystemUpdate,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GitHub 应用内更新",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = settings.githubRepo,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { editingRepo = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "修改仓库")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onCheckUpdates,
                            enabled = updateCheckState !is UpdateCheckState.Checking,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (updateCheckState is UpdateCheckState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("检查中...")
                            } else {
                                Text("检查更新")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                GitHubUpdater.openReleaseInBrowser(
                                    context,
                                    "https://github.com/${settings.githubRepo}/releases",
                                )
                            }
                        ) {
                            Text("Releases")
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
                        }
                    }

                    when (val state = updateCheckState) {
                        UpdateCheckState.Idle -> Unit
                        UpdateCheckState.Checking -> Unit
                        is UpdateCheckState.UpToDate -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text =
                                            if (state.latestTag != null) {
                                                "当前已是最新版本（v${state.currentVersion} / 远程 ${state.latestTag}）"
                                            } else {
                                                "当前版本 v${state.currentVersion}（仓库暂无已发布的 Release）"
                                            },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                        is UpdateCheckState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                        is UpdateCheckState.UpdateAvailable -> {
                            ReleaseUpdateSection(
                                release = state.release,
                                downloadState = downloadState,
                                onStartDownload = { onStartDownload(state.release) },
                                onCancelDownload = onCancelDownload,
                                onInstallApk = onInstallApk,
                                onCopyCommand = { cmd ->
                                    copyToClipboard(context, cmd)
                                    Toast.makeText(context, "已复制更新命令", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "设备与环境信息",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    InfoRow("应用版本", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    InfoRow("Target SDK", "API 22")
                    HorizontalDivider()
                    InfoRow("设备型号", envInfo.deviceModel)
                    InfoRow("系统版本", "Android ${envInfo.androidVersion} (API ${envInfo.sdkInt})")
                    InfoRow("HyperOS", envInfo.hyperOsVersion)
                    InfoRow(
                        "Google Play 服务",
                        when {
                            !envInfo.gmsInstalled -> "未安装"
                            !envInfo.gmsEnabled -> "已停用"
                            else ->
                                envInfo.gmsVersionName?.substringBefore(" (")?.trim()
                                    ?: "已安装"
                        },
                    )
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (editingRepo) {
        EditRepoDialog(
            initialRepo = settings.githubRepo,
            onSave = {
                onChangeGithubRepo(it)
                editingRepo = false
            },
            onDismiss = { editingRepo = false },
        )
    }
}

@Composable
private fun ReleaseUpdateSection(
    release: ReleaseInfo,
    downloadState: DownloadState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: () -> Unit,
    onCopyCommand: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NewReleases, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "发现新版本：${release.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    val meta =
                        buildString {
                            append(release.tagName)
                            if (release.apkSizeBytes > 0L) {
                                append(" · ${formatBytes(release.apkSizeBytes)}")
                            }
                            if (release.publishedAt.length >= 10) {
                                append(" · ${release.publishedAt.substring(0, 10)}")
                            }
                        }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (release.body.isNotBlank()) {
                Text(
                    text = release.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            when (downloadState) {
                DownloadState.Idle,
                is DownloadState.Error -> {
                    if (downloadState is DownloadState.Error) {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(
                        onClick = onStartDownload,
                        enabled = release.apkDownloadUrl != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.CloudDownload, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (release.apkDownloadUrl != null) "下载更新 APK" else "该 Release 无 APK 附件",
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                is DownloadState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val progress = downloadState.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val text =
                                if (downloadState.totalBytes > 0L) {
                                    "${formatBytes(downloadState.bytesRead)} / ${formatBytes(downloadState.totalBytes)}"
                                } else {
                                    "已下载 ${formatBytes(downloadState.bytesRead)}"
                                }
                            Text(text = text, style = MaterialTheme.typography.labelMedium)
                            TextButton(onClick = onCancelDownload) {
                                Icon(Icons.Rounded.Cancel, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("取消")
                            }
                        }
                    }
                }
                is DownloadState.Completed -> {
                    val savedPath = downloadState.publicDisplayPath ?: downloadState.file.absolutePath
                    Text(
                        text = "已下载至：$savedPath",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Button(onClick = onInstallApk, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.InstallMobile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("立即安装更新")
                    }
                    if (Build.VERSION.SDK_INT >= 34) {
                        val adbCmd =
                            "adb install -r --bypass-low-target-sdk-block ${downloadState.fileName}"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "ADB 安装命令",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = adbCmd,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                                FilledTonalButton(
                                    onClick = { onCopyCommand(adbCmd) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("复制 ADB 安装命令", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EditRepoDialog(
    initialRepo: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initialRepo) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置 GitHub 更新仓库") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("owner/repo") },
                placeholder = { Text(BuildConfig.DEFAULT_GITHUB_REPO) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(value) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("adb_install_cmd", text))
}
