package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.example.core.NodeSortMode
import com.example.core.ProxiesGrouping
import com.example.core.SingBoxConfigCompiler
import com.example.core.UriParser
import com.example.i18n.LocalStrings
import com.example.model.Subscription
import com.example.model.TlsTricksConfig
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.LocalSemanticColors
import com.example.model.UiState
import com.example.model.VpnProfile
import com.example.model.WarpConfig
import com.example.model.WarpMode
import com.example.ui.theme.MonoTextStyle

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
    onToggleSubscriptionEnabled: (Subscription) -> Unit = {},
    onUpdateSubscription: (
        sub: Subscription,
        name: String,
        url: String,
        intervalHours: Int,
        webPageUrl: String,
        refreshAfterSave: Boolean
    ) -> Unit = { _, _, _, _, _, _ -> },
    onPingSubscription: (Subscription) -> Unit = {},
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
    var sortBy by remember { mutableStateOf(NodeSortMode.PING) }
    var showSortMenu by remember { mutableStateOf(false) }

    var showImportSheet by remember { mutableStateOf(false) }
    var showAddSubDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var showCreateProfile by remember { mutableStateOf(false) }
    var qrShareProfile by remember { mutableStateOf<VpnProfile?>(null) }
    var jsonPreviewProfile by remember { mutableStateOf<VpnProfile?>(null) }

    // Subscription interaction state (keyed by ID so updates reflect live)
    var managingSubId by remember { mutableStateOf<String?>(null) }
    var editingSubId by remember { mutableStateOf<String?>(null) }
    var qrShareSubId by remember { mutableStateOf<String?>(null) }
    var confirmDeleteSubId by remember { mutableStateOf<String?>(null) }
    var pendingScrollToSubId by remember { mutableStateOf<String?>(null) }

    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val nodesListState = rememberLazyListState()

    val profiles = (profilesState as? UiState.Success)?.data ?: emptyList()
    val subscriptions = (subscriptionsState as? UiState.Success)?.data ?: emptyList()

    val nodeCountBySubId = remember(profiles) {
        profiles.asSequence()
            .mapNotNull { it.subscriptionId?.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
    }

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

    val groupedNodes = remember(profiles, subscriptions, activeFilter, searchQuery, sortBy) {
        ProxiesGrouping.groupProfilesForDisplay(
            profiles = profiles,
            subscriptions = subscriptions,
            activeFilter = activeFilter,
            query = searchQuery,
            sortMode = sortBy
        )
    }

    val isSearchingOrFilteredFav = searchQuery.isNotBlank() || activeFilter == "fav"

    fun isGroupExpanded(groupId: String, defaultExpanded: Boolean): Boolean {
        return if (isSearchingOrFilteredFav) true
        else expandedGroups[groupId] ?: defaultExpanded
    }

    fun toggleGroup(groupId: String, currentlyExpanded: Boolean) {
        expandedGroups[groupId] = !currentlyExpanded
    }

    LaunchedEffect(pendingScrollToSubId, activeTab, groupedNodes) {
        val targetSubId = pendingScrollToSubId ?: return@LaunchedEffect
        if (activeTab != 0) return@LaunchedEffect
        var index = 0
        val q = searchQuery.trim().lowercase()
        val showWarp = (activeFilter == "all" || activeFilter == "warp") &&
            (q.isEmpty() || "warp".contains(q) || "cloudflare".contains(q) ||
                strings.warpPureTitle.lowercase().contains(q) ||
                warpConfig.endpoint.lowercase().contains(q))
        if (showWarp) index++
        if (groupedNodes.favorites.isNotEmpty()) {
            index++
            if (isGroupExpanded(ProxiesGrouping.GROUP_FAVORITES_ID, true)) {
                index += groupedNodes.favorites.size
            }
        }
        var foundIdx = -1
        for (g in groupedNodes.subscriptionGroups) {
            if (g.subscription.id == targetSubId) {
                foundIdx = index
                break
            }
            index++
            val defExpanded = groupedNodes.subscriptionGroups.size == 1 ||
                g.nodes.any { it.id == activeProfileId }
            if (isGroupExpanded(g.subscription.id, defExpanded)) {
                index += g.nodes.size
            }
        }
        if (foundIdx >= 0) {
            kotlinx.coroutines.yield()
            runCatching { nodesListState.animateScrollToItem(foundIdx) }
        }
        pendingScrollToSubId = null
    }

    val sideMargin = LocalHorizontalMargin.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .padding(top = 10.dp)
        ) {
            // Top bar: title + actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sideMargin),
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
                                    onClick = { sortBy = NodeSortMode.PING; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.sortName) },
                                    onClick = { sortBy = NodeSortMode.NAME; showSortMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.sortRecent) },
                                    onClick = { sortBy = NodeSortMode.RECENT; showSortMenu = false }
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
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sideMargin)
            ) {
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
                ProxiesSearchBarPill(
                    query = searchQuery,
                    placeholder = strings.searchNodes,
                    clearDescription = strings.close,
                    onQueryChange = { searchQuery = it },
                    modifier = Modifier.padding(horizontal = sideMargin)
                )

                Spacer(Modifier.height(8.dp))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = sideMargin),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterChips, key = { it.first }) { (key, label) ->
                        FilterChip(
                            selected = activeFilter == key,
                            onClick = { activeFilter = key },
                            shape = RoundedCornerShape(12.dp),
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
                        Box(Modifier.fillMaxSize().padding(horizontal = sideMargin)) {
                            ErrorBanner(profilesState.message)
                        }
                    }
                    is UiState.Success -> {
                        val isPureWarp = warpConfig.enabled && warpConfig.modeEnum == WarpMode.DIRECT
                        val q = searchQuery.trim().lowercase()
                        val showBuiltInWarp = (activeFilter == "all" || activeFilter == "warp") &&
                            (q.isEmpty() || "warp".contains(q) || "cloudflare".contains(q) ||
                                strings.warpPureTitle.lowercase().contains(q) ||
                                warpConfig.endpoint.lowercase().contains(q))

                        if (groupedNodes.isEmpty && !showBuiltInWarp) {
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
                                state = nodesListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = sideMargin, end = sideMargin, top = 2.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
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

                                // 1. Favorites Group (pinned at top below WARP)
                                if (groupedNodes.favorites.isNotEmpty()) {
                                    val favExpanded = isGroupExpanded(ProxiesGrouping.GROUP_FAVORITES_ID, true)
                                    val containsActive = !isPureWarp && groupedNodes.favorites.any { it.id == activeProfileId }
                                    item(key = "group_header_favorites") {
                                        ServerGroupHeaderCard(
                                            title = strings.groupFavoritesTitle,
                                            nodeCount = groupedNodes.favorites.size,
                                            icon = Icons.Rounded.Star,
                                            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            expanded = favExpanded,
                                            hasActiveNode = containsActive,
                                            isPaused = false,
                                            isPingingGroup = false,
                                            onToggleExpand = { toggleGroup(ProxiesGrouping.GROUP_FAVORITES_ID, favExpanded) },
                                            modifier = Modifier.testTag("group_header_favorites")
                                        )
                                    }
                                    if (favExpanded) {
                                        items(groupedNodes.favorites, key = { "fav_${it.id}" }) { profile ->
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

                                // 2. Subscription Groups
                                groupedNodes.subscriptionGroups.forEach { group ->
                                    val sub = group.subscription
                                    val defaultSubExpanded = groupedNodes.subscriptionGroups.size == 1 ||
                                        group.nodes.any { it.id == activeProfileId }
                                    val subExpanded = isGroupExpanded(sub.id, defaultSubExpanded)
                                    val containsActive = !isPureWarp && group.nodes.any { it.id == activeProfileId }
                                    val groupPinging = group.nodes.any { it.id in pingingIds }

                                    item(key = "group_header_sub_${sub.id}") {
                                        ServerGroupHeaderCard(
                                            title = sub.name,
                                            nodeCount = group.nodes.size,
                                            icon = Icons.Rounded.RssFeed,
                                            iconContainerColor = if (group.isPaused) {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            iconTint = if (group.isPaused) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            expanded = subExpanded,
                                            hasActiveNode = containsActive,
                                            isPaused = group.isPaused,
                                            isPingingGroup = groupPinging,
                                            onToggleExpand = { toggleGroup(sub.id, subExpanded) },
                                            onPingGroup = { onPingSubscription(sub) },
                                            onResumeGroup = if (group.isPaused) {
                                                { onToggleSubscriptionEnabled(sub) }
                                            } else null,
                                            pingTestTag = "group_ping_sub_${sub.id}",
                                            resumeTestTag = "group_resume_sub_${sub.id}",
                                            modifier = Modifier.testTag("group_header_sub_${sub.id}")
                                        )
                                    }
                                    if (subExpanded) {
                                        items(group.nodes, key = { "sub_${sub.id}_${it.id}" }) { profile ->
                                            ProfileNodeCard(
                                                profile = profile,
                                                selected = !isPureWarp && profile.id == activeProfileId,
                                                isPinging = profile.id in pingingIds,
                                                muted = group.isPaused,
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

                                // 3. Manual / Standalone Nodes Group
                                if (groupedNodes.manualNodes.isNotEmpty()) {
                                    val defaultManualExpanded = groupedNodes.subscriptionGroups.isEmpty() ||
                                        groupedNodes.manualNodes.any { it.id == activeProfileId }
                                    val manualExpanded = isGroupExpanded(ProxiesGrouping.GROUP_MANUAL_ID, defaultManualExpanded)
                                    val containsActive = !isPureWarp && groupedNodes.manualNodes.any { it.id == activeProfileId }

                                    item(key = "group_header_manual") {
                                        ServerGroupHeaderCard(
                                            title = strings.groupManualTitle,
                                            nodeCount = groupedNodes.manualNodes.size,
                                            icon = Icons.Rounded.Storage,
                                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            expanded = manualExpanded,
                                            hasActiveNode = containsActive,
                                            isPaused = false,
                                            isPingingGroup = false,
                                            onToggleExpand = { toggleGroup(ProxiesGrouping.GROUP_MANUAL_ID, manualExpanded) },
                                            modifier = Modifier.testTag("group_header_manual")
                                        )
                                    }
                                    if (manualExpanded) {
                                        items(groupedNodes.manualNodes, key = { "manual_${it.id}" }) { profile ->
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

                                if (groupedNodes.isEmpty && activeFilter != "warp") {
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
                    is UiState.Error -> {
                        Box(Modifier.fillMaxSize().padding(horizontal = sideMargin)) {
                            ErrorBanner(subscriptionsState.message)
                        }
                    }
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
                                contentPadding = PaddingValues(start = sideMargin, end = sideMargin, top = 2.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(subscriptions, key = { it.id }) { sub ->
                                    SubscriptionCard(
                                        sub = sub,
                                        actualNodeCount = nodeCountBySubId[sub.id] ?: sub.nodeCount,
                                        isRefreshing = isRefreshingSubs,
                                        onManage = { managingSubId = sub.id },
                                        onToggleEnabled = { onToggleSubscriptionEnabled(sub) },
                                        onRefresh = { onRefreshSubscription(sub) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB aligned on customizable edge rail
        ExtendedFloatingActionButton(
            onClick = {
                if (activeTab == 1) showAddSubDialog = true else showImportSheet = true
            },
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text(strings.addServer) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = sideMargin, vertical = 16.dp)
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
                SheetActionRow(Icons.Outlined.ContentPaste, strings.importClipboard, strings.importClipboardDesc, {
                    showImportSheet = false
                    onImportRawText(clipboard.getText()?.text.orEmpty())
                })
                SheetActionRow(Icons.Outlined.Link, strings.importSubscription, strings.importSubscriptionDesc, {
                    showImportSheet = false
                    showAddSubDialog = true
                })
                SheetActionRow(Icons.Outlined.QrCodeScanner, strings.importQrCamera, strings.importQrCameraDesc, {
                    showImportSheet = false
                    showQrScanner = true
                })
                SheetActionRow(Icons.Outlined.PhotoLibrary, strings.importQrGallery, strings.importQrGalleryDesc, {
                    showImportSheet = false
                    onPickQrImage()
                })
                SheetActionRow(Icons.Outlined.Edit, strings.importManual, strings.importManualDesc, {
                    showImportSheet = false
                    showCreateProfile = true
                })
                SheetActionRow(Icons.Outlined.FolderOpen, strings.importFile, strings.importFileDesc, {
                    showImportSheet = false
                    onImportFile()
                })
            }
        }
    }

    // Extended Subscription Management BottomSheet
    managingSubId?.let { id ->
        val sub = subscriptions.firstOrNull { it.id == id }
        if (sub == null) {
            managingSubId = null
        } else {
            val actualCount = nodeCountBySubId[sub.id] ?: sub.nodeCount
            val isPingingGroup = profiles.any { it.subscriptionId == sub.id && it.id in pingingIds }
            SubscriptionManageSheet(
                sub = sub,
                actualNodeCount = actualCount,
                isRefreshing = isRefreshingSubs,
                isPingingGroup = isPingingGroup,
                onDismiss = { managingSubId = null },
                onToggleEnabled = { onToggleSubscriptionEnabled(sub) },
                onViewServers = {
                    activeFilter = "all"
                    searchQuery = ""
                    expandedGroups[sub.id] = true
                    pendingScrollToSubId = sub.id
                    activeTab = 0
                },
                onRefresh = { onRefreshSubscription(sub) },
                onPingNodes = { onPingSubscription(sub) },
                onEdit = { editingSubId = sub.id },
                onShowQr = { qrShareSubId = sub.id },
                onCopyUrl = {
                    clipboard.setText(AnnotatedString(sub.url))
                    onNotify(strings.copied)
                },
                onRequestDelete = { confirmDeleteSubId = sub.id },
                onNotify = onNotify
            )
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

    editingSubId?.let { id ->
        val sub = subscriptions.firstOrNull { it.id == id }
        if (sub == null) {
            editingSubId = null
        } else {
            EditSubscriptionDialog(
                sub = sub,
                onConfirm = { name, url, hours, webPageUrl, refreshAfterSave ->
                    editingSubId = null
                    onUpdateSubscription(sub, name, url, hours, webPageUrl, refreshAfterSave)
                },
                onDismiss = { editingSubId = null }
            )
        }
    }

    qrShareSubId?.let { id ->
        val sub = subscriptions.firstOrNull { it.id == id }
        if (sub == null) {
            qrShareSubId = null
        } else {
            QrShareDialog(
                title = sub.name,
                uriContent = sub.url,
                onCopied = { onNotify(strings.copied) },
                onDismiss = { qrShareSubId = null }
            )
        }
    }

    confirmDeleteSubId?.let { id ->
        val sub = subscriptions.firstOrNull { it.id == id }
        if (sub == null) {
            confirmDeleteSubId = null
        } else {
            DeleteSubscriptionConfirmDialog(
                sub = sub,
                actualNodeCount = nodeCountBySubId[sub.id] ?: sub.nodeCount,
                onConfirm = {
                    confirmDeleteSubId = null
                    onDeleteSubscription(sub)
                },
                onDismiss = { confirmDeleteSubId = null }
            )
        }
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
private fun ProxiesSearchBarPill(
    query: String,
    placeholder: String,
    clearDescription: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { onQueryChange(it.take(80)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxies_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("proxies_search_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = clearDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerGroupHeaderCard(
    title: String,
    nodeCount: Int,
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    expanded: Boolean,
    hasActiveNode: Boolean,
    isPaused: Boolean,
    isPingingGroup: Boolean,
    onToggleExpand: () -> Unit,
    onPingGroup: (() -> Unit)? = null,
    onResumeGroup: (() -> Unit)? = null,
    pingTestTag: String? = null,
    resumeTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200),
        label = "group_chevron"
    )

    Surface(
        onClick = onToggleExpand,
        shape = RoundedCornerShape(20.dp),
        color = if (isPaused) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        },
        border = if (hasActiveNode && !expanded) {
            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasActiveNode) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isPaused) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = CircleShape
                    ) {
                        Text(
                            text = nodeCount.toString(),
                            style = MonoTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (isPaused) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProtocolPill(
                            text = strings.subStatusPaused,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isPaused && onResumeGroup != null) {
                IconButton(
                    onClick = onResumeGroup,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .then(if (resumeTestTag != null) Modifier.testTag(resumeTestTag) else Modifier)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = strings.subResumeAction,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (onPingGroup != null) {
                IconButton(
                    onClick = onPingGroup,
                    enabled = !isPingingGroup && nodeCount > 0,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .then(if (pingTestTag != null) Modifier.testTag(pingTestTag) else Modifier)
                ) {
                    if (isPingingGroup) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = strings.subPingNodes,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
        shape = RoundedCornerShape(24.dp),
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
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
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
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
                    Spacer(Modifier.height(5.dp))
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
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("builtin_warp_configure")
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ProfileNodeCard(
    profile: VpnProfile,
    selected: Boolean,
    isPinging: Boolean,
    muted: Boolean = false,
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
        shape = RoundedCornerShape(16.dp),
        border = if (selected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected)
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (muted && !selected) 0.78f else 1f)
            .clip(RoundedCornerShape(16.dp))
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
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                speedKbps = profile.lastSpeedKbps,
                onClick = onPing,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            IconButton(
                onClick = onToggleFav,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (profile.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = strings.filterFavorites,
                    tint = if (profile.favorite) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = strings.subMoreActions)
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
                        leadingIcon = {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
                .clip(RoundedCornerShape(24.dp))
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
