package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AltRoute
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.core.AppUpdateChecker
import com.example.core.AppUpdateState
import com.example.core.CompiledSingBoxResult
import com.example.data.CoreEnginePreference
import com.example.data.HwidConfig
import com.example.data.LocalAppPrefs
import com.example.data.StealthKeepAliveConfig
import com.example.data.TunnelMode
import com.example.i18n.AppLanguage
import com.example.i18n.LocalStrings
import com.example.model.AutoSelectStrategy
import com.example.model.CoreEngineStatus
import com.example.model.IncyPreset
import com.example.model.InstalledAppInfo
import com.example.model.LogEntry
import com.example.model.RoutingRule
import com.example.model.SplitTunnelMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpEndpointResult
import com.example.model.WarpMode
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.ThemeMode
import com.example.vpn.HasuapQuickSettingsTileService
import com.example.vpn.RootProbeStatus
import com.google.firebase.auth.FirebaseUser

private enum class SegmentPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

private fun segmentShape(position: SegmentPosition): RoundedCornerShape = when (position) {
    SegmentPosition.SINGLE -> RoundedCornerShape(24.dp)
    SegmentPosition.TOP -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    SegmentPosition.MIDDLE -> RoundedCornerShape(6.dp)
    SegmentPosition.BOTTOM -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
}

