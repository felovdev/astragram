package com.astragram.android;

import com.astragram.core.analytics.UsageAggregator;
import com.astragram.core.config.AstraSettings;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * Local communication analytics. Observes incoming/outgoing messages only when the feature is
 * enabled, keeps counters in memory and persists them as JSON in astraGram preferences.
 */
public final class AstraInsights implements NotificationCenter.NotificationCenterDelegate {

    private static final String KEY = "stats.usage";

    private static volatile AstraInsights instance;
    private static boolean installed;

    private UsageAggregator aggregator;
    private int pendingEvents;
    private long lastSave;

    private AstraInsights() {
    }

    public static AstraInsights getInstance() {
        AstraInsights local = instance;
        if (local == null) {
            synchronized (AstraInsights.class) {
                local = instance;
                if (local == null) {
                    instance = local = new AstraInsights();
                }
            }
        }
        return local;
    }

    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        // Registration walks every account slot; doing it off the UI thread keeps the splash
        // screen responsive even when the account limit is raised to 100.
        Utilities.globalQueue.postRunnable(() -> {
            try {
                AstraInsights insights = getInstance();
                for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                    if (UserConfig.getInstance(account).isClientActivated()) {
                        NotificationCenter.getInstance(account).addObserver(insights,
                                NotificationCenter.didReceiveNewMessages);
                        NotificationCenter.getInstance(account).addObserver(insights,
                                NotificationCenter.messageReceivedByServer);
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    public UsageAggregator aggregator() {
        if (aggregator == null) {
            synchronized (this) {
                if (aggregator == null) {
                    String json = AstraPreferences.settings().getString(KEY, "");
                    aggregator = UsageAggregator.deserialize(json);
                    if (aggregator == null) {
                        aggregator = new UsageAggregator(TimeZone.getDefault());
                    }
                }
            }
        }
        return aggregator;
    }

    public void save() {
        try {
            AstraPreferences.settings().setString(KEY, aggregator().serialize());
            lastSave = System.currentTimeMillis();
            pendingEvents = 0;
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        try {
            if (!AstraPreferences.settings().isFeatureEnabled(
                    com.astragram.core.feature.AstraFeature.CHAT_STATS)) {
                return;
            }
            if (id == NotificationCenter.didReceiveNewMessages && args.length >= 2
                    && args[0] instanceof Long && args[1] instanceof ArrayList) {
                long dialogId = (Long) args[0];
                @SuppressWarnings("unchecked")
                ArrayList<org.telegram.messenger.MessageObject> messages =
                        (ArrayList<org.telegram.messenger.MessageObject>) args[1];
                for (org.telegram.messenger.MessageObject message : messages) {
                    if (message != null && message.messageOwner != null && !message.isOut()) {
                        record(account, dialogId, message.messageOwner, false);
                    }
                }
            } else if (id == NotificationCenter.messageReceivedByServer && args.length >= 3
                    && args[2] instanceof TLRPC.Message) {
                long dialogId = 0;
                if (args.length > 3 && args[3] instanceof Long) {
                    dialogId = (Long) args[3];
                }
                record(account, dialogId, (TLRPC.Message) args[2], true);
            }
            persistIfNeeded();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void record(int account, long dialogId, TLRPC.Message message, boolean outgoing) {
        UsageAggregator.Event event = new UsageAggregator.Event();
        event.timestamp = message.date > 0 ? message.date * 1000L : System.currentTimeMillis();
        event.chatId = dialogId;
        event.chatTitle = title(account, dialogId);
        event.outgoing = outgoing;
        event.kind = kind(message);
        String text = message.message == null ? "" : message.message;
        event.chars = text.length();
        aggregator().add(event);
        pendingEvents++;
    }

    private static String kind(TLRPC.Message message) {
        if (message.media instanceof TLRPC.TL_messageMediaPhoto) {
            return "photo";
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument) {
            return "document";
        }
        if (message.media instanceof TLRPC.TL_messageMediaPoll) {
            return "poll";
        }
        if (message.media != null) {
            return "media";
        }
        return "text";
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
        return "Чат " + dialogId;
    }

    private void persistIfNeeded() {
        long now = System.currentTimeMillis();
        if (pendingEvents >= 20 || now - lastSave > 60_000L) {
            save();
        }
    }

    public void clear() {
        aggregator().clear();
        save();
    }

    public static String[] recentLog() {
        List<String> lines = new ArrayList<>();
        try {
            java.io.File file = new java.io.File(ApplicationLoader.applicationContext
                    .getFilesDir().getParentFile(), "logs/log.txt");
            if (file.isFile()) {
                java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "r");
                long length = raf.length();
                long start = Math.max(0, length - 32 * 1024);
                raf.seek(start);
                String text = new String(new byte[0]);
                byte[] buffer = new byte[(int) (length - start)];
                raf.readFully(buffer);
                raf.close();
                text = new String(buffer, "UTF-8");
                for (String line : text.split("\\n")) {
                    lines.add(line);
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return lines.toArray(new String[0]);
    }
}
