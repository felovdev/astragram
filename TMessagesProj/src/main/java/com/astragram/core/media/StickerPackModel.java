package com.astragram.core.media;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Sticker pack model plus Telegram-side validation.
 *
 * <p>Limits used here (Telegram Bot API / sticker set rules):</p>
 * <ul>
 *   <li>static (.webp / .png): at most <b>120</b> stickers, up to 512 KB each;</li>
 *   <li>animated (.tgs): at most <b>50</b> stickers, up to 64 KB each;</li>
 *   <li>video (.webm): at most <b>50</b> stickers, up to 256 KB each.</li>
 * </ul>
 *
 * <p>A pack must be single-type: Telegram does not allow mixing static, animated and video
 * stickers in one set. Validation returns Russian user-facing messages and never throws; an
 * empty list means the pack is valid.</p>
 */
public final class StickerPackModel {

    public static final String TYPE_STATIC = "static";
    public static final String TYPE_ANIMATED = "animated";
    public static final String TYPE_VIDEO = "video";

    public static final int MAX_STATIC_ITEMS = 120;
    public static final int MAX_ANIMATED_ITEMS = 50;
    public static final int MAX_VIDEO_ITEMS = 50;

    public static final long MAX_STATIC_BYTES = 512L * 1024L;
    public static final long MAX_ANIMATED_BYTES = 64L * 1024L;
    public static final long MAX_VIDEO_BYTES = 256L * 1024L;

    public static final int MAX_TITLE_LENGTH = 64;
    public static final int MAX_SHORT_NAME_LENGTH = 64;

    private static final int MIN_ITEMS = 1;

    private StickerPackModel() {
    }

    /** One sticker file of a pack. */
    public static final class Item {
        public String filePath;
        public String emoji;
        public String type;
        public long size;

        public Item() {
        }

        public Item(String filePath, String emoji, String type, long size) {
            this.filePath = filePath;
            this.emoji = emoji;
            this.type = type;
            this.size = size;
        }
    }

    /** A sticker pack. */
    public static final class Pack {
        public String title;
        public String shortName;
        public List<Item> items;

        public Pack() {
            this.items = new ArrayList<>();
        }

        public Pack(String title, String shortName, List<Item> items) {
            this.title = title;
            this.shortName = shortName;
            this.items = items;
        }
    }

    /** Maximum number of stickers for a normalized type, or {@code 0} for an unknown type. */
    public static int maxItemsFor(String type) {
        String normalized = normalizeType(type);
        if (TYPE_STATIC.equals(normalized)) {
            return MAX_STATIC_ITEMS;
        }
        if (TYPE_ANIMATED.equals(normalized)) {
            return MAX_ANIMATED_ITEMS;
        }
        if (TYPE_VIDEO.equals(normalized)) {
            return MAX_VIDEO_ITEMS;
        }
        return 0;
    }

    /** Per-file size limit for a normalized type, or {@code 0} for an unknown type. */
    public static long maxBytesFor(String type) {
        String normalized = normalizeType(type);
        if (TYPE_STATIC.equals(normalized)) {
            return MAX_STATIC_BYTES;
        }
        if (TYPE_ANIMATED.equals(normalized)) {
            return MAX_ANIMATED_BYTES;
        }
        if (TYPE_VIDEO.equals(normalized)) {
            return MAX_VIDEO_BYTES;
        }
        return 0L;
    }