@Composable
fun SettingsScreen(
    user: FirebaseUser?,
    localPrefs: LocalAppPrefs,
    settings: TunnelSettings,
    profiles: List<VpnProfile> = emptyList(),
    isPingingAll: Boolean = false,
    isRegisteringWarp: Boolean = false,
    isScanningWarp: Boolean = false,
    warpScanResults: List<WarpEndpointResult> = emptyList(),
    routingRules: List<RoutingRule>,
    installedApps: List<InstalledAppInfo>,
    coreStatus: CoreEngineStatus,
    compiledConfig: CompiledSingBoxResult,
    logs: List<LogEntry>,
    hasLocalDataToMigrate: Boolean,
    isMigratingLocal: Boolean,
    rootStatus: RootProbeStatus,
    isRunningRootAction: Boolean,
    requestedSection: SettingsSection? = null,
    onConsumeRequestedSection: () -> Unit = {},
    onApplyPreset: (IncyPreset) -> Unit = {},
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onRegisterWarp: () -> Unit = {},
    onScanWarpEndpoints: () -> Unit = {},
    onSaveWarpAsNode: () -> Unit = {},
    onSaveAutoSelectSettings: ((TunnelSettings) -> TunnelSettings) -> Unit = onUpdateSettings,
    onSavePingAutoRefresh: (Boolean, Int) -> Unit = { _, _ -> },
    onAutoPickForService: (serviceId: String, customUrl: String) -> Unit = { _, _ -> },
    onPingAll: () -> Unit = {},
    onAddRule: (RoutingRule) -> Unit,
    onToggleRule: (RoutingRule) -> Unit,
    onDeleteRule: (RoutingRule) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onToggleSplitPackage: (String) -> Unit,
    onUpdateHwid: ((HwidConfig) -> HwidConfig) -> Unit,
    onRegenerateHwid: () -> Unit,
    onCoreEngineChange: (CoreEnginePreference) -> Unit,
    onSelectTunnelMode: (TunnelMode) -> Unit,
    onUpdateStealth: ((StealthKeepAliveConfig) -> StealthKeepAliveConfig) -> Unit,
    onCheckRoot: () -> Unit,
    onSetRootVpnIconHidden: (Boolean) -> Unit,
    onClearRootGlobalProxy: () -> Unit,
    onApplyRootDozeWhitelist: (Boolean) -> Unit,
    onApplyRootBgUnrestricted: (Boolean) -> Unit,
    onApplyRootOomNow: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onSideMarginChange: (Int) -> Unit = {},
    onUiScaleChange: (Int) -> Unit = {},
    onApplyInterfaceCustomization: (Int, Int) -> Unit = { _, _ -> },
    onResetInterfaceCustomization: () -> Unit = {},
    onExportSingBoxJson: () -> Unit,
    onExportUriPlain: () -> Unit,
    onExportUriBase64: () -> Unit,
    onExportZipBackup: () -> Unit,
    onExportLogs: () -> Unit,
    onImportBackupFile: () -> Unit,
    onClearLogs: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit,
    onMigrateLocalToCloud: () -> Unit,
    onClearData: () -> Unit,
    onNotify: (String) -> Unit,
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    var section by rememberSaveable { mutableStateOf(SettingsSection.MAIN) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var showCoreDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(requestedSection) {
        if (requestedSection != null) {
            section = requestedSection
            searchQuery = ""
            onConsumeRequestedSection()
        }
    }

    if (showCoreDialog) {
        CoreEngineInfoDialog(status = coreStatus, onDismiss = { showCoreDialog = false })
    }

    if (showAboutDialog) {
        SettingsAboutDialog(
            updateState = updateState,
            onCheckForUpdates = onCheckForUpdates,
            onOpenCoreGuide = {
                showAboutDialog = false
                showCoreDialog = true
            },
            onDismiss = { showAboutDialog = false }
        )
    }

    if (showLanguageDialog) {
        SettingsLanguageDialog(
            currentLanguage = localPrefs.language,
            onSelectLanguage = { lang ->
                onLanguageChange(lang)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showThemeDialog) {
        SettingsThemeDialog(
            currentMode = localPrefs.themeMode,
            onSelectMode = { mode ->
                onThemeModeChange(mode)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    val openSystemVpn: () -> Unit = {
        runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
            .onFailure { onNotify(it.localizedMessage ?: "VPN settings unavailable") }
    }

    val requestQuickSettingsTile: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            HasuapQuickSettingsTileService.requestAddSystemTile(context) { outcome ->
                when (outcome) {
                    HasuapQuickSettingsTileService.TileAddOutcome.ADDED ->
                        onNotify(strings.qsSystemTileAdded)
                    HasuapQuickSettingsTileService.TileAddOutcome.ALREADY_ADDED ->
                        onNotify(strings.qsSystemTileAlreadyAdded)
                    HasuapQuickSettingsTileService.TileAddOutcome.DECLINED ->
                        onNotify(strings.qsSystemTileDeclined)
                    HasuapQuickSettingsTileService.TileAddOutcome.UNAVAILABLE ->
                        onNotify(strings.qsSystemTileDescLegacy)
                }
            }
        } else {
            onNotify(strings.qsSystemTileDescLegacy)
        }
    }

    val handleSearchAction: (SettingsSearchAction) -> Unit = { action ->
        when (action) {
            is SettingsSearchAction.OpenSection -> section = action.section
            SettingsSearchAction.OpenLanguageDialog -> showLanguageDialog = true
            SettingsSearchAction.OpenThemeDialog -> showThemeDialog = true
            SettingsSearchAction.ToggleDynamicColor -> onDynamicColorChange(!localPrefs.dynamicColor)
            SettingsSearchAction.OpenCoreDialog -> showCoreDialog = true
            SettingsSearchAction.OpenAboutDialog -> showAboutDialog = true
            SettingsSearchAction.OpenSystemVpn -> openSystemVpn()
            SettingsSearchAction.RequestQuickSettingsTile -> requestQuickSettingsTile()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        val isTwoPane = maxWidth >= 840.dp

        if (isTwoPane) {
            val activeDetailSection = if (section == SettingsSection.MAIN) SettingsSection.ACCOUNT else section
            BackHandler(enabled = searchQuery.isNotEmpty()) {
                searchQuery = ""
            }

            Row(modifier = Modifier.fillMaxSize()) {
                MainSettingsHub(
                    user = user,
                    localPrefs = localPrefs,
                    settings = settings,
                    routingRulesCount = routingRules.size,
                    coreStatus = coreStatus,
                    compiledConfig = compiledConfig,
                    logCount = logs.size,
                    hasLocalDataToMigrate = hasLocalDataToMigrate,
                    updateState = updateState,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    selectedSection = activeDetailSection,
                    onOpenSection = { section = it },
                    onToggleHwid = { enabled -> onUpdateHwid { it.copy(enabled = enabled) } },
                    onOpenLanguageDialog = { showLanguageDialog = true },
                    onOpenThemeDialog = { showThemeDialog = true },
                    onDynamicColorChange = onDynamicColorChange,
                    onOpenCoreDialog = { showCoreDialog = true },
                    onOpenAboutDialog = { showAboutDialog = true },
                    onOpenSystemVpn = openSystemVpn,
                    onRequestQuickSettingsTile = requestQuickSettingsTile,
                    onSearchAction = handleSearchAction,
                    modifier = Modifier
                        .width(376.dp)
                        .fillMaxHeight()
                )

                VerticalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                AnimatedContent(
                    targetState = activeDetailSection,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    label = "settings_detail_two_pane"
                ) { detail ->
                    SettingsDetailPane(
                        section = detail,
                        showBackButton = false,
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
                        compiledConfig = compiledConfig,
                        logs = logs,
                        hasLocalDataToMigrate = hasLocalDataToMigrate,
                        isMigratingLocal = isMigratingLocal,
                        rootStatus = rootStatus,
                        isRunningRootAction = isRunningRootAction,
                        onNavigateSection = { section = it },
                        onBack = { section = SettingsSection.MAIN },
                        onApplyPreset = onApplyPreset,
                        onUpdateSettings = onUpdateSettings,
                        onRegisterWarp = onRegisterWarp,
                        onScanWarpEndpoints = onScanWarpEndpoints,
                        onSaveWarpAsNode = onSaveWarpAsNode,
                        onSaveAutoSelectSettings = onSaveAutoSelectSettings,
                        onSavePingAutoRefresh = onSavePingAutoRefresh,
                        onAutoPickForService = onAutoPickForService,
                        onPingAll = onPingAll,
                        onAddRule = onAddRule,
                        onToggleRule = onToggleRule,
                        onDeleteRule = onDeleteRule,
                        onLoadInstalledApps = onLoadInstalledApps,
                        onToggleSplitPackage = onToggleSplitPackage,
                        onUpdateHwid = onUpdateHwid,
                        onRegenerateHwid = onRegenerateHwid,
                        onCoreEngineChange = onCoreEngineChange,
                        onSelectTunnelMode = onSelectTunnelMode,
                        onUpdateStealth = onUpdateStealth,
                        onCheckRoot = onCheckRoot,
                        onSetRootVpnIconHidden = onSetRootVpnIconHidden,
                        onClearRootGlobalProxy = onClearRootGlobalProxy,
                        onApplyRootDozeWhitelist = onApplyRootDozeWhitelist,
                        onApplyRootBgUnrestricted = onApplyRootBgUnrestricted,
                        onApplyRootOomNow = onApplyRootOomNow,
                        onExportSingBoxJson = onExportSingBoxJson,
                        onExportUriPlain = onExportUriPlain,
                        onExportUriBase64 = onExportUriBase64,
                        onExportZipBackup = onExportZipBackup,
                        onExportLogs = onExportLogs,
                        onImportBackupFile = onImportBackupFile,
                        onClearLogs = onClearLogs,
                        onAuthSuccess = onAuthSuccess,
                        onSignOut = onSignOut,
                        onMigrateLocalToCloud = onMigrateLocalToCloud,
                        onClearData = onClearData,
                        onSideMarginChange = onSideMarginChange,
                        onUiScaleChange = onUiScaleChange,
                        onApplyInterfaceCustomization = onApplyInterfaceCustomization,
                        onResetInterfaceCustomization = onResetInterfaceCustomization,
                        onNotify = onNotify,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            if (section != SettingsSection.MAIN) {
                BackHandler { section = SettingsSection.MAIN }
            } else if (searchQuery.isNotEmpty()) {
                BackHandler { searchQuery = "" }
            }

            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    if (targetState != SettingsSection.MAIN) {
                        (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 8 }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { -it / 10 })
                    } else {
                        (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { -it / 8 }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { it / 10 })
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "settings_single_pane"
            ) { active ->
                if (active == SettingsSection.MAIN) {
                    MainSettingsHub(
                        user = user,
                        localPrefs = localPrefs,
                        settings = settings,
                        routingRulesCount = routingRules.size,
                        coreStatus = coreStatus,
                        compiledConfig = compiledConfig,
                        logCount = logs.size,
                        hasLocalDataToMigrate = hasLocalDataToMigrate,
                        updateState = updateState,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        selectedSection = null,
                        onOpenSection = { section = it },
                        onToggleHwid = { enabled -> onUpdateHwid { it.copy(enabled = enabled) } },
                        onOpenLanguageDialog = { showLanguageDialog = true },
                        onOpenThemeDialog = { showThemeDialog = true },
                        onDynamicColorChange = onDynamicColorChange,
                        onOpenCoreDialog = { showCoreDialog = true },
                        onOpenAboutDialog = { showAboutDialog = true },
                        onOpenSystemVpn = openSystemVpn,
                        onRequestQuickSettingsTile = requestQuickSettingsTile,
                        onSearchAction = { action ->
                            handleSearchAction(action)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    SettingsDetailPane(
                        section = active,
                        showBackButton = true,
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
                        compiledConfig = compiledConfig,
                        logs = logs,
                        hasLocalDataToMigrate = hasLocalDataToMigrate,
                        isMigratingLocal = isMigratingLocal,
                        rootStatus = rootStatus,
                        isRunningRootAction = isRunningRootAction,
                        onNavigateSection = { section = it },
                        onBack = { section = SettingsSection.MAIN },
                        onApplyPreset = onApplyPreset,
                        onUpdateSettings = onUpdateSettings,
                        onRegisterWarp = onRegisterWarp,
                        onScanWarpEndpoints = onScanWarpEndpoints,
                        onSaveWarpAsNode = onSaveWarpAsNode,
                        onSaveAutoSelectSettings = onSaveAutoSelectSettings,
                        onSavePingAutoRefresh = onSavePingAutoRefresh,
                        onAutoPickForService = onAutoPickForService,
                        onPingAll = onPingAll,
                        onAddRule = onAddRule,
                        onToggleRule = onToggleRule,
                        onDeleteRule = onDeleteRule,
                        onLoadInstalledApps = onLoadInstalledApps,
                        onToggleSplitPackage = onToggleSplitPackage,
                        onUpdateHwid = onUpdateHwid,
                        onRegenerateHwid = onRegenerateHwid,
                        onCoreEngineChange = onCoreEngineChange,
                        onSelectTunnelMode = onSelectTunnelMode,
                        onUpdateStealth = onUpdateStealth,
                        onCheckRoot = onCheckRoot,
                        onSetRootVpnIconHidden = onSetRootVpnIconHidden,
                        onClearRootGlobalProxy = onClearRootGlobalProxy,
                        onApplyRootDozeWhitelist = onApplyRootDozeWhitelist,
                        onApplyRootBgUnrestricted = onApplyRootBgUnrestricted,
                        onApplyRootOomNow = onApplyRootOomNow,
                        onExportSingBoxJson = onExportSingBoxJson,
                        onExportUriPlain = onExportUriPlain,
                        onExportUriBase64 = onExportUriBase64,
                        onExportZipBackup = onExportZipBackup,
                        onExportLogs = onExportLogs,
                        onImportBackupFile = onImportBackupFile,
                        onClearLogs = onClearLogs,
                        onAuthSuccess = onAuthSuccess,
                        onSignOut = onSignOut,
                        onMigrateLocalToCloud = onMigrateLocalToCloud,
                        onClearData = onClearData,
                        onSideMarginChange = onSideMarginChange,
                        onUiScaleChange = onUiScaleChange,
                        onApplyInterfaceCustomization = onApplyInterfaceCustomization,
                        onResetInterfaceCustomization = onResetInterfaceCustomization,
                        onNotify = onNotify,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDetailPane(
    section: SettingsSection,
    showBackButton: Boolean,
    user: FirebaseUser?,
    localPrefs: LocalAppPrefs,
    settings: TunnelSettings,
    profiles: List<VpnProfile>,
    isPingingAll: Boolean,
    isRegisteringWarp: Boolean,
    isScanningWarp: Boolean,
    warpScanResults: List<WarpEndpointResult>,
    routingRules: List<RoutingRule>,
    installedApps: List<InstalledAppInfo>,
    compiledConfig: CompiledSingBoxResult,
    logs: List<LogEntry>,
    hasLocalDataToMigrate: Boolean,
    isMigratingLocal: Boolean,
    rootStatus: RootProbeStatus,
    isRunningRootAction: Boolean,
    onNavigateSection: (SettingsSection) -> Unit,
    onBack: () -> Unit,
    onApplyPreset: (IncyPreset) -> Unit,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onRegisterWarp: () -> Unit,
    onScanWarpEndpoints: () -> Unit,
    onSaveWarpAsNode: () -> Unit,
    onSaveAutoSelectSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onSavePingAutoRefresh: (Boolean, Int) -> Unit,
    onAutoPickForService: (serviceId: String, customUrl: String) -> Unit,
    onPingAll: () -> Unit,
    onAddRule: (RoutingRule) -> Unit,
    onToggleRule: (RoutingRule) -> Unit,
    onDeleteRule: (RoutingRule) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onToggleSplitPackage: (String) -> Unit,
    onUpdateHwid: ((HwidConfig) -> HwidConfig) -> Unit,
    onRegenerateHwid: () -> Unit,
    onCoreEngineChange: (CoreEnginePreference) -> Unit,
    onSelectTunnelMode: (TunnelMode) -> Unit,
    onUpdateStealth: ((StealthKeepAliveConfig) -> StealthKeepAliveConfig) -> Unit,
    onCheckRoot: () -> Unit,
    onSetRootVpnIconHidden: (Boolean) -> Unit,
    onClearRootGlobalProxy: () -> Unit,
    onApplyRootDozeWhitelist: (Boolean) -> Unit,
    onApplyRootBgUnrestricted: (Boolean) -> Unit,
    onApplyRootOomNow: () -> Unit,
    onExportSingBoxJson: () -> Unit,
    onExportUriPlain: () -> Unit,
    onExportUriBase64: () -> Unit,
    onExportZipBackup: () -> Unit,
    onExportLogs: () -> Unit,
    onImportBackupFile: () -> Unit,
    onClearLogs: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit,
    onMigrateLocalToCloud: () -> Unit,
    onClearData: () -> Unit,
    onSideMarginChange: (Int) -> Unit = {},
    onUiScaleChange: (Int) -> Unit = {},
    onApplyInterfaceCustomization: (Int, Int) -> Unit = { _, _ -> },
    onResetInterfaceCustomization: () -> Unit = {},
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (section) {
        SettingsSection.ACCOUNT, SettingsSection.MAIN -> AccountSubScreen(
            user = user,
            hasLocalDataToMigrate = hasLocalDataToMigrate,
            isMigratingLocal = isMigratingLocal,
            onAuthSuccess = onAuthSuccess,
            onSignOut = onSignOut,
            onMigrateLocalToCloud = onMigrateLocalToCloud,
            onClearData = onClearData,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.HWID -> HwidSettingsSubScreen(
            hwidConfig = localPrefs.hwid,
            onUpdateHwid = onUpdateHwid,
            onRegenerateHwid = onRegenerateHwid,
            showBackButton = showBackButton,
            onBack = onBack,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.BACKUP -> BackupSubScreen(
            onExportSingBoxJson = onExportSingBoxJson,
            onExportUriPlain = onExportUriPlain,
            onExportUriBase64 = onExportUriBase64,
            onExportZipBackup = onExportZipBackup,
            onImportBackupFile = onImportBackupFile,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.INTERFACE -> InterfaceCustomizationSubScreen(
            localPrefs = localPrefs,
            onSideMarginChange = onSideMarginChange,
            onUiScaleChange = onUiScaleChange,
            onApplyBoth = onApplyInterfaceCustomization,
            onResetDefaults = onResetInterfaceCustomization,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.PRESETS -> PresetsSubScreen(
            settings = settings,
            onApplyPreset = onApplyPreset,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.TLS_TRICKS -> TlsTricksSubScreen(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onNotify = onNotify,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.WARP -> WarpSubScreen(
            settings = settings,
            isRegistering = isRegisteringWarp,
            isScanning = isScanningWarp,
            scanResults = warpScanResults,
            onUpdateSettings = onUpdateSettings,
            onRegisterWarp = onRegisterWarp,
            onScanEndpoints = onScanWarpEndpoints,
            onSaveAsNode = onSaveWarpAsNode,
            onNotify = onNotify,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.AUTO_SELECT -> AutoSelectSettingsSubScreen(
            settings = settings,
            profiles = profiles,
            selectedProfileId = localPrefs.selectedProfileId,
            customServiceTiles = localPrefs.customServiceTiles,
            isPingingAll = isPingingAll,
            pingAutoRefreshEnabled = localPrefs.pingAutoRefreshEnabled,
            pingAutoRefreshMinutes = localPrefs.sanitizedPingAutoRefreshMinutes,
            onPingAll = onPingAll,
            onSaveAutoSelectSettings = onSaveAutoSelectSettings,
            onSavePingAutoRefresh = onSavePingAutoRefresh,
            onAutoPickForService = onAutoPickForService,
            showBackButton = showBackButton,
            onBack = onBack,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.STEALTH_KEEPALIVE -> AdvancedStealthSubScreen(
            stealth = localPrefs.stealth,
            rootStatus = rootStatus,
            isRunningRootAction = isRunningRootAction,
            onSelectTunnelMode = onSelectTunnelMode,
            onUpdateStealth = onUpdateStealth,
            onCheckRoot = onCheckRoot,
            onSetRootVpnIconHidden = onSetRootVpnIconHidden,
            onClearRootGlobalProxy = onClearRootGlobalProxy,
            onApplyRootDozeWhitelist = onApplyRootDozeWhitelist,
            onApplyRootBgUnrestricted = onApplyRootBgUnrestricted,
            onApplyRootOomNow = onApplyRootOomNow,
            showBackButton = showBackButton,
            onBack = onBack,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.CORE_NETWORK -> CoreNetworkSubScreen(
            settings = settings,
            coreEngine = localPrefs.coreEngine,
            onCoreEngineChange = onCoreEngineChange,
            onUpdateSettings = onUpdateSettings,
            onOpenAutoSelect = { onNavigateSection(SettingsSection.AUTO_SELECT) },
            showBackButton = showBackButton,
            onBack = onBack,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.ROUTING -> RoutingSettingsSubScreen(
            settings = settings,
            rules = routingRules,
            onUpdateSettings = onUpdateSettings,
            onAddRule = onAddRule,
            onToggleRule = onToggleRule,
            onDeleteRule = onDeleteRule,
            showBackButton = showBackButton,
            onBack = onBack,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.SPLIT_TUNNEL -> SplitTunnelSubScreen(
            settings = settings,
            installedApps = installedApps,
            onUpdateSettings = onUpdateSettings,
            onLoadInstalledApps = onLoadInstalledApps,
            onToggleSplitPackage = onToggleSplitPackage,
            showBackButton = showBackButton,
            onBack = onBack,
            modifier = modifier
        )

        SettingsSection.LOGS -> LiveLogsSubScreen(
            logs = logs,
            showBackButton = showBackButton,
            onBack = onBack,
            onClear = onClearLogs,
            onExport = onExportLogs,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.JSON_INSPECTOR -> JsonInspectorSubScreen(
            compiled = compiledConfig,
            showBackButton = showBackButton,
            onBack = onBack,
            onExport = onExportSingBoxJson,
            onNotify = onNotify,
            modifier = modifier
        )

        SettingsSection.USER_GUIDE -> SettingsGuideSubScreen(
            showBackButton = showBackButton,
            onBack = onBack,
            onOpenSection = onNavigateSection,
            modifier = modifier
        )
    }
}

@Composable
private fun MainSettingsHub(
    user: FirebaseUser?,
    localPrefs: LocalAppPrefs,
    settings: TunnelSettings,
    routingRulesCount: Int,
    coreStatus: CoreEngineStatus,
    compiledConfig: CompiledSingBoxResult,
    logCount: Int,
    hasLocalDataToMigrate: Boolean,
    updateState: AppUpdateState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedSection: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    onToggleHwid: (Boolean) -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onOpenThemeDialog: () -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onOpenCoreDialog: () -> Unit,
    onOpenAboutDialog: () -> Unit,
    onOpenSystemVpn: () -> Unit,
    onRequestQuickSettingsTile: () -> Unit,
    onSearchAction: (SettingsSearchAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current

    val currentThemeLabel = when (localPrefs.themeMode) {
        ThemeMode.SYSTEM -> strings.themeSystem
        ThemeMode.LIGHT -> strings.themeLight
        ThemeMode.DARK -> strings.themeDark
    }

    val hwidSubtitle = if (localPrefs.hwid.enabled) {
        String.format(strings.hwidNavSubtitleOn, localPrefs.hwid.maskedHwid())
    } else {
        strings.hwidNavSubtitleOff
    }

    val activePresetSummary = when (settings.presetEnum) {
        IncyPreset.BALANCED -> strings.presetBalanced
        IncyPreset.ANTI_DPI -> strings.presetAntiDpi
        IncyPreset.WARP_CHAIN -> strings.presetWarpChain
        IncyPreset.REGIONAL -> strings.presetRegional
        IncyPreset.GLOBAL -> strings.presetGlobal
        IncyPreset.CUSTOM -> strings.presetCustom
    }

    val tlsSummary = remember(settings.tlsConfig, strings.lang) {
        val tls = settings.tlsConfig
        val activeTricks = buildList {
            if (tls.fragmentEnabled) add("Fragment (${tls.fragmentLength})")
            if (tls.recordFragmentEnabled) add("Record Frag")
            if (tls.mixedCaseSni) add("Mixed SNI")
            if (tls.paddingEnabled) add("Padding")
            if (tls.echEnabled) add("ECH")
            if (tls.muxEnabled) add(tls.muxProtocol.uppercase())
        }
        if (activeTricks.isEmpty()) {
            String.format(strings.settingsTlsSummaryBasic, tls.utlsFingerprint)
        } else {
            activeTricks.joinToString(" • ")
        }
    }

    val warpSummary = remember(settings.warpConfig, strings.lang) {
        val w = settings.warpConfig
        if (!w.enabled) {
            strings.settingsWarpOffSummary
        } else {
            val modeLabel = when (w.modeEnum) {
                WarpMode.DIRECT -> strings.warpModeDirect
                WarpMode.WARP_TO_PROXY -> strings.warpModeWarpToProxy
                WarpMode.PROXY_TO_WARP -> strings.warpModeProxyToWarp
                WarpMode.WARP_IN_WARP -> strings.warpModeWarpInWarp
            }
            val endpointShort = w.endpoint.substringBefore(":").ifBlank { "WARP" }
            String.format(strings.settingsWarpOnSummary, modeLabel, endpointShort)
        }
    }

    val engineLabel = when (localPrefs.coreEngine) {
        CoreEnginePreference.AUTO -> "${strings.coreEngineAuto} (sing-box + Xray)"
        CoreEnginePreference.XRAY -> strings.coreEngineXray
        CoreEnginePreference.SING_BOX -> strings.coreEngineSingBox
    }
    val coreSummary = buildString {
        append(engineLabel)
        append(" • ")
        append(settings.tunStack.uppercase())
        append(" • MTU ")
        append(settings.mtu)
        if (settings.fakeIp) append(" • FakeIP")
    }

    val routingSummary = remember(settings.routingFlags, routingRulesCount, strings.lang) {
        val f = settings.routingFlags
        val activeFlags = buildList {
            if (f.globalProxy) {
                add(strings.presetGlobal)
            } else {
                if (f.bypassLan) add("LAN")
                if (f.bypassRegion) add(f.regionCode.uppercase().ifBlank { "RU" })
                if (f.blockAds) add("AdBlock")
                if (f.blockQuic) add("No-QUIC")
            }
        }
        val parts = buildList {
            if (activeFlags.isNotEmpty()) add(activeFlags.joinToString(", "))
            add("$routingRulesCount ${strings.jsonRules}")
        }
        parts.joinToString(" • ")
    }

    val splitAppsSummary = when (settings.splitModeEnum) {
        SplitTunnelMode.ALL -> strings.splitAllAppsSummary
        SplitTunnelMode.BYPASS -> "${strings.splitModeBypass} • ${settings.splitTunnelPackages.size}"
        SplitTunnelMode.ONLY -> "${strings.splitModeOnly} • ${settings.splitTunnelPackages.size}"
    }

    val stealthSummary = remember(localPrefs.stealth, strings.lang) {
        buildList {
            add(
                if (localPrefs.stealth.tunnelMode == TunnelMode.PROXY)
                    "${strings.tunnelModeProxy} :${localPrefs.stealth.sanitizedPort}"
                else strings.tunnelModeTun
            )
            if (localPrefs.stealth.autoDetectDrop) {
                add(String.format(strings.stealthBadgeWatchdog, localPrefs.stealth.sanitizedDropCheckIntervalSec))
            }
            if (localPrefs.stealth.discreetNotification) add(strings.stealthBadgeSilent)
            if (localPrefs.stealth.excludeFromRecents) add(strings.stealthBadgeHidden)
            if (localPrefs.stealth.holdWakeLock) add(strings.stealthBadgeWakeLock)
            if (localPrefs.stealth.rootOomProtect || localPrefs.stealth.rootGlobalProxy) {
                add(strings.stealthBadgeRoot)
            }
        }.joinToString(" • ")
    }

    val autoSelectSummary = remember(
        settings.urlTestToleranceMs,
        settings.autoSelectConfig,
        settings.urlTestIntervalSec,
        localPrefs.pingAutoRefreshEnabled,
        localPrefs.sanitizedPingAutoRefreshMinutes,
        localPrefs.customServiceTiles,
        strings.lang
    ) {
        val strategyTag = when (settings.autoSelectConfig.strategyEnum) {
            AutoSelectStrategy.MAX_SPEED -> strings.autoSelectStrategySpeedTitle
            AutoSelectStrategy.FEWER_SWITCHES -> strings.autoSelectStrategyStableTitle
            AutoSelectStrategy.HIDDIFY, AutoSelectStrategy.CUSTOM -> strings.autoSelectStrategyHiddifyTitle
        }
        val base = String.format(
            strings.autoSelectRulesSummary,
            settings.urlTestToleranceMs,
            settings.autoSelectConfig.fallbackToleranceMs,
            settings.urlTestIntervalSec
        )
        val autoPingNote = if (localPrefs.pingAutoRefreshEnabled) {
            String.format(strings.autoPingSummaryEvery, localPrefs.sanitizedPingAutoRefreshMinutes)
        } else {
            strings.autoPingSummaryOff
        }
        val svcTarget = settings.autoSelectConfig.resolveTargetService(localPrefs.customServiceTiles)
        buildString {
            append(strategyTag)
            append(" • ")
            append(base)
            append(" • ")
            append(autoPingNote)
            if (svcTarget != null) {
                append(" • ")
                append(String.format(strings.autoSelectServiceActiveSummary, svcTarget.name))
            }
        }
    }

    val isDynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val searchCatalog = remember(strings.lang, isDynamicSupported) {
        SettingsSearchCatalog.buildEntries(strings, includeDynamicColor = isDynamicSupported)
    }
    val searchResults = remember(searchCatalog, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else SettingsSearchCatalog.filter(searchCatalog, searchQuery)
    }

    val sideMargin = LocalHorizontalMargin.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp),
            contentPadding = PaddingValues(horizontal = sideMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Expressive Android 15/16 Header + Docked Search Pill
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.navSettings,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = strings.settingsSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SettingsSearchBarPill(
                        query = searchQuery,
                        placeholder = strings.settingsSearchPlaceholder,
                        clearDescription = strings.close,
                        onQueryChange = onSearchQueryChange
                    )
                }
            }

            if (searchQuery.isNotBlank()) {
                if (searchResults.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = String.format(strings.settingsSearchEmpty, searchQuery.trim()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(searchResults, key = { _, item -> item.id }) { idx, entry ->
                        val pos = when {
                            searchResults.size == 1 -> SegmentPosition.SINGLE
                            idx == 0 -> SegmentPosition.TOP
                            idx == searchResults.lastIndex -> SegmentPosition.BOTTOM
                            else -> SegmentPosition.MIDDLE
                        }
                        val isEntrySelected = (entry.action as? SettingsSearchAction.OpenSection)?.section == selectedSection
                        SettingsExpressiveRow(
                            icon = searchActionIcon(entry.action),
                            iconBg = if (isEntrySelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            iconTint = if (isEntrySelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            title = entry.title,
                            subtitle = "${entry.category} • ${entry.subtitle}",
                            position = pos,
                            selected = isEntrySelected,
                            onClick = { onSearchAction(entry.action) },
                            modifier = Modifier.testTag("settings_search_result_${entry.id}")
                        )
                    }
                }
            } else {
                if (updateState is AppUpdateState.UpdateAvailable) {
                    item {
                        Surface(
                            onClick = onOpenAboutDialog,
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_update_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.SystemUpdate,
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = String.format(strings.updateAvailableTitle, updateState.info.latestTag),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = strings.updateBannerDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // 1. Profile & Data (Account, HWID, Backup/Import)
                item {
                    SettingsExpressiveGroup(label = strings.settingsGroupProfileData) {
                        SettingsAccountRow(
                            user = user,
                            hasLocalDataToMigrate = hasLocalDataToMigrate,
                            selected = selectedSection == SettingsSection.ACCOUNT,
                            position = SegmentPosition.TOP,
                            onClick = { onOpenSection(SettingsSection.ACCOUNT) }
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Fingerprint,
                            iconBg = if (localPrefs.hwid.enabled)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = if (localPrefs.hwid.enabled)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.hwidTitle,
                            subtitle = hwidSubtitle,
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.HWID,
                            onClick = { onOpenSection(SettingsSection.HWID) },
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Switch(
                                        checked = localPrefs.hwid.enabled,
                                        onCheckedChange = onToggleHwid,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_hwid_quick_switch")
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            modifier = Modifier.testTag("settings_hwid_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Archive,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.exportTitle,
                            subtitle = strings.settingsItemBackupDesc,
                            position = SegmentPosition.BOTTOM,
                            selected = selectedSection == SettingsSection.BACKUP,
                            onClick = { onOpenSection(SettingsSection.BACKUP) },
                            modifier = Modifier.testTag("settings_backup_row")
                        )
                    }
                }

                // 2. Appearance (Language, Theme, Interface Customization, Dynamic Color)
                item {
                    val interfaceSummary = String.format(
                        strings.interfaceSummaryFormat,
                        localPrefs.sanitizedSideMarginDp,
                        localPrefs.sanitizedUiScalePercent
                    )
                    SettingsExpressiveGroup(label = strings.settingsGroupAppearance) {
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Language,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.languageLabel,
                            subtitle = localPrefs.language.nativeName,
                            position = SegmentPosition.TOP,
                            selected = false,
                            onClick = onOpenLanguageDialog,
                            modifier = Modifier.testTag("settings_language_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Palette,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.themeLabel,
                            subtitle = currentThemeLabel,
                            position = SegmentPosition.MIDDLE,
                            selected = false,
                            onClick = onOpenThemeDialog,
                            modifier = Modifier.testTag("settings_theme_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Tune,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.interfaceTitle,
                            subtitle = interfaceSummary,
                            position = if (isDynamicSupported) SegmentPosition.MIDDLE else SegmentPosition.BOTTOM,
                            selected = selectedSection == SettingsSection.INTERFACE,
                            onClick = { onOpenSection(SettingsSection.INTERFACE) },
                            modifier = Modifier.testTag("settings_interface_row")
                        )
                        if (isDynamicSupported) {
                            SettingsExpressiveRow(
                                icon = Icons.Outlined.ColorLens,
                                iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                title = strings.dynamicColorLabel,
                                subtitle = strings.dynamicColorDesc,
                                position = SegmentPosition.BOTTOM,
                                selected = false,
                                onClick = { onDynamicColorChange(!localPrefs.dynamicColor) },
                                trailing = {
                                    Switch(
                                        checked = localPrefs.dynamicColor,
                                        onCheckedChange = onDynamicColorChange,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                },
                                modifier = Modifier.testTag("settings_dynamic_color_row")
                            )
                        }
                    }
                }

                // 3. Bypass & Presets (formerly Tuning: Presets, TLS Tricks, WARP)
                item {
                    SettingsExpressiveGroup(label = strings.settingsGroupBypass) {
                        SettingsExpressiveRow(
                            icon = Icons.Rounded.Tune,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.tuningPresets,
                            subtitle = "${strings.presetActiveLabel}: $activePresetSummary",
                            position = SegmentPosition.TOP,
                            selected = selectedSection == SettingsSection.PRESETS,
                            onClick = { onOpenSection(SettingsSection.PRESETS) },
                            modifier = Modifier.testTag("settings_presets_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Security,
                            iconBg = if (settings.tlsConfig.fragmentEnabled || settings.tlsConfig.echEnabled)
                                MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = if (settings.tlsConfig.fragmentEnabled || settings.tlsConfig.echEnabled)
                                MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.tuningTls,
                            subtitle = tlsSummary,
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.TLS_TRICKS,
                            onClick = { onOpenSection(SettingsSection.TLS_TRICKS) },
                            modifier = Modifier.testTag("settings_tls_tricks_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Public,
                            iconBg = if (settings.warpConfig.enabled)
                                MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = if (settings.warpConfig.enabled)
                                MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.warpEnableTitle,
                            subtitle = warpSummary,
                            position = SegmentPosition.BOTTOM,
                            selected = selectedSection == SettingsSection.WARP,
                            onClick = { onOpenSection(SettingsSection.WARP) },
                            modifier = Modifier.testTag("settings_warp_row")
                        )
                    }
                }

                // 4. VPN & Network (Auto-Select & Auto-Ping, Tunnel/Stability/Stealth, Core/DNS/TUN)
                item {
                    SettingsExpressiveGroup(label = strings.settingsGroupConnection) {
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Speed,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.autoSelectSettingsTitle,
                            subtitle = autoSelectSummary,
                            position = SegmentPosition.TOP,
                            selected = selectedSection == SettingsSection.AUTO_SELECT,
                            onClick = { onOpenSection(SettingsSection.AUTO_SELECT) },
                            modifier = Modifier.testTag("settings_auto_select_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Shield,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.stealthSettingsTitle,
                            subtitle = stealthSummary,
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.STEALTH_KEEPALIVE,
                            onClick = { onOpenSection(SettingsSection.STEALTH_KEEPALIVE) },
                            modifier = Modifier.testTag("settings_stealth_keepalive_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Router,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.coreNetworkTitle,
                            subtitle = coreSummary,
                            position = SegmentPosition.BOTTOM,
                            selected = selectedSection == SettingsSection.CORE_NETWORK,
                            onClick = { onOpenSection(SettingsSection.CORE_NETWORK) },
                            modifier = Modifier.testTag("settings_core_network_row")
                        )
                    }
                }

                // 5. Routing & System Integration
                item {
                    SettingsExpressiveGroup(label = strings.settingsGroupRoutingSystem) {
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.AltRoute,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.settingsItemRoutingTitle,
                            subtitle = routingSummary,
                            position = SegmentPosition.TOP,
                            selected = selectedSection == SettingsSection.ROUTING,
                            onClick = { onOpenSection(SettingsSection.ROUTING) },
                            modifier = Modifier.testTag("settings_routing_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Apps,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.settingsItemAppsTitle,
                            subtitle = splitAppsSummary,
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.SPLIT_TUNNEL,
                            onClick = { onOpenSection(SettingsSection.SPLIT_TUNNEL) },
                            modifier = Modifier.testTag("settings_split_tunnel_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.VpnKey,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.openSystemVpn,
                            subtitle = strings.openSystemVpnDesc,
                            position = SegmentPosition.MIDDLE,
                            selected = false,
                            onClick = onOpenSystemVpn,
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier.testTag("settings_system_vpn_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.DashboardCustomize,
                            iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.qsSystemTileTitle,
                            subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                                strings.qsSystemTileDescApi33
                            else strings.qsSystemTileDescLegacy,
                            position = SegmentPosition.BOTTOM,
                            selected = false,
                            onClick = onRequestQuickSettingsTile,
                            modifier = Modifier.testTag("settings_quick_settings_tile_row")
                        )
                    }
                }

                // 6. Diagnostics & About
                item {
                    val aboutSubtitle = when (updateState) {
                        is AppUpdateState.UpdateAvailable ->
                            String.format(strings.updateAvailableTitle, updateState.info.latestTag)
                        else ->
                            strings.settingsItemAboutDesc.replace("1.0.0", BuildConfig.VERSION_NAME)
                    }
                    SettingsExpressiveGroup(label = strings.settingsGroupDiagnosticsAbout) {
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Terminal,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.openLiveLogs,
                            subtitle = "$logCount ${strings.settingsEventsCount}",
                            position = SegmentPosition.TOP,
                            selected = selectedSection == SettingsSection.LOGS,
                            onClick = { onOpenSection(SettingsSection.LOGS) },
                            modifier = Modifier.testTag("open_live_logs_button")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Code,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.openJsonInspector,
                            subtitle = "${compiledConfig.outboundCount} ${strings.jsonOutbounds} • ${compiledConfig.routeRuleCount} ${strings.jsonRules} • ${compiledConfig.lineCount} ${strings.jsonLines}",
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.JSON_INSPECTOR,
                            onClick = { onOpenSection(SettingsSection.JSON_INSPECTOR) },
                            modifier = Modifier.testTag("open_json_inspector_button")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.AutoMirrored.Outlined.MenuBook,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.settingsGuideTitle,
                            subtitle = strings.settingsGuideDesc,
                            position = SegmentPosition.MIDDLE,
                            selected = selectedSection == SettingsSection.USER_GUIDE,
                            onClick = { onOpenSection(SettingsSection.USER_GUIDE) },
                            modifier = Modifier.testTag("settings_user_guide_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Memory,
                            iconBg = if (coreStatus == CoreEngineStatus.NATIVE_LIBBOX)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = if (coreStatus == CoreEngineStatus.NATIVE_LIBBOX)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.tertiary,
                            title = strings.settingsItemCoreEngine,
                            subtitle = if (coreStatus == CoreEngineStatus.NATIVE_LIBBOX)
                                strings.coreNativeBadge else strings.coreControlBadge,
                            position = SegmentPosition.MIDDLE,
                            selected = false,
                            onClick = onOpenCoreDialog,
                            modifier = Modifier.testTag("settings_core_engine_row")
                        )
                        SettingsExpressiveRow(
                            icon = Icons.Outlined.Info,
                            iconBg = if (updateState is AppUpdateState.UpdateAvailable)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = if (updateState is AppUpdateState.UpdateAvailable)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.aboutTitle,
                            subtitle = aboutSubtitle,
                            position = SegmentPosition.BOTTOM,
                            selected = false,
                            onClick = onOpenAboutDialog,
                            modifier = Modifier.testTag("settings_about_row")
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsSearchBarPill(
    query: String,
    placeholder: String,
    clearDescription: String,
    onQueryChange: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { onQueryChange(it.take(80)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("settings_search_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = clearDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsExpressiveGroup(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsAccountRow(
    user: FirebaseUser?,
    hasLocalDataToMigrate: Boolean,
    selected: Boolean,
    position: SegmentPosition,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current
    val shape = segmentShape(position)
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag("settings_account_row")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (user != null) {
                if (user.photoUrl != null) {
                    AsyncImage(
                        model = user.photoUrl,
                        contentDescription = user.displayName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (user.displayName?.firstOrNull()
                                ?: user.email?.firstOrNull() ?: 'H').uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName?.ifBlank { null } ?: "Google Account",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.CloudDone,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (hasLocalDataToMigrate)
                                strings.migrateLocalTitle
                            else user.email?.takeIf { it.isNotBlank() } ?: strings.cloudSynced,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasLocalDataToMigrate)
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Smartphone,
                        contentDescription = strings.localModeBadge,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.localModeBadge,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = strings.localModeSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsExpressiveRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    position: SegmentPosition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val shape = segmentShape(position)
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsIconBadge(icon = icon, containerColor = iconBg, contentColor = iconTint)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                trailing()
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun searchActionIcon(action: SettingsSearchAction): ImageVector = when (action) {
    is SettingsSearchAction.OpenSection -> when (action.section) {
        SettingsSection.MAIN, SettingsSection.ACCOUNT -> Icons.Outlined.Smartphone
        SettingsSection.HWID -> Icons.Outlined.Fingerprint
        SettingsSection.BACKUP -> Icons.Outlined.Archive
        SettingsSection.INTERFACE -> Icons.Outlined.Tune
        SettingsSection.PRESETS -> Icons.Rounded.Tune
        SettingsSection.TLS_TRICKS -> Icons.Outlined.Security
        SettingsSection.WARP -> Icons.Outlined.Public
        SettingsSection.AUTO_SELECT -> Icons.Outlined.Speed
        SettingsSection.STEALTH_KEEPALIVE -> Icons.Outlined.Shield
        SettingsSection.CORE_NETWORK -> Icons.Outlined.Router
        SettingsSection.ROUTING -> Icons.Outlined.AltRoute
        SettingsSection.SPLIT_TUNNEL -> Icons.Outlined.Apps
        SettingsSection.LOGS -> Icons.Outlined.Terminal
        SettingsSection.JSON_INSPECTOR -> Icons.Outlined.Code
        SettingsSection.USER_GUIDE -> Icons.AutoMirrored.Outlined.MenuBook
    }
    SettingsSearchAction.OpenLanguageDialog -> Icons.Outlined.Language
    SettingsSearchAction.OpenThemeDialog -> Icons.Outlined.Palette
    SettingsSearchAction.ToggleDynamicColor -> Icons.Outlined.ColorLens
    SettingsSearchAction.OpenCoreDialog -> Icons.Outlined.Memory
    SettingsSearchAction.OpenAboutDialog -> Icons.Outlined.Info
    SettingsSearchAction.OpenSystemVpn -> Icons.Outlined.VpnKey
    SettingsSearchAction.RequestQuickSettingsTile -> Icons.Outlined.DashboardCustomize
}

@Composable
private fun SettingsAboutDialog(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onOpenCoreGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val openBrowser: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(strings.aboutTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.aboutSubtitle.replace("1.0.0", BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = strings.aboutLicense,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(strings.aboutCredits, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = { openBrowser(AppUpdateChecker.GITHUB_REPO_URL) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_github_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(strings.aboutGithubButton)
                }
                FilledTonalButton(
                    onClick = onCheckForUpdates,
                    enabled = updateState !is AppUpdateState.Checking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_check_updates_button")
                ) {
                    if (updateState is AppUpdateState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.updateChecking)
                    } else {
                        Icon(
                            Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.updateCheckButton)
                    }
                }
                when (updateState) {
                    is AppUpdateState.UpdateAvailable -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = String.format(
                                        strings.updateAvailableInline,
                                        updateState.info.latestTag,
                                        BuildConfig.VERSION_NAME
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (updateState.info.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = updateState.info.releaseNotes.take(240),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = {
                                        openBrowser(updateState.info.apkDownloadUrl ?: updateState.info.releaseUrl)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("about_download_update_button")
                                ) {
                                    Text(strings.updateDownloadButton)
                                }
                            }
                        }
                    }
                    is AppUpdateState.UpToDate -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = String.format(strings.updateUpToDate, updateState.info.latestTag),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    is AppUpdateState.Error -> {
                        Text(
                            text = "${strings.updateCheckFailed}: ${updateState.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> {
                        Text(
                            text = strings.updateLatestTagOnlyNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onOpenCoreGuide,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_libbox_guide_button")
                ) {
                    Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.aboutLibboxGuide)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
private fun SettingsLanguageDialog(
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.languageLabel) },
        text = {
            Column {
                AppLanguage.entries.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectLanguage(lang) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("lang_${lang.code}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentLanguage == lang,
                            onClick = null
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(lang.nativeName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun SettingsThemeDialog(
    currentMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val modes = listOf(
        ThemeMode.SYSTEM to strings.themeSystem,
        ThemeMode.LIGHT to strings.themeLight,
        ThemeMode.DARK to strings.themeDark
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.themeLabel) },
        text = {
            Column {
                modes.forEach { (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentMode == mode,
                            onClick = null
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
internal fun SettingsIconBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
    }
}
