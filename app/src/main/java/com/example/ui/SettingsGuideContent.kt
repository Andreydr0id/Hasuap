package com.example.ui

import com.example.i18n.AppLanguage

data class SettingsGuideItem(
    val title: String,
    val description: String
)

enum class GuideChapterIcon {
    ACCOUNT,
    HWID,
    BACKUP,
    APPEARANCE,
    PRESETS,
    TLS,
    WARP,
    AUTO_SELECT,
    STEALTH,
    CORE_NETWORK,
    ROUTING,
    SPLIT_TUNNEL,
    DIAGNOSTICS,
    FAQ
}

data class SettingsGuideChapter(
    val id: String,
    val title: String,
    val summary: String,
    val icon: GuideChapterIcon,
    val isFaq: Boolean = false,
    val targetSection: SettingsSection? = null,
    val items: List<SettingsGuideItem>
)

object SettingsGuideCatalog {

    private val whitespaceRegex = Regex("\\s+")

    fun chaptersFor(language: AppLanguage): List<SettingsGuideChapter> = when (language) {
        AppLanguage.RU -> russianChapters
        AppLanguage.EN -> englishChapters
    }

    fun filter(
        chapters: List<SettingsGuideChapter>,
        query: String,
        faqOnly: Boolean
    ): List<SettingsGuideChapter> {
        val base = if (faqOnly) chapters.filter { it.isFaq } else chapters
        val tokens = query.trim()
            .lowercase()
            .split(whitespaceRegex)
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return base

        return base.mapNotNull { chapter ->
            val chapterHeader = "${chapter.title} ${chapter.summary}".lowercase()
            val chapterMatchesAll = tokens.all { chapterHeader.contains(it) }
            val matchingItems = chapter.items.filter { item ->
                val text = "${item.title} ${item.description}".lowercase()
                tokens.all { text.contains(it) }
            }
            when {
                matchingItems.isNotEmpty() -> chapter.copy(items = matchingItems)
                chapterMatchesAll -> chapter
                else -> null
            }
        }
    }

