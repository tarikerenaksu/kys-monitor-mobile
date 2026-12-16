package com.kysmonitor.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kysmonitor.app.data.model.DownloadedCertificate
import com.kysmonitor.app.ui.screens.CertificatesScreen
import com.kysmonitor.app.ui.screens.ChangesScreen
import com.kysmonitor.app.ui.screens.CompetitionsScreen
import com.kysmonitor.app.ui.screens.LoginScreen
import com.kysmonitor.app.ui.screens.SettingsScreen
import com.kysmonitor.app.ui.theme.KysMonitorTheme
import com.kysmonitor.app.ui.viewmodel.KysTab
import com.kysmonitor.app.ui.viewmodel.KysViewModel
import com.kysmonitor.app.ui.viewmodel.UiEvent
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: KysViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getStringExtra("open_tab") == "changes") {
            viewModel.selectTab(KysTab.CHANGES)
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            KysMonitorTheme(themeMode = state.themeMode) {
                KysMonitorApp(
                    viewModel = viewModel,
                    onOpenExternalUrl = ::openExternalUrl,
                    onOpenCertificate = ::saveAndOpenCertificate,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("open_tab") == "changes") {
            viewModel.selectTab(KysTab.CHANGES)
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    private fun saveAndOpenCertificate(cert: DownloadedCertificate): String {
        val dir = File(cacheDir, "certificates").apply { mkdirs() }
        val safeName = cert.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(cert.bytes)

        val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, cert.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            startActivity(Intent.createChooser(viewIntent, "Sertifikayı Aç"))
            "Sertifika indirildi: $safeName"
        } catch (_: Exception) {
            "Sertifika kaydedildi fakat açacak uygulama bulunamadı: $safeName"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KysMonitorApp(
    viewModel: KysViewModel,
    onOpenExternalUrl: (String) -> Unit,
    onOpenCertificate: (DownloadedCertificate) -> String,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            viewModel.setNotificationsEnabled(granted)
        },
    )

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.CertificateReady -> {
                    val msg = onOpenCertificate(event.cert)
                    snackbarHostState.showSnackbar(msg)
                }
            }
        }
    }

    if (!state.isLoggedIn) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                LoginScreen(
                    isLoading = state.isLoggingIn,
                    errorMessage = state.loginError,
                    onLogin = viewModel::login,
                )
            }
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "KYS Monitor",
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                KysTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        KysTab.COMPETITIONS -> Icons.Default.EmojiEvents
                        KysTab.CERTIFICATES -> Icons.Default.WorkspacePremium
                        KysTab.CHANGES -> Icons.Default.Notifications
                        KysTab.SETTINGS -> Icons.Default.Settings
                    }
                    val badgeCount = when (tab) {
                        KysTab.CERTIFICATES -> state.certificates.visible.size
                        KysTab.CHANGES -> state.unreadChangesCount
                        else -> 0
                    }
                    NavigationBarItem(
                        selected = state.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            if (badgeCount > 0) {
                                BadgedBox(badge = { Badge { Text(badgeCount.toString()) } }) {
                                    Icon(icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state.selectedTab) {
                KysTab.COMPETITIONS -> CompetitionsScreen(
                    state = state,
                    onRefresh = { viewModel.syncNow(silent = false) },
                    onSearchChange = viewModel::updateSearchQuery,
                    onToggleStatusFilter = viewModel::toggleStatusFilter,
                    onOpenDetail = viewModel::openCompetitionDetail,
                    onCloseDetail = viewModel::closeCompetitionDetail,
                    onSelectStage = viewModel::selectDetailStage,
                    onRefreshDetail = viewModel::refreshCurrentCompetitionDetail,
                    onOpenExternalUrl = onOpenExternalUrl,
                )

                KysTab.CERTIFICATES -> CertificatesScreen(
                    state = state,
                    onRefresh = { viewModel.syncNow(silent = false) },
                    onToggleShowHidden = viewModel::setShowHiddenCertificates,
                    onSearchChange = viewModel::updateCertificateSearch,
                    onDownload = viewModel::downloadCertificate,
                    onHide = viewModel::hideCertificate,
                    onRestore = viewModel::restoreCertificate,
                )

                KysTab.CHANGES -> ChangesScreen(
                    state = state,
                    onRefresh = { viewModel.syncNow(silent = false) },
                    onToggleShowAll = viewModel::setShowAllChanges,
                    onMarkOneRead = viewModel::markChangeRead,
                    onMarkAllRead = viewModel::markAllChangesRead,
                    onClearHistory = viewModel::clearChanges,
                )

                KysTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onSyncNow = { viewModel.syncNow(silent = false) },
                    onLogout = viewModel::logout,
                    onSelectTheme = viewModel::setThemeMode,
                    onToggleNotifications = { wantEnable ->
                        if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@SettingsScreen
                            }
                        }
                        viewModel.setNotificationsEnabled(wantEnable)
                    },
                    onSelectSyncInterval = viewModel::setSyncIntervalMinutes,
                    onSendTestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@SettingsScreen
                            }
                        }
                        viewModel.sendTestNotification()
                    },
                )
            }
        }
    }
}
