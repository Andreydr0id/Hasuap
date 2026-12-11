package com.example.model

import com.example.core.ProbeRule
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceTarget
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class QuickSetupTileId(
    val id: String,
    val testTag: String,
    val accentTertiary: Boolean = false
) {
    TLS_FRAGMENT("tls_fragment", "quick_toggle_tls"),
    WARP_DETOUR("warp", "quick_toggle_warp", accentTertiary = true),
    AD_BLOCK("adblock", "quick_toggle_adblock"),
    BYPASS_LAN("bypass_lan", "quick_toggle_lan"),
    BYPASS_REGION("bypass_region", "quick_toggle_bypass_region"),
    BLOCK_QUIC("block_quic", "quick_toggle_block_quic"),
    GLOBAL_PROXY("global_proxy", "quick_toggle_global_proxy", accentTertiary = true),
    FAKE_IP("fake_ip", "quick_toggle_fake_ip"),
    MUX("mux", "quick_toggle_mux"),
    MIXED_CASE_SNI("mixed_case_sni", "quick_toggle_mixed_sni"),
    RECORD_FRAGMENT("record_fragment", "quick_toggle_record_frag"),
    TLS_PADDING("tls_padding", "quick_toggle_tls_padding"),
    ECH("ech", "quick_toggle_ech"),
    TUNNEL_MODE("tunnel_mode", "quick_toggle_tunnel_mode", accentTertiary = true),
    DISCREET_NOTIF("discreet_notif", "quick_toggle_discreet_notif"),
    VPN_TOGGLE("vpn_toggle", "quick_toggle_vpn", accentTertiary = true);

    companion object {
        fun fromId(raw: String): QuickSetupTileId? =
            entries.firstOrNull { it.id == raw }
    }
}

enum class CustomQuickActionType(val key: String) {
    SWITCH_PROFILE("switch_profile"),
    APPLY_PRESET("apply_preset"),
    TOGGLE_RULE("toggle_rule"),
    SET_SELECTION_MODE("selection_mode"),
    SET_CORE_ENGINE("core_engine");

    companion object {
        fun fromKey(raw: String?): CustomQuickActionType? =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) }
    }
}

enum class CustomTileIcon(val key: String) {
    BOLT("bolt"),
    PUBLIC("public"),
    TUNE("tune"),
    ROUTE("route"),
    DNS("dns"),
    SPEED("speed"),
    SHIELD("shield"),
    STAR("star"),
    VIDEO("video"),
    CHAT("chat"),
    AI("ai"),
    GAME("game"),
    MUSIC("music"),
    LOCK("lock"),
    WORK("work");

    companion object {
        fun fromKey(raw: String?): CustomTileIcon =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: BOLT
    }
}

data class CustomQuickTile(
    val id: String,
    val title: String,
    val actionType: CustomQuickActionType,
    val targetValue: String,
    val iconKey: String = CustomTileIcon.BOLT.key,
    val accentTertiary: Boolean = false
)

data class CustomServiceTile(
    val id: String,
    val name: String,
    val url: String,
    val iconKey: String = CustomTileIcon.PUBLIC.key,
    val rule: ProbeRule? = null
) {
    fun toServiceTarget(): ServiceTarget? {
        val parsed = ServiceReachabilityChecker.buildCustomTarget(url) ?: return null
        val cleanName = name.trim().take(36).ifBlank { parsed.name }
        return parsed.copy(
            id = id,
            name = cleanName,
            rule = rule ?: parsed.rule,
            isPrimary = false
        )
    }
}

object TileOrderManager {

    const val CUSTOM_QUICK_PREFIX = "cq_"
    const val CUSTOM_SERVICE_PREFIX = "cs_"

    val DEFAULT_QUICK_SETUP_IDS: List<String> = listOf(
        QuickSetupTileId.TLS_FRAGMENT.id,
        QuickSetupTileId.WARP_DETOUR.id,
        QuickSetupTileId.AD_BLOCK.id,
        QuickSetupTileId.BYPASS_LAN.id
    )

    val DEFAULT_SERVICE_IDS: List<String> = ServiceReachabilityChecker.targets
        .filter { it.isPrimary }
        .map { it.id }

    fun newCustomQuickId(): String =
        CUSTOM_QUICK_PREFIX + UUID.randomUUID().toString().replace("-", "").take(10)

    fun newCustomServiceId(): String =
        CUSTOM_SERVICE_PREFIX + UUID.randomUUID().toString().replace("-", "").take(10)

    fun isCustomQuickId(id: String): Boolean = id.startsWith(CUSTOM_QUICK_PREFIX)

    fun isCustomServiceId(id: String): Boolean = id.startsWith(CUSTOM_SERVICE_PREFIX)

    fun sanitizeQuickSetupIds(
        raw: List<String>?,
        customQuickIds: Set<String> = emptySet()
    ): List<String> {
        if (raw == null) return DEFAULT_QUICK_SETUP_IDS
        val valid = QuickSetupTileId.entries.map { it.id }.toSet() + customQuickIds
        return raw.asSequence()
            .map { it.trim() }
            .filter { it in valid }
            .distinct()
            .toList()
    }

    fun resolveQuickSetupTiles(raw: List<String>?): List<QuickSetupTileId> =
        sanitizeQuickSetupIds(raw).mapNotNull { QuickSetupTileId.fromId(it) }

