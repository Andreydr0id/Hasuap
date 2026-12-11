package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.SingBoxConfigCompiler
import com.example.core.UriParser
import com.example.i18n.LocalStrings
import com.example.model.Subscription
import com.example.model.TlsTricksConfig
import com.example.model.UiState
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import com.example.model.WarpMode
import com.example.ui.theme.MonoTextStyle

private enum class NodeSort { PING, NAME, RECENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxiesScreen(
    profilesState: UiState<List<VpnProfile>>,
    subscriptionsState: UiState<List<Subscription>>,
    activeProfileId: String?,
    tlsConfig: TlsTricksConfig,
    warpConfig: WarpConfig,
    isRegisteringWarp: Boolean,
    isPingingAll: Boolean,
    pingingIds: Set<String>,
    isRefreshingSubs: Boolean,
    onSelectProfile: (VpnProfile) -> Unit,
    onSelectPureWarp: () -> Unit,
    onRegisterWarp: () -> Unit,
    onOpenWarpSettings: () -> Unit,
    onPingAll: () -> Unit,
    onPingSingle: (VpnProfile) -> Unit,
    onOpenServicePicker: () -> Unit,
    onToggleFavorite: (VpnProfile) -> Unit,
    onToggleLowPriority: (VpnProfile) -> Unit,
    onSaveProfile: (VpnProfile) -> Unit,
    onDeleteProfile: (VpnProfile) -> Unit,
    onImportRawText: (String) -> Unit,
    onAddSubscription: (name: String, url: String, intervalHours: Int) -> Unit,
    onRefreshSubscription: (Subscription) -> Unit,
    onRefreshAllSubscriptions: () -> Unit,
    onDeleteSubscription: (Subscription) -> Unit,
    onPickQrImage: () -> Unit,
    onImportFile: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Nodes, 1 = Subscriptions
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("all") }
    var sortBy by remember { mutableStateOf(NodeSort.PING) }
    var showSortMenu by remember { mutableStateOf(false) }

    var showImportSheet by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var showCreateProfile by remember { mutableStateOf(false) }
    var qrShareProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var jsonPreviewProfile by remember { mutableStateOf<VpnProfile?>(null) }

    val profiles = (profilesState as? UiState.Success)?.data ?: emptyList()
    val subscriptions = (subscriptionsState as? UiState.Success)?.data ?: emptyList()

    val filterChips = remember(profiles, strings.filterAll, strings.filterFavorites) {
        val presentProtocols = profiles.map { it.protocol.trim().lowercase() }.toSet()
        val hasReality = profiles.any { it.security.equals("reality", ignoreCase = true) }
        val knownProtocols = listOf(
            "vless" to "VLESS",
            "warp" to "WARP",
            "hysteria2" to "Hy2",
            "trojan" to "Trojan",
            "vmess" to "VMess",
            "shadowsocks" to "SS",
            "wireguard" to "WG"
        )
        buildList {
            add("all" to strings.filterAll)
            add("fav" to strings.filterFavorites)
            if (hasReality) add("reality" to "Reality")
            knownProtocols.forEach { (key, label) ->
                if (key in presentProtocols) add(key to label)
            }
            val knownKeys = knownProtocols.map { it.first }.toSet()
            presentProtocols
                .filter { it.isNotEmpty() && it !in knownKeys }
                .sorted()
                .forEach { proto -> add(proto to proto.uppercase()) }
        }
    }

    LaunchedEffect(filterChips) {
        if (filterChips.none { it.first == activeFilter }) {
            activeFilter = "all"
        }
    }

