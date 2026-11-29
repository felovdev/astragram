package com.astragram.core.feature;

/**
 * Machine-readable registry of every astraGram feature. The settings UI, feature search,
 * diagnostics and {@code docs/FEATURES.md} are driven by this enum, so a feature cannot be
 * "half-added": it always has a category, a default, and an honest maturity marker.
 */
public enum AstraFeature {

    // ── Внешний вид ────────────────────────────────────────────────────────────────────────────
    UI_MODE(Category.APPEARANCE, "ui.mode", "Режим интерфейса", "Interface mode",
            "Classic, Liquid Glass или Material You", "Classic, Liquid Glass or Material You", true, Maturity.READY),
    GLASS_BLUR(Category.APPEARANCE, "ui.glass.blur", "Размытие стекла", "Glass blur",
            "Радиус размытия стеклянных поверхностей (4–48 dp)", "Blur radius of glass surfaces (4–48 dp)", true, Maturity.READY),
    GLASS_REFRACTION(Category.APPEARANCE, "ui.glass.refraction", "Преломление", "Refraction",
            "Искажение фона под стеклом, AGSL на API 33+", "Background distortion under glass, AGSL on API 33+", true, Maturity.READY),
    GLASS_OPACITY(Category.APPEARANCE, "ui.glass.opacity", "Прозрачность стекла", "Glass opacity",
            "Плотность стеклянной подложки", "Density of the glass surface", true, Maturity.READY),
    GLASS_HIGHLIGHT(Category.APPEARANCE, "ui.glass.highlight", "Блики и границы", "Highlights & borders",
            "Интенсивность бликов и обводки", "Highlight and outline intensity", true, Maturity.READY),
    GLASS_INTENSITY(Category.APPEARANCE, "ui.glass.intensity", "Интенсивность эффекта", "Effect intensity",
            "Общая сила стеклянного слоя", "Overall glass layer strength", true, Maturity.READY),
    GLASS_PERFORMANCE(Category.APPEARANCE, "ui.glass.performance", "Производительность стекла", "Glass performance",
            "Профиль HIGH / BALANCED / SAVER", "HIGH / BALANCED / SAVER profile", true, Maturity.READY),
    M3_PALETTE(Category.APPEARANCE, "ui.m3.palette", "Палитра Material You", "Material You palette",
            "Динамические цвета из обоев или акцент", "Dynamic wallpaper colors or accent", true, Maturity.READY),
    M3_CONTRAST(Category.APPEARANCE, "ui.m3.contrast", "Контрастность M3", "M3 contrast",
            "Standard / Medium / High", "Standard / Medium / High", true, Maturity.READY),
    M3_SHAPES(Category.APPEARANCE, "ui.m3.shapes", "Формы M3", "M3 shapes",
            "Скругления компонентов в стиле Material 3", "Material 3 component shapes", true, Maturity.READY),
    UI_DENSITY(Category.APPEARANCE, "ui.density", "Плотность списков", "List density",
            "Компактные, обычные и просторные списки", "Compact, normal and comfortable lists", true, Maturity.READY),
    UI_CORNERS(Category.APPEARANCE, "ui.corners", "Скругления", "Corner radius",
            "Радиус секций, аватарок и карточек", "Radius of sections, avatars and cards", true, Maturity.READY),
    UI_SHADOWS(Category.APPEARANCE, "ui.shadows", "Тени и глубина", "Shadows & depth",
            "Выраженность теней интерфейса", "UI shadow strength", true, Maturity.READY),
    UI_PANELS(Category.APPEARANCE, "ui.panels", "Поведение панелей", "Panel behaviour",
            "Панели, шторки и вкладки", "Panels, sheets and tabs", true, Maturity.READY),
    RESPONSIVE_LAYOUT(Category.APPEARANCE, "ui.responsive", "Адаптивная вёрстка", "Responsive layout",
            "Планшеты, складные, многооконность и поворот", "Tablets, foldables, multi-window and rotation", true, Maturity.READY),
    APP_ICONS(Category.APPEARANCE, "ui.icons", "Иконки приложения", "App icons",
            "Белый кот и альтернативные варианты", "White cat and alternative variants", true, Maturity.READY),
    APP_ICON_BACKGROUND(Category.APPEARANCE, "ui.icons.background", "Фон иконки", "Icon background",
            "Цвет фона иконки приложения", "App icon background colour", true, Maturity.READY),

