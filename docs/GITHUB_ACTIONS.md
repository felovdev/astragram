# Сборка APK на GitHub Actions

Локальная сборка Telegram-клиента на 8 ГБ RAM перегружает ноутбук: NDK/Ninja запускает
много clang-процессов, а ограничения Gradle на них не действуют. Поэтому APK собирается
на GitHub-раннере (4 vCPU, 16 ГБ), а вы скачиваете готовый артефакт.

## 1. Создайте репозиторий

Создайте на GitHub **пустой** репозиторий (без README, без .gitignore), например
`astraGram`. Он может быть приватным.

## 2. Загрузите исходники

Репозиторий уже содержит коммит истории exteraGram, но он shallow. Проще отправить
одну чистую ветку с текущими файлами:

```bash
cd astraGram

# новая ветка без родительской истории; .gitignore исключит build/, API_KEYS, *.jks
git checkout --orphan astragram-export
git add -A
git commit -m "astraGram 1.0.0"

git remote add github https://github.com/ВАШ_ЛОГИН/astraGram.git
git push -u github astragram-export:main
```

Если GitHub отверг push из-за размера, проверьте, что не добавлены `build/`,
`TMessagesProj/build/`, `API_KEYS`, `local.properties`, `*.jks` — они должны быть
в `.gitignore`. Основной объём дают исходники, а не история.

Вернуться к исходной ветке:

```bash
git checkout main
```

## 3. Добавьте ключи Telegram (обязательно для входа)

Actions → **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Значение |
|---|---|
| `TELEGRAM_APP_ID` | ваш `api_id` с https://core.telegram.org/api/obtaining_api_id |
| `TELEGRAM_APP_HASH` | ваш `api_hash` |

Без них workflow соберёт APK с placeholder-ключами: приложение установится, но
авторизация в Telegram не пройдёт. Workflow выведет предупреждение.

## 4. Запустите сборку

Actions → **astraGram APK** → **Run workflow** → ветка `main` → **Run**.

* Сборка `Lite arm64` (debug-подпись), обычно 40–90 минут.
* Готовый файл: **Artifacts → astraGram-lite-arm64 → astraGram-lite-arm64.apk**.
* APK подписан временным ключом, сгенерированным в CI. Для публикации замените
  `keytool` в workflow на свой keystore и secrets.

## 5. Установка

1. Скачайте и распакуйте artifact (GitHub отдаёт zip).
2. Разрешите установку из неизвестных источников.
3. Установите `astraGram-lite-arm64.apk`.

Lite-вариант не содержит Python/plugin-hook exteraGram, но все функции astraGram
(раздел настроек, темы, иконки, ИИ, сейф, задачи, аналитика, утилиты) входят в него.

## Если нужен Full-вариант

Full добавляет Python-плагины и hook. Для него в workflow нужно:

* установить Python 3.11 (`actions/setup-python`);
* заменить задачу на `:TMessagesProj:assembleFullArm64Debug`;
* учесть, что сборка дольше и тяжелее (на CI это допустимо).

## Ограничения

* `APP_ID`/`APP_HASH` — ваши; не публикуйте их в коде.
* Артефакт хранится 30 дней.
* APK не подписан ключом Google Play; для магазина нужен собственный release-keystore.
* CI не запускает APK; проверка входа/иконок — вручную на устройстве.
