package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ServerMatchStatus
import com.example.core.ServerServiceMatchResult
import com.example.core.ServiceFailReason
import com.example.core.ServiceReachabilityChecker
import com.example.i18n.LocalStrings
import com.example.model.CustomServiceTile
import com.example.model.Subscription
import com.example.model.VpnProfile
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import com.example.viewmodel.ServicePickerUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ServiceServerPickerSheet(
    state: ServicePickerUiState,
    profiles: List<VpnProfile>,
    subscriptions: List<Subscription>,
    customServiceTiles: List<CustomServiceTile> = emptyList(),
    activeProfileId: String?,
    isConnected: Boolean,
    pinnedAutoTargetId: String = "",
    pinnedAutoTargetUrl: String = "",
    onDismiss: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onCustomUrlChange: (String) -> Unit,
    onSelectScope: (String) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onAutoPickAndConnect: () -> Unit = {},
    onPinAutoTarget: () -> Unit = {},
    onApplyServer: (VpnProfile) -> Unit,
    onToggleFavorite: (VpnProfile) -> Unit,
    onToggleLowPriority: (VpnProfile) -> Unit
) {
    if (!state.isOpen) return

    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isApplying by remember(state.isOpen) { mutableStateOf(false) }

    val applyWithCleanDismiss: (VpnProfile) -> Unit = { profile ->
        if (!isApplying) {
            isApplying = true
            keyboard?.hide()
            scope.launch {
                runCatching { sheetState.hide() }
                onApplyServer(profile)
            }
        }
    }

    val isCustomSelected = state.selectedTargetId == ServiceReachabilityChecker.CUSTOM_TARGET_ID
    val customTargets = remember(customServiceTiles) {
        customServiceTiles.mapNotNull { tile ->
            tile.toServiceTarget()?.let { it to tile.iconKey }
        }
    }
    val favoriteCount = remember(profiles) { profiles.count { it.favorite } }
    val activeSubs = remember(subscriptions, profiles) {
        subscriptions.filter { sub -> profiles.any { it.subscriptionId == sub.id } }
    }
    val scopedCount = remember(profiles, state.scopeKey) {
        when (state.scopeKey) {
            ServicePickerUiState.SCOPE_ALL -> profiles.size
            ServicePickerUiState.SCOPE_FAVORITES -> profiles.count { it.favorite }.takeIf { it > 0 } ?: profiles.size
            else -> profiles.count { it.subscriptionId == state.scopeKey }.takeIf { it > 0 } ?: profiles.size
        }
    }
    val best = state.bestResult

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("service_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TravelExplore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.servicePickerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.servicePickerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("service_picker_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancel
                    )
                }
            }

            // Horizontal rail of built-in services + Custom URL chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isCustomSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectTarget(ServiceReachabilityChecker.CUSTOM_TARGET_ID)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = strings.servicePickerCustomChip,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier.testTag("service_picker_chip_custom")
                )
                customTargets.forEach { (target, iconKey) ->
                    val selected = state.selectedTargetId == target.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTarget(target.id)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForCustomKey(iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = target.name,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("service_picker_chip_${target.id}")
                    )
                }
                ServiceReachabilityChecker.targets.forEach { target ->
                    val selected = state.selectedTargetId == target.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTarget(target.id)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForService(target.id),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = target.name,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("service_picker_chip_${target.id}")
                    )
                }
            }

            // Custom domain / URL input when selected
            AnimatedVisibility(
                visible = isCustomSelected,
                enter = expandVertically(tween(180)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                OutlinedTextField(
                    value = state.customUrlInput,
                    onValueChange = onCustomUrlChange,
                    label = { Text(strings.servicePickerCustomLabel) },
                    placeholder = {
                        Text(
                            text = strings.servicePickerCustomHint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    isError = state.customUrlError,
                    supportingText = if (state.customUrlError) {
                        { Text(strings.servicePickerCustomInvalid) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            onStartScan()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("service_picker_custom_input")
                )
            }

            // Scope filter (All / Favorites / Subscriptions) when useful
            if (favoriteCount > 0 || activeSubs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.scopeKey == ServicePickerUiState.SCOPE_ALL,
                        onClick = { onSelectScope(ServicePickerUiState.SCOPE_ALL) },
                        enabled = !state.isScanning,
                        label = {
                            Text(
                                text = "${strings.servicePickerScopeAll} (${profiles.size})",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("service_picker_scope_all")
                    )
                    if (favoriteCount > 0) {
                        FilterChip(
                            selected = state.scopeKey == ServicePickerUiState.SCOPE_FAVORITES,
                            onClick = { onSelectScope(ServicePickerUiState.SCOPE_FAVORITES) },
                            enabled = !state.isScanning,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "${strings.servicePickerScopeFav} ($favoriteCount)",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("service_picker_scope_fav")
                        )
                    }
                    activeSubs.forEach { sub ->
                        val count = profiles.count { it.subscriptionId == sub.id }
                        FilterChip(
                            selected = state.scopeKey == sub.id,
                            onClick = { onSelectScope(sub.id) },
                            enabled = !state.isScanning,
                            label = {
                                Text(
                                    text = "${sub.name.ifBlank { "Sub" }} ($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            // Primary action button (Start / Re-scan / Stop)
            Button(
                onClick = {
                    keyboard?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (state.isScanning) onStopScan() else onStartScan()
                },
                enabled = state.isScanning || (profiles.isNotEmpty() && (!isCustomSelected || state.customUrlInput.isNotBlank())),
                shape = RoundedCornerShape(16.dp),
                colors = if (state.isScanning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("service_picker_scan_button")
            ) {
                if (state.isScanning) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = strings.serviceCheckStop,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${strings.serviceCheckStop} · ${state.completedCount}/${state.totalCount}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false
                    )
                } else {
                    Icon(
                        imageVector = if (state.hasScanned) Icons.Rounded.Refresh else Icons.Rounded.TravelExplore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val targetTitle = if (isCustomSelected) {
                        state.customUrlInput.trim().removePrefix("https://").removePrefix("http://")
                            .substringBefore('/').ifBlank { strings.servicePickerCustomChip }
                    } else {
                        state.activeTarget.name
                    }
                    val btnLabel = if (state.hasScanned) {
                        "${strings.servicePickerRescan} · $targetTitle"
                    } else {
                        "${strings.servicePickerStart} · $targetTitle ($scopedCount)"
                    }
                    Text(
                        text = btnLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (profiles.isNotEmpty() && !state.isScanning) {
                val isCurrentlyPinned = pinnedAutoTargetId.isNotBlank() &&
                    pinnedAutoTargetId == state.selectedTargetId &&
                    (!isCustomSelected || pinnedAutoTargetUrl.trim().equals(state.customUrlInput.trim(), ignoreCase = true))
                val targetValid = !isCustomSelected || ServiceReachabilityChecker.buildCustomTarget(state.customUrlInput) != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            keyboard?.hide()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                runCatching { sheetState.hide() }
                                onAutoPickAndConnect()
                            }
                        },
                        enabled = targetValid,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("service_picker_auto_connect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = strings.servicePickerAutoConnectBtn,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            keyboard?.hide()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPinAutoTarget()
                        },
                        enabled = isCurrentlyPinned || targetValid,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("service_picker_pin_autoselect_button")
                    ) {
                        if (isCurrentlyPinned) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = if (isCurrentlyPinned) {
                                strings.servicePickerPinnedAutoTargetBtn
                            } else {
                                strings.servicePickerPinAutoTargetBtn
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isCurrentlyPinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Live progress bar
            AnimatedVisibility(
                visible = state.isScanning,
                enter = expandVertically(tween(160)) + fadeIn(tween(130)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(110))
            ) {
                val progress by animateFloatAsState(
                    targetValue = if (state.totalCount > 0) {
                        state.completedCount.toFloat() / state.totalCount.toFloat()
                    } else 0f,
                    animationSpec = tween(220),
                    label = "picker_scan_progress"
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    strokeCap = StrokeCap.Round
                )
            }

            // Recommended best server hero card
            AnimatedVisibility(
                visible = best != null,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                best?.let { winner ->
                    val liveWinnerProfile = remember(profiles, winner.profile) {
                        profiles.firstOrNull { it.id == winner.profile.id } ?: winner.profile
                    }
                    val isAlreadyActive = liveWinnerProfile.id == activeProfileId && isConnected
                    var bestMenuExpanded by remember(liveWinnerProfile.id) { mutableStateOf(false) }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = semantic.pingFast.copy(alpha = 0.11f),
                            border = BorderStroke(1.2.dp, semantic.pingFast.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        bestMenuExpanded = true
                                    }
                                )
                                .testTag("service_picker_best_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EmojiEvents,
                                            contentDescription = null,
                                            tint = semantic.pingFast,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = String.format(strings.servicePickerBestFor, state.activeTarget.name),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = semantic.pingFast,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = semantic.pingFast.copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = "${winner.latencyMs} ms",
                                            style = MonoTextStyle.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = semantic.pingFast,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = liveWinnerProfile.name.ifBlank { liveWinnerProfile.address },
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            ServerPriorityIndicators(liveWinnerProfile)
                                        }
                                        Text(
                                            text = buildString {
                                                append(liveWinnerProfile.protocol.uppercase())
                                                if (liveWinnerProfile.security.isNotBlank() &&
                                                    !liveWinnerProfile.security.equals("none", ignoreCase = true)
                                                ) {
                                                    append(" · ").append(liveWinnerProfile.security.uppercase())
                                                }
                                                if (winner.httpCode > 0) {
                                                    append(" · HTTP ").append(winner.httpCode)
                                                }
                                            },
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (isAlreadyActive) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = semantic.pingFast.copy(alpha = 0.18f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = semantic.pingFast,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = strings.servicePickerActive,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = semantic.pingFast,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                applyWithCleanDismiss(liveWinnerProfile)
                                            },
                                            enabled = !isApplying,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = semantic.pingFast,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier
                                                .heightIn(min = 42.dp)
                                                .testTag("service_picker_apply_best")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = if (isConnected) strings.servicePickerSwitch else strings.servicePickerConnect,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        ServerPriorityDropdownMenu(
                            expanded = bestMenuExpanded,
                            profile = liveWinnerProfile,
                            onDismissRequest = { bestMenuExpanded = false },
                            onToggleFavorite = { onToggleFavorite(liveWinnerProfile) },
                            onToggleLowPriority = { onToggleLowPriority(liveWinnerProfile) }
                        )
                    }
                }
            }

            // Summary strip once scanning started
            if (state.hasScanned && state.completedCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PickerStatPill(
                        label = strings.serviceCheckOk,
                        count = state.availableCount,
                        color = semantic.pingFast,
                        modifier = Modifier.weight(1f)
                    )
                    PickerStatPill(
                        label = strings.serviceCheckGeo,
                        count = state.geoBlockedCount,
                        color = semantic.pingMedium,
                        modifier = Modifier.weight(1f)
                    )
                    PickerStatPill(
                        label = strings.serviceCheckBlocked,
                        count = state.blockedCount,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Results list / Empty / Idle state
            when {
                profiles.isEmpty() -> {
                    PickerInfoBox(
                        icon = Icons.Rounded.ErrorOutline,
                        message = strings.servicePickerNoServers
                    )
                }
                !state.hasScanned -> {
                    PickerInfoBox(
                        icon = Icons.Rounded.TravelExplore,
                        message = strings.servicePickerIdleHint
                    )
                }
                !state.isScanning && state.results.isNotEmpty() && state.availableCount == 0 -> {
                    PickerInfoBox(
                        icon = Icons.Rounded.SearchOff,
                        message = String.format(strings.servicePickerNoAvailable, state.activeTarget.name),
                        tint = MaterialTheme.colorScheme.error
                    )
                    ServerMatchResultsList(
                        results = state.results,
                        profiles = profiles,
                        activeProfileId = activeProfileId,
                        isConnected = isConnected,
                        onApplyServer = applyWithCleanDismiss,
                        onToggleFavorite = onToggleFavorite,
                        onToggleLowPriority = onToggleLowPriority,
                        modifier = Modifier.heightIn(max = 260.dp)
                    )
                }
                else -> {
                    ServerMatchResultsList(
                        results = state.results,
                        profiles = profiles,
                        activeProfileId = activeProfileId,
                        isConnected = isConnected,
                        onApplyServer = applyWithCleanDismiss,
                        onToggleFavorite = onToggleFavorite,
                        onToggleLowPriority = onToggleLowPriority,
                        modifier = Modifier.heightIn(max = 340.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerMatchResultsList(
    results: List<ServerServiceMatchResult>,
    profiles: List<VpnProfile>,
    activeProfileId: String?,
    isConnected: Boolean,
    onApplyServer: (VpnProfile) -> Unit,
    onToggleFavorite: (VpnProfile) -> Unit,
    onToggleLowPriority: (VpnProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("service_picker_results_list"),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        contentPadding = PaddingValues(bottom = 6.dp)
    ) {
        itemsIndexed(
            items = results,
            key = { idx, item -> item.profile.id.takeIf { it.isNotBlank() }?.let { "${it}_$idx" } ?: "row_$idx" }
        ) { index, item ->
            val rank = if (item.status == ServerMatchStatus.AVAILABLE) index + 1 else null
            val liveProfile = remember(profiles, item.profile) {
                profiles.firstOrNull { it.id == item.profile.id } ?: item.profile
            }
            ServerMatchRow(
                item = item,
                liveProfile = liveProfile,
                rank = rank,
                isActive = liveProfile.id == activeProfileId,
                isConnected = isConnected,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onApplyServer(liveProfile)
                },
                onToggleFavorite = { onToggleFavorite(liveProfile) },
                onToggleLowPriority = { onToggleLowPriority(liveProfile) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerMatchRow(
    item: ServerServiceMatchResult,
    liveProfile: VpnProfile,
    rank: Int?,
    isActive: Boolean,
    isConnected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleLowPriority: () -> Unit
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember(liveProfile.id) { mutableStateOf(false) }

    val statusColor by animateColorAsState(
        targetValue = when (item.status) {
            ServerMatchStatus.AVAILABLE -> if (item.latencyMs in 1..450) semantic.pingFast else semantic.pingMedium
            ServerMatchStatus.GEO_BLOCKED -> semantic.pingMedium
            ServerMatchStatus.BLOCKED -> MaterialTheme.colorScheme.error
            ServerMatchStatus.CHECKING -> MaterialTheme.colorScheme.primary
            ServerMatchStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "match_row_fg"
    )

    val containerColor = when (item.status) {
        ServerMatchStatus.AVAILABLE -> semantic.pingFast.copy(alpha = 0.06f)
        ServerMatchStatus.GEO_BLOCKED -> semantic.pingMedium.copy(alpha = 0.07f)
        ServerMatchStatus.BLOCKED -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
        ServerMatchStatus.CHECKING, ServerMatchStatus.PENDING -> MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val statusText = when (item.status) {
        ServerMatchStatus.PENDING -> strings.servicePickerPending
        ServerMatchStatus.CHECKING -> strings.testing
        ServerMatchStatus.AVAILABLE -> "${item.latencyMs} ms"
        ServerMatchStatus.GEO_BLOCKED -> if (item.httpCode >= 400) {
            "${strings.serviceCheckGeo} · ${item.httpCode}"
        } else {
            strings.serviceCheckGeo
        }
        ServerMatchStatus.BLOCKED -> when (item.failReason) {
            ServiceFailReason.TIMEOUT -> strings.pingTimeout
            ServiceFailReason.TLS_BLOCK -> strings.serviceCheckTlsBlock
            ServiceFailReason.DNS_ERROR -> strings.serviceCheckDnsError
            ServiceFailReason.CONN_RESET -> strings.serviceCheckConnReset
            ServiceFailReason.HTTP_ERROR -> if (item.httpCode > 0) "HTTP ${item.httpCode}" else strings.serviceCheckBlocked
            ServiceFailReason.NONE -> strings.serviceCheckBlocked
        }
    }

    val canTap = item.status == ServerMatchStatus.AVAILABLE || item.status == ServerMatchStatus.GEO_BLOCKED

    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = if (item.status == ServerMatchStatus.AVAILABLE) {
                BorderStroke(1.dp, statusColor.copy(alpha = 0.25f))
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(
                    onClick = { if (canTap) onClick() },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    }
                )
                .testTag("service_picker_row_${liveProfile.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = if (item.status == ServerMatchStatus.PENDING) 0.08f else 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    when (item.status) {
                        ServerMatchStatus.CHECKING -> CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.8.dp,
                            color = statusColor
                        )
                        ServerMatchStatus.AVAILABLE -> Text(
                            text = "#${rank ?: 1}",
                            style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = statusColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        ServerMatchStatus.GEO_BLOCKED -> Icon(
                            imageVector = Icons.Rounded.PublicOff,
                            contentDescription = strings.serviceCheckGeo,
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                        ServerMatchStatus.BLOCKED -> Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.serviceCheckBlocked,
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                        ServerMatchStatus.PENDING -> Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.45f))
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = liveProfile.name.ifBlank { liveProfile.address },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (item.status == ServerMatchStatus.BLOCKED) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ServerPriorityIndicators(liveProfile)
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = strings.servicePickerActive,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(liveProfile.protocol.uppercase())
                            if (liveProfile.security.isNotBlank() &&
                                !liveProfile.security.equals("none", ignoreCase = true)
                            ) {
                                append(" · ").append(liveProfile.security.uppercase())
                            }
                            if (item.engineTag.isNotBlank()) {
                                append(" · ").append(item.engineTag)
                            }
                        },
                        style = MonoTextStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = statusText,
                        style = if (item.status == ServerMatchStatus.AVAILABLE) {
                            MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
                        },
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (item.status == ServerMatchStatus.AVAILABLE && !(isActive && isConnected)) {
                        Text(
                            text = if (isConnected) strings.servicePickerSwitch else strings.servicePickerConnect,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        ServerPriorityDropdownMenu(
            expanded = menuExpanded,
            profile = liveProfile,
            onDismissRequest = { menuExpanded = false },
            onToggleFavorite = onToggleFavorite,
            onToggleLowPriority = onToggleLowPriority
        )
    }
}

@Composable
private fun PickerStatPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = if (count > 0) 0.13f else 0.06f),
        shape = RoundedCornerShape(11.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (count > 0) color else color.copy(alpha = 0.4f))
            )
            Text(
                text = count.toString(),
                style = MonoTextStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                color = if (count > 0) color else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PickerInfoBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = 0.85f),
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
