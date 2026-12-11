package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ServiceReachabilityChecker
import com.example.data.CoreEnginePreference
import com.example.data.TunnelMode
import com.example.i18n.LocalStrings
import com.example.model.ConnectionState
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.QuickSetupTileId
import com.example.model.RoutingRule
import com.example.model.TileOrderManager
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class TileEditorTab {
    QUICK_SETUP,
    SERVICES
}

private data class EditorTileItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActiveState: Boolean,
    val accentTertiary: Boolean = false,
    val isCustom: Boolean = false
)

private data class TileDragSession(
    val tile: EditorTileItem,
    val fromAvailable: Boolean,
    val pointerInRoot: Offset,
    val touchOffsetInTile: Offset,
    val size: IntSize
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileEditorSheet(
    isOpen: Boolean,
    initialTab: TileEditorTab,
    activeQuickTileIds: List<String>,
    activeServiceTileIds: List<String>,
    customQuickTiles: List<CustomQuickTile>,
    customServiceTiles: List<CustomServiceTile>,
    settings: TunnelSettings,
    tunnelMode: TunnelMode,
    discreetNotification: Boolean,
    coreEngine: CoreEnginePreference,
    activeProfile: VpnProfile?,
    profiles: List<VpnProfile>,
    routingRules: List<RoutingRule>,
    onDismiss: () -> Unit,
    onSaveQuickTiles: (List<String>) -> Unit,
    onResetQuickTiles: () -> Unit,
    onSaveServiceTiles: (List<String>) -> Unit,
    onResetServiceTiles: () -> Unit,
    onSaveCustomQuickTile: (CustomQuickTile, Boolean) -> Unit,
    onSaveCustomRuleTile: (
        existingTileId: String?,
        title: String,
        domainPattern: String,
        actionKey: String,
        iconKey: String,
        accentTertiary: Boolean
    ) -> Unit,
    onDeleteCustomQuickTile: (String) -> Unit,
    onSaveCustomServiceTile: (CustomServiceTile, Boolean) -> Unit,
    onDeleteCustomServiceTile: (String) -> Unit,
    connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    onRequestAddSystemTile: (() -> Unit)? = null
) {
    if (!isOpen) return

    val strings = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember(isOpen, initialTab) { mutableStateOf(initialTab) }
    var focusedActiveId by remember(isOpen, selectedTab) { mutableStateOf<String?>(null) }

    var showCreateQuickDialog by remember(isOpen) { mutableStateOf(false) }
    var editingQuickTile by remember(isOpen) { mutableStateOf<CustomQuickTile?>(null) }
    var showCreateServiceDialog by remember(isOpen) { mutableStateOf(false) }
    var editingServiceTile by remember(isOpen) { mutableStateOf<CustomServiceTile?>(null) }

    val customQuickById = remember(customQuickTiles) { customQuickTiles.associateBy { it.id } }
    val customServiceById = remember(customServiceTiles) { customServiceTiles.associateBy { it.id } }

    val quickActiveItems = remember(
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
            val meta = resolveQuickTilePresentationById(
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
            ) ?: return@mapNotNull null
            EditorTileItem(
                id = meta.id,
                title = meta.label,
                subtitle = meta.stateLabel,
                icon = meta.icon,
                isActiveState = meta.isActive,
                accentTertiary = meta.accentTertiary,
                isCustom = meta.isCustom
            )
        }
    }

    val quickAvailableItems = remember(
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
        val customHidden = TileOrderManager.availableCustomQuickTiles(activeQuickTileIds, customQuickTiles)
            .map { custom ->
                val meta = resolveCustomQuickTilePresentation(
                    tile = custom,
                    settings = settings,
                    coreEngine = coreEngine,
                    activeProfile = activeProfile,
                    profiles = profiles,
                    routingRules = routingRules,
                    strings = strings
                )
                EditorTileItem(
                    id = custom.id,
                    title = meta.label,
                    subtitle = meta.stateLabel,
                    icon = meta.icon,
                    isActiveState = false,
                    accentTertiary = meta.accentTertiary,
                    isCustom = true
                )
            }
        val builtInHidden = TileOrderManager.availableQuickSetupTiles(activeQuickTileIds).map { enumId ->
            val meta = resolveQuickTilePresentation(
                tileId = enumId,
                settings = settings,
                tunnelMode = tunnelMode,
                discreetNotification = discreetNotification,
                strings = strings,
                connectionState = connectionState
            )
            EditorTileItem(
                id = enumId.id,
                title = meta.label,
                subtitle = meta.stateLabel,
                icon = meta.icon,
                isActiveState = false,
                accentTertiary = enumId.accentTertiary,
                isCustom = false
            )
        }
        customHidden + builtInHidden
    }

    val serviceTargetsById = remember(customServiceTiles) {
        (ServiceReachabilityChecker.targets + customServiceTiles.mapNotNull { it.toServiceTarget() })
            .associateBy { it.id }
    }

    val serviceActiveItems = remember(activeServiceTileIds, serviceTargetsById, customServiceById) {
        activeServiceTileIds.mapNotNull { id ->
            val target = serviceTargetsById[id] ?: return@mapNotNull null
            val custom = customServiceById[id]
            EditorTileItem(
                id = target.id,
                title = target.name,
                subtitle = target.host,
                icon = if (custom != null) iconForCustomKey(custom.iconKey) else iconForService(target.id),
                isActiveState = true,
                isCustom = custom != null
            )
        }
    }

    val serviceAvailableItems = remember(activeServiceTileIds, customServiceTiles, customServiceById) {
        TileOrderManager.availableServiceTargets(activeServiceTileIds, customServiceTiles)
            .sortedByDescending { customServiceById.containsKey(it.id) }
            .map { target ->
                val custom = customServiceById[target.id]
                EditorTileItem(
                    id = target.id,
                    title = target.name,
                    subtitle = target.host,
                    icon = if (custom != null) iconForCustomKey(custom.iconKey) else iconForService(target.id),
                    isActiveState = false,
                    isCustom = custom != null
                )
            }
    }

    val activeItems = if (selectedTab == TileEditorTab.QUICK_SETUP) quickActiveItems else serviceActiveItems
    val availableItems = if (selectedTab == TileEditorTab.QUICK_SETUP) quickAvailableItems else serviceAvailableItems
    val currentIds = if (selectedTab == TileEditorTab.QUICK_SETUP) activeQuickTileIds else activeServiceTileIds
    val currentSaveCallback = if (selectedTab == TileEditorTab.QUICK_SETUP) onSaveQuickTiles else onSaveServiceTiles
    val currentResetCallback = if (selectedTab == TileEditorTab.QUICK_SETUP) onResetQuickTiles else onResetServiceTiles

    val onEditCustomItem: (String) -> Unit = { id ->
        if (selectedTab == TileEditorTab.QUICK_SETUP) {
            customQuickById[id]?.let { editingQuickTile = it }
        } else {
            customServiceById[id]?.let { editingServiceTile = it }
        }
    }

    val latestIds by rememberUpdatedState(currentIds)
    val latestSave by rememberUpdatedState(currentSaveCallback)

    // Root bounds & drop geometry for smooth long-press drag-and-drop (Android 13+ QS style)
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var activeZoneBounds by remember { mutableStateOf<Rect?>(null) }
    var availableZoneBounds by remember { mutableStateOf<Rect?>(null) }
    val activeTileBounds = remember { mutableStateMapOf<String, Rect>() }
    var dragSession by remember { mutableStateOf<TileDragSession?>(null) }

    LaunchedEffect(selectedTab, currentIds) {
        val valid = currentIds.toSet()
        activeTileBounds.keys.retainAll(valid)
        if (focusedActiveId != null && focusedActiveId !in valid) {
            focusedActiveId = null
        }
    }

    val closeWithAnimation: () -> Unit = {
        scope.launch {
            runCatching { sheetState.hide() }
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        rootOriginInRoot = coords.positionInRoot()
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Android 13+ QS customizer bar: Title + Reset + Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.tilesEditorTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                focusedActiveId = null
                                currentResetCallback()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("tile_editor_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = strings.tilesReset,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.tilesReset,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Button(
                            onClick = closeWithAnimation,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("tile_editor_done_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = strings.tilesDone,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = strings.tilesDone,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Quick Setup <-> Services segmented tab
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == TileEditorTab.QUICK_SETUP,
                        onClick = {
                            dragSession = null
                            selectedTab = TileEditorTab.QUICK_SETUP
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tile_editor_tab_quick")
                    ) {
                        Text(
                            text = "${strings.tilesTabQuickSetup} (${activeQuickTileIds.size})",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = selectedTab == TileEditorTab.SERVICES,
                        onClick = {
                            dragSession = null
                            selectedTab = TileEditorTab.SERVICES
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tile_editor_tab_services")
                    ) {
                        Text(
                            text = "${strings.tilesTabServices} (${activeServiceTileIds.size})",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (selectedTab == TileEditorTab.QUICK_SETUP) {
                            showCreateQuickDialog = true
                        } else {
                            showCreateServiceDialog = true
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tile_editor_create_custom_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.tilesCreateCustomButton,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectedTab == TileEditorTab.QUICK_SETUP && onRequestAddSystemTile != null) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRequestAddSystemTile()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("tile_editor_add_system_qs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.qsSystemTileAddAction,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = strings.tilesDragHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Scrollable QS active + available grid (scroll disabled while dragging so drag stays silky)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(
                            state = rememberScrollState(),
                            enabled = dragSession == null
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Active Tiles Section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    activeZoneBounds = coords.boundsInRoot()
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(strings.tilesActiveSection, activeItems.size),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Contextual 1-tap reorder bar when user taps an active tile
                        val selectedIndex = focusedActiveId?.let { fid ->
                            currentIds.indexOf(fid).takeIf { it >= 0 }
                        }
                        AnimatedVisibility(
                            visible = selectedIndex != null,
                            enter = expandVertically(tween(150)) + fadeIn(tween(150)),
                            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                        ) {
                            val idx = selectedIndex ?: 0
                            val selTile = activeItems.getOrNull(idx)
                            if (selTile != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = selTile.title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (selTile.isCustom) {
                                                Surface(
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onEditCustomItem(selTile.id)
                                                    },
                                                    color = Color.Transparent,
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .testTag("tile_editor_edit_focused")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Edit,
                                                            contentDescription = String.format(strings.tilesEditCustom, selTile.title),
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Surface(
                                                onClick = {
                                                    if (idx > 0) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        latestSave(TileOrderManager.reorderList(latestIds, idx, idx - 1))
                                                    }
                                                },
                                                enabled = idx > 0,
                                                color = Color.Transparent,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .testTag("tile_editor_move_prev")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                                        contentDescription = strings.tilesMoveEarlier,
                                                        tint = if (idx > 0) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f)
                                                        }
                                                    )
                                                }
                                            }
                                            Surface(
                                                onClick = {
                                                    if (idx < latestIds.lastIndex) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        latestSave(TileOrderManager.reorderList(latestIds, idx, idx + 1))
                                                    }
                                                },
                                                enabled = idx < latestIds.lastIndex,
                                                color = Color.Transparent,
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .testTag("tile_editor_move_next")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                        contentDescription = strings.tilesMoveLater,
                                                        tint = if (idx < latestIds.lastIndex) {
                                                            MaterialTheme.colorScheme.onSecondaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.3f)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (activeItems.isEmpty()) {
                            val isHoveringAdd = dragSession?.fromAvailable == true &&
                                activeZoneBounds?.contains(dragSession!!.pointerInRoot) == true
                            Surface(
                                color = if (isHoveringAdd) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = BorderStroke(
                                    width = 1.2.dp,
                                    color = if (isHoveringAdd) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.tilesEmptyActive,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        } else {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val columns = if (maxWidth >= 520.dp) 3 else 2
                                val rows = remember(activeItems, columns) { activeItems.chunked(columns) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                val isDragged = dragSession?.tile?.id == item.id
                                                val isFocused = focusedActiveId == item.id
                                                var myBounds by remember(item.id) { mutableStateOf(Rect.Zero) }

                                                EditorTilePill(
                                                    item = item,
                                                    isAddTray = false,
                                                    isSelected = isFocused,
                                                    isGhostPlaceholder = isDragged,
                                                    actionBadgeDescription = String.format(strings.tilesRemoveTile, item.title),
                                                    editBadgeDescription = String.format(strings.tilesEditCustom, item.title),
                                                    onTileClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        focusedActiveId = if (focusedActiveId == item.id) null else item.id
                                                    },
                                                    onActionClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (focusedActiveId == item.id) focusedActiveId = null
                                                        latestSave(latestIds.filterNot { it == item.id })
                                                    },
                                                    onEditClick = if (item.isCustom) {
                                                        {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onEditCustomItem(item.id)
                                                        }
                                                    } else null,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .onGloballyPositioned { coords ->
                                                            if (coords.isAttached) {
                                                                val rect = coords.boundsInRoot()
                                                                myBounds = rect
                                                                activeTileBounds[item.id] = rect
                                                            }
                                                        }
                                                        .pointerInput(item.id) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = { localOffset ->
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    focusedActiveId = item.id
                                                                    val bounds = activeTileBounds[item.id] ?: myBounds
                                                                    val startPointer = bounds.topLeft + localOffset
                                                                    dragSession = TileDragSession(
                                                                        tile = item,
                                                                        fromAvailable = false,
                                                                        pointerInRoot = startPointer,
                                                                        touchOffsetInTile = localOffset,
                                                                        size = IntSize(
                                                                            bounds.width.roundToInt(),
                                                                            bounds.height.roundToInt()
                                                                        )
                                                                    )
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    val cur = dragSession ?: return@detectDragGesturesAfterLongPress
                                                                    val nextPtr = cur.pointerInRoot + dragAmount
                                                                    dragSession = cur.copy(pointerInRoot = nextPtr)

                                                                    val targetEntry = activeTileBounds.entries.firstOrNull { (otherId, rect) ->
                                                                        otherId != item.id && rect.contains(nextPtr)
                                                                    }
                                                                    if (targetEntry != null) {
                                                                        val idsNow = latestIds
                                                                        val fromIdx = idsNow.indexOf(item.id)
                                                                        val toIdx = idsNow.indexOf(targetEntry.key)
                                                                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            latestSave(TileOrderManager.reorderList(idsNow, fromIdx, toIdx))
                                                                        }
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    val cur = dragSession
                                                                    if (cur != null && availableZoneBounds?.contains(cur.pointerInRoot) == true) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        if (focusedActiveId == item.id) focusedActiveId = null
                                                                        latestSave(latestIds.filterNot { it == item.id })
                                                                    }
                                                                    dragSession = null
                                                                },
                                                                onDragCancel = {
                                                                    dragSession = null
                                                                }
                                                            )
                                                        }
                                                        .testTag("tile_editor_active_${item.id}")
                                                )
                                            }
                                            repeat(columns - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    // Available (Hidden) Tiles Section
                    val isDraggingActiveOverAvailable = dragSession?.fromAvailable == false &&
                        availableZoneBounds?.contains(dragSession!!.pointerInRoot) == true

                    val availContainerBg by animateColorAsState(
                        targetValue = if (isDraggingActiveOverAvailable) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(160),
                        label = "avail_drop_bg"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(availContainerBg)
                            .padding(vertical = if (isDraggingActiveOverAvailable) 8.dp else 0.dp)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    availableZoneBounds = coords.boundsInRoot()
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isDraggingActiveOverAvailable) {
                                    strings.tilesDropToRemove
                                } else {
                                    strings.tilesAvailableSection
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isDraggingActiveOverAvailable) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        if (availableItems.isEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.tilesAllAdded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val columns = if (maxWidth >= 520.dp) 3 else 2
                                val rows = remember(availableItems, columns) { availableItems.chunked(columns) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rows.forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { item ->
                                                val isDragged = dragSession?.tile?.id == item.id
                                                var myBounds by remember(item.id) { mutableStateOf(Rect.Zero) }

                                                EditorTilePill(
                                                    item = item,
                                                    isAddTray = true,
                                                    isSelected = false,
                                                    isGhostPlaceholder = isDragged,
                                                    actionBadgeDescription = String.format(strings.tilesAddTile, item.title),
                                                    editBadgeDescription = String.format(strings.tilesEditCustom, item.title),
                                                    onTileClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val current = latestIds
                                                        if (item.id !in current) {
                                                            latestSave(current + item.id)
                                                        }
                                                    },
                                                    onActionClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val current = latestIds
                                                        if (item.id !in current) {
                                                            latestSave(current + item.id)
                                                        }
                                                    },
                                                    onEditClick = if (item.isCustom) {
                                                        {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            onEditCustomItem(item.id)
                                                        }
                                                    } else null,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .onGloballyPositioned { coords ->
                                                            if (coords.isAttached) {
                                                                myBounds = coords.boundsInRoot()
                                                            }
                                                        }
                                                        .pointerInput(item.id) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = { localOffset ->
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    dragSession = TileDragSession(
                                                                        tile = item,
                                                                        fromAvailable = true,
                                                                        pointerInRoot = myBounds.topLeft + localOffset,
                                                                        touchOffsetInTile = localOffset,
                                                                        size = IntSize(
                                                                            myBounds.width.roundToInt(),
                                                                            myBounds.height.roundToInt()
                                                                        )
                                                                    )
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    val cur = dragSession ?: return@detectDragGesturesAfterLongPress
                                                                    dragSession = cur.copy(pointerInRoot = cur.pointerInRoot + dragAmount)
                                                                },
                                                                onDragEnd = {
                                                                    val cur = dragSession
                                                                    if (cur != null) {
                                                                        val droppedInActive = activeZoneBounds?.contains(cur.pointerInRoot) == true ||
                                                                            (availableZoneBounds?.let { cur.pointerInRoot.y < it.top } == true)
                                                                        if (droppedInActive) {
                                                                            val current = latestIds
                                                                            if (item.id !in current) {
                                                                                val targetId = activeTileBounds.entries
                                                                                    .firstOrNull { (_, r) -> r.contains(cur.pointerInRoot) }
                                                                                    ?.key
                                                                                val insertIdx = targetId?.let { current.indexOf(it) }
                                                                                val updated = if (insertIdx != null && insertIdx >= 0) {
                                                                                    current.toMutableList().apply { add(insertIdx, item.id) }
                                                                                } else {
                                                                                    current + item.id
                                                                                }
                                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                latestSave(updated)
                                                                            }
                                                                        }
                                                                    }
                                                                    dragSession = null
                                                                },
                                                                onDragCancel = {
                                                                    dragSession = null
                                                                }
                                                            )
                                                        }
                                                        .testTag("tile_editor_available_${item.id}")
                                                )
                                            }
                                            repeat(columns - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }
            }

            // Floating lifted preview tile during active long-press drag
            val floating = dragSession
            if (floating != null && floating.size.width > 0 && floating.size.height > 0) {
                val topLeftX = (floating.pointerInRoot.x - floating.touchOffsetInTile.x - rootOriginInRoot.x).roundToInt()
                val topLeftY = (floating.pointerInRoot.y - floating.touchOffsetInTile.y - rootOriginInRoot.y).roundToInt()
                val wDp = with(density) { floating.size.width.toDp() }
                val hDp = with(density) { floating.size.height.toDp() }
                EditorTilePill(
                    item = floating.tile,
                    isAddTray = false,
                    isSelected = true,
                    isGhostPlaceholder = false,
                    actionBadgeDescription = floating.tile.title,
                    editBadgeDescription = floating.tile.title,
                    onTileClick = {},
                    onActionClick = {},
                    onEditClick = null,
                    modifier = Modifier
                        .offset { IntOffset(topLeftX, topLeftY) }
                        .size(wDp, hDp)
                        .graphicsLayer {
                            scaleX = 1.05f
                            scaleY = 1.05f
                            shadowElevation = 18f
                            alpha = 0.96f
                        }
                )
            }
        }
    }

    if (showCreateQuickDialog || editingQuickTile != null) {
        CustomQuickTileDialog(
            initialTile = editingQuickTile,
            profiles = profiles,
            routingRules = routingRules,
            onDismiss = {
                showCreateQuickDialog = false
                editingQuickTile = null
            },
            onSaveTile = onSaveCustomQuickTile,
            onSaveNewRuleTile = onSaveCustomRuleTile,
            onDeleteTile = editingQuickTile?.let { tile ->
                { id ->
                    if (focusedActiveId == id) focusedActiveId = null
                    onDeleteCustomQuickTile(id)
                }
            }
        )
    }

    if (showCreateServiceDialog || editingServiceTile != null) {
        CustomServiceTileDialog(
            initialTile = editingServiceTile,
            onDismiss = {
                showCreateServiceDialog = false
                editingServiceTile = null
            },
            onSaveTile = onSaveCustomServiceTile,
            onDeleteTile = editingServiceTile?.let { tile ->
                { id ->
                    if (focusedActiveId == id) focusedActiveId = null
                    onDeleteCustomServiceTile(id)
                }
            }
        )
    }
}

@Composable
private fun EditorTilePill(
    item: EditorTileItem,
    isAddTray: Boolean,
    isSelected: Boolean,
    isGhostPlaceholder: Boolean,
    actionBadgeDescription: String,
    editBadgeDescription: String,
    onTileClick: () -> Unit,
    onActionClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isAddTray -> MaterialTheme.colorScheme.surfaceContainerLowest
        item.isActiveState && item.accentTertiary -> MaterialTheme.colorScheme.tertiaryContainer
        item.isActiveState -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fgColor = when {
        isAddTray -> MaterialTheme.colorScheme.onSurfaceVariant
        item.isActiveState && item.accentTertiary -> MaterialTheme.colorScheme.onTertiaryContainer
        item.isActiveState -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isSelected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        isAddTray -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        else -> null
    }

    Surface(
        color = bgColor,
        border = border,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = if (!isAddTray) 2.dp else 0.dp,
        modifier = modifier
            .height(60.dp)
            .alpha(if (isGhostPlaceholder) 0.25f else 1f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onTileClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isAddTray) {
                Icon(
                    imageVector = Icons.Rounded.DragIndicator,
                    contentDescription = null,
                    tint = fgColor.copy(alpha = 0.45f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (!isAddTray) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = fgColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onEditClick != null) {
                Surface(
                    onClick = onEditClick,
                    color = fgColor.copy(alpha = 0.10f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("tile_editor_edit_${item.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = editBadgeDescription,
                            tint = fgColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Crisp Android 13+ style + / − pill badge
            Surface(
                onClick = onActionClick,
                color = if (isAddTray) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                } else {
                    fgColor.copy(alpha = 0.14f)
                },
                shape = CircleShape,
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isAddTray) Icons.Rounded.Add else Icons.Rounded.Remove,
                        contentDescription = actionBadgeDescription,
                        tint = if (isAddTray) MaterialTheme.colorScheme.onPrimaryContainer else fgColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
