package com.astragram.core.security;

import com.astragram.core.util.Strings;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password-protected AES-256-GCM vault.
 *
 * <p>Container format (big-endian bytes, no length prefixes):
 * {@code "AGV1" | salt[16] | iv[12] | ciphertext+tag[16..]}. The key is derived with
 * PBKDF2-HMAC-SHA256, 120000 iterations and a fresh random 16-byte salt; every encryption uses a
 * fresh 12-byte IV. Wrong password or any modification of the container fails GCM authentication
 * and raises {@link GeneralSecurityException}.</p>
 */
public final class SecureVault {

    private static final byte[] MAGIC = {'A', 'G', 'V', '1'};
    private static final int MAGIC_LEN = 4;
    private static final int SALT_LEN = 16;
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_LEN = 16;
    private static final int KEY_BITS = 256;
    private static final int ITERATIONS = 120000;
    private static final int MIN_CONTAINER = MAGIC_LEN + SALT_LEN + IV_LEN + TAG_LEN;
    private static final int MAX_RANDOM = 1 << 20;
    private static final String KDF = "PBKDF2WithHmacSHA256";
    private static final String TRANSFORM = "AES/GCM/NoPadding";

    private static final SecureRandom RANDOM = new SecureRandom();

    private SecureVault() {
    }

    // ------------------------------------------------------------------ public API