    val filteredProfiles = remember(profiles, searchQuery, activeFilter, sortBy) {
        val q = searchQuery.trim().lowercase()
        profiles
            .filter { p ->
                val matchesFilter = when (activeFilter) {
                    "all" -> true
                    "fav" -> p.favorite
                    "reality" -> p.security.equals("reality", ignoreCase = true)
                    else -> p.protocol.equals(activeFilter, ignoreCase = true)
                }
                val matchesQuery = q.isEmpty() ||
                    p.name.lowercase().contains(q) ||
                    p.address.lowercase().contains(q) ||
                    p.sni.lowercase().contains(q) ||
                    p.protocol.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
            .sortedWith(
                when (sortBy) {
                    NodeSort.PING -> compareBy<VpnProfile>(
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
                    NodeSort.NAME -> compareBy { it.name.lowercase() }
                    NodeSort.RECENT -> compareByDescending { it.createdAt?.seconds ?: 0L }
                }
            )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Top bar: title + actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.navProxies,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = { showQrScanner = true },
                        modifier = Modifier.testTag("proxies_qr_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = strings.importQrCamera
                        )
                    }
                    if (activeTab == 0) {
                        Box {
                            FilledTonalIconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.sortPing)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.sortPing) },
                                    onClick = { sortBy = NodeSort.PING; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.sortName) },
                                    onClick = { sortBy = NodeSort.NAME; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.sortRecent) },
                                    onClick = { sortBy = NodeSort.RECENT; showSortMenu = false }
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onOpenServicePicker,
                            enabled = profiles.isNotEmpty(),
                            modifier = Modifier.testTag("proxies_find_for_service")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TravelExplore,
                                contentDescription = strings.servicePickerTitle
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onPingAll,
                            enabled = !isPingingAll && profiles.isNotEmpty(),
                            modifier = Modifier.testTag("proxies_ping_all")
                        ) {
                            if (isPingingAll) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Speed, contentDescription = strings.pingAll)
                            }
                        }
                    } else {
                        FilledTonalIconButton(
                            onClick = onRefreshAllSubscriptions,
                            enabled = !isRefreshingSubs && subscriptions.isNotEmpty()
                        ) {
                            if (isRefreshingSubs) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = strings.refreshAll)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Nodes vs Subscriptions switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_nodes")
                ) {
                    Text(
                        text = "${strings.tabNodes} (${profiles.size})",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_subscriptions")
                ) {
                    Text(
                        text = "${strings.tabSubscriptions} (${subscriptions.size})",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (activeTab == 0) {
                // Search bar + filter chips
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(strings.searchNodes) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.close)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxies_search_input")
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filterChips.forEach { (key, label) ->
                        FilterChip(
                            selected = activeFilter == key,
                            onClick = { activeFilter = key },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("filter_chip_$key")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                when (profilesState) {
                    is UiState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    is UiState.Error -> {
                        ErrorBanner(profilesState.message)
                    }
                    is UiState.Success -> {
                        val isPureWarp = warpConfig.enabled && warpConfig.modeEnum == WarpMode.DIRECT
                        val q = searchQuery.trim().lowercase()
                        val showBuiltInWarp = (activeFilter == "all" || activeFilter == "warp") &&
                            (q.isEmpty() || "warp".contains(q) || "cloudflare".contains(q) ||
                                strings.warpPureTitle.lowercase().contains(q) ||
                                warpConfig.endpoint.lowercase().contains(q))

                        if (filteredProfiles.isEmpty() && !showBuiltInWarp) {
                            EmptyStateBox(
                                icon = Icons.Rounded.Storage,
                                title = strings.emptyNodesTitle,
                                body = strings.emptyNodesBody,
                                primaryLabel = strings.importClipboard,
                                onPrimary = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    onImportRawText(clip)
                                },
                                secondaryLabel = strings.importManual,
                                onSecondary = { showCreateProfile = true }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (showBuiltInWarp) {
                                    item(key = "builtin_pure_warp") {
                                        BuiltInWarpNodeCard(
                                            warpConfig = warpConfig,
                                            selected = isPureWarp,
                                            isRegistering = isRegisteringWarp,
                                            onSelect = onSelectPureWarp,
                                            onRegister = onRegisterWarp,
                                            onConfigure = onOpenWarpSettings
                                        )
                                    }
                                }
                                if (filteredProfiles.isEmpty() && activeFilter != "warp") {
                                    item(key = "empty_nodes_hint") {
                                        EmptyStateBox(
                                            icon = Icons.Rounded.Storage,
                                            title = strings.emptyNodesTitle,
                                            body = strings.emptyNodesBody,
                                            primaryLabel = strings.importClipboard,
                                            onPrimary = {
                                                val clip = clipboard.getText()?.text.orEmpty()
                                                onImportRawText(clip)
                                            },
                                            secondaryLabel = strings.importManual,
                                            onSecondary = { showCreateProfile = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp)
                                        )
                                    }
                                } else {
                                    items(filteredProfiles, key = { it.id }) { profile ->
                                        ProfileNodeCard(
                                            profile = profile,
                                            selected = !isPureWarp && profile.id == activeProfileId,
                                            isPinging = profile.id in pingingIds,
                                            onClick = { onSelectProfile(profile) },
                                            onPing = { onPingSingle(profile) },
                                            onToggleFav = { onToggleFavorite(profile) },
                                            onToggleLowPriority = { onToggleLowPriority(profile) },
                                            onEdit = { editingProfile = profile },
                                            onShowQr = { qrShareProfile = profile },
                                            onCopyUri = {
                                                val uri = profile.rawUri.ifBlank { UriParser.buildUri(profile) }
                                                clipboard.setText(AnnotatedString(uri))
                                                onNotify(strings.copied)
                                            },
                                            onViewJson = { jsonPreviewProfile = profile },
                                            onDelete = { onDeleteProfile(profile) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                when (subscriptionsState) {
                    is UiState.Loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    is UiState.Error -> ErrorBanner(subscriptionsState.message)
                    is UiState.Success -> {
                        if (subscriptions.isEmpty()) {
                            EmptyStateBox(
                                icon = Icons.Rounded.RssFeed,
                                title = strings.emptySubsTitle,
                                body = strings.emptySubsBody,
                                primaryLabel = strings.importSubscription,
                                onPrimary = { showAddSubDialog = true }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(subscriptions, key = { it.id }) { sub ->
                                    SubscriptionCard(
                                        sub = sub,
                                        isRefreshing = isRefreshingSubs,
                                        onRefresh = { onRefreshSubscription(sub) },
                                        onCopyUrl = {
                                            clipboard.setText(AnnotatedString(sub.url))
                                            onNotify(strings.copied)
                                        },
                                        onDelete = { onDeleteSubscription(sub) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB
        ExtendedFloatingActionButton(
            onClick = {
                if (activeTab == 1) showAddSubDialog = true else showImportSheet = true
            },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(strings.addServer) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_server_fab")
        )
    }

    // Import ModalBottomSheet
    if (showImportSheet) {
        ModalBottomSheet(onDismissRequest = { showImportSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = strings.importSheetTitle,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                ImportOptionRow(Icons.Outlined.ContentPaste, strings.importClipboard, strings.importClipboardDesc) {
                    showImportSheet = false
                    onImportRawText(clipboard.getText()?.text.orEmpty())
                }
                ImportOptionRow(Icons.Outlined.Link, strings.importSubscription, strings.importSubscriptionDesc) {
                    showImportSheet = false
                    showAddSubDialog = true
                }
                ImportOptionRow(Icons.Outlined.QrCodeScanner, strings.importQrCamera, strings.importQrCameraDesc) {
                    showImportSheet = false
                    showQrScanner = true
                }
                ImportOptionRow(Icons.Outlined.PhotoLibrary, strings.importQrGallery, strings.importQrGalleryDesc) {
                    showImportSheet = false
                    onPickQrImage()
                }
                ImportOptionRow(Icons.Outlined.Edit, strings.importManual, strings.importManualDesc) {
                    showImportSheet = false
                    showCreateProfile = true
                }
                ImportOptionRow(Icons.Outlined.FolderOpen, strings.importFile, strings.importFileDesc) {
                    showImportSheet = false
                    onImportFile()
                }
            }
        }
    }

    if (showAddSubDialog) {
        AddSubscriptionDialog(
            onConfirm = { name, url, hours ->
                showAddSubDialog = false
                onAddSubscription(name, url, hours)
            },
            onDismiss = { showAddSubDialog = false }
        )
    }

    if (showCreateProfile || editingProfile != null) {
        ProfileEditorDialog(
            initial = editingProfile,
            onSave = { p ->
                onSaveProfile(p)
                showCreateProfile = false
                editingProfile = null
            },
            onDismiss = {
                showCreateProfile = false
                editingProfile = null
            }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onScanned = { text ->
                showQrScanner = false
                onImportRawText(text)
            },
            onPickFromGallery = onPickQrImage,
            onDismiss = { showQrScanner = false }
        )
    }

    qrShareProfile?.let { p ->
        QrShareDialog(
            title = p.name,
            uriContent = p.rawUri.ifBlank { UriParser.buildUri(p) },
            onCopied = { onNotify(strings.copied) },
            onDismiss = { qrShareProfile = null }
        )
    }

    jsonPreviewProfile?.let { p ->
        val nodeJson = remember(p, tlsConfig) {
            SingBoxConfigCompiler.compileSingleNodeJson(p, tlsConfig)
        }
        JsonPreviewDialog(
            title = p.name,
            json = nodeJson,
            onCopied = { onNotify(strings.copied) },
            onDismiss = { jsonPreviewProfile = null }
        )
    }
}

@Composable
private fun ImportOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
        ListItem(
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            },
            headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
            supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) }
        )
    }
}

@Composable
private fun BuiltInWarpNodeCard(
    warpConfig: WarpConfig,
    selected: Boolean,
    isRegistering: Boolean,
    onSelect: () -> Unit,
    onRegister: () -> Unit,
    onConfigure: () -> Unit
) {
    val strings = LocalStrings.current
    val ready = warpConfig.hasCredentials

    Card(
        onClick = onSelect,
        shape = RoundedCornerShape(20.dp),
        border = if (selected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.tertiary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected)
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("builtin_warp_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.tertiaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = strings.warpPureTitle,
                        modifier = Modifier.size(22.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onTertiary
                        else MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = strings.activeNode,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Text(
                            text = strings.warpPureTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = strings.warpPureDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProtocolPill(
                            text = "WARP",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        ProtocolPill(
                            text = "DIRECT",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (warpConfig.noiseEnabled) {
                            ProtocolPill(
                                text = "NOISE ${warpConfig.noiseMode}",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ProtocolPill(
                            text = if (ready) strings.warpPureKeyReady else strings.warpPureNoKey,
                            containerColor = if (ready)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            contentColor = if (ready)
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = warpConfig.endpoint,
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onConfigure,
                    modifier = Modifier.testTag("builtin_warp_configure")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = strings.warpPureConfigure,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!ready) {
                FilledTonalButton(
                    onClick = onRegister,
                    enabled = !isRegistering,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("builtin_warp_register")
                ) {
                    if (isRegistering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.warpAutoRegister,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProfileNodeCard(
    profile: VpnProfile,
    selected: Boolean,
    isPinging: Boolean,
    onClick: () -> Unit,
    onPing: () -> Unit,
    onToggleFav: () -> Unit,
    onToggleLowPriority: () -> Unit,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onCopyUri: () -> Unit,
    onViewJson: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(20.dp),
        border = if (selected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected)
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuExpanded = true
                }
            )
            .testTag("profile_node_card_${profile.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.activeNode,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ServerPriorityIndicators(profile)
                }
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProtocolPill(profile.protocol)
                    if (profile.security != "none") {
                        ProtocolPill(
                            text = profile.security,
                            containerColor = if (profile.security == "reality")
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = if (profile.security == "reality")
                                MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (profile.transport != "tcp" && profile.transport != "udp") {
                        ProtocolPill(
                            text = profile.transport,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("${profile.address}:${profile.port}")
                        if (profile.sni.isNotBlank() && profile.sni != profile.address) {
                            append(" • ${profile.sni}")
                        }
                    },
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            PingBadge(
                pingMs = profile.lastPingMs,
                isTesting = isPinging,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            IconButton(onClick = onToggleFav) {
                Icon(
                    imageVector = if (profile.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = strings.filterFavorites,
                    tint = if (profile.favorite) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    ServerPriorityMenuItems(
                        profile = profile,
                        onToggleFavorite = onToggleFav,
                        onToggleLowPriority = onToggleLowPriority,
                        onDismiss = { menuExpanded = false }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                        text = { Text(strings.ping) },
                        onClick = { menuExpanded = false; onPing() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        text = { Text(strings.edit) },
                        onClick = { menuExpanded = false; onEdit() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.QrCode2, contentDescription = null) },
                        text = { Text(strings.showQr) },
                        onClick = { menuExpanded = false; onShowQr() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                        text = { Text(strings.copyUri) },
                        onClick = { menuExpanded = false; onCopyUri() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Code, contentDescription = null) },
                        text = { Text(strings.viewJson) },
                        onClick = { menuExpanded = false; onViewJson() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionCard(
    sub: Subscription,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onCopyUrl: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalStrings.current
    val used = (sub.uploadBytes + sub.downloadBytes).coerceAtLeast(0L)
    val ratio = if (sub.totalBytes > 0L) (used.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(sub.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${sub.nodeCount} ${strings.nodesCount} • ${if (sub.lastUpdatedEpochSec > 0) formatEpochDate(sub.lastUpdatedEpochSec) else strings.neverUpdated}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        Icon(Icons.Rounded.Refresh, contentDescription = strings.refresh)
                    }
                    IconButton(onClick = onCopyUrl) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = strings.copy)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (sub.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.trafficUsed}: ${formatBytes(used)} / ${formatBytes(sub.totalBytes)}",
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (sub.expireEpochSec > 0) "${strings.expiresOn}: ${formatEpochDate(sub.expireEpochSec)}"
                        else strings.unlimited,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = sub.url,
                    style = MonoTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AddSubscriptionDialog(
    onConfirm: (name: String, url: String, intervalHours: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf("12") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addSubTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.subNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(strings.subUrlLabel) },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_url_input")
                )
                OutlinedTextField(
                    value = interval,
                    onValueChange = { interval = it.filter(Char::isDigit).take(3) },
                    label = { Text(strings.subIntervalLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, maxLines = 1, softWrap = false)
            }
        },
        confirmButton = {
            Button(
                enabled = url.trim().length >= 8,
                onClick = { onConfirm(name, url, interval.toIntOrNull() ?: 12) },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("sub_save_button")
            ) {
                Text(
                    text = strings.fetchAndSave,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

@Composable
private fun EmptyStateBox(
    icon: ImageVector,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPrimary,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(primaryLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            if (secondaryLabel != null && onSecondary != null) {
                OutlinedButton(
                    onClick = onSecondary,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(secondaryLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(16.dp)
        )
    }
}
