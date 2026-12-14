package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LatencyProber
import com.example.core.ProxiesGrouping
import com.example.data.CoreEnginePreference
import com.example.data.TunnelMode
import com.example.i18n.LocalStrings
import com.example.model.ConnectionState
import com.example.model.CoreEngineStatus
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.IncyPreset
import com.example.model.RoutingRule
import com.example.model.SelectionMode
import com.example.model.Subscription
import com.example.model.TrafficSnapshot
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpMode
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import com.example.viewmodel.ActivePingState
import com.example.viewmodel.ServiceCheckUiState
import com.example.vpn.TunnelHealthState
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    connectionState: ConnectionState,
    tunnelHealthState: TunnelHealthState = TunnelHealthState.IDLE,
    coreStatus: CoreEngineStatus,
    traffic: TrafficSnapshot,
    activeProfile: VpnProfile?,
    profiles: List<VpnProfile>,
    subscriptions: List<Subscription>,
    routingRules: List<RoutingRule>,
    pingingIds: Set<String>,
    activePingState: ActivePingState,
    serviceCheckState: ServiceCheckUiState,
    mixedProxyActive: Boolean,
    tunnelMode: TunnelMode,
    proxyPort: Int,
    coreEngine: CoreEnginePreference,
    settings: TunnelSettings,
    activeQuickTileIds: List<String>,
    activeServiceTileIds: List<String>,
    customQuickTiles: List<CustomQuickTile>,
    customServiceTiles: List<CustomServiceTile>,
    discreetNotification: Boolean,
    isCloudMode: Boolean,
    isPingingAll: Boolean,
    onToggleConnect: () -> Unit,
    onSelectTunnelMode: (TunnelMode) -> Unit,
    onSelectMode: (SelectionMode) -> Unit,
    onSelectPureWarp: () -> Unit,
    onSelectProfile: (VpnProfile) -> Unit,
    onToggleFavorite: (VpnProfile) -> Unit,
    onToggleLowPriority: (VpnProfile) -> Unit,
    onPingActiveServer: () -> Unit,
    onPingSingle: (VpnProfile) -> Unit,
    onPingAll: () -> Unit,
    onCheckAllServices: () -> Unit,
    onStopServiceCheck: () -> Unit,
    onCheckSingleService: (String) -> Unit,
    onServiceCheckPreferTunnelChange: (Boolean) -> Unit,
    onOpenServicePicker: (serviceId: String?, autoStart: Boolean) -> Unit,
    onClearAutoSelectServiceTarget: () -> Unit = {},
    onOpenQrScanner: () -> Unit,
    onOpenProxies: () -> Unit,
    onOpenTuning: () -> Unit,
    onOpenAccount: () -> Unit,
    onToggleQuickTileId: (String) -> Unit,
    onOpenTileEditor: (TileEditorTab) -> Unit,
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    var isSubscriptionExpanded by remember { mutableStateOf(false) }
    val activePoolProfiles = remember(profiles, subscriptions) {
        ProxiesGrouping.filterActivePoolProfiles(profiles, subscriptions)
    }
    val profileCount = activePoolProfiles.size
    val isPureWarp = settings.warpConfig.enabled &&
        settings.warpConfig.modeEnum == WarpMode.DIRECT
    val activeTargetKey = if (isPureWarp) {
        "warp:${settings.warpConfig.endpoint}"
    } else {
        activeProfile?.id.orEmpty()
    }
    val matchingActivePing = activePingState.takeIf {
        it.targetKey.isNotEmpty() && it.targetKey == activeTargetKey
    }
    val isTestingActive = (matchingActivePing?.isTesting == true) ||
        (!isPureWarp && activeProfile != null && activeProfile.id in pingingIds)
    val displayActivePingMs = when {
        matchingActivePing != null && matchingActivePing.pingMs != LatencyProber.PING_UNTESTED ->
            matchingActivePing.pingMs
        isPureWarp -> LatencyProber.PING_UNTESTED
        else -> activeProfile?.lastPingMs ?: LatencyProber.PING_UNTESTED
    }
    val displayActiveSpeedKbps = when {
        isPureWarp -> LatencyProber.SPEED_UNTESTED
        matchingActivePing != null && matchingActivePing.speedKbps != LatencyProber.SPEED_UNTESTED ->
            matchingActivePing.speedKbps
        else -> activeProfile?.lastSpeedKbps ?: LatencyProber.SPEED_UNTESTED
    }
    val isActivePingViaTunnel = matchingActivePing?.viaTunnel == true &&
        connectionState == ConnectionState.CONNECTED

    // Resolve the currently active subscription and all its servers (excluding paused subs)
    val activeSubId = remember(activeProfile, activePoolProfiles, subscriptions) {
        val fromActive = activeProfile?.subscriptionId?.takeIf { it.isNotBlank() }
        when {
            fromActive != null -> fromActive
            activeProfile != null -> null // Active node is standalone
            else -> subscriptions.firstOrNull { sub ->
                sub.enabled && activePoolProfiles.any { it.subscriptionId == sub.id }
            }?.id
        }
    }
    val activeSubscription = remember(activeSubId, subscriptions) {
        if (activeSubId == null) null else subscriptions.firstOrNull { it.id == activeSubId }
    }
    val subscriptionNodes = remember(activePoolProfiles, activeSubId) {
        val scoped = if (activeSubId != null) {
            activePoolProfiles.filter { it.subscriptionId == activeSubId }
        } else {
            val standalone = activePoolProfiles.filter { it.subscriptionId.isNullOrBlank() }
            standalone.ifEmpty { activePoolProfiles }
        }
        scoped.sortedWith(
            compareBy<VpnProfile>(
                {
                    when {
                        it.favorite -> 0
                        it.lowPriority -> 2
                        else -> 1
                    }
                },
                {
                    when {
                        it.lastPingMs in 1..60000 -> it.lastPingMs
                        it.lastPingMs == -1 -> 90000
                        else -> 99999
                    }
                }
            ).thenBy { it.name.lowercase() }
        )
    }

    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(connectionState, traffic.connectedSinceMs) {
        if (connectionState == ConnectionState.CONNECTED && traffic.connectedSinceMs > 0L) {
            while (true) {
                elapsedMs = (System.currentTimeMillis() - traffic.connectedSinceMs).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedMs = 0L
        }
    }

    val sideMargin = LocalHorizontalMargin.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp),
            contentPadding = PaddingValues(horizontal = sideMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Hasuap",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenAccount)
                                .padding(vertical = 1.dp)
                                .testTag("dashboard_storage_mode_chip")
                        ) {
                            Icon(
                                imageVector = if (isCloudMode) Icons.Outlined.CloudDone else Icons.Outlined.Smartphone,
                                contentDescription = if (isCloudMode) strings.cloudSynced else strings.localModeBadge,
                                modifier = Modifier.size(13.dp),
                                tint = if (isCloudMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isCloudMode) strings.cloudSynced else strings.localModeBadge,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenQrScanner()
                        },
                        modifier = Modifier.testTag("dashboard_qr_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = strings.importQrCamera,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Expressive Connection Orbit Hero
            item {
                ConnectionOrbitCard(
                    connectionState = connectionState,
                    tunnelHealthState = tunnelHealthState,
                    coreStatus = coreStatus,
                    tunnelMode = tunnelMode,
                    proxyPort = proxyPort,
                    activeProfile = activeProfile,
                    settings = settings,
                    elapsedMs = elapsedMs,
                    activePingMs = displayActivePingMs,
                    isTestingActivePing = isTestingActive,
                    isPingViaTunnel = isActivePingViaTunnel,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleConnect()
                    },
                    onSelectTunnelMode = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTunnelMode(mode)
                    },
                    onPingActive = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPingActiveServer()
                    },
                    onNotify = onNotify
                )
            }

            // Hiddify Auto-Select & Active Node Card
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionTitle(
                            title = strings.autoSelectTitle,
                            trailing = {
                                FilledTonalButton(
                                    onClick = onPingAll,
                                    enabled = !isPingingAll && profileCount > 0,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("dashboard_ping_all_button")
                                ) {
                                    if (isPingingAll) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.testing,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.pingAll,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        )

                        ServerStrategyRow(
                            selectedMode = settings.selectionModeEnum,
                            isPureWarp = isPureWarp,
                            fastestLabel = strings.modeAutoShort,
                            fallbackLabel = strings.modeFallback,
                            manualLabel = strings.modeManual,
                            warpLabel = strings.modeWarp,
                            onSelectMode = { mode ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectMode(mode)
                            },
                            onSelectPureWarp = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPureWarp()
                            }
                        )

                        if (!isPureWarp && profileCount > 0) {
                            val activeTargetService = remember(settings.autoSelectConfig, customServiceTiles) {
                                settings.autoSelectConfig.resolveTargetService(customServiceTiles)
                            }
                            Surface(
                                color = if (activeTargetService != null) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenServicePicker(activeTargetService?.id, false)
                                    }
                                    .testTag("dashboard_service_auto_chip")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = 12.dp,
                                            end = if (activeTargetService != null) 4.dp else 12.dp,
                                            top = 6.dp,
                                            bottom = 6.dp
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TravelExplore,
                                        contentDescription = null,
                                        tint = if (activeTargetService != null) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (activeTargetService != null) {
                                            "${strings.dashboardServiceAutoTitle}: ${activeTargetService.name}"
                                        } else {
                                            strings.dashboardServiceAutoPickChip
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (activeTargetService != null) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (activeTargetService != null) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (activeTargetService != null) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onClearAutoSelectServiceTarget()
                                            },
                                            modifier = Modifier.testTag("dashboard_clear_service_auto")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = strings.dashboardServiceAutoClear,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Active Node selector row (expands active subscription servers inline on tap)
                        val canExpand = subscriptionNodes.isNotEmpty()
                        var activeMenuExpanded by remember(activeProfile?.id, isPureWarp) { mutableStateOf(false) }
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (isSubscriptionExpanded && canExpand) 180f else 0f,
                            animationSpec = tween(durationMillis = 200),
                            label = "expand_chevron"
                        )
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = {
                                            if (canExpand) {
                                                isSubscriptionExpanded = !isSubscriptionExpanded
                                            } else {
                                                onOpenProxies()
                                            }
                                        },
                                        onLongClick = if (!isPureWarp && activeProfile != null) {
                                            {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                activeMenuExpanded = true
                                            }
                                        } else null
                                    )
                                    .testTag("active_node_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (isPureWarp) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Public,
                                                    contentDescription = strings.warpPureTitle,
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = strings.warpPureTitle,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    ProtocolPill(
                                                        text = "WARP",
                                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                    ProtocolPill(
                                                        text = if (settings.warpConfig.hasCredentials)
                                                            strings.warpPureKeyReady else strings.warpPureNoKey,
                                                        containerColor = if (settings.warpConfig.hasCredentials)
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        else MaterialTheme.colorScheme.errorContainer,
                                                        contentColor = if (settings.warpConfig.hasCredentials)
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        else MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Text(
                                                        text = settings.warpConfig.endpoint,
                                                        style = MonoTextStyle,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        PingBadge(
                                            pingMs = displayActivePingMs,
                                            isTesting = isTestingActive,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPingActiveServer()
                                            },
                                            modifier = Modifier.testTag("active_node_ping_badge")
                                        )
                                    } else if (activeProfile != null) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (activeSubscription != null) {
                                                Text(
                                                    text = "${activeSubscription.name} • ${subscriptionNodes.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = activeProfile.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                ServerPriorityIndicators(activeProfile)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ProtocolPill(activeProfile.protocol)
                                                if (activeProfile.security != "none") {
                                                    ProtocolPill(
                                                        text = activeProfile.security,
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                                Text(
                                                    text = "${activeProfile.address}:${activeProfile.port}",
                                                    style = MonoTextStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        PingBadge(
                                            pingMs = displayActivePingMs,
                                            isTesting = isTestingActive,
                                            speedKbps = displayActiveSpeedKbps,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPingActiveServer()
                                            },
                                            modifier = Modifier.testTag("active_node_ping_badge")
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = strings.noNodeSelected,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = strings.addFirstServer,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    if (canExpand) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = strings.dashboardExpandServers,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .rotate(chevronRotation),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                            contentDescription = strings.navProxies,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (!isPureWarp && activeProfile != null) {
                                ServerPriorityDropdownMenu(
                                    expanded = activeMenuExpanded,
                                    profile = activeProfile,
                                    onDismissRequest = { activeMenuExpanded = false },
                                    onToggleFavorite = { onToggleFavorite(activeProfile) },
                                    onToggleLowPriority = { onToggleLowPriority(activeProfile) }
                                )
                            }
                        }

                        // Inline expanded list of all servers from the active subscription
                        AnimatedVisibility(
                            visible = isSubscriptionExpanded && canExpand,
                            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_expanded_nodes_list"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (activeSubscription != null)
                                                Icons.Rounded.RssFeed else Icons.Rounded.Storage,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${activeSubscription?.name ?: strings.dashboardManualServers} (${subscriptionNodes.size})",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = onOpenProxies,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("dashboard_open_all_servers")
                                    ) {
                                        Text(
                                            text = strings.dashboardAllServers,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                subscriptionNodes.forEach { node ->
                                    val isSelected = !isPureWarp && node.id == activeProfile?.id
                                    var nodeMenuExpanded by remember(node.id) { mutableStateOf(false) }
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                            },
                                            border = if (isSelected) {
                                                BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                            } else null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .combinedClickable(
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSelectProfile(node)
                                                        isSubscriptionExpanded = false
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        nodeMenuExpanded = true
                                                    }
                                                )
                                                .testTag("dashboard_sub_node_${node.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = strings.activeNode,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = node.name,
                                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        ServerPriorityIndicators(node)
                                                    }
                                                    Spacer(Modifier.height(3.dp))
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        ProtocolPill(node.protocol)
                                                        if (node.security != "none") {
                                                            ProtocolPill(
                                                                text = node.security,
                                                                containerColor = if (node.security == "reality")
                                                                    MaterialTheme.colorScheme.primaryContainer
                                                                else MaterialTheme.colorScheme.tertiaryContainer,
                                                                contentColor = if (node.security == "reality")
                                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                                else MaterialTheme.colorScheme.onTertiaryContainer
                                                            )
                                                        }
                                                    }
                                                }
                                                PingBadge(
                                                    pingMs = if (isSelected) displayActivePingMs else node.lastPingMs,
                                                    isTesting = node.id in pingingIds || (isSelected && isTestingActive),
                                                    speedKbps = if (isSelected) displayActiveSpeedKbps else node.lastSpeedKbps,
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (isSelected && connectionState == ConnectionState.CONNECTED) {
                                                            onPingActiveServer()
                                                        } else {
                                                            onPingSingle(node)
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("dashboard_sub_node_ping_${node.id}")
                                                )
                                            }
                                        }
                                        ServerPriorityDropdownMenu(
                                            expanded = nodeMenuExpanded,
                                            profile = node,
                                            onDismissRequest = { nodeMenuExpanded = false },
                                            onToggleFavorite = { onToggleFavorite(node) },
                                            onToggleLowPriority = { onToggleLowPriority(node) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Incy Quick Toggles Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val presetName = when (settings.presetEnum) {
                        IncyPreset.BALANCED -> strings.presetBalanced
                        IncyPreset.ANTI_DPI -> strings.presetAntiDpi
                        IncyPreset.WARP_CHAIN -> strings.presetWarpChain
                        IncyPreset.REGIONAL -> strings.presetRegional
                        IncyPreset.GLOBAL -> strings.presetGlobal
                        IncyPreset.CUSTOM -> strings.presetCustom
                    }
                    SectionTitle(
                        title = strings.quickTogglesTitle,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = onOpenTuning,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "${strings.presetActiveLabel}: $presetName",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenTileEditor(TileEditorTab.QUICK_SETUP)
                                    },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("quick_setup_edit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = strings.tilesEditButton,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )

                    val resolvedQuickTiles = remember(
                        activeQuickTileIds,
                        customQuickTiles,
                        settings,
                        tunnelMode,
                        discreetNotification,
                        coreEngine,
                        activeProfile,
                        profiles,
                        routingRules,
                        strings,
                        connectionState
                    ) {
                        activeQuickTileIds.mapNotNull { id ->
                            resolveQuickTilePresentationById(
                                tileId = id,
                                customQuickTiles = customQuickTiles,
                                settings = settings,
                                tunnelMode = tunnelMode,
                                discreetNotification = discreetNotification,
                                coreEngine = coreEngine,
                                activeProfile = activeProfile,
                                profiles = profiles,
                                routingRules = routingRules,
                                strings = strings,
                                connectionState = connectionState
                            )
                        }
                    }

                    if (resolvedQuickTiles.isEmpty()) {
                        Surface(
                            onClick = { onOpenTileEditor(TileEditorTab.QUICK_SETUP) },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.tilesQuickEmptyHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val columns = if (maxWidth >= 520.dp) 3 else 2
                            val tileRows = remember(resolvedQuickTiles, columns) {
                                resolvedQuickTiles.chunked(columns)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                tileRows.forEach { rowTiles ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowTiles.forEach { meta ->
                                            QuickToggleTile(
                                                icon = meta.icon,
                                                label = meta.label,
                                                stateLabel = meta.stateLabel,
                                                active = meta.isActive,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onToggleQuickTileId(meta.id)
                                                },
                                                accentTertiary = meta.accentTertiary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag(meta.testTag)
                                            )
                                        }
                                        repeat(columns - rowTiles.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Service Availability Tester (YouTube, Telegram, Discord, X, Instagram, WhatsApp, AI, etc.)
            item {
                ServiceCheckCard(
                    state = serviceCheckState,
                    activeTileIds = activeServiceTileIds,
                    customServiceTiles = customServiceTiles,
                    canUseTunnelProxy = connectionState == ConnectionState.CONNECTED && mixedProxyActive,
                    hasServers = activePoolProfiles.isNotEmpty(),
                    onCheckAll = onCheckAllServices,
                    onStopCheck = onStopServiceCheck,
                    onCheckSingle = onCheckSingleService,
                    onPreferTunnelChange = onServiceCheckPreferTunnelChange,
                    onFindBestServer = onOpenServicePicker,
                    onEditTiles = { onOpenTileEditor(TileEditorTab.SERVICES) }
                )
            }

            // Live Traffic Telemetry & Canvas Sparkline
            item {
                TelemetryCard(
                    traffic = traffic,
                    elapsedMs = elapsedMs,
                    isConnected = connectionState == ConnectionState.CONNECTED
                )
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ServerStrategyRow(
    selectedMode: SelectionMode,
    isPureWarp: Boolean,
    fastestLabel: String,
    fallbackLabel: String,
    manualLabel: String,
    warpLabel: String,
    onSelectMode: (SelectionMode) -> Unit,
    onSelectPureWarp: () -> Unit
) {
    data class StrategyItem(
        val key: String,
        val label: String,
        val selected: Boolean,
        val isWarp: Boolean,
        val onClick: () -> Unit
    )

    val items = listOf(
        StrategyItem(
            key = SelectionMode.URLTEST.key,
            label = fastestLabel,
            selected = !isPureWarp && selectedMode == SelectionMode.URLTEST,
            isWarp = false,
            onClick = { onSelectMode(SelectionMode.URLTEST) }
        ),
        StrategyItem(
            key = SelectionMode.FALLBACK.key,
            label = fallbackLabel,
            selected = !isPureWarp && selectedMode == SelectionMode.FALLBACK,
            isWarp = false,
            onClick = { onSelectMode(SelectionMode.FALLBACK) }
        ),
        StrategyItem(
            key = SelectionMode.MANUAL.key,
            label = manualLabel,
            selected = !isPureWarp && selectedMode == SelectionMode.MANUAL,
            isWarp = false,
            onClick = { onSelectMode(SelectionMode.MANUAL) }
        ),
        StrategyItem(
            key = "warp",
            label = warpLabel,
            selected = isPureWarp,
            isWarp = true,
            onClick = onSelectPureWarp
        )
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val weight by animateFloatAsState(
                targetValue = if (item.selected) 1.32f else 1.0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "strategy_weight_${item.key}"
            )
            val visualHeight by animateDpAsState(
                targetValue = if (item.selected) 48.dp else 41.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "strategy_height_${item.key}"
            )
            val cornerRadius by animateDpAsState(
                targetValue = if (item.selected) 16.dp else 12.dp,
                animationSpec = tween(200),
                label = "strategy_corner_${item.key}"
            )
            val bgColor by animateColorAsState(
                targetValue = when {
                    item.selected && item.isWarp -> MaterialTheme.colorScheme.tertiaryContainer
                    item.selected -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                },
                animationSpec = tween(200),
                label = "strategy_bg_${item.key}"
            )
            val textColor by animateColorAsState(
                targetValue = when {
                    item.selected && item.isWarp -> MaterialTheme.colorScheme.onTertiaryContainer
                    item.selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(200),
                label = "strategy_fg_${item.key}"
            )
            val borderColor by animateColorAsState(
                targetValue = when {
                    item.selected && item.isWarp -> MaterialTheme.colorScheme.tertiary
                    item.selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                },
                animationSpec = tween(200),
                label = "strategy_border_${item.key}"
            )

            Box(
                modifier = Modifier
                    .weight(weight)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(cornerRadius))
                    .clickable(onClick = item.onClick)
                    .testTag("mode_${item.key}"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = bgColor,
                    shape = RoundedCornerShape(cornerRadius),
                    border = BorderStroke(if (item.selected) 1.5.dp else 0.9.dp, borderColor),
                    tonalElevation = if (item.selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(visualHeight)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.label,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                            color = textColor,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (item.selected) 11.5.sp else 10.5.sp,
                                lineHeight = 12.5.sp,
                                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionOrbitCard(
    connectionState: ConnectionState,
    tunnelHealthState: TunnelHealthState,
    coreStatus: CoreEngineStatus,
    tunnelMode: TunnelMode,
    proxyPort: Int,
    activeProfile: VpnProfile?,
    settings: TunnelSettings,
    elapsedMs: Long,
    activePingMs: Int,
    isTestingActivePing: Boolean,
    isPingViaTunnel: Boolean,
    onClick: () -> Unit,
    onSelectTunnelMode: (TunnelMode) -> Unit,
    onPingActive: () -> Unit,
    onNotify: (String) -> Unit
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val clipboard = LocalClipboardManager.current
    val isActive = connectionState == ConnectionState.CONNECTED
    val isBusy = connectionState == ConnectionState.CONNECTING || connectionState == ConnectionState.TESTING
    val isError = connectionState == ConnectionState.ERROR
    val isDropWarning = isActive && (
        tunnelHealthState == TunnelHealthState.DROPPED ||
            tunnelHealthState == TunnelHealthState.RECOVERING
        )
    val isDropSuspect = isActive && tunnelHealthState == TunnelHealthState.SUSPECT

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val error = MaterialTheme.colorScheme.error
    val outline = MaterialTheme.colorScheme.outlineVariant

    val orbColor by animateColorAsState(
        targetValue = when {
            isDropWarning -> error
            isDropSuspect -> semantic.pingMedium
            isActive -> primary
            isBusy -> tertiary
            isError -> error
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = tween(300),
        label = "orbColor"
    )
    val orbIconColor by animateColorAsState(
        targetValue = when {
            isActive -> MaterialTheme.colorScheme.onPrimary
            isBusy -> MaterialTheme.colorScheme.onTertiary
            isError -> MaterialTheme.colorScheme.onError
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(300),
        label = "orbIconColor"
    )
    val orbScale by animateFloatAsState(
        targetValue = if (isActive) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "orbScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbitPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isBusy) 1200 else 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    val statusText = when (connectionState) {
        ConnectionState.DISCONNECTED -> strings.statusDisconnected
        ConnectionState.TESTING -> strings.statusTesting
        ConnectionState.CONNECTING -> strings.statusConnecting
        ConnectionState.CONNECTED -> when {
            tunnelMode == TunnelMode.PROXY -> strings.statusProxyActive
            coreStatus == CoreEngineStatus.NATIVE_LIBBOX -> strings.statusConnected
            else -> strings.statusControlPlane
        }
        ConnectionState.ERROR -> strings.statusError
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orbColor.copy(alpha = if (isActive || isBusy) 0.16f else 0.04f),
                            Color.Transparent
                        ),
                        radius = 520f
                    )
                )
                .padding(top = 14.dp, bottom = 22.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TunnelModeSegmentedPill(
                selected = tunnelMode,
                tunLabel = strings.tunnelModeTun,
                proxyLabel = strings.tunnelModeProxy,
                onSelect = onSelectTunnelMode,
                compact = true
            )

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier.size(176.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseR = size.minDimension * 0.34f
                    val maxR = size.minDimension * 0.49f

                    // Static precision orbit ring
                    drawCircle(
                        color = if (isActive) primary.copy(alpha = 0.28f) else outline.copy(alpha = 0.4f),
                        radius = baseR + (maxR - baseR) * 0.48f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    if (isActive || isBusy) {
                        val r1 = baseR + (maxR - baseR) * pulse
                        drawCircle(
                            color = (if (isActive) primary else tertiary).copy(alpha = (1f - pulse) * 0.45f),
                            radius = r1,
                            center = center,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        val p2 = (pulse + 0.5f) % 1f
                        val r2 = baseR + (maxR - baseR) * p2
                        drawCircle(
                            color = (if (isActive) primary else tertiary).copy(alpha = (1f - p2) * 0.3f),
                            radius = r2,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(orbColor)
                        .clickable(onClick = onClick)
                        .testTag("connect_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(44.dp),
                            color = orbIconColor,
                            strokeWidth = 3.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = if (isActive) strings.tapToDisconnect else strings.tapToConnect,
                            modifier = Modifier.size(48.dp),
                            tint = orbIconColor
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            AnimatedContent(targetState = statusText, label = "statusText") { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isActive) primary else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(4.dp))

            val subline = when {
                isActive -> "${formatDuration(elapsedMs)}  •  " + (
                    if (settings.warpConfig.enabled && settings.warpConfig.modeEnum == WarpMode.DIRECT)
                        "WARP"
                    else activeProfile?.name ?: "sing-box"
                )
                settings.warpConfig.enabled && settings.warpConfig.modeEnum == WarpMode.DIRECT ->
                    "Cloudflare WARP • ${settings.warpConfig.endpoint}"
                activeProfile != null -> {
                    val extras = buildList {
                        add(activeProfile.protocol.uppercase())
                        if (activeProfile.security != "none") add(activeProfile.security.replaceFirstChar { it.uppercase() })
                        if (settings.tlsConfig.fragmentEnabled) add("Fragment")
                        if (settings.warpConfig.enabled) add("WARP")
                    }
                    extras.joinToString(" • ")
                }
                else -> strings.tapToConnect
            }

            Text(
                text = subline,
                style = if (isActive) MonoTextStyle else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val healthBadgeLabel = if (isActive) {
                when (tunnelHealthState) {
                    TunnelHealthState.CHECKING -> strings.healthStatusChecking
                    TunnelHealthState.SUSPECT -> strings.healthStatusSuspect
                    TunnelHealthState.DROPPED -> strings.healthStatusDropped
                    TunnelHealthState.RECOVERING -> strings.healthStatusRecovering
                    TunnelHealthState.IDLE, TunnelHealthState.HEALTHY -> null
                }
            } else null

            AnimatedVisibility(visible = healthBadgeLabel != null) {
                val badgeBg = when (tunnelHealthState) {
                    TunnelHealthState.DROPPED, TunnelHealthState.RECOVERING ->
                        MaterialTheme.colorScheme.errorContainer
                    TunnelHealthState.SUSPECT ->
                        semantic.pingMedium.copy(alpha = 0.18f)
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val badgeFg = when (tunnelHealthState) {
                    TunnelHealthState.DROPPED, TunnelHealthState.RECOVERING ->
                        MaterialTheme.colorScheme.onErrorContainer
                    TunnelHealthState.SUSPECT ->
                        semantic.pingMedium
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .testTag("dashboard_health_badge")
                ) {
                    Text(
                        text = healthBadgeLabel.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            val isPureWarpMode = settings.warpConfig.enabled &&
                settings.warpConfig.modeEnum == WarpMode.DIRECT
            val canPingActive = (isPureWarpMode || activeProfile != null) && !isBusy

            if (tunnelMode == TunnelMode.PROXY && isActive) {
                val proxyUri = "http://127.0.0.1:$proxyPort"
                Spacer(Modifier.height(8.dp))
                Surface(
                    onClick = {
                        clipboard.setText(AnnotatedString(proxyUri))
                        onNotify("${strings.proxyAddressCopied}: $proxyUri")
                    },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.testTag("dashboard_copy_proxy_address")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "HTTP / SOCKS5  127.0.0.1:$proxyPort",
                            style = MonoTextStyle.copy(fontSize = 11.5.sp),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = strings.proxyAddressCopied,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (isPureWarpMode || activeProfile != null) {
                Spacer(Modifier.height(10.dp))
                ActiveServerPingPill(
                    pingMs = activePingMs,
                    isTesting = isTestingActivePing,
                    viaTunnel = isPingViaTunnel,
                    enabled = canPingActive && !isTestingActivePing,
                    onClick = onPingActive
                )
            }
        }
    }
}

@Composable
private fun ActiveServerPingPill(
    pingMs: Int,
    isTesting: Boolean,
    viaTunnel: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current

    val (containerColor, contentColor, dotColor) = when {
        isTesting -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            null
        )
        pingMs in 1..120 -> Triple(
            semantic.pingFast.copy(alpha = 0.14f),
            semantic.pingFast,
            semantic.pingFast
        )
        pingMs in 121..300 -> Triple(
            semantic.pingMedium.copy(alpha = 0.14f),
            semantic.pingMedium,
            semantic.pingMedium
        )
        pingMs > 300 -> Triple(
            semantic.pingSlow.copy(alpha = 0.14f),
            semantic.pingSlow,
            semantic.pingSlow
        )
        pingMs == LatencyProber.PING_TIMEOUT -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
            null
        )
    }

    val contextTag = if (viaTunnel) strings.pingViaTunnel else strings.pingViaTcp

    Box(
        modifier = Modifier.heightIn(min = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            color = containerColor,
            shape = RoundedCornerShape(50),
            modifier = Modifier.testTag("dashboard_ping_active_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when {
                    isTesting -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = contentColor
                        )
                        Text(
                            text = strings.testing,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    pingMs > 0 -> {
                        if (dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        Text(
                            text = "${pingMs} ms",
                            style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "• $contextTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor.copy(alpha = 0.82f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.pingActive,
                            modifier = Modifier.size(14.dp),
                            tint = contentColor.copy(alpha = 0.85f)
                        )
                    }
                    pingMs == LatencyProber.PING_TIMEOUT -> {
                        if (dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                        Text(
                            text = "${strings.pingTimeout} • $contextTag",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.pingActive,
                            modifier = Modifier.size(14.dp),
                            tint = contentColor
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = strings.pingActive,
                            modifier = Modifier.size(15.dp),
                            tint = contentColor
                        )
                        Text(
                            text = strings.pingActive,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToggleTile(
    icon: ImageVector,
    label: String,
    stateLabel: String,
    active: Boolean,
    onClick: () -> Unit,
    accentTertiary: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = when {
            active && accentTertiary -> MaterialTheme.colorScheme.tertiaryContainer
            active -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(200),
        label = "tileBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            active && accentTertiary -> MaterialTheme.colorScheme.onTertiaryContainer
            active -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "tileFg"
    )

    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.height(60.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (active) fg else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (active) fg.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (active) fg else MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}

@Composable
private fun TelemetryCard(
    traffic: TrafficSnapshot,
    elapsedMs: Long,
    isConnected: Boolean
) {
    val strings = LocalStrings.current
    val rxColor = MaterialTheme.colorScheme.primary
    val txColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(
                title = strings.telemetryTitle,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = strings.sessionTime,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDuration(elapsedMs),
                            style = MonoTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricBox(
                    icon = Icons.Rounded.ArrowDownward,
                    label = strings.download,
                    speed = formatSpeed(traffic.rxBytesPerSec),
                    total = formatBytes(traffic.rxBytesTotal),
                    tint = rxColor,
                    modifier = Modifier.weight(1f)
                )
                MetricBox(
                    icon = Icons.Rounded.ArrowUpward,
                    label = strings.upload,
                    speed = formatSpeed(traffic.txBytesPerSec),
                    total = formatBytes(traffic.txBytesTotal),
                    tint = txColor,
                    modifier = Modifier.weight(1f)
                )
            }

            // Dual sparkline Canvas (sized dynamically from DrawScope)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                // Baseline guide
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
                val rx = traffic.rxHistory
                val tx = traffic.txHistory
                val peak = maxOf(
                    rx.maxOrNull() ?: 0L,
                    tx.maxOrNull() ?: 0L,
                    1024L
                ).toFloat()

                if (rx.size >= 2) {
                    val stepX = size.width / (rx.size - 1).coerceAtLeast(1)
                    val rxPath = Path()
                    val rxFill = Path()
                    rx.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = size.height - (v.toFloat() / peak) * (size.height * 0.88f)
                        if (idx == 0) {
                            rxPath.moveTo(x, y)
                            rxFill.moveTo(x, size.height)
                            rxFill.lineTo(x, y)
                        } else {
                            rxPath.lineTo(x, y)
                            rxFill.lineTo(x, y)
                        }
                    }
                    rxFill.lineTo(size.width, size.height)
                    rxFill.close()
                    drawPath(
                        path = rxFill,
                        color = rxColor.copy(alpha = if (isConnected) 0.18f else 0.06f)
                    )
                    drawPath(
                        path = rxPath,
                        color = rxColor.copy(alpha = if (isConnected) 0.95f else 0.35f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                if (tx.size >= 2) {
                    val stepX = size.width / (tx.size - 1).coerceAtLeast(1)
                    val txPath = Path()
                    tx.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = size.height - (v.toFloat() / peak) * (size.height * 0.88f)
                        if (idx == 0) txPath.moveTo(x, y) else txPath.lineTo(x, y)
                    }
                    drawPath(
                        path = txPath,
                        color = txColor.copy(alpha = if (isConnected) 0.85f else 0.28f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    icon: ImageVector,
    label: String,
    speed: String,
    total: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = speed,
                style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = total,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
