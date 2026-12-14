package com.example

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.AppUpdateState
import com.example.data.AuthManager
import com.example.data.FirestoreRepository
import com.example.data.LocalAppPrefs
import com.example.data.LocalVaultRepository
import com.example.data.PreferencesRepository
import com.example.i18n.LocalStrings
import com.example.i18n.stringsFor
import com.example.model.ConnectionState
import com.example.model.UiState
import com.example.ui.DashboardScreen
import com.example.ui.ProxiesScreen
import com.example.ui.QrScannerDialog
import com.example.ui.ServiceServerPickerSheet
import com.example.ui.SettingsScreen
import com.example.ui.SettingsSection
import com.example.ui.SetupWizardScreen
import com.example.ui.TileEditorSheet
import com.example.ui.TileEditorTab
import com.example.ui.theme.HasuapTheme
import com.example.viewmodel.HasuapViewModel
import com.example.vpn.HasuapQuickSettingsTileService
import com.example.vpn.HasuapVpnService
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val pendingDeepLink = MutableStateFlow<String?>(null)
    private val pendingTileConnect = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashRecorder(applicationContext)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureIncomingIntent(intent)

        // Ensure FirebaseApp is initialized even if provider init was skipped on an emulator
        val firebaseInitError = runCatching {
            if (FirebaseApp.getApps(applicationContext).isEmpty()) {
                FirebaseApp.initializeApp(applicationContext)
            }
            null
        }.getOrElse { err ->
            Log.e("Hasuap", "Firebase init error", err)
            err.stackTraceToString().take(1800)
        }

        val previousCrash = consumeLastCrash(applicationContext) ?: firebaseInitError

        setContent {
            val prefsRepo = remember { PreferencesRepository(applicationContext) }
            val loadedPrefs by prefsRepo.prefs.collectAsStateWithLifecycle(initialValue = null)
            val localPrefs = loadedPrefs ?: LocalAppPrefs()
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            val tileConnectPending by pendingTileConnect.collectAsStateWithLifecycle()
            var crashReport by remember { mutableStateOf(previousCrash) }

            LaunchedEffect(Unit) {
                prefsRepo.ensureHwidInitialized()
            }

            LaunchedEffect(localPrefs.stealth.excludeFromRecents) {
                runCatching {
                    val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    am?.appTasks?.forEach { task ->
                        task.setExcludeFromRecents(localPrefs.stealth.excludeFromRecents)
                    }
                }
            }

            LaunchedEffect(localPrefs.stealth.blockScreenshots) {
                runCatching {
                    if (localPrefs.stealth.blockScreenshots) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }

            val activeCrash = crashReport
            if (activeCrash != null) {
                androidx.compose.material3.MaterialTheme {
                    val clipboard = LocalClipboardManager.current
                    AlertDialog(
                        onDismissRequest = { crashReport = null },
                        title = { Text("Hasuap crash report") },
                        text = {
                            Text(
                                text = activeCrash,
                                fontSize = 11.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                runCatching { clipboard.setText(AnnotatedString(activeCrash)) }
                            }) { Text("Copy") }
                        },
                        confirmButton = {
                            Button(onClick = { crashReport = null }) { Text("Continue") }
                        }
                    )
                }
            } else {
                HasuapTheme(
                    themeMode = localPrefs.themeMode,
                    dynamicColor = localPrefs.dynamicColor,
                    sideMarginDp = localPrefs.sanitizedSideMarginDp,
                    uiScalePercent = localPrefs.sanitizedUiScalePercent
                ) {
                    val readyPrefs = loadedPrefs
                    if (readyPrefs == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    } else {
                        CompositionLocalProvider(LocalStrings provides stringsFor(readyPrefs.language)) {
                            HasuapRoot(
                                prefsRepo = prefsRepo,
                                localPrefs = readyPrefs,
                                pendingDeepLink = deepLink,
                                onConsumeDeepLink = { pendingDeepLink.value = null },
                                pendingTileConnect = tileConnectPending,
                                onConsumeTileConnect = { pendingTileConnect.value = false }
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val CRASH_PREFS = "hasuap_crash_diag"
        private const val KEY_LAST_CRASH = "last_crash"
        @Volatile private var handlerInstalled = false

        private fun installCrashRecorder(appContext: Context) {
            if (handlerInstalled) return
            handlerInstalled = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val summary = buildString {
                        append(throwable.javaClass.name).append(": ").append(throwable.message).append('\n')
                        throwable.stackTrace.take(14).forEach { append("  at ").append(it).append('\n') }
                        throwable.cause?.let { c ->
                            append("Caused by: ").append(c.javaClass.name).append(": ").append(c.message).append('\n')
                            c.stackTrace.take(10).forEach { append("  at ").append(it).append('\n') }
                        }
                    }
                    appContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_LAST_CRASH, summary)
                        .commit()
                }
                previous?.uncaughtException(thread, throwable)
            }
        }

        private fun consumeLastCrash(appContext: Context): String? {
            val prefs = appContext.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
            val saved = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() }
            if (saved != null) prefs.edit().remove(KEY_LAST_CRASH).apply()
            return saved
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        captureIncomingIntent(intent)
    }

    private fun captureIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.takeIf { it.isNotBlank() }?.let { raw ->
                pendingDeepLink.value = raw
            }
        }
        if (intent?.getBooleanExtra(HasuapQuickSettingsTileService.EXTRA_CONNECT_FROM_TILE, false) == true) {
            pendingTileConnect.value = true
            intent.removeExtra(HasuapQuickSettingsTileService.EXTRA_CONNECT_FROM_TILE)
        }
    }
}

