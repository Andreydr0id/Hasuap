package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.Process
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.LiveLogBuffer
import com.example.core.SingBoxConfigCompiler
import com.example.data.StealthKeepAliveConfig
import com.example.data.TunnelMode
import com.example.model.ConnectionState
import com.example.model.CoreEngineStatus
import com.example.model.SplitTunnelMode
import com.example.model.TrafficSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

class HasuapVpnService : VpnService() {

    private val scopeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        val msg = throwable.message?.take(220) ?: throwable.javaClass.simpleName
        LiveLogBuffer.e("VpnService", "Service coroutine error: $msg")
        _lastError.value = msg
        if (_connectionState.value != ConnectionState.CONNECTED) {
            _connectionState.value = ConnectionState.ERROR
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + scopeExceptionHandler)
    private val connectGeneration = AtomicLong(0L)
    private val tunLock = Any()
    private val netLock = Any()

    @Volatile
    private var platformInterface: AndroidPlatformInterface? = null
    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null
    @Volatile
    private var tunnelJob: Job? = null
    @Volatile
    private var statsJob: Job? = null
    @Volatile
    private var ruleSetSyncJob: Job? = null
    @Volatile
    private var watchdogJob: Job? = null
    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

    private val watchdogTrigger = Channel<Unit>(Channel.CONFLATED)
    private val dropEvaluator = ConnectionDropEvaluator()
    private val activePhysicalNetworks = HashSet<String>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var physicalNetworkUp: Boolean = true

    @Volatile
    private var connectedAtMs: Long = 0L

    @Volatile
    private var lastSecondRxBytes: Long = 0L

    @Volatile
    private var lastMixedReady: Boolean = false

    @Volatile
    private var currentNodeName: String = "Auto"

    @Volatile
    private var currentMtu: Int = 1400

    @Volatile
    private var currentTunnelMode: TunnelMode = TunnelMode.TUN

    @Volatile
    private var currentMixedPort: Int = SingBoxConfigCompiler.LOCAL_MIXED_PORT

    @Volatile
    private var currentAllowLan: Boolean = false

    @Volatile
    private var currentDiscreetNotification: Boolean = false

    @Volatile
    private var currentHoldWakeLock: Boolean = false

    @Volatile
    private var currentKeepAliveOnSwipe: Boolean = true

    @Volatile
    private var currentMemoryLimit: Boolean = true

    @Volatile
    private var currentRootGlobalProxy: Boolean = false

    @Volatile
    private var currentRootOomProtect: Boolean = false

    @Volatile
    private var currentAutoDetectDrop: Boolean = true

    @Volatile
    private var currentAutoReconnectOnDrop: Boolean = true

    @Volatile
    private var currentDropCheckIntervalSec: Int = StealthKeepAliveConfig.DEFAULT_DROP_CHECK_SEC

    @Volatile
    private var currentProbeEndpoint: String = DEFAULT_PROBE_ENDPOINT

    @Volatile
    private var appliedRootGlobalProxy: Boolean = false

    @Volatile
    private var lastConfigJson: String = ""

    @Volatile
    private var lastFallbackConfigJson: String = ""

    @Volatile
    private var lastSplitMode: SplitTunnelMode = SplitTunnelMode.ALL

    @Volatile
    private var lastRuleSetSpecs: List<Pair<String, String>> = emptyList()

    @Volatile
    private var lastXrayConfigJson: String = ""

    @Volatile
    private var lastXrayReadyPort: Int = 0

