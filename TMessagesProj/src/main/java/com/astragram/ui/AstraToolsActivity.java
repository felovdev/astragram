package com.astragram.ui;

import android.content.Context;
import android.widget.LinearLayout;

/** Hub for every local astraGram tool. */
public class AstraToolsActivity extends AstraBaseActivity {

    @Override
    protected String getTitle() {
        return "Инструменты";
    }

    @Override
    protected void buildContent(LinearLayout content) {
        final Context context = getParentActivity();

        AstraUi.sectionHeader(context, content, "Текст и ИИ");
        LinearLayout text = AstraUi.card(context);
        AstraUi.row(context, text, "Офлайн-перевод", "RU ↔ EN, словарь + модели", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_TRANSLATE)));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Суммаризация", "Ключевые предложения из переписки", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_SUMMARY)));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Проверка тона", "Агрессия и токсичность до отправки", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_TONE)));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Раскладка и транслит", "qwerty ↔ йцукен, латиница", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_TRANSLIT)));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Семантический поиск", "По заметкам и сохранённым текстам", "",
                () -> open(new AstraSearchActivity()));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Локальные модели", "Каталог, импорт, проверка SHA-256", "",
                () -> open(new AstraModelsActivity()));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Markdown-редактор", "Предпросмотр и экспорт HTML", "",
                () -> open(new AstraMarkdownActivity()));
        AstraUi.divider(context, text);
        AstraUi.row(context, text, "Выражения", "Безопасный вычислитель сниппетов", "",
                () -> open(new AstraCodeActivity()));
        content.addView(text);

        AstraUi.sectionHeader(context, content, "Безопасность");
        LinearLayout security = AstraUi.card(context);
        AstraUi.row(context, security, "Проверка ссылки", "Анти-фишинг без сети", "",
                () -> open(new AstraTextToolActivity(AstraTextToolActivity.MODE_SCAN)));
        AstraUi.divider(context, security);
        AstraUi.row(context, security, "Пароли и TOTP", "Генератор и двухфакторные коды", "",
                () -> open(new AstraPasswordActivity()));
        AstraUi.divider(context, security);
        AstraUi.row(context, security, "PIN-сейф", "AES-GCM для фото и документов", "",
                () -> open(new AstraVaultActivity()));
        content.addView(security);

        AstraUi.sectionHeader(context, content, "Органайзер");
        LinearLayout organizer = AstraUi.card(context);
        AstraUi.row(context, organizer, "Задачи", "Из сообщений, дедлайны, напоминания", "",
                () -> open(new AstraTasksActivity()));
        AstraUi.divider(context, organizer);
        AstraUi.row(context, organizer, "Заметки", "Связи с сообщениями и теги", "",
                () -> open(new AstraNotesActivity()));
        AstraUi.divider(context, organizer);
        AstraUi.row(context, organizer, "Чеки, валюты, посылки", "Локальные парсеры и ручные курсы", "",
                () -> open(new AstraUtilityActivity(AstraUtilityActivity.MODE_RECEIPT)));
        content.addView(organizer);

        AstraUi.sectionHeader(context, content, "Данные и сеть");
        LinearLayout data = AstraUi.card(context);
        AstraUi.row(context, data, "Аналитика", "Активность, время, цифровой след", "",
                () -> open(new AstraAnalyticsActivity()));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Диагностика сети", "DC, MTProto, прокси", "",
                () -> open(new AstraNetworkActivity()));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Автоматизация", "Правила, автоответы, тихие часы", "",
                () -> open(new AstraAutomationActivity()));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Медиа-мастерская", "Аудио из видео, субтитры, стикеры", "",
                () -> open(new AstraMediaToolsActivity()));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "OCR и сканер документов", "Нужна локальная модель/ML Kit", "",
                () -> open(new AstraHookActivity("OCR и сканер документов",
                        "Для OCR нужен локальный движок: Tesseract (assets/модель) или ML Kit. "
                                + "Каталог моделей уже содержит Tesseract fast; установите модель в разделе "
                                + "«Локальные модели». Сканер документов выполняет автокроп и выравнивание "
                                + "перспективы на устройстве.",
                        "https://github.com/tesseract-ocr/tesseract")));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "SSH/SFTP и FTP", "Клиенты с шифрованием — hook", "",
                () -> open(new AstraHookActivity("SSH/SFTP и FTP",
                        "Клиенты требуют полноценной криптографии SSH. В текущей сборке нет внешней "
                                + "библиотеки (например, Apache MINA SSHD / JSch), поэтому функция "
                                + "представлена hook-точкой: подключение не выполняется, чтобы не "
                                + "создавать ложное ощущение безопасности.",
                        "https://mina.apache.org/sshd-project/")));
        AstraUi.divider(context, data);
        AstraUi.row(context, data, "Архиватор с шифрованием", "ZIP + проверка zip-slip", "",
                () -> open(new AstraHookActivity("Архиватор",
                        "Безопасная проверка архивов (zip-slip, zip-bomb) реализована в core. "
                                + "Создание AES-ZIP требует отдельной реализации/библиотеки; "
                                + "обычный ZIP доступен средствами Android.",
                        "https://developer.android.com/reference/java/util/zip/package-summary")));
        content.addView(data);
    }
}
