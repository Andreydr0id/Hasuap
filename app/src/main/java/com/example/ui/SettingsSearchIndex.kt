package com.example.ui

import com.example.i18n.AppStrings

enum class SettingsSection {
    MAIN,
    ACCOUNT,
    HWID,
    BACKUP,
    INTERFACE,
    PRESETS,
    TLS_TRICKS,
    WARP,
    AUTO_SELECT,
    STEALTH_KEEPALIVE,
    CORE_NETWORK,
    ROUTING,
    SPLIT_TUNNEL,
    LOGS,
    JSON_INSPECTOR,
    USER_GUIDE
}

sealed interface SettingsSearchAction {
    data class OpenSection(val section: SettingsSection) : SettingsSearchAction
    data object OpenLanguageDialog : SettingsSearchAction
    data object OpenThemeDialog : SettingsSearchAction
    data object ToggleDynamicColor : SettingsSearchAction
    data object OpenCoreDialog : SettingsSearchAction
    data object OpenAboutDialog : SettingsSearchAction
    data object OpenSystemVpn : SettingsSearchAction
    data object RequestQuickSettingsTile : SettingsSearchAction
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val keywords: String,
    val action: SettingsSearchAction
)

object SettingsSearchCatalog {

    fun buildEntries(
        strings: AppStrings,
        includeDynamicColor: Boolean
    ): List<SettingsSearchEntry> = buildList {
        // Profile & Data
        add(
            SettingsSearchEntry(
                id = "account",
                title = strings.settingsGroupAccount,
                subtitle = strings.accountSignedOutDesc,
                category = strings.settingsGroupProfileData,
                keywords = "account google cloud firestore sync local mode sign in out аккаунт гугл облако вход локальный режим",
                action = SettingsSearchAction.OpenSection(SettingsSection.ACCOUNT)
            )
        )
        add(
            SettingsSearchEntry(
                id = "hwid",
                title = strings.hwidTitle,
                subtitle = strings.hwidEnableDesc,
                category = strings.settingsGroupProfileData,
                keywords = "hwid x-hwid user-agent headers subscription device id модель заголовки подписка устройство",
                action = SettingsSearchAction.OpenSection(SettingsSection.HWID)
            )
        )
        add(
            SettingsSearchEntry(
                id = "backup",
                title = strings.exportTitle,
                subtitle = strings.settingsItemBackupDesc,
                category = strings.settingsGroupProfileData,
                keywords = "backup export import zip json uri restore резервная копия бэкап экспорт импорт восстановление",
                action = SettingsSearchAction.OpenSection(SettingsSection.BACKUP)
            )
        )

        // Appearance
        add(
            SettingsSearchEntry(
                id = "language",
                title = strings.languageLabel,
                subtitle = "${strings.lang.nativeName} (RU / EN)",
                category = strings.settingsGroupAppearance,
                keywords = "language russian english ru en язык русский английский",
                action = SettingsSearchAction.OpenLanguageDialog
            )
        )
        add(
            SettingsSearchEntry(
                id = "theme",
                title = strings.themeLabel,
                subtitle = "${strings.themeSystem} / ${strings.themeLight} / ${strings.themeDark}",
                category = strings.settingsGroupAppearance,
                keywords = "theme dark light system amoled night тема светлая темная системная",
                action = SettingsSearchAction.OpenThemeDialog
            )
        )
        add(
            SettingsSearchEntry(
                id = "interface_customization",
                title = strings.interfaceTitle,
                subtitle = strings.interfaceDesc,
                category = strings.settingsGroupAppearance,
                keywords = "interface layout margin padding width size scale zoom compact large dp % интерфейс кастомизация отступы ширина размер масштаб",
                action = SettingsSearchAction.OpenSection(SettingsSection.INTERFACE)
            )
        )
        if (includeDynamicColor) {
            add(
                SettingsSearchEntry(
                    id = "dynamic_color",
                    title = strings.dynamicColorLabel,
                    subtitle = strings.dynamicColorDesc,
                    category = strings.settingsGroupAppearance,
                    keywords = "material you dynamic color wallpaper палитра динамические цвета обои",
                    action = SettingsSearchAction.ToggleDynamicColor
                )
            )
        }

        // Bypass & Presets (from Tuning)
        add(
            SettingsSearchEntry(
                id = "presets",
                title = strings.tuningPresets,
                subtitle = strings.presetSubtitle,
                category = strings.settingsGroupBypass,
                keywords = "preset incy balanced anti-dpi warp chain regional global пресет сбалансированный анти-dpi полный туннель",
                action = SettingsSearchAction.OpenSection(SettingsSection.PRESETS)
            )
        )
        add(
            SettingsSearchEntry(
                id = "tls_tricks",
                title = strings.tuningTls,
                subtitle = strings.tlsFragmentDesc,
                category = strings.settingsGroupBypass,
                keywords = "tls fragment record mixed sni padding utls fingerprint ech alpn mux brutal dpi трюки фрагментация",
                action = SettingsSearchAction.OpenSection(SettingsSection.TLS_TRICKS)
            )
        )
        add(
            SettingsSearchEntry(
                id = "warp",
                title = strings.warpEnableTitle,
                subtitle = strings.warpEnableDesc,
                category = strings.settingsGroupBypass,
                keywords = "warp cloudflare wireguard endpoint noise amneziawg mtu key варп эндпоинт шум ключи",
                action = SettingsSearchAction.OpenSection(SettingsSection.WARP)
            )
        )

        // VPN & Network
        add(
            SettingsSearchEntry(
                id = "auto_select",
                title = strings.autoSelectSettingsTitle,
                subtitle = strings.autoSelectServiceToggleDesc,
                category = strings.settingsGroupConnection,
                keywords = "auto select ping urltest fallback tolerance favorite service regions hiddify anti-flap ttl generate_204 speed speedtest mbps download fewer switches stable автовыбор пинг автопинг порог переключения избранное сервис хиддифай стабильность скорость тест скорости загрузка мбит меньше переключений",
                action = SettingsSearchAction.OpenSection(SettingsSection.AUTO_SELECT)
            )
        )
        add(
            SettingsSearchEntry(
                id = "stealth_keepalive",
                title = strings.stealthSettingsTitle,
                subtitle = strings.dropDetectDesc,
                category = strings.settingsGroupConnection,
                keywords = "tun proxy port lan stealth hidden recents screenshots notification wakelock oom doze root watchdog drop reconnect обрыв скрытность порт прокси корень рут",
                action = SettingsSearchAction.OpenSection(SettingsSection.STEALTH_KEEPALIVE)
            )
        )
        add(
            SettingsSearchEntry(
                id = "core_network",
                title = strings.coreNetworkTitle,
                subtitle = strings.coreEngineAutoDesc,
                category = strings.settingsGroupConnection,
                keywords = "core sing-box xray dns doh fakeip mtu tun stack gvisor system ipv6 ядро днс фейк айпи стек мту",
                action = SettingsSearchAction.OpenSection(SettingsSection.CORE_NETWORK)
            )
        )

        // Routing & System
        add(
            SettingsSearchEntry(
                id = "routing",
                title = strings.settingsItemRoutingTitle,
                subtitle = strings.emptyRulesHint,
                category = strings.settingsGroupRoutingSystem,
                keywords = "routing rules bypass lan region ads adblock quic global domain cidr port маршрутизация правила реклама обход домен",
                action = SettingsSearchAction.OpenSection(SettingsSection.ROUTING)
            )
        )
        add(
            SettingsSearchEntry(
                id = "split_tunnel",
                title = strings.settingsItemAppsTitle,
                subtitle = strings.splitAllAppsHint,
                category = strings.settingsGroupRoutingSystem,
                keywords = "split tunnel apps bypass only packages system приложения проксируемые исключить раздельный туннель",
                action = SettingsSearchAction.OpenSection(SettingsSection.SPLIT_TUNNEL)
            )
        )
        add(
            SettingsSearchEntry(
                id = "system_vpn",
                title = strings.openSystemVpn,
                subtitle = strings.openSystemVpnDesc,
                category = strings.settingsGroupRoutingSystem,
                keywords = "always-on kill switch system vpn android постоянный впн системные настройки",
                action = SettingsSearchAction.OpenSystemVpn
            )
        )
        add(
            SettingsSearchEntry(
                id = "qs_tile",
                title = strings.qsSystemTileTitle,
                subtitle = strings.qsSystemTileDescApi33,
                category = strings.settingsGroupRoutingSystem,
                keywords = "quick settings tile shade плитк шторка быстрые настройки",
                action = SettingsSearchAction.RequestQuickSettingsTile
            )
        )

        // Diagnostics & About
        add(
            SettingsSearchEntry(
                id = "logs",
                title = strings.openLiveLogs,
                subtitle = strings.liveLogsTitle,
                category = strings.settingsGroupDiagnosticsAbout,
                keywords = "logs debug errors trace живые логи журнал ошибки отладка",
                action = SettingsSearchAction.OpenSection(SettingsSection.LOGS)
            )
        )
        add(
            SettingsSearchEntry(
                id = "json_inspector",
                title = strings.openJsonInspector,
                subtitle = strings.jsonInspectorTitle,
                category = strings.settingsGroupDiagnosticsAbout,
                keywords = "json inspector sing-box config outbounds инспектор конфиг",
                action = SettingsSearchAction.OpenSection(SettingsSection.JSON_INSPECTOR)
            )
        )
        add(
            SettingsSearchEntry(
                id = "user_guide",
                title = strings.settingsGuideTitle,
                subtitle = strings.settingsGuideDesc,
                category = strings.settingsGroupDiagnosticsAbout,
                keywords = "guide manual help faq docs documentation инструкция руководство справка помощь документация вопросы",
                action = SettingsSearchAction.OpenSection(SettingsSection.USER_GUIDE)
            )
        )
        add(
            SettingsSearchEntry(
                id = "core_engine_info",
                title = strings.settingsItemCoreEngine,
                subtitle = strings.coreDialogTitle,
                category = strings.settingsGroupDiagnosticsAbout,
                keywords = "libbox xray sing-box core version движок ядра версия",
                action = SettingsSearchAction.OpenCoreDialog
            )
        )
        add(
            SettingsSearchEntry(
                id = "about",
                title = strings.aboutTitle,
                subtitle = strings.aboutSubtitle,
                category = strings.settingsGroupDiagnosticsAbout,
                keywords = "about open-source gpl github update version о проекте обновления гитхаб лицензия",
                action = SettingsSearchAction.OpenAboutDialog
            )
        )
    }

    fun filter(
        entries: List<SettingsSearchEntry>,
        query: String
    ): List<SettingsSearchEntry> {
        val tokens = query.trim()
            .lowercase()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return entries

        return entries.mapNotNull { entry ->
            val titleLower = entry.title.lowercase()
            val subtitleLower = entry.subtitle.lowercase()
            val categoryLower = entry.category.lowercase()
            val keywordsLower = entry.keywords.lowercase()
            val matchesAll = tokens.all { token ->
                titleLower.contains(token) ||
                    subtitleLower.contains(token) ||
                    categoryLower.contains(token) ||
                    keywordsLower.contains(token)
            }
            if (!matchesAll) {
                null
            } else {
                val score = tokens.sumOf { token ->
                    when {
                        titleLower.startsWith(token) -> 4
                        titleLower.contains(token) -> 3
                        subtitleLower.contains(token) -> 2
                        else -> 1
                    }
                }
                entry to score
            }
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
}
