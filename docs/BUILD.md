# Сборка astraGram

## Требования

* JDK 17 (Temurin 17.0.x проверен).
* Android SDK: platform 37, build-tools 36.0.0, NDK 29.0.14206865, CMake 4.0.0+.
* Python 3 — только для генерации иконок (не для обычной сборки).
* `API_KEYS` в корне с `APP_ID`, `APP_HASH`, опционально `MAPS_V2_API`, ключи подписи
  (см. `.github`/README exteraGram). Без реальных ключей Telegram сборка не авторизуется.

## Команды

```bash
# 1. JDK
export JAVA_HOME=/path/to/jdk-17
export PATH="$JAVA_HOME/bin:$PATH"

# 2. Android SDK (пример)
export ANDROID_HOME=$HOME/Library/Android/sdk
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

# 3. Ключи
cat > API_KEYS <<'EOF'
APP_ID=12345
APP_HASH=0123456789abcdef0123456789abcdef
MAPS_V2_API=
SIGNING_KEY_STORE_PASSWORD=
SIGNING_KEY_ALIAS=
SIGNING_KEY_PASSWORD=
EOF

# 4. Сборка
./gradlew :TMessagesProj:assembleAfatRelease
# или debug:
./gradlew :TMessagesProj:assembleAfatDebug
```

APK появится в `TMessagesProj/build/outputs/apk/…`.

> На машине с 8 ГБ RAM нативная сборка Telegram перегружает систему. Рекомендуемый путь —
> GitHub Actions: [GITHUB_ACTIONS.md](GITHUB_ACTIONS.md).

## Иконки

Сгенерированные файлы уже в репозитории. Пересоздать после изменения палитры:

```bash
python3 astra-tools/generate_astra_icons.py
```

Скрипт пишет `res-appicons`, `AndroidManifest-astra.xml` и `AstraAppIcons.java`.
Он не требует `cwebp`/`rsvg-convert`, потому что исходники — vector drawables.

## Подпись

Релиз подписывается ключом из `config/exteraGram.jks` (путь upstream) и переменными
`API_KEYS`. Для форка создайте свой keystore и обновите `signingConfigs.release`.

## Что проверено в этом окружении

Android SDK/NDK здесь отсутствуют, поэтому APK не собирался. Проверены:

* компиляция всего `com.astragram.core` под `--release 8`;
* 9 паков unit-тестов core (~2500 проверок);
* статические интеграционные проверки (см. `TESTING.md`);
* синтаксис XML-ресурсов/манифеста иконок (Python XML parser).

Перед публикацией обязательно:

1. `./gradlew :TMessagesProj:assembleAfatDebug` на машине с SDK;
2. пройти по `docs/FEATURES.md` и вручную проверить статусы 🟡;
3. заменить placeholder-endpoint счётчика и URL моделей на реальные;
4. проверить смену иконки на чистой установке и при обновлении с exteraGram;
5. проверить бот-логин на тестовом боте (токен не хранится).