    /**
     * Validates a pack against Telegram limits, file naming and pack metadata.
     *
     * @return list of Russian error messages; empty means the pack can be uploaded
     */
    public static List<String> validate(Pack pack) {
        List<String> errors = new ArrayList<>();
        if (pack == null) {
            errors.add("Пак не задан");
            return Collections.unmodifiableList(errors);
        }
        String title = pack.title == null ? "" : pack.title.trim();
        if (title.isEmpty()) {
            errors.add("Не заполнено название пака");
        } else if (title.length() > MAX_TITLE_LENGTH) {
            errors.add("Название пака длиннее " + MAX_TITLE_LENGTH + " символов");
        }
        String shortName = pack.shortName == null ? "" : pack.shortName.trim();
        if (shortName.isEmpty()) {
            errors.add("Не заполнен короткий идентификатор пака (shortName)");
        } else if (shortName.length() > MAX_SHORT_NAME_LENGTH) {
            errors.add("Короткий идентификатор длиннее " + MAX_SHORT_NAME_LENGTH + " символов");
        } else if (!shortName.matches("[A-Za-z0-9_]+")) {
            errors.add("Короткий идентификатор может содержать только латиницу, цифры и _");
        }
        List<Item> items = pack.items;
        if (items == null || items.size() < MIN_ITEMS) {
            errors.add("Пак не содержит стикеров");
            return Collections.unmodifiableList(errors);
        }

        Set<String> seenPaths = new LinkedHashSet<>();
        Map<String, Integer> perType = new LinkedHashMap<>();
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            String position = "Стикер #" + (i + 1);
            if (item == null) {
                errors.add(position + ": пустая запись");
                continue;
            }
            String type = normalizeType(item.type);
            if (type == null) {
                errors.add(position + ": неизвестный тип «" + item.type + "»");
                continue;
            }
            Integer count = perType.get(type);
            perType.put(type, count == null ? 1 : count + 1);

            String path = item.filePath == null ? "" : item.filePath.trim();
            if (path.isEmpty()) {
                errors.add(position + ": не указан путь к файлу");
            } else {
                String key = path.toLowerCase(Locale.ROOT);
                if (!seenPaths.add(key)) {
                    errors.add("Дубликат файла: " + path);
                }
                String extension = extensionOf(key);
                if (!isExtensionAllowed(type, extension)) {
                    errors.add(position + ": расширение " + (extension.isEmpty() ? "без расширения"
                            : "«" + extension + "»") + " не подходит для типа " + type);
                }
            }
            long maxBytes = maxBytesFor(type);
            if (item.size <= 0) {
                errors.add(position + ": некорректный размер файла");
            } else if (item.size > maxBytes) {
                errors.add(position + ": размер превышает лимит " + (maxBytes / 1024L)
                        + " КБ для типа " + type);
            }
            if (Strings.isBlank(item.emoji)) {
                errors.add(position + ": не указан эмодзи");
            }
        }

        if (perType.size() > 1) {
            errors.add("Пак не может содержать стикеры разных типов");
        }
        for (Map.Entry<String, Integer> entry : perType.entrySet()) {
            int max = maxItemsFor(entry.getKey());
            if (max > 0 && entry.getValue() > max) {
                errors.add("Слишком много стикеров типа " + entry.getKey() + ": "
                        + entry.getValue() + " из " + max);
            }
        }
        return Collections.unmodifiableList(errors);
    }

    /* --------------------------------------------------------------- internals */

    /** Normalizes aliases and case; blank type defaults to static, unknown returns {@code null}. */
    static String normalizeType(String type) {
        if (Strings.isBlank(type)) {
            return TYPE_STATIC;
        }
        String value = type.trim().toLowerCase(Locale.ROOT);
        if (TYPE_STATIC.equals(value) || "image".equals(value) || "webp".equals(value)
                || "png".equals(value)) {
            return TYPE_STATIC;
        }
        if (TYPE_ANIMATED.equals(value) || "tgs".equals(value)) {
            return TYPE_ANIMATED;
        }
        if (TYPE_VIDEO.equals(value) || "webm".equals(value)) {
            return TYPE_VIDEO;
        }
        return null;
    }

    private static String extensionOf(String path) {
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot == path.length() - 1) {
            return "";
        }
        return path.substring(dot);
    }

    private static boolean isExtensionAllowed(String type, String extension) {
        if (TYPE_STATIC.equals(type)) {
            return ".webp".equals(extension) || ".png".equals(extension);
        }
        if (TYPE_ANIMATED.equals(type)) {
            return ".tgs".equals(extension);
        }
        if (TYPE_VIDEO.equals(type)) {
            return ".webm".equals(extension);
        }
        return false;
    }
}