    // ── Аккаунты ───────────────────────────────────────────────────────────────────────────────
    UNLIMITED_ACCOUNTS(Category.ACCOUNTS, "accounts.unlimited", "Неограниченные аккаунты", "Unlimited accounts",
            "До 100 аккаунтов вместо 16", "Up to 100 accounts instead of 16", true, Maturity.READY),
    BOT_TOKEN_LOGIN(Category.ACCOUNTS, "accounts.bot_token", "Вход по токену бота", "Bot token login",
            "Авторизация через BotFather-токен", "Authorisation with a BotFather token", false, Maturity.READY),
    LOCAL_PREMIUM(Category.ACCOUNTS, "accounts.premium", "astraGram Premium", "astraGram Premium",
            "Локальный премиум-статус клиента", "Local client premium status", false, Maturity.READY),
    PREMIUM_BADGE(Category.ACCOUNTS, "accounts.premium.badge", "Бейдж Premium", "Premium badge",
            "Виден другим пользователям astraGram", "Visible to other astraGram users", false, Maturity.BETA),

    // ── ИИ и текст ─────────────────────────────────────────────────────────────────────────────
    OFFLINE_TRANSLATE(Category.AI, "ai.translate", "Офлайн-перевод", "Offline translation",
            "Выделенный текст и субтитры без сети", "Selected text and captions without network", true, Maturity.READY),
    OFFLINE_TRANSCRIBE(Category.AI, "ai.transcribe", "Транскрибация с диаризацией", "Transcription with diarization",
            "Речь в текст локально, с разделением говорящих", "Local speech-to-text with speaker separation", true, Maturity.BETA),
    CHAT_SUMMARIES(Category.AI, "ai.summary", "Суммаризация чатов", "Chat summaries",
            "Краткое содержание длинных переписок", "Condensed long conversations", true, Maturity.READY),
    SEMANTIC_SEARCH(Category.AI, "ai.search", "Семантический поиск", "Semantic search",
            "Поиск по смыслу на локальных эмбеддингах", "Meaning-based local embedding search", true, Maturity.READY),
    SMART_REPLIES(Category.AI, "ai.replies", "Умные ответы", "Smart replies",
            "Подсказки в стиле переписки", "Suggestions matching the conversation style", true, Maturity.READY),
    TONE_CHECK(Category.AI, "ai.tone", "Проверка тона", "Tone check",
            "Предупреждение до отправки резкого сообщения", "Warn before sending a harsh message", true, Maturity.READY),
    SLANG_DICTIONARY(Category.AI, "ai.slang", "Словарь сленга", "Slang dictionary",
            "Сленг, аббревиатуры и их расшифровка", "Slang, abbreviations and expansions", true, Maturity.READY),
    IDIOM_TRANSLATE(Category.AI, "ai.idioms", "Идиомы и контекст", "Idioms & context",
            "Перевод устойчивых выражений", "Translation of set expressions", true, Maturity.READY),
    TRANSLITERATION(Category.AI, "ai.translit", "Транслитерация", "Transliteration",
            "Латиница ↔ кириллица", "Latin ↔ Cyrillic", true, Maturity.READY),
    LAYOUT_AUTOCORRECT(Category.AI, "ai.layout", "Автоисправление раскладки", "Layout autocorrect",
            "Исправление текста, набранного не в той раскладке", "Fix text typed in the wrong layout", true, Maturity.READY),
    MODEL_MANAGER(Category.AI, "ai.models", "Локальные модели", "Local models",
            "Каталог, установка и проверка моделей", "Catalog, installation and verification", true, Maturity.READY),

