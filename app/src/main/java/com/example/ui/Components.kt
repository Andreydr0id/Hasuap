package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.LatencyProber
import com.example.i18n.AppStrings
import com.example.i18n.LocalStrings
import com.example.model.CoreEngineStatus
import com.example.model.VpnProfile
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0L).toDouble()
    return when {
        b < 1024 -> "${b.toLong()} B"
        b < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
        b < 1024.0 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
    }
}

fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

fun formatDuration(elapsedMs: Long): String {
    val sec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

fun formatEpochDate(epochSec: Long): String {
    if (epochSec <= 0L) return "—"
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochSec * 1000L))
}

fun formatSpeedLabel(speedKbps: Int, strings: AppStrings): String? {
    if (speedKbps <= 0) return null
    return if (speedKbps >= 1000) {
        val mbps = speedKbps / 1000.0
        val pattern = if (mbps >= 100.0) "%.0f" else "%.1f"
        "${String.format(Locale.US, pattern, mbps)} ${strings.speedUnitMbps}"
    } else {
        "$speedKbps ${strings.speedUnitKbps}"
    }
}

@Composable
fun PingBadge(
    pingMs: Int,
    isTesting: Boolean = false,
    speedKbps: Int = LatencyProber.SPEED_UNTESTED,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val semantic = LocalSemanticColors.current
    val (bg, fg, label) = when {
        isTesting -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            ""
        )
        pingMs in 1..120 -> Triple(
            semantic.pingFast.copy(alpha = 0.14f),
            semantic.pingFast,
            "${pingMs} ms"
        )
        pingMs in 121..300 -> Triple(
            semantic.pingMedium.copy(alpha = 0.14f),
            semantic.pingMedium,
            "${pingMs} ms"
        )
        pingMs > 300 -> Triple(
            semantic.pingSlow.copy(alpha = 0.14f),
            semantic.pingSlow,
            "${pingMs} ms"
        )
        pingMs == -2 -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onErrorContainer,
            strings.pingTimeout
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            strings.pingUntested
        )
    }
    val speedLabel = if (!isTesting && pingMs > 0) formatSpeedLabel(speedKbps, strings) else null

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.End
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.6.dp,
                        color = fg
                    )
                } else if (pingMs > 0) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(fg)
                    )
                }
                if (label.isNotEmpty()) {
                    Text(
                        text = label,
                        style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (speedLabel != null) {
                Text(
                    text = speedLabel,
                    style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    color = fg.copy(alpha = 0.9f),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = !isTesting,
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(10.dp),
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(10.dp),
            content = content
        )
    }
}

@Composable
fun ProtocolPill(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
fun CoreEngineInfoDialog(
    status: CoreEngineStatus,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (status == CoreEngineStatus.NATIVE_LIBBOX)
                    Icons.Rounded.CheckCircle else Icons.Outlined.Memory,
                contentDescription = strings.coreDialogTitle,
                tint = if (status == CoreEngineStatus.NATIVE_LIBBOX)
                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
            )
        },
        title = { Text(strings.coreDialogTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (status == CoreEngineStatus.NATIVE_LIBBOX)
                        strings.coreDialogNativeBody else strings.coreDialogControlBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = if (status != CoreEngineStatus.NATIVE_LIBBOX) {
            {
                TextButton(onClick = {
                    clipboard.setText(
                        AnnotatedString("gomobile bind -target=android -o libbox.aar ./experimental/libbox")
                    )
                }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.copy)
                }
            }
        } else null,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun JsonPreviewDialog(
    title: String,
    json: String,
    onCopied: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
        title = { Text(title, maxLines = 1) },
        text = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                Box(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = json,
                        style = MonoTextStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(json))
                onCopied()
            }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.copy)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun ServerPriorityIndicators(
    profile: VpnProfile,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    if (!profile.favorite && !profile.lowPriority) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (profile.favorite) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = strings.filterFavorites,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(15.dp)
            )
        }
        if (profile.lowPriority) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = strings.serverPriorityLower,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = strings.serverPriorityLowBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun ServerPriorityMenuItems(
    profile: VpnProfile,
    onToggleFavorite: () -> Unit,
    onToggleLowPriority: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    DropdownMenuItem(
        leadingIcon = {
            Icon(
                imageVector = if (profile.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                contentDescription = null,
                tint = if (profile.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        text = {
            Text(if (profile.favorite) strings.serverPriorityRemoveFav else strings.serverPriorityAddFav)
        },
        onClick = {
            onDismiss()
            onToggleFavorite()
        },
        modifier = Modifier.testTag("server_menu_favorite_${profile.id}")
    )
    DropdownMenuItem(
        leadingIcon = {
            Icon(
                imageVector = if (profile.lowPriority) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = if (profile.lowPriority) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        text = {
            Text(if (profile.lowPriority) strings.serverPriorityRestore else strings.serverPriorityLower)
        },
        onClick = {
            onDismiss()
            onToggleLowPriority()
        },
        modifier = Modifier.testTag("server_menu_low_priority_${profile.id}")
    )
}

@Composable
fun ServerPriorityDropdownMenu(
    expanded: Boolean,
    profile: VpnProfile,
    onDismissRequest: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleLowPriority: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        ServerPriorityMenuItems(
            profile = profile,
            onToggleFavorite = onToggleFavorite,
            onToggleLowPriority = onToggleLowPriority,
            onDismiss = onDismissRequest
        )
    }
}
