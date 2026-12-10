package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ProbeRule
import com.example.core.ServiceReachabilityChecker
import com.example.data.CoreEnginePreference
import com.example.i18n.LocalStrings
import com.example.model.CustomQuickActionType
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.CustomTileIcon
import com.example.model.IncyPreset
import com.example.model.RoutingRule
import com.example.model.RuleAction
import com.example.model.SelectionMode
import com.example.model.TileOrderManager
import com.example.model.VpnProfile

@Composable
internal fun CustomQuickTileDialog(
    initialTile: CustomQuickTile?,
    profiles: List<VpnProfile>,
    routingRules: List<RoutingRule>,
    onDismiss: () -> Unit,
    onSaveTile: (tile: CustomQuickTile, pinToActive: Boolean) -> Unit,
    onSaveNewRuleTile: (
        existingTileId: String?,
        title: String,
        domainPattern: String,
        actionKey: String,
        iconKey: String,
        accentTertiary: Boolean
    ) -> Unit,
    onDeleteTile: ((String) -> Unit)?
) {
    val strings = LocalStrings.current
    val presets = remember {
        listOf(
            IncyPreset.BALANCED,
            IncyPreset.ANTI_DPI,
            IncyPreset.WARP_CHAIN,
            IncyPreset.REGIONAL,
            IncyPreset.GLOBAL
        )
    }

    var actionType by remember(initialTile) {
        mutableStateOf(
            initialTile?.actionType ?: if (profiles.isNotEmpty()) {
                CustomQuickActionType.SWITCH_PROFILE
            } else {
                CustomQuickActionType.APPLY_PRESET
            }
        )
    }
    var titleInput by remember(initialTile) { mutableStateOf(initialTile?.title.orEmpty()) }
    var iconKey by remember(initialTile) {
        mutableStateOf(initialTile?.iconKey ?: CustomTileIcon.BOLT.key)
    }
    var accentTertiary by remember(initialTile) {
        mutableStateOf(initialTile?.accentTertiary ?: false)
    }

    var selectedProfileId by remember(initialTile, profiles) {
        mutableStateOf(
            initialTile?.takeIf { it.actionType == CustomQuickActionType.SWITCH_PROFILE }?.targetValue
                ?: profiles.firstOrNull()?.id.orEmpty()
        )
    }
    var selectedPresetKey by remember(initialTile) {
        mutableStateOf(
            initialTile?.takeIf { it.actionType == CustomQuickActionType.APPLY_PRESET }?.targetValue
                ?: IncyPreset.ANTI_DPI.key
        )
    }
    var selectedRuleId by remember(initialTile, routingRules) {
        mutableStateOf(
            initialTile?.takeIf { it.actionType == CustomQuickActionType.TOGGLE_RULE }?.targetValue
                ?: routingRules.firstOrNull()?.id
                ?: NEW_RULE_SENTINEL
        )
    }
    var newRuleDomain by remember(initialTile) { mutableStateOf("") }
    var newRuleAction by remember(initialTile) { mutableStateOf(RuleAction.PROXY.key) }

    var selectedSelectionMode by remember(initialTile) {
        mutableStateOf(
            initialTile?.takeIf { it.actionType == CustomQuickActionType.SET_SELECTION_MODE }?.targetValue
                ?: SelectionMode.URLTEST.key
        )
    }
    var selectedCoreEngine by remember(initialTile) {
        mutableStateOf(
            initialTile?.takeIf { it.actionType == CustomQuickActionType.SET_CORE_ENGINE }?.targetValue
                ?: CoreEnginePreference.AUTO.key
        )
    }

    val isCreatingNewRule = actionType == CustomQuickActionType.TOGGLE_RULE &&
        (selectedRuleId == NEW_RULE_SENTINEL || routingRules.isEmpty())

    val suggestedTitle = when (actionType) {
        CustomQuickActionType.SWITCH_PROFILE ->
            profiles.firstOrNull { it.id == selectedProfileId }?.name.orEmpty()
        CustomQuickActionType.APPLY_PRESET ->
            labelForPreset(IncyPreset.fromKey(selectedPresetKey), strings)
        CustomQuickActionType.TOGGLE_RULE ->
            if (isCreatingNewRule) {
                newRuleDomain.trim().removePrefix("https://").removePrefix("http://").substringBefore('/')
            } else {
                routingRules.firstOrNull { it.id == selectedRuleId }?.let {
                    it.label.ifBlank { it.pattern }
                }.orEmpty()
            }
        CustomQuickActionType.SET_SELECTION_MODE -> when (selectedSelectionMode) {
            SelectionMode.URLTEST.key -> strings.modeUrlTest
            SelectionMode.FALLBACK.key -> strings.modeFallback
            else -> strings.modeManual
        }
        CustomQuickActionType.SET_CORE_ENGINE -> when (CoreEnginePreference.fromKey(selectedCoreEngine)) {
            CoreEnginePreference.AUTO -> strings.coreEngineAuto
            CoreEnginePreference.XRAY -> strings.coreEngineXray
            CoreEnginePreference.SING_BOX -> strings.coreEngineSingBox
        }
    }

    val canSave = when (actionType) {
        CustomQuickActionType.SWITCH_PROFILE -> selectedProfileId.isNotBlank() && profiles.any { it.id == selectedProfileId }
        CustomQuickActionType.APPLY_PRESET -> selectedPresetKey.isNotBlank()
        CustomQuickActionType.TOGGLE_RULE -> if (isCreatingNewRule) newRuleDomain.trim().isNotEmpty() else selectedRuleId.isNotBlank()
        CustomQuickActionType.SET_SELECTION_MODE -> selectedSelectionMode.isNotBlank()
        CustomQuickActionType.SET_CORE_ENGINE -> selectedCoreEngine.isNotBlank()
    } && (titleInput.isNotBlank() || suggestedTitle.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialTile == null) strings.tilesCustomNewQuickTitle else strings.tilesCustomEditQuickTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Action type selector
                Text(
                    text = strings.tilesCustomActionTypeLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val actions = listOf(
                        CustomQuickActionType.SWITCH_PROFILE to strings.tilesActionSwitchProfile,
                        CustomQuickActionType.APPLY_PRESET to strings.tilesActionApplyPreset,
                        CustomQuickActionType.TOGGLE_RULE to strings.tilesActionToggleRule,
                        CustomQuickActionType.SET_SELECTION_MODE to strings.tilesActionSelectionMode,
                        CustomQuickActionType.SET_CORE_ENGINE to strings.tilesActionCoreEngine
                    )
                    actions.forEach { (type, label) ->
                        FilterChip(
                            selected = actionType == type,
                            onClick = {
                                actionType = type
                                iconKey = when (type) {
                                    CustomQuickActionType.SWITCH_PROFILE -> CustomTileIcon.PUBLIC.key
                                    CustomQuickActionType.APPLY_PRESET -> CustomTileIcon.TUNE.key
                                    CustomQuickActionType.TOGGLE_RULE -> CustomTileIcon.ROUTE.key
                                    CustomQuickActionType.SET_SELECTION_MODE -> CustomTileIcon.SPEED.key
                                    CustomQuickActionType.SET_CORE_ENGINE -> CustomTileIcon.BOLT.key
                                }
                            },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("custom_quick_action_${type.key}")
                        )
                    }
                }

                // Target selector based on Action Type
                Text(
                    text = strings.tilesCustomTargetLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )

                when (actionType) {
                    CustomQuickActionType.SWITCH_PROFILE -> {
                        if (profiles.isEmpty()) {
                            Text(
                                text = strings.tilesCustomNoProfiles,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                profiles.take(25).forEach { profile ->
                                    val subtitle = buildString {
                                        append(profile.protocol.uppercase())
                                        if (profile.lastPingMs > 0) append(" • ${profile.lastPingMs} ms")
                                    }
                                    TargetOptionRow(
                                        title = profile.name,
                                        subtitle = subtitle,
                                        selected = selectedProfileId == profile.id,
                                        onClick = { selectedProfileId = profile.id }
                                    )
                                }
                            }
                        }
                    }

                    CustomQuickActionType.APPLY_PRESET -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            presets.forEach { preset ->
                                TargetOptionRow(
                                    title = labelForPreset(preset, strings),
                                    subtitle = null,
                                    selected = selectedPresetKey == preset.key,
                                    onClick = { selectedPresetKey = preset.key }
                                )
                            }
                        }
                    }

                    CustomQuickActionType.TOGGLE_RULE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            routingRules.forEach { rule ->
                                TargetOptionRow(
                                    title = rule.label.ifBlank { rule.pattern },
                                    subtitle = "${rule.pattern} • ${rule.action}",
                                    selected = selectedRuleId == rule.id,
                                    onClick = { selectedRuleId = rule.id }
                                )
                            }
                            TargetOptionRow(
                                title = strings.tilesCustomNewDomainRuleOption,
                                subtitle = null,
                                selected = isCreatingNewRule,
                                onClick = { selectedRuleId = NEW_RULE_SENTINEL }
                            )
                            if (isCreatingNewRule) {
                                OutlinedTextField(
                                    value = newRuleDomain,
                                    onValueChange = { newRuleDomain = it },
                                    label = { Text(strings.tilesCustomRuleDomainLabel) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_quick_rule_domain_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        RuleAction.PROXY.key to strings.actionProxy,
                                        RuleAction.DIRECT.key to strings.actionDirect,
                                        RuleAction.BLOCK.key to strings.actionBlock
                                    ).forEach { (actKey, actLabel) ->
                                        FilterChip(
                                            selected = newRuleAction == actKey,
                                            onClick = { newRuleAction = actKey },
                                            label = { Text(actLabel, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    CustomQuickActionType.SET_SELECTION_MODE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                SelectionMode.URLTEST.key to strings.modeUrlTest,
                                SelectionMode.FALLBACK.key to strings.modeFallback,
                                SelectionMode.MANUAL.key to strings.modeManual
                            ).forEach { (key, label) ->
                                TargetOptionRow(
                                    title = label,
                                    subtitle = null,
                                    selected = selectedSelectionMode == key,
                                    onClick = { selectedSelectionMode = key }
                                )
                            }
                        }
                    }

                    CustomQuickActionType.SET_CORE_ENGINE -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                CoreEnginePreference.AUTO.key to strings.coreEngineAuto,
                                CoreEnginePreference.XRAY.key to strings.coreEngineXray,
                                CoreEnginePreference.SING_BOX.key to strings.coreEngineSingBox
                            ).forEach { (key, label) ->
                                TargetOptionRow(
                                    title = label,
                                    subtitle = null,
                                    selected = selectedCoreEngine == key,
                                    onClick = { selectedCoreEngine = key }
                                )
                            }
                        }
                    }
                }

                // Tile label
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it.take(40) },
                    label = { Text(strings.tilesCustomNameLabel) },
                    placeholder = {
                        Text(
                            text = suggestedTitle.ifBlank { strings.tilesCustomNameHintQuick },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_quick_title_input")
                )

                // Icon selector
                Text(
                    text = strings.tilesCustomIconLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                CustomIconPickerRow(
                    selectedKey = iconKey,
                    onSelect = { iconKey = it }
                )

                // Accent toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { accentTertiary = !accentTertiary }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.tilesCustomAccentLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = accentTertiary,
                        onCheckedChange = { accentTertiary = it }
                    )
                }

                if (initialTile != null && onDeleteTile != null) {
                    OutlinedButton(
                        onClick = {
                            onDeleteTile(initialTile.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_tile_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.tilesDeleteCustom,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalTitle = titleInput.trim().ifBlank { suggestedTitle }.take(40)
                    if (isCreatingNewRule) {
                        onSaveNewRuleTile(
                            initialTile?.id,
                            finalTitle,
                            newRuleDomain,
                            newRuleAction,
                            iconKey,
                            accentTertiary
                        )
                    } else {
                        val targetVal = when (actionType) {
                            CustomQuickActionType.SWITCH_PROFILE -> selectedProfileId
                            CustomQuickActionType.APPLY_PRESET -> selectedPresetKey
                            CustomQuickActionType.TOGGLE_RULE -> selectedRuleId
                            CustomQuickActionType.SET_SELECTION_MODE -> selectedSelectionMode
                            CustomQuickActionType.SET_CORE_ENGINE -> selectedCoreEngine
                        }
                        onSaveTile(
                            CustomQuickTile(
                                id = initialTile?.id ?: TileOrderManager.newCustomQuickId(),
                                title = finalTitle,
                                actionType = actionType,
                                targetValue = targetVal,
                                iconKey = iconKey,
                                accentTertiary = accentTertiary
                            ),
                            initialTile == null
                        )
                    }
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.testTag("custom_quick_save_button")
            ) {
                Text(strings.save)
            }
        }
    )
}

