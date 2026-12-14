package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.LocalAppPrefs
import com.example.i18n.LocalStrings
import com.example.ui.theme.LocalHorizontalMargin
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToInt

@Composable
internal fun InterfaceCustomizationSubScreen(
    localPrefs: LocalAppPrefs,
    onSideMarginChange: (Int) -> Unit,
    onUiScaleChange: (Int) -> Unit,
    onApplyBoth: (sideMarginDp: Int, uiScalePercent: Int) -> Unit,
    onResetDefaults: () -> Unit,
    showBackButton: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val sideMargin = LocalHorizontalMargin.current

    var draftMargin by remember { mutableIntStateOf(localPrefs.sanitizedSideMarginDp) }
    var draftScale by remember { mutableIntStateOf(localPrefs.sanitizedUiScalePercent) }

    LaunchedEffect(localPrefs.sanitizedSideMarginDp) {
        draftMargin = localPrefs.sanitizedSideMarginDp
    }
    LaunchedEffect(localPrefs.sanitizedUiScalePercent) {
        draftScale = localPrefs.sanitizedUiScalePercent
    }

    val isDefault = draftMargin == LocalAppPrefs.DEFAULT_SIDE_MARGIN_DP &&
        draftScale == LocalAppPrefs.DEFAULT_UI_SCALE_PERCENT

    val currentDensity = LocalDensity.current
    // Compute preview density relative to unscaled base density so live slider preview reflects exact target scale
    val appliedScaleFactor = localPrefs.sanitizedUiScalePercent / 100f
    val previewScaleFactor = draftScale / 100f
    val previewDensity = remember(currentDensity, appliedScaleFactor, previewScaleFactor) {
        val baseDensityValue = currentDensity.density / appliedScaleFactor.coerceAtLeast(0.5f)
        Density(
            density = baseDensityValue * previewScaleFactor,
            fontScale = currentDensity.fontScale
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        SettingsSubScreenTopBar(
            title = strings.interfaceTitle,
            showBackButton = showBackButton,
            onBack = onBack,
            backTestTag = "interface_back_button"
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp),
                contentPadding = PaddingValues(horizontal = sideMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live layout preview card
                item {
                    SubScreenBlockCard(title = strings.interfacePreviewTitle) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = draftMargin.dp, vertical = 14.dp)
                            ) {
                                CompositionLocalProvider(LocalDensity provides previewDensity) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Public,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = strings.interfacePreviewNodeTitle,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = String.format(
                                                        strings.interfacePreviewNodeSub,
                                                        draftMargin,
                                                        draftScale
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = LocalSemanticColors.current.pingFast.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "24 ms",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = LocalSemanticColors.current.pingFast,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Presets
                item {
                    SubScreenBlockCard(title = strings.interfacePresetsTitle) {
                        Spacer(Modifier.height(10.dp))
                        val presets = listOf(
                            Triple(strings.interfacePresetCompact, 8, 90),
                            Triple(strings.interfacePresetStandard, 16, 100),
                            Triple(strings.interfacePresetLarge, 20, 110)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (label, margin, scale) ->
                                val selected = draftMargin == margin && draftScale == scale
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        draftMargin = margin
                                        draftScale = scale
                                        onApplyBoth(margin, scale)
                                    },
                                    label = {
                                        Text(
                                            text = "$label ($margin dp / $scale%)",
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier.testTag("interface_preset_${margin}_${scale}")
                                )
                            }
                        }
                    }
                }

                // Side Margin Width Control
                item {
                    SubScreenBlockCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Outlined.SpaceBar,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.interfaceSideMarginTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = strings.interfaceSideMarginDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "$draftMargin dp",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Slider(
                            value = draftMargin.toFloat(),
                            onValueChange = { raw ->
                                val snapped = ((raw / 2f).roundToInt() * 2).coerceIn(
                                    LocalAppPrefs.MIN_SIDE_MARGIN_DP,
                                    LocalAppPrefs.MAX_SIDE_MARGIN_DP
                                )
                                if (snapped != draftMargin) {
                                    draftMargin = snapped
                                    onSideMarginChange(snapped)
                                }
                            },
                            valueRange = LocalAppPrefs.MIN_SIDE_MARGIN_DP.toFloat()..LocalAppPrefs.MAX_SIDE_MARGIN_DP.toFloat(),
                            steps = ((LocalAppPrefs.MAX_SIDE_MARGIN_DP - LocalAppPrefs.MIN_SIDE_MARGIN_DP) / 2) - 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("interface_margin_slider")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(4, 8, 12, 16, 20, 24, 32).forEach { dpVal ->
                                FilterChip(
                                    selected = draftMargin == dpVal,
                                    onClick = {
                                        draftMargin = dpVal
                                        onSideMarginChange(dpVal)
                                    },
                                    label = { Text("$dpVal dp", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("interface_margin_chip_$dpVal")
                                )
                            }
                        }
                    }
                }

                // UI Scale Control
                item {
                    SubScreenBlockCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Outlined.AspectRatio,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.interfaceScaleTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = strings.interfaceScaleDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = "$draftScale%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Slider(
                            value = draftScale.toFloat(),
                            onValueChange = { raw ->
                                val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(
                                    LocalAppPrefs.MIN_UI_SCALE_PERCENT,
                                    LocalAppPrefs.MAX_UI_SCALE_PERCENT
                                )
                                draftScale = snapped
                            },
                            onValueChangeFinished = {
                                onUiScaleChange(draftScale)
                            },
                            valueRange = LocalAppPrefs.MIN_UI_SCALE_PERCENT.toFloat()..LocalAppPrefs.MAX_UI_SCALE_PERCENT.toFloat(),
                            steps = ((LocalAppPrefs.MAX_UI_SCALE_PERCENT - LocalAppPrefs.MIN_UI_SCALE_PERCENT) / 5) - 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("interface_scale_slider")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(85, 90, 95, 100, 105, 110, 115, 120).forEach { pct ->
                                FilterChip(
                                    selected = draftScale == pct,
                                    onClick = {
                                        draftScale = pct
                                        onUiScaleChange(pct)
                                    },
                                    label = { Text("$pct%", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("interface_scale_chip_$pct")
                                )
                            }
                        }
                    }
                }

                // Reset Button
                item {
                    OutlinedButton(
                        onClick = {
                            draftMargin = LocalAppPrefs.DEFAULT_SIDE_MARGIN_DP
                            draftScale = LocalAppPrefs.DEFAULT_UI_SCALE_PERCENT
                            onResetDefaults()
                        },
                        enabled = !isDefault,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("interface_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.interfaceResetDefault)
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}
