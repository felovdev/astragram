package com.astragram.core.config;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Abstraction over a key/value store. The Android layer implements it with SharedPreferences,
 * tests use an in-memory map. Keeping this interface in core makes settings logic testable.
 */
public interface AstraSettingsStore {

    boolean getBoolean(String key, boolean def);

    int getInt(String key, int def);

    long getLong(String key, long def);

    float getFloat(String key, float def);

    String getString(String key, String def);

    Set<String> getStringSet(String key, Set<String> def);

    void putBoolean(String key, boolean value);

    void putInt(String key, int value);

    void putLong(String key, long value);

    void putFloat(String key, float value);

    void putString(String key, String value);

    void putStringSet(String key, Set<String> value);

    void remove(String key);

    Map<String, String> getAll();

    void putAll(Map<String, String> values);

    void clear();

    Set<String> keys();

    static AstraSettingsStore empty() {
        return new AstraSettingsStore() {
            @Override
            public boolean getBoolean(String key, boolean def) {
                return def;
            }

            @Override
            public int getInt(String key, int def) {
                return def;
            }

            @Override
            public long getLong(String key, long def) {
                return def;
            }

            @Override
            public float getFloat(String key, float def) {
                return def;
            }

            @Override
            public String getString(String key, String def) {
                return def;
            }

            @Override
            public Set<String> getStringSet(String key, Set<String> def) {
                return def;
            }

            @Override
            public void putBoolean(String key, boolean value) {
            }

            @Override
            public void putInt(String key, int value) {
            }

            @Override
            public void putLong(String key, long value) {
            }

            @Override
            public void putFloat(String key, float value) {
            }

            @Override
            public void putString(String key, String value) {
            }

            @Override
            public void putStringSet(String key, Set<String> value) {
            }

            @Override
            public void remove(String key) {
            }

            @Override
            public Map<String, String> getAll() {
                return Collections.emptyMap();
            }

            @Override
            public void putAll(Map<String, String> values) {
            }

            @Override
            public void clear() {
            }

            @Override
            public Set<String> keys() {
                return Collections.emptySet();
            }
        };
    }
}