    // ── Безопасность ───────────────────────────────────────────────────────────────────────────
    ANTIPHISHING(Category.SECURITY, "security.phishing", "Анти-фишинг", "Anti-phishing",
            "Локальная проверка ссылок", "Local link inspection", true, Maturity.READY),
    ATTACHMENT_SCANNER(Category.SECURITY, "security.files", "Сканер вложений", "Attachment scanner",
            "Эвристика опасных файлов", "Dangerous file heuristics", true, Maturity.READY),
    FILE_SANDBOX(Category.SECURITY, "security.sandbox", "Песочница файлов", "File sandbox",
            "Изолированное открытие вложений", "Isolated attachment opening", false, Maturity.BETA),
    ENCRYPTED_STORAGE(Category.SECURITY, "security.storage", "Шифрованное хранилище", "Encrypted storage",
            "AES-GCM для вложений и заметок", "AES-GCM for attachments and notes", true, Maturity.READY),
    PIN_VAULT(Category.SECURITY, "security.vault", "PIN-сейф", "PIN vault",
            "Отдельный сейф для фото и документов", "Separate vault for photos and documents", false, Maturity.READY),
    HIDE_FROM_GALLERY(Category.SECURITY, "security.gallery", "Скрытие из галереи", "Hide from gallery",
            "Медиа не попадает в галерею устройства", "Media stays out of device gallery", true, Maturity.READY),
    GHOST_MODE(Category.SECURITY, "security.ghost", "Режим призрака", "Ghost mode",
            "Не отправлять прочтения и статусы", "Do not send read receipts and typing", false, Maturity.READY),
    DELETED_MESSAGES(Category.SECURITY, "security.deleted", "Просмотр удалённых", "View deleted messages",
            "Локальный кэш удалённых сообщений", "Local cache of deleted messages", false, Maturity.BETA),
    SCREENSHOT_WATERMARK(Category.SECURITY, "security.watermark", "Водяной знак", "Screenshot watermark",
            "Метка на исходящих скриншотах", "Mark outgoing screenshots", false, Maturity.READY),
    SELFDESTRUCT_NOTES(Category.SECURITY, "security.selfdestruct", "Self-destruct заметок", "Self-destruct notes",
            "Удаление заметок по таймеру", "Delete notes on a timer", false, Maturity.READY),
    PERMISSION_AUDIT(Category.SECURITY, "security.audit", "Аудит разрешений", "Permission audit",
            "Отчёт о разрешениях приложения", "App permission report", true, Maturity.READY),
    CHAT_ACCESS_LOG(Category.SECURITY, "security.accesslog", "Журнал доступа к чатам", "Chat access log",
            "Кто и когда открывал чаты", "Who opened which chat and when", false, Maturity.READY),
    PANIC_MODE(Category.SECURITY, "security.panic", "Паника", "Panic mode",
            "Быстрая блокировка и очистка данных", "Quick lock and data wipe", false, Maturity.READY),
    PRIVACY_PROFILES(Category.SECURITY, "security.profiles", "Профили приватности", "Privacy profiles",
            "Работа, Личное, Ночь", "Work, Personal, Night", true, Maturity.READY),
    QUICK_PRIVACY_SWITCH(Category.SECURITY, "security.quickswitch", "Быстрое переключение политик", "Quick privacy switch",
            "Один переключатель для набора правил", "One switch for a set of rules", true, Maturity.READY),

