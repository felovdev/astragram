# astraGram

Независимый Android-клиент Telegram на базе **exteraGram 13.2.2** (Telegram Android 12.x).

* Режимы **Classic / Liquid Glass / Material You** с тонкой настройкой стекла, преломления,
  размытия, палитры и форм.
* Раздел **astraGram** в настройках сразу под **exteraGram**: 107 функций в 13 категориях.
* Локальный ИИ: офлайн-перевод, суммаризация, семантический поиск, транскрибация с
  диаризацией, менеджер моделей.
* Безопасность: анти-фишинг, PIN-сейф с AES-256-GCM, ghost mode, профили приватности.
* Аккаунты: до 100, вход по токену бота, локальный Premium с бейджем для astraGram.
* Адаптивность: телефоны, планшеты, складные, поворот, многооконность.

## Быстрый старт

```bash
# исходники уже здесь; для сборки нужны JDK 17 + Android SDK/NDK
cat > API_KEYS <<'EOF'
APP_ID=...
APP_HASH=...
EOF
./gradlew :TMessagesProj:assembleAfatRelease
```

Подробно: [docs/BUILD.md](docs/BUILD.md).

## Документация

| Документ | О чём |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | архитектура, потоки данных, рендеринг, модели, ограничения протокола |
| [docs/PLAN.md](docs/PLAN.md) | этапы, критерии, риски |
| [docs/FEATURES.md](docs/FEATURES.md) | честная карта всех требований и статусов |
| [docs/CORE_SPEC.md](docs/CORE_SPEC.md) | API core-модулей |
| [docs/UPSTREAM_PATCHES.md](docs/UPSTREAM_PATCHES.md) | все правки exteraGram |
| [docs/TESTING.md](docs/TESTING.md) | 2612 проверок core + чек-лист |
| [docs/BUILD.md](docs/BUILD.md) | сборка, подпись, ключи |
| [docs/GITHUB_ACTIONS.md](docs/GITHUB_ACTIONS.md) | сборка APK в облаке, без нагрузки на ноутбук |

## Структура

```
TMessagesProj/src/main/java/com/astragram/
  core/       чистый Java 8: текст, ИИ, безопасность, задачи, аналитика, сеть, утилиты
  android/    SharedPreferences, Keystore, сейф, модели, сервисы, статистика
  appicons/   реестр иконок astraGram
  ui/         раздел настроек и инструменты
tests/astra/  тесты core (свой assert-раннер)
astra-tools/  генератор иконок, тесты, интеграционные проверки
```

## Лицензия и благодарности

Код основан на exteraGram и Telegram Android (GPLv3 + дополнительные условия
`ADDITIONAL_TERMS.md`). astraGram сохраняет лицензию и уважает оригинальных авторов.
Название и иконка astraGram не аффилированы с Telegram.

Канал: [@astra_gram](https://t.me/astra_gram)
