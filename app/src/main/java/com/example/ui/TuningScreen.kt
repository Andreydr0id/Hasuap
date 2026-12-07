package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.IncyPreset
import com.example.model.TunnelSettings
import com.example.model.WarpEndpointResult
import com.example.model.WarpMode
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TuningScreen(
    settings: TunnelSettings,
    isRegisteringWarp: Boolean,
    isScanningWarp: Boolean,
    warpScanResults: List<WarpEndpointResult>,
    onApplyPreset: (IncyPreset) -> Unit,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onRegisterWarp: () -> Unit,
    onScanWarpEndpoints: () -> Unit,
    onSaveWarpAsNode: () -> Unit,
    requestedTab: Int? = null,
    onConsumeRequestedTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 2)
            onConsumeRequestedTab()
        }
    }

    val tabs = listOf(
        strings.tuningPresets,
        strings.tuningTls,
        strings.tuningWarp
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            Text(
                text = strings.navTuning,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )

            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("tuning_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> PresetsTab(settings = settings, onApplyPreset = onApplyPreset)
                1 -> TlsTricksTab(settings = settings, onUpdateSettings = onUpdateSettings)
                2 -> WarpTab(
                    settings = settings,
                    isRegistering = isRegisteringWarp,
                    isScanning = isScanningWarp,
                    scanResults = warpScanResults,
                    onUpdateSettings = onUpdateSettings,
                    onRegisterWarp = onRegisterWarp,
                    onScanEndpoints = onScanWarpEndpoints,
                    onSaveAsNode = onSaveWarpAsNode
                )
            }
        }
    }
}

