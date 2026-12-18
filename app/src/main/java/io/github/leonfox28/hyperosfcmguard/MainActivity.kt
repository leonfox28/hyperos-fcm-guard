package io.github.leonfox28.hyperosfcmguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonfox28.hyperosfcmguard.ui.MainViewModel
import io.github.leonfox28.hyperosfcmguard.ui.screens.DashboardScreen
import io.github.leonfox28.hyperosfcmguard.ui.screens.SettingsScreen
import io.github.leonfox28.hyperosfcmguard.ui.screens.UpdateScreen
import io.github.leonfox28.hyperosfcmguard.ui.theme.HyperOsFcmGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HyperOsFcmGuardTheme {
                FcmGuardApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemSnapshot()
    }
}

private enum class AppTab(val label: String, val icon: ImageVector, val title: String) {
    MONITOR("监控", Icons.Rounded.Shield, "HyperOS FCM Guard"),
    SETTINGS("设置", Icons.Rounded.Tune, "白名单与设置"),
    UPDATE("更新", Icons.Rounded.SystemUpdate, "更新与关于"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FcmGuardApp(viewModel: MainViewModel) {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val currentTab = AppTab.entries[selectedTabIndex]

    val envInfo by viewModel.envInfo.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val currentWhitelist by viewModel.currentWhitelist.collectAsStateWithLifecycle()
    val rawWhitelist by viewModel.rawWhitelist.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val loadingApps by viewModel.loadingApps.collectAsStateWithLifecycle()
    val serviceRunning by viewModel.serviceRunning.collectAsStateWithLifecycle()
    val latestProbe by viewModel.latestProbe.collectAsStateWithLifecycle()
    val probingFcm by viewModel.probingFcm.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val downloadState by viewModel.downloadState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(selectedTabIndex) {
        if (currentTab == AppTab.SETTINGS) {
            viewModel.loadInstalledAppsIfNeeded()
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentTab.title,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (currentTab) {
                AppTab.MONITOR ->
                    DashboardScreen(
                        envInfo = envInfo,
                        settings = settings,
                        stats = stats,
                        currentWhitelist = currentWhitelist,
                        serviceRunning = serviceRunning,
                        latestProbe = latestProbe,
                        probingFcm = probingFcm,
                        events = events,
                        onProtectNow = { viewModel.protectNow() },
                        onToggleAutoGuard = { viewModel.setAutoGuardEnabled(it) },
                        onRunFcmProbe = { viewModel.runFcmProbeNow() },
                        onTriggerHeartbeat = { viewModel.triggerHeartbeatNow() },
                        onClearLogs = { viewModel.clearLogs() },
                    )
                AppTab.SETTINGS ->
                    SettingsScreen(
                        settings = settings,
                        currentWhitelist = currentWhitelist,
                        rawWhitelist = rawWhitelist,
                        installedApps = installedApps,
                        loadingApps = loadingApps,
                        onRequestLoadApps = { viewModel.loadInstalledAppsIfNeeded() },
                        onSetIntervalMinutes = { viewModel.setMonitorIntervalMinutes(it) },
                        onSetAlertOnFailure = { viewModel.setAlertOnFcmFailure(it) },
                        onSetAutoHeartbeat = { viewModel.setAutoHeartbeatEnabled(it) },
                        onTogglePinnedPackage = { pkg, pinned ->
                            viewModel.togglePinnedPackage(pkg, pinned)
                        },
                        onRemoveFromWhitelist = { viewModel.removePackageFromWhitelist(it) },
                        onProtectNow = { viewModel.protectNow("设置页手动写入") },
                    )
                AppTab.UPDATE ->
                    UpdateScreen(
                        envInfo = envInfo,
                        settings = settings,
                        updateCheckState = updateCheckState,
                        downloadState = downloadState,
                        onCheckUpdates = { viewModel.checkForUpdates() },
                        onStartDownload = { viewModel.startApkDownload(it) },
                        onCancelDownload = { viewModel.cancelApkDownload() },
                        onInstallApk = { viewModel.installDownloadedApk() },
                        onChangeGithubRepo = { viewModel.setGithubRepo(it) },
                    )
            }
        }
    }
}
