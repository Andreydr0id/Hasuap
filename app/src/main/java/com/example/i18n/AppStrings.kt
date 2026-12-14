package com.example.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val nativeName: String) {
    RU("ru", "Русский"),
    EN("en", "English");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code == raw } ?: RU
    }
}

/**
 * Interface-backed localization table (zero constructor parameters) to avoid the
 * JVM/DEX 255-argument-register limit that triggers VerifyError on huge data classes.
 */
@Immutable
interface AppStrings {
    val lang: AppLanguage
    // Auth
    val authTagline: String
    val authSubtitle: String
    val authFeatureSingBox: String
    val authFeatureHiddify: String
    val authFeatureIncy: String
    val authFeatureTlsWarp: String
    val authSignInGoogle: String
    val authSigningIn: String
    val authPrivacyNote: String
    val authErrorMissingConfig: String
    // Nav
    val navHome: String
    val navProxies: String
    val navSettings: String
    // Dashboard
    val statusDisconnected: String
    val statusTesting: String
    val statusConnecting: String
    val statusConnected: String
    val statusControlPlane: String
    val statusError: String
    val tapToConnect: String
    val tapToDisconnect: String
    val autoSelectTitle: String
    val modeUrlTest: String
    val modeFallback: String
    val modeManual: String
    val activeNode: String
    val noNodeSelected: String
    val addFirstServer: String
    val pingAll: String
    val pingActive: String
    val pingViaTunnel: String
    val pingViaTcp: String
    val msgActivePingTimeout: String
    val testing: String
    // Service reachability test
    val serviceCheckTitle: String
    val serviceCheckRun: String
    val serviceCheckStop: String
    val serviceCheckModeTunnel: String
    val serviceCheckModeDirect: String
    val serviceCheckOk: String
    val serviceCheckGeo: String
    val serviceCheckBlocked: String
    val serviceCheckTlsBlock: String
    val serviceCheckDnsError: String
    val serviceCheckConnReset: String
    val serviceCheckShowMore: String
    val serviceCheckShowLess: String
    val serviceCheckHint: String
    val serviceCheckDone: String
    // Best server picker per service
    val servicePickerTitle: String
    val servicePickerSubtitle: String
    val servicePickerAction: String
    val servicePickerStart: String
    val servicePickerRescan: String
    val servicePickerCustomChip: String
    val servicePickerCustomLabel: String
    val servicePickerCustomHint: String
    val servicePickerCustomInvalid: String
    val servicePickerScopeAll: String
    val servicePickerScopeFav: String
    val servicePickerBestFor: String
    val servicePickerConnect: String
    val servicePickerSwitch: String
    val servicePickerActive: String
    val servicePickerNoServers: String
    val servicePickerNoAvailable: String
    val servicePickerIdleHint: String
    val servicePickerDone: String
    val servicePickerDoneNone: String
    val servicePickerSelectedMsg: String
    val servicePickerFindFor: String
    val servicePickerPending: String
    val quickTogglesTitle: String
    val toggleTlsFrag: String
    val toggleWarp: String
    val toggleAdBlock: String
    val toggleBypassLan: String
    val toggleBypassRegion: String
    val toggleBlockQuic: String
    val toggleGlobalProxy: String
    val toggleFakeIp: String
    val toggleMux: String
    val toggleMixedCaseSni: String
    val toggleRecordFrag: String
    val toggleTlsPadding: String
    val toggleEch: String
    val toggleTunnelMode: String
    val toggleDiscreetNotif: String
    // Android 13+ Quick Settings tile editor
    val tilesEditButton: String
    val tilesEditorTitle: String
    val tilesTabQuickSetup: String
    val tilesTabServices: String
    val tilesActiveSection: String
    val tilesAvailableSection: String
    val tilesDragHint: String
    val tilesDropToRemove: String
    val tilesEmptyActive: String
    val tilesAllAdded: String
    val tilesReset: String
    val tilesDone: String
    val tilesResetDone: String
    val tilesQuickEmptyHint: String
    val tilesServiceEmptyHint: String
    val tilesStateOn: String
    val tilesStateOff: String
    val tilesMoveEarlier: String
    val tilesMoveLater: String
    val tilesAddTile: String
    val tilesRemoveTile: String
    val tilesCreateCustomButton: String
    val tilesCustomNewQuickTitle: String
    val tilesCustomEditQuickTitle: String
    val tilesCustomNewServiceTitle: String
    val tilesCustomEditServiceTitle: String
    val tilesCustomNameLabel: String
    val tilesCustomNameHintQuick: String
    val tilesCustomNameHintService: String
    val tilesCustomUrlLabel: String
    val tilesCustomUrlHint: String
    val tilesCustomActionTypeLabel: String
    val tilesActionSwitchProfile: String
    val tilesActionApplyPreset: String
    val tilesActionToggleRule: String
    val tilesActionSelectionMode: String
    val tilesActionCoreEngine: String
    val tilesCustomTargetLabel: String
    val tilesCustomNoProfiles: String
    val tilesCustomNewDomainRuleOption: String
    val tilesCustomRuleDomainLabel: String
    val tilesCustomIconLabel: String
    val tilesCustomAccentLabel: String
    val tilesCustomProbeRuleLabel: String
    val tilesProbeAuto: String
    val tilesProbeStandard: String
    val tilesProbeStrictGeo: String
    val tilesCustomSaved: String
    val tilesCustomDeleted: String
    val tilesCustomTargetMissing: String
    val tilesCustomActive: String
    val tilesCustomSwitch: String
    val tilesCustomRuleMissing: String
    val tilesEditCustom: String
    val tilesDeleteCustom: String
    val telemetryTitle: String
    val download: String
    val upload: String
    val sessionTime: String
    val cloudSynced: String
    val coreNativeBadge: String
    val coreControlBadge: String
    val coreDialogTitle: String
    val coreDialogNativeBody: String
    val coreDialogControlBody: String
    val presetActiveLabel: String
    // Proxies
    val tabNodes: String
    val tabSubscriptions: String
    val searchNodes: String
    val filterAll: String
    val filterFavorites: String
    val serverPriorityAddFav: String
    val serverPriorityRemoveFav: String
    val serverPriorityLower: String
    val serverPriorityRestore: String
    val serverPriorityLowBadge: String
    val msgServerFavorited: String
    val msgServerUnfavorited: String
    val msgServerPriorityLowered: String
    val msgServerPriorityRestored: String
    val sortPing: String
    val sortName: String
    val sortRecent: String
    val addServer: String
    val importSheetTitle: String
    val importClipboard: String
    val importClipboardDesc: String
    val importSubscription: String
    val importSubscriptionDesc: String
    val importQrCamera: String
    val importQrCameraDesc: String
    val importQrGallery: String
    val importQrGalleryDesc: String
    val importManual: String
    val importManualDesc: String
    val importFile: String
    val importFileDesc: String
    val emptyNodesTitle: String
    val emptyNodesBody: String
    val emptySubsTitle: String
    val emptySubsBody: String
    val refreshAll: String
    val refresh: String
    val nodesCount: String
    val trafficUsed: String
    val expiresOn: String
    val unlimited: String
    val neverUpdated: String
    val edit: String
    val showQr: String
    val copyUri: String
    val viewJson: String
    val delete: String
    val ping: String
    val pingTimeout: String
    val pingUntested: String
    val speedUnitMbps: String
    val speedUnitKbps: String
    val save: String
    val cancel: String
    val close: String
    val copy: String
    val copied: String
    val addSubTitle: String
    val subNameLabel: String
    val subUrlLabel: String
    val subIntervalLabel: String
    val fetchAndSave: String
    val groupFavoritesTitle: String
    val groupManualTitle: String
    val subStatusActive: String
    val subStatusPaused: String
    val subPauseAction: String
    val subResumeAction: String
    val subViewServers: String
    val subEditTitle: String
    val subWebPageLabel: String
    val subOpenPortal: String
    val subQrCode: String
    val subRefreshAfterSave: String
    val subDeleteConfirmTitle: String
    val subDeleteConfirmBody: String
    val subAutoUpdateOff: String
    val subAutoUpdateEvery: String
    val subMoreActions: String
    val subPortalMissingHint: String
    val subPingNodes: String
    // Manual editor
    val editProfileTitle: String
    val newProfileTitle: String
    val fieldName: String
    val fieldProtocol: String
    val fieldAddress: String
    val fieldPort: String
    val fieldUuid: String
    val fieldFlow: String
    val fieldSecurity: String
    val fieldSni: String
    val fieldFingerprint: String
    val fieldPublicKey: String
    val fieldShortId: String
    val fieldSpiderX: String
    val fieldTransport: String
    val fieldPath: String
    val fieldHost: String
    val fieldServiceName: String
    val fieldAlpn: String
    val fieldAllowInsecure: String
    // QR Scanner
    val qrScannerTitle: String
    val qrScannerHint: String
    val qrPermissionTitle: String
    val qrPermissionBody: String
    val qrGrantPermission: String
    val qrPickImage: String
    val qrNotFoundInImage: String
    val qrToggleTorch: String
    val qrCameraUnavailable: String
    val qrOpenSettings: String
    // Tuning
    val tuningPresets: String
    val tuningTls: String
    val tuningWarp: String
    val presetSubtitle: String
    val presetBalanced: String
    val presetBalancedDesc: String
    val presetAntiDpi: String
    val presetAntiDpiDesc: String
    val presetWarpChain: String
    val presetWarpChainDesc: String
    val presetRegional: String
    val presetRegionalDesc: String
    val presetGlobal: String
    val presetGlobalDesc: String
    val presetCustom: String
    val applyPreset: String
    val applied: String
    // TLS
    val tlsFragmentTitle: String
    val tlsFragmentDesc: String
    val tlsPackets: String
    val tlsLength: String
    val tlsInterval: String
    val tlsRecordFrag: String
    val tlsRecordFragDesc: String
    val tlsMixedSni: String
    val tlsMixedSniDesc: String
    val tlsPadding: String
    val tlsPaddingDesc: String
    val tlsPaddingSize: String
    val tlsUtlsFp: String
    val tlsEch: String
    val tlsEchDesc: String
    val tlsEchConfig: String
    val tlsMuxTitle: String
    val tlsMuxDesc: String
    val tlsMuxProtocol: String
    val tlsMuxStreams: String
    val tlsMuxPadding: String
    val tlsBrutal: String
    // WARP
    val warpEnableTitle: String
    val warpEnableDesc: String
    val warpModeTitle: String
    val warpModeDirect: String
    val warpModeWarpToProxy: String
    val warpModeProxyToWarp: String
    val warpModeWarpInWarp: String
    val warpAutoRegister: String
    val warpRegistering: String
    val warpScanEndpoints: String
    val warpEndpoint: String
    val warpPrivateKey: String
    val warpPeerKey: String
    val warpIpv4: String
    val warpIpv6: String
    val warpReserved: String
    val warpLicense: String
    val warpMtu: String
    val warpNoiseTitle: String
    val warpNoiseDesc: String
    val warpNoiseCount: String
    val warpNoiseSize: String
    val warpNoiseDelay: String
    val warpAddAsNode: String
    // Routing & Split
    val routingQuickTitle: String
    val routingBypassLan: String
    val routingBypassRegion: String
    val routingBlockAds: String
    val routingBlockQuic: String
    val routingGlobalProxy: String
    val routingRegionCode: String
    val customRulesTitle: String
    val addRule: String
    val ruleLabel: String
    val ruleType: String
    val rulePattern: String
    val ruleAction: String
    val actionProxy: String
    val actionDirect: String
    val actionBlock: String
    val emptyRulesHint: String
    val splitModeAll: String
    val splitModeBypass: String
    val splitModeOnly: String
    val splitSearchApps: String
    val splitAddPackage: String
    // Settings & Export
    val exportTitle: String
    val exportDesc: String
    val exportSingBoxJson: String
    val exportUriPlain: String
    val exportUriBase64: String
    val exportZipBackup: String
    val importBackupFile: String
    val importModeTitle: String
    val importModeMerge: String
    val importModeReplace: String
    val openLiveLogs: String
    val openJsonInspector: String
    val liveLogsTitle: String
    val logsEmpty: String
    val logsClear: String
    val logsExport: String
    val logsPause: String
    val logsResume: String
    val logsSearch: String
    val jsonInspectorTitle: String
    val jsonLines: String
    val jsonOutbounds: String
    val jsonRules: String
    val coreNetworkTitle: String
    val urlTestUrl: String
    val urlTestUrlHint: String
    val urlTestInterval: String
    val urlTestIntervalHint: String
    val urlTestTolerance: String
    val dnsRemote: String
    val dnsDirect: String
    val dnsFakeIp: String
    val coreDnsFakeIpDesc: String
    val coreAutoSelectMovedHint: String
    val tunStack: String
    val tunMtu: String
    val ipv6Mode: String
    val openSystemVpn: String
    val openSystemVpnDesc: String
    val languageLabel: String
    val themeLabel: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val dynamicColorLabel: String
    val dynamicColorDesc: String
    val signOut: String
    val deleteCloudData: String
    val deleteCloudConfirmTitle: String
    val deleteCloudConfirmBody: String
    val confirm: String
    val aboutTitle: String
    val aboutSubtitle: String
    val aboutLicense: String
    val aboutCredits: String
    val aboutLibboxGuide: String
    // Feedback messages
    val msgImportedNodes: String
    val msgNothingToImport: String
    val msgExportSuccess: String
    val msgExportFailed: String
    val msgWarpRegistered: String
    val msgNeedServerOrWarp: String
    val msgVpnPermissionDenied: String
    val msgSubUpdated: String
    val msgSubPaused: String
    val msgSubResumed: String
    val msgSubSaved: String
    val msgAllSubsPaused: String
    val msgCloudCleared: String
    val msgValidationError: String
    val msgPingDone: String
    val msgSpeedTestDone: String
    // Local mode & optional account
    val localModeBadge: String
    val localModeSubtitle: String
    val accountSignedOutTitle: String
    val accountSignedOutDesc: String
    val accountOptionalNote: String
    val accountCloudActiveDesc: String
    val migrateLocalTitle: String
    val migrateLocalDesc: String
    val migrateLocalButton: String
    val migratingLocal: String
    val msgLocalMigrated: String
    val deleteLocalData: String
    val deleteLocalConfirmTitle: String
    val deleteLocalConfirmBody: String
    val msgLocalCleared: String
    // Structured Settings groups & summaries
    val settingsSubtitle: String
    val settingsGroupAccount: String
    val settingsGroupProfileData: String
    val settingsGroupConnection: String
    val settingsGroupRoutingSystem: String
    val settingsGroupAppearance: String
    val settingsGroupDiagnosticsAbout: String
    val settingsItemBackupDesc: String
    val settingsItemCoreEngine: String
    val settingsItemAboutDesc: String
    val settingsEventsCount: String
    val msgSettingsSaved: String
    // HWID & subscription headers
    val hwidTitle: String
    val hwidNavSubtitleOff: String
    val hwidNavSubtitleOn: String
    val hwidEnableTitle: String
    val hwidEnableDesc: String
    val hwidValueLabel: String
    val hwidRegenerate: String
    val msgHwidRegenerated: String
    val hwidHeadersSection: String
    val hwidSendDeviceInfo: String
    val hwidSendDeviceInfoDesc: String
    val hwidSendLocale: String
    val hwidSendLocaleDesc: String
    val hwidDeviceModelLabel: String
    val hwidDeviceModelPlaceholder: String
    val hwidUserAgentSection: String
    val hwidUserAgentLabel: String
    val hwidPreviewTitle: String
    val hwidPreviewDesc: String
    val hwidPrivacyNote: String
    // Settings routing & proxied apps
    val settingsItemRoutingTitle: String
    val settingsItemAppsTitle: String
    val splitAllAppsSummary: String
    val splitAllAppsHint: String
    val splitEmptyApps: String
    val splitShowSystemApps: String
    val splitSystemBadge: String
    // Pure WARP server option
    val modeAutoShort: String
    val modeWarp: String
    val warpPureTitle: String
    val warpPureDesc: String
    val warpPureKeyReady: String
    val warpPureNoKey: String
    val warpPureConfigure: String
    val dashboardAllServers: String
    val dashboardManualServers: String
    val dashboardExpandServers: String
    val coreEngineTitle: String
    val coreEngineAuto: String
    val coreEngineXray: String
    val coreEngineSingBox: String
    val coreEngineAutoDesc: String
    val coreEngineXrayDesc: String
    val coreEngineSingBoxDesc: String
    // TUN / Proxy mode, Stealth & Keep-Alive (non-root + root)
    val tunnelModeLabel: String
    val tunnelModeTun: String
    val tunnelModeProxy: String
    val tunnelModeTunDesc: String
    val tunnelModeProxyDesc: String
    val statusProxyActive: String
    val proxyAddressCopied: String
    val proxyPortLabel: String
    val proxyPortApply: String
    val proxyPortInvalid: String
    val proxyAllowLanTitle: String
    val proxyAllowLanDesc: String
    val proxyEndpointsTitle: String
    val stealthSettingsTitle: String
    val stealthBadgeNoRoot: String
    val stealthBadgeRoot: String
    val stealthBadgeSilent: String
    val stealthBadgeHidden: String
    val stealthBadgeWakeLock: String
    val stealthBadgeWatchdog: String
    val stealthRootSectionHeader: String
    val stealthRootSectionHintCollapsed: String
    val stealthSectionHideNoRoot: String
    val stealthSectionHideRoot: String
    val stealthSectionMemoryNoRoot: String
    val stealthSectionMemoryRoot: String
    val stealthExcludeRecentsTitle: String
    val stealthExcludeRecentsDesc: String
    val stealthBlockScreenshotsTitle: String
    val stealthBlockScreenshotsDesc: String
    val stealthDiscreetNotifTitle: String
    val stealthDiscreetNotifDesc: String
    val stealthOpenNotifChannel: String
    val stealthOpenNotifChannelDesc: String
    val stealthRootCardTitle: String
    val stealthRootCheckBtn: String
    val stealthRootRecheckBtn: String
    val stealthRootStatusUnknown: String
    val stealthRootStatusGranted: String
    val stealthRootStatusDenied: String
    val stealthRootGlobalProxyTitle: String
    val stealthRootGlobalProxyDesc: String
    val stealthRootResetProxyBtn: String
    val stealthRootHideVpnIconTitle: String
    val stealthRootHideVpnIconDesc: String
    val stealthRootHideBtn: String
    val stealthRootShowBtn: String
    val memoryBatteryTitle: String
    val memoryBatteryExempt: String
    val memoryBatteryRestricted: String
    val memoryBatteryOpenBtn: String
    val memoryAppSettingsBtn: String
    val memoryWakeLockTitle: String
    val memoryWakeLockDesc: String
    val memoryCoreLimitTitle: String
    val memoryCoreLimitDesc: String
    val memoryKeepOnSwipeTitle: String
    val memoryKeepOnSwipeDesc: String
    val memoryAlwaysOnTitle: String
    val memoryAlwaysOnDesc: String
    val memoryRootDozeTitle: String
    val memoryRootDozeDesc: String
    val memoryRootAllowBtn: String
    val memoryRootResetBtn: String
    val memoryRootBgTitle: String
    val memoryRootBgDesc: String
    val memoryRootOomAutoTitle: String
    val memoryRootOomAutoDesc: String
    val memoryRootOomNowBtn: String
    val msgRootGranted: String
    val msgRootDenied: String
    val msgRootActionFailed: String
    val msgRootVpnIconHidden: String
    val msgRootVpnIconShown: String
    val msgRootProxyCleared: String
    val msgRootDozeAdded: String
    val msgRootDozeRemoved: String
    val msgRootBgAllowed: String
    val msgRootBgReset: String
    val msgRootOomApplied: String
    val msgPortSaved: String
    // Auto-selection rules settings
    val autoSelectSettingsTitle: String
    val autoSelectRulesSummary: String
    val autoSelectPreviewTitle: String
    val autoSelectPreviewEmpty: String
    val autoSelectPingNow: String
    val autoSelectPingSection: String
    val autoSelectThresholdsSection: String
    val autoSelectUrlTestToleranceHint: String
    val autoSelectFallbackTolerance: String
    val autoSelectFallbackToleranceHint: String
    val autoSelectMaxPingLabel: String
    val autoSelectNoLimit: String
    val autoSelectRulesSection: String
    val autoSelectProbeOnConnectTitle: String
    val autoSelectProbeOnConnectDesc: String
    val autoSelectPreferFavTitle: String
    val autoSelectPreferFavDesc: String
    val autoSelectFallbackSortTitle: String
    val autoSelectFallbackSortDesc: String
    val autoSelectInterruptTitle: String
    val autoSelectInterruptDesc: String
    val autoSelectPreferredRegionsLabel: String
    val autoSelectPreferredRegionsHint: String
    val autoSelectExcludeKeywordsLabel: String
    val autoSelectExcludeKeywordsHint: String
    val autoSelectExcludeInfoPreset: String
    val autoSelectSaveApply: String
    val autoSelectResetDefaults: String
    val autoSelectRulesApplied: String
    val autoSelectRealUrlTestTitle: String
    val autoSelectRealUrlTestDesc: String
    val autoSelectAntiFlapTitle: String
    val autoSelectAntiFlapDesc: String
    val autoSelectNoiseFilterTitle: String
    val autoSelectNoiseFilterDesc: String
    val autoSelectPingTtlLabel: String
    val autoSelectPingTtlOff: String
    val autoSelectStrategySection: String
    val autoSelectStrategyHiddifyTitle: String
    val autoSelectStrategyHiddifyDesc: String
    val autoSelectStrategySpeedTitle: String
    val autoSelectStrategySpeedDesc: String
    val autoSelectStrategyStableTitle: String
    val autoSelectStrategyStableDesc: String
    val autoSelectStrategyLoaded: String
    val autoSelectHiddifyPresetBtn: String
    val autoSelectHiddifyPresetApplied: String
    // Service-targeted auto-selection
    val autoSelectServiceSection: String
    val autoSelectServiceToggleTitle: String
    val autoSelectServiceToggleDesc: String
    val autoSelectServiceActiveSummary: String
    val autoSelectServicePickAction: String
    val autoSelectServiceCustomHint: String
    val dashboardServiceAutoTitle: String
    val dashboardServiceAutoPickChip: String
    val dashboardServiceAutoClear: String
    val servicePickerAutoConnectBtn: String
    val servicePickerPinAutoTargetBtn: String
    val servicePickerPinnedAutoTargetBtn: String
    val msgServiceAutoTargetSaved: String
    val msgServiceAutoTargetCleared: String
    val msgServiceAutoPicking: String
    val msgServiceAutoPicked: String
    // GitHub & Update Checker (latest release tag only)
    val aboutGithubButton: String
    val updateCheckButton: String
    val updateChecking: String
    val updateAvailableTitle: String
    val updateAvailableInline: String
    val updateBannerDesc: String
    val updateDownloadButton: String
    val updateUpToDate: String
    val updateCheckFailed: String
    val updateLaterButton: String
    val updateLatestTagOnlyNote: String
    // Quick Settings VPN tile
    val toggleVpnConnection: String
    val qsSystemTileTitle: String
    val qsSystemTileDescApi33: String
    val qsSystemTileDescLegacy: String
    val qsSystemTileAddAction: String
    val qsSystemTileAdded: String
    val qsSystemTileAlreadyAdded: String
    val qsSystemTileDeclined: String
    // Connection drop detection & automatic ping refresh
    val dropDetectSectionTitle: String
    val dropDetectTitle: String
    val dropDetectDesc: String
    val dropAutoReconnectTitle: String
    val dropAutoReconnectDesc: String
    val dropCheckIntervalLabel: String
    val msgDropDetected: String
    val msgDropReconnecting: String
    val healthStatusChecking: String
    val healthStatusSuspect: String
    val healthStatusDropped: String
    val healthStatusRecovering: String
    val autoPingTitle: String
    val autoPingDesc: String
    val autoPingIntervalLabel: String
    val autoPingMinSuffix: String
    val autoPingSummaryEvery: String
    val autoPingSummaryOff: String
    // Setup Wizard
    val wizardStepCounter: String
    val wizardSkip: String
    val wizardBack: String
    val wizardNext: String
    val wizardFinish: String
    val wizardClose: String
    val wizardWelcomeBadge: String
    val wizardLangTitle: String
    val wizardLangSubtitle: String
    val wizardLangRuDesc: String
    val wizardLangEnDesc: String
    val wizardSelectedBadge: String
    val wizardThemeTitle: String
    val wizardThemeSubtitle: String
    val wizardThemeSystemDesc: String
    val wizardThemeLightDesc: String
    val wizardThemeDarkDesc: String
    val wizardThemePreviewPrimary: String
    val wizardThemePreviewAccent: String
    val wizardHwidTitle: String
    val wizardHwidSubtitle: String
    val wizardHwidSkipNote: String
    val wizardHwidPreviewHint: String
    val wizardAccountTitle: String
    val wizardAccountSubtitle: String
    val wizardAccountLocalTitle: String
    val wizardAccountLocalDesc: String
    val wizardAccountCloudTitle: String
    val wizardAccountCloudDesc: String
    val wizardAccountContinueLocal: String
    val wizardAccountFinishSignedIn: String
    val wizardAccountSignedInReady: String
    val settingsWizardTitle: String
    val settingsWizardDesc: String
    // Settings Search & Bypass group
    val settingsSearchPlaceholder: String
    val settingsSearchEmpty: String
    val settingsGroupBypass: String
    val settingsTlsSummaryBasic: String
    val settingsWarpOnSummary: String
    val settingsWarpOffSummary: String
    // In-app Settings User Guide
    val settingsGuideTitle: String
    val settingsGuideDesc: String
    val settingsGuideIntro: String
    val settingsGuideSearchPlaceholder: String
    val settingsGuideSearchEmpty: String
    val settingsGuideAllTab: String
    val settingsGuideFaqTab: String
    val settingsGuideOpenSectionBtn: String
    // Split Tunnel unified search add prompt
    val splitAddPackageInline: String
    // Interface Customization (margins & UI scale)
    val interfaceTitle: String
    val interfaceDesc: String
    val interfaceSummaryFormat: String
    val interfaceSideMarginTitle: String
    val interfaceSideMarginDesc: String
    val interfaceScaleTitle: String
    val interfaceScaleDesc: String
    val interfacePresetsTitle: String
    val interfacePresetCompact: String
    val interfacePresetStandard: String
    val interfacePresetLarge: String
    val interfacePreviewTitle: String
    val interfacePreviewNodeTitle: String
    val interfacePreviewNodeSub: String
    val interfaceResetDefault: String
}