private data class NavTab(
    val routeTag: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun HasuapRoot(
    prefsRepo: PreferencesRepository,
    localPrefs: LocalAppPrefs,
    pendingDeepLink: String?,
    onConsumeDeepLink: () -> Unit,
    pendingTileConnect: Boolean,
    onConsumeTileConnect: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val firebaseAuth = remember { runCatching { Firebase.auth }.getOrNull() }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    // No automatic sign-in at startup: users launch directly in local mode unless
    // they already hold an active session or manually sign in via Setup Wizard / Settings.
    val user = currentUser
    val sessionKey = user?.uid ?: "local"
    val showWizard = !localPrefs.setupCompleted

    val handleSignOut: () -> Unit = {
        HasuapVpnService.stop(context.applicationContext)
        AuthManager.signOut(credentialManager, scope) {
            currentUser = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (localPrefs.setupCompleted) {
            key(sessionKey) {
                HasuapApp(
                    user = user,
                    sessionKey = sessionKey,
                    prefsRepo = prefsRepo,
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = onConsumeDeepLink,
                    pendingTileConnect = pendingTileConnect,
                    onConsumeTileConnect = onConsumeTileConnect,
                    onAuthSuccess = {
                        currentUser = firebaseAuth?.currentUser
                    },
                    onSignOut = handleSignOut
                )
            }
        }

        AnimatedVisibility(
            visible = showWizard,
            enter = fadeIn() + slideInVertically { it / 16 },
            exit = fadeOut() + slideOutVertically { it / 16 }
        ) {
            SetupWizardScreen(
                user = user,
                localPrefs = localPrefs,
                isRevisitMode = false,
                onLanguageChange = { lang -> scope.launch { prefsRepo.setLanguage(lang) } },
                onThemeModeChange = { mode -> scope.launch { prefsRepo.setThemeMode(mode) } },
                onDynamicColorChange = { enabled -> scope.launch { prefsRepo.setDynamicColor(enabled) } },
                onUpdateHwid = { transform -> scope.launch { prefsRepo.updateHwid(transform) } },
                onRegenerateHwid = { scope.launch { prefsRepo.regenerateHwid() } },
                onAuthSuccess = { currentUser = firebaseAuth?.currentUser },
                onSignOut = handleSignOut,
                onFinish = {
                    if (!localPrefs.setupCompleted) {
                        scope.launch { prefsRepo.setSetupCompleted(true) }
                    }
                }
            )
        }
    }
}

@Composable
private fun HasuapApp(
    user: FirebaseUser?,
    sessionKey: String,
    prefsRepo: PreferencesRepository,
    pendingDeepLink: String?,
    onConsumeDeepLink: () -> Unit,
    pendingTileConnect: Boolean,
    onConsumeTileConnect: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isCloudMode = user != null

    val vm: HasuapViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val localVault = LocalVaultRepository(appCtx)
                val cloudRepo = if (isCloudMode) {
                    runCatching { FirestoreRepository(appCtx) }
                        .onFailure { Log.e("Hasuap", "Firestore unavailable, falling back to local vault", it) }
                        .getOrNull()
                } else null
                HasuapViewModel(
                    appContext = appCtx,
                    prefsRepo = prefsRepo,
                    localVault = localVault,
                    cloudMirror = cloudRepo,
                    isCloudMode = cloudRepo != null
                )
            }
        }
    )

    // Handle deep links opened via vless://, warp://, etc.
    LaunchedEffect(pendingDeepLink) {
        if (!pendingDeepLink.isNullOrBlank()) {
            vm.importRawText(pendingDeepLink)
            onConsumeDeepLink()
        }
    }

    // Collect one-shot snackbar notifications
    LaunchedEffect(vm) {
        vm.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val connectionState by vm.connectionState.collectAsStateWithLifecycle()
    val tunnelHealthState by vm.tunnelHealthState.collectAsStateWithLifecycle()
    val coreStatus by vm.coreStatus.collectAsStateWithLifecycle()
    val traffic by vm.traffic.collectAsStateWithLifecycle()
    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profilesState by vm.profilesState.collectAsStateWithLifecycle()
    val subscriptionsState by vm.subscriptionsState.collectAsStateWithLifecycle()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val subscriptions by vm.subscriptions.collectAsStateWithLifecycle()
    val routingRules by vm.routingRules.collectAsStateWithLifecycle()
    val activeProfile by vm.activeProfile.collectAsStateWithLifecycle()
    val compiledConfig by vm.compiledConfig.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val isPingingAll by vm.isPingingAll.collectAsStateWithLifecycle()
    val pingingIds by vm.pingingIds.collectAsStateWithLifecycle()
    val activePingState by vm.activePingState.collectAsStateWithLifecycle()
    val serviceCheckState by vm.serviceCheckState.collectAsStateWithLifecycle()
    val servicePickerState by vm.servicePickerState.collectAsStateWithLifecycle()
    val mixedProxyActive by vm.mixedProxyActive.collectAsStateWithLifecycle()
    val isRefreshingSubs by vm.isRefreshingSubs.collectAsStateWithLifecycle()
    val isRegisteringWarp by vm.isRegisteringWarp.collectAsStateWithLifecycle()
    val isScanningWarp by vm.isScanningWarp.collectAsStateWithLifecycle()
    val warpScanResults by vm.warpScanResults.collectAsStateWithLifecycle()
    val installedApps by vm.installedApps.collectAsStateWithLifecycle()
    val hasLocalDataToMigrate by vm.hasLocalDataToMigrate.collectAsStateWithLifecycle()
    val isMigratingLocal by vm.isMigratingLocal.collectAsStateWithLifecycle()
    val rootStatus by vm.rootStatus.collectAsStateWithLifecycle()
    val isRunningRootAction by vm.isRunningRootAction.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var requestedSettingsSection by remember { mutableStateOf<SettingsSection?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showDashboardQrScanner by remember { mutableStateOf(false) }
    var tileEditorTab by remember { mutableStateOf<TileEditorTab?>(null) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val launchSafely: (() -> Unit) -> Unit = { action ->
        runCatching(action).onFailure { err ->
            scope.launch {
                snackbarHostState.showSnackbar(err.localizedMessage ?: "Action unavailable on this device")
            }
        }
    }

    // Activity result launchers
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        vm.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        vm.requestToggleConnection { intent ->
            launchSafely { vpnPermissionLauncher.launch(intent) }
        }
    }

    val triggerConnect: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            launchSafely { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        } else {
            vm.requestToggleConnection { intent ->
                launchSafely { vpnPermissionLauncher.launch(intent) }
            }
        }
    }

    LaunchedEffect(pendingTileConnect, profilesState) {
        if (pendingTileConnect && profilesState !is UiState.Loading) {
            onConsumeTileConnect()
            if (connectionState == ConnectionState.DISCONNECTED ||
                connectionState == ConnectionState.ERROR
            ) {
                triggerConnect()
            }
        }
    }

    // Zero-permission Photo Picker for QR screenshot decoding (with GetContent fallback on older ROMs)
    val qrLegacyGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { vm.importQrFromImageUri(it) }
    }

    val qrPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { vm.importQrFromImageUri(it) }
    }

    val launchQrPicker: () -> Unit = {
        runCatching {
            qrPhotoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            launchSafely { qrLegacyGetContentLauncher.launch("image/*") }
        }
    }

    // SAF zero-permission export/import launchers
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { vm.exportSingBoxJson(it) } }

    val exportUriPlainLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { vm.exportUriList(it, asBase64 = false) } }

    val exportUriBase64Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { vm.exportUriList(it, asBase64 = true) } }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { vm.exportZipBackup(it) } }

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { vm.exportLogs(it) } }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            if (profiles.isEmpty()) vm.importBackupFile(uri, replaceExisting = false)
            else pendingImportUri = uri
        }
    }

    val dateStamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }

    val navTabs = listOf(
        NavTab("nav_home", strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home),
        NavTab("nav_proxies", strings.navProxies, Icons.Rounded.Dns, Icons.Outlined.Dns),
        NavTab("nav_settings", strings.navSettings, Icons.Rounded.Settings, Icons.Outlined.Settings)
    )

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(strings.importModeTitle) },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text(strings.cancel, maxLines = 1, softWrap = false)
                }
            },
            confirmButton = {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pendingImportUri = null
                            vm.importBackupFile(uri, replaceExisting = true)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(strings.importModeReplace, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            pendingImportUri = null
                            vm.importBackupFile(uri, replaceExisting = false)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(strings.importModeMerge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        navTabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.routeTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        navTabs.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.routeTag)
                            )
                        }
                    }
                }

                when (selectedTab) {
                    0 -> DashboardScreen(
                        connectionState = connectionState,
                        tunnelHealthState = tunnelHealthState,
                        coreStatus = coreStatus,
                        traffic = traffic,
                        activeProfile = activeProfile,
                        profiles = profiles,
                        subscriptions = subscriptions,
                        routingRules = routingRules,
                        pingingIds = pingingIds,
                        activePingState = activePingState,
                        serviceCheckState = serviceCheckState,
                        mixedProxyActive = mixedProxyActive,
                        tunnelMode = localPrefs.stealth.tunnelMode,
                        proxyPort = localPrefs.stealth.sanitizedPort,
                        coreEngine = localPrefs.coreEngine,
                        settings = settings,
                        activeQuickTileIds = localPrefs.effectiveQuickSetupTileIds(),
                        activeServiceTileIds = localPrefs.effectiveServiceTileIds(),
                        customQuickTiles = localPrefs.customQuickTiles,
                        customServiceTiles = localPrefs.customServiceTiles,
                        discreetNotification = localPrefs.stealth.discreetNotification,
                        isCloudMode = isCloudMode,
                        isPingingAll = isPingingAll,
                        onToggleConnect = triggerConnect,
                        onSelectTunnelMode = { mode ->
                            vm.setTunnelMode(mode) { intent ->
                                launchSafely { vpnPermissionLauncher.launch(intent) }
                            }
                        },
                        onSelectMode = vm::setSelectionMode,
                        onSelectPureWarp = vm::selectPureWarp,
                        onSelectProfile = vm::selectProfile,
                        onToggleFavorite = vm::toggleFavorite,
                        onToggleLowPriority = vm::toggleLowPriority,
                        onPingActiveServer = vm::pingActiveServer,
                        onPingSingle = vm::pingSingle,
                        onPingAll = vm::pingAllProfiles,
                        onCheckAllServices = vm::checkAllServices,
                        onStopServiceCheck = vm::stopServiceCheck,
                        onCheckSingleService = vm::checkSingleService,
                        onServiceCheckPreferTunnelChange = vm::setServiceCheckPreferTunnel,
                        onOpenServicePicker = { serviceId, autoStart ->
                            vm.openServicePicker(serviceId, autoStart)
                        },
                        onClearAutoSelectServiceTarget = {
                            vm.setAutoSelectServiceTarget(serviceId = "", reconnectIfActive = false)
                        },
                        onOpenQrScanner = { showDashboardQrScanner = true },
                        onOpenProxies = { selectedTab = 1 },
                        onOpenTuning = {
                            requestedSettingsSection = SettingsSection.PRESETS
                            selectedTab = 2
                        },
                        onOpenAccount = {
                            requestedSettingsSection = SettingsSection.ACCOUNT
                            selectedTab = 2
                        },
                        onToggleQuickTileId = { tileId ->
                            vm.toggleQuickTileById(tileId) { intent ->
                                launchSafely { vpnPermissionLauncher.launch(intent) }
                            }
                        },
                        onOpenTileEditor = { tab -> tileEditorTab = tab },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        modifier = Modifier.weight(1f)
                    )

                    1 -> ProxiesScreen(
                        profilesState = profilesState,
                        subscriptionsState = subscriptionsState,
                        activeProfileId = activeProfile?.id,
                        tlsConfig = settings.tlsConfig,
                        warpConfig = settings.warpConfig,
                        isRegisteringWarp = isRegisteringWarp,
                        isPingingAll = isPingingAll,
                        pingingIds = pingingIds,
                        isRefreshingSubs = isRefreshingSubs,
                        onSelectProfile = vm::selectProfile,
                        onSelectPureWarp = vm::selectPureWarp,
                        onRegisterWarp = vm::registerWarpAccount,
                        onOpenWarpSettings = {
                            requestedSettingsSection = SettingsSection.WARP
                            selectedTab = 2
                        },
                        onPingAll = vm::pingAllProfiles,
                        onPingSingle = vm::pingSingle,
                        onOpenServicePicker = { vm.openServicePicker() },
                        onToggleFavorite = vm::toggleFavorite,
                        onToggleLowPriority = vm::toggleLowPriority,
                        onSaveProfile = vm::saveProfile,
                        onDeleteProfile = vm::deleteProfile,
                        onImportRawText = vm::importRawText,
                        onAddSubscription = vm::addAndFetchSubscription,
                        onRefreshSubscription = vm::refreshSubscription,
                        onRefreshAllSubscriptions = vm::refreshAllSubscriptions,
                        onToggleSubscriptionEnabled = vm::toggleSubscriptionEnabled,
                        onUpdateSubscription = vm::updateSubscriptionDetails,
                        onPingSubscription = vm::pingSubscriptionNodes,
                        onDeleteSubscription = vm::deleteSubscription,
                        onPickQrImage = launchQrPicker,
                        onImportFile = {
                            launchSafely {
                                importFileLauncher.launch(
                                    arrayOf("application/json", "application/zip", "text/plain", "*/*")
                                )
                            }
                        },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        modifier = Modifier.weight(1f)
                    )

                    2 -> SettingsScreen(
                        user = user,
                        localPrefs = localPrefs,
                        settings = settings,
                        profiles = profiles,
                        isPingingAll = isPingingAll,
                        isRegisteringWarp = isRegisteringWarp,
                        isScanningWarp = isScanningWarp,
                        warpScanResults = warpScanResults,
                        routingRules = routingRules,
                        installedApps = installedApps,
                        coreStatus = coreStatus,
                        compiledConfig = compiledConfig,
                        logs = logs,
                        hasLocalDataToMigrate = hasLocalDataToMigrate,
                        isMigratingLocal = isMigratingLocal,
                        rootStatus = rootStatus,
                        isRunningRootAction = isRunningRootAction,
                        requestedSection = requestedSettingsSection,
                        onConsumeRequestedSection = { requestedSettingsSection = null },
                        onApplyPreset = vm::applyIncyPreset,
                        onUpdateSettings = vm::updateSettings,
                        onRegisterWarp = vm::registerWarpAccount,
                        onScanWarpEndpoints = vm::scanWarpEndpoints,
                        onSaveWarpAsNode = vm::saveWarpAsNode,
                        onSaveAutoSelectSettings = vm::updateAutoSelectSettings,
                        onSavePingAutoRefresh = vm::setPingAutoRefresh,
                        onAutoPickForService = { serviceId, customUrl ->
                            vm.autoPickAndConnectForService(serviceId = serviceId, customUrl = customUrl) { intent ->
                                launchSafely { vpnPermissionLauncher.launch(intent) }
                            }
                        },
                        onPingAll = vm::pingAllProfiles,
                        onAddRule = vm::addRoutingRule,
                        onToggleRule = vm::toggleRoutingRule,
                        onDeleteRule = vm::deleteRoutingRule,
                        onLoadInstalledApps = vm::loadInstalledApps,
                        onToggleSplitPackage = vm::toggleSplitPackage,
                        onUpdateHwid = vm::updateHwid,
                        onRegenerateHwid = vm::regenerateHwid,
                        onCoreEngineChange = vm::setCoreEngine,
                        onSelectTunnelMode = { mode ->
                            vm.setTunnelMode(mode) { intent ->
                                launchSafely { vpnPermissionLauncher.launch(intent) }
                            }
                        },
                        onUpdateStealth = { transform ->
                            vm.updateStealthKeepAlive(transform) { intent ->
                                launchSafely { vpnPermissionLauncher.launch(intent) }
                            }
                        },
                        onCheckRoot = vm::checkRootAccess,
                        onSetRootVpnIconHidden = vm::setRootVpnIconHidden,
                        onClearRootGlobalProxy = vm::clearRootGlobalProxyNow,
                        onApplyRootDozeWhitelist = vm::applyRootDozeWhitelist,
                        onApplyRootBgUnrestricted = vm::applyRootBackgroundUnrestricted,
                        onApplyRootOomNow = vm::applyRootOomProtectNow,
                        onLanguageChange = vm::setLanguage,
                        onThemeModeChange = vm::setThemeMode,
                        onDynamicColorChange = vm::setDynamicColor,
                        onSideMarginChange = vm::setSideMarginDp,
                        onUiScaleChange = vm::setUiScalePercent,
                        onApplyInterfaceCustomization = vm::setInterfaceCustomization,
                        onResetInterfaceCustomization = vm::resetInterfaceCustomization,
                        onExportSingBoxJson = {
                            launchSafely { exportJsonLauncher.launch("hasuap-singbox-$dateStamp.json") }
                        },
                        onExportUriPlain = {
                            launchSafely { exportUriPlainLauncher.launch("hasuap-profiles-$dateStamp.txt") }
                        },
                        onExportUriBase64 = {
                            launchSafely { exportUriBase64Launcher.launch("hasuap-profiles-b64-$dateStamp.txt") }
                        },
                        onExportZipBackup = {
                            launchSafely { exportZipLauncher.launch("hasuap-backup-$dateStamp.zip") }
                        },
                        onExportLogs = {
                            launchSafely { exportLogsLauncher.launch("hasuap-logs-$dateStamp.log") }
                        },
                        onImportBackupFile = {
                            launchSafely {
                                importFileLauncher.launch(
                                    arrayOf("application/json", "application/zip", "text/plain", "*/*")
                                )
                            }
                        },
                        onClearLogs = vm::clearLogs,
                        onAuthSuccess = onAuthSuccess,
                        onSignOut = onSignOut,
                        onMigrateLocalToCloud = vm::migrateLocalDataToCloud,
                        onClearData = vm::clearAllData,
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        updateState = updateState,
                        onCheckForUpdates = { vm.checkForUpdates(manual = true) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    val activeUpdatePrompt = (updateState as? AppUpdateState.UpdateAvailable)?.takeIf { !it.dialogDismissed }
    if (activeUpdatePrompt != null) {
        val info = activeUpdatePrompt.info
        AlertDialog(
            onDismissRequest = vm::dismissUpdatePrompt,
            icon = {
                Icon(
                    Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(String.format(strings.updateAvailableTitle, info.latestTag))
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = String.format(
                            strings.updateAvailableInline,
                            info.latestTag,
                            BuildConfig.VERSION_NAME
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = strings.updateLatestTagOnlyNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = vm::dismissUpdatePrompt,
                    modifier = Modifier.testTag("update_prompt_later_button")
                ) {
                    Text(strings.updateLaterButton)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetUrl = info.apkDownloadUrl ?: info.releaseUrl
                        launchSafely {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }
                        vm.dismissUpdatePrompt()
                    },
                    modifier = Modifier.testTag("update_prompt_download_button")
                ) {
                    Text(strings.updateDownloadButton)
                }
            }
        )
    }

    if (showDashboardQrScanner) {
        QrScannerDialog(
            onScanned = { text ->
                showDashboardQrScanner = false
                vm.importRawText(text)
            },
            onPickFromGallery = launchQrPicker,
            onDismiss = { showDashboardQrScanner = false }
        )
    }

    ServiceServerPickerSheet(
        state = servicePickerState,
        profiles = profiles,
        subscriptions = subscriptions,
        customServiceTiles = localPrefs.customServiceTiles,
        activeProfileId = activeProfile?.id,
        isConnected = connectionState == ConnectionState.CONNECTED,
        pinnedAutoTargetId = settings.autoSelectConfig.targetServiceId,
        pinnedAutoTargetUrl = settings.autoSelectConfig.targetServiceUrl,
        onDismiss = vm::closeServicePicker,
        onSelectTarget = vm::selectServicePickerTarget,
        onCustomUrlChange = vm::updateServicePickerCustomUrl,
        onSelectScope = vm::selectServicePickerScope,
        onStartScan = vm::startServiceServerMatch,
        onStopScan = vm::stopServiceServerMatch,
        onAutoPickAndConnect = {
            vm.autoPickAndConnectForService { intent ->
                launchSafely { vpnPermissionLauncher.launch(intent) }
            }
        },
        onPinAutoTarget = {
            val st = servicePickerState
            val isAlreadyPinned = settings.autoSelectConfig.targetServiceId == st.selectedTargetId &&
                (st.selectedTargetId != com.example.core.ServiceReachabilityChecker.CUSTOM_TARGET_ID ||
                    settings.autoSelectConfig.targetServiceUrl.trim().equals(st.customUrlInput.trim(), ignoreCase = true))
            if (isAlreadyPinned) {
                vm.setAutoSelectServiceTarget(serviceId = "", reconnectIfActive = false)
            } else {
                vm.setAutoSelectServiceTarget(
                    serviceId = st.selectedTargetId,
                    customUrl = st.customUrlInput,
                    switchToAutoIfManual = true,
                    reconnectIfActive = true
                )
            }
        },
        onApplyServer = { profile ->
            vm.applyMatchedServer(profile) { intent ->
                launchSafely { vpnPermissionLauncher.launch(intent) }
            }
        },
        onToggleFavorite = vm::toggleFavorite,
        onToggleLowPriority = vm::toggleLowPriority
    )

    TileEditorSheet(
        isOpen = tileEditorTab != null,
        initialTab = tileEditorTab ?: TileEditorTab.QUICK_SETUP,
        activeQuickTileIds = localPrefs.effectiveQuickSetupTileIds(),
        activeServiceTileIds = localPrefs.effectiveServiceTileIds(),
        customQuickTiles = localPrefs.customQuickTiles,
        customServiceTiles = localPrefs.customServiceTiles,
        settings = settings,
        tunnelMode = localPrefs.stealth.tunnelMode,
        discreetNotification = localPrefs.stealth.discreetNotification,
        coreEngine = localPrefs.coreEngine,
        activeProfile = activeProfile,
        profiles = profiles,
        routingRules = routingRules,
        onDismiss = { tileEditorTab = null },
        onSaveQuickTiles = vm::saveQuickSetupTiles,
        onResetQuickTiles = vm::resetQuickSetupTiles,
        onSaveServiceTiles = vm::saveServiceTiles,
        onResetServiceTiles = vm::resetServiceTiles,
        onSaveCustomQuickTile = vm::saveCustomQuickTile,
        onSaveCustomRuleTile = vm::saveCustomQuickRuleTile,
        onDeleteCustomQuickTile = vm::deleteCustomQuickTile,
        onSaveCustomServiceTile = vm::saveCustomServiceTile,
        onDeleteCustomServiceTile = vm::deleteCustomServiceTile,
        connectionState = connectionState,
        onRequestAddSystemTile = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                HasuapQuickSettingsTileService.requestAddSystemTile(context) { outcome ->
                    val msg = when (outcome) {
                        HasuapQuickSettingsTileService.TileAddOutcome.ADDED -> strings.qsSystemTileAdded
                        HasuapQuickSettingsTileService.TileAddOutcome.ALREADY_ADDED -> strings.qsSystemTileAlreadyAdded
                        HasuapQuickSettingsTileService.TileAddOutcome.DECLINED -> strings.qsSystemTileDeclined
                        HasuapQuickSettingsTileService.TileAddOutcome.UNAVAILABLE -> strings.qsSystemTileDescLegacy
                    }
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            } else {
                scope.launch { snackbarHostState.showSnackbar(strings.qsSystemTileDescLegacy) }
            }
        }
    )
}
