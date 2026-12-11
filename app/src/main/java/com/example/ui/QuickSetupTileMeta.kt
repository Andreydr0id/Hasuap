package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.CoreEnginePreference
import com.example.data.TunnelMode
import com.example.i18n.AppStrings
import com.example.model.ConnectionState
import com.example.model.CustomQuickActionType
import com.example.model.CustomQuickTile
import com.example.model.CustomTileIcon
import com.example.model.IncyPreset
import com.example.model.QuickSetupTileId
import com.example.model.RoutingRule
import com.example.model.SelectionMode
import com.example.model.TunnelSettings
import com.example.model.VpnProfile
import com.example.model.WarpMode

internal data class QuickTilePresentation(
    val id: String,
    val testTag: String,
    val icon: ImageVector,
    val label: String,
    val isActive: Boolean,
    val stateLabel: String,
    val accentTertiary: Boolean = false,
    val isCustom: Boolean = false
)

internal fun iconForCustomKey(key: String?): ImageVector = when (CustomTileIcon.fromKey(key)) {
    CustomTileIcon.BOLT -> Icons.Rounded.Bolt
    CustomTileIcon.PUBLIC -> Icons.Rounded.Public
    CustomTileIcon.TUNE -> Icons.Rounded.Tune
    CustomTileIcon.ROUTE -> Icons.Rounded.Route
    CustomTileIcon.DNS -> Icons.Rounded.Dns
    CustomTileIcon.SPEED -> Icons.Rounded.Speed
    CustomTileIcon.SHIELD -> Icons.Rounded.Shield
    CustomTileIcon.STAR -> Icons.Rounded.Star
    CustomTileIcon.VIDEO -> Icons.Rounded.PlayCircle
    CustomTileIcon.CHAT -> Icons.AutoMirrored.Rounded.Chat
    CustomTileIcon.AI -> Icons.Rounded.AutoAwesome
    CustomTileIcon.GAME -> Icons.Rounded.SportsEsports
    CustomTileIcon.MUSIC -> Icons.Rounded.MusicNote
    CustomTileIcon.LOCK -> Icons.Rounded.Lock
    CustomTileIcon.WORK -> Icons.Rounded.Work
}

internal fun resolveQuickTilePresentation(
    tileId: QuickSetupTileId,
    settings: TunnelSettings,
    tunnelMode: TunnelMode,
    discreetNotification: Boolean,
    strings: AppStrings,
    connectionState: ConnectionState = ConnectionState.DISCONNECTED
): QuickTilePresentation = when (tileId) {
    QuickSetupTileId.TLS_FRAGMENT -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Shield,
        label = strings.toggleTlsFrag,
        isActive = settings.tlsConfig.fragmentEnabled,
        stateLabel = if (settings.tlsConfig.fragmentEnabled) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.WARP_DETOUR -> {
        val isChained = settings.warpConfig.enabled && settings.warpConfig.modeEnum != WarpMode.DIRECT
        QuickTilePresentation(
            id = tileId.id,
            testTag = tileId.testTag,
            icon = Icons.Rounded.Public,
            label = strings.toggleWarp,
            isActive = settings.warpConfig.enabled,
            stateLabel = when {
                !settings.warpConfig.enabled -> strings.tilesStateOff
                isChained -> "+WARP"
                else -> strings.tilesStateOn
            },
            accentTertiary = tileId.accentTertiary
        )
    }
    QuickSetupTileId.AD_BLOCK -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Block,
        label = strings.toggleAdBlock,
        isActive = settings.routingFlags.blockAds,
        stateLabel = if (settings.routingFlags.blockAds) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.BYPASS_LAN -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Lan,
        label = strings.toggleBypassLan,
        isActive = settings.routingFlags.bypassLan,
        stateLabel = if (settings.routingFlags.bypassLan) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.BYPASS_REGION -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Route,
        label = strings.toggleBypassRegion,
        isActive = settings.routingFlags.bypassRegion,
        stateLabel = if (settings.routingFlags.bypassRegion) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.BLOCK_QUIC -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.FlashOff,
        label = strings.toggleBlockQuic,
        isActive = settings.routingFlags.blockQuic,
        stateLabel = if (settings.routingFlags.blockQuic) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.GLOBAL_PROXY -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.VpnLock,
        label = strings.toggleGlobalProxy,
        isActive = settings.routingFlags.globalProxy,
        stateLabel = if (settings.routingFlags.globalProxy) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.FAKE_IP -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Dns,
        label = strings.toggleFakeIp,
        isActive = settings.fakeIp,
        stateLabel = if (settings.fakeIp) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.MUX -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Layers,
        label = strings.toggleMux,
        isActive = settings.tlsConfig.muxEnabled,
        stateLabel = if (settings.tlsConfig.muxEnabled) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.MIXED_CASE_SNI -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.TextFields,
        label = strings.toggleMixedCaseSni,
        isActive = settings.tlsConfig.mixedCaseSni,
        stateLabel = if (settings.tlsConfig.mixedCaseSni) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.RECORD_FRAGMENT -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Security,
        label = strings.toggleRecordFrag,
        isActive = settings.tlsConfig.recordFragmentEnabled,
        stateLabel = if (settings.tlsConfig.recordFragmentEnabled) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.TLS_PADDING -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.Waves,
        label = strings.toggleTlsPadding,
        isActive = settings.tlsConfig.paddingEnabled,
        stateLabel = if (settings.tlsConfig.paddingEnabled) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.ECH -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.EnhancedEncryption,
        label = strings.toggleEch,
        isActive = settings.tlsConfig.echEnabled,
        stateLabel = if (settings.tlsConfig.echEnabled) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.TUNNEL_MODE -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.SwapHoriz,
        label = strings.toggleTunnelMode,
        isActive = tunnelMode == TunnelMode.TUN,
        stateLabel = if (tunnelMode == TunnelMode.TUN) strings.tunnelModeTun else strings.tunnelModeProxy,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.DISCREET_NOTIF -> QuickTilePresentation(
        id = tileId.id,
        testTag = tileId.testTag,
        icon = Icons.Rounded.NotificationsOff,
        label = strings.toggleDiscreetNotif,
        isActive = discreetNotification,
        stateLabel = if (discreetNotification) strings.tilesStateOn else strings.tilesStateOff,
        accentTertiary = tileId.accentTertiary
    )
    QuickSetupTileId.VPN_TOGGLE -> {
        val isOn = connectionState == ConnectionState.CONNECTED ||
            connectionState == ConnectionState.CONNECTING ||
            connectionState == ConnectionState.TESTING
        val labelState = when (connectionState) {
            ConnectionState.CONNECTED -> strings.statusConnected
            ConnectionState.CONNECTING -> strings.statusConnecting
            ConnectionState.TESTING -> strings.statusTesting
            ConnectionState.ERROR -> strings.statusError
            ConnectionState.DISCONNECTED -> strings.tilesStateOff
        }
        QuickTilePresentation(
            id = tileId.id,
            testTag = tileId.testTag,
            icon = Icons.Rounded.PowerSettingsNew,
            label = strings.toggleVpnConnection,
            isActive = isOn,
            stateLabel = labelState,
            accentTertiary = tileId.accentTertiary
        )
    }
}