@Composable
private fun PresetsTab(
    settings: TunnelSettings,
    onApplyPreset: (IncyPreset) -> Unit
) {
    val strings = LocalStrings.current
    val presetItems = listOf(
        Triple(IncyPreset.BALANCED, Icons.Rounded.Tune, strings.presetBalanced to strings.presetBalancedDesc),
        Triple(IncyPreset.ANTI_DPI, Icons.Rounded.Shield, strings.presetAntiDpi to strings.presetAntiDpiDesc),
        Triple(IncyPreset.WARP_CHAIN, Icons.Rounded.Public, strings.presetWarpChain to strings.presetWarpChainDesc),
        Triple(IncyPreset.REGIONAL, Icons.Rounded.Language, strings.presetRegional to strings.presetRegionalDesc),
        Triple(IncyPreset.GLOBAL, Icons.Rounded.Security, strings.presetGlobal to strings.presetGlobalDesc),
    )

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = strings.presetSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(presetItems) { (preset, icon, copy) ->
            val active = settings.presetEnum == preset
            Card(
                onClick = { onApplyPreset(preset) },
                shape = RoundedCornerShape(22.dp),
                border = if (active) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary) else null,
                colors = CardDefaults.cardColors(
                    containerColor = if (active)
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.testTag("preset_${preset.key}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(copy.first, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = copy.second,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (active) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.applied,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TlsTricksTab(
    settings: TunnelSettings,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit
) {
    val strings = LocalStrings.current
    val tls = settings.tlsConfig
    val fingerprints = listOf("chrome", "firefox", "safari", "ios", "android", "edge", "random", "randomized")
    val muxProtocols = listOf("h2mux", "smux", "yamux")

    var fragPackets by remember(tls.fragmentPackets) { mutableStateOf(tls.fragmentPackets) }
    var fragLen by remember(tls.fragmentLength) { mutableStateOf(tls.fragmentLength) }
    var fragInt by remember(tls.fragmentInterval) { mutableStateOf(tls.fragmentInterval) }
    var padSize by remember(tls.paddingSize) { mutableStateOf(tls.paddingSize) }
    var echConfig by remember(tls.echConfig) { mutableStateOf(tls.echConfig) }
    var alpn by remember(tls.alpn) { mutableStateOf(tls.alpn) }
    var muxStreams by remember(tls.muxMaxStreams) { mutableStateOf(tls.muxMaxStreams.toString()) }

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // TLS Fragment
        item {
            TuningSectionCard {
                SwitchRow(
                    title = strings.tlsFragmentTitle,
                    subtitle = strings.tlsFragmentDesc,
                    checked = tls.fragmentEnabled,
                    onCheckedChange = { checked ->
                        onUpdateSettings {
                            it.copy(
                                activePreset = IncyPreset.CUSTOM.key,
                                tlsConfig = it.tlsConfig.copy(fragmentEnabled = checked)
                            )
                        }
                    }
                )
                if (tls.fragmentEnabled) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = fragPackets,
                        onValueChange = { fragPackets = it },
                        label = { Text(strings.tlsPackets) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fragLen,
                            onValueChange = { fragLen = it },
                            label = { Text(strings.tlsLength) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = fragInt,
                            onValueChange = { fragInt = it },
                            label = { Text(strings.tlsInterval) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    activePreset = IncyPreset.CUSTOM.key,
                                    tlsConfig = it.tlsConfig.copy(
                                        fragmentPackets = fragPackets.ifBlank { "tlshello" },
                                        fragmentLength = fragLen.ifBlank { "10-30" },
                                        fragmentInterval = fragInt.ifBlank { "10-20" }
                                    )
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text(strings.save, maxLines = 1, softWrap = false) }
                }
            }
        }

        // Hiddify TLS Tricks
        item {
            TuningSectionCard {
                SwitchRow(
                    title = strings.tlsRecordFrag,
                    subtitle = strings.tlsRecordFragDesc,
                    checked = tls.recordFragmentEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings {
                            it.copy(
                                activePreset = IncyPreset.CUSTOM.key,
                                tlsConfig = it.tlsConfig.copy(recordFragmentEnabled = v)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = strings.tlsMixedSni,
                    subtitle = strings.tlsMixedSniDesc,
                    checked = tls.mixedCaseSni,
                    onCheckedChange = { v ->
                        onUpdateSettings {
                            it.copy(
                                activePreset = IncyPreset.CUSTOM.key,
                                tlsConfig = it.tlsConfig.copy(mixedCaseSni = v)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = strings.tlsPadding,
                    subtitle = strings.tlsPaddingDesc,
                    checked = tls.paddingEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings {
                            it.copy(
                                activePreset = IncyPreset.CUSTOM.key,
                                tlsConfig = it.tlsConfig.copy(paddingEnabled = v)
                            )
                        }
                    }
                )
                if (tls.paddingEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = padSize,
                            onValueChange = { padSize = it },
                            label = { Text(strings.tlsPaddingSize) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                onUpdateSettings {
                                    it.copy(tlsConfig = it.tlsConfig.copy(paddingSize = padSize.ifBlank { "100-200" }))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) { Text(strings.save, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }

        // uTLS Fingerprint, ALPN & ECH
        item {
            TuningSectionCard {
                Text(strings.tlsUtlsFp, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fingerprints.forEach { fp ->
                        FilterChip(
                            selected = tls.utlsFingerprint == fp,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        tlsConfig = it.tlsConfig.copy(utlsFingerprint = fp)
                                    )
                                }
                            },
                            label = { Text(fp) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = alpn,
                        onValueChange = { alpn = it },
                        label = { Text(strings.fieldAlpn) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(alpn = alpn)) }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) { Text(strings.save, maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = strings.tlsEch,
                    subtitle = strings.tlsEchDesc,
                    checked = tls.echEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(echEnabled = v)) }
                    }
                )
                if (tls.echEnabled) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = echConfig,
                        onValueChange = { echConfig = it },
                        label = { Text(strings.tlsEchConfig) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(
                        onClick = {
                            onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(echConfig = echConfig)) }
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text(strings.save, maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(8.dp))
                SwitchRow(
                    title = strings.fieldAllowInsecure,
                    subtitle = null,
                    checked = tls.allowInsecure,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(allowInsecure = v)) }
                    }
                )
            }
        }

        // Multiplex & TCP Brutal
        item {
            TuningSectionCard {
                SwitchRow(
                    title = strings.tlsMuxTitle,
                    subtitle = strings.tlsMuxDesc,
                    checked = tls.muxEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(muxEnabled = v)) }
                    }
                )
                if (tls.muxEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(strings.tlsMuxProtocol, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        muxProtocols.forEach { proto ->
                            FilterChip(
                                selected = tls.muxProtocol == proto,
                                onClick = {
                                    onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(muxProtocol = proto)) }
                                },
                                label = { Text(proto, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = muxStreams,
                            onValueChange = { muxStreams = it.filter(Char::isDigit).take(2) },
                            label = { Text(strings.tlsMuxStreams) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val n = muxStreams.toIntOrNull()?.coerceIn(1, 64) ?: 8
                                onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(muxMaxStreams = n)) }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) { Text(strings.save, maxLines = 1, softWrap = false) }
                    }
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(
                        title = strings.tlsMuxPadding,
                        subtitle = null,
                        checked = tls.muxPadding,
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(muxPadding = v)) }
                        }
                    )
                    SwitchRow(
                        title = strings.tlsBrutal,
                        subtitle = null,
                        checked = tls.brutalEnabled,
                        onCheckedChange = { v ->
                            onUpdateSettings { it.copy(tlsConfig = it.tlsConfig.copy(brutalEnabled = v)) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun WarpTab(
    settings: TunnelSettings,
    isRegistering: Boolean,
    isScanning: Boolean,
    scanResults: List<WarpEndpointResult>,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onRegisterWarp: () -> Unit,
    onScanEndpoints: () -> Unit,
    onSaveAsNode: () -> Unit
) {
    val strings = LocalStrings.current
    val warp = settings.warpConfig

    var endpoint by remember(warp.endpoint) { mutableStateOf(warp.endpoint) }
    var privKey by remember(warp.privateKey) { mutableStateOf(warp.privateKey) }
    var peerKey by remember(warp.peerPublicKey) { mutableStateOf(warp.peerPublicKey) }
    var ipv4 by remember(warp.ipv4) { mutableStateOf(warp.ipv4) }
    var ipv6 by remember(warp.ipv6) { mutableStateOf(warp.ipv6) }
    var reserved by remember(warp.reserved) { mutableStateOf(warp.reserved) }
    var license by remember(warp.licenseKey) { mutableStateOf(warp.licenseKey) }
    var mtu by remember(warp.mtu) { mutableStateOf(warp.mtu.toString()) }
    var noiseCount by remember(warp.noiseCount) { mutableStateOf(warp.noiseCount) }
    var noiseSize by remember(warp.noiseSize) { mutableStateOf(warp.noiseSize) }
    var noiseDelay by remember(warp.noiseDelay) { mutableStateOf(warp.noiseDelay) }

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TuningSectionCard {
                SwitchRow(
                    title = strings.warpEnableTitle,
                    subtitle = strings.warpEnableDesc,
                    checked = warp.enabled,
                    onCheckedChange = { v ->
                        onUpdateSettings {
                            it.copy(
                                activePreset = IncyPreset.CUSTOM.key,
                                warpConfig = it.warpConfig.copy(enabled = v)
                            )
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                Text(strings.warpModeTitle, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        WarpMode.DIRECT to strings.warpModeDirect,
                        WarpMode.WARP_TO_PROXY to strings.warpModeWarpToProxy,
                        WarpMode.PROXY_TO_WARP to strings.warpModeProxyToWarp,
                        WarpMode.WARP_IN_WARP to strings.warpModeWarpInWarp
                    )
                    modes.forEach { (mode, label) ->
                        FilterChip(
                            selected = warp.modeEnum == mode,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        warpConfig = it.warpConfig.copy(mode = mode.key)
                                    )
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRegisterWarp,
                        enabled = !isRegistering,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("warp_auto_register_button")
                    ) {
                        if (isRegistering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.warpRegistering, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.warpAutoRegister, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    FilledTonalButton(
                        onClick = onScanEndpoints,
                        enabled = !isScanning,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("warp_scan_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.warpScanEndpoints, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (scanResults.isNotEmpty()) {
            item {
                TuningSectionCard {
                    Text(strings.warpScanEndpoints, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    scanResults.take(6).forEach { res ->
                        Surface(
                            onClick = {
                                endpoint = res.endpoint
                                onUpdateSettings { it.copy(warpConfig = it.warpConfig.copy(endpoint = res.endpoint)) }
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(res.endpoint, style = MonoTextStyle)
                                PingBadge(pingMs = res.pingMs)
                            }
                        }
                    }
                }
            }
        }

        item {
            TuningSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        label = { Text(strings.warpEndpoint) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = privKey,
                        onValueChange = { privKey = it },
                        label = { Text(strings.warpPrivateKey) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = peerKey,
                        onValueChange = { peerKey = it },
                        label = { Text(strings.warpPeerKey) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = ipv4,
                            onValueChange = { ipv4 = it },
                            label = { Text(strings.warpIpv4) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mtu,
                            onValueChange = { mtu = it.filter(Char::isDigit).take(4) },
                            label = { Text(strings.warpMtu) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(108.dp)
                        )
                    }
                    OutlinedTextField(
                        value = ipv6,
                        onValueChange = { ipv6 = it },
                        label = { Text(strings.warpIpv6) },
                        singleLine = true,
                        textStyle = MonoTextStyle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = reserved,
                            onValueChange = { reserved = it },
                            label = { Text(strings.warpReserved) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = license,
                            onValueChange = { license = it },
                            label = { Text(strings.warpLicense) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        warpConfig = it.warpConfig.copy(
                                            endpoint = endpoint.trim().ifBlank { "162.159.192.1:2408" },
                                            privateKey = privKey.trim(),
                                            peerPublicKey = peerKey.trim(),
                                            ipv4 = ipv4.trim(),
                                            ipv6 = ipv6.trim(),
                                            reserved = reserved.trim().ifBlank { "0,0,0" },
                                            licenseKey = license.trim(),
                                            mtu = mtu.toIntOrNull()?.coerceIn(1200, 1500) ?: 1280
                                        )
                                    )
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(strings.save, maxLines = 1, softWrap = false)
                        }
                        if (warp.privateKey.isNotBlank()) {
                            OutlinedButton(
                                onClick = onSaveAsNode,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.warpAddAsNode, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // WARP Noise / AmneziaWG packets
        item {
            TuningSectionCard {
                SwitchRow(
                    title = strings.warpNoiseTitle,
                    subtitle = strings.warpNoiseDesc,
                    checked = warp.noiseEnabled,
                    onCheckedChange = { v ->
                        onUpdateSettings { it.copy(warpConfig = it.warpConfig.copy(noiseEnabled = v)) }
                    }
                )
                if (warp.noiseEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("m1", "m2", "m3", "m4", "m5", "m6").forEach { m ->
                            FilterChip(
                                selected = warp.noiseMode == m,
                                onClick = {
                                    onUpdateSettings { it.copy(warpConfig = it.warpConfig.copy(noiseMode = m)) }
                                },
                                label = { Text(m, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = noiseCount,
                            onValueChange = { noiseCount = it },
                            label = { Text(strings.warpNoiseCount) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = noiseSize,
                            onValueChange = { noiseSize = it },
                            label = { Text(strings.warpNoiseSize) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = noiseDelay,
                            onValueChange = { noiseDelay = it },
                            label = { Text(strings.warpNoiseDelay) },
                            singleLine = true,
                            textStyle = MonoTextStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    warpConfig = it.warpConfig.copy(
                                        noiseCount = noiseCount.ifBlank { "5-10" },
                                        noiseSize = noiseSize.ifBlank { "10-30" },
                                        noiseDelay = noiseDelay.ifBlank { "10-20" }
                                    )
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) { Text(strings.save, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

@Composable
private fun TuningSectionCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