    private val russianChapters = listOf(
        SettingsGuideChapter(
            id = "account",
            title = "Аккаунт и облако",
            summary = "Локальный режим без регистрации или синхронизация между устройствами через Google",
            icon = GuideChapterIcon.ACCOUNT,
            targetSection = SettingsSection.ACCOUNT,
            items = listOf(
                SettingsGuideItem(
                    title = "Локальный режим (без входа)",
                    description = "По умолчанию Hasuap работает полностью на устройстве: серверы, подписки и правила никуда не отправляются."
                ),
                SettingsGuideItem(
                    title = "Вход через Google (Cloud Firestore)",
                    description = "Включает синхронизацию серверов, подписок и правил в вашем личном облаке, чтобы переносить всё между телефонами."
                ),
                SettingsGuideItem(
                    title = "Перенести локальные данные в облако",
                    description = "Появляется после входа в аккаунт, если до этого вы уже добавляли серверы локально — одним нажатием загружает их в облако."
                ),
                SettingsGuideItem(
                    title = "Очистить данные",
                    description = "Полностью удаляет серверы, подписки и правила на устройстве или в облаке. Перед очисткой лучше сохранить ZIP-бэкап."
                )
            )
        ),
        SettingsGuideChapter(
            id = "hwid",
            title = "Отправка HWID",
            summary = "Передача идентификатора устройства (x-hwid) и User-Agent при обновлении подписок",
            icon = GuideChapterIcon.HWID,
            targetSection = SettingsSection.HWID,
            items = listOf(
                SettingsGuideItem(
                    title = "Отправлять HWID в подписках",
                    description = "Включайте только если ваш провайдер ограничивает число устройств и требует заголовок x-hwid. Если подписка и так работает — оставьте выкл."
                ),
                SettingsGuideItem(
                    title = "Значение x-hwid и перегенерация",
                    description = "Случайный сбрасываемый идентификатор приложения (не IMEI и не MAC). Можно скопировать, вписать свой или сгенерировать новый."
                ),
                SettingsGuideItem(
                    title = "Модель, ОС, язык и User-Agent",
                    description = "Дополнительные заголовки x-device-model, x-ver-os, x-device-locale и User-Agent (Hasuap, Hiddify, Clash и др.) для совместимости с панелью подписок."
                )
            )
        ),
        SettingsGuideChapter(
            id = "backup",
            title = "Экспорт и резервное копирование",
            summary = "Сохранение серверов, подписок и настроек в файл или восстановление из бэкапа",
            icon = GuideChapterIcon.BACKUP,
            targetSection = SettingsSection.BACKUP,
            items = listOf(
                SettingsGuideItem(
                    title = "Полный ZIP-архив (рекомендуется)",
                    description = "Сохраняет все серверы, подписки, правила маршрутизации и настройки в один файл для переноса или восстановления."
                ),
                SettingsGuideItem(
                    title = "sing-box JSON",
                    description = "Выгружает итоговый конфиг ядра sing-box в формате JSON — удобно для отладки или запуска в другом клиенте."
                ),
                SettingsGuideItem(
                    title = "Список URI / URI Base64 (.txt)",
                    description = "Экспортирует ссылки vless://, trojan:// и др. в обычном виде или закодированными в Base64."
                ),
                SettingsGuideItem(
                    title = "Импорт / Восстановление из файла",
                    description = "При импорте с уже добавленными серверами предложит «Добавить к текущим» (объединить) или «Заменить сервера»."
                )
            )
        ),
        SettingsGuideChapter(
            id = "appearance",
            title = "Внешний вид",
            summary = "Язык, тема, цвета Material You, ширина боковых отступов и масштаб интерфейса",
            icon = GuideChapterIcon.APPEARANCE,
            targetSection = SettingsSection.INTERFACE,
            items = listOf(
                SettingsGuideItem(
                    title = "Язык интерфейса",
                    description = "Мгновенное переключение всего приложения между русским и английским языками."
                ),
                SettingsGuideItem(
                    title = "Тема оформления",
                    description = "Системная (подстраивается под Android), Светлая или Тёмная (удобно ночью и для экранов AMOLED)."
                ),
                SettingsGuideItem(
                    title = "Динамические цвета Material You",
                    description = "На Android 12 и новее подбирает палитру кнопок и карточек под цвета ваших обоев."
                ),
                SettingsGuideItem(
                    title = "Кастомизация интерфейса (отступы и масштаб)",
                    description = "Позволяет отдельно настроить ширину боковых отступов (4–32 dp) и общий размер интерфейса (85–120%) с живым предпросмотром."
                )
            )
        ),
        SettingsGuideChapter(
            id = "presets",
            title = "Пресеты обхода блокировок",
            summary = "Готовые настройки TLS, WARP и маршрутизации в одно нажатие",
            icon = GuideChapterIcon.PRESETS,
            targetSection = SettingsSection.PRESETS,
            items = listOf(
                SettingsGuideItem(
                    title = "Сбалансированный (по умолчанию)",
                    description = "Оптимальная скорость, локальная сеть и регион идут напрямую, включена блокировка рекламы и маскировка uTLS Chrome."
                ),
                SettingsGuideItem(
                    title = "Анти-DPI Максимум",
                    description = "Включает TLS Fragment (tlshello), Record Fragment, Mixed-Case SNI, Padding и блокировку QUIC против жёсткой фильтрации провайдера."
                ),
                SettingsGuideItem(
                    title = "WARP Цепочка",
                    description = "Пускает трафик по цепочке Прокси → Cloudflare WARP с маскирующими пакетами m4 и фрагментацией TLS — полезно при бане IP сервера."
                ),
                SettingsGuideItem(
                    title = "Умный региональный",
                    description = "Местные сайты и банки открываются напрямую, а зарубежные автоматически выбираются через лучший узел (UrlTest)."
                ),
                SettingsGuideItem(
                    title = "Полный туннель",
                    description = "Весь трафик устройства (кроме локальной сети Wi-Fi) идёт через выбранный прокси без региональных исключений."
                )
            )
        ),
        SettingsGuideChapter(
            id = "tls",
            title = "TLS-трюки",
            summary = "Маскировка защищённого рукопожатия от систем глубокого анализа трафика (DPI)",
            icon = GuideChapterIcon.TLS,
            targetSection = SettingsSection.TLS_TRICKS,
            items = listOf(
                SettingsGuideItem(
                    title = "TLS Fragment и Record Fragmentation",
                    description = "Дробит первый пакет рукопожатия (ClientHello) или TLS-записи на мелкие фрагменты с паузами, чтобы DPI не увидел имя сайта."
                ),
                SettingsGuideItem(
                    title = "Mixed-Case SNI и TLS Padding",
                    description = "Случайно меняет регистр букв в домене (ExAmPlE.cOm) и добавляет случайный размер пакета против сигнатур блокировщиков."
                ),
                SettingsGuideItem(
                    title = "uTLS Fingerprint и ALPN",
                    description = "Подменяет отпечаток подключения под обычный браузер (chrome, firefox, safari и др.) — по умолчанию лучше оставить chrome."
                ),
                SettingsGuideItem(
                    title = "Encrypted Client Hello (ECH)",
                    description = "Шифрует домен (SNI) внутри TLS-рукопожатия. Включайте, если ваш сервер или домен поддерживают ECH."
                ),
                SettingsGuideItem(
                    title = "Allow Insecure",
                    description = "Отключает проверку TLS-сертификата. Держите выключенным, если только не используете свой тестовый сервер без валидного сертификата."
                ),
                SettingsGuideItem(
                    title = "Multiplex (Mux) и TCP Brutal",
                    description = "Mux объединяет несколько TCP-потоков в одном соединении (ускоряет открытие страниц); TCP Brutal работает только на серверах с поддержкой Brutal."
                )
            )
        ),
        SettingsGuideChapter(
            id = "warp",
            title = "Cloudflare WARP",
            summary = "Бесплатный WireGuard-туннель Cloudflare напрямую или в цепочке с вашим сервером",
            icon = GuideChapterIcon.WARP,
            targetSection = SettingsSection.WARP,
            items = listOf(
                SettingsGuideItem(
                    title = "Режимы маршрутизации WARP",
                    description = "Прямой WARP — без внешнего прокси; WARP → Прокси — обходит блокировку IP вашего сервера провайдером; Прокси → WARP — меняет выходной IP для сайтов (убирает капчи и геоблоки); WARP-in-WARP — двойной туннель."
                ),
                SettingsGuideItem(
                    title = "Автогенерация WARP и Сканер Endpoint-ов",
                    description = "Одним нажатием создаёт бесплатные ключи в Cloudflare и подбирает ближайший рабочий адрес с минимальным пингом."
                ),
                SettingsGuideItem(
                    title = "Noise / AmneziaWG-пакеты",
                    description = "Отправляет маскирующие UDP-пакеты перед стартом WireGuard (профили m1–m6, чаще всего m4), чтобы провайдер не блокировал сам протокол WARP."
                ),
                SettingsGuideItem(
                    title = "Сохранить WARP как отдельный сервер",
                    description = "Добавляет настроенный WARP в общий список серверов наряду с другими вашими профилями."
                )
            )
        ),
        SettingsGuideChapter(
            id = "auto_select",
            title = "Правила автовыбора и пинга",
            summary = "Автоподбор под сервисы, разница двух интервалов пинга и порогов переключения",
            icon = GuideChapterIcon.AUTO_SELECT,
            targetSection = SettingsSection.AUTO_SELECT,
            items = listOf(
                SettingsGuideItem(
                    title = "Автовыбор под сервис",
                    description = "Проверяет доступность конкретного сайта (YouTube, Gemini, ChatGPT, Discord или своего URL) без геоблока и выбирает только реально рабочие для него серверы."
                ),
                SettingsGuideItem(
                    title = "Автотест ядра внутри VPN (сек) vs Фоновый автопинг (мин)",
                    description = "Автотест ядра (сек) работает только при включённом VPN — сам sing-box проверяет узлы внутри туннеля для переключения. Фоновый автопинг (мин) обновляет цифры задержки в списке серверов даже при выключенном VPN."
                ),
                SettingsGuideItem(
                    title = "Порог переключения UrlTest vs Порог Fallback (мс)",
                    description = "UrlTest (по умолч. 50 мс) — для режима «Самый быстрый»: сменит узел, если другой быстрее минимум на это значение. Fallback (по умолч. 300 мс) — для режима «Автовыбор»: держит первый основной узел и переключается на запасной только при сбое или сильной просадке."
                ),
                SettingsGuideItem(
                    title = "Макс. допустимый пинг",
                    description = "Отсекает слишком медленные серверы с задержкой выше указанной (0 = без ограничений)."
                ),
                SettingsGuideItem(
                    title = "Реальная URLTest-проверка через прокси (Hiddify)",
                    description = "Включает сквозной HTTP-запрос generate_204 через сам прокси-узел (с быстрым TCP-отсевом мёртвых адресов), а при работе VPN подтягивает живые задержки и переключения групп прямо из ядра."
                ),
                SettingsGuideItem(
                    title = "Свежесть пинга (TTL), anti-flap и фильтр шума",
                    description = "Если пинг устарел дольше TTL (по умолчанию 5 мин), подключение само освежает замеры. Anti-flap добавляет затухающий штраф недавно упавшим узлам, а фильтр шума скрывает строки подписки (info, трафик) и localhost."
                ),
                SettingsGuideItem(
                    title = "Три стратегии: Hiddify, По скорости и Меньше переключений",
                    description = "«Hiddify» — баланс (порог 50 мс, 300с). «По скорости» — скачивает тестовый фрагмент через каждый сервер и выбирает узел с максимальной реальной скоростью интернета в Мбит/с (при отсутствии замера временно опирается на пинг; TTL 2 мин, 120с). «Меньше переключений» — удерживает стабильный рабочий сервер без лишних прыжков (порог 250 мс, 600с, TTL 15 мин, не рвёт сокеты)."
                ),
                SettingsGuideItem(
                    title = "Приоритеты, регионы и исключения",
                    description = "Приоритет избранных со звёздочкой, сортировка резерва по пингу, сброс зависших сокетов при смене, приоритет тегов (NL, DE) и свои слова исключения."
                )
            )
        ),
        SettingsGuideChapter(
            id = "stealth",
            title = "Режим, защита и скрытность",
            summary = "TUN или Proxy, автовосстановление при обрывах, защита от закрытия Android и маскировка",
            icon = GuideChapterIcon.STEALTH,
            targetSection = SettingsSection.STEALTH_KEEPALIVE,
            items = listOf(
                SettingsGuideItem(
                    title = "Режим подключения: TUN или Proxy",
                    description = "TUN — системный VPN для всего устройства со значком ключа. Proxy — только локальный HTTP/SOCKS5-прокси на выбранном порту (без VPN и без значка ключа); можно включить раздачу в Wi-Fi (LAN)."
                ),
                SettingsGuideItem(
                    title = "Автодетект обрыва связи (без Root)",
                    description = "Проверяет прохождение трафика каждые 15–60 сек, сбрасывает зависшие соединения и при включении «Автопереподключения» сам перезапускает или меняет узел."
                ),
                SettingsGuideItem(
                    title = "Защита от выгрузки из памяти (без Root)",
                    description = "Отключение оптимизации батареи («Не ограничивать»), мягкий лимит памяти ядра (anti-OOM), сохранение службы при смахивании и WakeLock (не даёт CPU уснуть)."
                ),
                SettingsGuideItem(
                    title = "Скрытие подключений (без Root)",
                    description = "Скрытие окна из недавних приложений, запрет скриншотов (FLAG_SECURE), тихое нейтральное уведомление и быстрый переход к системному каналу уведомлений."
                ),
                SettingsGuideItem(
                    title = "Root-инструменты (опционально)",
                    description = "Только при наличии su: системный HTTP-прокси в режиме Proxy без значка VPN, скрытие иконки ключа, белый список Doze, снятие ограничений AppOps и приоритет oom_score_adj = -900."
                )
            )
        ),
        SettingsGuideChapter(
            id = "core_network",
            title = "Ядро, DNS и TUN",
            summary = "Выбор движка (sing-box / Xray-core), DoH-серверы, FakeIP, MTU, стек TUN и IPv6",
            icon = GuideChapterIcon.CORE_NETWORK,
            targetSection = SettingsSection.CORE_NETWORK,
            items = listOf(
                SettingsGuideItem(
                    title = "Движок ядра (Авто / Xray-core / sing-box)",
                    description = "«Авто» запускает Xray-core для xHTTP/SplitHTTP, а остальные протоколы ведёт через sing-box. «Только sing-box» экономит оперативную память."
                ),
                SettingsGuideItem(
                    title = "Удалённый и Прямой DNS",
                    description = "Удалённый (по умолч. Cloudflare DoH) шифрует запросы внутри VPN. Прямой используется для сайтов в обходе без VPN."
                ),
                SettingsGuideItem(
                    title = "FakeIP DNS",
                    description = "Ускоряет маршрутизацию по доменам через виртуальные адреса 198.18.0.0/15. Отключите, если локальным программам или играм нужен настоящий IP."
                ),
                SettingsGuideItem(
                    title = "MTU туннеля и Стек TUN",
                    description = "По умолчанию MTU 1400 и стек mixed. Если на мобильной сети зависают сайты — снизьте MTU до 1280; при сбоях прошивки попробуйте стек gvisor."
                ),
                SettingsGuideItem(
                    title = "Режим IPv6",
                    description = "disable (только IPv4) — самый стабильный вариант без зависаний и утечек у мобильных операторов."
                )
            )
        ),
        SettingsGuideChapter(
            id = "routing",
            title = "Правила маршрутизации и система",
            summary = "Что идёт через VPN, а что напрямую; блокировка рекламы и QUIC; Always-On и плитка",
            icon = GuideChapterIcon.ROUTING,
            targetSection = SettingsSection.ROUTING,
            items = listOf(
                SettingsGuideItem(
                    title = "Базовые правила",
                    description = "Обход LAN (доступ к роутеру в Wi-Fi), обход региональных доменов (код страны, напр. ru), блокировка рекламы, блокировка QUIC (UDP 443) и Глобальный прокси."
                ),
                SettingsGuideItem(
                    title = "Свои правила маршрутизации",
                    description = "Позволяют указать точный домен, подсеть CIDR или порт и выбрать действие: Прокси, Напрямую или Блок."
                ),
                SettingsGuideItem(
                    title = "Always-On VPN и Kill Switch",
                    description = "Системная настройка Android: автоподдержание туннеля и полная блокировка сети при разрыве VPN."
                ),
                SettingsGuideItem(
                    title = "Плитка в быстрых настройках",
                    description = "Добавляет кнопку включения Hasuap VPN прямо в верхнюю шторку Android."
                )
            )
        ),
        SettingsGuideChapter(
            id = "split_tunnel",
            title = "Проксируемые приложения",
            summary = "Выбор, какие программы работают через VPN, а какие идут напрямую",
            icon = GuideChapterIcon.SPLIT_TUNNEL,
            targetSection = SettingsSection.SPLIT_TUNNEL,
            items = listOf(
                SettingsGuideItem(
                    title = "Все / Исключить / Только выбранные",
                    description = "«Все» — весь телефон в VPN; «Исключить» — удобно убрать местные банки и навигатор; «Только выбранные» — VPN работает лишь для указанных приложений."
                ),
                SettingsGuideItem(
                    title = "Поиск, системные пакеты и ручной ввод",
                    description = "Можно искать приложения по названию, включить показ системных компонентов или добавить package ID вручную."
                )
            )
        ),
        SettingsGuideChapter(
            id = "diagnostics",
            title = "Диагностика и обновления",
            summary = "Живые логи, инспектор итогового конфига sing-box JSON и проверка обновлений",
            icon = GuideChapterIcon.DIAGNOSTICS,
            targetSection = SettingsSection.LOGS,
            items = listOf(
                SettingsGuideItem(
                    title = "Живые логи",
                    description = "Показывают события ядра в реальном времени с фильтрами (ALL, DEBUG, INFO, WARN, ERROR), паузой, поиском и экспортом в .log."
                ),
                SettingsGuideItem(
                    title = "Инспектор sing-box JSON",
                    description = "Отображает скомпилированный JSON-конфиг, количество узлов, правил маршрутизации и возможные предупреждения."
                ),
                SettingsGuideItem(
                    title = "Движок ядра и О проекте",
                    description = "Версии встроенных ядер libbox и Xray-core, лицензия GPL-3.0 и кнопка проверки новых релизов на GitHub."
                )
            )
        ),
        SettingsGuideChapter(
            id = "faq",
            title = "Частые вопросы и готовые решения",
            summary = "Быстрые советы при зависании сайтов, закрытии в фоне, геоблоках и работе банков",
            icon = GuideChapterIcon.FAQ,
            isFaq = true,
            items = listOf(
                SettingsGuideItem(
                    title = "VPN подключается, но сайты не открываются",
                    description = "В «Ядро, DNS и TUN» снизьте MTU до 1280 и выберите IPv6 = disable. Дополнительно включите TLS Fragment и блокировку QUIC (UDP 443)."
                ),
                SettingsGuideItem(
                    title = "YouTube, ChatGPT или Gemini не грузятся при хорошем пинге",
                    description = "На сервере геоблок. В «Правилах автовыбора» включите «Подбирать сервер под сервис» и нажмите «Подобрать и подключить сейчас», либо включите пресет «WARP Цепочка»."
                ),
                SettingsGuideItem(
                    title = "Не работают местные банки или Госуслуги с VPN",
                    description = "Выберите пресет «Умный региональный» или в разделе «Проксируемые приложения» включите режим «Исключить» и отметьте банки галочками."
                ),
                SettingsGuideItem(
                    title = "VPN закрывается в фоне через 10–20 минут",
                    description = "В «Режим, защита и скрытность» поставьте для батареи «Не ограничивать», включите anti-OOM, «Не закрывать при смахивании», «Автодетект обрыва» и при необходимости WakeLock."
                ),
                SettingsGuideItem(
                    title = "Как убрать значок ключа VPN вверху экрана?",
                    description = "Переключите режим с TUN на Proxy (если нужен только локальный прокси). При наличии Root-прав откройте блок Root в «Режим, защита и скрытность» и скройте значок VPN или включите системный HTTP-прокси."
                )
            )
        )
    )