internal fun resolveCustomQuickTilePresentation(
    tile: CustomQuickTile,
    settings: TunnelSettings,
    coreEngine: CoreEnginePreference,
    activeProfile: VpnProfile?,
    profiles: List<VpnProfile>,
    routingRules: List<RoutingRule>,
    strings: AppStrings
): QuickTilePresentation {
    val isPureWarp = settings.warpConfig.enabled && settings.warpConfig.modeEnum == WarpMode.DIRECT
    val icon = iconForCustomKey(tile.iconKey)
    val (isActive, stateLabel) = when (tile.actionType) {
        CustomQuickActionType.SWITCH_PROFILE -> {
            val target = profiles.firstOrNull { it.id == tile.targetValue }
            when {
                target == null -> false to strings.tilesCustomRuleMissing
                !isPureWarp && activeProfile?.id == target.id -> true to strings.tilesCustomActive
                target.lastPingMs > 0 -> false to "${target.lastPingMs} ms"
                else -> false to strings.tilesCustomSwitch
            }
        }
        CustomQuickActionType.APPLY_PRESET -> {
            val active = settings.presetEnum.key == tile.targetValue
            val label = if (active) strings.tilesCustomActive else strings.tilesCustomSwitch
            active to label
        }
        CustomQuickActionType.TOGGLE_RULE -> {
            val rule = routingRules.firstOrNull { it.id == tile.targetValue }
            when {
                rule == null -> false to strings.tilesCustomRuleMissing
                rule.enabled -> true to strings.tilesStateOn
                else -> false to strings.tilesStateOff
            }
        }
        CustomQuickActionType.SET_SELECTION_MODE -> {
            val active = !isPureWarp && settings.selectionMode == tile.targetValue
            val label = if (active) strings.tilesCustomActive else strings.tilesCustomSwitch
            active to label
        }
        CustomQuickActionType.SET_CORE_ENGINE -> {
            val active = coreEngine.key == tile.targetValue
            val label = if (active) strings.tilesCustomActive else strings.tilesCustomSwitch
            active to label
        }
    }
    return QuickTilePresentation(
        id = tile.id,
        testTag = "quick_toggle_${tile.id}",
        icon = icon,
        label = tile.title,
        isActive = isActive,
        stateLabel = stateLabel,
        accentTertiary = tile.accentTertiary,
        isCustom = true
    )
}

internal fun resolveQuickTilePresentationById(
    tileId: String,
    customQuickTiles: List<CustomQuickTile>,
    settings: TunnelSettings,
    tunnelMode: TunnelMode,
    discreetNotification: Boolean,
    coreEngine: CoreEnginePreference,
    activeProfile: VpnProfile?,
    profiles: List<VpnProfile>,
    routingRules: List<RoutingRule>,
    strings: AppStrings,
    connectionState: ConnectionState = ConnectionState.DISCONNECTED
): QuickTilePresentation? {
    val builtIn = QuickSetupTileId.fromId(tileId)
    if (builtIn != null) {
        return resolveQuickTilePresentation(
            tileId = builtIn,
            settings = settings,
            tunnelMode = tunnelMode,
            discreetNotification = discreetNotification,
            strings = strings,
            connectionState = connectionState
        )
    }
    val custom = customQuickTiles.firstOrNull { it.id == tileId } ?: return null
    return resolveCustomQuickTilePresentation(
        tile = custom,
        settings = settings,
        coreEngine = coreEngine,
        activeProfile = activeProfile,
        profiles = profiles,
        routingRules = routingRules,
        strings = strings
    )
}

internal fun labelForPreset(preset: IncyPreset, strings: AppStrings): String = when (preset) {
    IncyPreset.BALANCED -> strings.presetBalanced
    IncyPreset.ANTI_DPI -> strings.presetAntiDpi
    IncyPreset.WARP_CHAIN -> strings.presetWarpChain
    IncyPreset.REGIONAL -> strings.presetRegional
    IncyPreset.GLOBAL -> strings.presetGlobal
    IncyPreset.CUSTOM -> strings.presetCustom
}
