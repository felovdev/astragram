package com.astragram.android;

import com.astragram.core.util.JsonLite;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Local text archive for edited/deleted messages and cleared chats. Media files are not copied;
 * their type is stored as a placeholder because Telegram does not expose an edit history and a
 * deleted file can already be gone from the cache.
 */
public final class AstraMessageArchive implements NotificationCenter.NotificationCenterDelegate {

    private static final String KEY = "astra_history_v1";
    private static final int MAX_DELETED = 300;
    private static final int MAX_EDITS = 300;
    private static final int MAX_TEXT = 8000;
    private static volatile boolean installed;
    private static final AstraMessageArchive INSTANCE = new AstraMessageArchive();

    private AstraMessageArchive() {
    }

    public static final class Version {
        public long time;
        public String text;
    }

    public static final class Deleted {
        public long chatId;
        public int messageId;
        public String chatTitle = "";
        public String text = "";
        public long date;
        public long deletedAt;
        public String kind = "text";
    }

    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                NotificationCenter.getInstance(account).addObserver(INSTANCE,
                        NotificationCenter.didReceiveNewMessages);
                NotificationCenter.getInstance(account).addObserver(INSTANCE,
                        NotificationCenter.messageReceivedByServer);
                NotificationCenter.getInstance(account).addObserver(INSTANCE,
                        NotificationCenter.messagesDeleted);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        try {
            if (id == NotificationCenter.didReceiveNewMessages && args.length >= 2
                    && args[0] instanceof Long && args[1] instanceof ArrayList) {
                long dialogId = (Long) args[0];
                @SuppressWarnings("unchecked")
                ArrayList<MessageObject> messages = (ArrayList<MessageObject>) args[1];
                for (MessageObject message : messages) {
                    if (message != null && message.messageOwner != null && !message.isOut()) {
                        remember(account, dialogId, message.messageOwner, false);
                    }
                }
            } else if (id == NotificationCenter.messageReceivedByServer && args.length >= 3
                    && args[2] instanceof TLRPC.Message) {
                long dialogId = args.length > 3 && args[3] instanceof Long ? (Long) args[3] : 0;
                remember(account, dialogId, (TLRPC.Message) args[2], true);
            } else if (id == NotificationCenter.messagesDeleted && args.length >= 2
                    && args[0] instanceof ArrayList) {
                long channelId = args[1] instanceof Long ? (Long) args[1] : 0;
                @SuppressWarnings("unchecked")
                ArrayList<Integer> ids = (ArrayList<Integer>) args[0];
                long dialogId = channelId != 0 ? -channelId : 0;
                for (Integer msgId : ids) {
                    markDeleted(account, dialogId, msgId == null ? 0 : msgId);
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static String key(long dialogId, int messageId) {
        return dialogId + ":" + messageId;
    }

    private static void remember(int account, long dialogId, TLRPC.Message message, boolean outgoing) {
        if (message == null || message.id == 0) {
            return;
        }
        Map<String, Object> root = load();
        Map<String, Object> messages = JsonLite.optObject(root, "messages");
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("c", dialogId);
        item.put("i", message.id);
        item.put("t", body(message));
        item.put("d", message.date);
        item.put("title", title(account, dialogId));
        item.put("k", kind(message));
        item.put("out", outgoing);
        messages.put(key(dialogId, message.id), item);
        root.put("messages", messages);
        save(root);
    }

    /** Called from MessagesController when an edit update is processed. */
    public static void recordEdit(int account, TLRPC.Message message) {
        if (message == null || message.id == 0) {
            return;
        }
        long dialogId = org.telegram.messenger.MessageObject.getDialogId(message);
        Map<String, Object> root = load();
        Map<String, Object> messages = JsonLite.optObject(root, "messages");
        Map<String, Object> edits = JsonLite.optObject(root, "edits");
        String key = key(dialogId, message.id);
        List<Object> versions;
        Object existing = edits.get(key);
        if (existing instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) existing;
            versions = JsonLite.optArray(map, "v");
        } else {
            versions = new ArrayList<>();
            Map<String, Object> baseline = messages.get(key) instanceof Map
                    ? (Map<String, Object>) messages.get(key) : null;
            if (baseline != null) {
                Map<String, Object> first = new LinkedHashMap<>();
                first.put("t", JsonLite.optLong(baseline, "d", 0) * 1000L);
                first.put("x", JsonLite.optString(baseline, "t", ""));
                versions.add(first);
            }
        }
        String newText = body(message);
        if (newText != null && !newText.isEmpty()) {
            Map<String, Object> version = new LinkedHashMap<>();
            version.put("t", System.currentTimeMillis());
            version.put("x", trim(newText));
            versions.add(version);
        }
        Map<String, Object> edit = new LinkedHashMap<>();
        edit.put("c", dialogId);
        edit.put("i", message.id);
        edit.put("title", title(account, dialogId));
        edit.put("v", versions);
        edits.put(key, edit);
        trimMap(edits, MAX_EDITS);
        root.put("edits", edits);
        root.put("messages", messages);
        save(root);
    }

    private static void markDeleted(int account, long dialogId, int messageId) {
        Map<String, Object> root = load();
        Map<String, Object> messages = JsonLite.optObject(root, "messages");
        Map<String, Object> candidate = null;
        String foundKey = null;
        if (dialogId != 0) {
            Object exact = messages.get(key(dialogId, messageId));
            if (exact instanceof Map) {
                candidate = (Map<String, Object>) exact;
                foundKey = key(dialogId, messageId);
            }
        }
        if (candidate == null) {
            for (Map.Entry<String, Object> entry : messages.entrySet()) {
                if (entry.getKey().endsWith(":" + messageId) && entry.getValue() instanceof Map) {
                    candidate = (Map<String, Object>) entry.getValue();
                    foundKey = entry.getKey();
                    break;
                }
            }
        }
        Map<String, Object> deleted = new LinkedHashMap<>();
        deleted.put("c", candidate == null ? dialogId : JsonLite.optLong(candidate, "c", dialogId));
        deleted.put("i", messageId);
        deleted.put("title", candidate == null
                ? (dialogId != 0 ? title(account, dialogId) : "Удалённая переписка")
                : JsonLite.optString(candidate, "title", ""));
        deleted.put("x", candidate == null ? "[текст недоступен]" : JsonLite.optString(candidate, "t", ""));
        deleted.put("d", candidate == null ? 0 : JsonLite.optLong(candidate, "d", 0));
        deleted.put("at", System.currentTimeMillis());
        deleted.put("k", candidate == null ? "text" : JsonLite.optString(candidate, "k", "text"));
        List<Object> list = JsonLite.optArray(root, "deleted");
        list.add(0, deleted);
        while (list.size() > MAX_DELETED) {
            list.remove(list.size() - 1);
        }
        root.put("deleted", list);
        if (foundKey != null) {
            messages.remove(foundKey);
        }
        root.put("messages", messages);
        save(root);
    }

    public static boolean hasEdits(long dialogId, int messageId) {
        Map<String, Object> edits = JsonLite.optObject(load(), "edits");
        return edits.containsKey(key(dialogId, messageId));
    }

    public static List<Version> versions(long dialogId, int messageId) {
        List<Version> result = new ArrayList<>();
        Object value = JsonLite.optObject(load(), "edits").get(key(dialogId, messageId));
        if (!(value instanceof Map)) {
            return result;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) value;
        for (Object item : JsonLite.optArray(map, "v")) {
            if (!(item instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> entry = (Map<String, Object>) item;
            Version version = new Version();
            version.time = JsonLite.optLong(entry, "t", 0);
            version.text = JsonLite.optString(entry, "x", "");
            result.add(version);
        }
        return result;
    }

    public static List<Deleted> deleted() {
        List<Deleted> result = new ArrayList<>();
        for (Object item : JsonLite.optArray(load(), "deleted")) {
            if (!(item instanceof Map)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) item;
            Deleted entry = new Deleted();
            entry.chatId = JsonLite.optLong(map, "c", 0);
            entry.messageId = JsonLite.optInt(map, "i", 0);
            entry.chatTitle = JsonLite.optString(map, "title", "");
            entry.text = JsonLite.optString(map, "x", "");
            entry.date = JsonLite.optLong(map, "d", 0);
            entry.deletedAt = JsonLite.optLong(map, "at", 0);
            entry.kind = JsonLite.optString(map, "k", "text");
            result.add(entry);
        }
        Collections.sort(result, (a, b) -> Long.compare(b.deletedAt, a.deletedAt));
        return result;
    }

    public static void removeDeleted(Deleted item) {
        Map<String, Object> root = load();
        List<Object> list = JsonLite.optArray(root, "deleted");
        for (int i = list.size() - 1; i >= 0; i--) {
            Object obj = list.get(i);
            if (obj instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) obj;
                if (JsonLite.optInt(map, "i", 0) == item.messageId
                        && JsonLite.optLong(map, "c", 0) == item.chatId) {
                    list.remove(i);
                }
            }
        }
        root.put("deleted", list);
        save(root);
    }

    public static void clearDeleted() {
        Map<String, Object> root = load();
        root.put("deleted", new ArrayList<>());
        save(root);
    }

    public static void clearAll() {
        save(new LinkedHashMap<>());
    }

    private static String body(TLRPC.Message message) {
        String text = message.message == null ? "" : message.message;
        if (text.isEmpty() && message.media != null) {
            return "[вложение: " + kind(message) + "]";
        }
        return trim(text);
    }

    private static String trim(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
    }

    private static String kind(TLRPC.Message message) {
        if (message.media instanceof TLRPC.TL_messageMediaPhoto) {
            return "photo";
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument) {
            return "document";
        }
        return message.media != null ? "media" : "text";
    }

    private static String title(int account, long dialogId) {
        try {
            Object peer = MessagesController.getInstance(account).getUserOrChat(dialogId);
            if (peer instanceof TLRPC.User) {
                return UserObject.getUserName((TLRPC.User) peer);
            }
            if (peer instanceof TLRPC.Chat) {
                return ((TLRPC.Chat) peer).title;
            }
        } catch (Throwable ignored) {
        }
        return dialogId == 0 ? "Удалённая переписка" : "Чат " + dialogId;
    }

    private static void trimMap(Map<String, Object> map, int max) {
        while (map.size() > max) {
            String first = map.keySet().iterator().next();
            map.remove(first);
        }
    }

    private static Map<String, Object> load() {
        try {
            String json = AstraPreferences.settings().getString(KEY, "");
            if (json == null || json.isEmpty()) {
                return new LinkedHashMap<>();
            }
            return JsonLite.parseObject(json);
        } catch (Throwable t) {
            FileLog.e(t);
            return new LinkedHashMap<>();
        }
    }

    private static void save(Map<String, Object> root) {
        try {
            AstraPreferences.settings().setString(KEY, JsonLite.stringify(root));
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