    // ── Автоматизация и уведомления ────────────────────────────────────────────────────────────
    AUTO_REPLIES(Category.AUTOMATION, "auto.replies", "Автоответы", "Auto-replies",
            "Правила автоответов по расписанию", "Scheduled auto-reply rules", true, Maturity.READY),
    MACROS(Category.AUTOMATION, "auto.macros", "Макросы и цепочки", "Macros & chains",
            "Последовательности действий", "Action sequences", true, Maturity.READY),
    KEYWORD_TRIGGERS(Category.AUTOMATION, "auto.keywords", "Триггеры по словам", "Keyword triggers",
            "Реакция на ключевые слова", "React to keywords", true, Maturity.READY),
    NOTIFICATION_ROUTING(Category.AUTOMATION, "notify.routing", "Маршрутизация уведомлений", "Notification routing",
            "Правила звука, вибрации и каналов", "Sound, vibration and channel rules", true, Maturity.READY),
    QUIET_HOURS(Category.AUTOMATION, "notify.quiet", "Тихий час", "Quiet hours",
            "Исключения по контактам и словам", "Exceptions by contact and keyword", true, Maturity.READY),
    URGENCY_GROUPING(Category.AUTOMATION, "notify.urgency", "Группировка по срочности", "Urgency grouping",
            "Сортировка уведомлений по важности", "Sort notifications by importance", true, Maturity.READY),
    UNREAD_DIGEST(Category.AUTOMATION, "notify.digest", "Дайджест непрочитанного", "Unread digest",
            "Сводка по расписанию", "Scheduled unread summary", true, Maturity.READY),
    MORNING_BRIEFING(Category.AUTOMATION, "notify.briefing", "Утренний брифинг", "Morning briefing",
            "Чаты, задачи и напоминания на день", "Chats, tasks and reminders for the day", true, Maturity.READY),

    // ── Задачи и органайзер ────────────────────────────────────────────────────────────────────
    TASK_EXTRACTION(Category.TASKS, "tasks.extract", "Задачи из сообщений", "Tasks from messages",
            "Обещания и поручения становятся задачами", "Promises and requests become tasks", true, Maturity.READY),
    DATE_AMOUNT_ADDRESS(Category.TASKS, "tasks.entities", "Даты, суммы и адреса", "Dates, amounts and addresses",
            "Извлечение сущностей в календарь", "Extract entities into the calendar", true, Maturity.READY),
    CALENDAR_OVERLAY(Category.TASKS, "tasks.calendar", "Календарь-оверлей", "Calendar overlay",
            "Дедлайны из чатов", "Deadlines from chats", true, Maturity.READY),
    TIME_REMINDERS(Category.TASKS, "tasks.reminders", "Напоминания по времени", "Time reminders",
            "Оповещения в заданный момент", "Notify at a given moment", true, Maturity.READY),
    LOCATION_REMINDERS(Category.TASKS, "tasks.location", "Напоминания по месту", "Location reminders",
            "По контакту, адресу и геозоне", "By contact, address and geofence", true, Maturity.BETA),

