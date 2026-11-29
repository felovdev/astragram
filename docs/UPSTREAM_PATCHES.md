# Правки upstream exteraGram

Все изменения точечные. Новый код живёт в `com.astragram.*`; ниже — полный список
модифицированных файлов upstream с причиной и точкой входа.

## Сборка и брендинг

| Файл | Изменение |
|---|---|
| `gradle.properties` | `APP_PACKAGE=com.astragram.messenger` |
| `TMessagesProj/build.gradle` | подключён сгенерированный `AndroidManifest-astra.xml` (aliases иконок) |
| `res/values/extera.xml`, `res/values-ru/extera.xml` | `exteraAppName` → `astraGram` |
| `appicons/GeneratedAppIcons.java` | префикс component-ов `com.astragram.messenger.*` (следствие APP_PACKAGE) |
| `AndroidManifest-appicons.xml` | префикс aliases + `DefaultIcon` выключен, чтобы не было двух launcher-иконок |

## Иконки

| Файл | Изменение |
|---|---|
| `appicons/AppIconController.java` | слияние `GeneratedAppIcons` и `AstraAppIcons`; распознавание manifest-enabled astra-иконки; миграция без дублей при обновлении с exteraGram |

## Настройки

| Файл | Изменение |
|---|---|
| `ui/SettingsActivity.java` | строка `id=-2` («astraGram», иконка кота) сразу под строкой exteraGram; переход в `AstraSettingsActivity` |

## Аккаунты и протокол

| Файл | Изменение |
|---|---|
| `messenger/UserConfig.java` | `MAX_ACCOUNT_COUNT` 16 → 100 |
| `tgnet/TLRPC.java` | добавлен `TL_auth_importBotAuthorization` (`auth.importBotAuthorization#67a3ff2c`) |
| `messenger/MessagesController.java` | ghost mode: пропуск `readHistory` при `AstraRuntime.isGhostMode()`; `setTyping` возвращает false |
| `ui/ProfileActivity.java` | бейдж astraGram Premium в bio (маркер вырезается из копирования) |

## Инициализация и аналитика

| Файл | Изменение |
|---|---|
| `messenger/ApplicationLoader.java` | `AstraRuntime.load()`, `AstraInsights.install()`, `AstraAutomationService.install()` |
| `messenger/MessagesController.java` | см. ghost mode; observers аналитики подключаются через NotificationCenter, без правок горячего пути |

## Стекло

| Файл | Изменение |
|---|---|
| `utils/glass/GlassCaptureSourceCanvas.java` | радиусы blur 7dp/36dp умножаются на `AstraGlassTuning.blurScale()` — настройки astraGram влияют на upstream-стекло |

## Перевод

| Файл | Изменение |
|---|---|
| `translator/TranslationProviders.kt` | в список провайдеров добавлен `AstraOfflineTranslator` (последним, чтобы не сдвигать сохранённые индексы) |
| `translator/providers/AstraOfflineTranslator.java` | новый провайдер поверх `core.ai.TranslationRouter` |

## Ресурсы (новые)

```
TMessagesProj/src/main/AndroidManifest-astra.xml        27 activity-alias
TMessagesProj/src/main/res-appicons/values/…            цвета фонов
TMessagesProj/src/main/res-appicons/drawable/…          кот (3 варианта), monochrome, иконка настроек
TMessagesProj/src/main/res-appicons/mipmap-anydpi*/…    adaptive + legacy иконки
TMessagesProj/src/main/java/com/astragram/appicons/…    AstraAppIcons (реестр)
```

## Проверка отсутствия широких правок

```bash
git diff --stat
```

Все изменённые upstream-файлы перечислены выше; новых хуков в горячем пути сообщений нет,
кроме двух проверок `AstraRuntime.isGhostMode()` (volatile boolean) и observer-сервисов.
