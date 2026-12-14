package com.example.vpn

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.core.HiddifyNodeHealthTracker
import com.example.core.LatencyProber
import com.example.core.LiveLogBuffer
import com.example.core.ServiceServerMatcher
import com.example.core.SingBoxConfigCompiler
import com.example.core.WarpClient
import com.example.core.XrayConfigCompiler
import com.example.data.FirestoreRepository
import com.example.data.HasuapDataRepository
import com.example.data.LocalAppPrefs
import com.example.data.LocalVaultRepository
import com.example.data.PreferencesRepository
import com.example.data.TunnelMode
import com.example.i18n.stringsFor
import com.example.model.AutoSelectStrategy
import com.example.model.ConnectionState
import com.example.model.Ipv6Mode
import com.example.model.ProtocolType
import com.example.model.RoutingRule
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Android System Quick Settings tile ("Быстрые настройки") for one-tap VPN connect / disconnect.
 * Keeps its state synchronized with [HasuapVpnService] and supports cold-starting the tunnel
 * directly from the notification shade when VPN permission has already been granted.
 */
class HasuapQuickSettingsTileService : TileService() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        LiveLogBuffer.e("QSTile", "Quick Settings tile error: ${throwable.message}")
    }

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var stateObserveJob: Job? = null
    private var toggleJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        updateTileVisuals()
        stateObserveJob?.cancel()
        stateObserveJob = tileScope.launch {
            HasuapVpnService.connectionState.collect {
                updateTileVisuals()
            }
        }
    }

    override fun onStopListening() {
        stateObserveJob?.cancel()
        stateObserveJob = null
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTileVisuals()
    }

    override fun onDestroy() {
        stateObserveJob?.cancel()
        toggleJob?.cancel()
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val runAction = { handleTileClick() }
        if (isLocked) {
            runCatching { unlockAndRun(runAction) }
                .onFailure { runAction() }
        } else {
            runAction()
        }
    }

    private fun handleTileClick() {
        val state = HasuapVpnService.connectionState.value
        if (state == ConnectionState.CONNECTED ||
            state == ConnectionState.CONNECTING ||
            state == ConnectionState.TESTING
        ) {
            HasuapVpnService.stop(applicationContext)
            updateTileVisuals()
            return
        }

        if (toggleJob?.isActive == true) return
        toggleJob = tileScope.launch {
            startTunnelFromTile()
        }
    }

    private suspend fun startTunnelFromTile() {
        val appCtx = applicationContext
        var startedService = false
        try {
            val prefsRepo = PreferencesRepository(appCtx)
            val localPrefs = withTimeoutOrNull(1500L) { prefsRepo.prefs.first() } ?: LocalAppPrefs()
            val stealth = localPrefs.stealth

            if (stealth.tunnelMode == TunnelMode.TUN) {
                val prepareIntent = runCatching { VpnService.prepare(appCtx) }.getOrNull()
                if (prepareIntent != null) {
                    openMainActivityForTile(requestConnect = true)
                    return
                }
            }

            val localVault = LocalVaultRepository(appCtx)
            val useCloud = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
            val cloudRepo: HasuapDataRepository? = if (useCloud) {
                runCatching { FirestoreRepository(appCtx) }.getOrNull()
            } else {
                null
            }
            val repo: HasuapDataRepository = cloudRepo ?: localVault

            val snapshot = localVault.currentSnapshot()
            var cfg: TunnelSettings = if (cloudRepo != null) {
                withTimeoutOrNull(2500L) { cloudRepo.observeTunnelSettings().first() } ?: snapshot.settings
            } else {
                snapshot.settings
            }
            var nodeList: List<VpnProfile> = if (cloudRepo != null) {
                withTimeoutOrNull(2500L) { cloudRepo.observeProfiles().first() } ?: snapshot.profiles
            } else {
                snapshot.profiles
            }
            val rules: List<RoutingRule> = if (cloudRepo != null) {
                withTimeoutOrNull(2500L) { cloudRepo.observeRoutingRules().first() } ?: snapshot.routingRules
            } else {
                snapshot.routingRules
            }

            val hasWarpDirect = cfg.warpConfig.enabled && cfg.warpConfig.modeEnum == WarpMode.DIRECT
            if (nodeList.isEmpty() && !hasWarpDirect) {
                openMainActivityForTile(requestConnect = false)
                return
            }

            HasuapVpnService.setTestingState()
            updateTileVisuals()

            if (cfg.warpConfig.enabled && !cfg.warpConfig.hasCredentials) {
                val proxyCandidates = nodeList.filter {
                    it.id.isNotBlank() &&
                        it.address.isNotBlank() &&
                        it.port in 1..65535 &&
                        it.protocolEnum != ProtocolType.WARP
                }
                val regResult = if (proxyCandidates.isNotEmpty()) {
                    ServiceServerMatcher.withTemporaryProxy(
                        context = appCtx,
                        candidates = proxyCandidates,
                        settings = cfg,
                        activeProfileId = localPrefs.selectedProfileId
                    ) { port, _ ->
                        WarpClient.registerAccount(cfg.warpConfig, proxyPort = port)
                    } ?: WarpClient.registerAccount(cfg.warpConfig, proxyPort = null)
                } else {
                    WarpClient.registerAccount(cfg.warpConfig, proxyPort = null)
                }

                var abort = false
                regResult.onSuccess { updatedWarp ->
                    cfg = cfg.copy(warpConfig = updatedWarp)
                    repo.saveTunnelSettings(cfg)
                }.onFailure { err ->
                    LiveLogBuffer.e("QSTile", "WARP registration failed: ${err.message}")
                    if (hasWarpDirect) {
                        HasuapVpnService.resetToDisconnected()
                        updateTileVisuals()
                        abort = true
                    } else {
                        cfg = cfg.copy(warpConfig = cfg.warpConfig.copy(enabled = false))
                    }
                }
                if (abort) return
            }

            if (!hasWarpDirect && HiddifyNodeHealthTracker.needsFreshProbe(nodeList, cfg)) {
                if (cfg.autoSelectConfig.strategyEnum == AutoSelectStrategy.MAX_SPEED &&
                    cfg.autoSelectConfig.realProxyUrlTest
                ) {
                    val measuredSpeeds = LatencyProber.measureAllSpeeds(appCtx, nodeList, cfg)
                    if (measuredSpeeds.isNotEmpty()) {
                        repo.updateProfileSpeedsBatch(measuredSpeeds)
                        nodeList = nodeList.map { p ->
                            val res = measuredSpeeds[p.id] ?: return@map p
                            p.copy(
                                lastPingMs = if (res.pingMs != LatencyProber.PING_UNTESTED) res.pingMs else p.lastPingMs,
                                lastSpeedKbps = if (res.speedKbps != LatencyProber.SPEED_UNTESTED) res.speedKbps else p.lastSpeedKbps
                            )
                        }
                    }
                } else {
                    val measured = LatencyProber.measureAllHiddify(appCtx, nodeList, cfg)
                    if (measured.isNotEmpty()) {
                        repo.updateProfilePingsBatch(measured)
                        nodeList = nodeList.map { p -> p.copy(lastPingMs = measured[p.id] ?: p.lastPingMs) }
                    }
                }
            }

            val selectedId = localPrefs.selectedProfileId
            val chosen = LatencyProber.selectBestNode(
                profiles = nodeList,
                settings = cfg,
                currentSelectedId = selectedId
            )
            if (chosen != null && chosen.id != selectedId) {
                prefsRepo.setSelectedProfileId(chosen.id)
            }

            val strings = stringsFor(localPrefs.language)
            val label = when {
                hasWarpDirect -> "Cloudflare WARP (${cfg.warpConfig.endpoint})"
                chosen != null -> {
                    val modePrefix = when (cfg.selectionModeEnum) {
                        SelectionMode.URLTEST -> "${strings.modeAutoShort} • "
                        SelectionMode.FALLBACK -> "${strings.modeFallback} • "
                        SelectionMode.MANUAL -> ""
                    }
                    "$modePrefix${chosen.name}"
                }
                else -> "Hasuap"
            }

            val effectiveSelectedId = chosen?.id ?: selectedId
            val enginePref = localPrefs.coreEngine
            val xrayBridge = if (XrayCoreBridge.isAvailable(appCtx)) {
                XrayConfigCompiler.compileBridge(
                    profiles = nodeList,
                    selectedProfileId = effectiveSelectedId,
                    settings = cfg,
                    preference = enginePref
                )
            } else {
                null
            }
            val xrayPorts = xrayBridge?.portByProfileId ?: emptyMap()

            val includeTun = stealth.tunnelMode == TunnelMode.TUN
            val cachedRuleSets = SingBoxConfigCompiler.findCachedRuleSets(appCtx)
            val compiled = SingBoxConfigCompiler.compile(
                profiles = nodeList,
                selectedProfileId = effectiveSelectedId,
                settings = cfg,
                rules = rules,
                selfPackageName = appCtx.packageName,
                includeRemoteRuleSets = false,
                localRuleSetPaths = cachedRuleSets,
                includeTunInbound = includeTun,
                includeMixedInbound = true,
                mixedListenAddress = stealth.listenAddress,
                mixedPort = stealth.sanitizedPort,
                xraySocksPortsByProfileId = xrayPorts
            )
            val fallbackCompiled = SingBoxConfigCompiler.compile(
                profiles = nodeList,
                selectedProfileId = effectiveSelectedId,
                settings = cfg,
                rules = rules,
                selfPackageName = appCtx.packageName,
                includeRemoteRuleSets = false,
                localRuleSetPaths = emptyMap(),
                includeTunInbound = includeTun,
                includeMixedInbound = !includeTun,
                mixedListenAddress = "127.0.0.1",
                mixedPort = stealth.sanitizedPort,
                overrideTunStack = if (includeTun) "gvisor" else null,
                xraySocksPortsByProfileId = xrayPorts,
                enableCacheFile = false
            )

            val enableIpv6 = cfg.ipv6ModeEnum != Ipv6Mode.DISABLE && cfg.ipv6ModeEnum != Ipv6Mode.IPV4_ONLY
            HasuapVpnService.start(
                context = appCtx,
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
            if (!startedService && HasuapVpnService.connectionState.value == ConnectionState.TESTING) {
                HasuapVpnService.resetToDisconnected()
            }
            throw ce
        } catch (t: Throwable) {
            LiveLogBuffer.e("QSTile", "Failed to start tunnel from Quick Settings: ${t.message}")
            if (!startedService) {
                HasuapVpnService.resetToDisconnected()
            }
        } finally {
            updateTileVisuals()
        }
    }

    private fun openMainActivityForTile(requestConnect: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (requestConnect) {
                putExtra(EXTRA_CONNECT_FROM_TILE, true)
            }
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    4103,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }.onFailure {
            runCatching { startActivity(intent) }
        }
    }

    private fun updateTileVisuals() {
        val tile = qsTile ?: return
        val state = HasuapVpnService.connectionState.value
        val activeNode = HasuapVpnService.activeNodeLabel.value
        val tunnelMode = HasuapVpnService.activeTunnelMode.value

        tile.label = getString(R.string.qs_tile_label)
        tile.state = when (state) {
            ConnectionState.CONNECTED,
            ConnectionState.CONNECTING,
            ConnectionState.TESTING -> Tile.STATE_ACTIVE
            ConnectionState.DISCONNECTED,
            ConnectionState.ERROR -> Tile.STATE_INACTIVE
        }
        val subtitleText = when (state) {
            ConnectionState.CONNECTED -> activeNode.ifBlank {
                if (tunnelMode == TunnelMode.PROXY) getString(R.string.qs_tile_proxy)
                else getString(R.string.qs_tile_connected)
            }
            ConnectionState.CONNECTING, ConnectionState.TESTING -> getString(R.string.qs_tile_connecting)
            ConnectionState.ERROR -> getString(R.string.qs_tile_error)
            ConnectionState.DISCONNECTED -> getString(R.string.qs_tile_disconnected)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleText
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = subtitleText
        }
        runCatching {
            tile.icon = Icon.createWithResource(this, R.drawable.ic_vpn_notification)
            tile.updateTile()
        }
    }

    enum class TileAddOutcome {
        ADDED,
        ALREADY_ADDED,
        DECLINED,
        UNAVAILABLE
    }

    companion object {
        const val EXTRA_CONNECT_FROM_TILE = "com.example.extra.CONNECT_FROM_TILE"

        fun requestTileUpdate(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                requestListeningState(
                    appCtx,
                    ComponentName(appCtx, HasuapQuickSettingsTileService::class.java)
                )
            }
        }

        fun requestAddSystemTile(
            context: Context,
            onResult: (TileAddOutcome) -> Unit
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                onResult(TileAddOutcome.UNAVAILABLE)
                return
            }
            val appCtx = context.applicationContext
            val sbm = runCatching {
                appCtx.getSystemService(StatusBarManager::class.java)
            }.getOrNull()
            if (sbm == null) {
                onResult(TileAddOutcome.UNAVAILABLE)
                return
            }
            runCatching {
                sbm.requestAddTileService(
                    ComponentName(appCtx, HasuapQuickSettingsTileService::class.java),
                    appCtx.getString(R.string.qs_tile_label),
                    Icon.createWithResource(appCtx, R.drawable.ic_vpn_notification),
                    appCtx.mainExecutor
                ) { resultCode ->
                    val outcome = when (resultCode) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> TileAddOutcome.ADDED
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> TileAddOutcome.ALREADY_ADDED
                        else -> TileAddOutcome.DECLINED
                    }
                    onResult(outcome)
                }
            }.onFailure {
                onResult(TileAddOutcome.UNAVAILABLE)
            }
        }
    }
}
