package com.astragram.android;

import android.content.SharedPreferences;

import com.astragram.core.config.AstraSettings;
import com.astragram.core.config.AstraSettingsStore;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * SharedPreferences-backed store for astraGram. Values are exported with a type prefix so that
 * {@link #getAll()} / {@link #putAll(Map)} can round-trip booleans, numbers and string sets.
 */
public final class AstraPreferences implements AstraSettingsStore {

    private static volatile AstraPreferences instance;

    private final SharedPreferences preferences;
    private final SharedPreferences.Editor editor;

    private AstraPreferences() {
        preferences = ApplicationLoader.applicationContext
                .getSharedPreferences(AstraSettings.STORE_NAME, android.content.Context.MODE_PRIVATE);
        editor = preferences.edit();
    }

    public static AstraPreferences getInstance() {
        AstraPreferences local = instance;
        if (local == null) {
            synchronized (AstraPreferences.class) {
                local = instance;
                if (local == null) {
                    instance = local = new AstraPreferences();
                }
            }
        }
        return local;
    }

    public static AstraSettings settings() {
        return new AstraSettings(getInstance());
    }

    public SharedPreferences raw() {
        return preferences;
    }

    @Override
    public boolean getBoolean(String key, boolean def) {
        try {
            return preferences.getBoolean(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public int getInt(String key, int def) {
        try {
            return preferences.getInt(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public long getLong(String key, long def) {
        try {
            return preferences.getLong(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public float getFloat(String key, float def) {
        try {
            return preferences.getFloat(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public String getString(String key, String def) {
        try {
            return preferences.getString(key, def);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public Set<String> getStringSet(String key, Set<String> def) {
        try {
            Set<String> value = preferences.getStringSet(key, null);
            return value == null ? def : new HashSet<>(value);
        } catch (ClassCastException e) {
            return def;
        }
    }

    @Override
    public void putBoolean(String key, boolean value) {
        editor.putBoolean(key, value).apply();
    }

    @Override
    public void putInt(String key, int value) {
        editor.putInt(key, value).apply();
    }

    @Override
    public void putLong(String key, long value) {
        editor.putLong(key, value).apply();
    }

    @Override
    public void putFloat(String key, float value) {
        editor.putFloat(key, value).apply();
    }

    @Override
    public void putString(String key, String value) {
        if (value == null) {
            editor.remove(key).apply();
        } else {
            editor.putString(key, value).apply();
        }
    }

    @Override
    public void putStringSet(String key, Set<String> value) {
        editor.putStringSet(key, new HashSet<>(value)).apply();
    }

    @Override
    public void remove(String key) {
        editor.remove(key).apply();
    }

    @Override
    public Map<String, String> getAll() {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            result.put(entry.getKey(), encode(entry.getValue()));
        }
        return result;
    }

    @Override
    public void putAll(Map<String, String> values) {
        Map<String, Object> typed = new HashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            Object decoded = decode(entry.getValue());
            if (decoded != null) {
                typed.put(entry.getKey(), decoded);
            }
        }
        SharedPreferences.Editor batch = preferences.edit();
        for (Map.Entry<String, Object> entry : typed.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) {
                batch.putBoolean(entry.getKey(), (Boolean) value);
            } else if (value instanceof Integer) {
                batch.putInt(entry.getKey(), (Integer) value);
            } else if (value instanceof Long) {
                batch.putLong(entry.getKey(), (Long) value);
            } else if (value instanceof Float) {
                batch.putFloat(entry.getKey(), (Float) value);
            } else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> set = (Set<String>) value;
                batch.putStringSet(entry.getKey(), new HashSet<>(set));
            } else {
                batch.putString(entry.getKey(), String.valueOf(value));
            }
        }
        batch.apply();
    }

    @Override
    public void clear() {
        preferences.edit().clear().apply();
    }

    @Override
    public Set<String> keys() {
        return new HashSet<>(preferences.getAll().keySet());
    }

    private static String encode(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean) {
            return "b:" + value;
        }
        if (value instanceof Integer) {
            return "i:" + value;
        }
        if (value instanceof Long) {
            return "l:" + value;
        }
        if (value instanceof Float) {
            return "f:" + value;
        }
        if (value instanceof Set) {
            StringBuilder sb = new StringBuilder("set:");
            boolean first = true;
            for (Object item : (Set<?>) value) {
                if (!first) {
                    sb.append('\u0001');
                }
                first = false;
                sb.append(item);
            }
            return sb.toString();
        }
        return "s:" + value;
    }

    private static Object decode(String encoded) {
        if (encoded == null || encoded.length() < 2) {
            return null;
        }
        String type = encoded.substring(0, 2);
        String value = encoded.substring(2);
        try {
            switch (type) {
                case "b:":
                    return Boolean.parseBoolean(value);
                case "i:":
                    return Integer.parseInt(value);
                case "l:":
                    return Long.parseLong(value);
                case "f:":
                    return Float.parseFloat(value);
                case "set:":
                    Set<String> set = new HashSet<>();
                    if (!value.isEmpty()) {
                        for (String item : value.split("\u0001", -1)) {
                            set.add(item);
                        }
                    }
                    return set;
                case "s:":
                    return value;
                default:
                    return encoded;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