    @Volatile
    private var lastXrayNodeCount: Int = 0

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
        registerPhysicalNetworkMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == null) {
            // Avoid ForegroundServiceDidNotStartInTimeException if OS delivers a null intent
            ensureNotificationChannels()
            promoteToForeground(currentNodeName, _coreStatus.value)
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            runCatching { stopSelf(startId) }
            return START_NOT_STICKY
        }
        when (action) {
            ACTION_DISCONNECT -> {
                stopTunnelAsync()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_RUNTIME_OPTIONS -> {
                val discreet = intent.getBooleanExtra(EXTRA_DISCREET_NOTIFICATION, currentDiscreetNotification)
                val holdWl = intent.getBooleanExtra(EXTRA_HOLD_WAKELOCK, currentHoldWakeLock)
                val keepSwipe = intent.getBooleanExtra(EXTRA_KEEP_ALIVE_ON_SWIPE, currentKeepAliveOnSwipe)
                val memLimit = intent.getBooleanExtra(EXTRA_MEMORY_LIMIT, currentMemoryLimit)
                val rootProxy = intent.getBooleanExtra(EXTRA_ROOT_GLOBAL_PROXY, currentRootGlobalProxy)
                val rootOom = intent.getBooleanExtra(EXTRA_ROOT_OOM_PROTECT, currentRootOomProtect)
                val autoDetect = intent.getBooleanExtra(EXTRA_AUTO_DETECT_DROP, currentAutoDetectDrop)
                val autoReconnect = intent.getBooleanExtra(EXTRA_AUTO_RECONNECT_ON_DROP, currentAutoReconnectOnDrop)
                val dropSec = intent.getIntExtra(EXTRA_DROP_CHECK_INTERVAL_SEC, currentDropCheckIntervalSec)
                    .coerceIn(StealthKeepAliveConfig.MIN_DROP_CHECK_SEC, StealthKeepAliveConfig.MAX_DROP_CHECK_SEC)

                val prevRootProxy = currentRootGlobalProxy
                val watchdogConfigChanged = currentAutoDetectDrop != autoDetect ||
                    currentDropCheckIntervalSec != dropSec
                currentDiscreetNotification = discreet
                currentHoldWakeLock = holdWl
                currentKeepAliveOnSwipe = keepSwipe
                currentMemoryLimit = memLimit
                currentRootGlobalProxy = rootProxy
                currentRootOomProtect = rootOom
                currentAutoDetectDrop = autoDetect
                currentAutoReconnectOnDrop = autoReconnect
                currentDropCheckIntervalSec = dropSec

                SingBoxCoreBridge.applyMemoryLimit(memLimit)
                if (_connectionState.value == ConnectionState.CONNECTED ||
                    _connectionState.value == ConnectionState.CONNECTING
                ) {
                    syncWakeLock(holdWl)
                    ensureNotificationChannels()
                    promoteToForeground(currentNodeName, _coreStatus.value)
                    if (_connectionState.value == ConnectionState.CONNECTED) {
                        if (watchdogConfigChanged) {
                            if (autoDetect) {
                                startWatchdogLoop(connectGeneration.get())
                            } else {
                                watchdogJob?.cancel()
                                watchdogJob = null
                                _healthState.value = TunnelHealthState.IDLE
                            }
                        }
                        serviceScope.launch {
                            if (rootProxy && !prevRootProxy && currentTunnelMode == TunnelMode.PROXY) {
                                val res = RootSystemHelper.applyGlobalHttpProxyBlocking(currentMixedPort)
                                if (res.success) appliedRootGlobalProxy = true
                            } else if (!rootProxy && appliedRootGlobalProxy) {
                                RootSystemHelper.clearGlobalHttpProxyBlocking()
                                appliedRootGlobalProxy = false
                            }
                            if (rootOom) {
                                RootSystemHelper.applyOomProtectBlocking(
                                    appPid = Process.myPid(),
                                    xrayPid = XrayCoreBridge.currentPid()
                                )
                            }
                        }
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val nodeName = intent.getStringExtra(EXTRA_NODE_NAME).orEmpty().ifBlank { "Auto" }
                val configJson = readConfigFromIntent(intent, EXTRA_CONFIG_PATH, EXTRA_CONFIG_JSON)
                val fallbackJson = readConfigFromIntent(intent, EXTRA_FALLBACK_CONFIG_PATH, EXTRA_FALLBACK_CONFIG_JSON)
                val mtu = intent.getIntExtra(EXTRA_MTU, 1400).coerceIn(1200, 9000)
                val splitMode = SplitTunnelMode.fromKey(intent.getStringExtra(EXTRA_SPLIT_MODE))
                val ruleSetSpecs = intent.getStringArrayListExtra(EXTRA_RULESET_SPECS)
                    .orEmpty()
                    .mapNotNull { entry ->
                        val sep = entry.indexOf('|')
                        if (sep > 0 && sep < entry.lastIndex) {
                            entry.substring(0, sep) to entry.substring(sep + 1)
                        } else {
                            null
                        }
                    }

                val xrayConfigJson = readConfigFromIntent(intent, EXTRA_XRAY_CONFIG_PATH, EXTRA_XRAY_CONFIG_JSON)
                val xrayReadyPort = intent.getIntExtra(EXTRA_XRAY_READY_PORT, 0)
                val xrayNodeCount = intent.getIntExtra(EXTRA_XRAY_NODE_COUNT, 0)

                val tunnelMode = TunnelMode.fromKey(intent.getStringExtra(EXTRA_TUNNEL_MODE))
                val mixedPort = intent.getIntExtra(EXTRA_MIXED_PORT, SingBoxConfigCompiler.LOCAL_MIXED_PORT)
                    .coerceIn(StealthKeepAliveConfig.MIN_PROXY_PORT, StealthKeepAliveConfig.MAX_PROXY_PORT)
                val allowLan = intent.getBooleanExtra(EXTRA_ALLOW_LAN, false)
                val discreetNotification = intent.getBooleanExtra(EXTRA_DISCREET_NOTIFICATION, false)
                val holdWakeLock = intent.getBooleanExtra(EXTRA_HOLD_WAKELOCK, false)
                val keepAliveOnSwipe = intent.getBooleanExtra(EXTRA_KEEP_ALIVE_ON_SWIPE, true)
                val memoryLimit = intent.getBooleanExtra(EXTRA_MEMORY_LIMIT, true)
                val rootGlobalProxy = intent.getBooleanExtra(EXTRA_ROOT_GLOBAL_PROXY, false)
                val rootOomProtect = intent.getBooleanExtra(EXTRA_ROOT_OOM_PROTECT, false)
                val autoDetectDrop = intent.getBooleanExtra(EXTRA_AUTO_DETECT_DROP, true)
                val autoReconnectOnDrop = intent.getBooleanExtra(EXTRA_AUTO_RECONNECT_ON_DROP, true)
                val dropIntervalSec = intent.getIntExtra(EXTRA_DROP_CHECK_INTERVAL_SEC, StealthKeepAliveConfig.DEFAULT_DROP_CHECK_SEC)
                    .coerceIn(StealthKeepAliveConfig.MIN_DROP_CHECK_SEC, StealthKeepAliveConfig.MAX_DROP_CHECK_SEC)
                val probeEndpoint = intent.getStringExtra(EXTRA_PROBE_ENDPOINT).orEmpty()
                    .trim()
                    .ifBlank { DEFAULT_PROBE_ENDPOINT }
                val tagMap = intent.getStringArrayListExtra(EXTRA_TAG_ID_SPECS)
                    .orEmpty()
                    .mapNotNull { entry ->
                        val sep = entry.indexOf('|')
                        if (sep > 0 && sep < entry.lastIndex) {
                            entry.substring(0, sep) to entry.substring(sep + 1)
                        } else {
                            null
                        }
                    }
                    .toMap()
                SingBoxCoreBridge.setProfileTagMapping(tagMap)

                currentNodeName = nodeName
                currentMtu = mtu
                currentTunnelMode = tunnelMode
                currentMixedPort = mixedPort
                currentAllowLan = allowLan
                currentDiscreetNotification = discreetNotification
                currentHoldWakeLock = holdWakeLock
                currentKeepAliveOnSwipe = keepAliveOnSwipe
                currentMemoryLimit = memoryLimit
                currentRootGlobalProxy = rootGlobalProxy
                currentRootOomProtect = rootOomProtect
                currentAutoDetectDrop = autoDetectDrop
                currentAutoReconnectOnDrop = autoReconnectOnDrop
                currentDropCheckIntervalSec = dropIntervalSec
                currentProbeEndpoint = probeEndpoint

                lastConfigJson = configJson
                lastFallbackConfigJson = fallbackJson
                lastSplitMode = splitMode
                lastRuleSetSpecs = ruleSetSpecs
                lastXrayConfigJson = xrayConfigJson
                lastXrayReadyPort = xrayReadyPort
                lastXrayNodeCount = xrayNodeCount

                SingBoxCoreBridge.applyMemoryLimit(memoryLimit)

                val engineStatus = SingBoxCoreBridge.detectStatus()
                _coreStatus.value = engineStatus
                _activeTunnelMode.value = tunnelMode
                _activeMixedPort.value = mixedPort
                _healthState.value = TunnelHealthState.IDLE
                _lastError.value = null
                _connectionState.value = ConnectionState.CONNECTING
                _activeNodeLabel.value = nodeName
                HasuapQuickSettingsTileService.requestTileUpdate(applicationContext)

                ensureNotificationChannels()
                if (!promoteToForeground(nodeName, engineStatus)) {
                    _lastError.value = "Foreground service start blocked by system"
                    _connectionState.value = ConnectionState.ERROR
                    HasuapQuickSettingsTileService.requestTileUpdate(applicationContext)
                    runCatching { stopSelf(startId) }
                    return START_NOT_STICKY
                }
                startTunnelAsync(
                    nodeName = nodeName,
                    configJson = configJson,
                    fallbackConfigJson = fallbackJson,
                    mtu = mtu,
                    splitMode = splitMode,
                    ruleSetSpecs = ruleSetSpecs,
                    xrayConfigJson = xrayConfigJson,
                    xrayReadyPort = xrayReadyPort,
                    xrayNodeCount = xrayNodeCount,
                    tunnelMode = tunnelMode,
                    mixedPort = mixedPort,
                    forceFreshCore = true
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground(nodeName: String, engineStatus: CoreEngineStatus): Boolean {
        return runCatching {
            val notification = buildNotification(nodeName, engineStatus)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.onFailure { err ->
            LiveLogBuffer.e("VpnService", "promoteToForeground failed: ${err.message}")
        }.getOrDefault(false)
    }

    private fun syncWakeLock(shouldHold: Boolean) {
        if (shouldHold) {
            val existing = wakeLock
            if (existing?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            runCatching {
                val wl = existing ?: pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "hasuap:tunnel_keepalive"
                ).apply { setReferenceCounted(false) }
                wl.acquire()
                wakeLock = wl
                LiveLogBuffer.d("KeepAlive", "Acquired partial CPU WakeLock")
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        val wl = wakeLock ?: return
        wakeLock = null
        runCatching {
            if (wl.isHeld) {
                wl.release()
                LiveLogBuffer.d("KeepAlive", "Released partial CPU WakeLock")
            }
        }
    }

    private fun createPlatformInterface(): AndroidPlatformInterface =
        AndroidPlatformInterface(
            vpnService = this@HasuapVpnService,
            sessionLabelProvider = { currentNodeName },
            fallbackMtuProvider = { currentMtu },
            tunEnabledProvider = { currentTunnelMode == TunnelMode.TUN },
            discreetSessionProvider = { currentDiscreetNotification },
            onTunOpened = { newPfd ->
                synchronized(tunLock) {
                    val old = tunInterface
                    tunInterface = newPfd
                    if (old != null) {
                        if (old.fd == newPfd.fd) {
                            // Detach stale Java wrapper so GC finalization cannot close the reused kernel fd.
                            runCatching { old.detachFd() }
                        } else {
                            runCatching { old.close() }
                        }
                    }
                }
            }
        )

    private fun resetCoreAndPlatform(stopXray: Boolean = true) {
        SingBoxCoreBridge.stopCore()
        if (stopXray) {
            XrayCoreBridge.stop()
            _xrayActive.value = false
        }
        _mixedProxyActive.value = false
        synchronized(tunLock) {
            runCatching { tunInterface?.close() }
            tunInterface = null
        }
        platformInterface?.shutdown()
        platformInterface = null
    }

    private fun startTunnelAsync(
        nodeName: String,
        configJson: String,
        fallbackConfigJson: String,
        mtu: Int,
        splitMode: SplitTunnelMode,
        ruleSetSpecs: List<Pair<String, String>>,
        xrayConfigJson: String,
        xrayReadyPort: Int,
        xrayNodeCount: Int,
        tunnelMode: TunnelMode = currentTunnelMode,
        mixedPort: Int = currentMixedPort,
        forceFreshCore: Boolean = false
    ) {
        val gen = connectGeneration.incrementAndGet()
        val previousJob = tunnelJob
        ruleSetSyncJob?.cancel()
        ruleSetSyncJob = null
        watchdogJob?.cancel()
        watchdogJob = null

        tunnelJob = serviceScope.launch {
            previousJob?.join()
            if (gen != connectGeneration.get()) return@launch

            LiveLogBuffer.i(
                "VpnService",
                "Starting Hasuap ${tunnelMode.key.uppercase()} for [$nodeName] (port=$mixedPort, MTU=$mtu, split=${splitMode.key})"
            )

            if (configJson.isBlank()) {
                failTunnel("Empty sing-box configuration", gen)
                return@launch
            }

            val engineStatus = SingBoxCoreBridge.detectStatus()
            _coreStatus.value = engineStatus
            if (engineStatus != CoreEngineStatus.NATIVE_LIBBOX) {
                failTunnel("Native sing-box core unavailable on this device ABI", gen)
                return@launch
            }

            // Always tear down active TUN / CommandServer cleanly before starting a fresh session
            // to avoid in-place libbox reload panics, fd races, or bbolt cache.db corruption.
            if (forceFreshCore || (tunnelMode == TunnelMode.PROXY && tunInterface != null)) {
                resetCoreAndPlatform(stopXray = true)
                if (tunnelMode == TunnelMode.TUN && appliedRootGlobalProxy) {
                    RootSystemHelper.clearGlobalHttpProxyBlocking()
                    appliedRootGlobalProxy = false
                }
            }

            // Launch or stop companion native Xray-core subprocess BEFORE sing-box opens TUN/proxy
            if (xrayConfigJson.isNotBlank() && xrayReadyPort in 1..65535) {
                val xrayResult = XrayCoreBridge.start(
                    context = this@HasuapVpnService,
                    configJson = xrayConfigJson,
                    readyPort = xrayReadyPort,
                    nodeCount = xrayNodeCount.coerceAtLeast(1)
                )
                if (xrayResult.isFailure) {
                    val errMsg = xrayResult.exceptionOrNull()?.message ?: "Xray-core failed to start"
                    failTunnel(errMsg, gen)
                    return@launch
                }
                _xrayActive.value = true
            } else {
                XrayCoreBridge.stop()
                _xrayActive.value = false
            }

            if (gen != connectGeneration.get()) return@launch

            val pInterface = platformInterface ?: createPlatformInterface().also { platformInterface = it }

            var usedFallback = false
            var startResult = SingBoxCoreBridge.startOrReload(
                context = this@HasuapVpnService,
                configJson = configJson,
                platformInterface = pInterface,
                onServiceStop = { stopTunnelAsync() },
                onServiceReload = {
                    val cfg = lastConfigJson
                    if (cfg.isNotBlank() && _connectionState.value == ConnectionState.CONNECTED) {
                        startTunnelAsync(
                            nodeName = currentNodeName,
                            configJson = cfg,
                            fallbackConfigJson = lastFallbackConfigJson,
                            mtu = currentMtu,
                            splitMode = splitMode,
                            ruleSetSpecs = lastRuleSetSpecs,
                            xrayConfigJson = lastXrayConfigJson,
                            xrayReadyPort = lastXrayReadyPort,
                            xrayNodeCount = lastXrayNodeCount,
                            tunnelMode = currentTunnelMode,
                            mixedPort = currentMixedPort,
                            forceFreshCore = true
                        )
                    }
                },
                forceFresh = forceFreshCore
            )

            if (gen != connectGeneration.get()) return@launch

            // If primary startup failed (e.g. corrupt cached rule-set, busy local port 2080,
            // or system/mixed TUN stack issue on Android 14-16), tear down completely and retry
            // on a fresh CommandServer + PlatformInterface using the minimal gvisor offline config.
            if (startResult.isFailure &&
                fallbackConfigJson.isNotBlank() &&
                fallbackConfigJson != configJson
            ) {
                val primaryErr = startResult.exceptionOrNull()?.message.orEmpty()
                val looksLikeRuleSetFailure = primaryErr.contains("rule-set", ignoreCase = true) ||
                    primaryErr.contains("rule_set", ignoreCase = true) ||
                    primaryErr.contains("geosite", ignoreCase = true) ||
                    primaryErr.contains("geoip", ignoreCase = true) ||
                    primaryErr.contains(".srs", ignoreCase = true) ||
                    primaryErr.contains("github", ignoreCase = true)
                if (looksLikeRuleSetFailure) {
                    SingBoxConfigCompiler.clearCachedRuleSets(this@HasuapVpnService)
                }

                LiveLogBuffer.w(
                    "VpnService",
                    "Primary startup failed ($primaryErr); resetting core and retrying with offline gvisor fallback"
                )
                resetCoreAndPlatform(stopXray = false)
                SingBoxCoreBridge.clearCacheFiles(this@HasuapVpnService)
                if (gen != connectGeneration.get()) return@launch

                val freshPlatform = createPlatformInterface().also { platformInterface = it }
                usedFallback = true
                startResult = SingBoxCoreBridge.startOrReload(
                    context = this@HasuapVpnService,
                    configJson = fallbackConfigJson,
                    platformInterface = freshPlatform,
                    onServiceStop = { stopTunnelAsync() },
                    onServiceReload = {},
                    forceFresh = true
                )
            }

            if (gen != connectGeneration.get()) return@launch

            startResult.onSuccess {
                val mixedReady = (tunnelMode == TunnelMode.PROXY) || !usedFallback
                lastMixedReady = mixedReady
                connectedAtMs = System.currentTimeMillis()
                dropEvaluator.resetSession()
                _mixedProxyActive.value = mixedReady
                _activeTunnelMode.value = tunnelMode
                _activeMixedPort.value = mixedPort
                _connectionState.value = ConnectionState.CONNECTED
                _healthState.value = if (currentAutoDetectDrop) TunnelHealthState.HEALTHY else TunnelHealthState.IDLE
                _lastError.value = null
                HasuapQuickSettingsTileService.requestTileUpdate(applicationContext)

                syncWakeLock(currentHoldWakeLock)
                if (currentRootGlobalProxy && tunnelMode == TunnelMode.PROXY) {
                    val res = RootSystemHelper.applyGlobalHttpProxyBlocking(mixedPort)
                    appliedRootGlobalProxy = res.success
                } else if (appliedRootGlobalProxy) {
                    RootSystemHelper.clearGlobalHttpProxyBlocking()
                    appliedRootGlobalProxy = false
                }
                if (currentRootOomProtect) {
                    RootSystemHelper.applyOomProtectBlocking(
                        appPid = Process.myPid(),
                        xrayPid = XrayCoreBridge.currentPid()
                    )
                }

                val coreTag = if (_xrayActive.value) "sing-box + Xray-core" else "sing-box"
                val detail = if (tunnelMode == TunnelMode.PROXY) {
                    val host = if (currentAllowLan) "0.0.0.0" else "127.0.0.1"
                    "proxy=$host:$mixedPort, no-TUN"
                } else {
                    "tunFd=${tunInterface?.fd ?: -1}${if (usedFallback) ", fallback=gvisor" else ", mixed=$mixedPort"}"
                }
                LiveLogBuffer.i("VpnService", "$coreTag connected [$nodeName] ($detail)")
                if (statsJob == null || statsJob?.isActive != true) {
                    startTrafficPolling()
                }
                if (currentAutoDetectDrop) {
                    startWatchdogLoop(gen)
                }
                if (ruleSetSpecs.isNotEmpty()) {
                    scheduleBackgroundRuleSetSync(ruleSetSpecs, useLocalProxy = mixedReady)
                }
            }.onFailure { err ->
                val msg = err.message?.take(220) ?: err.javaClass.simpleName
                failTunnel(msg, gen)
            }
        }
    }

    private fun hasActivePhysicalInternet(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val networks = cm.allNetworks
        return networks.any { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@any false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
    }

    private fun registerPhysicalNetworkMonitor() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        physicalNetworkUp = runCatching { hasActivePhysicalInternet() }.getOrDefault(true)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val becameOnlineOrSwitched = synchronized(netLock) {
                    val key = network.toString()
                    val wasEmpty = activePhysicalNetworks.isEmpty()
                    val isNew = activePhysicalNetworks.add(key)
                    physicalNetworkUp = true
                    wasEmpty || isNew
                }
                if (becameOnlineOrSwitched &&
                    _connectionState.value == ConnectionState.CONNECTED &&
                    currentAutoDetectDrop &&
                    (System.currentTimeMillis() - connectedAtMs) > 2_000L
                ) {
                    LiveLogBuffer.d("Watchdog", "Physical network changed/restored — resetting core sockets")
                    serviceScope.launch {
                        SingBoxCoreBridge.resetNetwork()
                        delay(1_200L)
                        watchdogTrigger.trySend(Unit)
                    }
                }
            }

            override fun onLost(network: Network) {
                val nowOffline = synchronized(netLock) {
                    activePhysicalNetworks.remove(network.toString())
                    val hasOther = activePhysicalNetworks.isNotEmpty() ||
                        runCatching { hasActivePhysicalInternet() }.getOrDefault(false)
                    physicalNetworkUp = hasOther
                    !hasOther
                }
                if (nowOffline && _connectionState.value == ConnectionState.CONNECTED && currentAutoDetectDrop) {
                    LiveLogBuffer.w("Watchdog", "Physical network lost — waiting for connectivity")
                    _healthState.value = TunnelHealthState.IDLE
                }
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            cm.registerNetworkCallback(req, callback)
            networkCallback = callback
        }
    }

    private fun unregisterPhysicalNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun startWatchdogLoop(gen: Long) {
        watchdogJob?.cancel()
        if (!currentAutoDetectDrop) {
            _healthState.value = TunnelHealthState.IDLE
            return
        }
        // Drain any stale trigger before starting
        while (watchdogTrigger.tryReceive().isSuccess) Unit

        watchdogJob = serviceScope.launch {
            while (isActive &&
                gen == connectGeneration.get() &&
                _connectionState.value == ConnectionState.CONNECTED &&
                currentAutoDetectDrop
            ) {
                val intervalMs = currentDropCheckIntervalSec
                    .coerceIn(StealthKeepAliveConfig.MIN_DROP_CHECK_SEC, StealthKeepAliveConfig.MAX_DROP_CHECK_SEC) * 1000L
                withTimeoutOrNull(intervalMs) {
                    watchdogTrigger.receive()
                }
                if (!isActive ||
                    gen != connectGeneration.get() ||
                    _connectionState.value != ConnectionState.CONNECTED ||
                    !currentAutoDetectDrop
                ) {
                    break
                }

                val xrayDead = _xrayActive.value && !XrayCoreBridge.isRunning()
                val tunDead = currentTunnelMode == TunnelMode.TUN && synchronized(tunLock) {
                    tunInterface?.fileDescriptor?.valid() != true
                }
                val coreDead = xrayDead || tunDead
                val deadReason = when {
                    xrayDead -> "Xray-core process exited unexpectedly"
                    tunDead -> "VPN TUN interface closed"
                    else -> ""
                }

                val online = synchronized(netLock) { physicalNetworkUp } ||
                    runCatching { hasActivePhysicalInternet() }.getOrDefault(true)
                val now = System.currentTimeMillis()
                val preAction = dropEvaluator.evaluatePreProbe(
                    connectedAtMs = connectedAtMs,
                    nowMs = now,
                    coreDead = coreDead,
                    physicalNetworkAvailable = online,
                    recentRxBytesPerSec = lastSecondRxBytes
                )
                when (preAction) {
                    WatchdogAction.SKIP_OFFLINE -> {
                        _healthState.value = TunnelHealthState.IDLE
                        continue
                    }
                    WatchdogAction.SKIP_WARMUP -> continue
                    WatchdogAction.HEALTHY_RESET -> {
                        _healthState.value = TunnelHealthState.HEALTHY
                        continue
                    }
                    WatchdogAction.DECLARE_DROP -> {
                        handleDropDetected(gen, deadReason)
                        break
                    }
                    WatchdogAction.SUSPECT_RESET_NETWORK -> Unit
                    null -> {
                        if (!lastMixedReady) {
                            _healthState.value = TunnelHealthState.HEALTHY
                            continue
                        }
                        _healthState.value = TunnelHealthState.CHECKING
                        val probeOk = probeTunnelHealth(currentProbeEndpoint, currentMixedPort)
                        if (!isActive || gen != connectGeneration.get() || _connectionState.value != ConnectionState.CONNECTED) {
                            break
                        }
                        when (dropEvaluator.evaluateProbeOutcome(probeOk)) {
                            WatchdogAction.HEALTHY_RESET -> {
                                _healthState.value = TunnelHealthState.HEALTHY
                            }
                            WatchdogAction.SUSPECT_RESET_NETWORK -> {
                                _healthState.value = TunnelHealthState.SUSPECT
                                LiveLogBuffer.w("Watchdog", "Tunnel probe missed — resetting core sockets and re-verifying")
                                SingBoxCoreBridge.resetNetwork()
                                delay(2_000L)
                                if (!isActive || gen != connectGeneration.get() || _connectionState.value != ConnectionState.CONNECTED) {
                                    break
                                }
                                val retryOk = probeTunnelHealth(currentProbeEndpoint, currentMixedPort)
                                when (dropEvaluator.evaluateProbeOutcome(retryOk)) {
                                    WatchdogAction.HEALTHY_RESET -> {
                                        _healthState.value = TunnelHealthState.HEALTHY
                                    }
                                    else -> {
                                        handleDropDetected(gen, "Tunnel health probe timed out")
                                        break
                                    }
                                }
                            }
                            else -> {
                                handleDropDetected(gen, "Tunnel health probe failed")
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun handleDropDetected(gen: Long, reason: String) {
        if (gen != connectGeneration.get() || _connectionState.value != ConnectionState.CONNECTED) return
        val now = System.currentTimeMillis()
        val willReconnect = currentAutoReconnectOnDrop
        _healthState.value = if (willReconnect) TunnelHealthState.RECOVERING else TunnelHealthState.DROPPED
        LiveLogBuffer.w("Watchdog", "Connection drop detected: $reason")
        _dropEvent.value = TunnelDropEvent(
            id = dropSequence.incrementAndGet(),
            reason = reason,
            timestampMs = now
        )

        if (!willReconnect) return
        if (!dropEvaluator.canTriggerAutoReconnect(now)) {
            LiveLogBuffer.d("Watchdog", "Auto-reconnect cooldown active (${dropEvaluator.currentCooldownMs() / 1000}s)")
            return
        }
        dropEvaluator.recordAutoReconnect(now)

        // Allow an active ViewModel (if alive in process) 1.8s to re-probe & pick the best node
        delay(1_800L)
        if (gen == connectGeneration.get() &&
            _connectionState.value == ConnectionState.CONNECTED &&
            lastConfigJson.isNotBlank()
        ) {
            LiveLogBuffer.i("Watchdog", "Self-recovering tunnel directly in background service")
            startTunnelAsync(
                nodeName = currentNodeName,
                configJson = lastConfigJson,
                fallbackConfigJson = lastFallbackConfigJson,
                mtu = currentMtu,
                splitMode = lastSplitMode,
                ruleSetSpecs = lastRuleSetSpecs,
                xrayConfigJson = lastXrayConfigJson,
                xrayReadyPort = lastXrayReadyPort,
                xrayNodeCount = lastXrayNodeCount,
                tunnelMode = currentTunnelMode,
                mixedPort = currentMixedPort,
                forceFreshCore = true
            )
        }
    }

    private suspend fun probeTunnelHealth(primaryEndpoint: String, mixedPort: Int): Boolean {
        val candidates = listOf(primaryEndpoint, DEFAULT_FALLBACK_PROBE_ENDPOINT)
            .map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
        for (target in candidates) {
            val ok = withTimeoutOrNull(6_000L) {
                runCatching {
                    val url = URL(target)
                    val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", mixedPort))
                    val conn = (url.openConnection(proxy) as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 4_500
                        readTimeout = 4_500
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("Connection", "close")
                        setRequestProperty("User-Agent", "Hasuap-Watchdog/1.0")
                    }
                    try {
                        conn.responseCode in 200..399
                    } finally {
                        runCatching { conn.disconnect() }
                    }
                }.getOrDefault(false)
            } ?: false
            if (ok) return true
        }
        return false
    }

    /**
     * Quietly pre-fetches missing or stale (>7 days) `.srs` binary rule-sets AFTER the tunnel
     * is already up so VPN startup never stalls or fails on GitHub timeouts.
     */
    private fun scheduleBackgroundRuleSetSync(
        specs: List<Pair<String, String>>,
        useLocalProxy: Boolean
    ) {
        ruleSetSyncJob?.cancel()
        ruleSetSyncJob = serviceScope.launch {
            delay(3000L)
            val cacheDir = SingBoxConfigCompiler.ruleSetCacheDir(this@HasuapVpnService)
            val maxAgeMs = 7L * 24L * 60L * 60L * 1000L
            val now = System.currentTimeMillis()
            val pending = specs.filter { (tag, _) ->
                val f = File(cacheDir, "$tag.srs")
                !SingBoxConfigCompiler.isValidRuleSetFile(f) || (now - f.lastModified()) > maxAgeMs
            }
            if (pending.isEmpty()) return@launch

            var downloaded = 0
            for ((tag, url) in pending) {
                if (!isActive || _connectionState.value != ConnectionState.CONNECTED) break
                val target = File(cacheDir, "$tag.srs")
                val tmp = File(cacheDir, "$tag.srs.tmp")
                val ok = downloadRuleSetFile(url, tmp, useLocalProxy) ||
                    (useLocalProxy && downloadRuleSetFile(url, tmp, useLocalProxy = false))
                if (ok && SingBoxConfigCompiler.isValidRuleSetFile(tmp)) {
                    runCatching {
                        if (target.exists()) target.delete()
                        tmp.renameTo(target)
                    }
                    downloaded++
                } else {
                    runCatching { tmp.delete() }
                }
            }
            if (downloaded > 0) {
                LiveLogBuffer.d("RuleSet", "Cached $downloaded offline rule-set(s) for future connects")
            }
        }
    }

    private fun downloadRuleSetFile(urlStr: String, dest: File, useLocalProxy: Boolean): Boolean {
        return runCatching {
            val url = URL(urlStr)
            val conn = if (useLocalProxy) {
                val proxy = Proxy(
                    Proxy.Type.HTTP,
                    InetSocketAddress("127.0.0.1", currentMixedPort)
                )
                url.openConnection(proxy) as HttpURLConnection
            } else {
                url.openConnection() as HttpURLConnection
            }
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "Hasuap/1.0")
            try {
                if (conn.responseCode !in 200..299) return false
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > MAX_RULESET_BYTES) return false
                            output.write(buf, 0, n)
                        }
                    }
                }
                SingBoxConfigCompiler.isValidRuleSetFile(dest)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun failTunnel(reason: String, gen: Long) {
        if (gen != connectGeneration.get()) return
        LiveLogBuffer.e("VpnService", "Tunnel failed: $reason")
        watchdogJob?.cancel()
        watchdogJob = null
        ruleSetSyncJob?.cancel()
        ruleSetSyncJob = null
        statsJob?.cancel()
        statsJob = null
        lastSecondRxBytes = 0L
        _healthState.value = TunnelHealthState.IDLE
        releaseWakeLock()
        if (appliedRootGlobalProxy) {
            RootSystemHelper.clearGlobalHttpProxyBlocking()
            appliedRootGlobalProxy = false
        }
        resetCoreAndPlatform()
        _lastError.value = reason
        _connectionState.value = ConnectionState.ERROR
        _traffic.value = TrafficSnapshot()
        HasuapQuickSettingsTileService.requestTileUpdate(applicationContext)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    private fun stopTunnelAsync() {
        val stopGen = connectGeneration.incrementAndGet()
        val previousJob = tunnelJob
        watchdogJob?.cancel()
        watchdogJob = null
        ruleSetSyncJob?.cancel()
        ruleSetSyncJob = null
        tunnelJob = serviceScope.launch {
            previousJob?.cancel()
            runCatching { previousJob?.join() }
            statsJob?.cancel()
            statsJob = null
            lastSecondRxBytes = 0L
            dropEvaluator.resetAll()
            _healthState.value = TunnelHealthState.IDLE
            releaseWakeLock()
            if (appliedRootGlobalProxy) {
                RootSystemHelper.clearGlobalHttpProxyBlocking()
                appliedRootGlobalProxy = false
            }
            resetCoreAndPlatform()
            if (stopGen != connectGeneration.get()) return@launch
            _connectionState.value = ConnectionState.DISCONNECTED
            _traffic.value = TrafficSnapshot()
            HasuapQuickSettingsTileService.requestTileUpdate(applicationContext)
            LiveLogBuffer.i("VpnService", "Tunnel disconnected")
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            runCatching { stopSelf() }
        }
    }

    private fun readProxyBytes(): Pair<Long, Long> {
        val uid = Process.myUid()
        val uidRx = TrafficStats.getUidRxBytes(uid)
        val uidTx = TrafficStats.getUidTxBytes(uid)
        val rx = if (uidRx != TrafficStats.UNSUPPORTED.toLong()) {
            uidRx
        } else {
            TrafficStats.getTotalRxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L
        }
        val tx = if (uidTx != TrafficStats.UNSUPPORTED.toLong()) {
            uidTx
        } else {
            TrafficStats.getTotalTxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L
        }
        return rx to tx
    }

    private fun startTrafficPolling() {
        statsJob?.cancel()
        val connectedSince = System.currentTimeMillis()
        val (baseRx, baseTx) = readProxyBytes()
        var prevRx = baseRx
        var prevTx = baseTx
        val rxHist = ArrayDeque<Long>(24).apply { repeat(24) { add(0L) } }
        val txHist = ArrayDeque<Long>(24).apply { repeat(24) { add(0L) } }

        _traffic.value = TrafficSnapshot(connectedSinceMs = connectedSince)

        statsJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val (nowRx, nowTx) = readProxyBytes()
                val dRx = (nowRx - prevRx).coerceAtLeast(0L)
                val dTx = (nowTx - prevTx).coerceAtLeast(0L)
                prevRx = nowRx
                prevTx = nowTx

                rxHist.removeFirst(); rxHist.addLast(dRx)
                txHist.removeFirst(); txHist.addLast(dTx)
                lastSecondRxBytes = dRx

                _traffic.value = TrafficSnapshot(
                    rxBytesTotal = (nowRx - baseRx).coerceAtLeast(0L),
                    txBytesTotal = (nowTx - baseTx).coerceAtLeast(0L),
                    rxBytesPerSec = dRx,
                    txBytesPerSec = dTx,
                    connectedSinceMs = connectedSince,
                    rxHistory = rxHist.toList(),
                    txHistory = txHist.toList()
                )
            }
        }
    }

    override fun onRevoke() {
        LiveLogBuffer.w("VpnService", "VPN permission revoked by system")
        stopTunnelAsync()
        super.onRevoke()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val active = _connectionState.value == ConnectionState.CONNECTED ||
            _connectionState.value == ConnectionState.CONNECTING
        if (active && currentKeepAliveOnSwipe) {
            LiveLogBuffer.d("KeepAlive", "Task swiped away — keeping foreground tunnel alive")
            runCatching { promoteToForeground(currentNodeName, _coreStatus.value) }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        connectGeneration.incrementAndGet()
        unregisterPhysicalNetworkMonitor()
        watchdogJob?.cancel()
        ruleSetSyncJob?.cancel()
        statsJob?.cancel()
        tunnelJob?.cancel()
        _healthState.value = TunnelHealthState.IDLE
        releaseWakeLock()
        val cleanupThread = Thread({
            if (appliedRootGlobalProxy) {
                appliedRootGlobalProxy = false
                runCatching { RootSystemHelper.clearGlobalHttpProxyBlocking() }
            }
            runCatching { resetCoreAndPlatform() }
        }, "hasuap-service-destroy").apply {
            isDaemon = true
            start()
        }
        runCatching { cleanupThread.join(800L) }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = getSystemService(NotificationManager::class.java) ?: return
                val standard = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.vpn_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.vpn_channel_description)
                    setShowBadge(false)
                }
                val silent = NotificationChannel(
                    SILENT_CHANNEL_ID,
                    getString(R.string.vpn_silent_channel_name),
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = getString(R.string.vpn_silent_channel_description)
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                }
                nm.createNotificationChannel(standard)
                nm.createNotificationChannel(silent)
            }
        }
    }

    private fun buildNotification(nodeName: String, engineStatus: CoreEngineStatus): Notification {
        return runCatching {
            val openIntent = PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val disconnectIntent = PendingIntent.getService(
                this,
                2,
                Intent(this, HasuapVpnService::class.java).setAction(ACTION_DISCONNECT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (currentDiscreetNotification) {
                return@runCatching NotificationCompat.Builder(this, SILENT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_vpn_notification)
                    .setContentTitle(getString(R.string.vpn_notification_discreet_title))
                    .setContentText(getString(R.string.vpn_notification_discreet_text))
                    .setOngoing(true)
                    .setSilent(true)
                    .setPriority(NotificationCompat.PRIORITY_MIN)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setContentIntent(openIntent)
                    .build()
            }

            val text = when {
                currentTunnelMode == TunnelMode.PROXY -> {
                    val host = if (currentAllowLan) "0.0.0.0" else "127.0.0.1"
                    getString(R.string.vpn_notification_proxy, host, currentMixedPort, nodeName)
                }
                engineStatus == CoreEngineStatus.NATIVE_LIBBOX ->
                    getString(R.string.vpn_notification_connected, nodeName)
                else ->
                    getString(R.string.vpn_notification_control_plane, nodeName)
            }
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_vpn_notification)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openIntent)
                .addAction(0, getString(R.string.vpn_notification_disconnect), disconnectIntent)
                .build()
        }.getOrElse {
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_vpn_notification)
                .setContentTitle("Hasuap")
                .setContentText(nodeName)
                .setOngoing(true)
                .build()
        }
    }

    companion object {
        const val CHANNEL_ID = "hasuap_vpn_channel"
        const val SILENT_CHANNEL_ID = "hasuap_vpn_silent_channel"
        private const val NOTIFICATION_ID = 4102
        private const val MAX_RULESET_BYTES = 16L * 1024L * 1024L
        private const val DEFAULT_PROBE_ENDPOINT = "https://www.gstatic.com/generate_204"
        private const val DEFAULT_FALLBACK_PROBE_ENDPOINT = "https://cp.cloudflare.com/generate_204"

        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
        const val ACTION_UPDATE_RUNTIME_OPTIONS = "com.example.vpn.ACTION_UPDATE_RUNTIME_OPTIONS"
        const val EXTRA_NODE_NAME = "extra_node_name"
        const val EXTRA_CONFIG_JSON = "extra_config_json"
        const val EXTRA_FALLBACK_CONFIG_JSON = "extra_fallback_config_json"
        const val EXTRA_CONFIG_PATH = "extra_config_path"
        const val EXTRA_FALLBACK_CONFIG_PATH = "extra_fallback_config_path"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_SPLIT_MODE = "extra_split_mode"
        const val EXTRA_SPLIT_PACKAGES = "extra_split_packages"
        const val EXTRA_IPV6 = "extra_ipv6"
        const val EXTRA_RULESET_SPECS = "extra_ruleset_specs"
        const val EXTRA_XRAY_CONFIG_PATH = "extra_xray_config_path"
        const val EXTRA_XRAY_CONFIG_JSON = "extra_xray_config_json"
        const val EXTRA_XRAY_READY_PORT = "extra_xray_ready_port"
        const val EXTRA_XRAY_NODE_COUNT = "extra_xray_node_count"
        const val EXTRA_TUNNEL_MODE = "extra_tunnel_mode"
        const val EXTRA_MIXED_PORT = "extra_mixed_port"
        const val EXTRA_ALLOW_LAN = "extra_allow_lan"
        const val EXTRA_DISCREET_NOTIFICATION = "extra_discreet_notification"
        const val EXTRA_HOLD_WAKELOCK = "extra_hold_wakelock"
        const val EXTRA_KEEP_ALIVE_ON_SWIPE = "extra_keep_alive_on_swipe"
        const val EXTRA_MEMORY_LIMIT = "extra_memory_limit"
        const val EXTRA_ROOT_GLOBAL_PROXY = "extra_root_global_proxy"
        const val EXTRA_ROOT_OOM_PROTECT = "extra_root_oom_protect"
        const val EXTRA_AUTO_DETECT_DROP = "extra_auto_detect_drop"
        const val EXTRA_AUTO_RECONNECT_ON_DROP = "extra_auto_reconnect_on_drop"
        const val EXTRA_DROP_CHECK_INTERVAL_SEC = "extra_drop_check_interval_sec"
        const val EXTRA_PROBE_ENDPOINT = "extra_probe_endpoint"
        const val EXTRA_TAG_ID_SPECS = "extra_tag_id_specs"

        private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
        val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

        private val _healthState = MutableStateFlow(TunnelHealthState.IDLE)
        val healthState: StateFlow<TunnelHealthState> = _healthState.asStateFlow()

        private val _dropEvent = MutableStateFlow(TunnelDropEvent())
        val dropEvent: StateFlow<TunnelDropEvent> = _dropEvent.asStateFlow()
        private val dropSequence = AtomicLong(0L)

        private val _coreStatus = MutableStateFlow(SingBoxCoreBridge.detectStatus())
        val coreStatus: StateFlow<CoreEngineStatus> = _coreStatus.asStateFlow()

        private val _xrayActive = MutableStateFlow(false)
        val xrayActive: StateFlow<Boolean> = _xrayActive.asStateFlow()

        private val _mixedProxyActive = MutableStateFlow(false)
        val mixedProxyActive: StateFlow<Boolean> = _mixedProxyActive.asStateFlow()

        private val _activeTunnelMode = MutableStateFlow(TunnelMode.TUN)
        val activeTunnelMode: StateFlow<TunnelMode> = _activeTunnelMode.asStateFlow()

        private val _activeMixedPort = MutableStateFlow(SingBoxConfigCompiler.LOCAL_MIXED_PORT)
        val activeMixedPort: StateFlow<Int> = _activeMixedPort.asStateFlow()

        private val _activeNodeLabel = MutableStateFlow("")
        val activeNodeLabel: StateFlow<String> = _activeNodeLabel.asStateFlow()

        private val _traffic = MutableStateFlow(TrafficSnapshot())
        val traffic: StateFlow<TrafficSnapshot> = _traffic.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun consumeLastError() {
            _lastError.value = null
        }

        fun setTestingState() {
            _connectionState.value = ConnectionState.TESTING
        }

        fun resetToDisconnected() {
            if (_connectionState.value != ConnectionState.CONNECTED) {
                _connectionState.value = ConnectionState.DISCONNECTED
            }
        }

        private val configFileLock = Any()

        private fun writeConfigAtomically(file: File, content: String): String? =
            synchronized(configFileLock) {
                runCatching {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(content, Charsets.UTF_8)
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        file.writeText(content, Charsets.UTF_8)
                        tmp.delete()
                    }
                    file.absolutePath
                }.getOrNull()
            }

        private fun readConfigFromIntent(intent: Intent, pathExtra: String, inlineExtra: String): String {
            val path = intent.getStringExtra(pathExtra)
            if (!path.isNullOrBlank()) {
                val content = synchronized(configFileLock) {
                    runCatching { File(path).readText(Charsets.UTF_8) }.getOrNull()
                }
                if (!content.isNullOrBlank()) return content
            }
            return intent.getStringExtra(inlineExtra).orEmpty()
        }

        fun start(
            context: Context,
            nodeName: String,
            configJson: String,
            fallbackConfigJson: String = "",
            mtu: Int,
            splitMode: SplitTunnelMode,
            splitPackages: List<String>,
            enableIpv6: Boolean,
            ruleSetDownloads: List<Pair<String, String>> = emptyList(),
            xrayConfigJson: String = "",
            xrayReadyPort: Int = 0,
            xrayNodeCount: Int = 0,
            stealth: StealthKeepAliveConfig = StealthKeepAliveConfig(),
            probeEndpoint: String = DEFAULT_PROBE_ENDPOINT,
            profileIdByTag: Map<String, String> = emptyMap()
        ) {
            SingBoxCoreBridge.setProfileTagMapping(profileIdByTag)
            val configDir = File(context.applicationContext.filesDir, "sing-box").apply { mkdirs() }
            val activeFile = File(configDir, "active_config.json")
            val fallbackFile = File(configDir, "fallback_config.json")
            val activePath = writeConfigAtomically(activeFile, configJson)
            val fallbackPath = if (fallbackConfigJson.isNotBlank()) {
                writeConfigAtomically(fallbackFile, fallbackConfigJson)
            } else {
                null
            }
            val xrayPath = if (xrayConfigJson.isNotBlank()) {
                val xrayDir = File(context.applicationContext.filesDir, "xray").apply { mkdirs() }
                writeConfigAtomically(File(xrayDir, "pending_xray_config.json"), xrayConfigJson)
            } else {
                null
            }

            val intent = Intent(context, HasuapVpnService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_NODE_NAME, nodeName)
                if (activePath != null) {
                    putExtra(EXTRA_CONFIG_PATH, activePath)
                } else {
                    putExtra(EXTRA_CONFIG_JSON, configJson)
                }
                if (fallbackPath != null) {
                    putExtra(EXTRA_FALLBACK_CONFIG_PATH, fallbackPath)
                } else if (fallbackConfigJson.isNotBlank()) {
                    putExtra(EXTRA_FALLBACK_CONFIG_JSON, fallbackConfigJson)
                }
                if (xrayPath != null) {
                    putExtra(EXTRA_XRAY_CONFIG_PATH, xrayPath)
                } else if (xrayConfigJson.isNotBlank()) {
                    putExtra(EXTRA_XRAY_CONFIG_JSON, xrayConfigJson)
                }
                putExtra(EXTRA_XRAY_READY_PORT, xrayReadyPort)
                putExtra(EXTRA_XRAY_NODE_COUNT, xrayNodeCount)
                putExtra(EXTRA_MTU, mtu)
                putExtra(EXTRA_SPLIT_MODE, splitMode.key)
                putStringArrayListExtra(EXTRA_SPLIT_PACKAGES, ArrayList(splitPackages))
                putExtra(EXTRA_IPV6, enableIpv6)
                putExtra(EXTRA_TUNNEL_MODE, stealth.tunnelMode.key)
                putExtra(EXTRA_MIXED_PORT, stealth.sanitizedPort)
                putExtra(EXTRA_ALLOW_LAN, stealth.allowLan)
                putExtra(EXTRA_DISCREET_NOTIFICATION, stealth.discreetNotification)
                putExtra(EXTRA_HOLD_WAKELOCK, stealth.holdWakeLock)
                putExtra(EXTRA_KEEP_ALIVE_ON_SWIPE, stealth.keepAliveOnSwipe)
                putExtra(EXTRA_MEMORY_LIMIT, stealth.coreMemoryLimit)
                putExtra(EXTRA_ROOT_GLOBAL_PROXY, stealth.rootGlobalProxy)
                putExtra(EXTRA_ROOT_OOM_PROTECT, stealth.rootOomProtect)
                putExtra(EXTRA_AUTO_DETECT_DROP, stealth.autoDetectDrop)
                putExtra(EXTRA_AUTO_RECONNECT_ON_DROP, stealth.autoReconnectOnDrop)
                putExtra(EXTRA_DROP_CHECK_INTERVAL_SEC, stealth.sanitizedDropCheckIntervalSec)
                putExtra(EXTRA_PROBE_ENDPOINT, probeEndpoint)
                if (profileIdByTag.isNotEmpty()) {
                    putStringArrayListExtra(
                        EXTRA_TAG_ID_SPECS,
                        ArrayList(profileIdByTag.entries.map { (tag, id) -> "$tag|$id" })
                    )
                }
                if (ruleSetDownloads.isNotEmpty()) {
                    putStringArrayListExtra(
                        EXTRA_RULESET_SPECS,
                        ArrayList(ruleSetDownloads.map { (tag, url) -> "$tag|$url" })
                    )
                }
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: err.javaClass.simpleName
                LiveLogBuffer.e("VpnService", "Unable to start VPN service: $msg")
                _lastError.value = msg
                _connectionState.value = ConnectionState.ERROR
            }
        }

        fun updateRuntimeOptions(context: Context, stealth: StealthKeepAliveConfig) {
            val state = _connectionState.value
            if (state != ConnectionState.CONNECTED && state != ConnectionState.CONNECTING) {
                SingBoxCoreBridge.applyMemoryLimit(stealth.coreMemoryLimit)
                return
            }
            val intent = Intent(context, HasuapVpnService::class.java).apply {
                action = ACTION_UPDATE_RUNTIME_OPTIONS
                putExtra(EXTRA_DISCREET_NOTIFICATION, stealth.discreetNotification)
                putExtra(EXTRA_HOLD_WAKELOCK, stealth.holdWakeLock)
                putExtra(EXTRA_KEEP_ALIVE_ON_SWIPE, stealth.keepAliveOnSwipe)
                putExtra(EXTRA_MEMORY_LIMIT, stealth.coreMemoryLimit)
                putExtra(EXTRA_ROOT_GLOBAL_PROXY, stealth.rootGlobalProxy)
                putExtra(EXTRA_ROOT_OOM_PROTECT, stealth.rootOomProtect)
                putExtra(EXTRA_AUTO_DETECT_DROP, stealth.autoDetectDrop)
                putExtra(EXTRA_AUTO_RECONNECT_ON_DROP, stealth.autoReconnectOnDrop)
                putExtra(EXTRA_DROP_CHECK_INTERVAL_SEC, stealth.sanitizedDropCheckIntervalSec)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, HasuapVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            runCatching {
                context.startService(intent)
            }.onFailure { err ->
                LiveLogBuffer.w("VpnService", "stopService intent skipped: ${err.message}")
                if (_connectionState.value != ConnectionState.CONNECTED) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }
}
