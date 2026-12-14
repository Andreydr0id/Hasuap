package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.net.VpnService
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.AppUpdateChecker
import com.example.core.AppUpdateState
import com.example.core.CompiledSingBoxResult
import com.example.core.ConfigBackupManager
import com.example.core.HiddifyNodeHealthTracker
import com.example.core.LatencyProber
import com.example.core.LiveLogBuffer
import com.example.core.ProxiesGrouping
import com.example.core.QrCodeUtils
import com.example.core.ServerMatchStatus
import com.example.core.ServerServiceMatchResult
import com.example.core.ServiceCheckResult
import com.example.core.ServiceCheckStatus
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceServerMatcher
import com.example.core.ServiceTarget
import com.example.core.SingBoxConfigCompiler
import com.example.core.SubscriptionFetcher
import com.example.core.UriParser
import com.example.core.WarpClient
import com.example.core.XrayConfigCompiler
import com.example.data.CloudVaultMirror
import com.example.data.CoreEnginePreference
import com.example.data.HasuapDataRepository
import com.example.data.HwidConfig
import com.example.data.LocalFirstSyncRepository
import com.example.data.LocalVaultRepository
import com.example.data.PreferencesRepository
import com.example.data.StealthKeepAliveConfig
import com.example.data.TunnelMode
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.model.AutoSelectStrategy
import com.example.model.ConnectionState
import com.example.model.CoreEngineStatus
import com.example.model.CustomQuickActionType
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.IncyPreset
import com.example.model.InstalledAppInfo
import com.example.model.Ipv6Mode
import com.example.model.LogEntry
import com.example.model.ProtocolType
import com.example.model.ProxySpeedResult
import com.example.model.QuickSetupTileId
import com.example.model.RoutingRule
import com.example.model.RuleMatchType
import com.example.model.SelectionMode
import com.example.model.Subscription
import com.example.model.TileOrderManager
import com.example.model.TrafficSnapshot
import com.example.model.TunnelSettings
import com.example.model.UiState
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import com.example.model.WarpEndpointResult
import com.example.model.WarpMode
import com.example.vpn.ConnectionDropEvaluator
import com.example.vpn.HasuapVpnService
import com.example.vpn.RootProbeStatus
import com.example.vpn.RootSystemHelper
import com.example.vpn.SingBoxCoreBridge
import com.example.vpn.TunnelHealthState
import com.example.vpn.XrayCoreBridge
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

data class ActivePingState(
    val pingMs: Int = LatencyProber.PING_UNTESTED,
    val speedKbps: Int = LatencyProber.SPEED_UNTESTED,
    val isTesting: Boolean = false,
    val viaTunnel: Boolean = false,
    val targetKey: String = ""
)

data class ServiceCheckUiState(
    val results: List<ServiceCheckResult> = ServiceReachabilityChecker.initialResults(),
    val isRunning: Boolean = false,
    val preferTunnel: Boolean = true,
    val lastRunViaTunnel: Boolean? = null
) {
    val completedCount: Int
        get() = results.count {
            it.status == ServiceCheckStatus.AVAILABLE ||
                it.status == ServiceCheckStatus.GEO_BLOCKED ||
                it.status == ServiceCheckStatus.BLOCKED
        }
    val availableCount: Int get() = results.count { it.status == ServiceCheckStatus.AVAILABLE }
    val geoBlockedCount: Int get() = results.count { it.status == ServiceCheckStatus.GEO_BLOCKED }
    val blockedCount: Int get() = results.count { it.status == ServiceCheckStatus.BLOCKED }
    val hasResults: Boolean get() = completedCount > 0
}

data class ServicePickerUiState(
    val isOpen: Boolean = false,
    val selectedTargetId: String = ServiceReachabilityChecker.targets.first().id,
    val customUrlInput: String = "",
    val customUrlError: Boolean = false,
    val activeTarget: ServiceTarget = ServiceReachabilityChecker.targets.first(),
    val scopeKey: String = SCOPE_ALL,
    val isScanning: Boolean = false,
    val hasScanned: Boolean = false,
    val results: List<ServerServiceMatchResult> = emptyList()
) {
    val totalCount: Int get() = results.size
    val completedCount: Int
        get() = results.count {
            it.status == ServerMatchStatus.AVAILABLE ||
                it.status == ServerMatchStatus.GEO_BLOCKED ||
                it.status == ServerMatchStatus.BLOCKED
        }
    val availableCount: Int get() = results.count { it.status == ServerMatchStatus.AVAILABLE }
    val geoBlockedCount: Int get() = results.count { it.status == ServerMatchStatus.GEO_BLOCKED }
    val blockedCount: Int get() = results.count { it.status == ServerMatchStatus.BLOCKED }
    val bestResult: ServerServiceMatchResult?
        get() = results
            .filter { it.status == ServerMatchStatus.AVAILABLE && it.latencyMs > 0 }
            .minByOrNull { it.latencyMs }
            ?: results.firstOrNull { it.status == ServerMatchStatus.AVAILABLE }

    companion object {
        const val SCOPE_ALL = "all"
        const val SCOPE_FAVORITES = "fav"
    }
}

