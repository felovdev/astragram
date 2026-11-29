package com.astragram.core.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Static checks applied before extracting an archive. The checks are conservative and cheap: they
 * look at entry names and declared sizes only, never at file contents.
 */
public final class ZipSafety {

    public static final int MAX_ENTRIES = 10_000;
    public static final int MAX_NAME_LENGTH = 512;
    public static final long MAX_TOTAL_UNCOMPRESSED = 4L * 1024L * 1024L * 1024L;
    public static final int MAX_COMPRESSION_RATIO = 100;

    public static final class Finding {
        public String code;
        public String message;

        public Finding() {
            this("", "");
        }

        public Finding(String code, String message) {
            this.code = code == null ? "" : code;
            this.message = message == null ? "" : message;
        }

        @Override
        public String toString() {
            return code + ": " + message;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Finding)) {
                return false;
            }
            Finding other = (Finding) o;
            return code.equals(other.code) && message.equals(other.message);
        }

        @Override
        public int hashCode() {
            return 31 * code.hashCode() + message.hashCode();
        }
    }

    private ZipSafety() {
    }

    /**
     * Inspects entry names and declared sizes. An empty list with zero sizes is considered clean.
     */
    public static List<Finding> inspectEntryNames(List<String> names, long totalUncompressed,
                                                  long compressed) {
        List<Finding> findings = new ArrayList<>();
        List<String> entries = names == null ? new ArrayList<String>() : names;

        if (entries.size() > MAX_ENTRIES) {
            findings.add(new Finding("TOO_MANY_ENTRIES",
                    "Архив содержит " + entries.size() + " файлов (лимит " + MAX_ENTRIES + ")"));
        }

        for (String name : entries) {
            if (name == null || name.isEmpty()) {
                findings.add(new Finding("EMPTY_NAME", "Пустое имя файла в архиве"));
                continue;
            }
            if (name.length() > MAX_NAME_LENGTH) {
                findings.add(new Finding("NAME_TOO_LONG",
                        "Слишком длинное имя файла: " + name.length() + " символов"));
            }
            if (hasControlCharacters(name)) {
                findings.add(new Finding("SUSPICIOUS_NAME",
                        "Управляющие символы в имени файла: " + printable(name)));
            }
            if (name.indexOf('\\') >= 0) {
                findings.add(new Finding("BACKSLASH_SEPARATOR",
                        "Обратные слэши в имени файла: " + printable(name)));
            }
            if (isAbsolute(name)) {
                findings.add(new Finding("ABSOLUTE_PATH",
                        "Абсолютный путь в архиве: " + printable(name)));
            }
            if (hasTraversal(name)) {
                findings.add(new Finding("PATH_TRAVERSAL",
                        "Выход за пределы каталога: " + printable(name)));
            }
        }

        if (totalUncompressed < 0L || compressed < 0L) {
            findings.add(new Finding("INVALID_SIZES", "Отрицательный размер архива"));
            return findings;
        }
        if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED) {
            findings.add(new Finding("ARCHIVE_TOO_LARGE",
                    "Распакованный размер " + totalUncompressed + " байт превышает лимит"));
        }
        if (totalUncompressed > 0L) {
            if (compressed == 0L) {
                findings.add(new Finding("ZIP_BOMB",
                        "Нулевой сжатый размер при ненулевом распакованном"));
            } else {
                double ratio = (double) totalUncompressed / (double) compressed;
                if (ratio > MAX_COMPRESSION_RATIO) {
                    findings.add(new Finding("ZIP_BOMB",
                            "Подозрительная степень сжатия: " + Math.round(ratio) + ":1"));
                }
            }
        }
        return findings;
    }

    public static boolean isSafe(List<String> names, long totalUncompressed, long compressed) {
        return inspectEntryNames(names, totalUncompressed, compressed).isEmpty();
    }

    private static boolean isAbsolute(String name) {
        if (name.startsWith("/") || name.startsWith("\\")) {
            return true;
        }
        if (name.startsWith("~/")) {
            return true;
        }
        return name.length() >= 2 && Character.isLetter(name.charAt(0)) && name.charAt(1) == ':';
    }

    private static boolean hasTraversal(String name) {
        String normalized = name.replace('\\', '/');
        String[] parts = normalized.split("/", -1);
        for (String part : parts) {
            if ("..".equals(part)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasControlCharacters(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private static String printable(String name) {
        if (name.length() <= 80) {
            return name.replace('\n', ' ').replace('\r', ' ');
        }
        return name.substring(0, 77) + "...";
    }
}