@Composable
internal fun CustomServiceTileDialog(
    initialTile: CustomServiceTile?,
    onDismiss: () -> Unit,
    onSaveTile: (tile: CustomServiceTile, pinToActive: Boolean) -> Unit,
    onDeleteTile: ((String) -> Unit)?
) {
    val strings = LocalStrings.current
    var urlInput by remember(initialTile) { mutableStateOf(initialTile?.url.orEmpty()) }
    var nameInput by remember(initialTile) { mutableStateOf(initialTile?.name.orEmpty()) }
    var iconKey by remember(initialTile) {
        mutableStateOf(initialTile?.iconKey ?: CustomTileIcon.PUBLIC.key)
    }
    var selectedRule by remember(initialTile) { mutableStateOf(initialTile?.rule) }
    var showError by remember(initialTile) { mutableStateOf(false) }

    val parsedPreview = remember(urlInput) {
        if (urlInput.isBlank()) null else ServiceReachabilityChecker.buildCustomTarget(urlInput)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialTile == null) strings.tilesCustomNewServiceTitle else strings.tilesCustomEditServiceTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        showError = false
                    },
                    label = { Text(strings.tilesCustomUrlLabel) },
                    placeholder = { Text(strings.tilesCustomUrlHint) },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(strings.servicePickerCustomInvalid) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_service_url_input")
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(36) },
                    label = { Text(strings.tilesCustomNameLabel) },
                    placeholder = {
                        Text(
                            text = parsedPreview?.name ?: strings.tilesCustomNameHintService,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_service_name_input")
                )

                Text(
                    text = strings.tilesCustomProbeRuleLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        null to strings.tilesProbeAuto,
                        ProbeRule.STANDARD to strings.tilesProbeStandard,
                        ProbeRule.STRICT_GEO to strings.tilesProbeStrictGeo
                    ).forEach { (ruleOpt, label) ->
                        FilterChip(
                            selected = selectedRule == ruleOpt,
                            onClick = { selectedRule = ruleOpt },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Text(
                    text = strings.tilesCustomIconLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                CustomIconPickerRow(
                    selectedKey = iconKey,
                    onSelect = { iconKey = it }
                )

                if (initialTile != null && onDeleteTile != null) {
                    OutlinedButton(
                        onClick = {
                            onDeleteTile(initialTile.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_tile_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.tilesDeleteCustom,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val validated = ServiceReachabilityChecker.buildCustomTarget(urlInput)
                    if (validated == null) {
                        showError = true
                    } else {
                        val finalName = nameInput.trim().ifBlank { validated.name }.take(36)
                        onSaveTile(
                            CustomServiceTile(
                                id = initialTile?.id ?: TileOrderManager.newCustomServiceId(),
                                name = finalName,
                                url = validated.url,
                                iconKey = iconKey,
                                rule = selectedRule
                            ),
                            initialTile == null
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("custom_service_save_button")
            ) {
                Text(strings.save)
            }
        }
    )
}

@Composable
private fun TargetOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CustomIconPickerRow(
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CustomTileIcon.entries.forEach { entry ->
            val selected = selectedKey == entry.key
            Surface(
                onClick = { onSelect(entry.key) },
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (selected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = iconForCustomKey(entry.key),
                        contentDescription = entry.key,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private const val NEW_RULE_SENTINEL = "__new_rule__"
