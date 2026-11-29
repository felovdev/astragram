package com.astragram.core.security;

import com.astragram.core.util.Strings;

import java.io.UnsupportedEncodingException;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * RFC 4226 (HOTP) and RFC 6238 (TOTP) implementation plus {@code otpauth://} URI parsing.
 *
 * <p>Supports SHA-1/SHA-256/SHA-512, 6/7/8 digits, arbitrary period and a verification window.
 * Base32 decoding tolerates lower case, spaces, dashes, padding and the usual OCR confusions
 * ({@code 0 -> O}, {@code 1 -> I}, {@code 8 -> B}). Time is always supplied by the caller
 * ({@code nowMillis}); this class never reads the clock.</p>
 */
public final class TotpEngine {

    public static final int DEFAULT_DIGITS = 6;
    public static final int DEFAULT_PERIOD = 30;
    public static final String DEFAULT_ALGORITHM = "SHA1";

    /** Parsed {@code otpauth://totp/...} descriptor. */
    public static final class OtpAuth {
        public String label = "";
        public String issuer = "";
        public String secret = "";
        public String algorithm = DEFAULT_ALGORITHM;
        public int digits = DEFAULT_DIGITS;
        public int period = DEFAULT_PERIOD;

        public OtpAuth() {
        }

        public OtpAuth(String label, String issuer, String secret, String algorithm,
                int digits, int period) {
            this.label = label == null ? "" : label;
            this.issuer = issuer == null ? "" : issuer;
            this.secret = secret == null ? "" : secret;
            this.algorithm = algorithm == null ? DEFAULT_ALGORITHM : algorithm;
            this.digits = digits;
            this.period = period;
        }

        @Override
        public String toString() {
            return "OtpAuth{" + label + ", issuer=" + issuer + ", " + algorithm + "/" + digits
                    + "/" + period + "}";
        }
    }

    private TotpEngine() {
    }

    // ------------------------------------------------------------------ generation / verification

    public static String generate(String base32Secret, long timeMillis, int digits, int period,
            String algorithm) {
        byte[] key = base32Decode(base32Secret);
        long counter = counterFor(timeMillis, period);
        return hotp(key, counter, digits, algorithm);
    }

    public static boolean verify(String secret, String code, long timeMillis, int window,
            int digits, int period, String algorithm) {
        if (code == null) {
            return false;
        }
        String candidate = code.trim();
        StringBuilder digitsOnly = new StringBuilder(candidate.length());
        for (int i = 0; i < candidate.length(); i++) {
            char c = candidate.charAt(i);
            if (c == ' ' || c == '\t' || c == '-') {
                continue;
            }
            digitsOnly.append(c);
        }
        String normalized = digitsOnly.toString();
        if (normalized.length() != digits) {
            return false;
        }
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        if (digits < 6 || digits > 8 || period <= 0) {
            return false;
        }
        if (secret == null || secret.trim().isEmpty()) {
            return false;
        }
        try {
            normalizeAlgorithm(algorithm);
        } catch (IllegalArgumentException e) {
            return false;
        }
        byte[] key;
        try {
            key = base32Decode(secret);
        } catch (IllegalArgumentException e) {
            return false;
        }
        long counter = counterFor(timeMillis, period);
        int radius = Math.max(0, Math.min(window, 10));
        String expected = null;
        for (int offset = -radius; offset <= radius; offset++) {
            long value = counter + offset;
            if (value < 0) {
                continue;
            }
            expected = hotp(key, value, digits, algorithm);
            if (constantTimeEquals(expected, normalized)) {
                return true;
            }
        }
        return false;
    }

    /** Raw HOTP computation (RFC 4226). Returns a zero-padded decimal string. */
    public static String hotp(byte[] key, long counter, int digits, String algorithm) {
        if (key == null || key.length == 0) {
            throw new IllegalArgumentException("Пустой секрет");
        }
        if (digits < 6 || digits > 8) {
            throw new IllegalArgumentException("Поддерживаются 6, 7 или 8 цифр");
        }
        String macName = macName(algorithm);
        byte[] counterBytes = new byte[8];
        long value = counter;
        for (int i = 7; i >= 0; i--) {
            counterBytes[i] = (byte) (value & 0xFF);
            value >>>= 8;
        }
        byte[] hash;
        try {
            Mac mac = Mac.getInstance(macName);
            mac.init(new SecretKeySpec(key, macName));
            hash = mac.doFinal(counterBytes);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC недоступен: " + macName, e);
        }
        int offset = hash[hash.length - 1] & 0x0F;
        int binary = ((hash[offset] & 0x7F) << 24)
                | ((hash[offset + 1] & 0xFF) << 16)
                | ((hash[offset + 2] & 0xFF) << 8)
                | (hash[offset + 3] & 0xFF);
        int modulus = digits == 6 ? 1000000 : (digits == 8 ? 100000000 : 10000000);
        int otp = binary % modulus;
        String text = Integer.toString(otp);
        StringBuilder sb = new StringBuilder(digits);
        for (int i = text.length(); i < digits; i++) {
            sb.append('0');
        }
        sb.append(text);
        return sb.toString();
    }

    public static int secondsRemaining(long timeMillis, int period) {
        if (period <= 0) {
            throw new IllegalArgumentException("Период должен быть положительным");
        }
        long seconds = timeMillis / 1000L;
        long mod = seconds % period;
        if (mod < 0) {
            mod += period;
        }
        return (int) (period - mod);
    }

    public static long counterFor(long timeMillis, int period) {
        if (period <= 0) {
            throw new IllegalArgumentException("Период должен быть положительным");
        }
        long seconds = timeMillis / 1000L;
        if (seconds < 0) {
            return 0L;
        }
        return seconds / period;
    }

    // ------------------------------------------------------------------ otpauth URI

    public static OtpAuth parseUri(String uri) {
        if (uri == null || uri.trim().isEmpty()) {
            throw new IllegalArgumentException("Пустой otpauth URI");
        }
        String text = uri.trim();
        String prefix = "otpauth://";
        if (!text.regionMatches(true, 0, prefix, 0, prefix.length())) {
            throw new IllegalArgumentException("URI должен начинаться с otpauth://");
        }
        String remainder = text.substring(prefix.length());
        int question = remainder.indexOf('?');
        String path = question < 0 ? remainder : remainder.substring(0, question);
        String query = question < 0 ? "" : remainder.substring(question + 1);
        int slash = path.indexOf('/');
        if (slash < 0) {
            throw new IllegalArgumentException("В otpauth URI нет метки");
        }
        String type = path.substring(0, slash).toLowerCase(Locale.ROOT);
        if (!"totp".equals(type)) {
            throw new IllegalArgumentException("Поддерживается только TOTP (получено: " + type + ")");
        }
        OtpAuth auth = new OtpAuth();
        auth.label = percentDecode(path.substring(slash + 1), false);

        String algorithm = null;
        String issuer = null;
        String secret = null;
        Integer digits = null;
        Integer period = null;
        String[] pairs = query.split("&");
        for (int i = 0; i < pairs.length; i++) {
            if (pairs[i].isEmpty()) {
                continue;
            }
            int eq = pairs[i].indexOf('=');
            String key = eq < 0 ? pairs[i] : pairs[i].substring(0, eq);
            String val = eq < 0 ? "" : pairs[i].substring(eq + 1);
            key = percentDecode(key, true).trim();
            val = percentDecode(val, true);
            if ("secret".equalsIgnoreCase(key)) {
                secret = val;
            } else if ("issuer".equalsIgnoreCase(key)) {
                issuer = val;
            } else if ("algorithm".equalsIgnoreCase(key)) {
                algorithm = val;
            } else if ("digits".equalsIgnoreCase(key)) {
                digits = parseInt(val);
            } else if ("period".equalsIgnoreCase(key)) {
                period = parseInt(val);
            }
        }
        if (secret == null || secret.trim().isEmpty()) {
            throw new IllegalArgumentException("В otpauth URI отсутствует secret");
        }
        auth.secret = keepBase32(secret);
        auth.label = auth.label.trim();
        if (issuer != null && !issuer.trim().isEmpty()) {
            auth.issuer = issuer.trim();
        } else {
            int colon = auth.label.indexOf(':');
            if (colon > 0) {
                auth.issuer = auth.label.substring(0, colon).trim();
            }
        }
        auth.algorithm = normalizeAlgorithm(algorithm);
        auth.digits = digits == null ? DEFAULT_DIGITS : digits.intValue();
        auth.period = period == null ? DEFAULT_PERIOD : period.intValue();
        if (auth.digits < 6 || auth.digits > 8) {
            throw new IllegalArgumentException("Недопустимое число цифр в otpauth URI");
        }
        if (auth.period <= 0 || auth.period > 86400) {
            throw new IllegalArgumentException("Недопустимый период в otpauth URI");
        }
        return auth;
    }

    public static String buildUri(OtpAuth auth) {
        if (auth == null) {
            throw new IllegalArgumentException("Нет данных для otpauth URI");
        }
        String secret = keepBase32(auth.secret == null ? "" : auth.secret);
        if (secret.isEmpty()) {
            throw new IllegalArgumentException("Секрет не может быть пустым");
        }
        String label = auth.label == null ? "account" : auth.label.trim();
        if (label.isEmpty()) {
            label = "account";
        }
        int digits = auth.digits < 6 || auth.digits > 8 ? DEFAULT_DIGITS : auth.digits;
        int period = auth.period <= 0 ? DEFAULT_PERIOD : auth.period;
        String algorithm = normalizeAlgorithm(auth.algorithm);
        StringBuilder sb = new StringBuilder(96);
        sb.append("otpauth://totp/").append(percentEncode(label));
        sb.append("?secret=").append(secret);
        if (auth.issuer != null && !auth.issuer.trim().isEmpty()) {
            sb.append("&issuer=").append(percentEncode(auth.issuer.trim()));
        }
        sb.append("&algorithm=").append(algorithm);
        sb.append("&digits=").append(digits);
        sb.append("&period=").append(period);
        return sb.toString();
    }

    // ------------------------------------------------------------------ base32

    public static byte[] base32Decode(String secret) {
        if (secret == null) {
            throw new IllegalArgumentException("Секрет не может быть null");
        }
        StringBuilder clean = new StringBuilder(secret.length());
        for (int i = 0; i < secret.length(); i++) {
            char c = secret.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == '-' || c == '_'
                    || c == '=' || c == '.') {
                continue;
            }
            char up = Character.toUpperCase(c);
            if (up == '0') {
                up = 'O';
            } else if (up == '1') {
                up = 'I';
            } else if (up == '8') {
                up = 'B';
            }
            clean.append(up);
        }
        if (clean.length() == 0) {
            throw new IllegalArgumentException("Пустой Base32-секрет");
        }
        byte[] out = new byte[clean.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int pos = 0;
        for (int i = 0; i < clean.length(); i++) {
            int value = base32Value(clean.charAt(i));
            if (value < 0) {
                throw new IllegalArgumentException("Недопустимый символ Base32: " + clean.charAt(i));
            }
            buffer = (buffer << 5) | value;
            bits += 5;
            if (bits >= 8) {
                out[pos++] = (byte) ((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        if (pos == 0) {
            throw new IllegalArgumentException("Base32-секрет слишком короткий");
        }
        if (pos != out.length) {
            byte[] trimmed = new byte[pos];
            System.arraycopy(out, 0, trimmed, 0, pos);
            return trimmed;
        }
        return out;
    }

    private static int base32Value(char c) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= '2' && c <= '7') {
            return c - '2' + 26;
        }
        return -1;
    }

    // ------------------------------------------------------------------ helpers

    private static String macName(String algorithm) {
        String alg = normalizeAlgorithm(algorithm);
        return "Hmac" + alg;
    }

    static String normalizeAlgorithm(String algorithm) {
        if (algorithm == null || algorithm.trim().isEmpty()) {
            return DEFAULT_ALGORITHM;
        }
        String value = algorithm.trim().toUpperCase(Locale.ROOT).replace("-", "").replace("_", "");
        if ("SHA1".equals(value) || "SHA256".equals(value) || "SHA512".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("Неподдерживаемый алгоритм: " + algorithm);
    }

    private static String keepBase32(String secret) {
        StringBuilder sb = new StringBuilder(secret.length());
        for (int i = 0; i < secret.length(); i++) {
            char c = secret.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                continue;
            }
            char up = Character.toUpperCase(c);
            if (up == '0') {
                up = 'O';
            } else if (up == '1') {
                up = 'I';
            } else if (up == '8') {
                up = 'B';
            }
            if (base32Value(up) >= 0) {
                sb.append(up);
            }
        }
        return sb.toString();
    }

    private static int parseInt(String value) {
        if (value == null || value.trim().isEmpty()) {
            return -1;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }

    private static String percentEncode(String value) {
        if (value == null) {
            return "";
        }
        byte[] bytes = Strings.utf8(value);
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i] & 0xFF;
            char c = (char) b;
            boolean unreserved = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~';
            if (unreserved || c == ':' || c == '@') {
                sb.append(c);
            } else {
                sb.append('%');
                sb.append(Character.toUpperCase(Character.forDigit((b >> 4) & 0x0F, 16)));
                sb.append(Character.toUpperCase(Character.forDigit(b & 0x0F, 16)));
            }
        }
        return sb.toString();
    }

    private static String percentDecode(String value, boolean plusAsSpace) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        byte[] buffer = new byte[value.length()];
        int n = 0;
        for (int i = 0; i < value.length(); ) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                int hi = Character.digit(value.charAt(i + 1), 16);
                int lo = Character.digit(value.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    buffer[n++] = (byte) ((hi << 4) | lo);
                    i += 3;
                    continue;
                }
            }
            if (plusAsSpace && c == '+') {
                buffer[n++] = (byte) ' ';
                i++;
                continue;
            }
            if (c < 0x80) {
                buffer[n++] = (byte) c;
                i++;
            } else {
                String chunk;
                if (Character.isHighSurrogate(c) && i + 1 < value.length()) {
                    chunk = value.substring(i, i + 2);
                    i += 2;
                } else {
                    chunk = String.valueOf(c);
                    i++;
                }
                byte[] utf8 = Strings.utf8(chunk);
                if (n + utf8.length > buffer.length) {
                    byte[] bigger = new byte[Math.max(buffer.length * 2, n + utf8.length)];
                    System.arraycopy(buffer, 0, bigger, 0, n);
                    buffer = bigger;
                }
                System.arraycopy(utf8, 0, buffer, n, utf8.length);
                n += utf8.length;
            }
        }
        try {
            return new String(buffer, 0, n, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return value;
        }
    }
}
