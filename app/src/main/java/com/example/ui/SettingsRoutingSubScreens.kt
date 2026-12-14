package com.example.ui

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.core.SplitTunnelSearchHelper
import com.example.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.model.IncyPreset
import com.example.model.InstalledAppInfo
import com.example.model.RoutingRule
import com.example.model.RuleAction
import com.example.model.RuleMatchType
import com.example.model.SplitTunnelMode
import com.example.model.TunnelSettings
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutingSettingsSubScreen(
    settings: TunnelSettings,
    rules: List<RoutingRule>,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onAddRule: (RoutingRule) -> Unit,
    onToggleRule: (RoutingRule) -> Unit,
    onDeleteRule: (RoutingRule) -> Unit,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val flags = settings.routingFlags
    var region by remember(flags.regionCode) { mutableStateOf(flags.regionCode) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    if (showAddRuleDialog) {
        AddRuleDialog(
            onConfirm = { rule ->
                onAddRule(rule)
                showAddRuleDialog = false
            },
            onDismiss = { showAddRuleDialog = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        SettingsSubScreenTopBar(
            title = strings.settingsItemRoutingTitle,
            showBackButton = showBackButton,
            onBack = onBack,
            backTestTag = "routing_back_button",
            actions = {
                IconButton(
                    onClick = { showAddRuleDialog = true },
                    modifier = Modifier.testTag("routing_topbar_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = strings.addRule)
                }
            }
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val sideMargin = LocalHorizontalMargin.current
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp),
                contentPadding = PaddingValues(horizontal = sideMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Quick Routing Flags
                item {
                    SubScreenBlockCard(title = strings.routingQuickTitle) {
                        Spacer(Modifier.height(8.dp))
                        RoutingSwitchRow(
                            title = strings.routingBypassLan,
                            checked = flags.bypassLan,
                            onCheckedChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        routingFlags = it.routingFlags.copy(bypassLan = v)
                                    )
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RoutingSwitchRow(
                            title = strings.routingBypassRegion,
                            checked = flags.bypassRegion,
                            onCheckedChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        routingFlags = it.routingFlags.copy(bypassRegion = v)
                                    )
                                }
                            }
                        )
                        if (flags.bypassRegion) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                            ) {
                                OutlinedTextField(
                                    value = region,
                                    onValueChange = { region = it.lowercase().take(4) },
                                    label = { Text(strings.routingRegionCode) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(
                                                activePreset = IncyPreset.CUSTOM.key,
                                                routingFlags = it.routingFlags.copy(regionCode = region.ifBlank { "ru" })
                                            )
                                        }
                                        onNotify(strings.msgSettingsSaved)
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) { Text(strings.save, maxLines = 1, softWrap = false) }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RoutingSwitchRow(
                            title = strings.routingBlockAds,
                            checked = flags.blockAds,
                            onCheckedChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        routingFlags = it.routingFlags.copy(blockAds = v)
                                    )
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RoutingSwitchRow(
                            title = strings.routingBlockQuic,
                            checked = flags.blockQuic,
                            onCheckedChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        routingFlags = it.routingFlags.copy(blockQuic = v)
                                    )
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        RoutingSwitchRow(
                            title = strings.routingGlobalProxy,
                            checked = flags.globalProxy,
                            onCheckedChange = { v ->
                                onUpdateSettings {
                                    it.copy(
                                        activePreset = IncyPreset.CUSTOM.key,
                                        routingFlags = it.routingFlags.copy(globalProxy = v)
                                    )
                                }
                            }
                        )
                    }
                }

                // Custom Routing Rules Header
                item {
                    SectionTitle(
                        title = strings.customRulesTitle,
                        trailing = {
                            FilledTonalButton(
                                onClick = { showAddRuleDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("add_routing_rule_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.addRule, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    )
                }

                if (rules.isEmpty()) {
                    item {
                        SubScreenBlockCard {
                            Text(
                                text = strings.emptyRulesHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(rules, key = { it.id }) { rule ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ProtocolPill(
                                            text = when (rule.actionEnum) {
                                                RuleAction.PROXY -> strings.actionProxy
                                                RuleAction.DIRECT -> strings.actionDirect
                                                RuleAction.BLOCK -> strings.actionBlock
                                            },
                                            containerColor = when (rule.actionEnum) {
                                                RuleAction.PROXY -> MaterialTheme.colorScheme.primaryContainer
                                                RuleAction.DIRECT -> MaterialTheme.colorScheme.secondaryContainer
                                                RuleAction.BLOCK -> MaterialTheme.colorScheme.errorContainer
                                            },
                                            contentColor = when (rule.actionEnum) {
                                                RuleAction.PROXY -> MaterialTheme.colorScheme.onPrimaryContainer
                                                RuleAction.DIRECT -> MaterialTheme.colorScheme.onSecondaryContainer
                                                RuleAction.BLOCK -> MaterialTheme.colorScheme.onErrorContainer
                                            }
                                        )
                                        Text(
                                            text = "${rule.matchType}: ${rule.pattern}",
                                            style = MonoTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleRule(rule) }
                                )
                                IconButton(onClick = { onDeleteRule(rule) }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SplitTunnelSubScreen(
    settings: TunnelSettings,
    installedApps: List<InstalledAppInfo>,
    onUpdateSettings: ((TunnelSettings) -> TunnelSettings) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onToggleSplitPackage: (String) -> Unit,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val sideMargin = LocalHorizontalMargin.current
    val selectedSet = remember(settings.splitTunnelPackages) { settings.splitTunnelPackages.toSet() }
    var query by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onLoadInstalledApps()
    }

    val systemAppCount = remember(installedApps) { installedApps.count { it.isSystem } }

    // Include manually added package IDs even if they have no launcher icon
    val mergedApps = remember(installedApps, selectedSet) {
        val knownPkgs = installedApps.mapTo(HashSet()) { it.packageName }
        val extras = selectedSet
            .filterNot { it in knownPkgs }
            .sorted()
            .map { InstalledAppInfo(packageName = it, label = it, isSystem = false) }
        extras + installedApps
    }

    val knownPkgSet = remember(mergedApps) {
        mergedApps.mapTo(HashSet()) { it.packageName }
    }

    val filtered = remember(mergedApps, query, selectedSet, showSystemApps) {
        SplitTunnelSearchHelper.filterApps(
            apps = mergedApps,
            selectedSet = selectedSet,
            query = query,
            showSystemApps = showSystemApps
        )
    }

    val directAddPkg = remember(query, knownPkgSet) {
        SplitTunnelSearchHelper.directAddCandidate(
            query = query,
            knownPackages = knownPkgSet
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        val title = if (settings.splitModeEnum == SplitTunnelMode.ALL) {
            strings.settingsItemAppsTitle
        } else {
            "${strings.settingsItemAppsTitle} (${selectedSet.size})"
        }
        SettingsSubScreenTopBar(
            title = title,
            showBackButton = showBackButton,
            onBack = onBack,
            backTestTag = "split_tunnel_back_button"
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp)
            ) {
                // Mode selector + unified search (app name, package name, or numeric ID)
                Column(
                    modifier = Modifier.padding(horizontal = sideMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            SplitTunnelMode.ALL to strings.splitModeAll,
                            SplitTunnelMode.BYPASS to strings.splitModeBypass,
                            SplitTunnelMode.ONLY to strings.splitModeOnly
                        )
                        modes.forEachIndexed { idx, (m, label) ->
                            SegmentedButton(
                                selected = settings.splitModeEnum == m,
                                onClick = { onUpdateSettings { it.copy(splitTunnelMode = m.key) } },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                modifier = Modifier.testTag("split_mode_${m.key}")
                            ) {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    if (settings.splitModeEnum != SplitTunnelMode.ALL) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    text = strings.splitSearchApps,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { query = "" },
                                        modifier = Modifier.testTag("split_search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("split_search_input")
                        )
                        Surface(
                            onClick = { showSystemApps = !showSystemApps },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("split_show_system_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = showSystemApps,
                                    onCheckedChange = { showSystemApps = it },
                                    modifier = Modifier.testTag("split_show_system_checkbox")
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (systemAppCount > 0) {
                                        "${strings.splitShowSystemApps} ($systemAppCount)"
                                    } else {
                                        strings.splitShowSystemApps
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (directAddPkg != null) {
                            Surface(
                                onClick = {
                                    onToggleSplitPackage(directAddPkg)
                                    query = ""
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("split_manual_add_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = strings.splitAddPackage,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = String.format(strings.splitAddPackageInline, directAddPkg),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (settings.splitModeEnum == SplitTunnelMode.ALL) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = sideMargin, vertical = 16.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        SubScreenBlockCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(
                                    icon = Icons.Outlined.Apps,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = strings.splitAllAppsSummary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = strings.splitAllAppsHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = sideMargin),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.splitEmptyApps,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = sideMargin, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val checked = app.packageName in selectedSet
                            Surface(
                                onClick = { onToggleSplitPackage(app.packageName) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (checked)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onToggleSplitPackage(app.packageName) }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    InstalledAppIcon(
                                        packageName = app.packageName,
                                        contentDescription = app.label
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = app.label,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (app.isSystem) {
                                                ProtocolPill(
                                                    text = strings.splitSystemBadge,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        val pkgSubtitle = if (app.uid > 0) {
                                            "${app.packageName} • ID ${app.uid}"
                                        } else {
                                            app.packageName
                                        }
                                        Text(
                                            text = pkgSubtitle,
                                            style = MonoTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }
}

private object AppIconMemoryCache {
    private val cache = LruCache<String, ImageBitmap>(120)

    fun get(packageName: String): ImageBitmap? = synchronized(cache) { cache.get(packageName) }

    fun put(packageName: String, bitmap: ImageBitmap) {
        synchronized(cache) { cache.put(packageName, bitmap) }
    }
}

@Composable
private fun InstalledAppIcon(
    packageName: String,
    contentDescription: String?
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx().coerceIn(48, 128) }
    val bitmap by produceState<ImageBitmap?>(
        initialValue = AppIconMemoryCache.get(packageName),
        key1 = packageName
    ) {
        if (value != null) return@produceState
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawable.toBitmap(width = sizePx, height = sizePx).asImageBitmap()
            }.getOrNull()
        }
        if (loaded != null) {
            AppIconMemoryCache.put(packageName, loaded)
            value = loaded
        }
    }

    val icon = bitmap
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Android,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun RoutingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AddRuleDialog(
    onConfirm: (RoutingRule) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var label by remember { mutableStateOf("") }
    var matchType by remember { mutableStateOf(RuleMatchType.DOMAIN_SUFFIX) }
    var pattern by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(RuleAction.DIRECT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addRule) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(strings.ruleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.ruleType, style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleMatchType.entries.forEach { mt ->
                        FilterChip(
                            selected = matchType == mt,
                            onClick = { matchType = mt },
                            label = { Text(mt.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text(strings.rulePattern) },
                    placeholder = { Text("example.com / 10.0.0.0/8 / 443") },
                    singleLine = true,
                    textStyle = MonoTextStyle,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.ruleAction, style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        RuleAction.PROXY to strings.actionProxy,
                        RuleAction.DIRECT to strings.actionDirect,
                        RuleAction.BLOCK to strings.actionBlock
                    ).forEach { (act, txt) ->
                        FilterChip(
                            selected = action == act,
                            onClick = { action = act },
                            label = { Text(txt, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, maxLines = 1, softWrap = false)
            }
        },
        confirmButton = {
            Button(
                enabled = pattern.isNotBlank(),
                onClick = {
                    onConfirm(
                        RoutingRule(
                            label = label.trim().ifBlank { pattern.trim() },
                            matchType = matchType.key,
                            pattern = pattern.trim(),
                            action = action.key,
                            enabled = true,
                            priority = 50
                        )
                    )
                }
            ) { Text(strings.save, maxLines = 1, softWrap = false) }
        }
    )
}
