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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ServiceCheckResult
import com.example.core.ServiceCheckStatus
import com.example.core.ServiceFailReason
import com.example.i18n.LocalStrings
import com.example.model.CustomServiceTile
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import com.example.viewmodel.ServiceCheckUiState

@Composable
fun ServiceCheckCard(
    state: ServiceCheckUiState,
    activeTileIds: List<String>,
    customServiceTiles: List<CustomServiceTile> = emptyList(),
    canUseTunnelProxy: Boolean,
    hasServers: Boolean,
    onCheckAll: () -> Unit,
    onStopCheck: () -> Unit,
    onCheckSingle: (String) -> Unit,
    onPreferTunnelChange: (Boolean) -> Unit,
    onFindBestServer: (serviceId: String?, autoStart: Boolean) -> Unit,
    onEditTiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val haptic = LocalHapticFeedback.current
    var showAllServices by remember { mutableStateOf(false) }

    val customIconById = remember(customServiceTiles) {
        customServiceTiles.associate { it.id to it.iconKey }
    }
    val resultsById = remember(state.results) { state.results.associateBy { it.target.id } }
    val primaryItems = remember(resultsById, activeTileIds) {
        activeTileIds.mapNotNull { resultsById[it] }
    }
    val activeIdSet = remember(activeTileIds) { activeTileIds.toSet() }
    val extraItems = remember(state.results, activeIdSet) {
        state.results.filter { it.target.id !in activeIdSet }
    }
    val visibleItems = if (showAllServices) primaryItems + extraItems else primaryItems
    val checkScopeItems = primaryItems.ifEmpty { state.results }
    val scopeDoneCount = remember(checkScopeItems) {
        checkScopeItems.count {
            it.status == ServiceCheckStatus.AVAILABLE ||
                it.status == ServiceCheckStatus.GEO_BLOCKED ||
                it.status == ServiceCheckStatus.BLOCKED
        }
    }
    val scopeOkCount = remember(checkScopeItems) {
        checkScopeItems.count { it.status == ServiceCheckStatus.AVAILABLE }
    }
    val scopeGeoCount = remember(checkScopeItems) {
        checkScopeItems.count { it.status == ServiceCheckStatus.GEO_BLOCKED }
    }
    val scopeBlockedCount = remember(checkScopeItems) {
        checkScopeItems.count { it.status == ServiceCheckStatus.BLOCKED }
    }
    val scopeHasResults = scopeDoneCount > 0

    val chevronRotation by animateFloatAsState(
        targetValue = if (showAllServices) 180f else 0f,
        animationSpec = tween(200),
        label = "service_more_chevron"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("service_check_card"),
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
                title = strings.serviceCheckTitle,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onEditTiles()
                            },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("service_check_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.tilesEditButton,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (state.isRunning) onStopCheck() else onCheckAll()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("service_check_run_button")
                        ) {
                            if (state.isRunning) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = strings.serviceCheckStop,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "$scopeDoneCount/${checkScopeItems.size}",
                                    style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Radar,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.serviceCheckRun,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            )

            // Tunnel vs Direct mode selector (when VPN tunnel is live) or subtle direct badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canUseTunnelProxy) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.preferTunnel,
                            onClick = { onPreferTunnelChange(true) },
                            enabled = !state.isRunning,
                            shape = RoundedCornerShape(12.dp),
                            label = {
                                Text(
                                    text = strings.serviceCheckModeTunnel,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("service_check_mode_tunnel")
                        )
                        FilterChip(
                            selected = !state.preferTunnel,
                            onClick = { onPreferTunnelChange(false) },
                            enabled = !state.isRunning,
                            shape = RoundedCornerShape(12.dp),
                            label = {
                                Text(
                                    text = strings.serviceCheckModeDirect,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.testTag("service_check_mode_direct")
                        )
                    }
                } else {
                    Text(
                        text = strings.serviceCheckHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (scopeHasResults && canUseTunnelProxy) {
                    val runLabel = if (state.lastRunViaTunnel == true) {
                        strings.serviceCheckModeTunnel
                    } else {
                        strings.serviceCheckModeDirect
                    }
                    Text(
                        text = "$scopeOkCount/${checkScopeItems.size} • $runLabel",
                        style = MonoTextStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live scan progress bar
            AnimatedVisibility(
                visible = state.isRunning,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                val progress by animateFloatAsState(
                    targetValue = if (checkScopeItems.isNotEmpty()) {
                        scopeDoneCount.toFloat() / checkScopeItems.size.toFloat()
                    } else 0f,
                    animationSpec = tween(220),
                    label = "service_scan_progress"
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

            // Compact color-coded summary strip once at least one service finished
            AnimatedVisibility(
                visible = scopeHasResults,
                enter = expandVertically(tween(200)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SummaryStatPill(
                        label = strings.serviceCheckOk,
                        count = scopeOkCount,
                        color = semantic.pingFast,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatPill(
                        label = strings.serviceCheckGeo,
                        count = scopeGeoCount,
                        color = semantic.pingMedium,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatPill(
                        label = strings.serviceCheckBlocked,
                        count = scopeBlockedCount,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Adaptive 2-col (phone) / 3-col (tablet) grid of tappable service status tiles
            if (visibleItems.isEmpty()) {
                Surface(
                    onClick = onEditTiles,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.tilesServiceEmptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 520.dp) 3 else 2
                    val rows = remember(visibleItems, columns) { visibleItems.chunked(columns) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { item ->
                                    ServiceStatusTile(
                                        result = item,
                                        customIconKey = customIconById[item.target.id],
                                        showFindButton = hasServers && (
                                            item.status == ServiceCheckStatus.GEO_BLOCKED ||
                                                item.status == ServiceCheckStatus.BLOCKED
                                            ),
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCheckSingle(item.target.id)
                                        },
                                        onFindServer = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onFindBestServer(item.target.id, true)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Quick entry to per-service best server matcher + expand/collapse extra services
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onFindBestServer(null, false)
                },
                enabled = hasServers,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("service_check_find_server_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.TravelExplore,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = strings.servicePickerAction,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (extraItems.isNotEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = { showAllServices = !showAllServices },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("service_check_toggle_more")
                    ) {
                        Text(
                            text = if (showAllServices) {
                                strings.serviceCheckShowLess
                            } else {
                                String.format(strings.serviceCheckShowMore, extraItems.size)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(chevronRotation)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = if (count > 0) 0.13f else 0.06f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
private fun ServiceStatusTile(
    result: ServiceCheckResult,
    customIconKey: String?,
    showFindButton: Boolean,
    onClick: () -> Unit,
    onFindServer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val isChecking = result.status == ServiceCheckStatus.CHECKING

    val statusColor by animateColorAsState(
        targetValue = when (result.status) {
            ServiceCheckStatus.AVAILABLE -> when {
                result.latencyMs in 1..450 -> semantic.pingFast
                else -> semantic.pingMedium
            }
            ServiceCheckStatus.GEO_BLOCKED -> semantic.pingMedium
            ServiceCheckStatus.BLOCKED -> MaterialTheme.colorScheme.error
            ServiceCheckStatus.IDLE, ServiceCheckStatus.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "service_tile_fg_${result.target.id}"
    )

    val containerBg by animateColorAsState(
        targetValue = when (result.status) {
            ServiceCheckStatus.AVAILABLE -> semantic.pingFast.copy(alpha = 0.08f)
            ServiceCheckStatus.GEO_BLOCKED -> semantic.pingMedium.copy(alpha = 0.10f)
            ServiceCheckStatus.BLOCKED -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            ServiceCheckStatus.IDLE, ServiceCheckStatus.CHECKING -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(220),
        label = "service_tile_bg_${result.target.id}"
    )

    val borderStroke = when (result.status) {
        ServiceCheckStatus.AVAILABLE -> BorderStroke(1.dp, semantic.pingFast.copy(alpha = 0.25f))
        ServiceCheckStatus.GEO_BLOCKED -> BorderStroke(1.dp, semantic.pingMedium.copy(alpha = 0.32f))
        ServiceCheckStatus.BLOCKED -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f))
        ServiceCheckStatus.IDLE, ServiceCheckStatus.CHECKING -> null
    }

    val statusLabel = when (result.status) {
        ServiceCheckStatus.IDLE -> strings.pingUntested
        ServiceCheckStatus.CHECKING -> strings.testing
        ServiceCheckStatus.AVAILABLE -> "${result.latencyMs} ms"
        ServiceCheckStatus.GEO_BLOCKED -> if (result.httpCode >= 400) {
            "${strings.serviceCheckGeo} · ${result.httpCode}"
        } else {
            strings.serviceCheckGeo
        }
        ServiceCheckStatus.BLOCKED -> when (result.failReason) {
            ServiceFailReason.TIMEOUT -> strings.pingTimeout
            ServiceFailReason.TLS_BLOCK -> strings.serviceCheckTlsBlock
            ServiceFailReason.DNS_ERROR -> strings.serviceCheckDnsError
            ServiceFailReason.CONN_RESET -> strings.serviceCheckConnReset
            ServiceFailReason.HTTP_ERROR -> if (result.httpCode > 0) "HTTP ${result.httpCode}" else strings.serviceCheckBlocked
            ServiceFailReason.NONE -> strings.serviceCheckBlocked
        }
    }

    Surface(
        onClick = onClick,
        enabled = !isChecking,
        color = containerBg,
        border = borderStroke,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .heightIn(min = 54.dp)
            .testTag("service_check_tile_${result.target.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(
                        when (result.status) {
                            ServiceCheckStatus.IDLE, ServiceCheckStatus.CHECKING ->
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> statusColor.copy(alpha = 0.16f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 1.8.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = if (customIconKey != null) {
                            iconForCustomKey(customIconKey)
                        } else {
                            iconForService(result.target.id)
                        },
                        contentDescription = result.target.name,
                        tint = if (result.status == ServiceCheckStatus.IDLE) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            statusColor
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result.target.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (result.status == ServiceCheckStatus.AVAILABLE ||
                        result.status == ServiceCheckStatus.GEO_BLOCKED ||
                        result.status == ServiceCheckStatus.BLOCKED
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                    }
                    Text(
                        text = statusLabel,
                        style = if (result.status == ServiceCheckStatus.AVAILABLE) {
                            MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        } else {
                            MaterialTheme.typography.labelSmall
                        },
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showFindButton) {
                Surface(
                    onClick = onFindServer,
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("service_tile_find_${result.target.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.TravelExplore,
                            contentDescription = String.format(strings.servicePickerFindFor, result.target.name),
                            tint = statusColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun iconForService(serviceId: String): ImageVector = when (serviceId) {
    "youtube" -> Icons.Rounded.PlayCircle
    "telegram" -> Icons.AutoMirrored.Rounded.Send
    "discord" -> Icons.Rounded.HeadsetMic
    "x" -> Icons.Rounded.AlternateEmail
    "instagram" -> Icons.Rounded.PhotoCamera
    "whatsapp" -> Icons.AutoMirrored.Rounded.Chat
    "gemini" -> Icons.Rounded.AutoAwesome
    "chatgpt" -> Icons.Rounded.SmartToy
    "claude" -> Icons.Rounded.Psychology
    "steam" -> Icons.Rounded.SportsEsports
    "spotify" -> Icons.Rounded.MusicNote
    "facebook" -> Icons.Rounded.Public
    "tiktok" -> Icons.Rounded.VideoLibrary
    "netflix" -> Icons.Rounded.Movie
    "twitch" -> Icons.Rounded.LiveTv
    "soundcloud" -> Icons.Rounded.GraphicEq
    "signal" -> Icons.Rounded.Lock
    "linkedin" -> Icons.Rounded.Work
    else -> Icons.Rounded.Public
}
