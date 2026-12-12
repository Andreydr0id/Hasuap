package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.model.CoreEngineStatus
import com.example.model.InstalledAppInfo
import com.example.model.LogEntry
import com.example.model.RoutingRule
import com.example.model.SplitTunnelMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.ui.theme.ThemeMode
import com.example.vpn.HasuapQuickSettingsTileService
import com.example.vpn.RootProbeStatus
import com.google.firebase.auth.FirebaseUser

enum class SettingsSection {
    MAIN,
    HWID,
    AUTO_SELECT,
    ROUTING,
    SPLIT_TUNNEL,
    CORE_NETWORK,
    STEALTH_KEEPALIVE,
    BACKUP,
    ACCOUNT,
    LOGS,
    JSON_INSPECTOR
}

@Composable
fun SettingsScreen(
    user: FirebaseUser?,
    localPrefs: LocalAppPrefs,
    settings: TunnelSettings,
    profiles: List<VpnProfile> = emptyList(),
    isPingingAll: Boolean = false,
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
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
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
    var section by remember { mutableStateOf(SettingsSection.MAIN) }

    LaunchedEffect(requestedSection) {
        if (requestedSection != null) {
            section = requestedSection
            onConsumeRequestedSection()
        }
    }

    when (section) {
        SettingsSection.HWID -> {
            BackHandler { section = SettingsSection.MAIN }
            HwidSettingsSubScreen(
                hwidConfig = localPrefs.hwid,
                onUpdateHwid = onUpdateHwid,
                onRegenerateHwid = onRegenerateHwid,
                onBack = { section = SettingsSection.MAIN },
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.AUTO_SELECT -> {
            BackHandler { section = SettingsSection.MAIN }
            AutoSelectSettingsSubScreen(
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
                onBack = { section = SettingsSection.MAIN },
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.ROUTING -> {
            BackHandler { section = SettingsSection.MAIN }
            RoutingSettingsSubScreen(
                settings = settings,
                rules = routingRules,
                onUpdateSettings = onUpdateSettings,
                onAddRule = onAddRule,
                onToggleRule = onToggleRule,
                onDeleteRule = onDeleteRule,
                onBack = { section = SettingsSection.MAIN },
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.SPLIT_TUNNEL -> {
            BackHandler { section = SettingsSection.MAIN }
            SplitTunnelSubScreen(
                settings = settings,
                installedApps = installedApps,
                onUpdateSettings = onUpdateSettings,
                onLoadInstalledApps = onLoadInstalledApps,
                onToggleSplitPackage = onToggleSplitPackage,
                onBack = { section = SettingsSection.MAIN },
                modifier = modifier
            )
        }

        SettingsSection.CORE_NETWORK -> {
            BackHandler { section = SettingsSection.MAIN }
            CoreNetworkSubScreen(
                settings = settings,
                coreEngine = localPrefs.coreEngine,
                onCoreEngineChange = onCoreEngineChange,
                onUpdateSettings = onUpdateSettings,
                onOpenAutoSelect = { section = SettingsSection.AUTO_SELECT },
                onBack = { section = SettingsSection.MAIN },
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.STEALTH_KEEPALIVE -> {
            BackHandler { section = SettingsSection.MAIN }
            AdvancedStealthSubScreen(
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
                onBack = { section = SettingsSection.MAIN },
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.BACKUP -> {
            BackHandler { section = SettingsSection.MAIN }
            BackupSubScreen(
                onExportSingBoxJson = onExportSingBoxJson,
                onExportUriPlain = onExportUriPlain,
                onExportUriBase64 = onExportUriBase64,
                onExportZipBackup = onExportZipBackup,
                onImportBackupFile = onImportBackupFile,
                onBack = { section = SettingsSection.MAIN },
                modifier = modifier
            )
        }

        SettingsSection.ACCOUNT -> {
            BackHandler { section = SettingsSection.MAIN }
            AccountSubScreen(
                user = user,
                hasLocalDataToMigrate = hasLocalDataToMigrate,
                isMigratingLocal = isMigratingLocal,
                onAuthSuccess = onAuthSuccess,
                onSignOut = onSignOut,
                onMigrateLocalToCloud = onMigrateLocalToCloud,
                onClearData = onClearData,
                onBack = { section = SettingsSection.MAIN },
                modifier = modifier
            )
        }

        SettingsSection.LOGS -> {
            BackHandler { section = SettingsSection.MAIN }
            LiveLogsSubScreen(
                logs = logs,
                onBack = { section = SettingsSection.MAIN },
                onClear = onClearLogs,
                onExport = onExportLogs,
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.JSON_INSPECTOR -> {
            BackHandler { section = SettingsSection.MAIN }
            JsonInspectorSubScreen(
                compiled = compiledConfig,
                onBack = { section = SettingsSection.MAIN },
                onExport = onExportSingBoxJson,
                onNotify = onNotify,
                modifier = modifier
            )
        }

        SettingsSection.MAIN -> {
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
                onCheckForUpdates = onCheckForUpdates,
                onNotify = onNotify,
                onOpenSection = { section = it },
                onToggleHwid = { enabled -> onUpdateHwid { it.copy(enabled = enabled) } },
                onLanguageChange = onLanguageChange,
                onThemeModeChange = onThemeModeChange,
                onDynamicColorChange = onDynamicColorChange,
                modifier = modifier
            )
        }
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
    onCheckForUpdates: () -> Unit,
    onNotify: (String) -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    onToggleHwid: (Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    var showCoreDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    if (showCoreDialog) {
        CoreEngineInfoDialog(status = coreStatus, onDismiss = { showCoreDialog = false })
    }

    if (showAboutDialog) {
        val openBrowser: (String) -> Unit = { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.aboutSubtitle.replace("1.0.0", BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = strings.aboutLicense,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.aboutCredits,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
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
                    when (val upd = updateState) {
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
                                            upd.info.latestTag,
                                            BuildConfig.VERSION_NAME
                                        ),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (upd.info.releaseNotes.isNotBlank()) {
                                        Text(
                                            text = upd.info.releaseNotes.take(240),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            openBrowser(upd.info.apkDownloadUrl ?: upd.info.releaseUrl)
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
                                    text = String.format(strings.updateUpToDate, upd.info.latestTag),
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
                                text = "${strings.updateCheckFailed}: ${upd.message}",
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
                        onClick = {
                            showAboutDialog = false
                            showCoreDialog = true
                        },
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
                TextButton(onClick = { showAboutDialog = false }) { Text(strings.close) }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(strings.languageLabel) },
            text = {
                Column {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onLanguageChange(lang)
                                    showLanguageDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("lang_${lang.code}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = localPrefs.language == lang,
                                onClick = null
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(lang.nativeName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showThemeDialog) {
        val modes = listOf(
            ThemeMode.SYSTEM to strings.themeSystem,
            ThemeMode.LIGHT to strings.themeLight,
            ThemeMode.DARK to strings.themeDark
        )
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(strings.themeLabel) },
            text = {
                Column {
                    modes.forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onThemeModeChange(mode)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = localPrefs.themeMode == mode,
                                onClick = null
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) { Text(strings.cancel) }
            }
        )
    }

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
            append(base)
            append(" • ")
            append(autoPingNote)
            if (svcTarget != null) {
                append(" • ")
                append(String.format(strings.autoSelectServiceActiveSummary, svcTarget.name))
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.navSettings,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = strings.settingsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (updateState is AppUpdateState.UpdateAvailable) {
                item {
                    Surface(
                        onClick = { showAboutDialog = true },
                        shape = RoundedCornerShape(20.dp),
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

            // 1. Profile & Data (Account, Subscription HWID, Backup/Import)
            item {
                SettingsGroupBlock(label = strings.settingsGroupProfileData) {
                    Surface(
                        onClick = { onOpenSection(SettingsSection.ACCOUNT) },
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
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
                                            .size(42.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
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
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Smartphone,
                                        contentDescription = strings.localModeBadge,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(21.dp)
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
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Fingerprint,
                        iconBg = if (localPrefs.hwid.enabled)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        iconTint = if (localPrefs.hwid.enabled)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = strings.hwidTitle,
                        subtitle = hwidSubtitle,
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
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Archive,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        title = strings.exportTitle,
                        subtitle = strings.settingsItemBackupDesc,
                        onClick = { onOpenSection(SettingsSection.BACKUP) },
                        modifier = Modifier.testTag("settings_backup_row")
                    )
                }
            }

            // 2. VPN & Network (Auto-Select & Auto-Ping, Tunnel/Stability/Stealth, Core/DNS/TUN)
            item {
                SettingsGroupBlock(label = strings.settingsGroupConnection) {
                    SettingsGroupRow(
                        icon = Icons.Outlined.Speed,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = strings.autoSelectSettingsTitle,
                        subtitle = autoSelectSummary,
                        onClick = { onOpenSection(SettingsSection.AUTO_SELECT) },
                        modifier = Modifier.testTag("settings_auto_select_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Shield,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        title = strings.stealthSettingsTitle,
                        subtitle = stealthSummary,
                        onClick = { onOpenSection(SettingsSection.STEALTH_KEEPALIVE) },
                        modifier = Modifier.testTag("settings_stealth_keepalive_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Router,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        title = strings.coreNetworkTitle,
                        subtitle = coreSummary,
                        onClick = { onOpenSection(SettingsSection.CORE_NETWORK) },
                        modifier = Modifier.testTag("settings_core_network_row")
                    )
                }
            }

            // 3. Routing & System Integration
            item {
                SettingsGroupBlock(label = strings.settingsGroupRoutingSystem) {
                    SettingsGroupRow(
                        icon = Icons.Outlined.AltRoute,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        title = strings.settingsItemRoutingTitle,
                        subtitle = routingSummary,
                        onClick = { onOpenSection(SettingsSection.ROUTING) },
                        modifier = Modifier.testTag("settings_routing_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Apps,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        title = strings.settingsItemAppsTitle,
                        subtitle = splitAppsSummary,
                        onClick = { onOpenSection(SettingsSection.SPLIT_TUNNEL) },
                        modifier = Modifier.testTag("settings_split_tunnel_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.VpnKey,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = strings.openSystemVpn,
                        subtitle = strings.openSystemVpnDesc,
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS)) }
                        },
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
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.DashboardCustomize,
                        iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = strings.qsSystemTileTitle,
                        subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                            strings.qsSystemTileDescApi33
                        else strings.qsSystemTileDescLegacy,
                        onClick = {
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
                        },
                        modifier = Modifier.testTag("settings_quick_settings_tile_row")
                    )
                }
            }

            // 4. Appearance
            item {
                SettingsGroupBlock(label = strings.settingsGroupAppearance) {
                    SettingsGroupRow(
                        icon = Icons.Outlined.Language,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        title = strings.languageLabel,
                        subtitle = localPrefs.language.nativeName,
                        onClick = { showLanguageDialog = true },
                        modifier = Modifier.testTag("settings_language_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Palette,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = strings.themeLabel,
                        subtitle = currentThemeLabel,
                        onClick = { showThemeDialog = true },
                        modifier = Modifier.testTag("settings_theme_row")
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsRowDivider()
                        SettingsGroupRow(
                            icon = Icons.Outlined.ColorLens,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.dynamicColorLabel,
                            subtitle = strings.dynamicColorDesc,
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

            // 5. Diagnostics & About
            item {
                val aboutSubtitle = when (updateState) {
                    is AppUpdateState.UpdateAvailable ->
                        String.format(strings.updateAvailableTitle, updateState.info.latestTag)
                    else ->
                        strings.settingsItemAboutDesc.replace("1.0.0", BuildConfig.VERSION_NAME)
                }
                SettingsGroupBlock(label = strings.settingsGroupDiagnosticsAbout) {
                    SettingsGroupRow(
                        icon = Icons.Outlined.Terminal,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        title = strings.openLiveLogs,
                        subtitle = "$logCount ${strings.settingsEventsCount}",
                        onClick = { onOpenSection(SettingsSection.LOGS) },
                        modifier = Modifier.testTag("open_live_logs_button")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Code,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        title = strings.openJsonInspector,
                        subtitle = "${compiledConfig.outboundCount} ${strings.jsonOutbounds} • ${compiledConfig.routeRuleCount} ${strings.jsonRules} • ${compiledConfig.lineCount} ${strings.jsonLines}",
                        onClick = { onOpenSection(SettingsSection.JSON_INSPECTOR) },
                        modifier = Modifier.testTag("open_json_inspector_button")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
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
                        onClick = { showCoreDialog = true },
                        modifier = Modifier.testTag("settings_core_engine_row")
                    )
                    SettingsRowDivider()
                    SettingsGroupRow(
                        icon = Icons.Outlined.Info,
                        iconBg = if (updateState is AppUpdateState.UpdateAvailable)
                            MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        iconTint = if (updateState is AppUpdateState.UpdateAvailable)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        title = strings.aboutTitle,
                        subtitle = aboutSubtitle,
                        onClick = { showAboutDialog = true },
                        modifier = Modifier.testTag("settings_about_row")
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsGroupBlock(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsGroupRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBadge(icon = icon, containerColor = iconBg, contentColor = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SettingsIconBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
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

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}
