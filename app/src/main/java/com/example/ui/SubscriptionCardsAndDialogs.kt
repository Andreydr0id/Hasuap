package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.Subscription
import com.example.ui.theme.MonoTextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionCard(
    sub: Subscription,
    actualNodeCount: Int,
    isRefreshing: Boolean,
    onManage: () -> Unit,
    onToggleEnabled: () -> Unit,
    onRefresh: () -> Unit
) {
    val strings = LocalStrings.current
    val used = (sub.uploadBytes + sub.downloadBytes).coerceAtLeast(0L)
    val ratio = if (sub.totalBytes > 0L) (used.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val displayCount = if (actualNodeCount > 0) actualNodeCount else sub.nodeCount
    val intervalLabel = if (sub.autoUpdateHours > 0) {
        String.format(strings.subAutoUpdateEvery, sub.autoUpdateHours)
    } else {
        strings.subAutoUpdateOff
    }

    Card(
        onClick = onManage,
        shape = RoundedCornerShape(24.dp),
        border = if (!sub.enabled) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        } else null,
        colors = CardDefaults.cardColors(
            containerColor = if (sub.enabled) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_card_${sub.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .alpha(if (sub.enabled) 1f else 0.78f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (sub.enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RssFeed,
                        contentDescription = null,
                        tint = if (sub.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$displayCount ${strings.nodesCount} • ${
                            if (sub.lastUpdatedEpochSec > 0) formatEpochDate(sub.lastUpdatedEpochSec)
                            else strings.neverUpdated
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleEnabled,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sub_toggle_enabled_${sub.id}")
                    ) {
                        Icon(
                            imageVector = if (sub.enabled) Icons.Rounded.PauseCircleOutline else Icons.Rounded.PlayCircleOutline,
                            contentDescription = if (sub.enabled) strings.subPauseAction else strings.subResumeAction,
                            tint = if (sub.enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sub_refresh_${sub.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.refresh
                        )
                    }
                    IconButton(
                        onClick = onManage,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sub_more_${sub.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = strings.subMoreActions
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ProtocolPill(
                    text = if (sub.enabled) strings.subStatusActive else strings.subStatusPaused,
                    containerColor = if (sub.enabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (sub.enabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                ProtocolPill(
                    text = intervalLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                if (sub.webPageUrl.isNotBlank()) {
                    ProtocolPill(
                        text = strings.subOpenPortal,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            if (sub.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { ratio },
                    strokeCap = StrokeCap.Round,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionManageSheet(
    sub: Subscription,
    actualNodeCount: Int,
    isRefreshing: Boolean,
    isPingingGroup: Boolean,
    onDismiss: () -> Unit,
    onToggleEnabled: () -> Unit,
    onViewServers: () -> Unit,
    onRefresh: () -> Unit,
    onPingNodes: () -> Unit,
    onEdit: () -> Unit,
    onShowQr: () -> Unit,
    onCopyUrl: () -> Unit,
    onRequestDelete: () -> Unit,
    onNotify: (String) -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val displayCount = if (actualNodeCount > 0) actualNodeCount else sub.nodeCount
    val used = (sub.uploadBytes + sub.downloadBytes).coerceAtLeast(0L)
    val intervalLabel = if (sub.autoUpdateHours > 0) {
        String.format(strings.subAutoUpdateEvery, sub.autoUpdateHours)
    } else {
        strings.subAutoUpdateOff
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (sub.enabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RssFeed,
                        contentDescription = null,
                        tint = if (sub.enabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(if (sub.enabled) strings.subStatusActive else strings.subStatusPaused)
                            append(" • $displayCount ${strings.nodesCount}")
                            append(" • $intervalLabel")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (sub.totalBytes > 0L) {
                        Text(
                            text = "${strings.trafficUsed}: ${formatBytes(used)} / ${formatBytes(sub.totalBytes)}",
                            style = MonoTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            SheetActionRow(
                icon = if (sub.enabled) Icons.Rounded.PauseCircleOutline else Icons.Rounded.PlayCircleOutline,
                title = if (sub.enabled) strings.subPauseAction else strings.subResumeAction,
                subtitle = if (sub.enabled) strings.subStatusActive else strings.subStatusPaused,
                containerColor = if (sub.enabled) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (sub.enabled) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                onClick = onToggleEnabled,
                modifier = Modifier.testTag("sub_sheet_toggle_enabled")
            )

            SheetActionRow(
                icon = Icons.Rounded.Storage,
                title = strings.subViewServers,
                subtitle = "$displayCount ${strings.nodesCount}",
                onClick = {
                    onDismiss()
                    onViewServers()
                },
                modifier = Modifier.testTag("sub_sheet_view_servers")
            )

            SheetActionRow(
                icon = Icons.Rounded.Refresh,
                title = strings.refresh,
                subtitle = if (sub.lastUpdatedEpochSec > 0) formatEpochDate(sub.lastUpdatedEpochSec) else strings.neverUpdated,
                enabled = !isRefreshing,
                trailingContent = if (isRefreshing) {
                    { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                } else null,
                onClick = {
                    onDismiss()
                    onRefresh()
                },
                modifier = Modifier.testTag("sub_sheet_refresh")
            )

            SheetActionRow(
                icon = Icons.Rounded.Speed,
                title = strings.subPingNodes,
                subtitle = "$displayCount ${strings.nodesCount}",
                enabled = displayCount > 0 && !isPingingGroup,
                trailingContent = if (isPingingGroup) {
                    { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                } else null,
                onClick = {
                    onDismiss()
                    onPingNodes()
                },
                modifier = Modifier.testTag("sub_sheet_ping")
            )

            SheetActionRow(
                icon = Icons.Outlined.Edit,
                title = strings.edit,
                subtitle = sub.url,
                onClick = {
                    onDismiss()
                    onEdit()
                },
                modifier = Modifier.testTag("sub_sheet_edit")
            )

            SheetActionRow(
                icon = Icons.Outlined.QrCode2,
                title = strings.subQrCode,
                subtitle = sub.url,
                onClick = {
                    onDismiss()
                    onShowQr()
                },
                modifier = Modifier.testTag("sub_sheet_qr")
            )

            val hasPortal = sub.webPageUrl.isNotBlank()
            SheetActionRow(
                icon = Icons.Outlined.Language,
                title = strings.subOpenPortal,
                subtitle = if (hasPortal) sub.webPageUrl else strings.subPortalMissingHint,
                trailingContent = if (hasPortal) {
                    {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else null,
                onClick = {
                    if (hasPortal) {
                        onDismiss()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sub.webPageUrl)))
                        }.onFailure {
                            onNotify(it.localizedMessage ?: strings.msgValidationError)
                        }
                    } else {
                        onDismiss()
                        onEdit()
                    }
                },
                modifier = Modifier.testTag("sub_sheet_portal")
            )

            SheetActionRow(
                icon = Icons.Outlined.ContentCopy,
                title = strings.copyUri,
                subtitle = sub.url,
                onClick = {
                    onDismiss()
                    onCopyUrl()
                },
                modifier = Modifier.testTag("sub_sheet_copy")
            )

            SheetActionRow(
                icon = Icons.Outlined.Delete,
                title = strings.delete,
                subtitle = strings.subDeleteConfirmTitle,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.error,
                titleColor = MaterialTheme.colorScheme.error,
                onClick = {
                    onDismiss()
                    onRequestDelete()
                },
                modifier = Modifier.testTag("sub_sheet_delete")
            )
        }
    }
}

@Composable
internal fun SheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            headlineContent = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) titleColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = trailingContent
        )
    }
}

@Composable
internal fun AddSubscriptionDialog(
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
internal fun EditSubscriptionDialog(
    sub: Subscription,
    onConfirm: (name: String, url: String, intervalHours: Int, webPageUrl: String, refreshAfterSave: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember(sub.id) { mutableStateOf(sub.name) }
    var url by remember(sub.id) { mutableStateOf(sub.url) }
    var interval by remember(sub.id) { mutableStateOf(sub.autoUpdateHours.toString()) }
    var webPageUrl by remember(sub.id) { mutableStateOf(sub.webPageUrl) }
    var refreshAfterSave by remember(sub.id) { mutableStateOf(false) }

    val cleanUrl = url.trim()
    val urlValid = cleanUrl.startsWith("https://", ignoreCase = true) ||
        cleanUrl.startsWith("http://", ignoreCase = true)
    val urlChanged = cleanUrl != sub.url.trim()
    val effectiveRefresh = refreshAfterSave || urlChanged

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.subEditTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(160) },
                    label = { Text(strings.subNameLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_edit_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.take(2048) },
                    label = { Text(strings.subUrlLabel) },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_edit_url_input")
                )
                OutlinedTextField(
                    value = interval,
                    onValueChange = { interval = it.filter(Char::isDigit).take(3) },
                    label = { Text(strings.subIntervalLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_edit_interval_input")
                )
                OutlinedTextField(
                    value = webPageUrl,
                    onValueChange = { webPageUrl = it.take(1024) },
                    label = { Text(strings.subWebPageLabel) },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_edit_portal_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.subRefreshAfterSave,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    )
                    Switch(
                        checked = effectiveRefresh,
                        onCheckedChange = { refreshAfterSave = it },
                        enabled = !urlChanged,
                        modifier = Modifier.testTag("sub_edit_refresh_switch")
                    )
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
                enabled = urlValid && cleanUrl.length >= 8,
                onClick = {
                    onConfirm(
                        name,
                        cleanUrl,
                        interval.toIntOrNull()?.coerceIn(0, 720) ?: sub.autoUpdateHours,
                        webPageUrl.trim(),
                        effectiveRefresh
                    )
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("sub_edit_save_button")
            ) {
                Text(strings.save, maxLines = 1, softWrap = false)
            }
        }
    )
}

@Composable
internal fun DeleteSubscriptionConfirmDialog(
    sub: Subscription,
    actualNodeCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val count = if (actualNodeCount > 0) actualNodeCount else sub.nodeCount
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(strings.subDeleteConfirmTitle) },
        text = {
            Text(String.format(strings.subDeleteConfirmBody, sub.name, count))
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, maxLines = 1, softWrap = false)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("sub_delete_confirm_button")
            ) {
                Text(strings.confirm, maxLines = 1, softWrap = false)
            }
        }
    )
}
