package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LatencyProber
import com.example.core.ServiceReachabilityChecker
import com.example.data.LocalAppPrefs
import com.example.i18n.LocalStrings
import com.example.model.AutoSelectConfig
import com.example.model.AutoSelectStrategy
import com.example.model.CustomServiceTile
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoSelectSettingsSubScreen(
    settings: TunnelSettings,
    profiles: List<VpnProfile>,
    selectedProfileId: String?,
    customServiceTiles: List<CustomServiceTile> = emptyList(),
    isPingingAll: Boolean,
    pingAutoRefreshEnabled: Boolean = true,
    pingAutoRefreshMinutes: Int = LocalAppPrefs.DEFAULT_PING_AUTO_REFRESH_MIN,
    onPingAll: () -> Unit,
    onSaveAutoSelectSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onSavePingAutoRefresh: (Boolean, Int) -> Unit = { _, _ -> },
    onAutoPickForService: (serviceId: String, customUrl: String) -> Unit = { _, _ -> },
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current

    var endpoint by remember(settings.urlTestEndpoint) { mutableStateOf(settings.urlTestEndpoint) }
    var intervalStr by remember(settings.urlTestIntervalSec) { mutableStateOf(settings.urlTestIntervalSec.toString()) }
    var urlTestTolStr by remember(settings.urlTestToleranceMs) { mutableStateOf(settings.urlTestToleranceMs.toString()) }

    val rules = settings.autoSelectConfig
    var selectedStrategy by remember(rules.strategy) { mutableStateOf(rules.strategyEnum) }
    var fallbackTolStr by remember(rules.fallbackToleranceMs) { mutableStateOf(rules.fallbackToleranceMs.toString()) }
    var maxPingStr by remember(rules.maxPingMs) { mutableStateOf(rules.maxPingMs.toString()) }
    var autoProbeOnConnect by remember(rules.autoProbeOnConnect) { mutableStateOf(rules.autoProbeOnConnect) }
    var realProxyUrlTest by remember(rules.realProxyUrlTest) { mutableStateOf(rules.realProxyUrlTest) }
    var pingTtlSec by remember(rules.pingTtlSec) { mutableStateOf(rules.sanitizedPingTtlSec()) }
    var antiFlapPenalty by remember(rules.antiFlapPenalty) { mutableStateOf(rules.antiFlapPenalty) }
    var excludeNoiseNodes by remember(rules.excludeNoiseNodes) { mutableStateOf(rules.excludeNoiseNodes) }
    var preferFavorites by remember(rules.preferFavorites) { mutableStateOf(rules.preferFavorites) }
    var fallbackSortByPing by remember(rules.fallbackSortByPing) { mutableStateOf(rules.fallbackSortByPing) }
    var interruptConnections by remember(rules.interruptConnectionsOnSwitch) { mutableStateOf(rules.interruptConnectionsOnSwitch) }
    var preferredRegions by remember(rules.preferredRegions) { mutableStateOf(rules.preferredRegions) }
    var excludeKeywords by remember(rules.excludeNameKeywords) { mutableStateOf(rules.excludeNameKeywords) }
    var targetServiceId by remember(rules.targetServiceId) { mutableStateOf(rules.targetServiceId) }
    var targetServiceUrl by remember(rules.targetServiceUrl) { mutableStateOf(rules.targetServiceUrl) }
    var autoPingEnabled by remember(pingAutoRefreshEnabled) { mutableStateOf(pingAutoRefreshEnabled) }
    var autoPingMinStr by remember(pingAutoRefreshMinutes) { mutableStateOf(pingAutoRefreshMinutes.toString()) }

    val customTargets = remember(customServiceTiles) {
        customServiceTiles.mapNotNull { it.toServiceTarget() }
    }

    val draftSettings = remember(
        settings,
        selectedStrategy,
        endpoint,
        intervalStr,
        urlTestTolStr,
        fallbackTolStr,
        maxPingStr,
        autoProbeOnConnect,
        realProxyUrlTest,
        pingTtlSec,
        antiFlapPenalty,
        excludeNoiseNodes,
        preferFavorites,
        fallbackSortByPing,
        interruptConnections,
        preferredRegions,
        excludeKeywords,
        targetServiceId,
        targetServiceUrl
    ) {
        settings.copy(
            urlTestEndpoint = endpoint.trim().ifBlank { "https://www.gstatic.com/generate_204" },
            urlTestIntervalSec = intervalStr.toIntOrNull()?.coerceIn(30, 86400) ?: 300,
            urlTestToleranceMs = urlTestTolStr.toIntOrNull()?.coerceIn(10, 5000) ?: 50,
            autoSelectConfig = AutoSelectConfig(
                strategy = selectedStrategy.key,
                preferFavorites = preferFavorites,
                fallbackSortByPing = fallbackSortByPing,
                fallbackToleranceMs = fallbackTolStr.toIntOrNull()?.coerceIn(50, 5000) ?: 300,
                maxPingMs = maxPingStr.toIntOrNull()?.coerceIn(0, 10000) ?: 0,
                autoProbeOnConnect = autoProbeOnConnect,
                interruptConnectionsOnSwitch = interruptConnections,
                realProxyUrlTest = realProxyUrlTest,
                pingTtlSec = pingTtlSec.coerceIn(0, 86400),
                antiFlapPenalty = antiFlapPenalty,
                excludeNoiseNodes = excludeNoiseNodes,
                preferredRegions = preferredRegions.trim(),
                excludeNameKeywords = excludeKeywords.trim(),
                targetServiceId = targetServiceId.trim(),
                targetServiceUrl = if (targetServiceId.trim() == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
                    targetServiceUrl.trim()
                } else {
                    ""
                }
            )
        )
    }

    val applyStrategyPreset: (AutoSelectStrategy, String) -> Unit = { strategy, label ->
        val tuned = draftSettings.applyAutoSelectStrategy(strategy)
        selectedStrategy = strategy
        endpoint = tuned.urlTestEndpoint
        intervalStr = tuned.urlTestIntervalSec.toString()
        urlTestTolStr = tuned.urlTestToleranceMs.toString()
        fallbackTolStr = tuned.autoSelectConfig.fallbackToleranceMs.toString()
        autoProbeOnConnect = tuned.autoSelectConfig.autoProbeOnConnect
        realProxyUrlTest = tuned.autoSelectConfig.realProxyUrlTest
        pingTtlSec = tuned.autoSelectConfig.pingTtlSec
        antiFlapPenalty = tuned.autoSelectConfig.antiFlapPenalty
        excludeNoiseNodes = tuned.autoSelectConfig.excludeNoiseNodes
        fallbackSortByPing = tuned.autoSelectConfig.fallbackSortByPing
        interruptConnections = tuned.autoSelectConfig.interruptConnectionsOnSwitch
        onNotify(String.format(strings.autoSelectStrategyLoaded, label))
    }

    val resolvedServiceTarget = remember(draftSettings.autoSelectConfig, customServiceTiles) {
        draftSettings.autoSelectConfig.resolveTargetService(customServiceTiles)
    }

    val previewWinner = remember(profiles, draftSettings, selectedProfileId) {
        val previewMode = if (settings.selectionModeEnum == SelectionMode.FALLBACK) {
            SelectionMode.FALLBACK.key
        } else {
            SelectionMode.URLTEST.key
        }
        LatencyProber.selectBestNode(
            profiles = profiles,
            settings = draftSettings.copy(selectionMode = previewMode),
            currentSelectedId = selectedProfileId
        )
    }

    val eligibleCount = remember(profiles, draftSettings.autoSelectConfig) {
        if (profiles.isEmpty()) 0
        else LatencyProber.filterAutoCandidates(profiles, draftSettings.autoSelectConfig).size
    }

    Column(modifier = modifier.fillMaxSize()) {
        SettingsSubScreenTopBar(
            title = strings.autoSelectSettingsTitle,
            showBackButton = showBackButton,
            onBack = onBack,
            backTestTag = "autoselect_back_button"
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val sideMargin = LocalHorizontalMargin.current
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = sideMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live preview card
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.autoSelectPreviewTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                if (previewWinner != null) {
                                    val pingText = when {
                                        previewWinner.lastPingMs > 0 -> "${previewWinner.lastPingMs} ms"
                                        previewWinner.lastPingMs == LatencyProber.PING_TIMEOUT -> strings.pingTimeout
                                        else -> strings.pingUntested
                                    }
                                    val speedLabel = formatSpeedLabel(previewWinner.lastSpeedKbps, strings)
                                    Text(
                                        text = previewWinner.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${previewWinner.protocol.uppercase()} • $pingText")
                                            if (speedLabel != null) {
                                                append(" • $speedLabel")
                                            }
                                            append(" • $eligibleCount/${profiles.size}")
                                            if (resolvedServiceTarget != null) {
                                                append(" • ")
                                                append(String.format(strings.autoSelectServiceActiveSummary, resolvedServiceTarget.name))
                                            }
                                        },
                                        style = MonoTextStyle.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Text(
                                        text = strings.autoSelectPreviewEmpty,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onPingAll,
                                enabled = !isPingingAll && profiles.isNotEmpty(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("autoselect_ping_now_button")
                            ) {
                                if (isPingingAll) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.Speed,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.autoSelectPingNow, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                // Strategy selector cards (Hiddify Balanced, Max Speed, Fewer Switches)
                item {
                    SubScreenBlockCard(title = strings.autoSelectStrategySection) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StrategyOptionCard(
                                title = strings.autoSelectStrategyHiddifyTitle,
                                description = strings.autoSelectStrategyHiddifyDesc,
                                icon = Icons.Rounded.AutoAwesome,
                                selected = selectedStrategy == AutoSelectStrategy.HIDDIFY,
                                onClick = {
                                    applyStrategyPreset(AutoSelectStrategy.HIDDIFY, strings.autoSelectStrategyHiddifyTitle)
                                },
                                testTag = "autoselect_strategy_hiddify"
                            )
                            StrategyOptionCard(
                                title = strings.autoSelectStrategySpeedTitle,
                                description = strings.autoSelectStrategySpeedDesc,
                                icon = Icons.Rounded.Bolt,
                                selected = selectedStrategy == AutoSelectStrategy.MAX_SPEED,
                                onClick = {
                                    applyStrategyPreset(AutoSelectStrategy.MAX_SPEED, strings.autoSelectStrategySpeedTitle)
                                },
                                testTag = "autoselect_strategy_max_speed"
                            )
                            StrategyOptionCard(
                                title = strings.autoSelectStrategyStableTitle,
                                description = strings.autoSelectStrategyStableDesc,
                                icon = Icons.Rounded.VerifiedUser,
                                selected = selectedStrategy == AutoSelectStrategy.FEWER_SWITCHES,
                                onClick = {
                                    applyStrategyPreset(AutoSelectStrategy.FEWER_SWITCHES, strings.autoSelectStrategyStableTitle)
                                },
                                testTag = "autoselect_strategy_fewer_switches"
                            )
                        }
                    }
                }

                // 0. Service-targeted Auto-Selection
                item {
                    val serviceAutoEnabled = targetServiceId.isNotBlank()
                    SubScreenBlockCard(title = strings.autoSelectServiceSection) {
                        Spacer(Modifier.height(6.dp))
                        RuleSwitchRow(
                            title = strings.autoSelectServiceToggleTitle,
                            description = strings.autoSelectServiceToggleDesc,
                            checked = serviceAutoEnabled,
                            onCheckedChange = { checked ->
                                targetServiceId = if (checked) {
                                    targetServiceId.ifBlank { ServiceReachabilityChecker.targets.first().id }
                                } else {
                                    ""
                                }
                            },
                            modifier = Modifier.testTag("autoselect_service_switch")
                        )
                        androidx.compose.animation.AnimatedVisibility(visible = serviceAutoEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = targetServiceId == ServiceReachabilityChecker.CUSTOM_TARGET_ID,
                                        onClick = { targetServiceId = ServiceReachabilityChecker.CUSTOM_TARGET_ID },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text(strings.servicePickerCustomChip, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("autoselect_service_chip_custom")
                                    )
                                    customTargets.forEach { target ->
                                        FilterChip(
                                            selected = targetServiceId == target.id,
                                            onClick = { targetServiceId = target.id },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            label = { Text(target.name, maxLines = 1, softWrap = false) },
                                            modifier = Modifier.testTag("autoselect_service_chip_${target.id}")
                                        )
                                    }
                                    ServiceReachabilityChecker.targets.forEach { target ->
                                        FilterChip(
                                            selected = targetServiceId == target.id,
                                            onClick = { targetServiceId = target.id },
                                            label = { Text(target.name, maxLines = 1, softWrap = false) },
                                            modifier = Modifier.testTag("autoselect_service_chip_${target.id}")
                                        )
                                    }
                                }

                                if (targetServiceId == ServiceReachabilityChecker.CUSTOM_TARGET_ID) {
                                    val isInvalidCustom = targetServiceUrl.isNotBlank() &&
                                        ServiceReachabilityChecker.buildCustomTarget(targetServiceUrl) == null
                                    OutlinedTextField(
                                        value = targetServiceUrl,
                                        onValueChange = { targetServiceUrl = it },
                                        label = { Text(strings.servicePickerCustomLabel) },
                                        placeholder = { Text(strings.autoSelectServiceCustomHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        isError = isInvalidCustom,
                                        supportingText = if (isInvalidCustom) {
                                            { Text(strings.servicePickerCustomInvalid) }
                                        } else null,
                                        singleLine = true,
                                        textStyle = MonoTextStyle,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("autoselect_service_custom_url_input")
                                    )
                                }

                                val canPickNow = profiles.isNotEmpty() && (
                                    targetServiceId != ServiceReachabilityChecker.CUSTOM_TARGET_ID ||
                                        ServiceReachabilityChecker.buildCustomTarget(targetServiceUrl) != null
                                    )
                                FilledTonalButton(
                                    onClick = { onAutoPickForService(targetServiceId, targetServiceUrl) },
                                    enabled = canPickNow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("autoselect_service_pick_connect_button")
                                ) {
                                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.autoSelectServicePickAction, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                // 1. Probing & Auto-Ping Schedule
                item {
                    SubScreenBlockCard(title = strings.autoSelectPingSection) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = endpoint,
                            onValueChange = { endpoint = it },
                            label = { Text(strings.urlTestUrl) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_endpoint_input")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.urlTestUrlHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        val endpointPresets = listOf(
                            "Google 204" to "https://www.gstatic.com/generate_204",
                            "Cloudflare" to "https://cp.cloudflare.com/generate_204",
                            "Apple" to "https://captive.apple.com/hotspot-detect.html",
                            "Firefox" to "https://detectportal.firefox.com/success.txt"
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            endpointPresets.forEach { (label, url) ->
                                FilterChip(
                                    selected = endpoint.trim().equals(url, ignoreCase = true),
                                    onClick = { endpoint = url },
                                    label = { Text(label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = intervalStr,
                            onValueChange = { intervalStr = it.filter(Char::isDigit).take(5) },
                            label = { Text(strings.urlTestInterval) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_interval_input")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.urlTestIntervalHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RuleSwitchRow(
                            title = strings.autoSelectRealUrlTestTitle,
                            description = strings.autoSelectRealUrlTestDesc,
                            checked = realProxyUrlTest,
                            onCheckedChange = { realProxyUrlTest = it },
                            modifier = Modifier.testTag("autoselect_real_urltest_switch")
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = strings.autoSelectPingTtlLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        val ttlOptions = listOf(60, 180, 300, 600, 900, 0)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ttlOptions.forEach { ttl ->
                                val chipLabel = if (ttl == 0) {
                                    strings.autoSelectPingTtlOff
                                } else {
                                    "${ttl / 60} ${strings.autoPingMinSuffix}"
                                }
                                FilterChip(
                                    selected = pingTtlSec == ttl,
                                    onClick = { pingTtlSec = ttl },
                                    label = { Text(chipLabel, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("autoselect_ttl_chip_$ttl")
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RuleSwitchRow(
                            title = strings.autoPingTitle,
                            description = strings.autoPingDesc,
                            checked = autoPingEnabled,
                            onCheckedChange = { autoPingEnabled = it },
                            modifier = Modifier.testTag("autoselect_autoping_switch")
                        )
                        androidx.compose.animation.AnimatedVisibility(visible = autoPingEnabled) {
                            Column {
                                OutlinedTextField(
                                    value = autoPingMinStr,
                                    onValueChange = { autoPingMinStr = it.filter(Char::isDigit).take(4) },
                                    label = { Text(strings.autoPingIntervalLabel) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("autoselect_autoping_minutes_input")
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(1, 3, 5, 10, 15, 30).forEach { mins ->
                                        FilterChip(
                                            selected = (autoPingMinStr.toIntOrNull() ?: LocalAppPrefs.DEFAULT_PING_AUTO_REFRESH_MIN) == mins,
                                            onClick = { autoPingMinStr = mins.toString() },
                                            label = {
                                                Text(
                                                    text = "$mins ${strings.autoPingMinSuffix}",
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            modifier = Modifier.testTag("autoselect_autoping_preset_$mins")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Switch Thresholds (UrlTest vs Fallback + Max Ping)
                item {
                    SubScreenBlockCard(title = strings.autoSelectThresholdsSection) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = urlTestTolStr,
                            onValueChange = { urlTestTolStr = it.filter(Char::isDigit).take(4) },
                            label = { Text(strings.urlTestTolerance) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_urltest_tolerance_input")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.autoSelectUrlTestToleranceHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(25, 50, 100, 200, 300).forEach { ms ->
                                FilterChip(
                                    selected = urlTestTolStr == ms.toString(),
                                    onClick = { urlTestTolStr = ms.toString() },
                                    label = { Text("$ms ms", maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = fallbackTolStr,
                            onValueChange = { fallbackTolStr = it.filter(Char::isDigit).take(4) },
                            label = { Text(strings.autoSelectFallbackTolerance) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_fallback_tolerance_input")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.autoSelectFallbackToleranceHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(150, 300, 500, 1000).forEach { ms ->
                                FilterChip(
                                    selected = fallbackTolStr == ms.toString(),
                                    onClick = { fallbackTolStr = ms.toString() },
                                    label = { Text("$ms ms", maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = maxPingStr,
                            onValueChange = { maxPingStr = it.filter(Char::isDigit).take(5) },
                            label = { Text(strings.autoSelectMaxPingLabel) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_max_ping_input")
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0, 150, 300, 500, 1000).forEach { cap ->
                                FilterChip(
                                    selected = (maxPingStr.toIntOrNull() ?: 0) == cap,
                                    onClick = { maxPingStr = cap.toString() },
                                    label = {
                                        Text(
                                            text = if (cap == 0) strings.autoSelectNoLimit else "≤ $cap ms",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // 3. Prioritization & Exclusion Rules
                item {
                    SubScreenBlockCard(title = strings.autoSelectRulesSection) {
                        Spacer(Modifier.height(8.dp))

                        RuleSwitchRow(
                            title = strings.autoSelectProbeOnConnectTitle,
                            description = strings.autoSelectProbeOnConnectDesc,
                            checked = autoProbeOnConnect,
                            onCheckedChange = { autoProbeOnConnect = it },
                            modifier = Modifier.testTag("autoselect_probe_on_connect_switch")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        RuleSwitchRow(
                            title = strings.autoSelectAntiFlapTitle,
                            description = strings.autoSelectAntiFlapDesc,
                            checked = antiFlapPenalty,
                            onCheckedChange = { antiFlapPenalty = it },
                            modifier = Modifier.testTag("autoselect_antiflap_switch")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        RuleSwitchRow(
                            title = strings.autoSelectNoiseFilterTitle,
                            description = strings.autoSelectNoiseFilterDesc,
                            checked = excludeNoiseNodes,
                            onCheckedChange = { excludeNoiseNodes = it },
                            modifier = Modifier.testTag("autoselect_noise_filter_switch")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        RuleSwitchRow(
                            title = strings.autoSelectPreferFavTitle,
                            description = strings.autoSelectPreferFavDesc,
                            checked = preferFavorites,
                            onCheckedChange = { preferFavorites = it },
                            modifier = Modifier.testTag("autoselect_prefer_favorites_switch")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        RuleSwitchRow(
                            title = strings.autoSelectFallbackSortTitle,
                            description = strings.autoSelectFallbackSortDesc,
                            checked = fallbackSortByPing,
                            onCheckedChange = { fallbackSortByPing = it },
                            modifier = Modifier.testTag("autoselect_fallback_sort_switch")
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        RuleSwitchRow(
                            title = strings.autoSelectInterruptTitle,
                            description = strings.autoSelectInterruptDesc,
                            checked = interruptConnections,
                            onCheckedChange = { interruptConnections = it },
                            modifier = Modifier.testTag("autoselect_interrupt_switch")
                        )

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = preferredRegions,
                            onValueChange = { preferredRegions = it },
                            label = { Text(strings.autoSelectPreferredRegionsLabel) },
                            placeholder = { Text(strings.autoSelectPreferredRegionsHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_preferred_regions_input")
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("NL, DE", "FI, SE", "US, UK", "JP, SG").forEach { preset ->
                                FilterChip(
                                    selected = preferredRegions.trim().equals(preset, ignoreCase = true),
                                    onClick = {
                                        preferredRegions = if (preferredRegions.trim().equals(preset, ignoreCase = true)) "" else preset
                                    },
                                    label = { Text(preset, maxLines = 1, softWrap = false) }
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = excludeKeywords,
                            onValueChange = { excludeKeywords = it },
                            label = { Text(strings.autoSelectExcludeKeywordsLabel) },
                            placeholder = { Text(strings.autoSelectExcludeKeywordsHint) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autoselect_exclude_keywords_input")
                        )
                        Spacer(Modifier.height(6.dp))
                        FilterChip(
                            selected = excludeKeywords.contains("info", ignoreCase = true) &&
                                excludeKeywords.contains("expire", ignoreCase = true),
                            onClick = {
                                val defaultNoise = "info, expire, трафик, остаток"
                                excludeKeywords = if (excludeKeywords.isBlank()) defaultNoise else ""
                            },
                            label = { Text(strings.autoSelectExcludeInfoPreset, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                // 4. Save / Reset Actions
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onSaveAutoSelectSettings {
                                    it.copy(
                                        urlTestEndpoint = draftSettings.urlTestEndpoint,
                                        urlTestIntervalSec = draftSettings.urlTestIntervalSec,
                                        urlTestToleranceMs = draftSettings.urlTestToleranceMs,
                                        autoSelectConfig = draftSettings.autoSelectConfig
                                    )
                                }
                                val cleanMinutes = (autoPingMinStr.toIntOrNull() ?: LocalAppPrefs.DEFAULT_PING_AUTO_REFRESH_MIN)
                                    .coerceIn(LocalAppPrefs.MIN_PING_AUTO_REFRESH_MIN, LocalAppPrefs.MAX_PING_AUTO_REFRESH_MIN)
                                autoPingMinStr = cleanMinutes.toString()
                                onSavePingAutoRefresh(autoPingEnabled, cleanMinutes)
                                onNotify(strings.autoSelectRulesApplied)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("autoselect_save_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.autoSelectSaveApply, maxLines = 1, softWrap = false)
                        }

                        OutlinedButton(
                            onClick = {
                                selectedStrategy = AutoSelectStrategy.HIDDIFY
                                endpoint = AutoSelectConfig.HIDDIFY_DEFAULT_ENDPOINT
                                intervalStr = "300"
                                urlTestTolStr = "50"
                                fallbackTolStr = "300"
                                maxPingStr = "0"
                                autoProbeOnConnect = true
                                realProxyUrlTest = true
                                pingTtlSec = AutoSelectConfig.DEFAULT_PING_TTL_SEC
                                antiFlapPenalty = true
                                excludeNoiseNodes = true
                                preferFavorites = false
                                fallbackSortByPing = false
                                interruptConnections = false
                                preferredRegions = ""
                                excludeKeywords = ""
                                targetServiceId = ""
                                targetServiceUrl = ""
                                autoPingEnabled = true
                                autoPingMinStr = LocalAppPrefs.DEFAULT_PING_AUTO_REFRESH_MIN.toString()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("autoselect_reset_button")
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.autoSelectResetDefaults, maxLines = 1, softWrap = false)
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun StrategyOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RuleSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