    private val englishChapters = listOf(
        SettingsGuideChapter(
            id = "account",
            title = "Account & Cloud Sync",
            summary = "Local-only offline storage or optional cross-device sync via Google Sign-In",
            icon = GuideChapterIcon.ACCOUNT,
            targetSection = SettingsSection.ACCOUNT,
            items = listOf(
                SettingsGuideItem(
                    title = "Local Mode (No Account)",
                    description = "By default Hasuap keeps all servers, subscriptions, and routing rules strictly on your device."
                ),
                SettingsGuideItem(
                    title = "Google Sign-In (Cloud Firestore)",
                    description = "Enables private cloud sync across devices so your setup follows you when switching phones."
                ),
                SettingsGuideItem(
                    title = "Migrate Local Data to Cloud",
                    description = "Appears after signing in if you created profiles locally first — uploads them in one tap."
                ),
                SettingsGuideItem(
                    title = "Clear Data",
                    description = "Deletes all stored servers, subscriptions, and rules locally or from the cloud. Export a ZIP backup first."
                )
            )
        ),
        SettingsGuideChapter(
            id = "hwid",
            title = "Subscription HWID",
            summary = "Optional x-hwid and User-Agent headers when updating provider subscription links",
            icon = GuideChapterIcon.HWID,
            targetSection = SettingsSection.HWID,
            items = listOf(
                SettingsGuideItem(
                    title = "Send HWID on Subscriptions",
                    description = "Enable only if your provider enforces device limits using the x-hwid header. Leave off if subscriptions already update fine."
                ),
                SettingsGuideItem(
                    title = "x-hwid Value & Regenerate",
                    description = "Random resettable app ID (never reads IMEI, MAC, or hardware serials). Edit, copy, or regenerate anytime."
                ),
                SettingsGuideItem(
                    title = "Device Info, Locale & User-Agent",
                    description = "Optionally send OS/model, system language, and choose a User-Agent preset (Hasuap, Hiddify, Clash, etc.)."
                )
            )
        ),
        SettingsGuideChapter(
            id = "backup",
            title = "Export & Backup",
            summary = "Save full ZIP backups, sing-box JSON, URI lists, or restore from file",
            icon = GuideChapterIcon.BACKUP,
            targetSection = SettingsSection.BACKUP,
            items = listOf(
                SettingsGuideItem(
                    title = "Full ZIP Archive (Recommended)",
                    description = "Backs up everything at once: servers, subscriptions, routing rules, and settings."
                ),
                SettingsGuideItem(
                    title = "sing-box JSON & URI Lists",
                    description = "Export compiled sing-box JSON or plain/Base64 share links (.txt) using Android SAF without storage permissions."
                ),
                SettingsGuideItem(
                    title = "Import / Restore from File",
                    description = "When servers already exist, lets you choose between merging new profiles or replacing the current list."
                )
            )
        ),
        SettingsGuideChapter(
            id = "appearance",
            title = "Appearance",
            summary = "Language, theme mode, Material You colors, side margin width, and UI scale",
            icon = GuideChapterIcon.APPEARANCE,
            targetSection = SettingsSection.INTERFACE,
            items = listOf(
                SettingsGuideItem(
                    title = "Language",
                    description = "Instant switch between Russian and English across the entire app."
                ),
                SettingsGuideItem(
                    title = "Theme Mode & Dynamic Color",
                    description = "Choose System, Light, or Dark theme, and toggle Material You wallpaper colors on Android 12+."
                ),
                SettingsGuideItem(
                    title = "Interface Customization (Margins & Scale)",
                    description = "Adjust horizontal side margin width (4–32 dp) and overall UI size (85–120%) with a live layout preview."
                )
            )
        ),
        SettingsGuideChapter(
            id = "presets",
            title = "Bypass Presets",
            summary = "One-tap profiles configuring TLS tricks, WARP, and routing rules together",
            icon = GuideChapterIcon.PRESETS,
            targetSection = SettingsSection.PRESETS,
            items = listOf(
                SettingsGuideItem(
                    title = "Balanced (Default)",
                    description = "Great everyday speed, bypasses LAN and local region, blocks ads, and uses Chrome uTLS."
                ),
                SettingsGuideItem(
                    title = "Anti-DPI Maximum",
                    description = "Enables TLS Fragment, Record Fragment, Mixed-Case SNI, Padding, and blocks QUIC against aggressive DPI."
                ),
                SettingsGuideItem(
                    title = "WARP Chain",
                    description = "Routes Proxy → Cloudflare WARP with m4 noise packets and TLS Fragment — great when server IPs are flagged."
                ),
                SettingsGuideItem(
                    title = "Smart Regional & Global Tunnel",
                    description = "Smart Regional keeps local sites direct and proxies foreign traffic via UrlTest; Global Tunnel sends all non-LAN traffic through the proxy."
                )
            )
        ),
        SettingsGuideChapter(
            id = "tls",
            title = "TLS Tricks",
            summary = "ClientHello fragmentation, uTLS browser fingerprints, ECH, Mux, and TCP Brutal",
            icon = GuideChapterIcon.TLS,
            targetSection = SettingsSection.TLS_TRICKS,
            items = listOf(
                SettingsGuideItem(
                    title = "TLS Fragment & Record Fragmentation",
                    description = "Splits initial TLS ClientHello packets or records into small timed chunks so DPI cannot inspect SNI."
                ),
                SettingsGuideItem(
                    title = "Mixed-Case SNI & TLS Padding",
                    description = "Randomizes domain casing (ExAmPlE.cOm) and pads ClientHello size to evade DPI signatures."
                ),
                SettingsGuideItem(
                    title = "uTLS Fingerprint, ALPN & ECH",
                    description = "Mimics real browsers (chrome recommended), sets ALPN, and optionally enables Encrypted Client Hello (ECH)."
                ),
                SettingsGuideItem(
                    title = "Allow Insecure, Mux & TCP Brutal",
                    description = "Keep Allow Insecure off unless testing self-signed servers. Enable Mux to reuse TCP streams; enable Brutal only if your server supports it."
                )
            )
        ),
        SettingsGuideChapter(
            id = "warp",
            title = "Cloudflare WARP",
            summary = "Built-in WireGuard WARP tunnel, chaining modes, endpoint scanner, and AmneziaWG noise",
            icon = GuideChapterIcon.WARP,
            targetSection = SettingsSection.WARP,
            items = listOf(
                SettingsGuideItem(
                    title = "Routing Modes",
                    description = "Direct WARP runs standalone; WARP → Proxy hides your proxy server IP from your ISP; Proxy → WARP hides your proxy IP from destination sites; WARP-in-WARP chains two hops."
                ),
                SettingsGuideItem(
                    title = "Auto-Register & Endpoint Scanner",
                    description = "Registers free Cloudflare WARP keys in one tap and scans for the lowest-ping endpoint."
                ),
                SettingsGuideItem(
                    title = "Noise / AmneziaWG Packets",
                    description = "Sends dummy UDP packets (m1–m6, commonly m4) before the WireGuard handshake to bypass UDP/WireGuard blocking."
                )
            )
        ),
        SettingsGuideChapter(
            id = "auto_select",
            title = "Auto-Select & Ping Rules",
            summary = "Service-aware picking, the two ping intervals, and UrlTest vs Fallback thresholds",
            icon = GuideChapterIcon.AUTO_SELECT,
            targetSection = SettingsSection.AUTO_SELECT,
            items = listOf(
                SettingsGuideItem(
                    title = "Service-Targeted Auto-Select",
                    description = "Checks real reachability for YouTube, Gemini, ChatGPT, Discord, or any custom URL and keeps only unblocked servers in the pool."
                ),
                SettingsGuideItem(
                    title = "In-VPN Core Auto-Test (sec) vs Background Ping (min)",
                    description = "In-VPN Auto-Test (sec) runs only while connected so sing-box switches nodes on the fly. Background Ping (min) refreshes latency numbers in your server list even when VPN is off."
                ),
                SettingsGuideItem(
                    title = "UrlTest Tolerance vs Fallback Tolerance (ms)",
                    description = "UrlTest (default 50 ms) applies to Fastest mode and switches when another node is faster by at least that margin. Fallback (default 300 ms) keeps your primary node steady unless it fails or latency spikes."
                ),
                SettingsGuideItem(
                    title = "Real Proxy URLTest (Hiddify Strategy)",
                    description = "Runs an end-to-end HTTP generate_204 probe through each proxy node (after a fast TCP pre-filter) and syncs live sing-box urltest/fallback switches without restarting the tunnel."
                ),
                SettingsGuideItem(
                    title = "Ping Freshness TTL, Anti-Flap & Noise Filter",
                    description = "Re-probes automatically when cached pings exceed TTL (5m default), applies a decaying penalty to recently dropped/failed nodes, and auto-skips subscription info banners."
                ),
                SettingsGuideItem(
                    title = "Three Strategies: Hiddify, Max Speed & Fewer Switches",
                    description = "«Hiddify» balances speed and stability (50 ms, 300s). «Max Speed» downloads a bounded test payload through each server to pick the highest real internet Mbps throughput (falling back to latency until speed data exists; 2m TTL, 120s). «Fewer Switches» holds a healthy node steady with wide hysteresis (250 ms, 600s, 15m TTL) for uninterrupted sessions."
                ),
                SettingsGuideItem(
                    title = "Max Ping, Priorities & Exclusions",
                    description = "Filter slow nodes, prioritize starred favorites, sort fallbacks by ping, reset sockets on switch, prefer region tags (NL, DE), and exclude custom keywords."
                )
            )
        ),
        SettingsGuideChapter(
            id = "stealth",
            title = "Mode, Keep-Alive & Stealth",
            summary = "TUN vs Proxy mode, drop watchdog, anti-kill protection, stealth, and Root tools",
            icon = GuideChapterIcon.STEALTH,
            targetSection = SettingsSection.STEALTH_KEEPALIVE,
            items = listOf(
                SettingsGuideItem(
                    title = "TUN vs Proxy Mode",
                    description = "TUN routes all device traffic through Android VPN. Proxy runs only a local HTTP/SOCKS5 server (no VPN key icon) with optional LAN sharing."
                ),
                SettingsGuideItem(
                    title = "Drop Auto-Detection (No Root)",
                    description = "Checks tunnel health every 15–60s, resets stalled sockets, and auto-reconnects or switches nodes if enabled."
                ),
                SettingsGuideItem(
                    title = "Anti-Kill / Memory Keep-Alive (No Root)",
                    description = "Exempt battery optimization, enable soft core memory limit (anti-OOM), keep alive on swipe, and optional WakeLock."
                ),
                SettingsGuideItem(
                    title = "Stealth Controls & Optional Root Tools",
                    description = "Hide from recents, block screenshots (FLAG_SECURE), silent discreet notification; optional Root tools add global Proxy mode, VPN icon hiding, Doze whitelist, and OOM -900."
                )
            )
        ),
        SettingsGuideChapter(
            id = "core_network",
            title = "Core, DNS & TUN",
            summary = "sing-box / Xray-core selection, DoH servers, FakeIP, MTU, TUN stack, and IPv6",
            icon = GuideChapterIcon.CORE_NETWORK,
            targetSection = SettingsSection.CORE_NETWORK,
            items = listOf(
                SettingsGuideItem(
                    title = "Proxy Core Engine (Auto / Xray-core / sing-box)",
                    description = "Auto runs Xray-core for xHTTP/SplitHTTP nodes and sing-box for everything else. sing-box-only saves RAM."
                ),
                SettingsGuideItem(
                    title = "Remote DNS, Direct DNS & FakeIP",
                    description = "Remote DoH protects queries inside VPN; Direct DNS resolves bypassed domains. Turn FakeIP off if local apps or games need real IPs."
                ),
                SettingsGuideItem(
                    title = "MTU, TUN Stack & IPv6",
                    description = "Default MTU 1400 and mixed stack. Lower MTU to 1280 if pages stall on mobile data; keep IPv6 disabled for maximum carrier stability."
                )
            )
        ),
        SettingsGuideChapter(
            id = "routing",
            title = "Routing & System Integration",
            summary = "Quick bypass toggles, custom domain/IP rules, Always-On VPN, and Quick Settings tile",
            icon = GuideChapterIcon.ROUTING,
            targetSection = SettingsSection.ROUTING,
            items = listOf(
                SettingsGuideItem(
                    title = "Quick Flags & Custom Rules",
                    description = "Bypass LAN and regional domains, block ads and QUIC (UDP 443), or force Global Proxy. Add custom domain/CIDR/port rules as Proxy, Direct, or Block."
                ),
                SettingsGuideItem(
                    title = "Always-On VPN, Kill Switch & QS Tile",
                    description = "Open Android VPN settings for Always-On / Kill Switch, or add a Hasuap toggle tile to the Quick Settings shade."
                )
            )
        ),
        SettingsGuideChapter(
            id = "split_tunnel",
            title = "Proxied Apps (Split Tunneling)",
            summary = "Choose whether all apps, excluded apps, or only selected apps use VPN",
            icon = GuideChapterIcon.SPLIT_TUNNEL,
            targetSection = SettingsSection.SPLIT_TUNNEL,
            items = listOf(
                SettingsGuideItem(
                    title = "All / Bypass / Only Selected",
                    description = "Bypass lets local banking apps skip VPN; Only Selected tunnels just chosen apps while everything else goes direct."
                ),
                SettingsGuideItem(
                    title = "Search, System Apps & Manual Package ID",
                    description = "Search installed apps, reveal system packages, or enter any package ID manually."
                )
            )
        ),
        SettingsGuideChapter(
            id = "diagnostics",
            title = "Diagnostics & Updates",
            summary = "Live logs, sing-box JSON inspector, core info, and GitHub release checks",
            icon = GuideChapterIcon.DIAGNOSTICS,
            targetSection = SettingsSection.LOGS,
            items = listOf(
                SettingsGuideItem(
                    title = "Live Logs & JSON Inspector",
                    description = "Filter real-time engine logs, pause/export .log files, and inspect the compiled sing-box JSON config and warnings."
                ),
                SettingsGuideItem(
                    title = "Core Engine & About",
                    description = "Check embedded libbox and Xray-core versions and scan GitHub releases for app updates."
                )
            )
        ),
        SettingsGuideChapter(
            id = "faq",
            title = "FAQ & Troubleshooting",
            summary = "Quick fixes for stalled pages, background kills, geoblocks, and banking apps",
            icon = GuideChapterIcon.FAQ,
            isFaq = true,
            items = listOf(
                SettingsGuideItem(
                    title = "VPN connects, but websites never load",
                    description = "In Core, DNS & TUN lower MTU to 1280 and set IPv6 to disable. Also try enabling TLS Fragment and Block QUIC (UDP 443)."
                ),
                SettingsGuideItem(
                    title = "YouTube, ChatGPT, or Gemini fail despite fast ping",
                    description = "Your server IP is geoblocked. In Auto-Select Rules enable Service-Targeted Auto-Select and tap Pick & connect now, or switch to the WARP Chain preset."
                ),
                SettingsGuideItem(
                    title = "Local banking apps fail while VPN is active",
                    description = "Use the Smart Regional preset or switch Proxied Apps to Bypass mode and check your banking apps."
                ),
                SettingsGuideItem(
                    title = "Android stops VPN after 10–20 minutes in background",
                    description = "In Mode, Keep-Alive & Stealth set Battery to Unrestricted, enable Anti-OOM, Keep alive on swipe, Drop Detection, and WakeLock if needed."
                )
            )
        )
    )
}