    // ── Аналитика и данные ─────────────────────────────────────────────────────────────────────
    TIME_TRACKER(Category.ANALYTICS, "stats.time", "Тайм-трекер", "Time tracker",
            "Время по чатам и проектам", "Time per chat and project", true, Maturity.READY),
    CHAT_STATS(Category.ANALYTICS, "stats.chats", "Статистика общения", "Chat statistics",
            "Сообщения, ответы, активность", "Messages, replies, activity", true, Maturity.READY),
    ACTIVITY_HEATMAP(Category.ANALYTICS, "stats.heatmap", "Теплокарта активности", "Activity heatmap",
            "Активность по дням и часам", "Activity by day and hour", true, Maturity.READY),
    TOXICITY_ANALYSIS(Category.ANALYTICS, "stats.toxicity", "Анализ токсичности", "Toxicity analysis",
            "Конфликтность и агрессия в чатах", "Conflict and aggression in chats", true, Maturity.READY),
    SPAM_DETECTOR(Category.ANALYTICS, "stats.spam", "Детектор спама", "Spam detector",
            "Паттерны спама в группах", "Spam patterns in groups", true, Maturity.READY),
    AUTO_ARCHIVE(Category.ANALYTICS, "stats.autoarchive", "Автоархив", "Auto-archive",
            "Скрытие и архив по сценариям", "Hide and archive by scenario", true, Maturity.READY),
    CHAT_QUARANTINE(Category.ANALYTICS, "stats.quarantine", "Карантин чатов", "Chat quarantine",
            "Новые чаты до подтверждения", "New chats until confirmed", true, Maturity.READY),
    MEDIA_WHITELIST(Category.DATA, "data.autodownload", "Whitelist автоскачивания", "Download whitelist",
            "Где скачивать медиа автоматически", "Where to download media automatically", true, Maturity.READY),
    CACHE_POLICY(Category.DATA, "data.cache", "Кэш по чатам", "Per-chat cache",
            "Срок и размер кэша по чатам", "Cache TTL and size per chat", true, Maturity.READY),
    AUTO_CLEANUP(Category.DATA, "data.cleanup", "Автоочистка сообщений", "Auto-cleanup",
            "Локальные правила очистки", "Local cleanup rules", true, Maturity.READY),
    DIGITAL_FOOTPRINT(Category.DATA, "data.footprint", "Цифровой след", "Digital footprint",
            "Отчёт о локальных данных", "Report on local data", true, Maturity.READY),
    ENCRYPTED_EXPORT(Category.DATA, "data.export", "Шифрованный экспорт", "Encrypted export",
            "Экспорт по расписанию", "Scheduled export", true, Maturity.READY),
    MEDIA_DEDUP(Category.DATA, "data.dedup", "Поиск дубликатов", "Duplicate finder",
            "Дубли фото и видео", "Duplicate photos and videos", true, Maturity.READY),
    SETTINGS_AUDIT_LOG(Category.DATA, "data.settingslog", "Журнал настроек", "Settings change log",
            "История изменений настроек", "History of settings changes", true, Maturity.READY),

    // ── Медиа ──────────────────────────────────────────────────────────────────────────────────
    STICKER_MANAGER(Category.MEDIA, "media.stickers", "Менеджер стикеров", "Sticker manager",
            "Теги и организация стикеров", "Tags and sticker organisation", true, Maturity.READY),
    STICKER_PACK_BUILDER(Category.MEDIA, "media.stickerpack", "Конструктор стикерпаков", "Sticker pack builder",
            "Пак из фото и видео", "Pack from photos and videos", true, Maturity.BETA),
    GIF_EDITOR(Category.MEDIA, "media.gif", "Редактор GIF", "GIF editor",
            "Обрезка и оптимизация размера", "Trim and size optimisation", true, Maturity.BETA),
    MEDIA_CONVERTER(Category.MEDIA, "media.convert", "Фоновый конвертер", "Background converter",
            "Очередь конвертации медиа", "Media conversion queue", true, Maturity.READY),
    AUDIO_EXTRACTOR(Category.MEDIA, "media.audio", "Аудио из видео", "Audio from video",
            "Извлечение дорожки", "Extract the audio track", true, Maturity.READY),
    SUBTITLE_GENERATOR(Category.MEDIA, "media.subtitles", "Генератор субтитров", "Subtitle generator",
            "SRT/VTT из транскрибации", "SRT/VTT from transcription", true, Maturity.READY),

    // ── Аудио ──────────────────────────────────────────────────────────────────────────────────
    OFFLINE_TTS(Category.AUDIO, "audio.tts", "Офлайн-озвучка", "Offline TTS",
            "Системный или локальный TTS", "System or local TTS", true, Maturity.READY),
    VOICE_CLONING(Category.AUDIO, "audio.clone", "Клонирование голоса", "Voice cloning",
            "Локальный профиль голоса", "Local voice profile", false, Maturity.HOOK),
    NOISE_SUPPRESSOR(Category.AUDIO, "audio.noise", "Шумоподавитель", "Noise suppressor",
            "Голосовые и звонки", "Voice messages and calls", true, Maturity.READY),
    EQUALIZER(Category.AUDIO, "audio.equalizer", "Эквалайзер", "Equalizer",
            "Полосы и пресеты", "Bands and presets", true, Maturity.READY),
    VOLUME_NORMALIZATION(Category.AUDIO, "audio.normalize", "Нормализация громкости", "Volume normalisation",
            "Выравнивание уровня", "Loudness levelling", true, Maturity.READY),