    fun availableQuickSetupTiles(activeRaw: List<String>?): List<QuickSetupTileId> {
        val activeSet = sanitizeQuickSetupIds(activeRaw).toSet()
        return QuickSetupTileId.entries.filter { it.id !in activeSet }
    }

    fun availableCustomQuickTiles(
        activeRaw: List<String>?,
        customTiles: List<CustomQuickTile>
    ): List<CustomQuickTile> {
        val customIds = customTiles.map { it.id }.toSet()
        val activeSet = sanitizeQuickSetupIds(activeRaw, customIds).toSet()
        return customTiles.filter { it.id !in activeSet }
    }

    fun sanitizeServiceIds(
        raw: List<String>?,
        customServiceIds: Set<String> = emptySet()
    ): List<String> {
        if (raw == null) return DEFAULT_SERVICE_IDS
        val valid = ServiceReachabilityChecker.targets.map { it.id }.toSet() + customServiceIds
        return raw.asSequence()
            .map { it.trim() }
            .filter { it in valid }
            .distinct()
            .toList()
    }

    fun availableServiceTargets(
        activeRaw: List<String>?,
        customServiceTiles: List<CustomServiceTile> = emptyList()
    ): List<ServiceTarget> {
        val customTargets = customServiceTiles.mapNotNull { it.toServiceTarget() }
        val activeSet = sanitizeServiceIds(
            raw = activeRaw,
            customServiceIds = customTargets.map { it.id }.toSet()
        ).toSet()
        return (ServiceReachabilityChecker.targets + customTargets).filter { it.id !in activeSet }
    }

    fun reorderList(list: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
            return list
        }
        val mutable = list.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun encodeTileCsv(ids: List<String>): String =
        ids.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")

    /**
     * `null` means the preference has never been customized (use defaults).
     * `""` (empty string) means the user explicitly hid every tile.
     */
    fun decodeTileCsv(raw: String?): List<String>? {
        if (raw == null) return null
        if (raw.isEmpty()) return emptyList()
        return raw.split(',')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }

    fun encodeCustomQuickTiles(tiles: List<CustomQuickTile>): String {
        val arr = JSONArray()
        tiles.distinctBy { it.id }.take(40).forEach { tile ->
            val cleanId = tile.id.trim()
            val cleanTitle = tile.title.trim().take(40)
            val cleanTarget = tile.targetValue.trim()
            if (cleanId.isNotEmpty() && cleanTitle.isNotEmpty() && cleanTarget.isNotEmpty()) {
                arr.put(
                    JSONObject().apply {
                        put("id", cleanId)
                        put("title", cleanTitle)
                        put("actionType", tile.actionType.key)
                        put("targetValue", cleanTarget)
                        put("iconKey", CustomTileIcon.fromKey(tile.iconKey).key)
                        put("accentTertiary", tile.accentTertiary)
                    }
                )
            }
        }
        return arr.toString()
    }

    fun decodeCustomQuickTiles(raw: String?): List<CustomQuickTile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<CustomQuickTile>(arr.length())
            val seenIds = HashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim().take(40)
                val action = CustomQuickActionType.fromKey(obj.optString("actionType")) ?: continue
                val targetValue = obj.optString("targetValue").trim()
                if (id.isEmpty() || title.isEmpty() || targetValue.isEmpty() || !seenIds.add(id)) {
                    continue
                }
                val normalizedId = if (isCustomQuickId(id)) id else "$CUSTOM_QUICK_PREFIX$id"
                out.add(
                    CustomQuickTile(
                        id = normalizedId,
                        title = title,
                        actionType = action,
                        targetValue = targetValue,
                        iconKey = CustomTileIcon.fromKey(obj.optString("iconKey")).key,
                        accentTertiary = obj.optBoolean("accentTertiary", false)
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun encodeCustomServiceTiles(tiles: List<CustomServiceTile>): String {
        val arr = JSONArray()
        tiles.distinctBy { it.id }.take(40).forEach { tile ->
            val validated = tile.toServiceTarget() ?: return@forEach
            arr.put(
                JSONObject().apply {
                    put("id", validated.id)
                    put("name", validated.name)
                    put("url", validated.url)
                    put("iconKey", CustomTileIcon.fromKey(tile.iconKey).key)
                    if (tile.rule != null) {
                        put("rule", tile.rule.name)
                    }
                }
            )
        }
        return arr.toString()
    }

    fun decodeCustomServiceTiles(raw: String?): List<CustomServiceTile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<CustomServiceTile>(arr.length())
            val seenIds = HashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val url = obj.optString("url").trim()
                val parsed = ServiceReachabilityChecker.buildCustomTarget(url) ?: continue
                if (id.isEmpty() || !seenIds.add(id)) continue
                val normalizedId = if (isCustomServiceId(id)) id else "$CUSTOM_SERVICE_PREFIX$id"
                val name = obj.optString("name").trim().take(36).ifBlank { parsed.name }
                val ruleStr = obj.optString("rule").trim()
                val rule = ruleStr.takeIf { it.isNotEmpty() }?.let { rawRule ->
                    ProbeRule.entries.firstOrNull { it.name.equals(rawRule, ignoreCase = true) }
                }
                out.add(
                    CustomServiceTile(
                        id = normalizedId,
                        name = name,
                        url = parsed.url,
                        iconKey = CustomTileIcon.fromKey(obj.optString("iconKey")).key,
                        rule = rule
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
