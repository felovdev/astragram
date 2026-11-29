package com.astragram.core.util;

import java.io.UnsupportedEncodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Small text/crypto helpers shared by the astraGram core (no Android dependencies). */
public final class Strings {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private Strings() {
    }

    public static boolean isBlank(CharSequence s) {
        if (s == null) {
            return true;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isWhitespace(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static boolean notBlank(CharSequence s) {
        return !isBlank(s);
    }

    public static String normalizeSpace(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        boolean space = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                space = sb.length() > 0;
            } else {
                if (space) {
                    sb.append(' ');
                    space = false;
                }
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    public static String trimLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean containsCyrillic(CharSequence s) {
        if (s == null) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(s.charAt(i));
            if (block == Character.UnicodeBlock.CYRILLIC
                    || block == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY) {
                return true;
            }
        }
        return false;
    }

    public static boolean containsLatin(CharSequence s) {
        if (s == null) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                return true;
            }
        }
        return false;
    }

    public static String join(Collection<?> items, String separator) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Object item : items) {
            if (!first) {
                sb.append(separator);
            }
            first = false;
            sb.append(item == null ? "" : item);
        }
        return sb.toString();
    }

    /** Lowercase word tokens; letters and digits only, apostrophes inside words are kept. */
    public static List<String> words(String text) {
        List<String> result = new ArrayList<>();
        if (text == null) {
            return result;
        }
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c) || (c == '\'' && current.length() > 0)
                    || (c == '\u2019' && current.length() > 0)) {
                current.append(Character.toLowerCase(c));
            } else if (current.length() > 0) {
                result.add(current.toString());
                current.setLength(0);
            }
        }
        if (current.length() > 0) {
            result.add(current.toString());
        }
        return result;
    }

    public static Set<String> uniqueWords(String text) {
        return new LinkedHashSet<>(words(text));
    }

    /**
     * Sentence splitter aware of common abbreviations and decimal numbers. Not a full NLP
     * tokenizer, but stable enough for chat summaries and analytics.
     */
    public static List<String> sentences(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return result;
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            current.append(c);
            boolean boundary = c == '.' || c == '!' || c == '?' || c == '\u2026' || c == '\n';
            if (!boundary) {
                continue;
            }
            // Do not split decimals, "т.е.", "т.д.", "e.g.", "i.e." and short abbreviations.
            if (c == '.' && i > 0 && i + 1 < normalized.length()
                    && Character.isDigit(normalized.charAt(i - 1))
                    && Character.isDigit(normalized.charAt(i + 1))) {
                continue;
            }
            if (c == '.' && isAbbreviation(normalized, i)) {
                continue;
            }
            int j = i + 1;
            while (j < normalized.length() && (normalized.charAt(j) == ' ' || normalized.charAt(j) == '"'
                    || normalized.charAt(j) == '\u00AB' || normalized.charAt(j) == ')' || normalized.charAt(j) == '»')) {
                j++;
            }
            boolean nextIsBreak = j >= normalized.length() || normalized.charAt(j) == '\n';
            boolean nextIsUpper = j < normalized.length()
                    && (Character.isUpperCase(normalized.charAt(j)) || normalized.charAt(j) == '\u0401' || normalized.charAt(j) == '\u0301'
                    || Character.isDigit(normalized.charAt(j)) || normalized.charAt(j) == '\u2014');
            if (nextIsBreak || nextIsUpper || c == '!' || c == '?' || c == '\n' || c == '\u2026') {
                String sentence = normalizeSpace(current.toString());
                if (!sentence.isEmpty()) {
                    result.add(sentence);
                }
                current.setLength(0);
            }
        }
        String tail = normalizeSpace(current.toString());
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }

    private static boolean isAbbreviation(String text, int dotIndex) {
        int start = dotIndex - 1;
        while (start >= 0 && !Character.isWhitespace(text.charAt(start)) && start > dotIndex - 12) {
            start--;
        }
        String word = text.substring(start + 1, dotIndex).toLowerCase(Locale.ROOT);
        if (word.length() == 1) {
            return true;
        }
        switch (word) {
            case "т":
            case "e":
            case "g":
            case "i":
            case "др":
            case "проф":
            case "г":
            case "ул":
            case "им":
            case "тов":
            case "руб":
            case "коп":
            case "млн":
            case "млрд":
            case "тыс":
                return true;
            default:
                return false;
        }
    }

    public static String truncate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        if (max <= 1) {
            return text.substring(0, Math.max(0, max));
        }
        return text.substring(0, max - 1) + "\u2026";
    }

    public static String stripDiacritics(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "");
    }

    public static int levenshtein(String a, String b) {
        if (a == null) {
            a = "";
        }
        if (b == null) {
            b = "";
        }
        int n = a.length();
        int m = b.length();
        if (n == 0) {
            return m;
        }
        if (m == 0) {
            return n;
        }
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[m];
    }

    public static String sha256Hex(String value) {
        return sha256Hex(value == null ? new byte[0] : utf8(value));
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return hex(digest.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String hmacSha256Hex(byte[] key, byte[] data) {
        return hmacHex("HmacSHA256", key, data);
    }

    public static String hmacSha1Hex(byte[] key, byte[] data) {
        return hmacHex("HmacSHA1", key, data);
    }

    private static String hmacHex(String algorithm, byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(key, algorithm));
            return hex(mac.doFinal(data));
        } catch (Exception e) {
            throw new IllegalStateException(algorithm + " unavailable", e);
        }
    }

    public static byte[] utf8(String value) {
        try {
            return value.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String hex(byte[] data) {
        if (data == null) {
            return "";
        }
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int v = data[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }

    public static byte[] unhex(String hex) {
        if (hex == null) {
            return new byte[0];
        }
        String clean = hex.trim();
        if ((clean.length() & 1) != 0) {
            throw new IllegalArgumentException("Odd hex length");
        }
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("Bad hex at " + (i * 2));
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    public static boolean constantTimeEquals(byte[] a, byte[] b) {
        if (a == null || b == null || a.length != b.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length; i++) {
            diff |= a[i] ^ b[i];
        }
        return diff == 0;
    }

    public static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    public static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unit = -1;
        do {
            value /= 1024.0;
            unit++;
        } while (value >= 1024 && unit < units.length - 1);
        return String.format(Locale.US, "%.1f %s", value, units[unit]);
    }

    public static String formatDuration(long millis) {
        long totalSeconds = Math.max(0, millis / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }
}