    public static byte[] encrypt(byte[] plaintext, char[] password) throws GeneralSecurityException {
        if (plaintext == null) {
            throw new IllegalArgumentException("Нет данных для шифрования");
        }
        requirePassword(password);
        byte[] salt = newSalt();
        byte[] iv = randomBytes(IV_LEN);
        byte[] key = deriveKey(password, salt);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);
            byte[] container = new byte[MAGIC_LEN + SALT_LEN + IV_LEN + ciphertext.length];
            System.arraycopy(MAGIC, 0, container, 0, MAGIC_LEN);
            System.arraycopy(salt, 0, container, MAGIC_LEN, SALT_LEN);
            System.arraycopy(iv, 0, container, MAGIC_LEN + SALT_LEN, IV_LEN);
            System.arraycopy(ciphertext, 0, container, MAGIC_LEN + SALT_LEN + IV_LEN,
                    ciphertext.length);
            return container;
        } finally {
            wipe(key);
        }
    }

    public static byte[] decrypt(byte[] container, char[] password) throws GeneralSecurityException {
        requirePassword(password);
        if (container == null || container.length < MIN_CONTAINER) {
            throw new IllegalArgumentException("Контейнер повреждён или слишком короткий");
        }
        if (!isContainer(container)) {
            throw new IllegalArgumentException("Неизвестный формат контейнера (ожидался AGV1)");
        }
        byte[] salt = new byte[SALT_LEN];
        byte[] iv = new byte[IV_LEN];
        System.arraycopy(container, MAGIC_LEN, salt, 0, SALT_LEN);
        System.arraycopy(container, MAGIC_LEN + SALT_LEN, iv, 0, IV_LEN);
        int offset = MAGIC_LEN + SALT_LEN + IV_LEN;
        byte[] ciphertext = new byte[container.length - offset];
        System.arraycopy(container, offset, ciphertext, 0, ciphertext.length);
        byte[] key = deriveKey(password, salt);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            try {
                return cipher.doFinal(ciphertext);
            } catch (GeneralSecurityException e) {
                throw new GeneralSecurityException(
                        "Неверный пароль или контейнер повреждён", e);
            }
        } finally {
            wipe(key);
            wipe(ciphertext);
        }
    }

    public static String encryptString(String plaintext, char[] password)
            throws GeneralSecurityException {
        if (plaintext == null) {
            throw new IllegalArgumentException("Нет строки для шифрования");
        }
        return base64Encode(encrypt(Strings.utf8(plaintext), password));
    }

    public static String decryptString(String container, char[] password)
            throws GeneralSecurityException {
        if (container == null || container.trim().isEmpty()) {
            throw new IllegalArgumentException("Пустой контейнер");
        }
        byte[] decoded = base64Decode(stripWhitespace(container));
        try {
            return utf8(decrypt(decoded, password));
        } finally {
            wipe(decoded);
        }
    }

    public static byte[] newSalt() {
        return randomBytes(SALT_LEN);
    }

    public static byte[] randomBytes(int n) {
        if (n < 0) {
            throw new IllegalArgumentException("Отрицательный размер");
        }
        if (n > MAX_RANDOM) {
            throw new IllegalArgumentException("Слишком большой запрос случайных байт");
        }
        if (n == 0) {
            return new byte[0];
        }
        byte[] out = new byte[n];
        RANDOM.nextBytes(out);
        return out;
    }

    public static void wipe(byte[] data) {
        if (data == null) {
            return;
        }
        for (int i = 0; i < data.length; i++) {
            data[i] = 0;
        }
    }

    /** Also wipes a mutable password buffer; the caller decides whether to use it. */
    public static void wipe(char[] data) {
        if (data == null) {
            return;
        }
        for (int i = 0; i < data.length; i++) {
            data[i] = '\0';
        }
    }

    public static boolean isContainer(byte[] data) {
        if (data == null || data.length < MAGIC_LEN) {
            return false;
        }
        for (int i = 0; i < MAGIC_LEN; i++) {
            if (data[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ internals

    private static void requirePassword(char[] password) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Пароль не может быть пустым");
        }
    }

    private static byte[] deriveKey(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF);
            byte[] key = factory.generateSecret(spec).getEncoded();
            if (key == null || key.length != KEY_BITS / 8) {
                throw new GeneralSecurityException("Не удалось вывести ключ");
            }
            return key;
        } catch (GeneralSecurityException e) {
            // Android 7.x has no PBKDF2WithHmacSHA256 provider; the manual routine below is the
            // same RFC 2898 construction and keeps containers interoperable.
            return pbkdf2HmacSha256(password, salt);
        } finally {
            spec.clearPassword();
        }
    }

    /** Pure-Java PBKDF2-HMAC-SHA256 fallback (same output as the JCE provider). */
    static byte[] pbkdf2HmacSha256(char[] password, byte[] salt) throws GeneralSecurityException {
        byte[] passwordBytes = utf8(password);
        byte[] saltBlock = new byte[salt.length + 4];
        System.arraycopy(salt, 0, saltBlock, 0, salt.length);
        byte[] result = new byte[KEY_BITS / 8];
        int hLen = 32;
        int blocks = (result.length + hLen - 1) / hLen;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            for (int block = 1; block <= blocks; block++) {
                saltBlock[salt.length] = (byte) (block >>> 24);
                saltBlock[salt.length + 1] = (byte) (block >>> 16);
                saltBlock[salt.length + 2] = (byte) (block >>> 8);
                saltBlock[salt.length + 3] = (byte) block;
                mac.init(new SecretKeySpec(passwordBytes, "HmacSHA256"));
                byte[] u = mac.doFinal(saltBlock);
                byte[] t = u.clone();
                for (int iteration = 1; iteration < ITERATIONS; iteration++) {
                    u = mac.doFinal(u);
                    for (int i = 0; i < t.length; i++) {
                        t[i] ^= u[i];
                    }
                }
                int offset = (block - 1) * hLen;
                System.arraycopy(t, 0, result, offset, Math.min(hLen, result.length - offset));
                wipe(u);
                wipe(t);
            }
            return result;
        } finally {
            wipe(passwordBytes);
            wipe(saltBlock);
        }
    }

    private static byte[] utf8(char[] chars) {
        int length = 0;
        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            if (c < 0x80) {
                length += 1;
            } else if (c < 0x800) {
                length += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < chars.length
                    && Character.isLowSurrogate(chars[i + 1])) {
                length += 4;
                i++;
            } else {
                length += 3;
            }
        }
        byte[] out = new byte[length];
        int pos = 0;
        for (int i = 0; i < chars.length; i++) {
            int c = chars[i];
            if (c < 0x80) {
                out[pos++] = (byte) c;
            } else if (c < 0x800) {
                out[pos++] = (byte) (0xC0 | (c >> 6));
                out[pos++] = (byte) (0x80 | (c & 0x3F));
            } else if (Character.isHighSurrogate((char) c) && i + 1 < chars.length
                    && Character.isLowSurrogate(chars[i + 1])) {
                int codePoint = Character.toCodePoint((char) c, chars[++i]);
                out[pos++] = (byte) (0xF0 | (codePoint >> 18));
                out[pos++] = (byte) (0x80 | ((codePoint >> 12) & 0x3F));
                out[pos++] = (byte) (0x80 | ((codePoint >> 6) & 0x3F));
                out[pos++] = (byte) (0x80 | (codePoint & 0x3F));
            } else {
                out[pos++] = (byte) (0xE0 | (c >> 12));
                out[pos++] = (byte) (0x80 | ((c >> 6) & 0x3F));
                out[pos++] = (byte) (0x80 | (c & 0x3F));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ base64 (no API-26 dependency)

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final int[] B64_INV = buildBase64Inverse();

    private static String base64Encode(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length + 2) / 3 * 4);
        int i = 0;
        while (i + 2 < data.length) {
            int value = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8) | (data[i + 2] & 0xFF);
            sb.append(B64[(value >>> 18) & 0x3F]);
            sb.append(B64[(value >>> 12) & 0x3F]);
            sb.append(B64[(value >>> 6) & 0x3F]);
            sb.append(B64[value & 0x3F]);
            i += 3;
        }
        int remaining = data.length - i;
        if (remaining == 1) {
            int value = (data[i] & 0xFF) << 16;
            sb.append(B64[(value >>> 18) & 0x3F]);
            sb.append(B64[(value >>> 12) & 0x3F]);
            sb.append("==");
        } else if (remaining == 2) {
            int value = ((data[i] & 0xFF) << 16) | ((data[i + 1] & 0xFF) << 8);
            sb.append(B64[(value >>> 18) & 0x3F]);
            sb.append(B64[(value >>> 12) & 0x3F]);
            sb.append(B64[(value >>> 6) & 0x3F]);
            sb.append('=');
        }
        return sb.toString();
    }

    private static byte[] base64Decode(String text) {
        if (text == null || text.isEmpty()) {
            throw new IllegalArgumentException("Пустой Base64");
        }
        byte[] out = new byte[text.length() * 3 / 4 + 3];
        int pos = 0;
        int buffer = 0;
        int bits = 0;
        int padding = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=') {
                padding++;
                continue;
            }
            if (c > 0x7F) {
                throw new IllegalArgumentException("Некорректный символ Base64");
            }
            int value = B64_INV[c];
            if (value < 0) {
                throw new IllegalArgumentException("Некорректный символ Base64");
            }
            if (padding > 0) {
                throw new IllegalArgumentException("Данные после padding в Base64");
            }
            buffer = (buffer << 6) | value;
            bits += 6;
            if (bits >= 8) {
                out[pos++] = (byte) ((buffer >> (bits - 8)) & 0xFF);
                bits -= 8;
            }
        }
        if (padding > 2) {
            throw new IllegalArgumentException("Слишком много padding в Base64");
        }
        if ((text.length() & 3) != 0) {
            throw new IllegalArgumentException("Длина Base64 не кратна 4");
        }
        byte[] result = new byte[pos];
        System.arraycopy(out, 0, result, 0, pos);
        return result;
    }

    private static int[] buildBase64Inverse() {
        int[] inverse = new int[128];
        for (int i = 0; i < inverse.length; i++) {
            inverse[i] = -1;
        }
        for (int i = 0; i < B64.length; i++) {
            inverse[B64[i]] = i;
        }
        return inverse;
    }

    private static String utf8(byte[] bytes) throws GeneralSecurityException {
        try {
            return new String(bytes, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new GeneralSecurityException("UTF-8 недоступен", e);
        }
    }

    private static String stripWhitespace(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
