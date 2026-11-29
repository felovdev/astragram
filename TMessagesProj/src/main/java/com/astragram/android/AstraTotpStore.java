package com.astragram.android;

import com.astragram.core.config.AstraSettings;
import com.astragram.core.util.JsonLite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Encrypted list of TOTP entries stored in astraGram preferences. */
public final class AstraTotpStore {

    public static final class Entry {
        public String id = UUID.randomUUID().toString();
        public String label = "";
        public String issuer = "";
        public String secret = "";
        public String algorithm = "SHA1";
        public int digits = 6;
        public int period = 30;
    }

    private AstraTotpStore() {
    }

    public static List<Entry> load() {
        List<Entry> result = new ArrayList<>();
        String encrypted = AstraPreferences.settings().getString(AstraSettings.KEY_TOTP_ENCRYPTED, null);
        String json = AstraKeystore.decrypt(encrypted);
        if (json == null || json.isEmpty()) {
            return result;
        }
        try {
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
                Entry entry = new Entry();
                entry.id = JsonLite.optString(map, "id", UUID.randomUUID().toString());
                entry.label = JsonLite.optString(map, "label", "");
                entry.issuer = JsonLite.optString(map, "issuer", "");
                entry.secret = JsonLite.optString(map, "secret", "");
                entry.algorithm = JsonLite.optString(map, "algorithm", "SHA1");
                entry.digits = JsonLite.optInt(map, "digits", 6);
                entry.period = JsonLite.optInt(map, "period", 30);
                if (!entry.secret.isEmpty()) {
                    result.add(entry);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    public static void save(List<Entry> entries) {
        List<Object> list = new ArrayList<>();
        for (Entry entry : entries) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", entry.id);
            map.put("label", entry.label);
            map.put("issuer", entry.issuer);
            map.put("secret", entry.secret);
            map.put("algorithm", entry.algorithm);
            map.put("digits", entry.digits);
            map.put("period", entry.period);
            list.add(map);
        }
        String encrypted = AstraKeystore.encrypt(JsonLite.stringify(list));
        AstraPreferences.settings().setString(AstraSettings.KEY_TOTP_ENCRYPTED, encrypted);
    }

    public static void add(Entry entry) {
        List<Entry> entries = load();
        entries.add(entry);
        save(entries);
    }

    public static void remove(String id) {
        List<Entry> entries = load();
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).id.equals(id)) {
                entries.remove(i);
            }
        }
        save(entries);
    }
}