class HasuapViewModel(
    private val appContext: Context,
    private val prefsRepo: PreferencesRepository,
    private val localVault: LocalVaultRepository,
    cloudMirror: CloudVaultMirror? = null,
    val isCloudMode: Boolean = cloudMirror != null
) : ViewModel() {

    private val syncRepository: LocalFirstSyncRepository? = cloudMirror?.let {
        LocalFirstSyncRepository(local = localVault, remote = it, scope = viewModelScope)
    }
    private val repository: HasuapDataRepository = syncRepository ?: localVault
    private val initialVaultSnapshot = localVault.currentSnapshot()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _isPingingAll = MutableStateFlow(false)
    val isPingingAll: StateFlow<Boolean> = _isPingingAll.asStateFlow()

    private val _pingingIds = MutableStateFlow<Set<String>>(emptySet())
    val pingingIds: StateFlow<Set<String>> = _pingingIds.asStateFlow()

    private val _activePingState = MutableStateFlow(ActivePingState())
    val activePingState: StateFlow<ActivePingState> = _activePingState.asStateFlow()
    private var activePingJob: Job? = null
    private val activePingGeneration = AtomicLong(0L)

    private val _serviceCheckState = MutableStateFlow(ServiceCheckUiState())
    val serviceCheckState: StateFlow<ServiceCheckUiState> = _serviceCheckState.asStateFlow()
    private var serviceCheckJob: Job? = null

    private data class CachedServiceMatch(
        val targetKey: String,
        val targetName: String,
        val availableIds: Set<String>,
        val bestProfileId: String?,
        val bestLatencyMs: Int,
        val timestampMs: Long
    )

    private val _servicePickerState = MutableStateFlow(ServicePickerUiState())
    val servicePickerState: StateFlow<ServicePickerUiState> = _servicePickerState.asStateFlow()
    private var servicePickerJob: Job? = null
    private var tunnelLaunchJob: Job? = null
    private var applyMatchedJob: Job? = null
    private var dropRecoveryJob: Job? = null
    private var lastHandledDropEventId: Long = 0L
    @Volatile
    private var cachedServiceMatch: CachedServiceMatch? = null
    private val serviceMatchCacheVersion = MutableStateFlow(0L)

    private val _lastPingRefreshAtMs = MutableStateFlow(System.currentTimeMillis())
    val lastPingRefreshAtMs: StateFlow<Long> = _lastPingRefreshAtMs.asStateFlow()

    private val _isRefreshingSubs = MutableStateFlow(false)
    val isRefreshingSubs: StateFlow<Boolean> = _isRefreshingSubs.asStateFlow()

    private val _isRegisteringWarp = MutableStateFlow(false)
    val isRegisteringWarp: StateFlow<Boolean> = _isRegisteringWarp.asStateFlow()

    private val _isScanningWarp = MutableStateFlow(false)
    val isScanningWarp: StateFlow<Boolean> = _isScanningWarp.asStateFlow()

    private val _warpScanResults = MutableStateFlow<List<WarpEndpointResult>>(emptyList())
    val warpScanResults: StateFlow<List<WarpEndpointResult>> = _warpScanResults.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    val hasLocalDataToMigrate: StateFlow<Boolean> =
        syncRepository?.hasPendingSync ?: MutableStateFlow(false).asStateFlow()

    private val _isMigratingLocal = MutableStateFlow(false)
    val isMigratingLocal: StateFlow<Boolean> = _isMigratingLocal.asStateFlow()

    private val _pendingVpnConnect = MutableStateFlow(false)

    private val _rootStatus = MutableStateFlow(RootProbeStatus())
    val rootStatus: StateFlow<RootProbeStatus> = _rootStatus.asStateFlow()

    private val _isRunningRootAction = MutableStateFlow(false)
    val isRunningRootAction: StateFlow<Boolean> = _isRunningRootAction.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = HasuapVpnService.connectionState
    val tunnelHealthState: StateFlow<TunnelHealthState> = HasuapVpnService.healthState
    val coreStatus: StateFlow<CoreEngineStatus> = HasuapVpnService.coreStatus
    val mixedProxyActive: StateFlow<Boolean> = HasuapVpnService.mixedProxyActive
    val activeTunnelMode: StateFlow<TunnelMode> = HasuapVpnService.activeTunnelMode
    val activeMixedPort: StateFlow<Int> = HasuapVpnService.activeMixedPort
    val traffic: StateFlow<TrafficSnapshot> = HasuapVpnService.traffic
    val logs: StateFlow<List<LogEntry>> = LiveLogBuffer.entries

    val localPrefs = prefsRepo.prefs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = com.example.data.LocalAppPrefs()
    )

    // Local-first StateFlows seeded synchronously from localVault so remote defaults never flash
    val profilesState: StateFlow<UiState<List<VpnProfile>>> = repository.observeProfiles()
        .map<List<VpnProfile>, UiState<List<VpnProfile>>> { UiState.Success(it) }
        .catch { err -> emit(unwrapFirestoreError(err, "Failed to load profiles")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(initialVaultSnapshot.profiles))

    val subscriptionsState: StateFlow<UiState<List<Subscription>>> = repository.observeSubscriptions()
        .map<List<Subscription>, UiState<List<Subscription>>> { UiState.Success(it) }
        .catch { err -> emit(unwrapFirestoreError(err, "Failed to load subscriptions")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(initialVaultSnapshot.subscriptions))

    val routingRulesState: StateFlow<UiState<List<RoutingRule>>> = repository.observeRoutingRules()
        .map<List<RoutingRule>, UiState<List<RoutingRule>>> { UiState.Success(it) }
        .catch { err -> emit(unwrapFirestoreError(err, "Failed to load routing rules")) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            UiState.Success(initialVaultSnapshot.routingRules.sortedBy { it.priority })
        )

    val settings: StateFlow<TunnelSettings> = repository.observeTunnelSettings()
        .catch { err ->
            val fs = findFirestoreException(err)
            if (fs == null && err is CancellationException) throw err
            emit(localVault.currentSnapshot().settings)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialVaultSnapshot.settings)

    val profiles: StateFlow<List<VpnProfile>> = profilesState
        .map { (it as? UiState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialVaultSnapshot.profiles)

    val subscriptions: StateFlow<List<Subscription>> = subscriptionsState
        .map { (it as? UiState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialVaultSnapshot.subscriptions)

    val routingRules: StateFlow<List<RoutingRule>> = routingRulesState
        .map { (it as? UiState.Success)?.data ?: emptyList() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            initialVaultSnapshot.routingRules.sortedBy { it.priority }
        )

    private fun activeCachedVerifiedIds(
        cfg: TunnelSettings,
        customTiles: List<CustomServiceTile>,
        profilesList: List<VpnProfile>,
        maxAgeMs: Long = 10 * 60_000L
    ): Set<String>? {
        val cache = cachedServiceMatch ?: return null
        val key = cfg.autoSelectConfig.targetCacheKey(customTiles) ?: return null
        if (cache.targetKey != key) return null
        if (System.currentTimeMillis() - cache.timestampMs > maxAgeMs) return null
        val valid = profilesList.asSequence()
            .map { it.id }
            .filter { it.isNotBlank() && it in cache.availableIds }
            .toSet()
        return valid.takeIf { it.isNotEmpty() }
    }

    private fun activePool(
        profilesList: List<VpnProfile> = profiles.value,
        subsList: List<Subscription> = subscriptions.value
    ): List<VpnProfile> = ProxiesGrouping.filterActivePoolProfiles(profilesList, subsList)

    private val coreLiveState = combine(
        connectionState,
        SingBoxCoreBridge.groupSnapshot,
        SingBoxCoreBridge.profileIdByTag,
        serviceMatchCacheVersion
    ) { conn, snap, mapping, _ ->
        Triple(conn, snap, mapping)
    }

    val activeProfile: StateFlow<VpnProfile?> = combine(
        profiles,
        subscriptions,
        settings,
        localPrefs,
        coreLiveState
    ) { list, subs, cfg, lp, coreLive ->
        val enabledList = ProxiesGrouping.filterActivePoolProfiles(list, subs)
        val (connState, coreSnap, tagMapping) = coreLive
        val isPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
        if (connState == ConnectionState.CONNECTED &&
            !isPureWarp &&
            cfg.selectionModeEnum != SelectionMode.MANUAL &&
            tagMapping.isNotEmpty()
        ) {
            val groupKey = if (cfg.selectionModeEnum == SelectionMode.FALLBACK) "fallback" else "auto"
            val coreTag = coreSnap.selectedByGroup[groupKey] ?: coreSnap.selectedByGroup["proxy"]
            val coreProfileId = coreTag?.let { tagMapping[it] }
            val coreMatch = coreProfileId?.let { cid -> enabledList.firstOrNull { it.id == cid } }
            if (coreMatch != null) return@combine coreMatch
        }
        val verified = if (cfg.selectionModeEnum != SelectionMode.MANUAL) {
            activeCachedVerifiedIds(cfg, lp.customServiceTiles, enabledList)
        } else {
            null
        }
        val pool = if (!verified.isNullOrEmpty()) {
            enabledList.filter { it.id in verified }.ifEmpty { enabledList }
        } else {
            enabledList
        }
        LatencyProber.selectBestNode(
            profiles = pool,
            settings = cfg,
            currentSelectedId = lp.selectedProfileId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val vmExceptionHandler = CoroutineExceptionHandler { _, err ->
        if (err is CancellationException) return@CoroutineExceptionHandler
        val msg = err.localizedMessage?.take(200) ?: err.javaClass.simpleName
        LiveLogBuffer.e("ViewModel", "Unhandled coroutine error: $msg")
        _events.tryEmit(msg)
    }

    private fun safeLaunch(
        context: CoroutineContext = EmptyCoroutineContext,
        block: suspend CoroutineScope.() -> Unit
    ): Job = viewModelScope.launch(vmExceptionHandler + context) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.take(200) ?: t.javaClass.simpleName
            LiveLogBuffer.e("ViewModel", "Action failed: $msg")
            emitMessage(msg)
        }
    }

    private fun prepareVpnIntentSafely(): Result<Intent?> = runCatching {
        VpnService.prepare(appContext)
    }

    private data class CompiledPrefsKey(
        val selectedProfileId: String?,
        val tunnelMode: TunnelMode,
        val listenAddress: String,
        val sanitizedPort: Int,
        val customServiceTiles: List<CustomServiceTile>
    )

    val compiledConfig: StateFlow<CompiledSingBoxResult> = combine(
        profiles,
        localPrefs.map { lp ->
            CompiledPrefsKey(
                selectedProfileId = lp.selectedProfileId,
                tunnelMode = lp.stealth.tunnelMode,
                listenAddress = lp.stealth.listenAddress,
                sanitizedPort = lp.stealth.sanitizedPort,
                customServiceTiles = lp.customServiceTiles
            )
        }.distinctUntilChanged(),
        settings,
        routingRules,
        serviceMatchCacheVersion
    ) { list, lpKey, cfg, rules, _ ->
        runCatching {
            val verifiedIds = if (cfg.selectionModeEnum != SelectionMode.MANUAL) {
                activeCachedVerifiedIds(cfg, lpKey.customServiceTiles, list)
            } else {
                null
            }
            SingBoxConfigCompiler.compile(
                profiles = list,
                selectedProfileId = lpKey.selectedProfileId,
                settings = cfg,
                rules = rules,
                selfPackageName = appContext.packageName,
                includeTunInbound = lpKey.tunnelMode == TunnelMode.TUN,
                includeMixedInbound = true,
                mixedListenAddress = lpKey.listenAddress,
                mixedPort = lpKey.sanitizedPort,
                verifiedServiceIds = verifiedIds
            )
        }.getOrElse { err ->
            LiveLogBuffer.e("Compiler", "Preview compile fallback: ${err.message}")
            CompiledSingBoxResult(
                json = "{}",
                outboundCount = 0,
                routeRuleCount = 0,
                lineCount = 1,
                warnings = listOf(err.localizedMessage ?: "Compile error")
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            SingBoxConfigCompiler.compile(emptyList(), null, TunnelSettings(), emptyList(), appContext.packageName)
        )

    init {
        val modeTag = if (isCloudMode) "cloud" else "local"
        val xrayReady = XrayCoreBridge.isAvailable(appContext)
        LiveLogBuffer.i(
            "Hasuap",
            "Session initialized (mode=$modeTag, engine=${coreStatus.value.name}, xray=${if (xrayReady) "ready" else "unavailable"})"
        )
        runCatching { LatencyProber.init(appContext) }
        safeLaunch {
            prefsRepo.ensureHwidInitialized()
        }
        safeLaunch {
            HasuapVpnService.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    emitMessage(err)
                    HasuapVpnService.consumeLastError()
                }
            }
        }
        safeLaunch {
            var prevState: ConnectionState? = null
            HasuapVpnService.connectionState.collect { state ->
                when (state) {
                    ConnectionState.CONNECTED -> {
                        if (prevState != ConnectionState.CONNECTED) {
                            // Refresh direct server latency quietly once connected
                            scheduleAutoActivePing()
                        }
                    }
                    ConnectionState.CONNECTING, ConnectionState.TESTING -> {
                        activePingGeneration.incrementAndGet()
                        activePingJob?.cancel()
                        val cur = _activePingState.value
                        if (cur.isTesting) {
                            _activePingState.value = cur.copy(isTesting = false)
                        }
                    }
                    ConnectionState.DISCONNECTED, ConnectionState.ERROR -> {
                        activePingGeneration.incrementAndGet()
                        activePingJob?.cancel()
                        val cur = _activePingState.value
                        if (cur.isTesting) {
                            _activePingState.value = cur.copy(isTesting = false)
                        }
                    }
                }
                prevState = state
            }
        }
        if (isCloudMode) {
            safeLaunch {
                repository.ensureUserDocument()
            }
        }
        safeLaunch {
            localPrefs.map { it.customServiceTiles }
                .distinctUntilChanged()
                .collect { customTiles ->
                    syncCustomServiceResults(customTiles)
                }
        }
        // Sync live libbox urltest / fallback group selection & delays back to UI without restarting VPN
        safeLaunch {
            var lastObservedSelectedId: String? = null
            var lastCorePingPersistAtMs = 0L
            SingBoxCoreBridge.groupSnapshot.collect { snap ->
                if (snap.updatedAtMs <= 0L) {
                    lastObservedSelectedId = null
                    return@collect
                }
                if (connectionState.value != ConnectionState.CONNECTED) return@collect
                val cfg = settings.value
                val isPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
                if (isPureWarp || cfg.selectionModeEnum == SelectionMode.MANUAL) return@collect

                val mapping = SingBoxCoreBridge.profileIdByTag.value
                if (mapping.isEmpty()) return@collect

                val groupKey = if (cfg.selectionModeEnum == SelectionMode.FALLBACK) "fallback" else "auto"
                val activeTag = snap.selectedByGroup[groupKey] ?: snap.selectedByGroup["proxy"]
                val resolvedId = activeTag?.let { mapping[it] }

                if (!resolvedId.isNullOrBlank() && resolvedId != lastObservedSelectedId) {
                    lastObservedSelectedId = resolvedId
                    if (localPrefs.value.selectedProfileId != resolvedId) {
                        prefsRepo.setSelectedProfileId(resolvedId)
                        val nodeName = profiles.value.firstOrNull { it.id == resolvedId }?.name ?: activeTag
                        LiveLogBuffer.i("HiddifyAuto", "Core $groupKey switched active node -> $nodeName")
                    }
                }

                val nowMs = System.currentTimeMillis()
                val mappedDelays = LinkedHashMap<String, Int>()
                snap.delaysByTag.forEach { (tag, delayMs) ->
                    val pid = mapping[tag]
                    if (!pid.isNullOrBlank() && delayMs > 0) {
                        mappedDelays[pid] = delayMs
                    }
                }
                if (mappedDelays.isNotEmpty()) {
                    HiddifyNodeHealthTracker.recordBatch(
                        results = mappedDelays,
                        viaProxyUrlTest = true,
                        nowMs = nowMs
                    )
                    val activeDelay = resolvedId?.let { mappedDelays[it] }
                    if (activeDelay != null && activeDelay > 0 && !_activePingState.value.isTesting) {
                        val prevSpeed = _activePingState.value.takeIf { it.targetKey == resolvedId }?.speedKbps
                            ?: activeProfile.value?.takeIf { it.id == resolvedId }?.lastSpeedKbps
                            ?: LatencyProber.SPEED_UNTESTED
                        _activePingState.value = ActivePingState(
                            pingMs = activeDelay,
                            speedKbps = prevSpeed,
                            isTesting = false,
                            viaTunnel = true,
                            targetKey = resolvedId
                        )
                    }
                    if (nowMs - lastCorePingPersistAtMs >= 15_000L) {
                        lastCorePingPersistAtMs = nowMs
                        withTimeoutOrNull(4_000L) {
                            repository.updateProfilePingsBatch(mappedDelays)
                        }
                    }
                }
            }
        }
        // Coordinate recovery when background service watchdog detects a tunnel drop
        safeLaunch {
            HasuapVpnService.dropEvent.collect { event ->
                if (event.id > 0L && event.id != lastHandledDropEventId) {
                    lastHandledDropEventId = event.id
                    if (connectionState.value == ConnectionState.CONNECTED) {
                        handleTunnelDropEvent(event.reason)
                    }
                }
            }
        }
        // Automatic periodic ping refresh at configured interval (default every 5 minutes)
        safeLaunch {
            combine(
                localPrefs.map { it.pingAutoRefreshEnabled to it.sanitizedPingAutoRefreshMinutes }.distinctUntilChanged(),
                profiles.map { it.isNotEmpty() }.distinctUntilChanged()
            ) { (enabled, minutes), hasProfiles ->
                Triple(enabled, minutes, hasProfiles)
            }.collectLatest { (enabled, minutes, hasProfiles) ->
                if (!enabled || !hasProfiles) return@collectLatest
                while (isActive) {
                    val waitMs = ConnectionDropEvaluator.computeNextPingDelayMs(
                        intervalMinutes = minutes,
                        lastCompletedAtMs = _lastPingRefreshAtMs.value,
                        nowMs = System.currentTimeMillis()
                    )
                    delay(waitMs)
                    val conn = connectionState.value
                    if (!_isPingingAll.value &&
                        conn != ConnectionState.CONNECTING &&
                        conn != ConnectionState.TESTING &&
                        profiles.value.isNotEmpty()
                    ) {
                        runPingAll(silent = true)
                    } else {
                        _lastPingRefreshAtMs.value = System.currentTimeMillis() -
                            ((minutes * 60_000L) - 15_000L).coerceAtLeast(0L)
                    }
                }
            }
        }
        // Quietly check GitHub latest release tag on startup (non-blocking, ignores offline errors)
        checkForUpdates(manual = false)
    }

    private fun handleTunnelDropEvent(reason: String) {
        val stealth = localPrefs.value.stealth
        if (!stealth.autoDetectDrop) return
        if (!stealth.autoReconnectOnDrop) {
            emitMessage(currentStrings().msgDropDetected)
            return
        }
        if (dropRecoveryJob?.isActive == true) return
        dropRecoveryJob = safeLaunch {
            LiveLogBuffer.i("Watchdog", "Coordinating recovery after drop: $reason")
            emitMessage(currentStrings().msgDropReconnecting)
            val cfg = settings.value
            var nodeList = activePool()
            val customTiles = localPrefs.value.customServiceTiles
            val failedId = localPrefs.value.selectedProfileId
            if (!failedId.isNullOrBlank()) {
                HiddifyNodeHealthTracker.recordFailure(failedId, isDrop = true)
            }
            val isPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
            val targetService = if (cfg.selectionModeEnum != SelectionMode.MANUAL && !isPureWarp) {
                cfg.autoSelectConfig.resolveTargetService(customTiles)
            } else {
                null
            }
            val verifiedIds = if (targetService != null) {
                activeCachedVerifiedIds(cfg, customTiles, nodeList)
            } else {
                null
            }
            val needsFreshServiceProbe = targetService != null && verifiedIds == null && nodeList.isNotEmpty()
            var targetId = failedId
            if (!needsFreshServiceProbe &&
                cfg.selectionModeEnum != SelectionMode.MANUAL &&
                nodeList.size > 1 &&
                !isPureWarp
            ) {
                val eligiblePool = if (!verifiedIds.isNullOrEmpty()) {
                    nodeList.filter { it.id in verifiedIds }.ifEmpty { nodeList }
                } else {
                    nodeList
                }
                if (shouldUseSpeedProbe(cfg)) {
                    val speedMeasured = withTimeoutOrNull(30_000L) {
                        LatencyProber.measureAllSpeeds(appContext, eligiblePool, cfg)
                    }
                    if (!speedMeasured.isNullOrEmpty()) {
                        withTimeoutOrNull(4_000L) {
                            repository.updateProfileSpeedsBatch(speedMeasured)
                        }
                        nodeList = applySpeedResultsToProfiles(nodeList, speedMeasured)
                    }
                } else {
                    val measured = withTimeoutOrNull(18_000L) {
                        LatencyProber.measureAllHiddify(appContext, eligiblePool, cfg)
                    }
                    if (!measured.isNullOrEmpty()) {
                        withTimeoutOrNull(4_000L) {
                            repository.updateProfilePingsBatch(measured)
                        }
                        nodeList = nodeList.map { p -> p.copy(lastPingMs = measured[p.id] ?: p.lastPingMs) }
                    }
                }
                val updatedPool = if (!verifiedIds.isNullOrEmpty()) {
                    nodeList.filter { it.id in verifiedIds }.ifEmpty { nodeList }
                } else {
                    nodeList
                }
                val alternatives = if (!failedId.isNullOrBlank()) {
                    updatedPool.filterNot { it.id == failedId }
                } else {
                    emptyList()
                }
                val bestAlt = LatencyProber.selectBestNode(
                    profiles = alternatives,
                    settings = cfg,
                    currentSelectedId = null
                )?.takeIf { it.lastPingMs > 0 }
                val chosen = bestAlt ?: LatencyProber.selectBestNode(
                    profiles = updatedPool,
                    settings = cfg,
                    currentSelectedId = failedId
                )
                if (chosen != null) {
                    targetId = chosen.id
                    prefsRepo.setSelectedProfileId(chosen.id)
                    if (targetService != null) {
                        cachedServiceMatch = cachedServiceMatch?.copy(bestProfileId = chosen.id)
                    }
                }
            }
            if (connectionState.value == ConnectionState.CONNECTED) {
                launchTunnelAfterPermission(
                    overrideSettings = cfg,
                    overrideSelectedId = if (cfg.selectionModeEnum == SelectionMode.MANUAL) targetId else null,
                    skipAutoProbe = !needsFreshServiceProbe,
                    forceServiceProbe = needsFreshServiceProbe
                )
            }
        }
    }

    private fun syncCustomServiceResults(customTiles: List<CustomServiceTile>) {
        val desiredTargets = ServiceReachabilityChecker.targets +
            customTiles.mapNotNull { it.toServiceTarget() }
        _serviceCheckState.update { state ->
            val prevById = state.results.associateBy { it.target.id }
            val nextResults = desiredTargets.map { target ->
                val prev = prevById[target.id]
                if (prev != null &&
                    prev.target.url == target.url &&
                    prev.target.rule == target.rule
                ) {
                    prev.copy(target = target)
                } else {
                    ServiceCheckResult(target = target)
                }
            }
            state.copy(results = nextResults)
        }
    }

    private fun currentStrings() = stringsFor(localPrefs.value.language)

    private fun emitMessage(msg: String) {
        _events.tryEmit(msg)
    }

    private fun findFirestoreException(err: Throwable): FirebaseFirestoreException? =
        generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun unwrapFirestoreError(err: Throwable, fallback: String): UiState.Error {
        val fs = findFirestoreException(err)
        if (fs == null && err is CancellationException) throw err
        return UiState.Error((fs ?: err).localizedMessage ?: fallback)
    }

    // --- VPN Connection & Hiddify Auto-Select ---

    private fun prepareAndLaunchTunnel(
        stealth: StealthKeepAliveConfig,
        onRequestVpnPermission: ((Intent) -> Unit)?,
        overrideSettings: TunnelSettings? = null,
        overrideSelectedId: String? = null,
        skipAutoProbe: Boolean = false,
        forceServiceProbe: Boolean = false,
        onPermissionUnavailable: (() -> Unit)? = null
    ) {
        if (stealth.tunnelMode == TunnelMode.PROXY) {
            launchTunnelAfterPermission(
                overrideSettings = overrideSettings,
                overrideSelectedId = overrideSelectedId,
                overrideStealth = stealth,
                skipAutoProbe = skipAutoProbe,
                forceServiceProbe = forceServiceProbe
            )
            return
        }
        prepareVpnIntentSafely()
            .onSuccess { prepareIntent ->
                if (prepareIntent != null) {
                    if (onRequestVpnPermission != null) {
                        _pendingVpnConnect.value = true
                        onRequestVpnPermission(prepareIntent)
                    } else {
                        onPermissionUnavailable?.invoke()
                    }
                } else {
                    launchTunnelAfterPermission(
                        overrideSettings = overrideSettings,
                        overrideSelectedId = overrideSelectedId,
                        overrideStealth = stealth,
                        skipAutoProbe = skipAutoProbe,
                        forceServiceProbe = forceServiceProbe
                    )
                }
            }
            .onFailure { err ->
                LiveLogBuffer.e("VpnService", "VpnService.prepare failed: ${err.message}")
                if (onPermissionUnavailable != null) {
                    onPermissionUnavailable.invoke()
                } else {
                    emitMessage(err.localizedMessage ?: currentStrings().msgVpnPermissionDenied)
                }
            }
    }

    fun requestToggleConnection(onRequestVpnPermission: (Intent) -> Unit) {
        val state = connectionState.value
        if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING || state == ConnectionState.TESTING) {
            HasuapVpnService.stop(appContext)
            return
        }
        val cfg = settings.value
        val hasWarpDirect = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
        val pool = activePool()
        if (pool.isEmpty() && !hasWarpDirect) {
            val msg = if (profiles.value.isNotEmpty()) {
                currentStrings().msgAllSubsPaused
            } else {
                currentStrings().msgNeedServerOrWarp
            }
            emitMessage(msg)
            return
        }
        prepareAndLaunchTunnel(
            stealth = localPrefs.value.stealth,
            onRequestVpnPermission = onRequestVpnPermission
        )
    }

    fun onVpnPermissionResult(granted: Boolean) {
        if (!_pendingVpnConnect.value) return
        _pendingVpnConnect.value = false
        if (granted) {
            launchTunnelAfterPermission()
        } else {
            LiveLogBuffer.w("VpnService", "User denied Android VpnService permission")
            emitMessage(currentStrings().msgVpnPermissionDenied)
        }
    }

    private fun launchTunnelAfterPermission(
        overrideSettings: TunnelSettings? = null,
        overrideSelectedId: String? = null,
        overrideCoreEngine: CoreEnginePreference? = null,
        overrideStealth: StealthKeepAliveConfig? = null,
        skipAutoProbe: Boolean = false,
        forceServiceProbe: Boolean = false
    ) {
        val previousLaunch = tunnelLaunchJob
        previousLaunch?.cancel()
        tunnelLaunchJob = safeLaunch {
            runCatching { previousLaunch?.join() }
            // Ensure any active service probe (libbox/xray subprocesses) is fully torn down
            // before launching or reloading the VPN core.
            stopAndAwaitServicePicker()
            var startedService = false
            try {
                var cfg = overrideSettings ?: settings.value
                var nodeList = activePool()
                val customServiceTiles = localPrefs.value.customServiceTiles
                val hasWarpDirect = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT

                // If WARP is enabled without credentials, auto-register a real X25519 account before starting sing-box
                if (cfg.warpConfig.enabled && !cfg.warpConfig.hasCredentials) {
                    HasuapVpnService.setTestingState()
                    _isRegisteringWarp.value = true
                    val registered = try {
                        registerWarpViaProxy(
                            warpConfig = cfg.warpConfig,
                            cfg = cfg,
                            nodeList = nodeList,
                            preferredId = overrideSelectedId ?: localPrefs.value.selectedProfileId
                        )
                    } finally {
                        _isRegisteringWarp.value = false
                    }
                    var abortLaunch = false
                    registered.onSuccess { updatedWarp ->
                        cfg = cfg.copy(warpConfig = updatedWarp)
                        repository.saveTunnelSettings(cfg)
                        emitMessage(currentStrings().msgWarpRegistered)
                    }.onFailure { err ->
                        LiveLogBuffer.e("WARP", "Auto-register on connect failed: ${err.message}")
                        if (hasWarpDirect) {
                            HasuapVpnService.resetToDisconnected()
                            emitMessage("WARP: ${err.localizedMessage ?: "registration failed"}")
                            abortLaunch = true
                        } else {
                            emitMessage("WARP disabled: ${err.localizedMessage ?: "no key"}")
                        }
                    }
                    if (abortLaunch) return@safeLaunch
                }

                // Service-targeted auto-selection: probe chosen service & restrict pool to AVAILABLE servers
                val targetService = if (!hasWarpDirect &&
                    cfg.selectionModeEnum != SelectionMode.MANUAL &&
                    overrideSelectedId == null
                ) {
                    cfg.autoSelectConfig.resolveTargetService(customServiceTiles)
                } else {
                    null
                }
                var verifiedServiceIds: Set<String>? = null
                var serviceWinnerId: String? = null

                if (targetService != null && nodeList.isNotEmpty()) {
                    verifiedServiceIds = if (forceServiceProbe) {
                        null
                    } else {
                        activeCachedVerifiedIds(cfg, customServiceTiles, nodeList)
                    }
                    if (verifiedServiceIds != null) {
                        val cache = cachedServiceMatch
                        if (cache != null && cache.bestProfileId in verifiedServiceIds) {
                            serviceWinnerId = cache.bestProfileId
                        }
                    } else if (!skipAutoProbe || forceServiceProbe) {
                        HasuapVpnService.setTestingState()
                        emitMessage(String.format(currentStrings().msgServiceAutoPicking, targetService.name))
                        val matchResults = ServiceServerMatcher.findWorkingServersForService(
                            context = appContext,
                            target = targetService,
                            profiles = nodeList,
                            settings = cfg,
                            activeProfileId = localPrefs.value.selectedProfileId,
                            stopAfterFirstWorkingBatch = true
                        )
                        val availableResults = matchResults.filter { it.status == ServerMatchStatus.AVAILABLE }
                        val winner = ServiceServerMatcher.selectBestWorkingResult(availableResults, cfg.autoSelectConfig)
                        if (availableResults.isNotEmpty()) {
                            val ids = availableResults.mapNotNull { it.profile.id.takeIf(String::isNotBlank) }.toSet()
                            verifiedServiceIds = ids.takeIf { it.isNotEmpty() }
                            serviceWinnerId = winner?.profile?.id
                            cachedServiceMatch = CachedServiceMatch(
                                targetKey = "${targetService.id}:${targetService.url}",
                                targetName = targetService.name,
                                availableIds = ids,
                                bestProfileId = serviceWinnerId,
                                bestLatencyMs = winner?.latencyMs ?: -1,
                                timestampMs = System.currentTimeMillis()
                            )
                            serviceMatchCacheVersion.value = System.currentTimeMillis()
                            if (winner != null) {
                                LiveLogBuffer.i(
                                    "ServiceMatch",
                                    "Auto-selected '${winner.profile.name}' (${winner.latencyMs} ms) for '${targetService.name}' (${ids.size} verified)"
                                )
                                emitMessage(
                                    String.format(
                                        currentStrings().msgServiceAutoPicked,
                                        targetService.name,
                                        winner.profile.name,
                                        winner.latencyMs.coerceAtLeast(1)
                                    )
                                )
                            }
                        } else {
                            LiveLogBuffer.w("ServiceMatch", "No AVAILABLE nodes found for '${targetService.name}'; falling back to latency selection")
                            emitMessage(String.format(currentStrings().servicePickerDoneNone, targetService.name))
                        }
                    }
                } else if (!skipAutoProbe &&
                    !hasWarpDirect &&
                    HiddifyNodeHealthTracker.needsFreshProbe(nodeList, cfg)
                ) {
                    // Hiddify-style auto-probe when in UrlTest / Fallback and pings or speeds are missing/stale
                    HasuapVpnService.setTestingState()
                    if (shouldUseSpeedProbe(cfg)) {
                        val measuredSpeeds = LatencyProber.measureAllSpeeds(appContext, nodeList, cfg)
                        if (measuredSpeeds.isNotEmpty()) {
                            repository.updateProfileSpeedsBatch(measuredSpeeds)
                            nodeList = applySpeedResultsToProfiles(nodeList, measuredSpeeds)
                        }
                    } else {
                        val measured = LatencyProber.measureAllHiddify(appContext, nodeList, cfg)
                        if (measured.isNotEmpty()) {
                            repository.updateProfilePingsBatch(measured)
                            nodeList = nodeList.map { p -> p.copy(lastPingMs = measured[p.id] ?: p.lastPingMs) }
                        }
                    }
                }

                val selectedId = overrideSelectedId ?: localPrefs.value.selectedProfileId
                val selectionPool = if (!verifiedServiceIds.isNullOrEmpty()) {
                    nodeList.filter { it.id in verifiedServiceIds }.ifEmpty { nodeList }
                } else {
                    nodeList
                }
                val chosen = serviceWinnerId?.let { winId ->
                    selectionPool.firstOrNull { it.id == winId }
                } ?: LatencyProber.selectBestNode(
                    profiles = selectionPool,
                    settings = cfg,
                    currentSelectedId = selectedId
                )
                if (chosen != null && overrideSelectedId == null) {
                    prefsRepo.setSelectedProfileId(chosen.id)
                }
                val label = when {
                    hasWarpDirect -> "Cloudflare WARP (${cfg.warpConfig.endpoint})"
                    chosen != null -> {
                        val modePrefix = when (cfg.selectionModeEnum) {
                            SelectionMode.URLTEST -> "${currentStrings().modeAutoShort} • "
                            SelectionMode.FALLBACK -> "${currentStrings().modeFallback} • "
                            SelectionMode.MANUAL -> ""
                        }
                        val svcSuffix = if (targetService != null && !verifiedServiceIds.isNullOrEmpty()) {
                            " [${targetService.name}]"
                        } else {
                            ""
                        }
                        "$modePrefix${chosen.name}$svcSuffix"
                    }
                    else -> "Hasuap"
                }

                val effectiveSelectedId = chosen?.id ?: selectedId
                val enginePref = overrideCoreEngine ?: localPrefs.value.coreEngine
                val xrayAvailable = XrayCoreBridge.isAvailable(appContext)
                val xrayBridge = if (xrayAvailable) {
                    XrayConfigCompiler.compileBridge(
                        profiles = nodeList,
                        selectedProfileId = effectiveSelectedId,
                        settings = cfg,
                        preference = enginePref
                    )
                } else {
                    if (enginePref == CoreEnginePreference.XRAY) {
                        LiveLogBuffer.w("XrayCore", "Xray-core binary unavailable on this ABI; falling back to sing-box")
                    }
                    null
                }
                val xrayPorts = xrayBridge?.portByProfileId ?: emptyMap()
                if (xrayBridge != null) {
                    LiveLogBuffer.i(
                        "XrayCore",
                        "Routing ${xrayBridge.nodeCount} server(s) via native Xray-core (mode=${enginePref.key})"
                    )
                }

                val stealth = overrideStealth ?: localPrefs.value.stealth
                val includeTun = stealth.tunnelMode == TunnelMode.TUN
                val cachedRuleSets = SingBoxConfigCompiler.findCachedRuleSets(appContext)
                val compiled = SingBoxConfigCompiler.compile(
                    profiles = nodeList,
                    selectedProfileId = effectiveSelectedId,
                    settings = cfg,
                    rules = routingRules.value,
                    selfPackageName = appContext.packageName,
                    includeRemoteRuleSets = false,
                    localRuleSetPaths = cachedRuleSets,
                    includeTunInbound = includeTun,
                    includeMixedInbound = true,
                    mixedListenAddress = stealth.listenAddress,
                    mixedPort = stealth.sanitizedPort,
                    xraySocksPortsByProfileId = xrayPorts,
                    verifiedServiceIds = verifiedServiceIds
                )
                val fallbackCompiled = SingBoxConfigCompiler.compile(
                    profiles = nodeList,
                    selectedProfileId = effectiveSelectedId,
                    settings = cfg,
                    rules = routingRules.value,
                    selfPackageName = appContext.packageName,
                    includeRemoteRuleSets = false,
                    localRuleSetPaths = emptyMap(),
                    includeTunInbound = includeTun,
                    includeMixedInbound = !includeTun,
                    mixedListenAddress = "127.0.0.1",
                    mixedPort = stealth.sanitizedPort,
                    overrideTunStack = if (includeTun) "gvisor" else null,
                    xraySocksPortsByProfileId = xrayPorts,
                    enableCacheFile = false,
                    verifiedServiceIds = verifiedServiceIds
                )
                compiled.warnings.forEach { LiveLogBuffer.w("Compiler", it) }

                val enableIpv6 = cfg.ipv6ModeEnum != Ipv6Mode.DISABLE && cfg.ipv6ModeEnum != Ipv6Mode.IPV4_ONLY
                HasuapVpnService.start(
                    context = appContext,
                    nodeName = label,
                    configJson = compiled.json,
                    fallbackConfigJson = fallbackCompiled.json,
                    mtu = cfg.mtu,
                    splitMode = cfg.splitModeEnum,
                    splitPackages = cfg.splitTunnelPackages,
                    enableIpv6 = enableIpv6,
                    ruleSetDownloads = SingBoxConfigCompiler.requiredRuleSetDownloads(cfg),
                    xrayConfigJson = xrayBridge?.configJson.orEmpty(),
                    xrayReadyPort = xrayBridge?.ports?.firstOrNull() ?: 0,
                    xrayNodeCount = xrayBridge?.nodeCount ?: 0,
                    stealth = stealth,
                    probeEndpoint = cfg.urlTestEndpoint,
                    profileIdByTag = compiled.profileIdByTag
                )
                startedService = true
            } catch (ce: CancellationException) {
                if (!startedService && connectionState.value == ConnectionState.TESTING) {
                    HasuapVpnService.resetToDisconnected()
                }
                throw ce
            } catch (t: Throwable) {
                if (!startedService && connectionState.value == ConnectionState.TESTING) {
                    HasuapVpnService.resetToDisconnected()
                }
                throw t
            }
        }
    }

    // --- Selection & Latency Probing ---

    fun selectProfile(profile: VpnProfile) {
        safeLaunch {
            val subId = profile.subscriptionId
            if (!subId.isNullOrBlank()) {
                val parentSub = subscriptions.value.firstOrNull { it.id == subId }
                if (parentSub != null && !parentSub.enabled) {
                    repository.setSubscriptionEnabled(subId, true)
                    LiveLogBuffer.i("Sub", "Auto-resumed subscription '${parentSub.name}' on node select")
                }
            }
            prefsRepo.setSelectedProfileId(profile.id)
            val cfg = localVault.currentSnapshot().settings
            val wasPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
            val updated = if (cfg.selectionModeEnum != SelectionMode.MANUAL || wasPureWarp) {
                cfg.copy(
                    selectionMode = SelectionMode.MANUAL.key,
                    warpConfig = if (wasPureWarp) {
                        cfg.warpConfig.copy(enabled = false, mode = WarpMode.PROXY_TO_WARP.key)
                    } else {
                        cfg.warpConfig
                    }
                ).also { next ->
                    repository.saveTunnelSettings(next)
                        .onFailure { emitMessage(it.localizedMessage ?: "Settings save error") }
                }
            } else {
                cfg
            }
            LiveLogBuffer.i("Proxy", "Selected node: ${profile.name} (${profile.protocol}/${profile.security})")
            val curState = connectionState.value
            if (curState == ConnectionState.CONNECTED || curState == ConnectionState.CONNECTING) {
                launchTunnelAfterPermission(
                    overrideSettings = updated,
                    overrideSelectedId = profile.id,
                    skipAutoProbe = true
                )
            }
        }
    }

    fun setSelectionMode(mode: SelectionMode) {
        safeLaunch {
            val current = localVault.currentSnapshot().settings
            val wasPureWarp = current.warpConfig.enabled && current.warpConfig.modeEnum == WarpMode.DIRECT
            val updated = current.copy(
                selectionMode = mode.key,
                warpConfig = if (wasPureWarp) {
                    current.warpConfig.copy(enabled = false, mode = WarpMode.PROXY_TO_WARP.key)
                } else {
                    current.warpConfig
                }
            )
            repository.saveTunnelSettings(updated)
                .onFailure { emitMessage(it.localizedMessage ?: "Settings save error") }
            LiveLogBuffer.i("Proxy", "Selection mode -> ${mode.key}")
            val curState = connectionState.value
            if ((curState == ConnectionState.CONNECTED || curState == ConnectionState.CONNECTING) &&
                localVault.currentSnapshot().profiles.isNotEmpty()
            ) {
                launchTunnelAfterPermission(
                    overrideSettings = updated,
                    skipAutoProbe = true
                )
            }
        }
    }

    fun selectPureWarp() {
        safeLaunch {
            val current = localVault.currentSnapshot().settings
            val updated = current.copy(
                activePreset = IncyPreset.CUSTOM.key,
                warpConfig = current.warpConfig.copy(
                    enabled = true,
                    mode = WarpMode.DIRECT.key
                )
            )
            repository.saveTunnelSettings(updated)
                .onFailure { emitMessage(it.localizedMessage ?: "Settings save error") }
            LiveLogBuffer.i("Proxy", "Selection mode -> pure Cloudflare WARP (direct)")
            if (connectionState.value == ConnectionState.CONNECTED) {
                launchTunnelAfterPermission(
                    overrideSettings = updated,
                    skipAutoProbe = true
                )
            }
        }
    }

    private fun scheduleAutoActivePing() {
        activePingJob?.cancel()
        activePingJob = safeLaunch {
            delay(850L)
            if (connectionState.value == ConnectionState.CONNECTED) {
                runActivePing(userInitiated = false)
            }
        }
    }

    fun pingActiveServer() {
        activePingJob?.cancel()
        activePingJob = safeLaunch {
            runActivePing(userInitiated = true)
        }
    }

    private suspend fun runActivePing(userInitiated: Boolean) {
        val cfg = settings.value
        val isPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
        val targetProfile = activeProfile.value
        if (!isPureWarp && targetProfile == null) return

        val gen = activePingGeneration.incrementAndGet()
        val targetKey = if (isPureWarp) "warp:${cfg.warpConfig.endpoint}" else targetProfile?.id.orEmpty()
        val targetLabel = if (isPureWarp) "WARP (${cfg.warpConfig.endpoint})" else targetProfile?.name.orEmpty()

        val existingState = _activePingState.value.takeIf { it.targetKey == targetKey }
        _activePingState.value = ActivePingState(
            pingMs = existingState?.pingMs ?: LatencyProber.PING_UNTESTED,
            speedKbps = existingState?.speedKbps
                ?: targetProfile?.lastSpeedKbps
                ?: LatencyProber.SPEED_UNTESTED,
            isTesting = true,
            viaTunnel = false,
            targetKey = targetKey
        )
        if (!isPureWarp && targetProfile != null && targetProfile.id.isNotBlank()) {
            _pingingIds.value = _pingingIds.value + targetProfile.id
        }

        try {
            if (!isPureWarp &&
                connectionState.value == ConnectionState.CONNECTED &&
                cfg.selectionModeEnum != SelectionMode.MANUAL
            ) {
                val groupTag = if (cfg.selectionModeEnum == SelectionMode.FALLBACK) "fallback" else "auto"
                SingBoxCoreBridge.triggerCoreUrlTest(groupTag)
            }
            val useProxyUrlTest = !isPureWarp && cfg.autoSelectConfig.realProxyUrlTest
            val useSpeedProbe = !isPureWarp && shouldUseSpeedProbe(cfg)
            val measuredPair: ProxySpeedResult = if (useSpeedProbe && targetProfile != null) {
                withTimeoutOrNull(14_000L) {
                    LatencyProber.measureSingleSpeed(appContext, targetProfile, cfg)
                } ?: ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
            } else {
                val ms = withTimeoutOrNull(9_000L) {
                    if (isPureWarp) {
                        val host = LatencyProber.extractHostFromEndpoint(cfg.warpConfig.endpoint)
                        if (host.isNotBlank()) {
                            LatencyProber.measureTcpEndpoint(host, 443, 2500)
                        } else {
                            LatencyProber.PING_TIMEOUT
                        }
                    } else if (targetProfile != null) {
                        LatencyProber.measureSingleHiddify(appContext, targetProfile, cfg)
                    } else {
                        LatencyProber.PING_TIMEOUT
                    }
                } ?: LatencyProber.PING_TIMEOUT
                ProxySpeedResult(
                    pingMs = ms,
                    speedKbps = targetProfile?.lastSpeedKbps ?: LatencyProber.SPEED_UNTESTED
                )
            }
            val ms = measuredPair.pingMs

            if (gen == activePingGeneration.get()) {
                _activePingState.value = ActivePingState(
                    pingMs = ms,
                    speedKbps = measuredPair.speedKbps,
                    isTesting = false,
                    viaTunnel = useProxyUrlTest,
                    targetKey = targetKey
                )
            }
            if (!isPureWarp && targetProfile != null && targetProfile.id.isNotBlank()) {
                if (useSpeedProbe) {
                    HiddifyNodeHealthTracker.recordSpeed(targetProfile.id, ms, measuredPair.speedKbps)
                    _pingingIds.value = _pingingIds.value - targetProfile.id
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfileSpeed(targetProfile.id, ms, measuredPair.speedKbps)
                    }
                } else {
                    if (ms > 0) {
                        HiddifyNodeHealthTracker.recordSuccess(targetProfile.id, viaProxyUrlTest = useProxyUrlTest)
                    } else {
                        HiddifyNodeHealthTracker.recordFailure(targetProfile.id)
                    }
                    _pingingIds.value = _pingingIds.value - targetProfile.id
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfilePing(targetProfile.id, ms)
                    }
                }
            }

            val resultLabel = buildString {
                append(if (ms > 0) "${ms}ms" else "timeout")
                if (useSpeedProbe && measuredPair.speedKbps > 0) {
                    append(" • ${String.format(java.util.Locale.US, "%.1f", measuredPair.speedKbps / 1000.0)} Mbps")
                }
            }
            val probeType = when {
                useSpeedProbe -> "Internet SpeedTest"
                useProxyUrlTest -> "Hiddify HTTP URLTest"
                else -> "direct TCP/TLS"
            }
            LiveLogBuffer.i("UrlTest", "Active [$targetLabel]: $resultLabel ($probeType)")
            if (userInitiated && ms <= 0 && gen == activePingGeneration.get()) {
                emitMessage(currentStrings().msgActivePingTimeout)
            }
        } catch (ce: CancellationException) {
            if (gen == activePingGeneration.get()) {
                _activePingState.value = _activePingState.value.copy(isTesting = false)
            }
            throw ce
        } finally {
            if (!isPureWarp && targetProfile != null && targetProfile.id.isNotBlank()) {
                if (gen == activePingGeneration.get()) {
                    _pingingIds.value = _pingingIds.value - targetProfile.id
                }
            }
            if (gen == activePingGeneration.get() && _activePingState.value.isTesting) {
                _activePingState.value = _activePingState.value.copy(isTesting = false)
            }
        }
    }

    fun pingSingle(profile: VpnProfile) {
        if (profile.id.isBlank()) return
        safeLaunch {
            _pingingIds.value = _pingingIds.value + profile.id
            val cfg = settings.value
            val useProxyUrlTest = cfg.autoSelectConfig.realProxyUrlTest
            val useSpeedProbe = shouldUseSpeedProbe(cfg)
            try {
                if (useSpeedProbe) {
                    val res = withTimeoutOrNull(14_000L) {
                        LatencyProber.measureSingleSpeed(appContext, profile, cfg)
                    } ?: ProxySpeedResult(LatencyProber.PING_TIMEOUT, LatencyProber.SPEED_TIMEOUT)
                    HiddifyNodeHealthTracker.recordSpeed(profile.id, res.pingMs, res.speedKbps)
                    _pingingIds.value = _pingingIds.value - profile.id
                    if (activeProfile.value?.id == profile.id) {
                        _activePingState.value = ActivePingState(
                            pingMs = res.pingMs,
                            speedKbps = res.speedKbps,
                            isTesting = false,
                            viaTunnel = true,
                            targetKey = profile.id
                        )
                    }
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfileSpeed(profile.id, res.pingMs, res.speedKbps)
                    }
                    val speedStr = if (res.speedKbps > 0) {
                        " • ${String.format(java.util.Locale.US, "%.1f", res.speedKbps / 1000.0)} Mbps"
                    } else ""
                    LiveLogBuffer.d(
                        "SpeedTest",
                        "${profile.name}: ${if (res.pingMs > 0) "${res.pingMs}ms" else "timeout"}$speedStr"
                    )
                } else {
                    val ms = withTimeoutOrNull(9_000L) {
                        LatencyProber.measureSingleHiddify(appContext, profile, cfg)
                    } ?: LatencyProber.PING_TIMEOUT
                    if (ms > 0) {
                        HiddifyNodeHealthTracker.recordSuccess(profile.id, viaProxyUrlTest = useProxyUrlTest)
                    } else {
                        HiddifyNodeHealthTracker.recordFailure(profile.id)
                    }
                    _pingingIds.value = _pingingIds.value - profile.id
                    if (activeProfile.value?.id == profile.id) {
                        _activePingState.value = ActivePingState(
                            pingMs = ms,
                            speedKbps = profile.lastSpeedKbps,
                            isTesting = false,
                            viaTunnel = useProxyUrlTest,
                            targetKey = profile.id
                        )
                    }
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfilePing(profile.id, ms)
                    }
                    val probeType = if (useProxyUrlTest) "URLTest" else "direct"
                    LiveLogBuffer.d("UrlTest", "${profile.name}: ${if (ms > 0) "${ms}ms" else "timeout"} ($probeType)")
                }
            } finally {
                _pingingIds.value = _pingingIds.value - profile.id
            }
        }
    }

    fun pingAllProfiles() {
        val pool = activePool()
        if (pool.isEmpty() || _isPingingAll.value) return
        safeLaunch {
            runPingAll(silent = false)
        }
    }

    private suspend fun runPingAll(silent: Boolean) {
        val list = activePool()
        if (list.isEmpty() || _isPingingAll.value) return
        _isPingingAll.value = true
        val curSettings = settings.value
        val useProxyUrlTest = curSettings.autoSelectConfig.realProxyUrlTest
        val activeId = activeProfile.value?.id
        val isPureWarp = curSettings.warpConfig.enabled &&
            curSettings.warpConfig.modeEnum == WarpMode.DIRECT
        val useSpeedProbe = !isPureWarp && shouldUseSpeedProbe(curSettings)
        val collectedPings = ConcurrentHashMap<String, Int>()
        val collectedSpeeds = ConcurrentHashMap<String, ProxySpeedResult>()
        try {
            val updatedList: List<VpnProfile>
            val reachableCount: Int
            var measuredSpeedNodes = 0
            var peakSpeedKbps = 0

            if (useSpeedProbe) {
                val measured = withTimeoutOrNull(90_000L) {
                    LatencyProber.measureAllSpeeds(appContext, list, curSettings) { id, res ->
                        if (id.isNotBlank()) {
                            collectedSpeeds[id] = res
                            if (res.pingMs != LatencyProber.PING_UNTESTED) {
                                collectedPings[id] = res.pingMs
                            }
                        }
                        if (id == activeId) {
                            _activePingState.value = ActivePingState(
                                pingMs = if (res.pingMs != LatencyProber.PING_UNTESTED) res.pingMs else LatencyProber.PING_UNTESTED,
                                speedKbps = res.speedKbps,
                                isTesting = false,
                                viaTunnel = true,
                                targetKey = id
                            )
                            _pingingIds.value = _pingingIds.value - id
                        }
                    }
                }
                val finalSpeeds = measured ?: collectedSpeeds.toMap()
                _isPingingAll.value = false
                _lastPingRefreshAtMs.value = System.currentTimeMillis()
                if (activeId != null) {
                    finalSpeeds[activeId]?.let { activeRes ->
                        _activePingState.value = ActivePingState(
                            pingMs = if (activeRes.pingMs != LatencyProber.PING_UNTESTED) {
                                activeRes.pingMs
                            } else {
                                activeProfile.value?.lastPingMs ?: LatencyProber.PING_UNTESTED
                            },
                            speedKbps = activeRes.speedKbps,
                            isTesting = false,
                            viaTunnel = true,
                            targetKey = activeId
                        )
                    }
                }
                if (finalSpeeds.isNotEmpty()) {
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfileSpeedsBatch(finalSpeeds)
                    }
                }
                updatedList = applySpeedResultsToProfiles(list, finalSpeeds)
                reachableCount = finalSpeeds.values.count { it.pingMs > 0 || it.speedKbps > 0 }
                measuredSpeedNodes = finalSpeeds.values.count { it.speedKbps > 0 }
                peakSpeedKbps = finalSpeeds.values.maxOfOrNull { it.speedKbps }?.takeIf { it > 0 } ?: 0
            } else {
                val measured = withTimeoutOrNull(60_000L) {
                    LatencyProber.measureAllHiddify(appContext, list, curSettings) { id, pingMs ->
                        if (id.isNotBlank()) {
                            collectedPings[id] = pingMs
                        }
                        if (!isPureWarp && id == activeId) {
                            _activePingState.value = ActivePingState(
                                pingMs = pingMs,
                                speedKbps = activeProfile.value?.lastSpeedKbps ?: LatencyProber.SPEED_UNTESTED,
                                isTesting = false,
                                viaTunnel = useProxyUrlTest,
                                targetKey = id
                            )
                            _pingingIds.value = _pingingIds.value - id
                        }
                    }
                }
                val results = measured ?: collectedPings.toMap()
                _isPingingAll.value = false
                _lastPingRefreshAtMs.value = System.currentTimeMillis()
                if (!isPureWarp && activeId != null) {
                    results[activeId]?.let { activeMs ->
                        _activePingState.value = ActivePingState(
                            pingMs = activeMs,
                            speedKbps = activeProfile.value?.lastSpeedKbps ?: LatencyProber.SPEED_UNTESTED,
                            isTesting = false,
                            viaTunnel = useProxyUrlTest,
                            targetKey = activeId
                        )
                    }
                }
                if (results.isNotEmpty()) {
                    withTimeoutOrNull(4_000L) {
                        repository.updateProfilePingsBatch(results)
                    }
                }
                updatedList = list.map { it.copy(lastPingMs = results[it.id] ?: it.lastPingMs) }
                reachableCount = results.values.count { it > 0 }
            }

            val isDisconnected = connectionState.value == ConnectionState.DISCONNECTED ||
                connectionState.value == ConnectionState.ERROR
            if (curSettings.selectionModeEnum != SelectionMode.MANUAL &&
                (collectedPings.isNotEmpty() || collectedSpeeds.isNotEmpty() || reachableCount > 0) &&
                (!silent || isDisconnected)
            ) {
                val lp = localPrefs.value
                val verified = activeCachedVerifiedIds(curSettings, lp.customServiceTiles, updatedList)
                val pool = if (!verified.isNullOrEmpty()) {
                    updatedList.filter { it.id in verified }.ifEmpty { updatedList }
                } else {
                    updatedList
                }
                LatencyProber.selectBestNode(
                    profiles = pool,
                    settings = curSettings,
                    currentSelectedId = lp.selectedProfileId
                )?.let { best ->
                    prefsRepo.setSelectedProfileId(best.id)
                }
            }
            if (silent) {
                LiveLogBuffer.d("AutoPing", "Auto-refreshed probes: $reachableCount/${list.size} reachable")
            } else if (useSpeedProbe && peakSpeedKbps > 0) {
                emitMessage(
                    String.format(
                        currentStrings().msgSpeedTestDone,
                        measuredSpeedNodes,
                        peakSpeedKbps / 1000.0
                    )
                )
            } else {
                emitMessage(String.format(currentStrings().msgPingDone, reachableCount))
            }
        } finally {
            _isPingingAll.value = false
        }
    }

    private fun shouldUseSpeedProbe(cfg: TunnelSettings): Boolean =
        cfg.autoSelectConfig.strategyEnum == AutoSelectStrategy.MAX_SPEED &&
            cfg.autoSelectConfig.realProxyUrlTest

    private fun applySpeedResultsToProfiles(
        profiles: List<VpnProfile>,
        results: Map<String, ProxySpeedResult>
    ): List<VpnProfile> = profiles.map { p ->
        val res = results[p.id] ?: return@map p
        p.copy(
            lastPingMs = if (res.pingMs != LatencyProber.PING_UNTESTED) res.pingMs else p.lastPingMs,
            lastSpeedKbps = if (res.speedKbps != LatencyProber.SPEED_UNTESTED) res.speedKbps else p.lastSpeedKbps
        )
    }

    // --- Service Availability Diagnostics (YouTube, Telegram, Discord, X, AI, etc.) ---

    fun setServiceCheckPreferTunnel(preferTunnel: Boolean) {
        _serviceCheckState.update { it.copy(preferTunnel = preferTunnel) }
    }

    fun stopServiceCheck() {
        serviceCheckJob?.cancel()
        serviceCheckJob = null
        _serviceCheckState.update { state ->
            state.copy(
                isRunning = false,
                results = state.results.map { item ->
                    if (item.status == ServiceCheckStatus.CHECKING) {
                        item.copy(status = ServiceCheckStatus.IDLE)
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun checkAllServices() {
        serviceCheckJob?.cancel()
        val canTunnel = connectionState.value == ConnectionState.CONNECTED &&
            HasuapVpnService.mixedProxyActive.value
        val useTunnel = canTunnel && _serviceCheckState.value.preferTunnel
        val activeIds = localPrefs.value.effectiveServiceTileIds().toSet()
        val allTargets = localPrefs.value.allServiceTargets()
        val targetsToProbe = if (activeIds.isNotEmpty()) {
            allTargets.filter { it.id in activeIds }
        } else {
            allTargets
        }
        val probeIdSet = targetsToProbe.map { it.id }.toSet()

        _serviceCheckState.update { state ->
            state.copy(
                isRunning = true,
                lastRunViaTunnel = useTunnel,
                results = state.results.map { existing ->
                    if (existing.target.id in probeIdSet) {
                        ServiceCheckResult(
                            target = existing.target,
                            status = ServiceCheckStatus.CHECKING,
                            viaTunnel = useTunnel
                        )
                    } else {
                        existing
                    }
                }
            )
        }

        serviceCheckJob = safeLaunch {
            try {
                val results = ServiceReachabilityChecker.checkAll(
                    useTunnelProxy = useTunnel,
                    proxyPort = HasuapVpnService.activeMixedPort.value,
                    targetList = targetsToProbe
                ) { item ->
                    _serviceCheckState.update { state ->
                        state.copy(
                            results = state.results.map { existing ->
                                if (existing.target.id == item.target.id) item else existing
                            }
                        )
                    }
                }
                val ok = results.count { it.status == ServiceCheckStatus.AVAILABLE }
                emitMessage(String.format(currentStrings().serviceCheckDone, ok, results.size))
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _serviceCheckState.update { state ->
                    state.copy(
                        isRunning = false,
                        results = state.results.map { item ->
                            if (item.status == ServiceCheckStatus.CHECKING) {
                                item.copy(status = ServiceCheckStatus.IDLE)
                            } else {
                                item
                            }
                        }
                    )
                }
            }
        }
    }

    fun checkSingleService(serviceId: String) {
        val target = localPrefs.value.allServiceTargets().firstOrNull { it.id == serviceId } ?: return
        val currentItem = _serviceCheckState.value.results.firstOrNull { it.target.id == serviceId }
        if (currentItem?.status == ServiceCheckStatus.CHECKING) return

        val canTunnel = connectionState.value == ConnectionState.CONNECTED &&
            HasuapVpnService.mixedProxyActive.value
        val useTunnel = canTunnel && _serviceCheckState.value.preferTunnel

        safeLaunch {
            _serviceCheckState.update { state ->
                state.copy(
                    lastRunViaTunnel = state.lastRunViaTunnel ?: useTunnel,
                    results = state.results.map { existing ->
                        if (existing.target.id == serviceId) {
                            existing.copy(status = ServiceCheckStatus.CHECKING, viaTunnel = useTunnel)
                        } else {
                            existing
                        }
                    }
                )
            }
            var finishedResult: ServiceCheckResult? = null
            try {
                val result = ServiceReachabilityChecker.checkSingle(
                    target = target,
                    useTunnelProxy = useTunnel,
                    proxyPort = HasuapVpnService.activeMixedPort.value
                )
                finishedResult = result
                _serviceCheckState.update { state ->
                    state.copy(
                        results = state.results.map { existing ->
                            if (existing.target.id == serviceId) result else existing
                        }
                    )
                }
                val mode = if (useTunnel) "tunnel" else "direct"
                val summary = when (result.status) {
                    ServiceCheckStatus.AVAILABLE -> "${result.latencyMs}ms"
                    ServiceCheckStatus.GEO_BLOCKED -> "geo(${result.httpCode})"
                    else -> result.failReason.name.lowercase()
                }
                LiveLogBuffer.d("ServiceCheck", "${target.name} [$mode]: $summary")
            } finally {
                if (finishedResult == null) {
                    _serviceCheckState.update { state ->
                        state.copy(
                            results = state.results.map { existing ->
                                if (existing.target.id == serviceId && existing.status == ServiceCheckStatus.CHECKING) {
                                    existing.copy(status = ServiceCheckStatus.IDLE)
                                } else {
                                    existing
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // --- Best Server Picker for a Specific Service ---

    fun openServicePicker(initialServiceId: String? = null, autoStart: Boolean = false) {
        val current = _servicePickerState.value
        val allTargets = localPrefs.value.allServiceTargets()
        val resolvedTarget = initialServiceId?.let { id ->
            allTargets.firstOrNull { it.id == id }
        }
        val targetChanged = resolvedTarget != null && resolvedTarget.id != current.selectedTargetId
        if (targetChanged) {
            servicePickerJob?.cancel()
            servicePickerJob = null
        }
        _servicePickerState.update { state ->
            val targetId = resolvedTarget?.id ?: state.selectedTargetId
            val targetObj = resolvedTarget ?: state.activeTarget
            state.copy(
                isOpen = true,
                selectedTargetId = targetId,
                activeTarget = targetObj,
                customUrlError = false,
                isScanning = if (targetChanged) false else state.isScanning,
                hasScanned = if (targetChanged) false else state.hasScanned,
                results = if (targetChanged) emptyList() else state.results
            )
        }
        if (autoStart && profiles.value.isNotEmpty()) {
            startServiceServerMatch()
        }
    }

    fun closeServicePicker() {
        stopServiceServerMatch()
        _servicePickerState.update { it.copy(isOpen = false) }
    }

    fun selectServicePickerTarget(serviceId: String) {
        val current = _servicePickerState.value
        if (current.selectedTargetId == serviceId) return
        stopServiceServerMatch()
        val preset = localPrefs.value.allServiceTargets().firstOrNull { it.id == serviceId }
        _servicePickerState.update { state ->
            state.copy(
                selectedTargetId = serviceId,
                activeTarget = preset ?: state.activeTarget,
                customUrlError = false,
                hasScanned = false,
                results = emptyList()
            )
        }
    }

    fun updateServicePickerCustomUrl(input: String) {
        _servicePickerState.update {
            it.copy(
                customUrlInput = input,
                customUrlError = false
            )
        }
    }

    fun selectServicePickerScope(scopeKey: String) {
        if (_servicePickerState.value.scopeKey == scopeKey) return
        stopServiceServerMatch()
        _servicePickerState.update {
            it.copy(
                scopeKey = scopeKey,
                hasScanned = false,
                results = emptyList()
            )
        }
    }

    private suspend fun stopAndAwaitServicePicker() {
        val activeJob = servicePickerJob
        if (activeJob != null) {
            activeJob.cancel()
            runCatching { activeJob.join() }
            if (servicePickerJob === activeJob) {
                servicePickerJob = null
            }
        }
        _servicePickerState.update { state ->
            state.copy(
                isScanning = false,
                results = ServiceServerMatcher.sortResults(
                    state.results.map { item ->
                        if (item.status == ServerMatchStatus.CHECKING) {
                            item.copy(status = ServerMatchStatus.PENDING)
                        } else {
                            item
                        }
                    }
                )
            )
        }
    }

    fun stopServiceServerMatch() {
        servicePickerJob?.cancel()
        servicePickerJob = null
        _servicePickerState.update { state ->
            state.copy(
                isScanning = false,
                results = ServiceServerMatcher.sortResults(
                    state.results.map { item ->
                        if (item.status == ServerMatchStatus.CHECKING) {
                            item.copy(status = ServerMatchStatus.PENDING)
                        } else {
                            item
                        }
                    }
                )
            )
        }
    }

    fun startServiceServerMatch() {
        val state = _servicePickerState.value
        val target: ServiceTarget = if (state.selectedTargetId == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
            val parsed = ServiceReachabilityChecker.buildCustomTarget(state.customUrlInput)
            if (parsed == null) {
                _servicePickerState.update { it.copy(customUrlError = true) }
                return
            }
            parsed
        } else {
            localPrefs.value.allServiceTargets().firstOrNull { it.id == state.selectedTargetId }
                ?: ServiceReachabilityChecker.targets.first()
        }

        val allProfiles = activePool()
        val scoped = when (state.scopeKey) {
            ServicePickerUiState.SCOPE_ALL -> allProfiles
            ServicePickerUiState.SCOPE_FAVORITES -> allProfiles.filter { it.favorite }
            else -> allProfiles.filter { it.subscriptionId == state.scopeKey }
        }.ifEmpty {
            if (state.scopeKey == ServicePickerUiState.SCOPE_ALL) emptyList() else allProfiles
        }

        if (scoped.isEmpty()) {
            emitMessage(currentStrings().servicePickerNoServers)
            return
        }

        servicePickerJob?.cancel()
        val ordered = ServiceServerMatcher.orderCandidates(scoped, activeProfile.value?.id)
            .distinctBy { it.id }
        val initialRows = ordered.map { p ->
            ServerServiceMatchResult(profile = p, status = ServerMatchStatus.PENDING)
        }

        _servicePickerState.update {
            it.copy(
                activeTarget = target,
                customUrlError = false,
                isScanning = true,
                hasScanned = true,
                results = initialRows
            )
        }

        val cfg = settings.value
        val currentActiveId = activeProfile.value?.id
        servicePickerJob = safeLaunch {
            try {
                ServiceServerMatcher.matchServers(
                    context = appContext,
                    target = target,
                    profiles = ordered,
                    settings = cfg,
                    activeProfileId = currentActiveId
                ) { updatedItem ->
                    _servicePickerState.update { cur ->
                        val replaced = cur.results.map { existing ->
                            if (existing.profile.id == updatedItem.profile.id) updatedItem else existing
                        }
                        cur.copy(results = ServiceServerMatcher.sortResults(replaced))
                    }
                }
                val finalState = _servicePickerState.value
                val okCount = finalState.availableCount
                val total = finalState.totalCount
                val availResults = finalState.results.filter { it.status == ServerMatchStatus.AVAILABLE }
                if (availResults.isNotEmpty()) {
                    val winner = ServiceServerMatcher.selectBestWorkingResult(
                        availResults,
                        settings.value.autoSelectConfig
                    )
                    cachedServiceMatch = CachedServiceMatch(
                        targetKey = "${target.id}:${target.url}",
                        targetName = target.name,
                        availableIds = availResults.mapNotNull { it.profile.id.takeIf(String::isNotBlank) }.toSet(),
                        bestProfileId = winner?.profile?.id,
                        bestLatencyMs = winner?.latencyMs ?: -1,
                        timestampMs = System.currentTimeMillis()
                    )
                    serviceMatchCacheVersion.value = System.currentTimeMillis()
                }
                LiveLogBuffer.i(
                    "ServiceMatch",
                    "Done for '${target.name}': available=$okCount, geo=${finalState.geoBlockedCount}, blocked=${finalState.blockedCount} / $total"
                )
                if (okCount > 0) {
                    emitMessage(String.format(currentStrings().servicePickerDone, target.name, okCount, total))
                } else {
                    emitMessage(String.format(currentStrings().servicePickerDoneNone, target.name))
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _servicePickerState.update { cur ->
                    cur.copy(
                        isScanning = false,
                        results = ServiceServerMatcher.sortResults(
                            cur.results.map { item ->
                                if (item.status == ServerMatchStatus.CHECKING) {
                                    item.copy(status = ServerMatchStatus.PENDING)
                                } else {
                                    item
                                }
                            }
                        )
                    )
                }
            }
        }
    }

    fun applyMatchedServer(
        profile: VpnProfile,
        onRequestVpnPermission: (Intent) -> Unit
    ) {
        val targetName = _servicePickerState.value.activeTarget.name
        _servicePickerState.update { it.copy(isOpen = false) }
        val prevApply = applyMatchedJob
        prevApply?.cancel()
        applyMatchedJob = safeLaunch {
            runCatching { prevApply?.join() }
            stopAndAwaitServicePicker()
            prefsRepo.setSelectedProfileId(profile.id)
            val cfg = settings.value
            val wasPureWarp = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
            val updated = if (cfg.selectionModeEnum != SelectionMode.MANUAL || wasPureWarp) {
                cfg.copy(
                    selectionMode = SelectionMode.MANUAL.key,
                    warpConfig = if (wasPureWarp) {
                        cfg.warpConfig.copy(enabled = false, mode = WarpMode.PROXY_TO_WARP.key)
                    } else {
                        cfg.warpConfig
                    }
                ).also { repository.saveTunnelSettings(it) }
            } else {
                cfg
            }
            LiveLogBuffer.i("ServiceMatch", "Applied matched server '${profile.name}' for '$targetName'")
            emitMessage(String.format(currentStrings().servicePickerSelectedMsg, profile.name, targetName))

            prepareAndLaunchTunnel(
                stealth = localPrefs.value.stealth,
                onRequestVpnPermission = onRequestVpnPermission,
                overrideSettings = updated,
                overrideSelectedId = profile.id,
                skipAutoProbe = true
            )
        }
    }

    // --- Import / Subscriptions / CRUD ---

    fun importRawText(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) {
            emitMessage(currentStrings().msgNothingToImport)
            return
        }
        if (UriParser.isHttpSubscriptionUrl(trimmed)) {
            addAndFetchSubscription(name = "", url = trimmed, intervalHours = 12)
            return
        }
        safeLaunch {
            val parsed = UriParser.parseBulk(trimmed)
            if (parsed.isEmpty()) {
                emitMessage(currentStrings().msgNothingToImport)
                return@safeLaunch
            }
            repository.addProfilesBatch(parsed)
                .onSuccess { count ->
                    LiveLogBuffer.i("Import", "Imported $count profile(s) from text/URI")
                    emitMessage(String.format(currentStrings().msgImportedNodes, count))
                }
                .onFailure { emitMessage(it.localizedMessage ?: currentStrings().msgValidationError) }
        }
    }

    fun importQrFromImageUri(uri: Uri) {
        safeLaunch {
            val decoded = QrCodeUtils.decodeFromUri(appContext, uri)
            if (decoded.isNullOrBlank()) {
                emitMessage(currentStrings().qrNotFoundInImage)
            } else {
                LiveLogBuffer.i("QR", "Decoded QR from Photo Picker image")
                importRawText(decoded)
            }
        }
    }

    fun saveProfile(profile: VpnProfile) {
        safeLaunch {
            val clean = profile.copy(
                name = profile.name.trim().ifBlank { "${profile.address.trim()}:${profile.port}" },
                address = profile.address.trim()
            )
            if (clean.address.isBlank() || clean.port !in 1..65535) {
                emitMessage(currentStrings().msgValidationError)
                return@safeLaunch
            }
            val result = if (clean.id.isBlank()) {
                repository.addProfile(clean).map { Unit }
            } else {
                repository.updateProfile(clean)
            }
            result.onFailure { emitMessage(it.localizedMessage ?: currentStrings().msgValidationError) }
        }
    }

    fun toggleFavorite(profile: VpnProfile) {
        if (profile.id.isBlank()) return
        val nextFav = !profile.favorite
        safeLaunch {
            repository.toggleFavorite(profile.id, nextFav)
            _servicePickerState.update { state ->
                if (state.results.isEmpty()) state
                else state.copy(
                    results = ServiceServerMatcher.sortResults(
                        state.results.map { row ->
                            if (row.profile.id == profile.id) {
                                row.copy(
                                    profile = row.profile.copy(
                                        favorite = nextFav,
                                        lowPriority = if (nextFav) false else row.profile.lowPriority
                                    )
                                )
                            } else row
                        }
                    )
                )
            }
            val msg = if (nextFav) {
                String.format(currentStrings().msgServerFavorited, profile.name)
            } else {
                String.format(currentStrings().msgServerUnfavorited, profile.name)
            }
            emitMessage(msg)
        }
    }

    fun toggleLowPriority(profile: VpnProfile) {
        if (profile.id.isBlank()) return
        val nextLow = !profile.lowPriority
        safeLaunch {
            repository.setLowPriority(profile.id, nextLow)
            _servicePickerState.update { state ->
                if (state.results.isEmpty()) state
                else state.copy(
                    results = ServiceServerMatcher.sortResults(
                        state.results.map { row ->
                            if (row.profile.id == profile.id) {
                                row.copy(
                                    profile = row.profile.copy(
                                        lowPriority = nextLow,
                                        favorite = if (nextLow) false else row.profile.favorite
                                    )
                                )
                            } else row
                        }
                    )
                )
            }
            val msg = if (nextLow) {
                String.format(currentStrings().msgServerPriorityLowered, profile.name)
            } else {
                String.format(currentStrings().msgServerPriorityRestored, profile.name)
            }
            emitMessage(msg)
        }
    }

    fun deleteProfile(profile: VpnProfile) {
        safeLaunch {
            repository.deleteProfile(profile.id)
                .onFailure { emitMessage(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun addAndFetchSubscription(name: String, url: String, intervalHours: Int) {
        val cleanUrl = url.trim()
        if (cleanUrl.length < 8) {
            emitMessage(currentStrings().msgValidationError)
            return
        }
        safeLaunch {
            _isRefreshingSubs.value = true
            try {
                val hwidCfg = prefsRepo.prefs.first().hwid
                val fetched = SubscriptionFetcher.fetch(cleanUrl, hwidConfig = hwidCfg).getOrElse { err ->
                    emitMessage(err.localizedMessage ?: "Failed to fetch subscription")
                    return@safeLaunch
                }
                val finalName = name.trim()
                    .ifBlank { fetched.title.orEmpty() }
                    .ifBlank { runCatching { Uri.parse(cleanUrl).host }.getOrNull().orEmpty() }
                    .ifBlank { "Subscription" }
                val nowSec = System.currentTimeMillis() / 1000L
                val sub = Subscription(
                    name = finalName,
                    url = cleanUrl,
                    autoUpdateHours = fetched.updateIntervalHours ?: intervalHours.coerceIn(0, 720),
                    enabled = true,
                    webPageUrl = fetched.webPageUrl.orEmpty(),
                    uploadBytes = fetched.uploadBytes,
                    downloadBytes = fetched.downloadBytes,
                    totalBytes = fetched.totalBytes,
                    expireEpochSec = fetched.expireEpochSec,
                    nodeCount = fetched.profiles.size,
                    lastUpdatedEpochSec = nowSec
                )
                val subId = repository.addSubscription(sub).getOrElse { err ->
                    emitMessage(err.localizedMessage ?: "Failed to save subscription")
                    return@safeLaunch
                }
                val savedCount = if (fetched.profiles.isNotEmpty()) {
                    repository.addProfilesBatch(fetched.profiles.map { it.copy(subscriptionId = subId) })
                        .getOrElse { err ->
                            emitMessage(err.localizedMessage ?: "Failed to save subscription servers")
                            return@safeLaunch
                        }
                } else {
                    0
                }
                emitMessage(String.format(currentStrings().msgSubUpdated, savedCount))
            } finally {
                _isRefreshingSubs.value = false
            }
        }
    }

    fun refreshSubscription(sub: Subscription) {
        safeLaunch {
            _isRefreshingSubs.value = true
            try {
                val hwidCfg = prefsRepo.prefs.first().hwid
                val fetched = SubscriptionFetcher.fetch(sub.url, sub.id, hwidConfig = hwidCfg).getOrElse { err ->
                    emitMessage(err.localizedMessage ?: "Refresh failed")
                    return@safeLaunch
                }
                repository.replaceProfilesForSubscription(sub.id, fetched.profiles)
                repository.updateSubscriptionTelemetry(
                    sub.copy(
                        uploadBytes = fetched.uploadBytes,
                        downloadBytes = fetched.downloadBytes,
                        totalBytes = fetched.totalBytes,
                        expireEpochSec = fetched.expireEpochSec,
                        nodeCount = fetched.profiles.size,
                        lastUpdatedEpochSec = System.currentTimeMillis() / 1000L,
                        webPageUrl = fetched.webPageUrl.orEmpty().ifBlank { sub.webPageUrl }
                    )
                )
                emitMessage(String.format(currentStrings().msgSubUpdated, fetched.profiles.size))
            } finally {
                _isRefreshingSubs.value = false
            }
        }
    }

    fun refreshAllSubscriptions() {
        val list = subscriptions.value.filter { it.enabled }.ifEmpty { subscriptions.value }
        if (list.isEmpty()) return
        safeLaunch {
            _isRefreshingSubs.value = true
            var totalNodes = 0
            try {
                val hwidCfg = prefsRepo.prefs.first().hwid
                list.forEach { sub ->
                    SubscriptionFetcher.fetch(sub.url, sub.id, hwidConfig = hwidCfg).onSuccess { fetched ->
                        repository.replaceProfilesForSubscription(sub.id, fetched.profiles)
                        repository.updateSubscriptionTelemetry(
                            sub.copy(
                                uploadBytes = fetched.uploadBytes,
                                downloadBytes = fetched.downloadBytes,
                                totalBytes = fetched.totalBytes,
                                expireEpochSec = fetched.expireEpochSec,
                                nodeCount = fetched.profiles.size,
                                lastUpdatedEpochSec = System.currentTimeMillis() / 1000L,
                                webPageUrl = fetched.webPageUrl.orEmpty().ifBlank { sub.webPageUrl }
                            )
                        )
                        totalNodes += fetched.profiles.size
                    }
                }
                emitMessage(String.format(currentStrings().msgSubUpdated, totalNodes))
            } finally {
                _isRefreshingSubs.value = false
            }
        }
    }

    fun toggleSubscriptionEnabled(sub: Subscription) {
        val nextEnabled = !sub.enabled
        safeLaunch {
            repository.setSubscriptionEnabled(sub.id, nextEnabled)
                .onSuccess {
                    val msg = if (nextEnabled) {
                        String.format(currentStrings().msgSubResumed, sub.name)
                    } else {
                        String.format(currentStrings().msgSubPaused, sub.name)
                    }
                    emitMessage(msg)

                    val snap = localVault.currentSnapshot()
                    val updatedPool = ProxiesGrouping.filterActivePoolProfiles(snap.profiles, snap.subscriptions)
                    val cfg = snap.settings
                    val hasWarpDirect = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
                    val selectedProfileBelongedToPausedSub = !nextEnabled &&
                        snap.profiles.firstOrNull { it.id == localPrefs.value.selectedProfileId }?.subscriptionId == sub.id
                    if (selectedProfileBelongedToPausedSub) {
                        val replacement = LatencyProber.selectBestNode(
                            profiles = updatedPool,
                            settings = cfg,
                            currentSelectedId = null
                        )
                        prefsRepo.setSelectedProfileId(replacement?.id)
                    }
                    val curConn = connectionState.value
                    if (!nextEnabled && !hasWarpDirect &&
                        (curConn == ConnectionState.CONNECTED || curConn == ConnectionState.CONNECTING)
                    ) {
                        if (updatedPool.isEmpty()) {
                            HasuapVpnService.stop(appContext)
                        } else if (selectedProfileBelongedToPausedSub || cfg.selectionModeEnum != SelectionMode.MANUAL) {
                            launchTunnelAfterPermission(overrideSettings = cfg, skipAutoProbe = true)
                        }
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: currentStrings().msgValidationError) }
        }
    }

    fun updateSubscriptionDetails(
        sub: Subscription,
        name: String,
        url: String,
        intervalHours: Int,
        webPageUrl: String,
        refreshAfterSave: Boolean
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.length < 8) {
            emitMessage(currentStrings().msgValidationError)
            return
        }
        val cleanWeb = SubscriptionFetcher.parseWebPageUrl(webPageUrl).orEmpty()
        if (webPageUrl.isNotBlank() && cleanWeb.isBlank()) {
            emitMessage(currentStrings().msgValidationError)
            return
        }
        val updated = sub.copy(
            name = name.trim().ifBlank { sub.name.ifBlank { "Subscription" } }.take(160),
            url = cleanUrl.take(2048),
            autoUpdateHours = intervalHours.coerceIn(0, 720),
            webPageUrl = cleanWeb
        )
        safeLaunch {
            repository.updateSubscription(updated)
                .onSuccess {
                    if (refreshAfterSave) {
                        refreshSubscription(updated)
                    } else {
                        emitMessage(currentStrings().msgSubSaved)
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: currentStrings().msgValidationError) }
        }
    }

    fun pingSubscriptionNodes(sub: Subscription) {
        val nodes = profiles.value.filter { it.subscriptionId == sub.id }
        if (nodes.isEmpty()) return
        safeLaunch {
            val nodeIds = nodes.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
            _pingingIds.update { it + nodeIds }
            val cfg = settings.value
            try {
                if (shouldUseSpeedProbe(cfg)) {
                    val measured = withTimeoutOrNull(90_000L) {
                        LatencyProber.measureAllSpeeds(appContext, nodes, cfg) { id, _ ->
                            if (id.isNotBlank()) {
                                _pingingIds.update { cur -> cur - id }
                            }
                        }
                    } ?: emptyMap()
                    if (measured.isNotEmpty()) {
                        withTimeoutOrNull(4_000L) {
                            repository.updateProfileSpeedsBatch(measured)
                        }
                    }
                    val ok = measured.values.count { it.speedKbps > 0 }
                    val peak = measured.values.maxOfOrNull { it.speedKbps }?.takeIf { it > 0 } ?: 0
                    if (peak > 0) {
                        emitMessage(String.format(currentStrings().msgSpeedTestDone, ok, peak / 1000.0))
                    } else {
                        emitMessage(String.format(currentStrings().msgPingDone, measured.values.count { it.pingMs > 0 }))
                    }
                } else {
                    val measured = withTimeoutOrNull(45_000L) {
                        LatencyProber.measureAllHiddify(appContext, nodes, cfg) { id, _ ->
                            if (id.isNotBlank()) {
                                _pingingIds.update { cur -> cur - id }
                            }
                        }
                    } ?: emptyMap()
                    if (measured.isNotEmpty()) {
                        withTimeoutOrNull(4_000L) {
                            repository.updateProfilePingsBatch(measured)
                        }
                    }
                    val reachable = measured.values.count { it > 0 }
                    emitMessage(String.format(currentStrings().msgPingDone, reachable))
                }
            } finally {
                _pingingIds.update { it - nodeIds }
            }
        }
    }

    fun deleteSubscription(sub: Subscription) {
        safeLaunch {
            repository.deleteSubscriptionAndNodes(sub.id)
                .onFailure { emitMessage(it.localizedMessage ?: "Delete failed") }
        }
    }

    // --- Settings, Presets, TLS Tricks, WARP, Routing ---

    fun applyIncyPreset(preset: IncyPreset) {
        updateSettings { it.applyPreset(preset) }
        LiveLogBuffer.i("Preset", "Applied Incy preset: ${preset.key}")
    }

    fun updateSettings(transform: (TunnelSettings) -> TunnelSettings) {
        safeLaunch {
            val next = transform(localVault.currentSnapshot().settings)
            repository.saveTunnelSettings(next)
                .onFailure { emitMessage(it.localizedMessage ?: "Settings save error") }
        }
    }

    fun setAutoSelectServiceTarget(
        serviceId: String,
        customUrl: String = "",
        switchToAutoIfManual: Boolean = true,
        reconnectIfActive: Boolean = true
    ) {
        safeLaunch {
            val cleanId = serviceId.trim()
            val cleanUrl = customUrl.trim()
            val customTiles = localPrefs.value.customServiceTiles
            if (cleanId == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
                val parsed = ServiceReachabilityChecker.buildCustomTarget(cleanUrl)
                if (parsed == null) {
                    emitMessage(currentStrings().servicePickerCustomInvalid)
                    return@safeLaunch
                }
            }
            val current = localVault.currentSnapshot().settings
            val wasPureWarp = current.warpConfig.enabled && current.warpConfig.modeEnum == WarpMode.DIRECT
            val nextAutoCfg = current.autoSelectConfig.copy(
                targetServiceId = cleanId,
                targetServiceUrl = if (cleanId == ServiceReachabilityChecker.CUSTOM_TARGET_ID) cleanUrl else ""
            )
            val resolved = nextAutoCfg.resolveTargetService(customTiles)
            val nextMode = if (resolved != null && switchToAutoIfManual && current.selectionModeEnum == SelectionMode.MANUAL) {
                SelectionMode.URLTEST.key
            } else {
                current.selectionMode
            }
            val next = current.copy(
                selectionMode = nextMode,
                warpConfig = if (resolved != null && wasPureWarp) {
                    current.warpConfig.copy(enabled = false, mode = WarpMode.PROXY_TO_WARP.key)
                } else {
                    current.warpConfig
                },
                autoSelectConfig = nextAutoCfg
            )
            repository.saveTunnelSettings(next)
                .onSuccess {
                    if (resolved == null) {
                        cachedServiceMatch = null
                        serviceMatchCacheVersion.value = System.currentTimeMillis()
                        emitMessage(currentStrings().msgServiceAutoTargetCleared)
                    } else {
                        LiveLogBuffer.i("ServiceMatch", "Auto-select target set -> ${resolved.name} (${resolved.url})")
                        emitMessage(String.format(currentStrings().msgServiceAutoTargetSaved, resolved.name))
                    }
                    val curState = connectionState.value
                    val livePool = activePool()
                    if (reconnectIfActive &&
                        (curState == ConnectionState.CONNECTED || curState == ConnectionState.CONNECTING) &&
                        livePool.isNotEmpty()
                    ) {
                        val hasCache = resolved != null &&
                            activeCachedVerifiedIds(next, customTiles, livePool) != null
                        launchTunnelAfterPermission(
                            overrideSettings = next,
                            skipAutoProbe = hasCache || resolved == null,
                            forceServiceProbe = resolved != null && !hasCache
                        )
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Settings sync error") }
        }
    }

    fun autoPickAndConnectForService(
        serviceId: String? = null,
        customUrl: String? = null,
        onRequestVpnPermission: (Intent) -> Unit
    ) {
        val pickerState = _servicePickerState.value
        val resolvedId = (serviceId ?: pickerState.selectedTargetId).trim()
        val resolvedCustomUrl = (customUrl ?: pickerState.customUrlInput).trim()
        val customTiles = localPrefs.value.customServiceTiles

        val targetObj = if (resolvedId == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
            val parsed = ServiceReachabilityChecker.buildCustomTarget(resolvedCustomUrl)
            if (parsed == null) {
                _servicePickerState.update { it.copy(customUrlError = true) }
                emitMessage(currentStrings().servicePickerCustomInvalid)
                return
            }
            parsed
        } else {
            localPrefs.value.allServiceTargets().firstOrNull { it.id == resolvedId }
                ?: ServiceReachabilityChecker.targets.first()
        }

        if (activePool().isEmpty()) {
            emitMessage(currentStrings().servicePickerNoServers)
            return
        }

        _servicePickerState.update { it.copy(isOpen = false, customUrlError = false) }
        safeLaunch {
            stopAndAwaitServicePicker()
            val current = localVault.currentSnapshot().settings
            val wasPureWarp = current.warpConfig.enabled && current.warpConfig.modeEnum == WarpMode.DIRECT
            val next = current.copy(
                selectionMode = if (current.selectionModeEnum == SelectionMode.MANUAL) {
                    SelectionMode.URLTEST.key
                } else {
                    current.selectionMode
                },
                warpConfig = if (wasPureWarp) {
                    current.warpConfig.copy(enabled = false, mode = WarpMode.PROXY_TO_WARP.key)
                } else {
                    current.warpConfig
                },
                autoSelectConfig = current.autoSelectConfig.copy(
                    targetServiceId = targetObj.id,
                    targetServiceUrl = if (targetObj.id == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
                        resolvedCustomUrl
                    } else {
                        ""
                    }
                )
            )
            repository.saveTunnelSettings(next)
            prepareAndLaunchTunnel(
                stealth = localPrefs.value.stealth,
                onRequestVpnPermission = onRequestVpnPermission,
                overrideSettings = next,
                forceServiceProbe = true
            )
        }
    }

    fun updateAutoSelectSettings(transform: (TunnelSettings) -> TunnelSettings) {
        safeLaunch {
            val current = localVault.currentSnapshot().settings
            val customTiles = localPrefs.value.customServiceTiles
            val prevKey = current.autoSelectConfig.targetCacheKey(customTiles)
            val transformed = transform(current)
            val next = transformed.copy(
                selectionMode = current.selectionMode,
                warpConfig = current.warpConfig
            )
            val nextKey = next.autoSelectConfig.targetCacheKey(customTiles)
            if (prevKey != nextKey) {
                if (nextKey == null) cachedServiceMatch = null
                serviceMatchCacheVersion.value = System.currentTimeMillis()
            }
            repository.saveTunnelSettings(next)
                .onSuccess {
                    val poolAll = activePool()
                    val verifiedIds = activeCachedVerifiedIds(next, customTiles, poolAll)
                    val pool = if (!verifiedIds.isNullOrEmpty()) {
                        poolAll.filter { it.id in verifiedIds }.ifEmpty { poolAll }
                    } else {
                        poolAll
                    }
                    if (next.selectionModeEnum != SelectionMode.MANUAL && pool.isNotEmpty()) {
                        LatencyProber.selectBestNode(
                            profiles = pool,
                            settings = next,
                            currentSelectedId = localPrefs.value.selectedProfileId
                        )?.let { best ->
                            prefsRepo.setSelectedProfileId(best.id)
                        }
                    }
                    if (connectionState.value == ConnectionState.CONNECTED && poolAll.isNotEmpty()) {
                        val targetChangedToNewService = nextKey != null && prevKey != nextKey && verifiedIds == null
                        launchTunnelAfterPermission(
                            overrideSettings = next,
                            skipAutoProbe = !next.autoSelectConfig.autoProbeOnConnect && !targetChangedToNewService,
                            forceServiceProbe = targetChangedToNewService
                        )
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Settings sync error") }
        }
    }

    private suspend fun registerWarpViaProxy(
        warpConfig: WarpConfig,
        cfg: TunnelSettings = settings.value,
        nodeList: List<VpnProfile> = profiles.value,
        preferredId: String? = localPrefs.value.selectedProfileId
    ): Result<WarpConfig> {
        if (HasuapVpnService.mixedProxyActive.value) {
            val activePort = HasuapVpnService.activeMixedPort.value
            if (activePort in 1024..65535) {
                val viaActive = WarpClient.registerAccount(warpConfig, proxyPort = activePort)
                if (viaActive.isSuccess) return viaActive
            }
        }
        val proxyCandidates = nodeList.filter {
            it.id.isNotBlank() &&
                it.address.isNotBlank() &&
                it.port in 1..65535 &&
                it.protocolEnum != ProtocolType.WARP
        }
        if (proxyCandidates.isNotEmpty()) {
            val viaTemp = ServiceServerMatcher.withTemporaryProxy(
                context = appContext,
                candidates = proxyCandidates,
                settings = cfg,
                activeProfileId = preferredId
            ) { port, _ ->
                WarpClient.registerAccount(warpConfig, proxyPort = port)
            }
            if (viaTemp != null) return viaTemp
        }
        return WarpClient.registerAccount(warpConfig, proxyPort = null)
    }

    fun registerWarpAccount() {
        if (_isRegisteringWarp.value) return
        safeLaunch {
            _isRegisteringWarp.value = true
            try {
                registerWarpViaProxy(settings.value.warpConfig)
                    .onSuccess { updatedWarp ->
                        repository.saveTunnelSettings(
                            settings.value.copy(
                                warpConfig = updatedWarp,
                                activePreset = IncyPreset.CUSTOM.key
                            )
                        )
                        emitMessage(currentStrings().msgWarpRegistered)
                    }
                    .onFailure { err ->
                        emitMessage(err.localizedMessage ?: "WARP registration failed")
                    }
            } finally {
                _isRegisteringWarp.value = false
            }
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (_updateState.value is AppUpdateState.Checking) return
        safeLaunch {
            if (manual) {
                _updateState.value = AppUpdateState.Checking
            }
            val proxyPort = if (HasuapVpnService.mixedProxyActive.value) {
                HasuapVpnService.activeMixedPort.value
            } else {
                null
            }
            AppUpdateChecker.checkLatestRelease(
                currentVersion = BuildConfig.VERSION_NAME,
                proxyPort = proxyPort
            ).onSuccess { info ->
                if (info.isUpdateAvailable) {
                    _updateState.value = AppUpdateState.UpdateAvailable(
                        info = info,
                        dialogDismissed = false
                    )
                } else if (manual) {
                    _updateState.value = AppUpdateState.UpToDate(info)
                } else {
                    _updateState.value = AppUpdateState.Idle
                }
            }.onFailure { err ->
                if (manual) {
                    _updateState.value = AppUpdateState.Error(
                        err.localizedMessage ?: currentStrings().updateCheckFailed
                    )
                } else {
                    _updateState.value = AppUpdateState.Idle
                }
            }
        }
    }

    fun dismissUpdatePrompt() {
        val current = _updateState.value
        if (current is AppUpdateState.UpdateAvailable) {
            _updateState.value = current.copy(dialogDismissed = true)
        }
    }

    fun scanWarpEndpoints() {
        if (_isScanningWarp.value) return
        safeLaunch {
            _isScanningWarp.value = true
            try {
                _warpScanResults.value = WarpClient.scanEndpoints()
            } finally {
                _isScanningWarp.value = false
            }
        }
    }

    fun saveWarpAsNode() {
        val warp = settings.value.warpConfig
        if (warp.privateKey.isBlank()) {
            emitMessage(currentStrings().msgValidationError)
            return
        }
        val host = warp.endpoint.substringBeforeLast(":").ifBlank { "162.159.192.1" }
        val port = warp.endpoint.substringAfterLast(":", "2408").toIntOrNull() ?: 2408
        val localAddr = listOf(warp.ipv4, warp.ipv6).filter { it.isNotBlank() }.joinToString(",")
        val profile = VpnProfile(
            name = "Cloudflare WARP ($host)",
            protocol = ProtocolType.WARP.key,
            address = host,
            port = port,
            uuid = warp.privateKey,
            publicKey = warp.peerPublicKey,
            security = "none",
            transport = "udp",
            extraParams = mapOf(
                "localAddress" to localAddr,
                "reserved" to warp.reserved,
                "mtu" to warp.mtu.toString(),
                "noiseMode" to warp.noiseMode,
                "noiseCount" to warp.noiseCount
            )
        )
        saveProfile(profile)
        emitMessage(String.format(currentStrings().msgImportedNodes, 1))
    }

    fun addRoutingRule(rule: RoutingRule) {
        safeLaunch {
            if (rule.pattern.isBlank()) {
                emitMessage(currentStrings().msgValidationError)
                return@safeLaunch
            }
            repository.addRoutingRule(rule)
                .onFailure { emitMessage(it.localizedMessage ?: currentStrings().msgValidationError) }
        }
    }

    fun toggleRoutingRule(rule: RoutingRule) {
        safeLaunch {
            repository.toggleRoutingRule(rule.id, !rule.enabled)
        }
    }

    fun deleteRoutingRule(rule: RoutingRule) {
        safeLaunch {
            repository.deleteRoutingRule(rule.id)
        }
    }

    // Play-compliant installed launcher app discovery (uses <queries> MAIN/LAUNCHER)
    fun loadInstalledApps() {
        if (_installedApps.value.isNotEmpty()) return
        safeLaunch(Dispatchers.IO) {
            val pm = appContext.packageManager
            val byPkg = LinkedHashMap<String, InstalledAppInfo>()

            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
            resolved.forEach { ri ->
                val ai = ri.activityInfo ?: return@forEach
                val pkg = ai.packageName ?: return@forEach
                if (pkg == appContext.packageName || byPkg.containsKey(pkg)) return@forEach
                val flags = ai.applicationInfo?.flags ?: 0
                val uid = ai.applicationInfo?.uid ?: 0
                val isSystem = (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                val label = runCatching { ri.loadLabel(pm)?.toString().orEmpty() }
                    .getOrDefault("")
                    .ifBlank { pkg }
                byPkg[pkg] = InstalledAppInfo(pkg, label, isSystem, uid)
            }

            // Include any additional packages visible without QUERY_ALL_PACKAGES (e.g. visible system apps)
            val installed = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
            installed.forEach { appInfo ->
                val pkg = appInfo.packageName ?: return@forEach
                if (pkg == appContext.packageName || byPkg.containsKey(pkg)) return@forEach
                val isSystem = (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                val label = runCatching { pm.getApplicationLabel(appInfo)?.toString().orEmpty() }
                    .getOrDefault("")
                    .ifBlank { pkg }
                byPkg[pkg] = InstalledAppInfo(pkg, label, isSystem, appInfo.uid)
            }

            val apps = byPkg.values.sortedBy { it.label.lowercase() }
            withContext(Dispatchers.Main) {
                _installedApps.value = apps
            }
        }
    }

    fun toggleSplitPackage(packageName: String) {
        val current = settings.value.splitTunnelPackages
        val updated = if (packageName in current) current - packageName
        else (current + packageName).take(300)
        updateSettings { it.copy(splitTunnelPackages = updated) }
    }

    // --- Export / Import via SAF ---

    fun exportSingBoxJson(uri: Uri) {
        safeLaunch {
            ConfigBackupManager.exportText(appContext, uri, compiledConfig.value.json)
                .onSuccess { emitMessage(currentStrings().msgExportSuccess) }
                .onFailure { emitMessage(String.format(currentStrings().msgExportFailed, it.message ?: it.javaClass.simpleName)) }
        }
    }

    fun exportUriList(uri: Uri, asBase64: Boolean) {
        safeLaunch {
            val text = ConfigBackupManager.buildUriList(profiles.value, asBase64)
            ConfigBackupManager.exportText(appContext, uri, text)
                .onSuccess { emitMessage(currentStrings().msgExportSuccess) }
                .onFailure { emitMessage(String.format(currentStrings().msgExportFailed, it.message ?: it.javaClass.simpleName)) }
        }
    }

    fun exportZipBackup(uri: Uri) {
        safeLaunch {
            ConfigBackupManager.exportZipArchive(
                context = appContext,
                uri = uri,
                singBoxJson = compiledConfig.value.json,
                profiles = profiles.value,
                subscriptions = subscriptions.value,
                rules = routingRules.value,
                settings = settings.value
            )
                .onSuccess { emitMessage(currentStrings().msgExportSuccess) }
                .onFailure { emitMessage(String.format(currentStrings().msgExportFailed, it.message ?: it.javaClass.simpleName)) }
        }
    }

    fun exportLogs(uri: Uri) {
        safeLaunch {
            ConfigBackupManager.exportLogs(appContext, uri, logs.value)
                .onSuccess { emitMessage(currentStrings().msgExportSuccess) }
                .onFailure { emitMessage(String.format(currentStrings().msgExportFailed, it.message ?: it.javaClass.simpleName)) }
        }
    }

    fun importBackupFile(uri: Uri, replaceExisting: Boolean) {
        safeLaunch {
            val bundle = ConfigBackupManager.importFromUri(appContext, uri).getOrElse { err ->
                emitMessage(String.format(currentStrings().msgExportFailed, err.message ?: err.javaClass.simpleName))
                return@safeLaunch
            }
            if (bundle.profiles.isEmpty() && bundle.subscriptions.isEmpty() &&
                bundle.rules.isEmpty() && bundle.settings == null
            ) {
                emitMessage(currentStrings().msgNothingToImport)
                return@safeLaunch
            }
            if (replaceExisting && bundle.profiles.isNotEmpty()) {
                repository.deleteAllProfiles()
            }
            var count = 0
            if (bundle.profiles.isNotEmpty()) {
                count = repository.addProfilesBatch(bundle.profiles).getOrDefault(0)
            }
            bundle.subscriptions.forEach { repository.addSubscription(it) }
            bundle.rules.forEach { repository.addRoutingRule(it) }
            bundle.settings?.let { repository.saveTunnelSettings(it) }
            emitMessage(String.format(currentStrings().msgImportedNodes, count))
        }
    }

    // --- Local Prefs & Account Cleanup ---

    fun setLanguage(language: AppLanguage) {
        safeLaunch { prefsRepo.setLanguage(language) }
    }

    fun setThemeMode(mode: com.example.ui.theme.ThemeMode) {
        safeLaunch { prefsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        safeLaunch { prefsRepo.setDynamicColor(enabled) }
    }

    fun setSideMarginDp(marginDp: Int) {
        safeLaunch { prefsRepo.setSideMarginDp(marginDp) }
    }

    fun setUiScalePercent(scalePercent: Int) {
        safeLaunch { prefsRepo.setUiScalePercent(scalePercent) }
    }

    fun setInterfaceCustomization(sideMarginDp: Int, uiScalePercent: Int) {
        safeLaunch { prefsRepo.setInterfaceCustomization(sideMarginDp, uiScalePercent) }
    }

    fun resetInterfaceCustomization() {
        safeLaunch {
            prefsRepo.setInterfaceCustomization(
                sideMarginDp = com.example.data.LocalAppPrefs.DEFAULT_SIDE_MARGIN_DP,
                uiScalePercent = com.example.data.LocalAppPrefs.DEFAULT_UI_SCALE_PERCENT
            )
        }
    }

    fun setPingAutoRefresh(enabled: Boolean, minutes: Int) {
        safeLaunch {
            prefsRepo.setPingAutoRefresh(enabled, minutes)
            LiveLogBuffer.i(
                "AutoPing",
                if (enabled) "Auto ping refresh enabled (every ${minutes.coerceIn(1, 1440)} min)"
                else "Auto ping refresh disabled"
            )
        }
    }

    fun setCoreEngine(engine: CoreEnginePreference) {
        safeLaunch {
            prefsRepo.setCoreEngine(engine)
            LiveLogBuffer.i("Core", "Proxy engine preference -> ${engine.key}")
            if (connectionState.value == ConnectionState.CONNECTED) {
                launchTunnelAfterPermission(
                    overrideCoreEngine = engine,
                    skipAutoProbe = true
                )
            }
        }
    }

    // --- TUN / Proxy Mode, Stealth & Anti-Kill Keep-Alive ---

    fun setTunnelMode(mode: TunnelMode, onRequestVpnPermission: ((Intent) -> Unit)? = null) {
        safeLaunch {
            val prev = localPrefs.value.stealth
            if (prev.tunnelMode == mode) return@safeLaunch
            val updated = prefsRepo.updateStealth { it.copy(tunnelMode = mode) }
            LiveLogBuffer.i("Mode", "Tunnel mode -> ${mode.key.uppercase()}")
            if (connectionState.value == ConnectionState.CONNECTED) {
                prepareAndLaunchTunnel(
                    stealth = updated,
                    onRequestVpnPermission = onRequestVpnPermission,
                    skipAutoProbe = true,
                    onPermissionUnavailable = {
                        HasuapVpnService.stop(appContext)
                        emitMessage(currentStrings().msgVpnPermissionDenied)
                    }
                )
            }
        }
    }

    fun updateStealthKeepAlive(
        transform: (StealthKeepAliveConfig) -> StealthKeepAliveConfig,
        onRequestVpnPermission: ((Intent) -> Unit)? = null
    ) {
        safeLaunch {
            val prev = localPrefs.value.stealth
            val next = prefsRepo.updateStealth(transform)
            val inboundChanged = prev.tunnelMode != next.tunnelMode ||
                prev.sanitizedPort != next.sanitizedPort ||
                prev.allowLan != next.allowLan
            if (inboundChanged && connectionState.value == ConnectionState.CONNECTED) {
                prepareAndLaunchTunnel(
                    stealth = next,
                    onRequestVpnPermission = onRequestVpnPermission,
                    skipAutoProbe = true,
                    onPermissionUnavailable = { HasuapVpnService.stop(appContext) }
                )
            } else {
                HasuapVpnService.updateRuntimeOptions(appContext, next)
            }
        }
    }

    fun checkRootAccess() {
        if (_rootStatus.value.checking) return
        safeLaunch {
            _rootStatus.update { it.copy(checking = true) }
            try {
                val result = RootSystemHelper.probeRoot()
                _rootStatus.value = result
                emitMessage(
                    if (result.granted) currentStrings().msgRootGranted
                    else currentStrings().msgRootDenied
                )
            } finally {
                _rootStatus.update { it.copy(checking = false) }
            }
        }
    }

    fun setRootVpnIconHidden(hide: Boolean) {
        runRootAction {
            val res = RootSystemHelper.setVpnIconHidden(hide)
            if (res.success) {
                _rootStatus.update { it.copy(checked = true, granted = true, vpnIconHidden = hide) }
                emitMessage(
                    if (hide) currentStrings().msgRootVpnIconHidden
                    else currentStrings().msgRootVpnIconShown
                )
            } else {
                emitMessage(formatRootError(res.detail))
            }
        }
    }

    fun clearRootGlobalProxyNow() {
        runRootAction {
            val res = RootSystemHelper.clearGlobalHttpProxy()
            if (res.success) {
                emitMessage(currentStrings().msgRootProxyCleared)
            } else {
                emitMessage(formatRootError(res.detail))
            }
        }
    }

    fun applyRootDozeWhitelist(allow: Boolean) {
        runRootAction {
            val res = RootSystemHelper.setDozeWhitelist(appContext.packageName, allow)
            if (res.success) {
                _rootStatus.update { it.copy(checked = true, granted = true) }
                emitMessage(
                    if (allow) currentStrings().msgRootDozeAdded
                    else currentStrings().msgRootDozeRemoved
                )
            } else {
                emitMessage(formatRootError(res.detail))
            }
        }
    }

    fun applyRootBackgroundUnrestricted(allow: Boolean) {
        runRootAction {
            val res = RootSystemHelper.setBackgroundUnrestricted(appContext.packageName, allow)
            if (res.success) {
                _rootStatus.update { it.copy(checked = true, granted = true) }
                emitMessage(
                    if (allow) currentStrings().msgRootBgAllowed
                    else currentStrings().msgRootBgReset
                )
            } else {
                emitMessage(formatRootError(res.detail))
            }
        }
    }

    fun applyRootOomProtectNow() {
        runRootAction {
            val res = RootSystemHelper.applyOomProtect(
                appPid = Process.myPid(),
                xrayPid = XrayCoreBridge.currentPid()
            )
            if (res.success) {
                _rootStatus.update { it.copy(checked = true, granted = true) }
                emitMessage(currentStrings().msgRootOomApplied)
            } else {
                emitMessage(formatRootError(res.detail))
            }
        }
    }

    private fun runRootAction(block: suspend () -> Unit) {
        if (_isRunningRootAction.value) return
        safeLaunch {
            _isRunningRootAction.value = true
            try {
                block()
            } finally {
                _isRunningRootAction.value = false
            }
        }
    }

    private fun formatRootError(detail: String): String {
        val base = currentStrings().msgRootActionFailed
        return if (detail.isBlank()) base else "$base: ${detail.take(80)}"
    }

    fun updateHwid(transform: (HwidConfig) -> HwidConfig) {
        safeLaunch {
            prefsRepo.updateHwid(transform)
            val next = prefsRepo.prefs.first().hwid
            LiveLogBuffer.i(
                "HWID",
                if (next.enabled) "Updated HWID headers (enabled, id=${next.maskedHwid()})"
                else "Updated HWID headers (disabled)"
            )
        }
    }

    fun regenerateHwid() {
        safeLaunch {
            val fresh = prefsRepo.regenerateHwid()
            LiveLogBuffer.i("HWID", "Regenerated app-scoped HWID (${fresh.take(6)}…${fresh.takeLast(4)})")
            emitMessage(currentStrings().msgHwidRegenerated)
        }
    }

    fun migrateLocalDataToCloud() {
        val syncRepo = syncRepository ?: return
        if (_isMigratingLocal.value) return
        safeLaunch {
            _isMigratingLocal.value = true
            try {
                syncRepo.forcePushNow().getOrThrow()
                val uploadedNodes = localVault.currentSnapshot().profiles.size
                LiveLogBuffer.i("Sync", "Overwrote cloud backup with local vault ($uploadedNodes nodes)")
                emitMessage(String.format(currentStrings().msgLocalMigrated, uploadedNodes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LiveLogBuffer.e("Sync", "Cloud upload failed (local data kept): ${e.message}")
                emitMessage(e.localizedMessage ?: "Sync error")
            } finally {
                _isMigratingLocal.value = false
            }
        }
    }

    fun clearAllData() {
        safeLaunch {
            if (connectionState.value == ConnectionState.CONNECTED ||
                connectionState.value == ConnectionState.CONNECTING
            ) {
                HasuapVpnService.stop(appContext)
            }
            stopAndAwaitServicePicker()
            SingBoxCoreBridge.clearRuntimeCache(appContext)
            repository.clearAllUserData()
                .onSuccess {
                    prefsRepo.setSelectedProfileId(null)
                    emitMessage(
                        if (isCloudMode) currentStrings().msgCloudCleared
                        else currentStrings().msgLocalCleared
                    )
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Error clearing data") }
        }
    }

    fun toggleQuickSetupTile(
        tileId: QuickSetupTileId,
        onRequestVpnPermission: (Intent) -> Unit
    ) {
        when (tileId) {
            QuickSetupTileId.TLS_FRAGMENT -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(fragmentEnabled = !it.tlsConfig.fragmentEnabled)
                )
            }
            QuickSetupTileId.WARP_DETOUR -> {
                safeLaunch {
                    val cur = settings.value
                    val nonWarpServersExist = profiles.value.any { it.protocolEnum != ProtocolType.WARP }
                    val isPureWarpNow = cur.warpConfig.enabled && cur.warpConfig.modeEnum == WarpMode.DIRECT
                    val nextEnabled = !cur.warpConfig.enabled
                    val nextMode = when {
                        // In any non-WARP server selection, the WARP tile chains WARP additionally
                        // (PROXY_TO_WARP / WARP_TO_PROXY / WARP_IN_WARP) rather than replacing the server.
                        nonWarpServersExist && !isPureWarpNow && cur.warpConfig.modeEnum == WarpMode.DIRECT ->
                            WarpMode.PROXY_TO_WARP.key
                        nonWarpServersExist && !nextEnabled && cur.warpConfig.modeEnum == WarpMode.DIRECT ->
                            WarpMode.PROXY_TO_WARP.key
                        else -> cur.warpConfig.mode
                    }
                    val next = cur.copy(
                        activePreset = IncyPreset.CUSTOM.key,
                        warpConfig = cur.warpConfig.copy(
                            enabled = nextEnabled,
                            mode = nextMode
                        )
                    )
                    repository.saveTunnelSettings(next)
                    LiveLogBuffer.i(
                        "WARP",
                        "Quick tile WARP -> enabled=$nextEnabled, mode=${next.warpConfig.mode}"
                    )
                    if (connectionState.value == ConnectionState.CONNECTED) {
                        launchTunnelAfterPermission(
                            overrideSettings = next,
                            skipAutoProbe = true
                        )
                    }
                }
            }
            QuickSetupTileId.AD_BLOCK -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    routingFlags = it.routingFlags.copy(blockAds = !it.routingFlags.blockAds)
                )
            }
            QuickSetupTileId.BYPASS_LAN -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    routingFlags = it.routingFlags.copy(bypassLan = !it.routingFlags.bypassLan)
                )
            }
            QuickSetupTileId.BYPASS_REGION -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    routingFlags = it.routingFlags.copy(bypassRegion = !it.routingFlags.bypassRegion)
                )
            }
            QuickSetupTileId.BLOCK_QUIC -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    routingFlags = it.routingFlags.copy(blockQuic = !it.routingFlags.blockQuic)
                )
            }
            QuickSetupTileId.GLOBAL_PROXY -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    routingFlags = it.routingFlags.copy(globalProxy = !it.routingFlags.globalProxy)
                )
            }
            QuickSetupTileId.FAKE_IP -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    fakeIp = !it.fakeIp
                )
            }
            QuickSetupTileId.MUX -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(muxEnabled = !it.tlsConfig.muxEnabled)
                )
            }
            QuickSetupTileId.MIXED_CASE_SNI -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(mixedCaseSni = !it.tlsConfig.mixedCaseSni)
                )
            }
            QuickSetupTileId.RECORD_FRAGMENT -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(recordFragmentEnabled = !it.tlsConfig.recordFragmentEnabled)
                )
            }
            QuickSetupTileId.TLS_PADDING -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(paddingEnabled = !it.tlsConfig.paddingEnabled)
                )
            }
            QuickSetupTileId.ECH -> updateSettings {
                it.copy(
                    activePreset = IncyPreset.CUSTOM.key,
                    tlsConfig = it.tlsConfig.copy(echEnabled = !it.tlsConfig.echEnabled)
                )
            }
            QuickSetupTileId.TUNNEL_MODE -> {
                val nextMode = if (localPrefs.value.stealth.tunnelMode == TunnelMode.TUN) {
                    TunnelMode.PROXY
                } else {
                    TunnelMode.TUN
                }
                setTunnelMode(nextMode, onRequestVpnPermission)
            }
            QuickSetupTileId.DISCREET_NOTIF -> {
                updateStealthKeepAlive(
                    transform = { it.copy(discreetNotification = !it.discreetNotification) },
                    onRequestVpnPermission = onRequestVpnPermission
                )
            }
            QuickSetupTileId.VPN_TOGGLE -> {
                requestToggleConnection(onRequestVpnPermission)
            }
        }
    }

    fun toggleQuickTileById(
        tileId: String,
        onRequestVpnPermission: (Intent) -> Unit
    ) {
        val builtIn = QuickSetupTileId.fromId(tileId)
        if (builtIn != null) {
            toggleQuickSetupTile(builtIn, onRequestVpnPermission)
            return
        }
        val custom = localPrefs.value.customQuickTiles.firstOrNull { it.id == tileId } ?: return
        when (custom.actionType) {
            CustomQuickActionType.SWITCH_PROFILE -> {
                val targetProfile = profiles.value.firstOrNull { it.id == custom.targetValue }
                if (targetProfile != null) {
                    selectProfile(targetProfile)
                } else {
                    emitMessage(currentStrings().tilesCustomTargetMissing)
                }
            }
            CustomQuickActionType.APPLY_PRESET -> {
                val preset = IncyPreset.fromKey(custom.targetValue)
                applyIncyPreset(preset)
            }
            CustomQuickActionType.TOGGLE_RULE -> {
                val rule = routingRules.value.firstOrNull { it.id == custom.targetValue }
                if (rule != null) {
                    toggleRoutingRule(rule)
                } else {
                    emitMessage(currentStrings().tilesCustomTargetMissing)
                }
            }
            CustomQuickActionType.SET_SELECTION_MODE -> {
                val mode = SelectionMode.entries.firstOrNull { it.key == custom.targetValue }
                if (mode != null) {
                    setSelectionMode(mode)
                } else {
                    emitMessage(currentStrings().tilesCustomTargetMissing)
                }
            }
            CustomQuickActionType.SET_CORE_ENGINE -> {
                val engine = CoreEnginePreference.fromKey(custom.targetValue)
                setCoreEngine(engine)
            }
        }
    }

    fun saveQuickSetupTiles(ids: List<String>) {
        safeLaunch {
            val customIds = localPrefs.value.customQuickTiles.map { it.id }.toSet()
            prefsRepo.setQuickSetupTiles(TileOrderManager.sanitizeQuickSetupIds(ids, customIds))
        }
    }

    fun resetQuickSetupTiles() {
        safeLaunch {
            prefsRepo.setQuickSetupTiles(null)
            emitMessage(currentStrings().tilesResetDone)
        }
    }

    fun saveServiceTiles(ids: List<String>) {
        safeLaunch {
            val customIds = localPrefs.value.customServiceTiles.mapNotNull { it.toServiceTarget()?.id }.toSet()
            prefsRepo.setServiceCheckTiles(TileOrderManager.sanitizeServiceIds(ids, customIds))
        }
    }

    fun resetServiceTiles() {
        safeLaunch {
            prefsRepo.setServiceCheckTiles(null)
            emitMessage(currentStrings().tilesResetDone)
        }
    }

    fun saveCustomQuickTile(tile: CustomQuickTile, pinToActive: Boolean = true) {
        safeLaunch {
            prefsRepo.upsertCustomQuickTile(tile, pinToActive)
            emitMessage(currentStrings().tilesCustomSaved)
        }
    }

    fun saveCustomQuickRuleTile(
        existingTileId: String?,
        title: String,
        domainPattern: String,
        actionKey: String,
        iconKey: String,
        accentTertiary: Boolean
    ) {
        safeLaunch {
            val cleanPattern = domainPattern.trim().removePrefix("https://").removePrefix("http://")
                .substringBefore('/').trim()
            if (cleanPattern.isEmpty()) {
                emitMessage(currentStrings().msgValidationError)
                return@safeLaunch
            }
            val cleanTitle = title.trim().ifBlank { cleanPattern }.take(40)
            val rule = RoutingRule(
                label = cleanTitle,
                matchType = RuleMatchType.DOMAIN_SUFFIX.key,
                pattern = cleanPattern,
                action = actionKey,
                enabled = true
            )
            repository.addRoutingRule(rule)
                .onSuccess { ruleId ->
                    val tile = CustomQuickTile(
                        id = existingTileId ?: TileOrderManager.newCustomQuickId(),
                        title = cleanTitle,
                        actionType = CustomQuickActionType.TOGGLE_RULE,
                        targetValue = ruleId,
                        iconKey = iconKey,
                        accentTertiary = accentTertiary
                    )
                    prefsRepo.upsertCustomQuickTile(tile, pinToActive = existingTileId == null)
                    emitMessage(currentStrings().tilesCustomSaved)
                }
                .onFailure { err ->
                    emitMessage(err.localizedMessage ?: currentStrings().msgValidationError)
                }
        }
    }

    fun deleteCustomQuickTile(tileId: String) {
        safeLaunch {
            prefsRepo.deleteCustomQuickTile(tileId)
            emitMessage(currentStrings().tilesCustomDeleted)
        }
    }

    fun saveCustomServiceTile(tile: CustomServiceTile, pinToActive: Boolean = true) {
        safeLaunch {
            if (tile.toServiceTarget() == null) {
                emitMessage(currentStrings().servicePickerCustomInvalid)
                return@safeLaunch
            }
            prefsRepo.upsertCustomServiceTile(tile, pinToActive)
            emitMessage(currentStrings().tilesCustomSaved)
        }
    }

    fun deleteCustomServiceTile(tileId: String) {
        safeLaunch {
            prefsRepo.deleteCustomServiceTile(tileId)
            emitMessage(currentStrings().tilesCustomDeleted)
        }
    }

    fun clearLogs() = LiveLogBuffer.clear()

    override fun onCleared() {
        dropRecoveryJob?.cancel()
        applyMatchedJob?.cancel()
        tunnelLaunchJob?.cancel()
        servicePickerJob?.cancel()
        serviceCheckJob?.cancel()
        activePingJob?.cancel()
        super.onCleared()
    }
}
