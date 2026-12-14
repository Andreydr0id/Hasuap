package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.ServiceReachabilityChecker
import com.example.core.ServiceTarget
import com.example.i18n.AppLanguage
import com.example.model.CustomQuickTile
import com.example.model.CustomServiceTile
import com.example.model.QuickSetupTileId
import com.example.model.TileOrderManager
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.SecureRandom
import java.util.Locale

private val Context.hasuapDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hasuap_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

/**
 * Per-device subscription HTTP header & HWID settings (stored locally in DataStore).
 * Uses an app-scoped, user-resettable random hex identifier rather than permanent hardware IDs
 * (Play Developer Policy compliant).
 */
data class HwidConfig(
    val enabled: Boolean = false,
    val hwid: String = "",
    val sendDeviceInfo: Boolean = true,
    val sendLocale: Boolean = false,
    val deviceModelOverride: String = "",
    val userAgent: String = DEFAULT_USER_AGENT
) {
    fun effectiveUserAgent(): String =
        sanitizeHeaderValue(userAgent).ifBlank { DEFAULT_USER_AGENT }

    fun effectiveHwid(): String =
        sanitizeHeaderValue(hwid)

    fun effectiveDeviceModel(): String =
        sanitizeHeaderValue(deviceModelOverride)
            .ifBlank { sanitizeHeaderValue(Build.MODEL).ifBlank { "Android" } }

    fun maskedHwid(): String {
        val v = effectiveHwid()
        return when {
            v.isEmpty() -> "empty"
            v.length <= 8 -> "${v.take(4)}…"
            else -> "${v.take(6)}…${v.takeLast(4)}"
        }
    }

    /**
     * Exact ordered map of HTTP headers attached when fetching remote subscription URLs.
     */
    fun buildHeadersMap(): LinkedHashMap<String, String> = linkedMapOf<String, String>().apply {
        put("User-Agent", effectiveUserAgent())
        put("Accept", "*/*")
        if (enabled) {
            val id = effectiveHwid()
            if (id.isNotBlank()) {
                put("x-hwid", id)
            }
            if (sendDeviceInfo) {
                put("x-device-os", "Android")
                put("x-ver-os", sanitizeHeaderValue(Build.VERSION.RELEASE).ifBlank { "14" })
                put("x-device-model", effectiveDeviceModel())
            }
            if (sendLocale) {
                val tag = sanitizeHeaderValue(Locale.getDefault().toLanguageTag()).ifBlank { "en" }
                put("x-device-locale", tag)
            }
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT = "Hasuap/1.0 (Android) HiddifyNext/2.5.7 sing-box/1.11"

        val USER_AGENT_PRESETS: List<Pair<String, String>> = listOf(
            "Hasuap" to DEFAULT_USER_AGENT,
            "HiddifyNext" to "HiddifyNext/2.5.7 (android) like ClashMeta v2ray sing-box",
            "Happ" to "Happ/2.0.0/android",
            "sing-box" to "sing-box/1.11.0 (android)",
            "v2rayNG" to "v2rayNG/1.9.16"
        )

        private val secureRandom = SecureRandom()

        fun generateRandomHwid(): String {
            val bytes = ByteArray(16)
            secureRandom.nextBytes(bytes)
            return buildString(32) {
                bytes.forEach { b ->
                    val v = b.toInt() and 0xFF
                    append(HEX_CHARS[v ushr 4])
                    append(HEX_CHARS[v and 0x0F])
                }
            }
        }

        fun sanitizeHeaderValue(raw: String?): String =
            raw.orEmpty()
                .replace("\r", "")
                .replace("\n", "")
                .filter { ch -> ch == '\t' || ch.code in 0x20..0x7E }
                .trim()
                .take(160)

        private const val HEX_CHARS = "0123456789abcdef"
    }
}

enum class CoreEnginePreference(val key: String) {
    AUTO("auto"),
    XRAY("xray"),
    SING_BOX("singbox");

    companion object {
        fun fromKey(raw: String?): CoreEnginePreference =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class TunnelMode(val key: String) {
    TUN("tun"),
    PROXY("proxy");

    companion object {
        fun fromKey(raw: String?): TunnelMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: TUN
    }
}

/**
 * Local per-device TUN/Proxy mode, stealth/connection hiding, and anti-kill keep-alive settings
 * persisted in DataStore (both non-root and optional root actions).
 */
data class StealthKeepAliveConfig(
    val tunnelMode: TunnelMode = TunnelMode.TUN,
    val proxyPort: Int = DEFAULT_PROXY_PORT,
    val allowLan: Boolean = false,
    // Hide connections (no root)
    val excludeFromRecents: Boolean = false,
    val blockScreenshots: Boolean = false,
    val discreetNotification: Boolean = false,
    // Hide connections (root)
    val rootGlobalProxy: Boolean = false,
    // Anti-kill / memory keep-alive (no root)
    val holdWakeLock: Boolean = false,
    val coreMemoryLimit: Boolean = true,
    val keepAliveOnSwipe: Boolean = true,
    // Anti-kill / memory keep-alive (root)
    val rootOomProtect: Boolean = false,
    // Connection drop auto-detection & recovery
    val autoDetectDrop: Boolean = true,
    val autoReconnectOnDrop: Boolean = true,
    val dropCheckIntervalSec: Int = DEFAULT_DROP_CHECK_SEC
) {
    val sanitizedPort: Int
        get() = proxyPort.coerceIn(MIN_PROXY_PORT, MAX_PROXY_PORT)

    val sanitizedDropCheckIntervalSec: Int
        get() = dropCheckIntervalSec.coerceIn(MIN_DROP_CHECK_SEC, MAX_DROP_CHECK_SEC)

    val listenAddress: String
        get() = if (allowLan) "0.0.0.0" else "127.0.0.1"

    companion object {
        const val DEFAULT_PROXY_PORT = 2080
        const val MIN_PROXY_PORT = 1024
        const val MAX_PROXY_PORT = 65535
        const val DEFAULT_DROP_CHECK_SEC = 25
        const val MIN_DROP_CHECK_SEC = 10
        const val MAX_DROP_CHECK_SEC = 300
    }
}

data class LocalAppPrefs(
    val language: AppLanguage = AppLanguage.RU,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val selectedProfileId: String? = null,
    val hwid: HwidConfig = HwidConfig(),
    val coreEngine: CoreEnginePreference = CoreEnginePreference.AUTO,
    val stealth: StealthKeepAliveConfig = StealthKeepAliveConfig(),
    val pingAutoRefreshEnabled: Boolean = true,
    val pingAutoRefreshMinutes: Int = DEFAULT_PING_AUTO_REFRESH_MIN,
    val quickSetupTileIds: List<String>? = null,
    val serviceTileIds: List<String>? = null,
    val customQuickTiles: List<CustomQuickTile> = emptyList(),
    val customServiceTiles: List<CustomServiceTile> = emptyList(),
    val setupCompleted: Boolean = false,
    val sideMarginDp: Int = DEFAULT_SIDE_MARGIN_DP,
    val uiScalePercent: Int = DEFAULT_UI_SCALE_PERCENT
) {
    val sanitizedPingAutoRefreshMinutes: Int
        get() = pingAutoRefreshMinutes.coerceIn(MIN_PING_AUTO_REFRESH_MIN, MAX_PING_AUTO_REFRESH_MIN)

    val sanitizedSideMarginDp: Int
        get() = sideMarginDp.coerceIn(MIN_SIDE_MARGIN_DP, MAX_SIDE_MARGIN_DP)

    val sanitizedUiScalePercent: Int
        get() = uiScalePercent.coerceIn(MIN_UI_SCALE_PERCENT, MAX_UI_SCALE_PERCENT)

    companion object {
        const val DEFAULT_PING_AUTO_REFRESH_MIN = 5
        const val MIN_PING_AUTO_REFRESH_MIN = 1
        const val MAX_PING_AUTO_REFRESH_MIN = 1440
        const val DEFAULT_SIDE_MARGIN_DP = 16
        const val MIN_SIDE_MARGIN_DP = 4
        const val MAX_SIDE_MARGIN_DP = 32
        const val DEFAULT_UI_SCALE_PERCENT = 100
        const val MIN_UI_SCALE_PERCENT = 85
        const val MAX_UI_SCALE_PERCENT = 120
    }

    fun effectiveQuickSetupTileIds(): List<String> =
        TileOrderManager.sanitizeQuickSetupIds(
            raw = quickSetupTileIds,
            customQuickIds = customQuickTiles.map { it.id }.toSet()
        )

    fun effectiveServiceTileIds(): List<String> =
        TileOrderManager.sanitizeServiceIds(
            raw = serviceTileIds,
            customServiceIds = customServiceTiles.mapNotNull { it.toServiceTarget()?.id }.toSet()
        )

    fun allServiceTargets(): List<ServiceTarget> =
        ServiceReachabilityChecker.targets + customServiceTiles.mapNotNull { it.toServiceTarget() }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SELECTED_PROFILE_ID = stringPreferencesKey("selected_profile_id")
        val CORE_ENGINE = stringPreferencesKey("core_engine")
        val HWID_ENABLED = booleanPreferencesKey("hwid_enabled")
        val HWID_VALUE = stringPreferencesKey("hwid_value")
        val HWID_SEND_DEVICE_INFO = booleanPreferencesKey("hwid_send_device_info")
        val HWID_SEND_LOCALE = booleanPreferencesKey("hwid_send_locale")
        val HWID_DEVICE_MODEL_OVERRIDE = stringPreferencesKey("hwid_device_model_override")
        val SUBSCRIPTION_USER_AGENT = stringPreferencesKey("subscription_user_agent")

        // TUN/Proxy + Stealth + Keep-Alive + Drop detection
        val TUNNEL_MODE = stringPreferencesKey("tunnel_mode")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val ALLOW_LAN = booleanPreferencesKey("allow_lan")
        val EXCLUDE_FROM_RECENTS = booleanPreferencesKey("exclude_from_recents")
        val BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val DISCREET_NOTIFICATION = booleanPreferencesKey("discreet_notification")
        val ROOT_GLOBAL_PROXY = booleanPreferencesKey("root_global_proxy")
        val HOLD_WAKELOCK = booleanPreferencesKey("hold_wakelock")
        val CORE_MEMORY_LIMIT = booleanPreferencesKey("core_memory_limit")
        val KEEP_ALIVE_ON_SWIPE = booleanPreferencesKey("keep_alive_on_swipe")
        val ROOT_OOM_PROTECT = booleanPreferencesKey("root_oom_protect")
        val AUTO_DETECT_DROP = booleanPreferencesKey("auto_detect_drop")
        val AUTO_RECONNECT_ON_DROP = booleanPreferencesKey("auto_reconnect_on_drop")
        val DROP_CHECK_INTERVAL_SEC = intPreferencesKey("drop_check_interval_sec")

        // Background ping auto-refresh
        val PING_AUTO_REFRESH_ENABLED = booleanPreferencesKey("ping_auto_refresh_enabled")
        val PING_AUTO_REFRESH_MINUTES = intPreferencesKey("ping_auto_refresh_minutes")

        // Android 13+ style Quick Settings tile customization
        val QUICK_SETUP_TILES = stringPreferencesKey("quick_setup_tiles")
        val SERVICE_CHECK_TILES = stringPreferencesKey("service_check_tiles")
        val CUSTOM_QUICK_TILES = stringPreferencesKey("custom_quick_tiles")
        val CUSTOM_SERVICE_TILES = stringPreferencesKey("custom_service_tiles")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val SIDE_MARGIN_DP = intPreferencesKey("side_margin_dp")
        val UI_SCALE_PERCENT = intPreferencesKey("ui_scale_percent")
    }

    private fun readStealth(p: Preferences): StealthKeepAliveConfig = StealthKeepAliveConfig(
        tunnelMode = TunnelMode.fromKey(p[Keys.TUNNEL_MODE]),
        proxyPort = (p[Keys.PROXY_PORT] ?: StealthKeepAliveConfig.DEFAULT_PROXY_PORT)
            .coerceIn(StealthKeepAliveConfig.MIN_PROXY_PORT, StealthKeepAliveConfig.MAX_PROXY_PORT),
        allowLan = p[Keys.ALLOW_LAN] ?: false,
        excludeFromRecents = p[Keys.EXCLUDE_FROM_RECENTS] ?: false,
        blockScreenshots = p[Keys.BLOCK_SCREENSHOTS] ?: false,
        discreetNotification = p[Keys.DISCREET_NOTIFICATION] ?: false,
        rootGlobalProxy = p[Keys.ROOT_GLOBAL_PROXY] ?: false,
        holdWakeLock = p[Keys.HOLD_WAKELOCK] ?: false,
        coreMemoryLimit = p[Keys.CORE_MEMORY_LIMIT] ?: true,
        keepAliveOnSwipe = p[Keys.KEEP_ALIVE_ON_SWIPE] ?: true,
        rootOomProtect = p[Keys.ROOT_OOM_PROTECT] ?: false,
        autoDetectDrop = p[Keys.AUTO_DETECT_DROP] ?: true,
        autoReconnectOnDrop = p[Keys.AUTO_RECONNECT_ON_DROP] ?: true,
        dropCheckIntervalSec = (p[Keys.DROP_CHECK_INTERVAL_SEC] ?: StealthKeepAliveConfig.DEFAULT_DROP_CHECK_SEC)
            .coerceIn(StealthKeepAliveConfig.MIN_DROP_CHECK_SEC, StealthKeepAliveConfig.MAX_DROP_CHECK_SEC)
    )

    val prefs: Flow<LocalAppPrefs> = context.hasuapDataStore.data
        .catch { err ->
            if (err is IOException || err is CorruptionException) emit(emptyPreferences()) else throw err
        }
        .map { p ->
            LocalAppPrefs(
                language = AppLanguage.fromCode(p[Keys.LANGUAGE]),
                themeMode = ThemeMode.fromKey(p[Keys.THEME_MODE]),
                dynamicColor = p[Keys.DYNAMIC_COLOR] ?: true,
                selectedProfileId = p[Keys.SELECTED_PROFILE_ID]?.takeIf { it.isNotBlank() },
                hwid = HwidConfig(
                    enabled = p[Keys.HWID_ENABLED] ?: false,
                    hwid = p[Keys.HWID_VALUE].orEmpty(),
                    sendDeviceInfo = p[Keys.HWID_SEND_DEVICE_INFO] ?: true,
                    sendLocale = p[Keys.HWID_SEND_LOCALE] ?: false,
                    deviceModelOverride = p[Keys.HWID_DEVICE_MODEL_OVERRIDE].orEmpty(),
                    userAgent = p[Keys.SUBSCRIPTION_USER_AGENT]
                        ?.takeIf { it.isNotBlank() }
                        ?: HwidConfig.DEFAULT_USER_AGENT
                ),
                coreEngine = CoreEnginePreference.fromKey(p[Keys.CORE_ENGINE]),
                stealth = readStealth(p),
                pingAutoRefreshEnabled = p[Keys.PING_AUTO_REFRESH_ENABLED] ?: true,
                pingAutoRefreshMinutes = (p[Keys.PING_AUTO_REFRESH_MINUTES] ?: LocalAppPrefs.DEFAULT_PING_AUTO_REFRESH_MIN)
                    .coerceIn(LocalAppPrefs.MIN_PING_AUTO_REFRESH_MIN, LocalAppPrefs.MAX_PING_AUTO_REFRESH_MIN),
                quickSetupTileIds = TileOrderManager.decodeTileCsv(p[Keys.QUICK_SETUP_TILES]),
                serviceTileIds = TileOrderManager.decodeTileCsv(p[Keys.SERVICE_CHECK_TILES]),
                customQuickTiles = TileOrderManager.decodeCustomQuickTiles(p[Keys.CUSTOM_QUICK_TILES]),
                customServiceTiles = TileOrderManager.decodeCustomServiceTiles(p[Keys.CUSTOM_SERVICE_TILES]),
                setupCompleted = p[Keys.SETUP_COMPLETED] ?: false,
                sideMarginDp = (p[Keys.SIDE_MARGIN_DP] ?: LocalAppPrefs.DEFAULT_SIDE_MARGIN_DP)
                    .coerceIn(LocalAppPrefs.MIN_SIDE_MARGIN_DP, LocalAppPrefs.MAX_SIDE_MARGIN_DP),
                uiScalePercent = (p[Keys.UI_SCALE_PERCENT] ?: LocalAppPrefs.DEFAULT_UI_SCALE_PERCENT)
                    .coerceIn(LocalAppPrefs.MIN_UI_SCALE_PERCENT, LocalAppPrefs.MAX_UI_SCALE_PERCENT)
            )
        }

    private suspend inline fun safeEdit(crossinline transform: (MutablePreferences) -> Unit) {
        try {
            context.hasuapDataStore.edit { transform(it) }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Best-effort local preference persistence; avoid crashing on transient disk failures
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        safeEdit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        safeEdit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        safeEdit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSideMarginDp(marginDp: Int) {
        val clean = marginDp.coerceIn(LocalAppPrefs.MIN_SIDE_MARGIN_DP, LocalAppPrefs.MAX_SIDE_MARGIN_DP)
        safeEdit { it[Keys.SIDE_MARGIN_DP] = clean }
    }

    suspend fun setUiScalePercent(scalePercent: Int) {
        val clean = scalePercent.coerceIn(LocalAppPrefs.MIN_UI_SCALE_PERCENT, LocalAppPrefs.MAX_UI_SCALE_PERCENT)
        safeEdit { it[Keys.UI_SCALE_PERCENT] = clean }
    }

    suspend fun setInterfaceCustomization(sideMarginDp: Int, uiScalePercent: Int) {
        val cleanMargin = sideMarginDp.coerceIn(LocalAppPrefs.MIN_SIDE_MARGIN_DP, LocalAppPrefs.MAX_SIDE_MARGIN_DP)
        val cleanScale = uiScalePercent.coerceIn(LocalAppPrefs.MIN_UI_SCALE_PERCENT, LocalAppPrefs.MAX_UI_SCALE_PERCENT)
        safeEdit {
            it[Keys.SIDE_MARGIN_DP] = cleanMargin
            it[Keys.UI_SCALE_PERCENT] = cleanScale
        }
    }

    suspend fun setSetupCompleted(completed: Boolean) {
        safeEdit { it[Keys.SETUP_COMPLETED] = completed }
    }

    suspend fun setSelectedProfileId(id: String?) {
        safeEdit {
            if (id.isNullOrBlank()) it.remove(Keys.SELECTED_PROFILE_ID)
            else it[Keys.SELECTED_PROFILE_ID] = id
        }
    }

    suspend fun setCoreEngine(engine: CoreEnginePreference) {
        safeEdit { it[Keys.CORE_ENGINE] = engine.key }
    }

    suspend fun ensureHwidInitialized() {
        safeEdit { p ->
            if (p[Keys.HWID_VALUE].isNullOrBlank()) {
                p[Keys.HWID_VALUE] = HwidConfig.generateRandomHwid()
            }
        }
    }

    suspend fun updateHwid(transform: (HwidConfig) -> HwidConfig) {
        safeEdit { p ->
            val current = HwidConfig(
                enabled = p[Keys.HWID_ENABLED] ?: false,
                hwid = p[Keys.HWID_VALUE].orEmpty(),
                sendDeviceInfo = p[Keys.HWID_SEND_DEVICE_INFO] ?: true,
                sendLocale = p[Keys.HWID_SEND_LOCALE] ?: false,
                deviceModelOverride = p[Keys.HWID_DEVICE_MODEL_OVERRIDE].orEmpty(),
                userAgent = p[Keys.SUBSCRIPTION_USER_AGENT]
                    ?.takeIf { it.isNotBlank() }
                    ?: HwidConfig.DEFAULT_USER_AGENT
            )
            val next = transform(current)
            p[Keys.HWID_ENABLED] = next.enabled
            val cleanHwid = HwidConfig.sanitizeHeaderValue(next.hwid)
            p[Keys.HWID_VALUE] = cleanHwid.ifBlank { HwidConfig.generateRandomHwid() }
            p[Keys.HWID_SEND_DEVICE_INFO] = next.sendDeviceInfo
            p[Keys.HWID_SEND_LOCALE] = next.sendLocale
            p[Keys.HWID_DEVICE_MODEL_OVERRIDE] = HwidConfig.sanitizeHeaderValue(next.deviceModelOverride)
            p[Keys.SUBSCRIPTION_USER_AGENT] = HwidConfig.sanitizeHeaderValue(next.userAgent)
                .ifBlank { HwidConfig.DEFAULT_USER_AGENT }
        }
    }

    suspend fun regenerateHwid(): String {
        val fresh = HwidConfig.generateRandomHwid()
        safeEdit { it[Keys.HWID_VALUE] = fresh }
        return fresh
    }

    suspend fun setTunnelMode(mode: TunnelMode) {
        safeEdit { it[Keys.TUNNEL_MODE] = mode.key }
    }

    suspend fun updateStealth(transform: (StealthKeepAliveConfig) -> StealthKeepAliveConfig): StealthKeepAliveConfig {
        var result = StealthKeepAliveConfig()
        safeEdit { p ->
            val current = readStealth(p)
            val next = transform(current)
            val cleanPort = next.proxyPort.coerceIn(
                StealthKeepAliveConfig.MIN_PROXY_PORT,
                StealthKeepAliveConfig.MAX_PROXY_PORT
            )
            val cleanDropSec = next.dropCheckIntervalSec.coerceIn(
                StealthKeepAliveConfig.MIN_DROP_CHECK_SEC,
                StealthKeepAliveConfig.MAX_DROP_CHECK_SEC
            )
            val sanitized = next.copy(
                proxyPort = cleanPort,
                dropCheckIntervalSec = cleanDropSec
            )
            p[Keys.TUNNEL_MODE] = sanitized.tunnelMode.key
            p[Keys.PROXY_PORT] = sanitized.proxyPort
            p[Keys.ALLOW_LAN] = sanitized.allowLan
            p[Keys.EXCLUDE_FROM_RECENTS] = sanitized.excludeFromRecents
            p[Keys.BLOCK_SCREENSHOTS] = sanitized.blockScreenshots
            p[Keys.DISCREET_NOTIFICATION] = sanitized.discreetNotification
            p[Keys.ROOT_GLOBAL_PROXY] = sanitized.rootGlobalProxy
            p[Keys.HOLD_WAKELOCK] = sanitized.holdWakeLock
            p[Keys.CORE_MEMORY_LIMIT] = sanitized.coreMemoryLimit
            p[Keys.KEEP_ALIVE_ON_SWIPE] = sanitized.keepAliveOnSwipe
            p[Keys.ROOT_OOM_PROTECT] = sanitized.rootOomProtect
            p[Keys.AUTO_DETECT_DROP] = sanitized.autoDetectDrop
            p[Keys.AUTO_RECONNECT_ON_DROP] = sanitized.autoReconnectOnDrop
            p[Keys.DROP_CHECK_INTERVAL_SEC] = sanitized.dropCheckIntervalSec
            result = sanitized
        }
        return result
    }

    suspend fun setPingAutoRefresh(enabled: Boolean, minutes: Int) {
        val cleanMinutes = minutes.coerceIn(
            LocalAppPrefs.MIN_PING_AUTO_REFRESH_MIN,
            LocalAppPrefs.MAX_PING_AUTO_REFRESH_MIN
        )
        safeEdit { p ->
            p[Keys.PING_AUTO_REFRESH_ENABLED] = enabled
            p[Keys.PING_AUTO_REFRESH_MINUTES] = cleanMinutes
        }
    }

    suspend fun setQuickSetupTiles(ids: List<String>?) {
        safeEdit { p ->
            if (ids == null) {
                p.remove(Keys.QUICK_SETUP_TILES)
            } else {
                val customIds = TileOrderManager.decodeCustomQuickTiles(p[Keys.CUSTOM_QUICK_TILES])
                    .map { it.id }.toSet()
                p[Keys.QUICK_SETUP_TILES] = TileOrderManager.encodeTileCsv(
                    TileOrderManager.sanitizeQuickSetupIds(ids, customIds)
                )
            }
        }
    }

    suspend fun setServiceCheckTiles(ids: List<String>?) {
        safeEdit { p ->
            if (ids == null) {
                p.remove(Keys.SERVICE_CHECK_TILES)
            } else {
                val customIds = TileOrderManager.decodeCustomServiceTiles(p[Keys.CUSTOM_SERVICE_TILES])
                    .mapNotNull { it.toServiceTarget()?.id }.toSet()
                p[Keys.SERVICE_CHECK_TILES] = TileOrderManager.encodeTileCsv(
                    TileOrderManager.sanitizeServiceIds(ids, customIds)
                )
            }
        }
    }

    suspend fun upsertCustomQuickTile(tile: CustomQuickTile, pinToActive: Boolean = true) {
        safeEdit { p ->
            val current = TileOrderManager.decodeCustomQuickTiles(p[Keys.CUSTOM_QUICK_TILES]).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == tile.id }
            if (existingIdx >= 0) {
                current[existingIdx] = tile
            } else {
                current.add(tile)
            }
            p[Keys.CUSTOM_QUICK_TILES] = TileOrderManager.encodeCustomQuickTiles(current)

            if (pinToActive) {
                val customIds = current.map { it.id }.toSet()
                val active = TileOrderManager.sanitizeQuickSetupIds(
                    raw = TileOrderManager.decodeTileCsv(p[Keys.QUICK_SETUP_TILES]),
                    customQuickIds = customIds
                )
                if (tile.id !in active) {
                    p[Keys.QUICK_SETUP_TILES] = TileOrderManager.encodeTileCsv(active + tile.id)
                }
            }
        }
    }

    suspend fun deleteCustomQuickTile(tileId: String) {
        safeEdit { p ->
            val current = TileOrderManager.decodeCustomQuickTiles(p[Keys.CUSTOM_QUICK_TILES])
                .filterNot { it.id == tileId }
            p[Keys.CUSTOM_QUICK_TILES] = TileOrderManager.encodeCustomQuickTiles(current)

            val rawActive = TileOrderManager.decodeTileCsv(p[Keys.QUICK_SETUP_TILES])
            if (rawActive != null && tileId in rawActive) {
                p[Keys.QUICK_SETUP_TILES] = TileOrderManager.encodeTileCsv(
                    rawActive.filterNot { it == tileId }
                )
            }
        }
    }

    suspend fun upsertCustomServiceTile(tile: CustomServiceTile, pinToActive: Boolean = true) {
        if (tile.toServiceTarget() == null) return
        safeEdit { p ->
            val current = TileOrderManager.decodeCustomServiceTiles(p[Keys.CUSTOM_SERVICE_TILES]).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == tile.id }
            if (existingIdx >= 0) {
                current[existingIdx] = tile
            } else {
                current.add(tile)
            }
            p[Keys.CUSTOM_SERVICE_TILES] = TileOrderManager.encodeCustomServiceTiles(current)

            if (pinToActive) {
                val customIds = current.mapNotNull { it.toServiceTarget()?.id }.toSet()
                val active = TileOrderManager.sanitizeServiceIds(
                    raw = TileOrderManager.decodeTileCsv(p[Keys.SERVICE_CHECK_TILES]),
                    customServiceIds = customIds
                )
                if (tile.id !in active) {
                    p[Keys.SERVICE_CHECK_TILES] = TileOrderManager.encodeTileCsv(active + tile.id)
                }
            }
        }
    }

    suspend fun deleteCustomServiceTile(tileId: String) {
        safeEdit { p ->
            val current = TileOrderManager.decodeCustomServiceTiles(p[Keys.CUSTOM_SERVICE_TILES])
                .filterNot { it.id == tileId }
            p[Keys.CUSTOM_SERVICE_TILES] = TileOrderManager.encodeCustomServiceTiles(current)

            val rawActive = TileOrderManager.decodeTileCsv(p[Keys.SERVICE_CHECK_TILES])
            if (rawActive != null && tileId in rawActive) {
                p[Keys.SERVICE_CHECK_TILES] = TileOrderManager.encodeTileCsv(
                    rawActive.filterNot { it == tileId }
                )
            }
        }
    }
}