object RussianStrings : AppStrings {
    override val lang = AppLanguage.RU
    override val authTagline = "Свободный Open-Source VPN"
    override val authSubtitle = "Автовыбор серверов как в Hiddify, быстрые пресеты как в Incy и архитектура Exclave на базе sing-box с VLESS/Reality, трюками TLS и WARP."
    override val authFeatureSingBox = "sing-box • VLESS / Reality"
    override val authFeatureHiddify = "Автовыбор Hiddify"
    override val authFeatureIncy = "Пресеты Incy"
    override val authFeatureTlsWarp = "TLS-трюки и WARP"
    override val authSignInGoogle = "Войти через Google"
    override val authSigningIn = "Выполняется вход…"
    override val authPrivacyNote = "Профили, подписки и маршруты синхронизируются в вашей личной изолированной базе Cloud Firestore. Вы можете экспортировать или удалить их в любой момент."
    override val authErrorMissingConfig = "Конфигурация Google Sign-In не найдена (default_web_client_id)."
    override val navHome = "Главная"
    override val navProxies = "Серверы"
    override val navSettings = "Настройки"
    override val statusDisconnected = "Отключено"
    override val statusTesting = "Поиск лучшего сервера…"
    override val statusConnecting = "Подключение…"
    override val statusConnected = "Защищено"
    override val statusControlPlane = "TUN активен"
    override val statusError = "Ошибка"
    override val tapToConnect = "Нажмите для подключения"
    override val tapToDisconnect = "Нажмите для отключения"
    override val autoSelectTitle = "Выбор сервера"
    override val modeUrlTest = "Самый быстрый"
    override val modeFallback = "Автовыбор"
    override val modeManual = "Вручную"
    override val activeNode = "Активный сервер"
    override val noNodeSelected = "Нет доступных серверов"
    override val addFirstServer = "Добавить сервер или подписку"
    override val pingAll = "Замер пинга"
    override val pingActive = "Проверить пинг"
    override val pingViaTunnel = "туннель"
    override val pingViaTcp = "TCP"
    override val msgActivePingTimeout = "Действующий сервер не отвечает"
    override val testing = "Тест…"
    override val serviceCheckTitle = "Доступность сервисов"
    override val serviceCheckRun = "Проверить"
    override val serviceCheckStop = "Стоп"
    override val serviceCheckModeTunnel = "Туннель"
    override val serviceCheckModeDirect = "Напрямую"
    override val serviceCheckOk = "Доступно"
    override val serviceCheckGeo = "Регион"
    override val serviceCheckBlocked = "Блок"
    override val serviceCheckTlsBlock = "TLS блок"
    override val serviceCheckDnsError = "DNS"
    override val serviceCheckConnReset = "Сброс"
    override val serviceCheckShowMore = "Ещё %d сервисов"
    override val serviceCheckShowLess = "Свернуть"
    override val serviceCheckHint = "Проверка YouTube, Telegram, Discord, X, Instagram, WhatsApp, ИИ и др."
    override val serviceCheckDone = "Сервисы проверены: %d из %d доступны"
    override val servicePickerTitle = "Подбор под сервис"
    override val servicePickerSubtitle = "Реальный HTTPS-тест и проверка геоблокировок через каждый сервер без разрыва VPN"
    override val servicePickerAction = "Подобрать сервер"
    override val servicePickerStart = "Подобрать"
    override val servicePickerRescan = "Повторить"
    override val servicePickerCustomChip = "Свой сайт"
    override val servicePickerCustomLabel = "Домен или URL"
    override val servicePickerCustomHint = "например, reddit.com или https://example.org"
    override val servicePickerCustomInvalid = "Введите корректный публичный домен или HTTP(S) URL"
    override val servicePickerScopeAll = "Все"
    override val servicePickerScopeFav = "Избранные"
    override val servicePickerBestFor = "Лучший для %s"
    override val servicePickerConnect = "Подключить"
    override val servicePickerSwitch = "Переключить"
    override val servicePickerActive = "Активный"
    override val servicePickerNoServers = "Добавьте серверы или подписку, чтобы подобрать узел под сервис"
    override val servicePickerNoAvailable = "Ни один проверенный сервер не открыл %s. Попробуйте обновить подписку или включить TLS Fragment."
    override val servicePickerIdleHint = "Выберите сервис и нажмите «Подобрать» — Hasuap проверит каждый сервер отдельно и покажет самый быстрый рабочий вариант."
    override val servicePickerDone = "Для %s найдено серверов: %d из %d"
    override val servicePickerDoneNone = "Для %s рабочих серверов не найдено"
    override val servicePickerSelectedMsg = "Выбран %s для %s"
    override val servicePickerFindFor = "Подобрать сервер для %s"
    override val servicePickerPending = "В очереди"
    override val quickTogglesTitle = "Быстрая настройка"
    override val toggleTlsFrag = "TLS Fragment"
    override val toggleWarp = "WARP Detour"
    override val toggleAdBlock = "Блок рекламы"
    override val toggleBypassLan = "Обход LAN"
    override val toggleBypassRegion = "Обход РФ"
    override val toggleBlockQuic = "Блок QUIC"
    override val toggleGlobalProxy = "Всё в VPN"
    override val toggleFakeIp = "FakeIP DNS"
    override val toggleMux = "H2Mux"
    override val toggleMixedCaseSni = "Mixed SNI"
    override val toggleRecordFrag = "Record Frag"
    override val toggleTlsPadding = "TLS Padding"
    override val toggleEch = "ECH приватность"
    override val toggleTunnelMode = "Режим TUN"
    override val toggleDiscreetNotif = "Тихое уведомл."
    override val tilesEditButton = "Настроить плитки"
    override val tilesEditorTitle = "Настройка плиток"
    override val tilesTabQuickSetup = "Быстрые"
    override val tilesTabServices = "Сервисы"
    override val tilesActiveSection = "Активные плитки (%d)"
    override val tilesAvailableSection = "Доступные плитки"
    override val tilesDragHint = "Удерживайте и перетаскивайте, чтобы менять порядок, или нажимайте + / −"
    override val tilesDropToRemove = "Отпустите здесь, чтобы убрать плитку"
    override val tilesEmptyActive = "Нет активных плиток. Нажмите + или перетащите плитку снизу."
    override val tilesAllAdded = "Все доступные плитки уже выведены на экран"
    override val tilesReset = "Сбросить"
    override val tilesDone = "Готово"
    override val tilesResetDone = "Раскладка плиток сброшена"
    override val tilesQuickEmptyHint = "Нажмите на карандаш, чтобы добавить плитки быстрой настройки"
    override val tilesServiceEmptyHint = "Нажмите на карандаш, чтобы выбрать плитки сервисов"
    override val tilesStateOn = "Вкл"
    override val tilesStateOff = "Выкл"
    override val tilesMoveEarlier = "Сдвинуть раньше"
    override val tilesMoveLater = "Сдвинуть позже"
    override val tilesAddTile = "Добавить %s"
    override val tilesRemoveTile = "Убрать %s"
    override val tilesCreateCustomButton = "Создать свою плитку"
    override val tilesCustomNewQuickTitle = "Новая быстрая плитка"
    override val tilesCustomEditQuickTitle = "Изменить плитку"
    override val tilesCustomNewServiceTitle = "Свой сервис для проверки"
    override val tilesCustomEditServiceTitle = "Изменить сервис"
    override val tilesCustomNameLabel = "Название плитки"
    override val tilesCustomNameHintQuick = "например, Германия или Анти-DPI"
    override val tilesCustomNameHintService = "например, Reddit (необязательно)"
    override val tilesCustomUrlLabel = "Домен или HTTPS URL"
    override val tilesCustomUrlHint = "reddit.com или https://2ip.ru"
    override val tilesCustomActionTypeLabel = "Действие плитки"
    override val tilesActionSwitchProfile = "Сервер"
    override val tilesActionApplyPreset = "Пресет"
    override val tilesActionToggleRule = "Правило"
    override val tilesActionSelectionMode = "Выбор узла"
    override val tilesActionCoreEngine = "Ядро"
    override val tilesCustomTargetLabel = "Что выполняет плитка"
    override val tilesCustomNoProfiles = "Сначала добавьте серверы во вкладке «Серверы»"
    override val tilesCustomNewDomainRuleOption = "+ Новое правило по домену"
    override val tilesCustomRuleDomainLabel = "Домен (напр., reddit.com)"
    override val tilesCustomIconLabel = "Иконка"
    override val tilesCustomAccentLabel = "Выделять цветом (акцент)"
    override val tilesCustomProbeRuleLabel = "Режим проверки"
    override val tilesProbeAuto = "Авто"
    override val tilesProbeStandard = "HTTPS"
    override val tilesProbeStrictGeo = "Гео-лок"
    override val tilesCustomSaved = "Собственная плитка сохранена"
    override val tilesCustomDeleted = "Собственная плитка удалена"
    override val tilesCustomTargetMissing = "Связанный объект не найден"
    override val tilesCustomActive = "Активен"
    override val tilesCustomSwitch = "Выбрать"
    override val tilesCustomRuleMissing = "Удалено"
    override val tilesEditCustom = "Изменить %s"
    override val tilesDeleteCustom = "Удалить плитку"
    override val telemetryTitle = "Телеметрия сессии"
    override val download = "Загрузка"
    override val upload = "Отдача"
    override val sessionTime = "Время"
    override val cloudSynced = "Синхронизировано"
    override val coreNativeBadge = "sing-box + Xray"
    override val coreControlBadge = "sing-box config • TUN"
    override val coreDialogTitle = "Движки ядер (sing-box + Xray)"
    override val coreDialogNativeBody = "Подключены нативные ядра sing-box (TUN, DNS, маршрутизация, WARP, Hysteria2) и Xray-core 26.11.9 (VLESS/Reality, xHTTP/SplitHTTP, VMess, Trojan, Shadowsocks, TLS Fragment). Режим работы можно выбрать в разделе «Настройки → Ядро, DNS и TUN»."
    override val coreDialogControlBody = "Android VpnService, TUN-интерфейс, split-tunneling, компилятор sing-box 1.11+ JSON, реальный замер TCP/TLS пинга и регистрация Cloudflare WARP работают полностью.\n\nПоскольку официальный SagerNet/sing-box не публикует libbox.aar в Maven Central, для полной пересылки пакетов VLESS/Reality соберите open-source ядро через gomobile и поместите файл в app/libs/libbox.aar:\n\ngomobile bind -target=android -o libbox.aar ./experimental/libbox\n\nHasuap автоматически подключит libbox при сборке без загрузки бинарников из сети."
    override val presetActiveLabel = "Пресет"
    override val tabNodes = "Сервера"
    override val tabSubscriptions = "Подписки"
    override val searchNodes = "Поиск по имени, хосту, SNI…"
    override val filterAll = "Все"
    override val filterFavorites = "Избранное"
    override val serverPriorityAddFav = "В избранное"
    override val serverPriorityRemoveFav = "Убрать из избранного"
    override val serverPriorityLower = "Понизить приоритет"
    override val serverPriorityRestore = "Обычный приоритет"
    override val serverPriorityLowBadge = "Низкий"
    override val msgServerFavorited = "%s добавлен в избранное"
    override val msgServerUnfavorited = "%s убран из избранного"
    override val msgServerPriorityLowered = "Приоритет %s понижен"
    override val msgServerPriorityRestored = "Приоритет %s восстановлен"
    override val sortPing = "По пингу"
    override val sortName = "По имени"
    override val sortRecent = "Сначала новые"
    override val addServer = "Добавить"
    override val importSheetTitle = "Импорт конфигурации"
    override val importClipboard = "Из буфера обмена"
    override val importClipboardDesc = "VLESS/Reality, VMess, Trojan, SS, Hy2, WARP, Base64 или JSON"
    override val importSubscription = "Подписка по URL"
    override val importSubscriptionDesc = "HTTPS-ссылка с автообновлением и квотой трафика"
    override val importQrCamera = "Сканировать QR-код"
    override val importQrCameraDesc = "Наведите камеру на QR-код сервера или подписки"
    override val importQrGallery = "QR из галереи (Photo Picker)"
    override val importQrGalleryDesc = "Распознать скриншот без доступа ко всему хранилищу"
    override val importManual = "Создать вручную"
    override val importManualDesc = "VLESS/Reality, WireGuard/WARP и другие протоколы"
    override val importFile = "Импорт из файла"
    override val importFileDesc = "sing-box JSON, TXT-список ссылок или ZIP-бэкап Hasuap"
    override val emptyNodesTitle = "Пока нет серверов"
    override val emptyNodesBody = "Добавьте ссылку подписки, вставьте ключ VLESS/Reality из буфера обмена, отсканируйте QR-код или сгенерируйте WARP в разделе «Трюки»."
    override val emptySubsTitle = "Подписки не добавлены"
    override val emptySubsBody = "Добавьте URL-подписку для автоматической загрузки серверов и контроля остатка трафика."
    override val refreshAll = "Обновить все"
    override val refresh = "Обновить"
    override val nodesCount = "серв."
    override val trafficUsed = "Трафик"
    override val expiresOn = "Истекает"
    override val unlimited = "Без лимита"
    override val neverUpdated = "Не обновлялась"
    override val edit = "Изменить"
    override val showQr = "QR-код"
    override val copyUri = "Копировать URI"
    override val viewJson = "JSON сервера"
    override val delete = "Удалить"
    override val ping = "Пинг"
    override val pingTimeout = "Таймаут"
    override val pingUntested = "—"
    override val speedUnitMbps = "Мбит/с"
    override val speedUnitKbps = "Кбит/с"
    override val save = "Сохранить"
    override val cancel = "Отмена"
    override val close = "Закрыть"
    override val copy = "Копировать"
    override val copied = "Скопировано в буфер"
    override val addSubTitle = "Новая подписка"
    override val subNameLabel = "Название подписки"
    override val subUrlLabel = "HTTPS URL подписки"
    override val subIntervalLabel = "Автообновление (часов, 0 = вручную)"
    override val fetchAndSave = "Загрузить и сохранить"
    override val groupFavoritesTitle = "Избранное"
    override val groupManualTitle = "Ручные узлы"
    override val subStatusActive = "Активна"
    override val subStatusPaused = "На паузе"
    override val subPauseAction = "Поставить на паузу"
    override val subResumeAction = "Возобновить"
    override val subViewServers = "Показать серверы"
    override val subEditTitle = "Редактировать подписку"
    override val subWebPageLabel = "Ссылка личного кабинета (необязательно)"
    override val subOpenPortal = "Личный кабинет"
    override val subQrCode = "QR-код подписки"
    override val subRefreshAfterSave = "Обновить серверы после сохранения"
    override val subDeleteConfirmTitle = "Удалить подписку?"
    override val subDeleteConfirmBody = "Подписка «%s» и все её серверы (%d) будут удалены."
    override val subAutoUpdateOff = "Вручную"
    override val subAutoUpdateEvery = "Каждые %d ч"
    override val subMoreActions = "Управление подпиской"
    override val subPortalMissingHint = "Провайдер не передал ссылку кабинета — можно указать её в редактировании"
    override val subPingNodes = "Пинг серверов подписки"
    override val editProfileTitle = "Редактировать сервер"
    override val newProfileTitle = "Новый сервер"
    override val fieldName = "Название"
    override val fieldProtocol = "Протокол"
    override val fieldAddress = "Адрес (хост / IP)"
    override val fieldPort = "Порт"
    override val fieldUuid = "UUID / Пароль / Private Key"
    override val fieldFlow = "Flow (напр. xtls-rprx-vision)"
    override val fieldSecurity = "Защита"
    override val fieldSni = "SNI (имя сервера)"
    override val fieldFingerprint = "uTLS Fingerprint"
    override val fieldPublicKey = "Public Key (pbk / peer key)"
    override val fieldShortId = "Short ID (sid)"
    override val fieldSpiderX = "SpiderX (spx)"
    override val fieldTransport = "Транспорт"
    override val fieldPath = "Путь (path)"
    override val fieldHost = "Host заголовок"
    override val fieldServiceName = "gRPC Service Name"
    override val fieldAlpn = "ALPN (через запятую)"
    override val fieldAllowInsecure = "Разрешить непроверенный TLS (insecure)"
    override val qrScannerTitle = "Сканер QR-кода"
    override val qrScannerHint = "Поместите QR-код конфигурации в рамку"
    override val qrPermissionTitle = "Нужен доступ к камере"
    override val qrPermissionBody = "Разрешите использование камеры для сканирования QR-кода или выберите изображение из галереи."
    override val qrGrantPermission = "Разрешить камеру"
    override val qrPickImage = "Выбрать фото"
    override val qrNotFoundInImage = "QR-код не найден на выбранном изображении"
    override val qrToggleTorch = "Фонарик"
    override val qrCameraUnavailable = "Камера недоступна"
    override val qrOpenSettings = "Открыть настройки"
    override val tuningPresets = "Пресеты"
    override val tuningTls = "TLS-трюки"
    override val tuningWarp = "WARP"
    override val presetSubtitle = "Настройка в один тап в стиле Incy — пресет обновляет TLS, WARP и маршрутизацию с возможностью ручной правки."
    override val presetBalanced = "Сбалансированный"
    override val presetBalancedDesc = "Оптимальная скорость, обход LAN и региона, блок рекламы, uTLS Chrome."
    override val presetAntiDpi = "Анти-DPI Максимум"
    override val presetAntiDpiDesc = "TLS Fragment (tlshello), Record Fragment, Mixed-Case SNI, Padding и блок QUIC."
    override val presetWarpChain = "WARP Цепочка"
    override val presetWarpChainDesc = "Маршрут Прокси → Cloudflare WARP + шумовые пакеты m4 и TLS Fragment."
    override val presetRegional = "Умный региональный"
    override val presetRegionalDesc = "Прямой доступ к локальным и региональным сайтам, остальное через UrlTest."
    override val presetGlobal = "Полный туннель"
    override val presetGlobalDesc = "Весь трафик (кроме LAN) идет через выбранный прокси-сервер без исключений."
    override val presetCustom = "Пользовательский"
    override val applyPreset = "Применить"
    override val applied = "Активен"
    override val tlsFragmentTitle = "TLS Fragment"
    override val tlsFragmentDesc = "Разбивает ClientHello на мелкие фрагменты с задержкой для обхода DPI."
    override val tlsPackets = "Пакеты (tlshello / 1-3)"
    override val tlsLength = "Длина фрагмента (байт)"
    override val tlsInterval = "Интервал (мс)"
    override val tlsRecordFrag = "TLS Record Fragmentation"
    override val tlsRecordFragDesc = "Дробление на уровне TLS-записей (hiddify-sing-box)."
    override val tlsMixedSni = "Mixed-Case SNI"
    override val tlsMixedSniDesc = "Случайный регистр символов в SNI (напр. ExAmPlE.cOm)."
    override val tlsPadding = "TLS Padding"
    override val tlsPaddingDesc = "Случайное дополнение длины пакета ClientHello."
    override val tlsPaddingSize = "Размер Padding (байт)"
    override val tlsUtlsFp = "uTLS Fingerprint"
    override val tlsEch = "Encrypted Client Hello (ECH)"
    override val tlsEchDesc = "Шифрование SNI при поддержке сервером."
    override val tlsEchConfig = "ECH Config (Base64, опционально)"
    override val tlsMuxTitle = "Multiplex (Mux)"
    override val tlsMuxDesc = "Объединение TCP-потоков внутри одного соединения."
    override val tlsMuxProtocol = "Протокол Mux"
    override val tlsMuxStreams = "Макс. потоков"
    override val tlsMuxPadding = "Mux Padding"
    override val tlsBrutal = "TCP Brutal (100 Mbps)"
    override val warpEnableTitle = "Cloudflare WARP"
    override val warpEnableDesc = "Интеграция WireGuard WARP как прямого туннеля или detour-цепочки."
    override val warpModeTitle = "Режим маршрутизации WARP"
    override val warpModeDirect = "Прямой WARP"
    override val warpModeWarpToProxy = "WARP → Прокси"
    override val warpModeProxyToWarp = "Прокси → WARP"
    override val warpModeWarpInWarp = "WARP-in-WARP"
    override val warpAutoRegister = "Автогенерация WARP"
    override val warpRegistering = "Регистрация в Cloudflare…"
    override val warpScanEndpoints = "Сканер Endpoint-ов"
    override val warpEndpoint = "Endpoint (IP:порт)"
    override val warpPrivateKey = "Private Key (X25519)"
    override val warpPeerKey = "Peer Public Key"
    override val warpIpv4 = "Локальный IPv4"
    override val warpIpv6 = "Локальный IPv6"
    override val warpReserved = "Reserved байты (r1,r2,r3)"
    override val warpLicense = "Лицензия WARP+ (опционально)"
    override val warpMtu = "MTU WARP"
    override val warpNoiseTitle = "Noise / AmneziaWG-пакеты"
    override val warpNoiseDesc = "Отправка маскирующих UDP-пакетов перед рукопожатием WireGuard."
    override val warpNoiseCount = "Количество пакетов"
    override val warpNoiseSize = "Размер пакетов (байт)"
    override val warpNoiseDelay = "Задержка (мс)"
    override val warpAddAsNode = "Сохранить WARP как отдельный сервер"
    override val routingQuickTitle = "Базовые правила"
    override val routingBypassLan = "Обход локальных сетей (LAN / Private IP)"
    override val routingBypassRegion = "Обход региональных доменов"
    override val routingBlockAds = "Блокировка рекламы и трекеров"
    override val routingBlockQuic = "Блокировка QUIC (UDP 443)"
    override val routingGlobalProxy = "Глобальный прокси (весь трафик)"
    override val routingRegionCode = "Код региона (ru / ir / cn / ua / kz)"
    override val customRulesTitle = "Свои правила маршрутизации"
    override val addRule = "Добавить правило"
    override val ruleLabel = "Описание"
    override val ruleType = "Тип условия"
    override val rulePattern = "Значение (домен, CIDR или порт)"
    override val ruleAction = "Действие"
    override val actionProxy = "Прокси"
    override val actionDirect = "Напрямую"
    override val actionBlock = "Блок"
    override val emptyRulesHint = "Добавьте домены, IP-подсети или порты для точной маршрутизации sing-box."
    override val splitModeAll = "Все"
    override val splitModeBypass = "Исключить"
    override val splitModeOnly = "Только выбранные"
    override val splitSearchApps = "Поиск по имени, пакету или ID…"
    override val splitAddPackage = "Добавить package ID вручную"
    override val exportTitle = "Экспорт и резервное копирование"
    override val exportDesc = "Выгрузка всех конфигураций через системный проводник Android (SAF) без лишних разрешений."
    override val exportSingBoxJson = "sing-box JSON"
    override val exportUriPlain = "Список URI (.txt)"
    override val exportUriBase64 = "URI Base64 (.txt)"
    override val exportZipBackup = "Полный ZIP-архив"
    override val importBackupFile = "Импорт / Восстановление из файла"
    override val importModeTitle = "Как импортировать конфигурации?"
    override val importModeMerge = "Добавить к текущим"
    override val importModeReplace = "Заменить сервера"
    override val openLiveLogs = "Живые логи"
    override val openJsonInspector = "Инспектор sing-box JSON"
    override val liveLogsTitle = "Живые логи Hasuap"
    override val logsEmpty = "Журнал событий пока пуст."
    override val logsClear = "Очистить"
    override val logsExport = "Сохранить .log"
    override val logsPause = "Пауза"
    override val logsResume = "Продолжить"
    override val logsSearch = "Фильтр по тексту…"
    override val jsonInspectorTitle = "Конфигурация sing-box 1.11+"
    override val jsonLines = "строк"
    override val jsonOutbounds = "outbounds"
    override val jsonRules = "правил"
    override val coreNetworkTitle = "Ядро, DNS и TUN"
    override val urlTestUrl = "URL проверки ядра внутри VPN (UrlTest)"
    override val urlTestUrlHint = "Лёгкий 204-запрос внутри активного туннеля для переключения узлов ядром"
    override val urlTestInterval = "Интервал автотеста ядра внутри VPN (сек)"
    override val urlTestIntervalHint = "Как часто sing-box сам перепроверяет узлы при работающем VPN (пинг в списке не меняет)"
    override val urlTestTolerance = "Порог переключения (мс)"
    override val dnsRemote = "Удаленный DNS (DoH/DoT)"
    override val dnsDirect = "Прямой DNS"
    override val dnsFakeIp = "FakeIP DNS"
    override val coreDnsFakeIpDesc = "Подменяет DNS-ответы виртуальными адресами для быстрой маршрутизации по доменам"
    override val coreAutoSelectMovedHint = "URL-проверка, пороги переключения и автопинг находятся в разделе «Правила автовыбора»."
    override val tunStack = "Стек TUN"
    override val tunMtu = "MTU туннеля"
    override val ipv6Mode = "Режим IPv6"
    override val openSystemVpn = "Always-On VPN и Kill Switch"
    override val openSystemVpnDesc = "Открыть системные настройки VPN Android"
    override val languageLabel = "Язык интерфейса"
    override val themeLabel = "Тема оформления"
    override val themeSystem = "Системная"
    override val themeLight = "Светлая"
    override val themeDark = "Темная"
    override val dynamicColorLabel = "Динамические цвета Material You"
    override val dynamicColorDesc = "Адаптация палитры под обои (Android 12+)"
    override val signOut = "Выйти"
    override val deleteCloudData = "Очистить облачные данные"
    override val deleteCloudConfirmTitle = "Удалить все данные из облака?"
    override val deleteCloudConfirmBody = "Все ваши серверы, подписки, правила маршрутизации и настройки будут удалены из Cloud Firestore. Сначала рекомендуется экспортировать ZIP-архив."
    override val confirm = "Удалить"
    override val aboutTitle = "О проекте (Open-Source)"
    override val aboutSubtitle = "Hasuap v1.0.0 • Лицензия GNU GPL-3.0"
    override val aboutLicense = "Открытый исходный код • Без рекламы • Без телеметрии • Полный экспорт данных"
    override val aboutCredits = "Вдохновлено и совместимо с экосистемой open-source:\n• sing-box (SagerNet) — универсальная платформа прокси\n• Exclave — модульная Android-архитектура\n• Hiddify — автовыбор UrlTest, TLS-трюки и WARP noise\n• Incy — понятные пресеты и удобная настройка"
    override val aboutLibboxGuide = "Инструкция по ядру libbox.aar"
    override val msgImportedNodes = "Импортировано серверов: %d"
    override val msgNothingToImport = "Не найдено поддерживаемых ссылок или конфигураций"
    override val msgExportSuccess = "Файл успешно сохранен"
    override val msgExportFailed = "Ошибка экспорта: %s"
    override val msgWarpRegistered = "Аккаунт Cloudflare WARP успешно создан!"
    override val msgNeedServerOrWarp = "Добавьте хотя бы один сервер или включите прямой WARP"
    override val msgVpnPermissionDenied = "Системное разрешение VPN не выдано"
    override val msgSubUpdated = "Подписка обновлена (%d серв.)"
    override val msgSubPaused = "Подписка «%s» поставлена на паузу"
    override val msgSubResumed = "Подписка «%s» снова активна"
    override val msgSubSaved = "Настройки подписки сохранены"
    override val msgAllSubsPaused = "Все подписки на паузе — возобновите одну или добавьте ручной сервер"
    override val msgCloudCleared = "Облачные данные очищены"
    override val msgValidationError = "Проверьте корректность заполненных полей"
    override val msgPingDone = "Проверка задержки завершена (%d доступно)"
    override val msgSpeedTestDone = "Тест скорости: %d узл. • макс. %.1f Мбит/с"
    override val localModeBadge = "Локальный режим"
    override val localModeSubtitle = "Без аккаунта • данные только на устройстве"
    override val accountSignedOutTitle = "Вход не выполнен"
    override val accountSignedOutDesc = "Все профили, подписки и правила сохраняются локально. Вход в Google нужен только для облачной синхронизации между устройствами."
    override val accountOptionalNote = "Вход полностью добровольный и никогда не запускается автоматически."
    override val accountCloudActiveDesc = "Синхронизация с Cloud Firestore активна"
    override val migrateLocalTitle = "Найдены локальные данные"
    override val migrateLocalDesc = "На устройстве остались конфигурации, созданные до входа. Вы можете перенести их в облачный аккаунт."
    override val migrateLocalButton = "Перенести в облако"
    override val migratingLocal = "Перенос данных…"
    override val msgLocalMigrated = "Локальные данные перенесены в облако (%d серв.)"
    override val deleteLocalData = "Очистить локальные данные"
    override val deleteLocalConfirmTitle = "Удалить все локальные данные?"
    override val deleteLocalConfirmBody = "Все серверы, подписки, правила маршрутизации и настройки туннеля на этом устройстве будут удалены. Рекомендуем сначала сохранить ZIP-бэкап."
    override val msgLocalCleared = "Локальные данные очищены"
    override val settingsSubtitle = "Подключение, маршруты, диагностика и профиль"
    override val settingsGroupAccount = "Аккаунт и облако"
    override val settingsGroupProfileData = "Профиль и данные"
    override val settingsGroupConnection = "Подключение и сеть"
    override val settingsGroupRoutingSystem = "Маршруты и система"
    override val settingsGroupAppearance = "Внешний вид"
    override val settingsGroupDiagnosticsAbout = "Диагностика и о проекте"
    override val settingsItemBackupDesc = "Экспорт JSON, URI, ZIP и восстановление из файла"
    override val settingsItemCoreEngine = "Движок ядра"
    override val settingsItemAboutDesc = "v1.0.0 • GNU GPL-3.0 • Open-Source"
    override val settingsEventsCount = "событий"
    override val msgSettingsSaved = "Настройки сохранены"
    override val hwidTitle = "Отправка HWID"
    override val hwidNavSubtitleOff = "Выкл • заголовки устройства не отправляются"
    override val hwidNavSubtitleOn = "Вкл • x-hwid: %s"
    override val hwidEnableTitle = "Отправлять HWID в подписках"
    override val hwidEnableDesc = "Добавляет HTTP-заголовок x-hwid при загрузке и обновлении URL-подписок (требуется некоторыми панелями с лимитом устройств)."
    override val hwidValueLabel = "Значение x-hwid (свой или случайный)"
    override val hwidRegenerate = "Сгенерировать новый"
    override val msgHwidRegenerated = "Новый HWID сгенерирован"
    override val hwidHeadersSection = "Дополнительные заголовки устройства"
    override val hwidSendDeviceInfo = "Отправлять модель и версию ОС"
    override val hwidSendDeviceInfoDesc = "Добавляет x-device-os, x-ver-os и x-device-model"
    override val hwidSendLocale = "Отправлять язык устройства"
    override val hwidSendLocaleDesc = "Добавляет заголовок x-device-locale"
    override val hwidDeviceModelLabel = "Своя модель устройства (опционально)"
    override val hwidDeviceModelPlaceholder = "По умолчанию: %s"
    override val hwidUserAgentSection = "Заголовок User-Agent"
    override val hwidUserAgentLabel = "User-Agent для запросов подписок"
    override val hwidPreviewTitle = "Предпросмотр HTTP-заголовков"
    override val hwidPreviewDesc = "Именно эти заголовки будут отправлены при следующем обновлении подписки:"
    override val hwidPrivacyNote = "Для приватности Hasuap использует случайный сбрасываемый идентификатор приложения, а не постоянные IMEI, MAC или серийный номер устройства. Настройки HWID хранятся только локально."
    override val settingsItemRoutingTitle = "Правила маршрутизации"
    override val settingsItemAppsTitle = "Проксируемые приложения"
    override val splitAllAppsSummary = "Все приложения через VPN"
    override val splitAllAppsHint = "Выберите «Исключить» или «Только выбранные», чтобы указать, какие приложения должны идти через VPN."
    override val splitEmptyApps = "Приложения не найдены"
    override val splitShowSystemApps = "Показывать системные приложения"
    override val splitSystemBadge = "Сист."
    override val modeAutoShort = "Самый быстрый"
    override val modeWarp = "WARP"
    override val warpPureTitle = "Чисто WARP (Cloudflare)"
    override val warpPureDesc = "Прямой туннель WARP без прокси-сервера"
    override val warpPureKeyReady = "Готов"
    override val warpPureNoKey = "Нет ключа"
    override val warpPureConfigure = "Настроить WARP"
    override val dashboardAllServers = "Все серверы"
    override val dashboardManualServers = "Добавленные серверы"
    override val dashboardExpandServers = "Показать серверы подписки"
    override val coreEngineTitle = "Ядро прокси"
    override val coreEngineAuto = "Авто"
    override val coreEngineXray = "Xray-core"
    override val coreEngineSingBox = "sing-box"
    override val coreEngineAutoDesc = "Автоматически запускает Xray-core для серверов xHTTP/SplitHTTP, а остальные протоколы ведёт через sing-box."
    override val coreEngineXrayDesc = "Ведёт VLESS, VMess, Trojan и Shadowsocks через Xray-core 26.11.9 (TUN, WARP и Hysteria2 — через sing-box)."
    override val coreEngineSingBoxDesc = "Только sing-box без запуска Xray-core (экономит память, но без нативного xHTTP)."
    // TUN / Proxy mode, Stealth & Keep-Alive
    override val tunnelModeLabel = "Режим подключения"
    override val tunnelModeTun = "TUN"
    override val tunnelModeProxy = "Proxy"
    override val tunnelModeTunDesc = "Системный Android VPN (весь трафик + локальный HTTP/SOCKS5 прокси)."
    override val tunnelModeProxyDesc = "Только локальный HTTP/SOCKS5 прокси без VPN-интерфейса и значка ключа."
    override val statusProxyActive = "Прокси активен"
    override val proxyAddressCopied = "Адрес прокси скопирован"
    override val proxyPortLabel = "Локальный порт (1024–65535)"
    override val proxyPortApply = "Применить"
    override val proxyPortInvalid = "Укажите порт от 1024 до 65535"
    override val proxyAllowLanTitle = "Доступ из локальной сети (LAN)"
    override val proxyAllowLanDesc = "Слушать 0.0.0.0 вместо 127.0.0.1 для других устройств в Wi-Fi"
    override val proxyEndpointsTitle = "Адреса локального прокси"
    override val stealthSettingsTitle = "Режим, защита и скрытность"
    override val stealthBadgeNoRoot = "Без Root"
    override val stealthBadgeRoot = "Root"
    override val stealthBadgeSilent = "тихое ув."
    override val stealthBadgeHidden = "скрыто"
    override val stealthBadgeWakeLock = "WakeLock"
    override val stealthBadgeWatchdog = "обрыв %dс"
    override val stealthRootSectionHeader = "Root-инструменты (опционально)"
    override val stealthRootSectionHintCollapsed = "Скрытие значка VPN, глобальный прокси, Doze и OOM-защита"
    override val stealthSectionHideNoRoot = "Скрытие подключений"
    override val stealthSectionHideRoot = "Скрытие подключений (Root)"
    override val stealthSectionMemoryNoRoot = "Защита от выгрузки из памяти"
    override val stealthSectionMemoryRoot = "Защита от выгрузки (Root)"
    override val stealthExcludeRecentsTitle = "Скрыть из недавних приложений"
    override val stealthExcludeRecentsDesc = "Убирает окно Hasuap из списка открытых задач Android"
    override val stealthBlockScreenshotsTitle = "Скрыть экран и миниатюру"
    override val stealthBlockScreenshotsDesc = "FLAG_SECURE: запрет скриншотов и размытие превью в недавних"
    override val stealthDiscreetNotifTitle = "Незаметное уведомление и сессия"
    override val stealthDiscreetNotifDesc = "Тихий канал (MIN), скрытие на экране блокировки, нейтральный текст и имя TUN"
    override val stealthOpenNotifChannel = "Скрыть уведомление в системе"
    override val stealthOpenNotifChannelDesc = "Открыть системный канал уведомлений (свернуть или отключить значок)"
    override val stealthRootCardTitle = "Статус Root-доступа (su)"
    override val stealthRootCheckBtn = "Проверить"
    override val stealthRootRecheckBtn = "Обновить"
    override val stealthRootStatusUnknown = "Не проверялся — нажмите для запроса su"
    override val stealthRootStatusGranted = "Root доступен (uid=0)"
    override val stealthRootStatusDenied = "Root недоступен или отклонён"
    override val stealthRootGlobalProxyTitle = "Системный HTTP-прокси (в режиме Proxy)"
    override val stealthRootGlobalProxyDesc = "Направляет приложения через 127.0.0.1 без VPN-интерфейса и ключа. Сбрасывается при отключении"
    override val stealthRootResetProxyBtn = "Сбросить глобальный прокси"
    override val stealthRootHideVpnIconTitle = "Значок ключа VPN в строке состояния"
    override val stealthRootHideVpnIconDesc = "Скрывает системный индикатор vpn через icon_blacklist"
    override val stealthRootHideBtn = "Скрыть"
    override val stealthRootShowBtn = "Вернуть"
    override val memoryBatteryTitle = "Оптимизация батареи Android"
    override val memoryBatteryExempt = "Без ограничений — система реже выгружает процесс"
    override val memoryBatteryRestricted = "Ограничено — переключите на «Не ограничивать»"
    override val memoryBatteryOpenBtn = "Батарея"
    override val memoryAppSettingsBtn = "О приложении"
    override val memoryWakeLockTitle = "Удерживать CPU (Partial WakeLock)"
    override val memoryWakeLockDesc = "Не даёт процессору засыпать при активном туннеле (чуть выше расход заряда)"
    override val memoryCoreLimitTitle = "Лимит памяти ядра (anti-OOM)"
    override val memoryCoreLimitDesc = "Мягкий лимит GC в libbox — снижает риск убийства процесса по памяти (LMK)"
    override val memoryKeepOnSwipeTitle = "Не закрывать при смахивании"
    override val memoryKeepOnSwipeDesc = "Сохраняет фоновую службу активной после закрытия окна из недавних"
    override val memoryAlwaysOnTitle = "Постоянный VPN (Always-on)"
    override val memoryAlwaysOnDesc = "Системная настройка Android для автоподдержания TUN-соединения"
    override val memoryRootDozeTitle = "Белый список Doze"
    override val memoryRootDozeDesc = "Добавляет пакет в dumpsys deviceidle whitelist"
    override val memoryRootAllowBtn = "Включить"
    override val memoryRootResetBtn = "Сбросить"
    override val memoryRootBgTitle = "Свободная работа в фоне (AppOps)"
    override val memoryRootBgDesc = "RUN_ANY_IN_BACKGROUND allow и standby-bucket active"
    override val memoryRootOomAutoTitle = "Автозащита OOM (-900) при подключении"
    override val memoryRootOomAutoDesc = "Понижает oom_score_adj для Hasuap и Xray-core после старта"
    override val memoryRootOomNowBtn = "Применить OOM -900 сейчас"
    override val msgRootGranted = "Root-доступ подтверждён"
    override val msgRootDenied = "Root-доступ не получен"
    override val msgRootActionFailed = "Не удалось выполнить Root-команду"
    override val msgRootVpnIconHidden = "Значок VPN скрыт из строки состояния"
    override val msgRootVpnIconShown = "Значок VPN возвращён в строку состояния"
    override val msgRootProxyCleared = "Системный HTTP-прокси сброшен"
    override val msgRootDozeAdded = "Приложение добавлено в белый список Doze"
    override val msgRootDozeRemoved = "Приложение убрано из белого списка Doze"
    override val msgRootBgAllowed = "Фоновые ограничения AppOps сняты"
    override val msgRootBgReset = "Фоновые права AppOps сброшены"
    override val msgRootOomApplied = "Применён приоритет памяти oom_score_adj = -900"
    override val msgPortSaved = "Порт прокси сохранён: %d"
    override val autoSelectSettingsTitle = "Правила автовыбора"
    override val autoSelectRulesSummary = "порог %d мс • резерв %d мс • %dс"
    override val autoSelectPreviewTitle = "Текущий выбор по правилам"
    override val autoSelectPreviewEmpty = "Нет серверов для предпросмотра"
    override val autoSelectPingNow = "Замерить"
    override val autoSelectPingSection = "Проверка пинга и автообновление"
    override val autoSelectThresholdsSection = "Пороги переключения"
    override val autoSelectUrlTestToleranceHint = "Режим «Самый быстрый»: сменит узел, только если другой быстрее больше чем на это значение."
    override val autoSelectFallbackTolerance = "Порог автопереключения Fallback (мс)"
    override val autoSelectFallbackToleranceHint = "Режим «Автовыбор»: держит основной узел и переходит на резерв лишь при сбое или большом росте задержки."
    override val autoSelectMaxPingLabel = "Макс. допустимый пинг (мс, 0 = без лимита)"
    override val autoSelectNoLimit = "Без лимита"
    override val autoSelectRulesSection = "Правила отбора и приоритеты"
    override val autoSelectProbeOnConnectTitle = "Автопроверка при подключении"
    override val autoSelectProbeOnConnectDesc = "Замерять задержку перед стартом, если пинг серверов ещё не известен"
    override val autoSelectPreferFavTitle = "Приоритет избранных серверов"
    override val autoSelectPreferFavDesc = "Выбирать среди серверов со звёздочкой, пока хотя бы один из них доступен"
    override val autoSelectFallbackSortTitle = "Сортировать резервы по пингу"
    override val autoSelectFallbackSortDesc = "В режиме Fallback выстраивать узлы от минимальной задержки вместо порядка списка"
    override val autoSelectInterruptTitle = "Сбрасывать соединения при смене"
    override val autoSelectInterruptDesc = "Закрывать активные сокеты сразу после переключения на другой сервер (interrupt_exist_connections)"
    override val autoSelectPreferredRegionsLabel = "Приоритетные регионы / теги"
    override val autoSelectPreferredRegionsHint = "Через запятую: NL, DE, FI"
    override val autoSelectExcludeKeywordsLabel = "Исключать серверы по словам"
    override val autoSelectExcludeKeywordsHint = "Через запятую: info, expire, трафик, остаток"
    override val autoSelectExcludeInfoPreset = "+ Служебные (info, expire, трафик)"
    override val autoSelectSaveApply = "Сохранить и применить"
    override val autoSelectResetDefaults = "Сбросить правила"
    override val autoSelectRulesApplied = "Правила автовыбора применены"
    override val autoSelectRealUrlTestTitle = "Реальная URLTest-проверка (HTTP 204)"
    override val autoSelectRealUrlTestDesc = "Стратегия Hiddify: проверяет реальный проход HTTP-запроса через прокси-ядро вместо одного TCP-пинга"
    override val autoSelectAntiFlapTitle = "Защита от нестабильных узлов (anti-flap)"
    override val autoSelectAntiFlapDesc = "Временно штрафует узлы с недавними обрывами или таймаутами, чтобы автовыбор не прыгал на «дёрганые» серверы"
    override val autoSelectNoiseFilterTitle = "Автоскрытие служебных строк (info/traffic)"
    override val autoSelectNoiseFilterDesc = "Пропускать информационные строки подписок и loopback-заглушки при автовыборе и замерах"
    override val autoSelectPingTtlLabel = "Актуальность замера пинга (TTL)"
    override val autoSelectPingTtlOff = "Бессрочно"
    override val autoSelectStrategySection = "Стратегия автовыбора"
    override val autoSelectStrategyHiddifyTitle = "Hiddify (баланс)"
    override val autoSelectStrategyHiddifyDesc = "Порог 50 мс • проверка 300с • TTL 5 мин • защита от нестабильных узлов"
    override val autoSelectStrategySpeedTitle = "По скорости"
    override val autoSelectStrategySpeedDesc = "Проверяет реальную скорость интернета через сервер (Мбит/с) • TTL 2 мин • проверка 120с"
    override val autoSelectStrategyStableTitle = "Меньше переключений"
    override val autoSelectStrategyStableDesc = "Порог 250 мс • проверка 600с • TTL 15 мин • удерживает стабильный сервер"
    override val autoSelectStrategyLoaded = "Выбрана стратегия «%s» (нажмите «Сохранить»)"
    override val autoSelectHiddifyPresetBtn = "Стратегия Hiddify по умолчанию"
    override val autoSelectHiddifyPresetApplied = "Загружен пресет стратегии Hiddify (нажмите «Сохранить»)"
    override val autoSelectServiceSection = "Автовыбор под сервис"
    override val autoSelectServiceToggleTitle = "Подбирать сервер под сервис"
    override val autoSelectServiceToggleDesc = "При подключении в авторежимах проверять выбранный сервис (без геоблока) и оставлять в пуле только рабочие узлы"
    override val autoSelectServiceActiveSummary = "под %s"
    override val autoSelectServicePickAction = "Подобрать и подключить сейчас"
    override val autoSelectServiceCustomHint = "Свой домен или URL (например, gemini.google.com)"
    override val dashboardServiceAutoTitle = "Автовыбор под"
    override val dashboardServiceAutoPickChip = "Автовыбор под сервис…"
    override val dashboardServiceAutoClear = "Сбросить привязку к сервису"
    override val servicePickerAutoConnectBtn = "Автоподбор и подключить"
    override val servicePickerPinAutoTargetBtn = "Для автовыбора"
    override val servicePickerPinnedAutoTargetBtn = "В автовыборе"
    override val msgServiceAutoTargetSaved = "Автовыбор привязан к %s"
    override val msgServiceAutoTargetCleared = "Автовыбор переключён на общий пинг"
    override val msgServiceAutoPicking = "Подбираем рабочий сервер для %s…"
    override val msgServiceAutoPicked = "Автовыбор (%s): %s · %d мс"
    override val aboutGithubButton = "GitHub • Andreydr0id/Hasuap"
    override val updateCheckButton = "Проверить обновления"
    override val updateChecking = "Проверяем последний релиз…"
    override val updateAvailableTitle = "Доступно обновление %s"
    override val updateAvailableInline = "Доступен новый тег %s (установлена v%s)"
    override val updateBannerDesc = "Нажмите, чтобы посмотреть изменения и скачать релиз"
    override val updateDownloadButton = "Открыть / Скачать"
    override val updateUpToDate = "Установлена актуальная версия (%s)"
    override val updateCheckFailed = "Не удалось проверить обновления"
    override val updateLaterButton = "Позже"
    override val updateLatestTagOnlyNote = "Проверяется только последний стабильный тег релизов GitHub."
    override val toggleVpnConnection = "Подключение VPN"
    override val qsSystemTileTitle = "Плитка в быстрых настройках"
    override val qsSystemTileDescApi33 = "Добавить переключатель VPN в системную шторку Android"
    override val qsSystemTileDescLegacy = "Откройте редактирование шторки Android и перетащите плитку Hasuap VPN"
    override val qsSystemTileAddAction = "Добавить в шторку Android"
    override val qsSystemTileAdded = "Плитка VPN добавлена в быстрые настройки"
    override val qsSystemTileAlreadyAdded = "Плитка VPN уже есть в быстрых настройках"
    override val qsSystemTileDeclined = "Добавление плитки отменено"
    override val dropDetectSectionTitle = "Автодетект обрыва связи"
    override val dropDetectTitle = "Автодетект обрыва соединения"
    override val dropDetectDesc = "Проверять прохождение трафика через туннель и сбрасывать зависшие сокеты при потере связи"
    override val dropAutoReconnectTitle = "Автопереподключение при обрыве"
    override val dropAutoReconnectDesc = "Перезапускать туннель или переключать узел при подтверждённом обрыве"
    override val dropCheckIntervalLabel = "Интервал проверки связи (сек)"
    override val msgDropDetected = "Обнаружен обрыв VPN-соединения"
    override val msgDropReconnecting = "Обнаружен обрыв связи — переподключение…"
    override val healthStatusChecking = "Проверка канала…"
    override val healthStatusSuspect = "Возможен обрыв • сброс сокетов"
    override val healthStatusDropped = "Обрыв соединения"
    override val healthStatusRecovering = "Переподключение…"
    override val autoPingTitle = "Фоновое автообновление пинга в списке"
    override val autoPingDesc = "Периодически замеряет задержку серверов и обновляет цифры в списке даже без включённого VPN"
    override val autoPingIntervalLabel = "Период фонового автопинга (мин)"
    override val autoPingMinSuffix = "м"
    override val autoPingSummaryEvery = "пинг каждые %d мин"
    override val autoPingSummaryOff = "автопинг выкл"
    override val wizardStepCounter = "Шаг %d из %d"
    override val wizardSkip = "Пропустить"
    override val wizardBack = "Назад"
    override val wizardNext = "Далее"
    override val wizardFinish = "Начать работу"
    override val wizardClose = "Закрыть"
    override val wizardWelcomeBadge = "Быстрая настройка"
    override val wizardLangTitle = "Выберите язык"
    override val wizardLangSubtitle = "Интерфейс переключится мгновенно. Язык всегда можно изменить в настройках."
    override val wizardLangRuDesc = "Полная русская локализация, подсказки и пресеты"
    override val wizardLangEnDesc = "English interface for all protocols & tuning"
    override val wizardSelectedBadge = "Выбрано"
    override val wizardThemeTitle = "Тема оформления"
    override val wizardThemeSubtitle = "Подберите комфортный стиль экрана и включите адаптацию цветов Material You."
    override val wizardThemeSystemDesc = "Автоматически следует за темой Android"
    override val wizardThemeLightDesc = "Светлая палитра с высокой читаемостью"
    override val wizardThemeDarkDesc = "Тёмная палитра для ночи и экранов AMOLED"
    override val wizardThemePreviewPrimary = "Защищено"
    override val wizardThemePreviewAccent = "Самый быстрый"
    override val wizardHwidTitle = "HWID для подписок"
    override val wizardHwidSubtitle = "Некоторые панели ограничивают число устройств по заголовку x-hwid. Данные хранятся только на устройстве."
    override val wizardHwidSkipNote = "Если ваши подписки не требуют привязку устройства, оставьте переключатель выключенным."
    override val wizardHwidPreviewHint = "Предпросмотр HTTP-заголовков"
    override val wizardAccountTitle = "Аккаунт и режим работы"
    override val wizardAccountSubtitle = "Hasuap работает полностью локально без регистрации. Войдите в Google только если нужна облачная синхронизация."
    override val wizardAccountLocalTitle = "Локальный режим (без аккаунта)"
    override val wizardAccountLocalDesc = "Серверы, подписки и правила остаются только на этом устройстве. Войти в аккаунт можно в любой момент."
    override val wizardAccountCloudTitle = "Вход через Google + Cloud Firestore"
    override val wizardAccountCloudDesc = "Изолированная облачная синхронизация серверов, подписок и правил между устройствами."
    override val wizardAccountContinueLocal = "Продолжить без аккаунта"
    override val wizardAccountFinishSignedIn = "Готово, перейти в приложение"
    override val wizardAccountSignedInReady = "Облачная синхронизация готова"
    override val settingsWizardTitle = "Мастер настройки"
    override val settingsWizardDesc = "Язык, тема, HWID и аккаунт в одном пошаговом мастере"
    override val settingsSearchPlaceholder = "Поиск по настройкам…"
    override val settingsSearchEmpty = "По запросу «%s» ничего не найдено"
    override val settingsGroupBypass = "Обход блокировок и пресеты"
    override val settingsTlsSummaryBasic = "Базовый uTLS (%s)"
    override val settingsWarpOnSummary = "Вкл • %s • %s"
    override val settingsWarpOffSummary = "Выкл • Cloudflare WireGuard"
    override val settingsGuideTitle = "Инструкция по настройкам"
    override val settingsGuideDesc = "Простой разбор всех разделов, переключателей и частых вопросов"
    override val settingsGuideIntro = "Понятная шпаргалка: что делает каждый пункт, когда его включать и как быстро решить частые проблемы."
    override val settingsGuideSearchPlaceholder = "Поиск по инструкции (MTU, пинг, банк, WARP)…"
    override val settingsGuideSearchEmpty = "В инструкции ничего не найдено по запросу «%s»"
    override val settingsGuideAllTab = "Все разделы"
    override val settingsGuideFaqTab = "Частые вопросы"
    override val settingsGuideOpenSectionBtn = "Перейти в раздел"
    override val splitAddPackageInline = "Добавить по ID пакета: %s"
    override val interfaceTitle = "Кастомизация интерфейса"
    override val interfaceDesc = "Ширина боковых отступов и общий масштаб элементов"
    override val interfaceSummaryFormat = "Отступы %d dp • Масштаб %d%%"
    override val interfaceSideMarginTitle = "Ширина боковых отступов"
    override val interfaceSideMarginDesc = "Отступ карточек и списков от левого и правого краёв экрана"
    override val interfaceScaleTitle = "Размер интерфейса"
    override val interfaceScaleDesc = "Масштабирует карточки, кнопки, значки и текст во всём приложении"
    override val interfacePresetsTitle = "Быстрые профили"
    override val interfacePresetCompact = "Компактный"
    override val interfacePresetStandard = "Стандартный"
    override val interfacePresetLarge = "Крупный"
    override val interfacePreviewTitle = "Предпросмотр компоновки"
    override val interfacePreviewNodeTitle = "Пример карточки сервера"
    override val interfacePreviewNodeSub = "Боковой отступ %d dp • Масштаб %d%%"
    override val interfaceResetDefault = "Сбросить по умолчанию"
}