    // ── Сеть ──────────────────────────────────────────────────────────────────────────────────
    CONNECTION_ANALYZER(Category.NETWORK, "net.analyzer", "Анализатор связи", "Connection analyzer",
            "Качество связи по логам", "Link quality from logs", true, Maturity.READY),
    NETWORK_LOG_VIEWER(Category.NETWORK, "net.logs", "Лог сетевых событий", "Network event log",
            "Просмотр событий MTProto", "MTProto event viewer", true, Maturity.READY),
    MTPROTO_DIAGNOSTICS(Category.NETWORK, "net.mtproto", "Диагностика MTProto", "MTProto diagnostics",
            "Проверка DC и соединения", "DC and connection checks", true, Maturity.READY),
    DC_PROXY_RULES(Category.NETWORK, "net.rules", "Правила DC/прокси", "DC/proxy rules",
            "Переключение по условиям", "Switch by conditions", true, Maturity.READY),
    PROXY_MANAGER(Category.NETWORK, "net.proxy", "Менеджер прокси", "Proxy manager",
            "Автопереключение прокси", "Proxy auto-switching", true, Maturity.READY),
    SPLIT_TUNNEL(Category.NETWORK, "net.split", "Split-tunnel", "Split tunnel",
            "Медиа и текст по разным маршрутам", "Separate media and text routes", true, Maturity.BETA),

    // ── Утилиты ───────────────────────────────────────────────────────────────────────────────
    PASSWORD_GENERATOR(Category.UTILITIES, "util.password", "Генератор паролей", "Password generator",
            "Пароли и пасфразы", "Passwords and passphrases", true, Maturity.READY),
    TOTP_MANAGER(Category.UTILITIES, "util.totp", "TOTP-коды", "TOTP codes",
            "Двухфакторные коды локально", "Two-factor codes locally", true, Maturity.READY),
    NOTES(Category.UTILITIES, "util.notes", "Заметки с backlinks", "Notes with backlinks",
            "Связи с сообщениями", "Links to messages", true, Maturity.READY),
    MARKDOWN_EDITOR(Category.UTILITIES, "util.markdown", "Markdown-редактор", "Markdown editor",
            "Редактор и экспорт", "Editor and export", true, Maturity.READY),
    CODE_EDITOR(Category.UTILITIES, "util.code", "Редактор кода", "Code editor",
            "Сниппеты с запуском", "Snippets with execution", true, Maturity.BETA),
    SSH_CLIENT(Category.UTILITIES, "util.ssh", "SSH/SFTP-клиент", "SSH/SFTP client",
            "Подключения к серверам", "Server connections", false, Maturity.HOOK),
    FTP_CLIENT(Category.UTILITIES, "util.ftp", "FTP-клиент", "FTP client",
            "Файловые серверы", "File servers", false, Maturity.HOOK),
    ARCHIVER(Category.UTILITIES, "util.archive", "Архиватор", "Archiver",
            "ZIP с шифрованием", "ZIP with encryption", true, Maturity.READY),
    OCR(Category.UTILITIES, "util.ocr", "OCR", "OCR",
            "Распознавание текста и поиск", "Text recognition and search", true, Maturity.BETA),
    DOCUMENT_SCANNER(Category.UTILITIES, "util.scanner", "Сканер документов", "Document scanner",
            "Автокроп и выравнивание", "Auto-crop and perspective", true, Maturity.BETA),
    RECEIPT_PARSER(Category.UTILITIES, "util.receipt", "Распознаватель чеков", "Receipt parser",
            "Суммы и позиции без сети", "Totals and items offline", true, Maturity.READY),
    CURRENCY_CONVERTER(Category.UTILITIES, "util.currency", "Конвертер валют", "Currency converter",
            "Ручные курсы", "Manual rates", true, Maturity.READY),
    EXPENSE_TRACKER(Category.UTILITIES, "util.expenses", "Учёт расходов", "Expense tracker",
            "Расходы из сообщений", "Expenses from messages", true, Maturity.READY),
    PARCEL_TRACKER(Category.UTILITIES, "util.parcels", "Трекер посылок", "Parcel tracker",
            "По номерам без API", "By tracking number, no API", true, Maturity.READY),

