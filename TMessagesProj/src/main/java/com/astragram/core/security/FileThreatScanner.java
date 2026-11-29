package com.astragram.core.security;

import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Static (no execution, no unpacking) file threat scanner for incoming Telegram documents.
 *
 * <p>It inspects the file name, declared MIME type, size and the first bytes of the file
 * (magic numbers). Archives are <b>never</b> opened here: when an archive is detected the verdict
 * sets {@link Verdict#archive} and {@link Verdict#recommendQuarantine}, because the content cannot
 * be verified offline. All findings are explained in Russian.</p>
 */
public final class FileThreatScanner {

    /** File descriptor used by {@link #scan(FileMeta, byte[])}. */
    public static final class FileMeta {
        public final String name;
        public final String mime;
        public final String sha256;
        public final long size;

        public FileMeta(String name, String mime, String sha256, long size) {
            this.name = name == null ? "" : name;
            this.mime = mime == null ? "" : mime;
            this.sha256 = sha256 == null ? "" : sha256;
            this.size = size;
        }

        public FileMeta() {
            this("", "", "", 0);
        }

        public FileMeta(String name, String mime, long size) {
            this(name, mime, "", size);
        }

        /** Builds metadata and computes SHA-256 from the supplied header bytes. */
        public static FileMeta of(String name, String mime, long size, byte[] header) {
            return new FileMeta(name, mime,
                    Strings.sha256Hex(header == null ? new byte[0] : header), size);
        }

        public String name() {
            return name;
        }

        public String mime() {
            return mime;
        }

        public String sha256() {
            return sha256;
        }

        public long size() {
            return size;
        }
    }

    /** Scan result. */
    public static final class Verdict {
        public final PhishingScanner.Risk risk;
        public final int score;
        public final List<PhishingScanner.Finding> findings;
        public final boolean recommendQuarantine;
        public final boolean archive;
        /** Detected content type, e.g. {@code "PE"}, {@code "PDF"}, {@code "ZIP/APK"}. */
        public final String detectedType;

        public Verdict(PhishingScanner.Risk risk, int score,
                List<PhishingScanner.Finding> findings, boolean recommendQuarantine,
                boolean archive, String detectedType) {
            this.risk = risk == null ? PhishingScanner.Risk.SAFE : risk;
            this.score = Math.max(0, Math.min(100, score));
            this.findings = Collections.unmodifiableList(new ArrayList<PhishingScanner.Finding>(
                    findings == null ? Collections.<PhishingScanner.Finding>emptyList() : findings));
            this.recommendQuarantine = recommendQuarantine;
            this.archive = archive;
            this.detectedType = detectedType == null ? "" : detectedType;
        }

        public PhishingScanner.Risk risk() {
            return risk;
        }

        public int score() {
            return score;
        }

        public List<PhishingScanner.Finding> findings() {
            return findings;
        }

        public boolean recommendQuarantine() {
            return recommendQuarantine;
        }

        public boolean archive() {
            return archive;
        }

        public boolean hasCode(String code) {
            if (code == null) {
                return false;
            }
            for (int i = 0; i < findings.size(); i++) {
                if (code.equals(findings.get(i).code)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String toString() {
            return risk + " " + score + "/100 type=" + detectedType + " archive=" + archive
                    + " quarantine=" + recommendQuarantine + " findings=" + findings;
        }
    }

    private static final int HEAD = 4096;

    private static final Set<String> EXECUTABLE_EXT = new HashSet<String>(Arrays.asList(
            "exe", "scr", "com", "pif", "cpl", "dll", "sys", "ocx", "drv", "gadget"));

    private static final Set<String> SCRIPT_EXT = new HashSet<String>(Arrays.asList(
            "bat", "cmd", "vbs", "vbe", "js", "jse", "wsf", "wsh", "hta", "ps1", "ps2",
            "psm1", "reg", "lnk", "url", "application", "appref-ms", "msc"));

    private static final Set<String> INSTALLER_EXT = new HashSet<String>(Arrays.asList(
            "msi", "msp", "msix", "appx", "deb", "rpm"));

    private static final Set<String> MACRO_EXT = new HashSet<String>(Arrays.asList(
            "docm", "dotm", "xlsm", "xltm", "xlam", "pptm", "potm", "ppam", "xlsb"));

    private static final Set<String> LEGACY_OFFICE_EXT = new HashSet<String>(Arrays.asList(
            "doc", "dot", "xls", "xlt", "ppt", "pot", "rtf"));

    private static final Set<String> DOC_MEDIA_EXT = new HashSet<String>(Arrays.asList(
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "txt", "jpg", "jpeg",
            "png", "gif", "bmp", "webp", "heic", "mp3", "mp4", "avi", "mkv", "mov", "svg"));

    private static final Set<String> ARCHIVE_EXT = new HashSet<String>(Arrays.asList(
            "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso", "cab", "arj", "lzh",
            "z", "lz", "lzma", "zst", "jar", "war", "apk", "xapk", "apks", "ipa", "deb", "rpm"));

    private static final Set<String> APK_EXT = new HashSet<String>(Arrays.asList(
            "apk", "xapk", "apks"));

    private FileThreatScanner() {
    }

    public static Verdict scan(FileMeta meta, byte[] header) {
        List<PhishingScanner.Finding> findings = new ArrayList<PhishingScanner.Finding>();
        byte[] head = header == null ? new byte[0] : header;
        if (head.length > HEAD) {
            byte[] cut = new byte[HEAD];
            System.arraycopy(head, 0, cut, 0, HEAD);
            head = cut;
        }

        if (meta == null) {
            return invalid();
        }
        String name = meta.name.trim();
        String mime = meta.mime.trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() && head.length == 0 && meta.size <= 0) {
            return invalid();
        }

        String ext = extensionOf(name);
        String detected = detectType(head, name, ext, mime);
        boolean archive = ARCHIVE_EXT.contains(ext) || "APK".equals(detected);

        // ---------------------------------------------------------- name heuristics

        if (name.isEmpty()) {
            add(findings, "no_name", "У файла нет имени", 5);
        }
        if (!name.isEmpty() && (name.endsWith(".") || name.endsWith(" "))) {
            add(findings, "name_trailing", "Имя файла заканчивается точкой или пробелом — обход проверки расширения", 15);
        }
        if (hasBidi(name)) {
            add(findings, "rtl_override", "В имени файла есть RTL-переопределение: реальное расширение скрыто", 35);
        }
        if (hasControl(name)) {
            add(findings, "control_chars", "В имени файла есть управляющие символы", 20);
        }
        if (ext.isEmpty()) {
            add(findings, "no_extension", "У файла нет расширения — тип определить нельзя", 10);
        } else if (ext.length() > 8) {
            add(findings, "long_extension", "Необычно длинное расширение файла", 10);
        }
        if (ext.indexOf('.') >= 0 || hasNonAscii(ext)) {
            add(findings, "unicode_extension", "Расширение содержит нестандартные символы", 25);
        }
        if (isDangerousExt(ext)) {
            int weight = EXECUTABLE_EXT.contains(ext) ? 60 : (SCRIPT_EXT.contains(ext) ? 55 : 45);
            add(findings, "dangerous_extension", "Опасное расширение ." + ext
                    + ": файл может запускать код на устройстве", weight);
        }
        boolean doubleExtension = hasDoubleExtension(name, ext);
        if (doubleExtension) {
            add(findings, "double_extension", "Двойное расширение: документ или картинка с исполняемым хвостом", 30);
        }
        if (MACRO_EXT.contains(ext)) {
            add(findings, "macro_format", "Формат ." + ext + " поддерживает макросы — возможен вредоносный код", 40);
        } else if (LEGACY_OFFICE_EXT.contains(ext) && !"rtf".equals(ext)) {
            add(findings, "legacy_office", "Старый формат Office может содержать макросы", 15);
        }

        // ---------------------------------------------------------- magic / content

        if ("PE".equals(detected)) {
            add(findings, "executable", "Это исполняемый файл Windows (MZ/PE)", 45);
            if (!EXECUTABLE_EXT.contains(ext)) {
                add(findings, "disguised_executable", "Исполняемый файл замаскирован под ." + safeExt(ext), 35);
            }
        } else if ("ELF".equals(detected)) {
            add(findings, "executable", "Это исполняемый файл Linux (ELF)", 45);
            if (!EXECUTABLE_EXT.contains(ext) && !"so".equals(ext)) {
                add(findings, "disguised_executable", "ELF-бинарник замаскирован под ." + safeExt(ext), 30);
            }
        } else if ("DEX".equals(detected)) {
            add(findings, "executable", "Это байткод Android DEX", 45);
            if (!"dex".equals(ext) && !APK_EXT.contains(ext)) {
                add(findings, "disguised_executable", "DEX-файл замаскирован под ." + safeExt(ext), 30);
            }
        } else if ("APK".equals(detected)) {
            archive = true;
            add(findings, "apk_package", "Это Android-приложение (APK): устанавливает код в систему", 30);
        } else if ("ZIP".equals(detected)) {
            if (!isOfficePackage(ext)) {
                archive = true;
            }
            if (!ARCHIVE_EXT.contains(ext) && !isOfficePackage(ext)) {
                add(findings, "archive_masquerade", "ZIP-архив замаскирован под ." + safeExt(ext), 20);
            }
        } else if ("RAR".equals(detected) || "7Z".equals(detected) || "GZIP".equals(detected)
                || "BZIP2".equals(detected) || "XZ".equals(detected) || "TAR".equals(detected)) {
            archive = true;
        } else if ("OLE".equals(detected)) {
            if (MACRO_EXT.contains(ext)) {
                add(findings, "macro_document", "Документ с поддержкой макросов (OLE/CFB)", 35);
            } else if (LEGACY_OFFICE_EXT.contains(ext) || "msi".equals(ext)) {
                add(findings, "legacy_office", "Старый OLE-контейнер: может содержать макросы или вложенные объекты", 20);
            } else {
                add(findings, "ole_container", "OLE-контейнер (Office/установщик) неизвестного назначения", 20);
            }
        } else if ("PDF".equals(detected)) {
            scanPdf(head, findings);
            if (!"pdf".equals(ext)) {
                add(findings, "magic_mismatch", "PDF-содержимое с расширением ." + safeExt(ext), 25);
            }
        } else if ("HTML".equals(detected)) {
            scanHtml(head, findings);
            if (!"html".equals(ext) && !"htm".equals(ext) && !"xhtml".equals(ext)
                    && !"svg".equals(ext) && !"mht".equals(ext)) {
                add(findings, "magic_mismatch", "HTML-содержимое с расширением ." + safeExt(ext), 20);
            }
        } else if (isImage(detected)) {
            if (EXECUTABLE_EXT.contains(ext) || SCRIPT_EXT.contains(ext)) {
                add(findings, "magic_mismatch", "Изображение с исполняемым расширением ." + ext, 30);
            } else if (!ext.isEmpty() && !imageExtMatches(detected, ext)) {
                add(findings, "extension_mismatch", "Содержимое " + detected
                        + " не совпадает с расширением ." + ext, 10);
            }
        } else if ("SCRIPT".equals(detected)) {
            add(findings, "script_content", "Файл содержит скрипт", 20);
        }

        if (archive) {
            add(findings, "archive_unchecked", "Архив: содержимое не проверяется и может быть опасным", 40);
        }

        // ---------------------------------------------------------- MIME mismatch

        String mimeMismatch = mimeMismatch(mime, detected);
        if (mimeMismatch != null) {
            add(findings, "mime_mismatch", "Заявленный тип «" + safeMime(mime)
                    + "» не совпадает с содержимым (" + detected + ")", 20);
        }

        // ---------------------------------------------------------- size

        long size = meta.size;
        if (size < 0) {
            add(findings, "bad_size", "Некорректный размер файла", 10);
        } else if (size == 0) {
            add(findings, "empty_file", "Пустой файл", 5);
        } else if (size > 2L * 1024 * 1024 * 1024) {
            add(findings, "huge_file", "Очень большой файл (> 2 ГБ)", 25);
        } else if (size > 500L * 1024 * 1024) {
            add(findings, "huge_file", "Очень большой файл (> 500 МБ)", 20);
        } else if (size > 100L * 1024 * 1024) {
            add(findings, "large_file", "Большой файл (> 100 МБ)", 10);
        }

        int score = 0;
        for (int i = 0; i < findings.size(); i++) {
            score += findings.get(i).weight;
        }
        if (score > 100) {
            score = 100;
        }
        PhishingScanner.Risk risk = score >= 70 ? PhishingScanner.Risk.DANGEROUS
                : (score >= 35 ? PhishingScanner.Risk.SUSPICIOUS : PhishingScanner.Risk.SAFE);
        boolean quarantine = archive || risk == PhishingScanner.Risk.DANGEROUS
                || (doubleExtension && score >= 35) || SCRIPT_EXT.contains(ext);
        return new Verdict(risk, score, findings, quarantine, archive, detected);
    }

    private static Verdict invalid() {
        List<PhishingScanner.Finding> findings = new ArrayList<PhishingScanner.Finding>(1);
        findings.add(new PhishingScanner.Finding("invalid", "Нет данных о файле для проверки", 0));
        return new Verdict(PhishingScanner.Risk.SAFE, 0, findings, false, false, "UNKNOWN");
    }

    private static void add(List<PhishingScanner.Finding> findings, String code, String message, int weight) {
        findings.add(new PhishingScanner.Finding(code, message, weight));
    }

    // ------------------------------------------------------------------ magic detection

    static String detectType(byte[] h, String name, String ext, String mime) {
        if (h == null || h.length == 0) {
            if (APK_EXT.contains(ext) || mime.contains("android.package")) {
                return "APK";
            }
            return "UNKNOWN";
        }
        int len = h.length;
        if (len >= 2 && h[0] == 'M' && h[1] == 'Z') {
            return "PE";
        }
        if (len >= 4 && (h[0] & 0xFF) == 0x7F && h[1] == 'E' && h[2] == 'L' && h[3] == 'F') {
            return "ELF";
        }
        if (len >= 6 && h[0] == 'd' && h[1] == 'e' && h[2] == 'x' && h[3] == '\n') {
            return "DEX";
        }
        if (len >= 4 && h[0] == 'P' && h[1] == 'K'
                && ((h[2] == 3 && h[3] == 4) || (h[2] == 5 && h[3] == 6)
                        || (h[2] == 7 && h[3] == 8))) {
            if (APK_EXT.contains(ext) || mime.contains("android.package")
                    || containsAscii(h, "AndroidManifest.xml")) {
                return "APK";
            }
            return "ZIP";
        }
        if (len >= 7 && h[0] == 'R' && h[1] == 'a' && h[2] == 'r' && h[3] == '!'
                && (h[4] & 0xFF) == 0x1A && h[5] == 7) {
            return "RAR";
        }
        if (len >= 6 && (h[0] & 0xFF) == 0x37 && h[1] == 'z' && (h[2] & 0xFF) == 0xBC
                && (h[3] & 0xFF) == 0xAF && h[4] == 0x27 && h[5] == 0x1C) {
            return "7Z";
        }
        if (len >= 5 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F' && h[4] == '-') {
            return "PDF";
        }
        if (len >= 8 && (h[0] & 0xFF) == 0xD0 && (h[1] & 0xFF) == 0xCF && (h[2] & 0xFF) == 0x11
                && (h[3] & 0xFF) == 0xE0 && (h[4] & 0xFF) == 0xA1 && (h[5] & 0xFF) == 0xB1
                && (h[6] & 0xFF) == 0x1A && (h[7] & 0xFF) == 0xE1) {
            return "OLE";
        }
        if (len >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && (h[4] & 0xFF) == 0x0D && (h[5] & 0xFF) == 0x0A && (h[6] & 0xFF) == 0x1A
                && (h[7] & 0xFF) == 0x0A) {
            return "PNG";
        }
        if (len >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "JPEG";
        }
        if (len >= 6 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8'
                && (h[4] == '7' || h[4] == '9') && h[5] == 'a') {
            return "GIF";
        }
        if (len >= 2 && h[0] == 'B' && h[1] == 'M') {
            return "BMP";
        }
        if (len >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return "WEBP";
        }
        if (len >= 4 && ((h[0] == 'I' && h[1] == 'I' && h[2] == 0x2A && h[3] == 0)
                || (h[0] == 'M' && h[1] == 'M' && h[2] == 0 && h[3] == 0x2A))) {
            return "TIFF";
        }
        if (len >= 2 && (h[0] & 0xFF) == 0x1F && (h[1] & 0xFF) == 0x8B) {
            return "GZIP";
        }
        if (len >= 3 && h[0] == 'B' && h[1] == 'Z' && h[2] == 'h') {
            return "BZIP2";
        }
        if (len >= 6 && (h[0] & 0xFF) == 0xFD && h[1] == '7' && h[2] == 'z'
                && h[3] == 'X' && h[4] == 'Z' && h[5] == 0) {
            return "XZ";
        }
        if (len >= 262 && h[257] == 'u' && h[258] == 's' && h[259] == 't' && h[260] == 'a'
                && h[261] == 'r') {
            return "TAR";
        }
        if (len >= 2 && h[0] == '#' && h[1] == '!') {
            return "SCRIPT";
        }
        int start = 0;
        if (len >= 3 && (h[0] & 0xFF) == 0xEF && (h[1] & 0xFF) == 0xBB && (h[2] & 0xFF) == 0xBF) {
            start = 3;
        }
        while (start < len && (h[start] == ' ' || h[start] == '\t' || h[start] == '\r'
                || h[start] == '\n')) {
            start++;
        }
        if (startsWithAscii(h, start, "<!doctype html") || startsWithAscii(h, start, "<html")
                || startsWithAscii(h, start, "<head") || startsWithAscii(h, start, "<body")
                || startsWithAscii(h, start, "<script") || startsWithAscii(h, start, "<iframe")
                || startsWithAscii(h, start, "<meta")) {
            return "HTML";
        }
        if (looksLikeHtml(h, start)) {
            return "HTML";
        }
        return "UNKNOWN";
    }

    private static boolean looksLikeHtml(byte[] h, int start) {
        if (h.length - start < 16) {
            return false;
        }
        int printable = 0;
        int limit = Math.min(h.length, start + 512);
        for (int i = start; i < limit; i++) {
            int b = h[i] & 0xFF;
            if (b == 0) {
                return false;
            }
            if (b >= 0x20 || b == '\n' || b == '\r' || b == '\t') {
                printable++;
            }
        }
        if (printable < (limit - start) * 3 / 4) {
            return false;
        }
        String text = asciiLower(h, start, Math.min(h.length, start + 1024));
        return text.contains("<script") || text.contains("javascript:") || text.contains("onerror=")
                || text.contains("onload=") || text.contains("<a href=");
    }

    private static void scanPdf(byte[] h, List<PhishingScanner.Finding> findings) {
        String text = asciiLower(h, 0, h.length);
        if (text.contains("/javascript") || text.contains("/js ") || text.contains("/js(")
                || text.contains("/js<")) {
            add(findings, "pdf_javascript", "PDF содержит JavaScript — может выполнить код в просмотрщике", 55);
        }
        if (text.contains("/openaction") || text.contains("/aa ")) {
            add(findings, "pdf_openaction", "PDF автоматически выполняет действие при открытии", 30);
        }
        if (text.contains("/launch")) {
            add(findings, "pdf_launch", "PDF пытается запустить внешнюю программу", 35);
        }
        if (text.contains("/embeddedfile") || text.contains("/filespec")) {
            add(findings, "pdf_embedded", "PDF содержит вложенные файлы", 25);
        }
        if (text.contains("/richmedia") || text.contains("/submitform") || text.contains("/xfa")) {
            add(findings, "pdf_active", "PDF содержит активный контент или форму отправки данных", 20);
        }
    }

    private static void scanHtml(byte[] h, List<PhishingScanner.Finding> findings) {
        String text = asciiLower(h, 0, h.length);
        if (text.contains("<script")) {
            add(findings, "html_script", "HTML содержит скрипт — может выполнить код", 40);
        }
        if (text.contains("javascript:") || text.contains("onerror=") || text.contains("onload=")
                || text.contains("onclick=")) {
            add(findings, "html_handler", "HTML содержит встроенные обработчики JavaScript", 20);
        }
        if (text.contains("<iframe") || text.contains("<form")) {
            add(findings, "html_embed", "HTML содержит iframe или форму — возможен фишинг", 15);
        }
        if (text.contains("activexobject") || text.contains("wscript.shell")
                || text.contains("shell.application")) {
            add(findings, "html_activex", "HTML пытается запустить системные объекты Windows", 40);
        }
    }

    // ------------------------------------------------------------------ extensions

    private static boolean hasDoubleExtension(String name, String lastExt) {
        if (lastExt.isEmpty()) {
            return false;
        }
        String[] parts = name.toLowerCase(Locale.ROOT).split("\\.");
        if (parts.length < 3) {
            return false;
        }
        String previous = parts[parts.length - 2];
        boolean lastDangerous = isDangerousExt(lastExt);
        boolean previousDangerous = isDangerousExt(previous);
        if (lastDangerous && DOC_MEDIA_EXT.contains(previous)) {
            return true;
        }
        if (previousDangerous && DOC_MEDIA_EXT.contains(lastExt)) {
            return true;
        }
        if (lastDangerous && ARCHIVE_EXT.contains(previous)) {
            return true;
        }
        return false;
    }

    private static boolean isDangerousExt(String ext) {
        return ext != null && (EXECUTABLE_EXT.contains(ext) || SCRIPT_EXT.contains(ext)
                || INSTALLER_EXT.contains(ext) || "jar".equals(ext) || "dex".equals(ext)
                || "apk".equals(ext));
    }

    static String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        String n = name.trim();
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (slash >= 0) {
            n = n.substring(slash + 1);
        }
        int dot = n.lastIndexOf('.');
        if (dot < 0 || dot == n.length() - 1) {
            return "";
        }
        return n.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String safeExt(String ext) {
        return ext == null || ext.isEmpty() ? "(без расширения)" : ext;
    }

    private static String safeMime(String mime) {
        return mime == null || mime.isEmpty() ? "не указан" : mime;
    }

    private static boolean isOfficePackage(String ext) {
        return "docx".equals(ext) || "docm".equals(ext) || "dotx".equals(ext)
                || "xlsx".equals(ext) || "xlsm".equals(ext) || "xltx".equals(ext)
                || "pptx".equals(ext) || "pptm".equals(ext) || "potx".equals(ext)
                || "odt".equals(ext) || "ods".equals(ext) || "odp".equals(ext)
                || "epub".equals(ext);
    }

    private static boolean isImage(String type) {
        return "PNG".equals(type) || "JPEG".equals(type) || "GIF".equals(type)
                || "BMP".equals(type) || "WEBP".equals(type) || "TIFF".equals(type);
    }

    private static boolean imageExtMatches(String type, String ext) {
        if ("PNG".equals(type)) {
            return "png".equals(ext);
        }
        if ("JPEG".equals(type)) {
            return "jpg".equals(ext) || "jpeg".equals(ext) || "jpe".equals(ext);
        }
        if ("GIF".equals(type)) {
            return "gif".equals(ext);
        }
        if ("BMP".equals(type)) {
            return "bmp".equals(ext);
        }
        if ("WEBP".equals(type)) {
            return "webp".equals(ext);
        }
        if ("TIFF".equals(type)) {
            return "tif".equals(ext) || "tiff".equals(ext);
        }
        return true;
    }

    private static String mimeMismatch(String mime, String detected) {
        if (mime == null || mime.isEmpty() || "UNKNOWN".equals(detected)) {
            return null;
        }
        if ("application/octet-stream".equals(mime) || mime.startsWith("binary/")) {
            return null;
        }
        if (mime.startsWith("image/")) {
            return isImage(detected) ? null : detected;
        }
        if ("application/pdf".equals(mime)) {
            return "PDF".equals(detected) ? null : detected;
        }
        if (mime.contains("android.package") || mime.contains("application/zip")
                || mime.contains("x-zip") || mime.contains("java-archive")
                || mime.contains("officedocument")) {
            return ("ZIP".equals(detected) || "APK".equals(detected)) ? null : detected;
        }
        if (mime.contains("msword") || mime.contains("ms-excel") || mime.contains("ms-powerpoint")
                || mime.contains("ms-installer")) {
            return ("OLE".equals(detected) || "ZIP".equals(detected)) ? null : detected;
        }
        if (mime.startsWith("text/html") || mime.contains("xhtml")) {
            return "HTML".equals(detected) ? null : detected;
        }
        if (mime.startsWith("text/")) {
            return ("UNKNOWN".equals(detected) || "HTML".equals(detected) || "SCRIPT".equals(detected))
                    ? null : detected;
        }
        if (mime.contains("x-msdownload") || mime.contains("x-dosexec")
                || mime.contains("portable-executable")) {
            return "PE".equals(detected) ? null : detected;
        }
        return null;
    }

    // ------------------------------------------------------------------ byte helpers

    private static boolean startsWithAscii(byte[] h, int offset, String lower) {
        if (offset < 0 || offset + lower.length() > h.length) {
            return false;
        }
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (h[offset + i] != (byte) c) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsAscii(byte[] h, String needle) {
        String text = asciiLower(h, 0, h.length);
        return text.contains(needle.toLowerCase(Locale.ROOT));
    }

    private static String asciiLower(byte[] h, int from, int to) {
        StringBuilder sb = new StringBuilder(Math.max(0, to - from));
        for (int i = from; i < to; i++) {
            int b = h[i] & 0xFF;
            if (b >= 0x20 && b < 0x7F) {
                char c = (char) b;
                if (c >= 'A' && c <= 'Z') {
                    c = (char) (c + 32);
                }
                sb.append(c);
            } else if (b == '\n' || b == '\r' || b == '\t') {
                sb.append(' ');
            } else {
                sb.append('\u0000');
            }
        }
        return sb.toString();
    }

    private static boolean hasBidi(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x202A && c <= 0x202E) || (c >= 0x2066 && c <= 0x2069)
                    || c == 0x200E || c == 0x200F || c == 0x061C) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasControl(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c < 0x20 && c != '\t') || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNonAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) {
                return true;
            }
        }
        return false;
    }
}
