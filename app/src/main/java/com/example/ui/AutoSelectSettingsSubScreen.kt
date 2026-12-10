package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LatencyProber
import com.example.i18n.LocalStrings
import com.example.model.AutoSelectConfig
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoSelectSettingsSubScreen(
    settings: TunnelSettings,
    profiles: List<VpnProfile>,
    selectedProfileId: String?,
    isPingingAll: Boolean,
    onPingAll: () -> Unit,
    onSaveAutoSelectSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current

    var mode by remember(settings.selectionMode) { mutableStateOf(settings.selectionModeEnum) }
    var endpoint by remember(settings.urlTestEndpoint) { mutableStateOf(settings.urlTestEndpoint) }
    var intervalStr by remember(settings.urlTestIntervalSec) { mutableStateOf(settings.urlTestIntervalSec.toString()) }
    var urlTestTolStr by remember(settings.urlTestToleranceMs) { mutableStateOf(settings.urlTestToleranceMs.toString()) }

    val rules = settings.autoSelectConfig
    var fallbackTolStr by remember(rules.fallbackToleranceMs) { mutableStateOf(rules.fallbackToleranceMs.toString()) }
    var maxPingStr by remember(rules.maxPingMs) { mutableStateOf(rules.maxPingMs.toString()) }
    var autoProbeOnConnect by remember(rules.autoProbeOnConnect) { mutableStateOf(rules.autoProbeOnConnect) }
    var preferFavorites by remember(rules.preferFavorites) { mutableStateOf(rules.preferFavorites) }
    var fallbackSortByPing by remember(rules.fallbackSortByPing) { mutableStateOf(rules.fallbackSortByPing) }
    var interruptConnections by remember(rules.interruptConnectionsOnSwitch) { mutableStateOf(rules.interruptConnectionsOnSwitch) }
    var preferredRegions by remember(rules.preferredRegions) { mutableStateOf(rules.preferredRegions) }
    var excludeKeywords by remember(rules.excludeNameKeywords) { mutableStateOf(rules.excludeNameKeywords) }

    val draftSettings = remember(
        settings,
        mode,
        endpoint,
        intervalStr,
        urlTestTolStr,
        fallbackTolStr,
        maxPingStr,
        autoProbeOnConnect,
        preferFavorites,
        fallbackSortByPing,
        interruptConnections,
        preferredRegions,
        excludeKeywords
    ) {
        settings.copy(
            selectionMode = mode.key,
            urlTestEndpoint = endpoint.trim().ifBlank { "https://www.gstatic.com/generate_204" },
            urlTestIntervalSec = intervalStr.toIntOrNull()?.coerceIn(30, 86400) ?: 300,
            urlTestToleranceMs = urlTestTolStr.toIntOrNull()?.coerceIn(10, 5000) ?: 50,
            autoSelectConfig = AutoSelectConfig(
                preferFavorites = preferFavorites,
                fallbackSortByPing = fallbackSortByPing,
                fallbackToleranceMs = fallbackTolStr.toIntOrNull()?.coerceIn(50, 5000) ?: 300,
                maxPingMs = maxPingStr.toIntOrNull()?.coerceIn(0, 10000) ?: 0,
                autoProbeOnConnect = autoProbeOnConnect,
                interruptConnectionsOnSwitch = interruptConnections,
                preferredRegions = preferredRegions.trim(),
                excludeNameKeywords = excludeKeywords.trim()
            )
        )
    }

    val previewWinner = remember(profiles, draftSettings, selectedProfileId) {
        LatencyProber.selectBestNode(
            profiles = profiles,
            settings = draftSettings,
            currentSelectedId = selectedProfileId
        )
    }

    val eligibleCount = remember(profiles, draftSettings.autoSelectConfig) {
        if (profiles.isEmpty()) 0
        else LatencyProber.filterAutoCandidates(profiles, draftSettings.autoSelectConfig).size
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(strings.autoSelectSettingsTitle) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("autoselect_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.close)
                }
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live preview card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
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
                                    Text(
                                        text = previewWinner.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${previewWinner.protocol.uppercase()} • $pingText • $eligibleCount/${profiles.size}",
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

                // 1. Selection Strategy
                item {
                    SubScreenBlockCard(title = strings.autoSelectStrategySection) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            StrategyChoiceCard(
                                icon = Icons.Outlined.Bolt,
                                title = strings.modeUrlTest,
                                description = strings.autoSelectUrlTestDesc,
                                selected = mode == SelectionMode.URLTEST,
                                onClick = { mode = SelectionMode.URLTEST },
                                modifier = Modifier.testTag("autoselect_strategy_urltest")
                            )
                            StrategyChoiceCard(
                                icon = Icons.Outlined.SwapHoriz,
                                title = strings.modeFallback,
                                description = strings.autoSelectFallbackDesc,
                                selected = mode == SelectionMode.FALLBACK,
                                onClick = { mode = SelectionMode.FALLBACK },
                                modifier = Modifier.testTag("autoselect_strategy_fallback")
                            )
                            StrategyChoiceCard(
                                icon = Icons.Outlined.TouchApp,
                                title = strings.modeManual,
                                description = strings.autoSelectManualDesc,
                                selected = mode == SelectionMode.MANUAL,
                                onClick = { mode = SelectionMode.MANUAL },
                                modifier = Modifier.testTag("autoselect_strategy_manual")
                            )
                        }
                    }
                }

                // 2. Probing & Switch Thresholds
                item {
                    SubScreenBlockCard(title = strings.autoSelectThresholdsSection) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = intervalStr,
                                onValueChange = { intervalStr = it.filter(Char::isDigit).take(5) },
                                label = { Text(strings.urlTestInterval) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("autoselect_interval_input")
                            )
                            OutlinedTextField(
                                value = urlTestTolStr,
                                onValueChange = { urlTestTolStr = it.filter(Char::isDigit).take(4) },
                                label = { Text(strings.urlTestTolerance) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("autoselect_urltest_tolerance_input")
                            )
                        }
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

                        androidx.compose.animation.AnimatedVisibility(visible = mode == SelectionMode.FALLBACK) {
                            Column {
                                Spacer(Modifier.height(10.dp))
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
                            }
                        }

                        Spacer(Modifier.height(10.dp))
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
                                        selectionMode = draftSettings.selectionMode,
                                        urlTestEndpoint = draftSettings.urlTestEndpoint,
                                        urlTestIntervalSec = draftSettings.urlTestIntervalSec,
                                        urlTestToleranceMs = draftSettings.urlTestToleranceMs,
                                        autoSelectConfig = draftSettings.autoSelectConfig
                                    )
                                }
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
                                mode = SelectionMode.URLTEST
                                endpoint = "https://www.gstatic.com/generate_204"
                                intervalStr = "300"
                                urlTestTolStr = "50"
                                fallbackTolStr = "300"
                                maxPingStr = "0"
                                autoProbeOnConnect = true
                                preferFavorites = false
                                fallbackSortByPing = false
                                interruptConnections = false
                                preferredRegions = ""
                                excludeKeywords = ""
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
private fun StrategyChoiceCard(
    icon: ImageVector,
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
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
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            RadioButton(selected = selected, onClick = null)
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
