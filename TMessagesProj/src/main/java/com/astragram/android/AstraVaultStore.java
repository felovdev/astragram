package com.astragram.android;

import com.astragram.core.security.SecureVault;
import com.astragram.core.util.JsonLite;

import org.telegram.messenger.ApplicationLoader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Encrypted file vault. Each file is stored as an AES-GCM container in app-private storage;
 * the index (names, sizes, timestamps) is encrypted with the same PIN. A .nomedia marker keeps
 * everything out of the gallery.
 */
public final class AstraVaultStore {

    private static final String DIR = "astra_vault";
    private static final String INDEX = "index.enc";
    private static final String NOMEDIA = ".nomedia";

    public static final class Item {
        public String id;
        public String name;
        public long size;
        public long addedAt;
        public String mime;
    }

    private AstraVaultStore() {
    }

    public static File dir() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), DIR);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        File nomedia = new File(dir, NOMEDIA);
        if (!nomedia.exists()) {
            try {
                //noinspection ResultOfMethodCallIgnored
                nomedia.createNewFile();
            } catch (IOException ignored) {
            }
        }
        return dir;
    }

    public static boolean hasVault() {
        String verifier = AstraPreferences.settings().getString(
                com.astragram.core.config.AstraSettings.KEY_VAULT_VERIFIER, null);
        return verifier != null;
    }

    public static void setup(char[] pin) throws Exception {
        String verifier = SecureVault.encryptString("astra-vault-ok", pin);
        AstraPreferences.settings().setString(
                com.astragram.core.config.AstraSettings.KEY_VAULT_VERIFIER, verifier);
        AstraPreferences.settings().setBoolean(
                com.astragram.core.config.AstraSettings.KEY_VAULT_ENABLED, true);
        saveIndex(new ArrayList<Item>(), pin);
    }

    public static boolean unlock(char[] pin) {
        String verifier = AstraPreferences.settings().getString(
                com.astragram.core.config.AstraSettings.KEY_VAULT_VERIFIER, null);
        if (verifier == null) {
            return false;
        }
        try {
            String value = SecureVault.decryptString(verifier, pin);
            return "astra-vault-ok".equals(value);
        } catch (Throwable t) {
            return false;
        }
    }

    public static List<Item> loadIndex(char[] pin) {
        List<Item> result = new ArrayList<>();
        File index = new File(dir(), INDEX);
        if (!index.isFile()) {
            return result;
        }
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(new FileInputStream(index), "UTF-8"))) {
            StringBuilder encoded = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                encoded.append(line);
            }
            String json = SecureVault.decryptString(encoded.toString(), pin);
            Object parsed = JsonLite.parse(json);
            if (!(parsed instanceof List)) {
                return result;
            }
            for (Object item : (List<?>) parsed) {
                if (!(item instanceof Map)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) item;
                Item entry = new Item();
                entry.id = JsonLite.optString(map, "id", "");
                entry.name = JsonLite.optString(map, "name", "file");
                entry.size = JsonLite.optLong(map, "size", 0);
                entry.addedAt = JsonLite.optLong(map, "added", 0);
                entry.mime = JsonLite.optString(map, "mime", "application/octet-stream");
                if (!entry.id.isEmpty()) {
                    result.add(entry);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    public static void saveIndex(List<Item> items, char[] pin) {
        List<Object> list = new ArrayList<>();
        for (Item item : items) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", item.id);
            map.put("name", item.name);
            map.put("size", item.size);
            map.put("added", item.addedAt);
            map.put("mime", item.mime);
            list.add(map);
        }
        try {
            String json = JsonLite.stringify(list);
            String encrypted = SecureVault.encryptString(json, pin);
            try (java.io.Writer writer = new java.io.OutputStreamWriter(
                    new FileOutputStream(new File(dir(), INDEX)), "UTF-8")) {
                writer.write(encrypted);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void importFile(InputStream input, String name, String mime, char[] pin,
                                  List<Item> items) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[64 * 1024];
        int count;
        while ((count = input.read(chunk)) > 0) {
            buffer.write(chunk, 0, count);
        }
        byte[] plain = buffer.toByteArray();
        byte[] encrypted = SecureVault.encrypt(plain, pin);
        SecureVault.wipe(plain);
        Item item = new Item();
        item.id = UUID.randomUUID().toString();
        item.name = name == null || name.isEmpty() ? "file" : name;
        item.size = encrypted.length;
        item.addedAt = System.currentTimeMillis();
        item.mime = mime == null ? "application/octet-stream" : mime;
        try (FileOutputStream output = new FileOutputStream(new File(dir(), item.id + ".agv"))) {
            output.write(encrypted);
        }
        items.add(item);
        saveIndex(items, pin);
    }

    public static byte[] readItem(Item item, char[] pin) throws Exception {
        File file = new File(dir(), item.id + ".agv");
        byte[] encrypted = new byte[(int) Math.min(Integer.MAX_VALUE, file.length())];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            int count;
            while (offset < encrypted.length
                    && (count = input.read(encrypted, offset, encrypted.length - offset)) > 0) {
                offset += count;
            }
        }
        return SecureVault.decrypt(encrypted, pin);
    }

    public static void delete(Item item, char[] pin, List<Item> items) {
        File file = new File(dir(), item.id + ".agv");
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id.equals(item.id)) {
                items.remove(i);
            }
        }
        saveIndex(items, pin);
    }

    public static void clearAll(char[] pin) {
        File[] files = dir().listFiles();
        if (files != null) {
            for (File file : files) {
                if (!NOMEDIA.equals(file.getName())) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
        saveIndex(new ArrayList<Item>(), pin);
    }
}
