package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.StealthKeepAliveConfig
import com.example.data.TunnelMode
import com.example.i18n.LocalStrings
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import com.example.vpn.HasuapVpnService
import com.example.vpn.RootProbeStatus
import com.example.vpn.RootSystemHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdvancedStealthSubScreen(
    stealth: StealthKeepAliveConfig,
    rootStatus: RootProbeStatus,
    isRunningRootAction: Boolean,
    onSelectTunnelMode: (TunnelMode) -> Unit,
    onUpdateStealth: ((StealthKeepAliveConfig) -> StealthKeepAliveConfig) -> Unit,
    onCheckRoot: () -> Unit,
    onSetRootVpnIconHidden: (Boolean) -> Unit,
    onClearRootGlobalProxy: () -> Unit,
    onApplyRootDozeWhitelist: (Boolean) -> Unit,
    onApplyRootBgUnrestricted: (Boolean) -> Unit,
    onApplyRootOomNow: () -> Unit,
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val semantic = LocalSemanticColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var portText by remember(stealth.proxyPort) { mutableStateOf(stealth.sanitizedPort.toString()) }
    var isBatteryExempt by remember {
        mutableStateOf(RootSystemHelper.isIgnoringBatteryOptimizations(context))
    }
    var lanIp by remember { mutableStateOf<String?>(null) }
    var rootExpanded by remember {
        mutableStateOf(
            rootStatus.granted || rootStatus.checked || stealth.rootGlobalProxy || stealth.rootOomProtect
        )
    }

    LaunchedEffect(stealth.allowLan) {
        lanIp = if (stealth.allowLan) RootSystemHelper.getLocalLanIpv4() else null
    }

    LaunchedEffect(rootStatus.granted, rootStatus.checked, stealth.rootGlobalProxy, stealth.rootOomProtect) {
        if (rootStatus.granted || rootStatus.checked || stealth.rootGlobalProxy || stealth.rootOomProtect) {
            rootExpanded = true
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryExempt = RootSystemHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = strings.stealthSettingsTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("stealth_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.close
                    )
                }
            }
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. TUN / Proxy mode & local port
                item {
                    StealthSectionBlock(
                        title = strings.tunnelModeLabel,
                        badge = null
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TunnelModeSegmentedPill(
                                selected = stealth.tunnelMode,
                                tunLabel = strings.tunnelModeTun,
                                proxyLabel = strings.tunnelModeProxy,
                                onSelect = onSelectTunnelMode,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = if (stealth.tunnelMode == TunnelMode.TUN)
                                    strings.tunnelModeTunDesc else strings.tunnelModeProxyDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = portText,
                                    onValueChange = { raw ->
                                        portText = raw.filter { it.isDigit() }.take(5)
                                    },
                                    label = { Text(strings.proxyPortLabel) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("stealth_proxy_port_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val parsed = portText.toIntOrNull()
                                        if (parsed == null || parsed !in StealthKeepAliveConfig.MIN_PROXY_PORT..StealthKeepAliveConfig.MAX_PROXY_PORT) {
                                            onNotify(strings.proxyPortInvalid)
                                        } else {
                                            onUpdateStealth { it.copy(proxyPort = parsed) }
                                            onNotify(String.format(strings.msgPortSaved, parsed))
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stealth_proxy_port_apply")
                                ) {
                                    Text(strings.proxyPortApply, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        StealthDivider()

                        StealthSwitchRow(
                            icon = Icons.Outlined.Lan,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.proxyAllowLanTitle,
                            subtitle = strings.proxyAllowLanDesc,
                            checked = stealth.allowLan,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(allowLan = enabled) }
                            },
                            testTag = "stealth_allow_lan_switch"
                        )

                        StealthDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.proxyEndpointsTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val port = stealth.sanitizedPort
                            val endpoints = buildList {
                                add("http://127.0.0.1:$port")
                                add("socks5://127.0.0.1:$port")
                                if (stealth.allowLan && !lanIp.isNullOrBlank()) {
                                    add("http://$lanIp:$port")
                                }
                            }
                            endpoints.forEach { addr ->
                                CopyableEndpointRow(
                                    address = addr,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(addr))
                                        onNotify("${strings.proxyAddressCopied}: $addr")
                                    }
                                )
                            }
                        }
                    }
                }

                // 2. Connection Drop Auto-Detection & Auto-Recovery — No Root
                item {
                    StealthSectionBlock(
                        title = strings.dropDetectSectionTitle,
                        badge = strings.stealthBadgeNoRoot,
                        badgeIsRoot = false
                    ) {
                        StealthSwitchRow(
                            icon = Icons.Outlined.Security,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.dropDetectTitle,
                            subtitle = strings.dropDetectDesc,
                            checked = stealth.autoDetectDrop,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(autoDetectDrop = enabled) }
                            },
                            testTag = "stealth_auto_detect_drop_switch"
                        )
                        androidx.compose.animation.AnimatedVisibility(visible = stealth.autoDetectDrop) {
                            Column {
                                StealthDivider()
                                StealthSwitchRow(
                                    icon = Icons.Rounded.Refresh,
                                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    title = strings.dropAutoReconnectTitle,
                                    subtitle = strings.dropAutoReconnectDesc,
                                    checked = stealth.autoReconnectOnDrop,
                                    onCheckedChange = { enabled ->
                                        onUpdateStealth { it.copy(autoReconnectOnDrop = enabled) }
                                    },
                                    testTag = "stealth_auto_reconnect_switch"
                                )
                                StealthDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = strings.dropCheckIntervalLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(15, 25, 45, 60).forEach { sec ->
                                            FilterChip(
                                                selected = stealth.sanitizedDropCheckIntervalSec == sec,
                                                onClick = {
                                                    onUpdateStealth { it.copy(dropCheckIntervalSec = sec) }
                                                },
                                                label = {
                                                    Text(
                                                        text = "${sec}s",
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("stealth_drop_interval_$sec")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Anti-Kill / Memory Keep-Alive — Without Root
                item {
                    StealthSectionBlock(
                        title = strings.stealthSectionMemoryNoRoot,
                        badge = strings.stealthBadgeNoRoot,
                        badgeIsRoot = false
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.BatteryChargingFull,
                                    containerColor = if (isBatteryExempt) {
                                        semantic.pingFast.copy(alpha = 0.16f)
                                    } else {
                                        semantic.pingMedium.copy(alpha = 0.18f)
                                    },
                                    contentColor = if (isBatteryExempt) semantic.pingFast else semantic.pingMedium
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.memoryBatteryTitle,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                                    )
                                    Text(
                                        text = if (isBatteryExempt) strings.memoryBatteryExempt
                                        else strings.memoryBatteryRestricted,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isBatteryExempt) semantic.pingFast else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { RootSystemHelper.openBatteryOptimizationSettings(context) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("memory_open_battery_btn")
                                ) {
                                    Text(strings.memoryBatteryOpenBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { RootSystemHelper.openAppDetailsSettings(context) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("memory_open_app_info_btn")
                                ) {
                                    Text(strings.memoryAppSettingsBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        StealthDivider()

                        StealthSwitchRow(
                            icon = Icons.Outlined.Memory,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.memoryCoreLimitTitle,
                            subtitle = strings.memoryCoreLimitDesc,
                            checked = stealth.coreMemoryLimit,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(coreMemoryLimit = enabled) }
                            },
                            testTag = "memory_core_limit_switch"
                        )
                        StealthDivider()
                        StealthSwitchRow(
                            icon = Icons.Outlined.PhonelinkLock,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.memoryKeepOnSwipeTitle,
                            subtitle = strings.memoryKeepOnSwipeDesc,
                            checked = stealth.keepAliveOnSwipe,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(keepAliveOnSwipe = enabled) }
                            },
                            testTag = "memory_keep_on_swipe_switch"
                        )
                        StealthDivider()
                        StealthSwitchRow(
                            icon = Icons.Rounded.Bolt,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.memoryWakeLockTitle,
                            subtitle = strings.memoryWakeLockDesc,
                            checked = stealth.holdWakeLock,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(holdWakeLock = enabled) }
                            },
                            testTag = "memory_wakelock_switch"
                        )
                        StealthDivider()
                        StealthActionRow(
                            icon = Icons.Outlined.VpnKey,
                            iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.memoryAlwaysOnTitle,
                            subtitle = strings.memoryAlwaysOnDesc,
                            onClick = { RootSystemHelper.openSystemVpnSettings(context) },
                            testTag = "memory_always_on_row"
                        )
                    }
                }

                // 4. Hide Connections — Without Root
                item {
                    StealthSectionBlock(
                        title = strings.stealthSectionHideNoRoot,
                        badge = strings.stealthBadgeNoRoot,
                        badgeIsRoot = false
                    ) {
                        StealthSwitchRow(
                            icon = Icons.Outlined.VisibilityOff,
                            iconBg = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            title = strings.stealthExcludeRecentsTitle,
                            subtitle = strings.stealthExcludeRecentsDesc,
                            checked = stealth.excludeFromRecents,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(excludeFromRecents = enabled) }
                            },
                            testTag = "stealth_exclude_recents_switch"
                        )
                        StealthDivider()
                        StealthSwitchRow(
                            icon = Icons.Outlined.ScreenshotMonitor,
                            iconBg = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                            title = strings.stealthBlockScreenshotsTitle,
                            subtitle = strings.stealthBlockScreenshotsDesc,
                            checked = stealth.blockScreenshots,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(blockScreenshots = enabled) }
                            },
                            testTag = "stealth_block_screenshots_switch"
                        )
                        StealthDivider()
                        StealthSwitchRow(
                            icon = Icons.Outlined.NotificationsOff,
                            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            title = strings.stealthDiscreetNotifTitle,
                            subtitle = strings.stealthDiscreetNotifDesc,
                            checked = stealth.discreetNotification,
                            onCheckedChange = { enabled ->
                                onUpdateStealth { it.copy(discreetNotification = enabled) }
                            },
                            testTag = "stealth_discreet_notif_switch"
                        )
                        StealthDivider()
                        StealthActionRow(
                            icon = Icons.Outlined.Security,
                            iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = strings.stealthOpenNotifChannel,
                            subtitle = strings.stealthOpenNotifChannelDesc,
                            onClick = {
                                val targetChannel = if (stealth.discreetNotification) {
                                    HasuapVpnService.SILENT_CHANNEL_ID
                                } else {
                                    HasuapVpnService.CHANNEL_ID
                                }
                                RootSystemHelper.openNotificationChannelSettings(context, targetChannel)
                            },
                            testTag = "stealth_open_notif_channel_row"
                        )
                    }
                }

                // 5. Collapsible Optional Root Tools
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { rootExpanded = !rootExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("stealth_root_expand_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Outlined.AdminPanelSettings,
                                containerColor = if (rootStatus.granted) {
                                    semantic.pingFast.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                contentColor = if (rootStatus.granted) {
                                    semantic.pingFast
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.stealthRootSectionHeader,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.stealthRootSectionHintCollapsed,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (rootExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = strings.stealthRootSectionHeader,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (rootExpanded) {
                    // 5a. Root status card
                    item {
                        val statusTint = when {
                            rootStatus.granted -> semantic.pingFast
                            rootStatus.checked -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val statusText = when {
                            rootStatus.granted -> strings.stealthRootStatusGranted
                            rootStatus.checked -> strings.stealthRootStatusDenied
                            else -> strings.stealthRootStatusUnknown
                        }
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = when {
                                        rootStatus.granted -> Icons.Rounded.CheckCircle
                                        rootStatus.checked -> Icons.Rounded.Warning
                                        else -> Icons.Outlined.AdminPanelSettings
                                    },
                                    containerColor = statusTint.copy(alpha = 0.14f),
                                    contentColor = statusTint
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.stealthRootCardTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusTint
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onCheckRoot,
                                    enabled = !rootStatus.checking && !isRunningRootAction,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("stealth_check_root_btn")
                                ) {
                                    if (rootStatus.checking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = if (rootStatus.checked) strings.stealthRootRecheckBtn
                                            else strings.stealthRootCheckBtn,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5b. Hide Connections — With Root
                    item {
                        StealthSectionBlock(
                            title = strings.stealthSectionHideRoot,
                            badge = strings.stealthBadgeRoot,
                            badgeIsRoot = true
                        ) {
                            StealthSwitchRow(
                                icon = Icons.Rounded.Hub,
                                iconBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                iconTint = MaterialTheme.colorScheme.onErrorContainer,
                                title = strings.stealthRootGlobalProxyTitle,
                                subtitle = strings.stealthRootGlobalProxyDesc,
                                checked = stealth.rootGlobalProxy,
                                onCheckedChange = { enabled ->
                                    onUpdateStealth { it.copy(rootGlobalProxy = enabled) }
                                },
                                testTag = "stealth_root_global_proxy_switch"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onClearRootGlobalProxy,
                                    enabled = !isRunningRootAction,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("stealth_root_reset_proxy_btn")
                                ) {
                                    Text(
                                        text = strings.stealthRootResetProxyBtn,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            StealthDivider()

                            RootDualActionRow(
                                icon = Icons.Outlined.VisibilityOff,
                                title = strings.stealthRootHideVpnIconTitle,
                                subtitle = strings.stealthRootHideVpnIconDesc,
                                primaryLabel = strings.stealthRootHideBtn,
                                secondaryLabel = strings.stealthRootShowBtn,
                                enabled = !isRunningRootAction,
                                highlightPrimary = rootStatus.vpnIconHidden == true,
                                onPrimary = { onSetRootVpnIconHidden(true) },
                                onSecondary = { onSetRootVpnIconHidden(false) },
                                primaryTag = "stealth_root_hide_vpn_btn",
                                secondaryTag = "stealth_root_show_vpn_btn"
                            )
                        }
                    }

                    // 5c. Anti-Kill / Memory — With Root
                    item {
                        StealthSectionBlock(
                            title = strings.stealthSectionMemoryRoot,
                            badge = strings.stealthBadgeRoot,
                            badgeIsRoot = true
                        ) {
                            RootDualActionRow(
                                icon = Icons.Outlined.BatteryChargingFull,
                                title = strings.memoryRootDozeTitle,
                                subtitle = strings.memoryRootDozeDesc,
                                primaryLabel = strings.memoryRootAllowBtn,
                                secondaryLabel = strings.memoryRootResetBtn,
                                enabled = !isRunningRootAction,
                                onPrimary = { onApplyRootDozeWhitelist(true) },
                                onSecondary = { onApplyRootDozeWhitelist(false) },
                                primaryTag = "memory_root_doze_allow_btn",
                                secondaryTag = "memory_root_doze_reset_btn"
                            )
                            StealthDivider()
                            RootDualActionRow(
                                icon = Icons.Outlined.AdminPanelSettings,
                                title = strings.memoryRootBgTitle,
                                subtitle = strings.memoryRootBgDesc,
                                primaryLabel = strings.memoryRootAllowBtn,
                                secondaryLabel = strings.memoryRootResetBtn,
                                enabled = !isRunningRootAction,
                                onPrimary = { onApplyRootBgUnrestricted(true) },
                                onSecondary = { onApplyRootBgUnrestricted(false) },
                                primaryTag = "memory_root_bg_allow_btn",
                                secondaryTag = "memory_root_bg_reset_btn"
                            )
                            StealthDivider()
                            StealthSwitchRow(
                                icon = Icons.Outlined.Memory,
                                iconBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                iconTint = MaterialTheme.colorScheme.onErrorContainer,
                                title = strings.memoryRootOomAutoTitle,
                                subtitle = strings.memoryRootOomAutoDesc,
                                checked = stealth.rootOomProtect,
                                onCheckedChange = { enabled ->
                                    onUpdateStealth { it.copy(rootOomProtect = enabled) }
                                },
                                testTag = "memory_root_oom_auto_switch"
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onApplyRootOomNow,
                                    enabled = !isRunningRootAction,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("memory_root_oom_now_btn")
                                ) {
                                    Text(
                                        text = strings.memoryRootOomNowBtn,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
internal fun TunnelModeSegmentedPill(
    selected: TunnelMode,
    tunLabel: String,
    proxyLabel: String,
    onSelect: (TunnelMode) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(TunnelMode.TUN, tunLabel, Icons.Rounded.VpnKey),
                Triple(TunnelMode.PROXY, proxyLabel, Icons.Rounded.Hub)
            ).forEach { (mode, label, icon) ->
                val isSelected = selected == mode
                val bg by animateColorAsState(
                    targetValue = when {
                        isSelected && mode == TunnelMode.PROXY -> MaterialTheme.colorScheme.tertiaryContainer
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        else -> Color.Transparent
                    },
                    animationSpec = tween(180),
                    label = "tunnel_mode_bg_${mode.key}"
                )
                val fg by animateColorAsState(
                    targetValue = when {
                        isSelected && mode == TunnelMode.PROXY -> MaterialTheme.colorScheme.onTertiaryContainer
                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "tunnel_mode_fg_${mode.key}"
                )
                Surface(
                    onClick = { onSelect(mode) },
                    color = bg,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .then(if (compact) Modifier else Modifier.weight(1f))
                        .heightIn(min = if (compact) 40.dp else 44.dp)
                        .testTag(if (compact) "dashboard_tunnel_mode_${mode.key}" else "stealth_tunnel_mode_${mode.key}")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (compact) 14.dp else 16.dp,
                            vertical = if (compact) 7.dp else 10.dp
                        ),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(if (compact) 15.dp else 17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            color = fg,
                            style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                                .copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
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
private fun StealthSectionBlock(
    title: String,
    badge: String?,
    badgeIsRoot: Boolean = false,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (badgeIsRoot) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!badge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (badgeIsRoot) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (badgeIsRoot) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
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
private fun StealthSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBadge(icon = icon, containerColor = iconBg, contentColor = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.minimumInteractiveComponentSize()
        )
    }
}

@Composable
private fun StealthActionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBadge(icon = icon, containerColor = iconBg, contentColor = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun RootDualActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    primaryLabel: String,
    secondaryLabel: String,
    enabled: Boolean,
    highlightPrimary: Boolean = false,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    primaryTag: String,
    secondaryTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsIconBadge(
                icon = icon,
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onPrimary,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(primaryTag)
            ) {
                Text(
                    text = if (highlightPrimary) "✓ $primaryLabel" else primaryLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onSecondary,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(secondaryTag)
            ) {
                Text(
                    text = secondaryLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CopyableEndpointRow(
    address: String,
    onCopy: () -> Unit
) {
    Surface(
        onClick = onCopy,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = address,
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.ContentCopy,
                contentDescription = address,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StealthDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}
