package com.astragram.core.ai;

import com.astragram.core.util.JsonLite;
import com.astragram.core.util.Strings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * JSON manifest of model descriptors: the format the model manager downloads, validates and stores.
 *
 * <p>Canonical shape ({@link #toJson(List)}):</p>
 * <pre>
 * {"version":1,"models":[{"id":"whisper-tiny-int8","name":"Whisper Tiny (int8)",
 *   "kind":"ASR","url":"https://models.astragram.app/asr/ggml-tiny-q8_0.bin",
 *   "sha256":"...64 hex...","license":"MIT","fileName":"ggml-tiny-q8_0.bin",
 *   "sizeBytes":44040192,"minRamMb":512,"quantization":"int8 (q8_0)","priority":30}]}
 * </pre>
 *
 * <p>{@link #parse(String)} also accepts a bare array or a single object, ignores unknown fields,
 * skips entries without an id or with an unknown {@link ModelKind} (forward compatibility) and
 * never throws on garbage: a broken manifest yields an empty or partial list.</p>
 */
public final class ModelManifest {

    /** Manifest schema version written by {@link #toJson(List)}. */
    public static final int VERSION = 1;
    /** Licenses the model manager accepts; anything else is a validation error. */
    public static final List<String> KNOWN_LICENSES = Collections.unmodifiableList(Arrays.asList(
            "MIT", "Apache-2.0", "CC-BY-4.0", "CC-BY-SA-3.0", "CC-BY-SA-4.0",
            "MPL-2.0", "BSD-3-Clause", "LGPL-3.0", "AGPL-3.0"));

    private static final int MAX_SHA256 = 64;
    private static final long MAX_SIZE_BYTES = 8L * 1024L * 1024L * 1024L;
    private static final int MAX_RAM_MB = 65536;

    private ModelManifest() {
    }

    /** Parses a manifest; tolerant to null/empty/garbage input. */
    public static List<ModelDescriptor> parse(String json) {
        List<ModelDescriptor> result = new ArrayList<ModelDescriptor>();
        if (Strings.isBlank(json)) {
            return result;
        }
        Object root;
        try {
            root = JsonLite.parse(json);
        } catch (RuntimeException ignored) {
            return result;
        }
        List<Object> items = collectItems(root);
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            if (!(item instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) item;
            ModelDescriptor descriptor = fromMap(map);
            if (descriptor != null) {
                result.add(descriptor);
            }
        }
        return result;
    }

    /** Serialises descriptors into the canonical manifest object. */
    public static String toJson(List<ModelDescriptor> models) {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("version", VERSION);
        List<Object> items = new ArrayList<Object>();
        if (models != null) {
            for (int i = 0; i < models.size(); i++) {
                ModelDescriptor model = models.get(i);
                if (model == null) {
                    continue;
                }
                Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("id", model.id);
                item.put("name", model.name);
                item.put("kind", model.kind == null ? "" : model.kind.name());
                item.put("url", model.url);
                item.put("sha256", model.sha256);
                item.put("license", model.license);
                item.put("fileName", model.fileName);
                item.put("sizeBytes", model.sizeBytes);
                item.put("minRamMb", model.minRamMb);
                item.put("quantization", model.quantization);
                item.put("priority", model.priority);
                items.add(item);
            }
        }
        root.put("models", items);
        return JsonLite.stringify(root);
    }

    /**
     * Checks one descriptor and returns problem codes in Latin (empty list = valid).
     * Codes are stable and machine-readable; the UI maps them to Russian strings.
     */
    public static List<String> validate(ModelDescriptor d) {
        List<String> problems = new ArrayList<String>();
        if (d == null) {
            problems.add("model.null");
            return problems;
        }
        if (d.id.isEmpty()) {
            problems.add("id.empty");
        } else {
            if (d.id.length() < 2 || d.id.length() > 64) {
                problems.add("id.length");
            }
            if (!isValidId(d.id)) {
                problems.add("id.charset");
            }
        }
        if (d.name.trim().isEmpty()) {
            problems.add("name.empty");
        } else if (d.name.length() > 128) {
            problems.add("name.length");
        }
        if (d.kind == null) {
            problems.add("kind.null");
        }
        validateUrl(d.url, problems);
        if (d.sha256.length() != MAX_SHA256) {
            problems.add("sha256.length");
        } else if (!isHex(d.sha256)) {
            problems.add("sha256.hex");
        }
        if (d.license.trim().isEmpty()) {
            problems.add("license.empty");
        } else if (!KNOWN_LICENSES.contains(d.license)) {
            problems.add("license.unknown");
        }
        if (d.fileName.trim().isEmpty()) {
            problems.add("fileName.empty");
        } else {
            if (d.fileName.indexOf('/') >= 0 || d.fileName.indexOf('\\') >= 0) {
                problems.add("fileName.path");
            }
            if (d.fileName.contains("..") || d.fileName.startsWith(".")) {
                problems.add("fileName.traversal");
            }
            if (d.fileName.length() > 128) {
                problems.add("fileName.length");
            }
        }
        if (d.sizeBytes <= 0L || d.sizeBytes > MAX_SIZE_BYTES) {
            problems.add("size.range");
        }
        if (d.minRamMb < 0 || d.minRamMb > MAX_RAM_MB) {
            problems.add("ram.range");
        }
        if (d.quantization.trim().isEmpty()) {
            problems.add("quantization.empty");
        } else if (d.quantization.length() > 48) {
            problems.add("quantization.length");
        }
        if (d.priority < 0 || d.priority > 10000) {
            problems.add("priority.range");
        }
        return problems;
    }

    private static void validateUrl(String url, List<String> problems) {
        if (url.trim().isEmpty()) {
            problems.add("url.empty");
            return;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://")) {
            problems.add("url.scheme");
            return;
        }
        String rest = url.substring("https://".length());
        int slash = rest.indexOf('/');
        String host = slash < 0 ? rest : rest.substring(0, slash);
        if (host.isEmpty() || host.indexOf('.') <= 0 || host.indexOf(' ') >= 0) {
            problems.add("url.host");
        }
        if (slash < 0 || slash == rest.length() - 1) {
            problems.add("url.path");
        }
    }

    private static boolean isValidId(String id) {
        char first = id.charAt(0);
        if (!(first >= 'a' && first <= 'z') && !(first >= '0' && first <= '9')) {
            return false;
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean isHex(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> collectItems(Object root) {
        if (root instanceof List) {
            return (List<Object>) root;
        }
        if (root instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) root;
            Object models = map.get("models");
            if (models instanceof List) {
                return (List<Object>) models;
            }
            if (map.containsKey("id")) {
                List<Object> single = new ArrayList<Object>(1);
                single.add(map);
                return single;
            }
        }
        return new ArrayList<Object>();
    }

    private static ModelDescriptor fromMap(Map<String, Object> map) {
        String id = firstNonBlank(map, "id");
        if (id.isEmpty()) {
            return null;
        }
        ModelKind kind = parseKind(firstNonBlank(map, "kind"));
        if (kind == null) {
            return null;
        }
        return new ModelDescriptor(
                id,
                firstNonBlank(map, "name"),
                kind,
                firstNonBlank(map, "url"),
                firstNonBlank(map, "sha256", "sha"),
                firstNonBlank(map, "license"),
                firstNonBlank(map, "fileName", "file_name"),
                JsonLite.optLong(map, "sizeBytes", JsonLite.optLong(map, "size_bytes",
                        JsonLite.optLong(map, "size", 0L))),
                JsonLite.optInt(map, "minRamMb", JsonLite.optInt(map, "min_ram_mb", 0)),
                firstNonBlank(map, "quantization", "quant"),
                JsonLite.optInt(map, "priority", 100));
    }

    private static String firstNonBlank(Map<String, Object> map, String... keys) {
        for (int i = 0; i < keys.length; i++) {
            Object value = map.get(keys[i]);
            if (value instanceof String && Strings.notBlank((String) value)) {
                return ((String) value).trim();
            }
            if (value instanceof Number) {
                return String.valueOf(value);
            }
        }
        return "";
    }

    private static ModelKind parseKind(String raw) {
        if (raw.isEmpty()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        try {
            return ModelKind.valueOf(normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