    // ── О клиенте ─────────────────────────────────────────────────────────────────────────────
    USER_COUNTER(Category.ABOUT, "about.users", "Счётчик пользователей", "User counter",
            "Сколько людей используют astraGram", "How many people use astraGram", true, Maturity.READY),
    CHANNEL_LINK(Category.ABOUT, "about.channel", "Официальный канал", "Official channel",
            "t.me/astra_gram", "t.me/astra_gram", true, Maturity.READY);

    public enum Category {
        APPEARANCE("Внешний вид", "Appearance"),
        ACCOUNTS("Аккаунты и Premium", "Accounts & Premium"),
        AI("ИИ и текст", "AI & text"),
        SECURITY("Безопасность и приватность", "Security & privacy"),
        AUTOMATION("Автоматизация", "Automation"),
        TASKS("Задачи и органайзер", "Tasks & organiser"),
        ANALYTICS("Аналитика", "Analytics"),
        DATA("Данные и кэш", "Data & cache"),
        MEDIA("Медиа", "Media"),
        AUDIO("Аудио и голос", "Audio & voice"),
        NETWORK("Сеть и диагностика", "Network & diagnostics"),
        UTILITIES("Инструменты", "Utilities"),
        ABOUT("О клиенте", "About");

        public final String titleRu;
        public final String titleEn;

        Category(String titleRu, String titleEn) {
            this.titleRu = titleRu;
            this.titleEn = titleEn;
        }

        public String title(boolean ru) {
            return ru ? titleRu : titleEn;
        }
    }

    public enum Maturity {
        /** Полноценная локальная реализация. */
        READY,
        /** Реализация есть, но зависит от модели/разрешений/устройства. */
        BETA,
        /** Реализован протокол/каркас и честный hook, требуется внешний компонент. */
        HOOK
    }

    public final Category category;
    public final String id;
    public final String titleRu;
    public final String titleEn;
    public final String summaryRu;
    public final String summaryEn;
    public final boolean enabledByDefault;
    public final Maturity maturity;

    AstraFeature(Category category, String id, String titleRu, String titleEn,
                 String summaryRu, String summaryEn, boolean enabledByDefault, Maturity maturity) {
        this.category = category;
        this.id = id;
        this.titleRu = titleRu;
        this.titleEn = titleEn;
        this.summaryRu = summaryRu;
        this.summaryEn = summaryEn;
        this.enabledByDefault = enabledByDefault;
        this.maturity = maturity;
    }

    public String title(boolean ru) {
        return ru ? titleRu : titleEn;
    }

    public String summary(boolean ru) {
        return ru ? summaryRu : summaryEn;
    }

    public static AstraFeature byId(String id) {
        if (id == null) {
            return null;
        }
        for (AstraFeature feature : values()) {
            if (feature.id.equals(id)) {
                return feature;
            }
        }
        return null;
    }

    public static int countByCategory(Category category) {
        int count = 0;
        for (AstraFeature feature : values()) {
            if (feature.category == category) {
                count++;
            }
        }
        return count;
    }
}