object EnglishStrings : AppStrings {
    override val lang = AppLanguage.EN
    override val authTagline = "Open-Source VPN Client"
    override val authSubtitle = "Hiddify-style auto server selection, effortless Incy presets, and Exclave architecture powered by sing-box with VLESS/Reality, TLS tricks, and WARP."
    override val authFeatureSingBox = "sing-box • VLESS / Reality"
    override val authFeatureHiddify = "Hiddify Auto-Select"
    override val authFeatureIncy = "Incy Presets"
    override val authFeatureTlsWarp = "TLS Tricks & WARP"
    override val authSignInGoogle = "Sign in with Google"
    override val authSigningIn = "Signing in…"
    override val authPrivacyNote = "Profiles, subscriptions, and routing rules sync privately to your isolated Cloud Firestore space. Export or delete everything anytime."
    override val authErrorMissingConfig = "Google Sign-In configuration missing (default_web_client_id)."
    override val navHome = "Home"
    override val navProxies = "Proxies"
    override val navSettings = "Settings"
    override val statusDisconnected = "Disconnected"
    override val statusTesting = "Selecting best server…"
    override val statusConnecting = "Connecting…"
    override val statusConnected = "Protected"
    override val statusControlPlane = "TUN Ready"
    override val statusError = "Error"
    override val tapToConnect = "Tap to connect"
    override val tapToDisconnect = "Tap to disconnect"
    override val autoSelectTitle = "Server Selection"
    override val modeUrlTest = "Fastest"
    override val modeFallback = "Auto-select"
    override val modeManual = "Manual"
    override val activeNode = "Active server"
    override val noNodeSelected = "No servers added"
    override val addFirstServer = "Add server or subscription"
    override val pingAll = "Ping All"
    override val pingActive = "Test ping"
    override val pingViaTunnel = "tunnel"
    override val pingViaTcp = "TCP"
    override val msgActivePingTimeout = "Active server did not respond"
    override val testing = "Testing…"
    override val serviceCheckTitle = "Service Availability"
    override val serviceCheckRun = "Check"
    override val serviceCheckStop = "Stop"
    override val serviceCheckModeTunnel = "Tunnel"
    override val serviceCheckModeDirect = "Direct"
    override val serviceCheckOk = "Available"
    override val serviceCheckGeo = "Region"
    override val serviceCheckBlocked = "Blocked"
    override val serviceCheckTlsBlock = "TLS block"
    override val serviceCheckDnsError = "DNS"
    override val serviceCheckConnReset = "Reset"
    override val serviceCheckShowMore = "Show %d more"
    override val serviceCheckShowLess = "Show less"
    override val serviceCheckHint = "Tests YouTube, Telegram, Discord, X, Instagram, WhatsApp, AI & more"
    override val serviceCheckDone = "Services checked: %d of %d available"
    override val servicePickerTitle = "Best Server for Service"
    override val servicePickerSubtitle = "Real HTTPS & geo-block probe through each server without dropping your VPN"
    override val servicePickerAction = "Find server"
    override val servicePickerStart = "Find best"
    override val servicePickerRescan = "Re-scan"
    override val servicePickerCustomChip = "Custom site"
    override val servicePickerCustomLabel = "Domain or URL"
    override val servicePickerCustomHint = "e.g. reddit.com or https://example.org"
    override val servicePickerCustomInvalid = "Enter a valid public domain or HTTP(S) URL"
    override val servicePickerScopeAll = "All"
    override val servicePickerScopeFav = "Favorites"
    override val servicePickerBestFor = "Best for %s"
    override val servicePickerConnect = "Connect"
    override val servicePickerSwitch = "Switch"
    override val servicePickerActive = "Active"
    override val servicePickerNoServers = "Add servers or a subscription first to match a node for a service"
    override val servicePickerNoAvailable = "No tested server unlocked %s. Try refreshing your subscription or enabling TLS Fragment."
    override val servicePickerIdleHint = "Pick a service and tap \"Find best\" — Hasuap tests each server individually and ranks the fastest working node."
    override val servicePickerDone = "Found %2\$d of %3\$d working servers for %1\$s"
    override val servicePickerDoneNone = "No working servers found for %s"
    override val servicePickerSelectedMsg = "Selected %s for %s"
    override val servicePickerFindFor = "Find server for %s"
    override val servicePickerPending = "Queued"
    override val quickTogglesTitle = "Quick Setup"
    override val toggleTlsFrag = "TLS Fragment"
    override val toggleWarp = "WARP Detour"
    override val toggleAdBlock = "Block Ads"
    override val toggleBypassLan = "Bypass LAN"
    override val toggleBypassRegion = "Bypass Region"
    override val toggleBlockQuic = "Block QUIC"
    override val toggleGlobalProxy = "Global Proxy"
    override val toggleFakeIp = "FakeIP DNS"
    override val toggleMux = "H2Mux"
    override val toggleMixedCaseSni = "Mixed SNI"
    override val toggleRecordFrag = "Record Frag"
    override val toggleTlsPadding = "TLS Padding"
    override val toggleEch = "Encrypted CH"
    override val toggleTunnelMode = "TUN Mode"
    override val toggleDiscreetNotif = "Discreet Notif"
    override val tilesEditButton = "Edit tiles"
    override val tilesEditorTitle = "Edit Quick Tiles"
    override val tilesTabQuickSetup = "Quick Setup"
    override val tilesTabServices = "Services"
    override val tilesActiveSection = "Active tiles (%d)"
    override val tilesAvailableSection = "Available tiles"
    override val tilesDragHint = "Hold and drag to rearrange tiles, or tap + / − to add or hide"
    override val tilesDropToRemove = "Drop here to hide tile"
    override val tilesEmptyActive = "No active tiles. Tap + or drag a tile from below."
    override val tilesAllAdded = "All available tiles are already on your dashboard"
    override val tilesReset = "Reset"
    override val tilesDone = "Done"
    override val tilesResetDone = "Tile layout reset to default"
    override val tilesQuickEmptyHint = "Tap the edit icon above to add quick setup tiles"
    override val tilesServiceEmptyHint = "Tap the edit icon above to pin service tiles"
    override val tilesStateOn = "On"
    override val tilesStateOff = "Off"
    override val tilesMoveEarlier = "Move earlier"
    override val tilesMoveLater = "Move later"
    override val tilesAddTile = "Add %s"
    override val tilesRemoveTile = "Remove %s"
    override val tilesCreateCustomButton = "Create custom tile"
    override val tilesCustomNewQuickTitle = "New quick tile"
    override val tilesCustomEditQuickTitle = "Edit quick tile"
    override val tilesCustomNewServiceTitle = "New service tile"
    override val tilesCustomEditServiceTitle = "Edit service tile"
    override val tilesCustomNameLabel = "Tile label"
    override val tilesCustomNameHintQuick = "e.g. Germany or Anti-DPI"
    override val tilesCustomNameHintService = "e.g. Reddit (optional)"
    override val tilesCustomUrlLabel = "Domain or HTTPS URL"
    override val tilesCustomUrlHint = "reddit.com or https://2ip.ru"
    override val tilesCustomActionTypeLabel = "Tile action"
    override val tilesActionSwitchProfile = "Server"
    override val tilesActionApplyPreset = "Preset"
    override val tilesActionToggleRule = "Rule"
    override val tilesActionSelectionMode = "Selection"
    override val tilesActionCoreEngine = "Engine"
    override val tilesCustomTargetLabel = "Target"
    override val tilesCustomNoProfiles = "Add servers in the Proxies tab first"
    override val tilesCustomNewDomainRuleOption = "+ New domain rule"
    override val tilesCustomRuleDomainLabel = "Domain (e.g. reddit.com)"
    override val tilesCustomIconLabel = "Icon"
    override val tilesCustomAccentLabel = "Highlight color (tertiary)"
    override val tilesCustomProbeRuleLabel = "Check mode"
    override val tilesProbeAuto = "Auto"
    override val tilesProbeStandard = "HTTPS"
    override val tilesProbeStrictGeo = "Geo-lock"
    override val tilesCustomSaved = "Custom tile saved"
    override val tilesCustomDeleted = "Custom tile deleted"
    override val tilesCustomTargetMissing = "Linked target not found"
    override val tilesCustomActive = "Active"
    override val tilesCustomSwitch = "Switch"
    override val tilesCustomRuleMissing = "Missing"
    override val tilesEditCustom = "Edit %s"
    override val tilesDeleteCustom = "Delete tile"
    override val telemetryTitle = "Session Telemetry"
    override val download = "Download"
    override val upload = "Upload"
    override val sessionTime = "Uptime"
    override val cloudSynced = "Cloud synced"
    override val coreNativeBadge = "sing-box + Xray"
    override val coreControlBadge = "sing-box config • TUN"
    override val coreDialogTitle = "Core Engines (sing-box + Xray)"
    override val coreDialogNativeBody = "Both native sing-box (TUN, DNS, routing, WARP, Hysteria2) and Xray-core 26.11.9 (VLESS/Reality, xHTTP/SplitHTTP, VMess, Trojan, Shadowsocks, TLS Fragment) are bundled and active. Switch modes under Settings → Core, DNS & TUN."
    override val coreDialogControlBody = "Android VpnService, TUN interface, per-app split tunneling, sing-box 1.11+ JSON compiler, real TCP/TLS latency prober, and Cloudflare WARP registration are all active.\n\nBecause official SagerNet/sing-box does not publish libbox.aar on Maven Central, build the open-source core with gomobile and drop it into app/libs/libbox.aar for full VLESS/Reality packet forwarding:\n\ngomobile bind -target=android -o libbox.aar ./experimental/libbox\n\nHasuap links libbox automatically at build time with zero runtime binary downloads."
    override val presetActiveLabel = "Preset"
    override val tabNodes = "Servers"
    override val tabSubscriptions = "Subscriptions"
    override val searchNodes = "Search name, host, SNI…"
    override val filterAll = "All"
    override val filterFavorites = "Favorites"
    override val serverPriorityAddFav = "Add to favorites"
    override val serverPriorityRemoveFav = "Remove from favorites"
    override val serverPriorityLower = "Lower priority"
    override val serverPriorityRestore = "Restore priority"
    override val serverPriorityLowBadge = "Low"
    override val msgServerFavorited = "Added %s to favorites"
    override val msgServerUnfavorited = "Removed %s from favorites"
    override val msgServerPriorityLowered = "Lowered priority for %s"
    override val msgServerPriorityRestored = "Restored priority for %s"
    override val sortPing = "Latency"
    override val sortName = "Name"
    override val sortRecent = "Newest"
    override val addServer = "Add"
    override val importSheetTitle = "Import Configuration"
    override val importClipboard = "From Clipboard"
    override val importClipboardDesc = "VLESS/Reality, VMess, Trojan, SS, Hy2, WARP, Base64 or JSON"
    override val importSubscription = "Subscription URL"
    override val importSubscriptionDesc = "HTTPS link with auto-refresh and quota headers"
    override val importQrCamera = "Scan QR Code"
    override val importQrCameraDesc = "Point camera at a server or subscription QR code"
    override val importQrGallery = "QR from Photo Picker"
    override val importQrGalleryDesc = "Decode screenshot with zero storage permissions"
    override val importManual = "Create Manually"
    override val importManualDesc = "VLESS/Reality, WireGuard/WARP and other protocols"
    override val importFile = "Import from File"
    override val importFileDesc = "sing-box JSON, URI list TXT, or Hasuap ZIP backup"
    override val emptyNodesTitle = "No servers yet"
    override val emptyNodesBody = "Import a subscription URL, paste a VLESS/Reality URI from clipboard, scan a QR code, or generate a WARP account in Tuning."
    override val emptySubsTitle = "No subscriptions"
    override val emptySubsBody = "Add a remote subscription URL to sync server lists and monitor traffic quotas."
    override val refreshAll = "Refresh All"
    override val refresh = "Refresh"
    override val nodesCount = "servers"
    override val trafficUsed = "Traffic"
    override val expiresOn = "Expires"
    override val unlimited = "Unlimited"
    override val neverUpdated = "Never updated"
    override val edit = "Edit"
    override val showQr = "QR Code"
    override val copyUri = "Copy URI"
    override val viewJson = "Server JSON"
    override val delete = "Delete"
    override val ping = "Ping"
    override val pingTimeout = "Timeout"
    override val pingUntested = "—"
    override val speedUnitMbps = "Mbps"
    override val speedUnitKbps = "Kbps"
    override val save = "Save"
    override val cancel = "Cancel"
    override val close = "Close"
    override val copy = "Copy"
    override val copied = "Copied to clipboard"
    override val addSubTitle = "New Subscription"
    override val subNameLabel = "Subscription name"
    override val subUrlLabel = "HTTPS Subscription URL"
    override val subIntervalLabel = "Auto-update (hours, 0 = manual)"
    override val fetchAndSave = "Fetch & Save"
    override val groupFavoritesTitle = "Favorites"
    override val groupManualTitle = "Manual nodes"
    override val subStatusActive = "Active"
    override val subStatusPaused = "Paused"
    override val subPauseAction = "Pause subscription"
    override val subResumeAction = "Resume"
    override val subViewServers = "View servers"
    override val subEditTitle = "Edit Subscription"
    override val subWebPageLabel = "Account / portal URL (optional)"
    override val subOpenPortal = "Account portal"
    override val subQrCode = "Subscription QR"
    override val subRefreshAfterSave = "Refresh servers after saving"
    override val subDeleteConfirmTitle = "Delete subscription?"
    override val subDeleteConfirmBody = "Subscription \"%s\" and all its %d server(s) will be deleted."
    override val subAutoUpdateOff = "Manual"
    override val subAutoUpdateEvery = "Every %d h"
    override val subMoreActions = "Manage subscription"
    override val subPortalMissingHint = "No portal link received from provider — you can set one in Edit"
    override val subPingNodes = "Ping subscription servers"
    override val editProfileTitle = "Edit Server"
    override val newProfileTitle = "New Server"
    override val fieldName = "Name"
    override val fieldProtocol = "Protocol"
    override val fieldAddress = "Address (host / IP)"
    override val fieldPort = "Port"
    override val fieldUuid = "UUID / Password / Private Key"
    override val fieldFlow = "Flow (e.g. xtls-rprx-vision)"
    override val fieldSecurity = "Security"
    override val fieldSni = "SNI (Server Name)"
    override val fieldFingerprint = "uTLS Fingerprint"
    override val fieldPublicKey = "Public Key (pbk / peer key)"
    override val fieldShortId = "Short ID (sid)"
    override val fieldSpiderX = "SpiderX (spx)"
    override val fieldTransport = "Transport"
    override val fieldPath = "Path"
    override val fieldHost = "Host header"
    override val fieldServiceName = "gRPC Service Name"
    override val fieldAlpn = "ALPN (comma-separated)"
    override val fieldAllowInsecure = "Allow insecure TLS certificates"
    override val qrScannerTitle = "Scan QR Code"
    override val qrScannerHint = "Align configuration QR code inside the frame"
    override val qrPermissionTitle = "Camera permission required"
    override val qrPermissionBody = "Grant camera access to scan a QR code or pick an existing screenshot from your gallery."
    override val qrGrantPermission = "Allow Camera"
    override val qrPickImage = "Pick Photo"
    override val qrNotFoundInImage = "No QR code detected in selected image"
    override val qrToggleTorch = "Flashlight"
    override val qrCameraUnavailable = "Camera unavailable"
    override val qrOpenSettings = "Open Settings"
    override val tuningPresets = "Presets"
    override val tuningTls = "TLS Tricks"
    override val tuningWarp = "WARP"
    override val presetSubtitle = "One-tap Incy-style setup — applies balanced TLS, WARP, and routing tweaks while keeping full manual control."
    override val presetBalanced = "Balanced"
    override val presetBalancedDesc = "Optimal speed, LAN & region bypass, ad blocking, Chrome uTLS."
    override val presetAntiDpi = "Anti-DPI Max"
    override val presetAntiDpiDesc = "TLS Fragment (tlshello), Record Fragment, Mixed-Case SNI, Padding & QUIC block."
    override val presetWarpChain = "WARP Chain"
    override val presetWarpChainDesc = "Proxy → Cloudflare WARP detour + m4 noise packets & TLS Fragment."
    override val presetRegional = "Smart Regional"
    override val presetRegionalDesc = "Direct access for domestic sites, everything else via UrlTest."
    override val presetGlobal = "Global Tunnel"
    override val presetGlobalDesc = "All traffic (except LAN) routed through the active proxy server."
    override val presetCustom = "Custom"
    override val applyPreset = "Apply"
    override val applied = "Active"
    override val tlsFragmentTitle = "TLS Fragment"
    override val tlsFragmentDesc = "Splits ClientHello into timed chunks to bypass DPI inspection."
    override val tlsPackets = "Packets (tlshello / 1-3)"
    override val tlsLength = "Fragment length (bytes)"
    override val tlsInterval = "Interval (ms)"
    override val tlsRecordFrag = "TLS Record Fragmentation"
    override val tlsRecordFragDesc = "Splits outgoing TLS records (hiddify-sing-box)."
    override val tlsMixedSni = "Mixed-Case SNI"
    override val tlsMixedSniDesc = "Randomizes SNI hostname casing (e.g. ExAmPlE.cOm)."
    override val tlsPadding = "TLS Padding"
    override val tlsPaddingDesc = "Appends random padding length to ClientHello."
    override val tlsPaddingSize = "Padding size (bytes)"
    override val tlsUtlsFp = "uTLS Fingerprint"
    override val tlsEch = "Encrypted Client Hello (ECH)"
    override val tlsEchDesc = "Encrypts SNI when supported by upstream server."
    override val tlsEchConfig = "ECH Config (Base64, optional)"
    override val tlsMuxTitle = "Multiplex (Mux)"
    override val tlsMuxDesc = "Multiplexes TCP streams over a single proxy connection."
    override val tlsMuxProtocol = "Mux Protocol"
    override val tlsMuxStreams = "Max streams"
    override val tlsMuxPadding = "Mux Padding"
    override val tlsBrutal = "TCP Brutal (100 Mbps)"
    override val warpEnableTitle = "Cloudflare WARP"
    override val warpEnableDesc = "WireGuard WARP as a direct tunnel or chained detour outbound."
    override val warpModeTitle = "WARP Routing Mode"
    override val warpModeDirect = "Direct WARP"
    override val warpModeWarpToProxy = "WARP → Proxy"
    override val warpModeProxyToWarp = "Proxy → WARP"
    override val warpModeWarpInWarp = "WARP-in-WARP"
    override val warpAutoRegister = "Auto-Register WARP"
    override val warpRegistering = "Registering with Cloudflare…"
    override val warpScanEndpoints = "Scan Endpoints"
    override val warpEndpoint = "Endpoint (IP:port)"
    override val warpPrivateKey = "Private Key (X25519)"
    override val warpPeerKey = "Peer Public Key"
    override val warpIpv4 = "Local IPv4"
    override val warpIpv6 = "Local IPv6"
    override val warpReserved = "Reserved bytes (r1,r2,r3)"
    override val warpLicense = "WARP+ License (optional)"
    override val warpMtu = "WARP MTU"
    override val warpNoiseTitle = "Noise / AmneziaWG Packets"
    override val warpNoiseDesc = "Sends disguised UDP junk packets before WireGuard handshake."
    override val warpNoiseCount = "Packet count"
    override val warpNoiseSize = "Packet size (bytes)"
    override val warpNoiseDelay = "Delay (ms)"
    override val warpAddAsNode = "Save WARP as standalone server"
    override val routingQuickTitle = "Quick Rules"
    override val routingBypassLan = "Bypass LAN & Private IPs"
    override val routingBypassRegion = "Bypass domestic region domains"
    override val routingBlockAds = "Block ads & trackers"
    override val routingBlockQuic = "Block QUIC (UDP 443)"
    override val routingGlobalProxy = "Global proxy (all traffic)"
    override val routingRegionCode = "Region code (ru / ir / cn / ua / kz)"
    override val customRulesTitle = "Custom Routing Rules"
    override val addRule = "Add Rule"
    override val ruleLabel = "Label"
    override val ruleType = "Match type"
    override val rulePattern = "Pattern (domain, CIDR or port)"
    override val ruleAction = "Action"
    override val actionProxy = "Proxy"
    override val actionDirect = "Direct"
    override val actionBlock = "Block"
    override val emptyRulesHint = "Add domains, IP CIDRs, or ports for fine-grained sing-box routing."
    override val splitModeAll = "All"
    override val splitModeBypass = "Bypass"
    override val splitModeOnly = "Only selected"
    override val splitSearchApps = "Search by name, package, or ID…"
    override val splitAddPackage = "Add package ID manually"
    override val exportTitle = "Export & Backup"
    override val exportDesc = "Export all configurations via Android Storage Access Framework (SAF) with zero storage permissions."
    override val exportSingBoxJson = "sing-box JSON"
    override val exportUriPlain = "URI List (.txt)"
    override val exportUriBase64 = "URI Base64 (.txt)"
    override val exportZipBackup = "Full ZIP Archive"
    override val importBackupFile = "Import / Restore from File"
    override val importModeTitle = "How should configs be imported?"
    override val importModeMerge = "Merge with existing"
    override val importModeReplace = "Replace servers"
    override val openLiveLogs = "Live Logs"
    override val openJsonInspector = "sing-box JSON Inspector"
    override val liveLogsTitle = "Hasuap Live Logs"
    override val logsEmpty = "No log events recorded yet."
    override val logsClear = "Clear"
    override val logsExport = "Save .log"
    override val logsPause = "Pause"
    override val logsResume = "Resume"
    override val logsSearch = "Filter text…"
    override val jsonInspectorTitle = "sing-box 1.11+ Configuration"
    override val jsonLines = "lines"
    override val jsonOutbounds = "outbounds"
    override val jsonRules = "rules"
    override val coreNetworkTitle = "Core, DNS & TUN"
    override val urlTestUrl = "In-VPN core probe URL (UrlTest)"
    override val urlTestUrlHint = "Lightweight 204 probe inside the active tunnel used by sing-box to switch servers"
    override val urlTestInterval = "In-VPN core probe interval (sec)"
    override val urlTestIntervalHint = "How often sing-box re-probes nodes while VPN is active (does not refresh UI list badges)"
    override val urlTestTolerance = "Switch tolerance (ms)"
    override val dnsRemote = "Remote DNS (DoH/DoT)"
    override val dnsDirect = "Direct DNS"
    override val dnsFakeIp = "FakeIP DNS"
    override val coreDnsFakeIpDesc = "Maps DNS responses to virtual IPs for instant domain-based routing"
    override val coreAutoSelectMovedHint = "UrlTest endpoint, switching thresholds, and auto-ping live under Auto-Select Rules."
    override val tunStack = "TUN Stack"
    override val tunMtu = "Tunnel MTU"
    override val ipv6Mode = "IPv6 Mode"
    override val openSystemVpn = "Always-On VPN & Kill Switch"
    override val openSystemVpnDesc = "Open Android system VPN settings"
    override val languageLabel = "Interface language"
    override val themeLabel = "Theme mode"
    override val themeSystem = "System"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val dynamicColorLabel = "Material You Dynamic Color"
    override val dynamicColorDesc = "Adapt colors to device wallpaper (Android 12+)"
    override val signOut = "Sign Out"
    override val deleteCloudData = "Clear Cloud Data"
    override val deleteCloudConfirmTitle = "Delete all cloud data?"
    override val deleteCloudConfirmBody = "All your servers, subscriptions, routing rules, and settings will be removed from Cloud Firestore. Exporting a ZIP backup first is recommended."
    override val confirm = "Delete"
    override val aboutTitle = "About (Open-Source)"
    override val aboutSubtitle = "Hasuap v1.0.0 • GNU GPL-3.0 License"
    override val aboutLicense = "Open-source • Ad-free • Zero telemetry • Full config portability"
    override val aboutCredits = "Inspired by and compatible with the open-source ecosystem:\n• sing-box (SagerNet) — universal proxy platform\n• Exclave — modular Android architecture\n• Hiddify — UrlTest auto-select, TLS tricks & WARP noise\n• Incy — clean presets & approachable configuration"
    override val aboutLibboxGuide = "libbox.aar Core Guide"
    override val msgImportedNodes = "Imported %d server(s)"
    override val msgNothingToImport = "No supported links or configurations found"
    override val msgExportSuccess = "File exported successfully"
    override val msgExportFailed = "Export failed: %s"
    override val msgWarpRegistered = "Cloudflare WARP account registered!"
    override val msgNeedServerOrWarp = "Add at least one server or enable direct WARP"
    override val msgVpnPermissionDenied = "Android VPN permission was denied"
    override val msgSubUpdated = "Subscription updated (%d servers)"
    override val msgSubPaused = "Subscription \"%s\" paused"
    override val msgSubResumed = "Subscription \"%s\" resumed"
    override val msgSubSaved = "Subscription settings saved"
    override val msgAllSubsPaused = "All subscriptions are paused — resume one or add a manual server"
    override val msgCloudCleared = "Cloud data cleared"
    override val msgValidationError = "Please check the required fields"
    override val msgPingDone = "Latency test complete (%d reachable)"
    override val msgSpeedTestDone = "Speed test: %d nodes • peak %.1f Mbps"
    override val localModeBadge = "Local mode"
    override val localModeSubtitle = "No account • stored only on this device"
    override val accountSignedOutTitle = "Not signed in"
    override val accountSignedOutDesc = "All profiles, subscriptions, and routing rules are saved locally. Google Sign-In is only needed if you want cloud sync across devices."
    override val accountOptionalNote = "Sign-in is completely optional and never runs automatically."
    override val accountCloudActiveDesc = "Cloud Firestore sync is active"
    override val migrateLocalTitle = "Local data detected"
    override val migrateLocalDesc = "You have configurations saved locally before signing in. You can upload them to your cloud account."
    override val migrateLocalButton = "Upload to Cloud"
    override val migratingLocal = "Uploading…"
    override val msgLocalMigrated = "Local data uploaded to cloud (%d servers)"
    override val deleteLocalData = "Clear Local Data"
    override val deleteLocalConfirmTitle = "Delete all local data?"
    override val deleteLocalConfirmBody = "All servers, subscriptions, routing rules, and tunnel settings on this device will be removed. Exporting a ZIP backup first is recommended."
    override val msgLocalCleared = "Local data cleared"
    override val settingsSubtitle = "Connection, routing, diagnostics & profile"
    override val settingsGroupAccount = "Account & Cloud"
    override val settingsGroupProfileData = "Profile & Data"
    override val settingsGroupConnection = "VPN & Network"
    override val settingsGroupRoutingSystem = "Routing & System"
    override val settingsGroupAppearance = "Appearance"
    override val settingsGroupDiagnosticsAbout = "Diagnostics & About"
    override val settingsItemBackupDesc = "Export JSON, URI, ZIP & restore from file"
    override val settingsItemCoreEngine = "Core Engine"
    override val settingsItemAboutDesc = "v1.0.0 • GNU GPL-3.0 • Open-Source"
    override val settingsEventsCount = "events"
    override val msgSettingsSaved = "Settings saved"
    override val hwidTitle = "HWID Headers"
    override val hwidNavSubtitleOff = "Off • device headers are not sent"
    override val hwidNavSubtitleOn = "On • x-hwid: %s"
    override val hwidEnableTitle = "Send HWID with subscriptions"
    override val hwidEnableDesc = "Attaches the x-hwid HTTP header when fetching or updating subscription URLs (used by panels with device limits)."
    override val hwidValueLabel = "x-hwid value (custom or random)"
    override val hwidRegenerate = "Regenerate"
    override val msgHwidRegenerated = "New HWID generated"
    override val hwidHeadersSection = "Additional Device Headers"
    override val hwidSendDeviceInfo = "Send OS version & device model"
    override val hwidSendDeviceInfoDesc = "Attaches x-device-os, x-ver-os, and x-device-model"
    override val hwidSendLocale = "Send device locale"
    override val hwidSendLocaleDesc = "Attaches x-device-locale header"
    override val hwidDeviceModelLabel = "Custom device model (optional)"
    override val hwidDeviceModelPlaceholder = "Default: %s"
    override val hwidUserAgentSection = "User-Agent Header"
    override val hwidUserAgentLabel = "User-Agent for subscription requests"
    override val hwidPreviewTitle = "HTTP Headers Preview"
    override val hwidPreviewDesc = "Exact headers sent on the next subscription refresh:"
    override val hwidPrivacyNote = "For privacy, Hasuap uses a random, resettable app-scoped identifier instead of permanent IMEI, MAC, or hardware serial numbers. HWID settings stay strictly on this device."
    override val settingsItemRoutingTitle = "Routing Rules"
    override val settingsItemAppsTitle = "Proxied Apps"
    override val splitAllAppsSummary = "All apps via VPN"
    override val splitAllAppsHint = "Select Bypass or Only selected to choose which apps use the VPN tunnel."
    override val splitEmptyApps = "No matching apps found"
    override val splitShowSystemApps = "Show system apps"
    override val splitSystemBadge = "Sys"
    override val modeAutoShort = "Fastest"
    override val modeWarp = "WARP"
    override val warpPureTitle = "Pure WARP (Cloudflare)"
    override val warpPureDesc = "Direct WARP tunnel without a proxy server"
    override val warpPureKeyReady = "Ready"
    override val warpPureNoKey = "No key"
    override val warpPureConfigure = "Configure WARP"
    override val dashboardAllServers = "All servers"
    override val dashboardManualServers = "Manual servers"
    override val dashboardExpandServers = "Expand subscription servers"
    override val coreEngineTitle = "Proxy Core Engine"
    override val coreEngineAuto = "Auto"
    override val coreEngineXray = "Xray-core"
    override val coreEngineSingBox = "sing-box"
    override val coreEngineAutoDesc = "Automatically uses Xray-core for xHTTP/SplitHTTP servers and sing-box for everything else."
    override val coreEngineXrayDesc = "Routes VLESS, VMess, Trojan, and Shadowsocks via Xray-core 26.11.9 (TUN, WARP, and Hysteria2 stay on sing-box)."
    override val coreEngineSingBoxDesc = "Uses sing-box only without spawning Xray-core (lower RAM, no native xHTTP)."
    // TUN / Proxy mode, Stealth & Keep-Alive
    override val tunnelModeLabel = "Connection mode"
    override val tunnelModeTun = "TUN"
    override val tunnelModeProxy = "Proxy"
    override val tunnelModeTunDesc = "System-wide Android VPN (all traffic + local HTTP/SOCKS5 proxy)."
    override val tunnelModeProxyDesc = "Local HTTP/SOCKS5 proxy only — no VPN interface or status bar key icon."
    override val statusProxyActive = "Proxy active"
    override val proxyAddressCopied = "Proxy address copied"
    override val proxyPortLabel = "Local proxy port (1024–65535)"
    override val proxyPortApply = "Apply"
    override val proxyPortInvalid = "Enter a port between 1024 and 65535"
    override val proxyAllowLanTitle = "Allow LAN connections"
    override val proxyAllowLanDesc = "Bind to 0.0.0.0 instead of 127.0.0.1 for other Wi-Fi devices"
    override val proxyEndpointsTitle = "Local proxy endpoints"
    override val stealthSettingsTitle = "Tunnel, stability & stealth"
    override val stealthBadgeNoRoot = "No Root"
    override val stealthBadgeRoot = "Root"
    override val stealthBadgeSilent = "silent"
    override val stealthBadgeHidden = "hidden"
    override val stealthBadgeWakeLock = "WakeLock"
    override val stealthBadgeWatchdog = "drop %ds"
    override val stealthRootSectionHeader = "Root tools (optional)"
    override val stealthRootSectionHintCollapsed = "Hide VPN icon, global proxy, Doze whitelist & OOM boost"
    override val stealthSectionHideNoRoot = "Hide connections"
    override val stealthSectionHideRoot = "Hide connections (Root)"
    override val stealthSectionMemoryNoRoot = "Prevent memory eviction"
    override val stealthSectionMemoryRoot = "Prevent eviction (Root)"
    override val stealthExcludeRecentsTitle = "Exclude from Recents"
    override val stealthExcludeRecentsDesc = "Removes Hasuap from Android's recent apps overview"
    override val stealthBlockScreenshotsTitle = "Block screen capture & preview"
    override val stealthBlockScreenshotsDesc = "FLAG_SECURE: blocks screenshots and blanks recents thumbnail"
    override val stealthDiscreetNotifTitle = "Discreet notification & session"
    override val stealthDiscreetNotifDesc = "Silent MIN channel, hidden on lock screen, neutral text & TUN label"
    override val stealthOpenNotifChannel = "System notification channel"
    override val stealthOpenNotifChannelDesc = "Open Android settings to minimize or silence the notification icon"
    override val stealthRootCardTitle = "Root access status (su)"
    override val stealthRootCheckBtn = "Check"
    override val stealthRootRecheckBtn = "Recheck"
    override val stealthRootStatusUnknown = "Not checked yet — tap to test su"
    override val stealthRootStatusGranted = "Root granted (uid=0)"
    override val stealthRootStatusDenied = "Root unavailable or denied"
    override val stealthRootGlobalProxyTitle = "Global HTTP proxy (in Proxy mode)"
    override val stealthRootGlobalProxyDesc = "Routes system apps via 127.0.0.1 with no VPN key icon. Auto-clears on disconnect"
    override val stealthRootResetProxyBtn = "Reset global HTTP proxy"
    override val stealthRootHideVpnIconTitle = "Status bar VPN key icon"
    override val stealthRootHideVpnIconDesc = "Hides the system vpn indicator via icon_blacklist"
    override val stealthRootHideBtn = "Hide"
    override val stealthRootShowBtn = "Restore"
    override val memoryBatteryTitle = "Android battery optimization"
    override val memoryBatteryExempt = "Unrestricted — less likely to be killed in background"
    override val memoryBatteryRestricted = "Optimized — switch to Unrestricted to keep alive"
    override val memoryBatteryOpenBtn = "Battery"
    override val memoryAppSettingsBtn = "App info"
    override val memoryWakeLockTitle = "Hold CPU (Partial WakeLock)"
    override val memoryWakeLockDesc = "Prevents CPU deep sleep while tunnel is active (slightly higher battery use)"
    override val memoryCoreLimitTitle = "Core memory limit (anti-OOM)"
    override val memoryCoreLimitDesc = "Soft Go GC limit in libbox to prevent Android LMK kills"
    override val memoryKeepOnSwipeTitle = "Keep alive on task swipe"
    override val memoryKeepOnSwipeDesc = "Keeps the foreground service running when swiped from Recents"
    override val memoryAlwaysOnTitle = "Always-on VPN"
    override val memoryAlwaysOnDesc = "System Android setting to keep and restart TUN automatically"
    override val memoryRootDozeTitle = "Doze whitelist"
    override val memoryRootDozeDesc = "Adds package to dumpsys deviceidle whitelist"
    override val memoryRootAllowBtn = "Allow"
    override val memoryRootResetBtn = "Reset"
    override val memoryRootBgTitle = "Unrestricted background (AppOps)"
    override val memoryRootBgDesc = "Sets RUN_ANY_IN_BACKGROUND allow and standby bucket active"
    override val memoryRootOomAutoTitle = "Auto OOM protection (-900) on connect"
    override val memoryRootOomAutoDesc = "Lowers oom_score_adj for Hasuap and Xray-core after connecting"
    override val memoryRootOomNowBtn = "Apply OOM -900 now"
    override val msgRootGranted = "Root access confirmed"
    override val msgRootDenied = "Root access unavailable"
    override val msgRootActionFailed = "Root command failed"
    override val msgRootVpnIconHidden = "VPN status bar icon hidden"
    override val msgRootVpnIconShown = "VPN status bar icon restored"
    override val msgRootProxyCleared = "Global HTTP proxy cleared"
    override val msgRootDozeAdded = "Added to Doze whitelist"
    override val msgRootDozeRemoved = "Removed from Doze whitelist"
    override val msgRootBgAllowed = "Background AppOps restrictions removed"
    override val msgRootBgReset = "Background AppOps restored to default"
    override val msgRootOomApplied = "Applied oom_score_adj = -900"
    override val msgPortSaved = "Proxy port saved: %d"
    override val autoSelectSettingsTitle = "Auto-Select Rules"
    override val autoSelectRulesSummary = "tolerance %d ms • fallback %d ms • %ds"
    override val autoSelectPreviewTitle = "Matched server preview"
    override val autoSelectPreviewEmpty = "No servers available to preview"
    override val autoSelectPingNow = "Probe"
    override val autoSelectPingSection = "Latency probing & auto-ping"
    override val autoSelectThresholdsSection = "Switch thresholds"
    override val autoSelectUrlTestToleranceHint = "Fastest mode: switches only when another node is faster by more than this margin."
    override val autoSelectFallbackTolerance = "Fallback switch threshold (ms)"
    override val autoSelectFallbackToleranceHint = "Auto-select mode: stays on primary and switches to backup only on failure or large slowdown."
    override val autoSelectMaxPingLabel = "Max acceptable ping (ms, 0 = unlimited)"
    override val autoSelectNoLimit = "No limit"
    override val autoSelectRulesSection = "Selection rules & priorities"
    override val autoSelectProbeOnConnectTitle = "Auto-probe on connect"
    override val autoSelectProbeOnConnectDesc = "Measure server latencies before connecting if pings are not yet known"
    override val autoSelectPreferFavTitle = "Prefer favorite servers"
    override val autoSelectPreferFavDesc = "Prioritize starred servers over regular ones whenever reachable"
    override val autoSelectFallbackSortTitle = "Sort fallback list by latency"
    override val autoSelectFallbackSortDesc = "Order Fallback candidates from fastest to slowest instead of list order"
    override val autoSelectInterruptTitle = "Interrupt connections on switch"
    override val autoSelectInterruptDesc = "Close existing sockets immediately when switching nodes (interrupt_exist_connections)"
    override val autoSelectPreferredRegionsLabel = "Preferred regions / tags"
    override val autoSelectPreferredRegionsHint = "Comma-separated: NL, DE, FI"
    override val autoSelectExcludeKeywordsLabel = "Exclude nodes matching words"
    override val autoSelectExcludeKeywordsHint = "Comma-separated: info, expire, traffic"
    override val autoSelectExcludeInfoPreset = "+ Info nodes (info, expire, traffic)"
    override val autoSelectSaveApply = "Save & Apply"
    override val autoSelectResetDefaults = "Reset Rules"
    override val autoSelectRulesApplied = "Auto-selection rules applied"
    override val autoSelectRealUrlTestTitle = "Real Proxy URLTest (HTTP 204)"
    override val autoSelectRealUrlTestDesc = "Hiddify strategy: tests real end-to-end HTTP traffic through each proxy instead of raw TCP handshake alone"
    override val autoSelectAntiFlapTitle = "Unstable node penalty (anti-flap)"
    override val autoSelectAntiFlapDesc = "Applies a decaying score penalty to nodes with recent URLTest failures or tunnel drops"
    override val autoSelectNoiseFilterTitle = "Auto-skip subscription info rows"
    override val autoSelectNoiseFilterDesc = "Ignores traffic/expiry banners and localhost placeholders during auto-select and probing"
    override val autoSelectPingTtlLabel = "Ping freshness TTL"
    override val autoSelectPingTtlOff = "No expiry"
    override val autoSelectStrategySection = "Auto-select strategy"
    override val autoSelectStrategyHiddifyTitle = "Hiddify (Balanced)"
    override val autoSelectStrategyHiddifyDesc = "50 ms tolerance • 300s interval • 5m TTL • anti-flap protection"
    override val autoSelectStrategySpeedTitle = "Max Speed"
    override val autoSelectStrategySpeedDesc = "Tests real internet download speed through each server (Mbps) • 2m TTL • 120s interval"
    override val autoSelectStrategyStableTitle = "Fewer Switches"
    override val autoSelectStrategyStableDesc = "250 ms tolerance • 600s interval • 15m TTL • keeps working node steady"
    override val autoSelectStrategyLoaded = "Loaded «%s» strategy (tap Save & Apply)"
    override val autoSelectHiddifyPresetBtn = "Apply Hiddify Default Strategy"
    override val autoSelectHiddifyPresetApplied = "Loaded Hiddify strategy preset (tap Save & Apply)"
    override val autoSelectServiceSection = "Service-targeted auto-select"
    override val autoSelectServiceToggleTitle = "Auto-select for a service"
    override val autoSelectServiceToggleDesc = "In auto modes, probe the chosen service on connect (skipping geo-blocked nodes) and keep only working servers"
    override val autoSelectServiceActiveSummary = "for %s"
    override val autoSelectServicePickAction = "Find & Connect Now"
    override val autoSelectServiceCustomHint = "Custom domain or URL (e.g. gemini.google.com)"
    override val dashboardServiceAutoTitle = "Auto-select for"
    override val dashboardServiceAutoPickChip = "Auto-select for service…"
    override val dashboardServiceAutoClear = "Clear service target"
    override val servicePickerAutoConnectBtn = "Auto-pick & Connect"
    override val servicePickerPinAutoTargetBtn = "Use for auto-select"
    override val servicePickerPinnedAutoTargetBtn = "Used for auto-select"
    override val msgServiceAutoTargetSaved = "Auto-select target set to %s"
    override val msgServiceAutoTargetCleared = "Auto-select switched to general latency"
    override val msgServiceAutoPicking = "Finding a working server for %s…"
    override val msgServiceAutoPicked = "Auto-selected (%s): %s · %d ms"
    override val aboutGithubButton = "GitHub • Andreydr0id/Hasuap"
    override val updateCheckButton = "Check for updates"
    override val updateChecking = "Checking latest release…"
    override val updateAvailableTitle = "Update available: %s"
    override val updateAvailableInline = "New release tag %s available (installed v%s)"
    override val updateBannerDesc = "Tap to view release notes and download APK"
    override val updateDownloadButton = "Download / Open Release"
    override val updateUpToDate = "You are on the latest version (%s)"
    override val updateCheckFailed = "Failed to check for updates"
    override val updateLaterButton = "Later"
    override val updateLatestTagOnlyNote = "Checks only the latest stable GitHub release tag."
    override val toggleVpnConnection = "VPN Connection"
    override val qsSystemTileTitle = "Quick Settings tile"
    override val qsSystemTileDescApi33 = "Add one-tap VPN toggle to Android Quick Settings shade"
    override val qsSystemTileDescLegacy = "Open your Android Quick Settings editor and drag the Hasuap VPN tile"
    override val qsSystemTileAddAction = "Add to Quick Settings"
    override val qsSystemTileAdded = "VPN tile added to Quick Settings"
    override val qsSystemTileAlreadyAdded = "VPN tile is already in Quick Settings"
    override val qsSystemTileDeclined = "Adding Quick Settings tile was cancelled"
    override val dropDetectSectionTitle = "Connection drop detection"
    override val dropDetectTitle = "Auto-detect connection drops"
    override val dropDetectDesc = "Monitor tunnel reachability & core health and reset stalled sockets on network changes"
    override val dropAutoReconnectTitle = "Auto-reconnect on drop"
    override val dropAutoReconnectDesc = "Automatically restart the tunnel or switch servers after a confirmed drop"
    override val dropCheckIntervalLabel = "Health check interval (sec)"
    override val msgDropDetected = "VPN connection drop detected"
    override val msgDropReconnecting = "Connection dropped — reconnecting…"
    override val healthStatusChecking = "Checking tunnel…"
    override val healthStatusSuspect = "Possible drop • resetting sockets"
    override val healthStatusDropped = "Connection dropped"
    override val healthStatusRecovering = "Reconnecting…"
    override val autoPingTitle = "Background list ping auto-refresh"
    override val autoPingDesc = "Periodically measures server latency and updates UI list badges even while VPN is off"
    override val autoPingIntervalLabel = "Background ping interval (min)"
    override val autoPingMinSuffix = "m"
    override val autoPingSummaryEvery = "ping every %d min"
    override val autoPingSummaryOff = "auto-ping off"
    override val wizardStepCounter = "Step %d of %d"
    override val wizardSkip = "Skip"
    override val wizardBack = "Back"
    override val wizardNext = "Next"
    override val wizardFinish = "Get Started"
    override val wizardClose = "Close"
    override val wizardWelcomeBadge = "Quick Setup"
    override val wizardLangTitle = "Choose language"
    override val wizardLangSubtitle = "The interface updates immediately. You can change the language anytime in Settings."
    override val wizardLangRuDesc = "Полная русская локализация, подсказки и пресеты"
    override val wizardLangEnDesc = "Clean English UI for all protocols & tuning"
    override val wizardSelectedBadge = "Selected"
    override val wizardThemeTitle = "Theme & appearance"
    override val wizardThemeSubtitle = "Pick a comfortable visual style and optionally adapt colors to your wallpaper."
    override val wizardThemeSystemDesc = "Follows your Android system appearance"
    override val wizardThemeLightDesc = "Crisp daylight surface palette"
    override val wizardThemeDarkDesc = "Low-glare dark palette for night & AMOLED"
    override val wizardThemePreviewPrimary = "Protected"
    override val wizardThemePreviewAccent = "Fastest"
    override val wizardHwidTitle = "Subscription HWID"
    override val wizardHwidSubtitle = "Some panels limit devices using the x-hwid header. These settings stay strictly on your device."
    override val wizardHwidSkipNote = "Leave this off if your subscriptions do not require device binding."
    override val wizardHwidPreviewHint = "HTTP headers preview"
    override val wizardAccountTitle = "Account & sync mode"
    override val wizardAccountSubtitle = "Hasuap works completely locally with zero account required. Sign in with Google only if you want cloud sync."
    override val wizardAccountLocalTitle = "Local mode (no account)"
    override val wizardAccountLocalDesc = "Servers, subscriptions, and routing rules stay strictly on this device. You can sign in later anytime."
    override val wizardAccountCloudTitle = "Google Sign-In + Cloud Firestore"
    override val wizardAccountCloudDesc = "Isolated cloud backup and sync for your servers, subscriptions, and rules across devices."
    override val wizardAccountContinueLocal = "Continue without account"
    override val wizardAccountFinishSignedIn = "Done, open Hasuap"
    override val wizardAccountSignedInReady = "Cloud sync active"
    override val settingsWizardTitle = "Setup Wizard"
    override val settingsWizardDesc = "Language, theme, HWID & account step by step"
    override val settingsSearchPlaceholder = "Search settings…"
    override val settingsSearchEmpty = "No settings match \"%s\""
    override val settingsGroupBypass = "Bypass & Presets"
    override val settingsTlsSummaryBasic = "Standard uTLS (%s)"
    override val settingsWarpOnSummary = "On • %s • %s"
    override val settingsWarpOffSummary = "Off • Cloudflare WireGuard"
    override val settingsGuideTitle = "Settings User Guide"
    override val settingsGuideDesc = "Plain-language guide to every option, preset, and FAQ"
    override val settingsGuideIntro = "Quick human-friendly reference: what each toggle does, when to enable it, and answers to common issues."
    override val settingsGuideSearchPlaceholder = "Search guide (MTU, ping, WARP, banks)…"
    override val settingsGuideSearchEmpty = "No guide entries match \"%s\""
    override val settingsGuideAllTab = "All chapters"
    override val settingsGuideFaqTab = "FAQ"
    override val settingsGuideOpenSectionBtn = "Open section"
    override val splitAddPackageInline = "Add by package ID: %s"
    override val interfaceTitle = "Interface Customization"
    override val interfaceDesc = "Side margin width and overall UI scale"
    override val interfaceSummaryFormat = "Margins %d dp • Scale %d%%"
    override val interfaceSideMarginTitle = "Side margin width"
    override val interfaceSideMarginDesc = "Horizontal gutter between cards, lists, and screen edges"
    override val interfaceScaleTitle = "Interface size"
    override val interfaceScaleDesc = "Scales cards, buttons, icons, and typography across the app"
    override val interfacePresetsTitle = "Quick presets"
    override val interfacePresetCompact = "Compact"
    override val interfacePresetStandard = "Standard"
    override val interfacePresetLarge = "Large"
    override val interfacePreviewTitle = "Layout preview"
    override val interfacePreviewNodeTitle = "Sample server card"
    override val interfacePreviewNodeSub = "Side margin %d dp • UI scale %d%%"
    override val interfaceResetDefault = "Reset to defaults"
}

fun stringsFor(language: AppLanguage): AppStrings =
    when (language) {
        AppLanguage.RU -> RussianStrings
        AppLanguage.EN -> EnglishStrings
    }

val LocalStrings = staticCompositionLocalOf<AppStrings> { RussianStrings }
