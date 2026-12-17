package com.astragram.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.astragram.core.AstraBuild;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Small HTTPS client for the astraGram backend (heartbeat, stats and update feed). */
public final class AstraServerClient {

    public interface Callback<T> {
        void onResult(T value);
    }

    public static final class Stats {
        public int online;
        public int total;
        public long updatedAt;
    }

    public static final class Update {
        public String version = "";
        public String title = "";
        public String description = "";
        public String imageUrl = "";
        public String apkUrl = "";
        public long size;
        public String sha256 = "";
    }

    private static final AtomicBoolean started = new AtomicBoolean();
    private static volatile ScheduledExecutorService executor;

    private AstraServerClient() {
    }

    public static void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        try {
            executor = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread thread = new Thread(r, "astragram-presence");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    return thread;
                }
            });
            executor.scheduleAtFixedRate(() -> heartbeat(ApplicationLoader.applicationContext),
                    2, 60, TimeUnit.SECONDS);
            executor.execute(AstraServerClient::refreshVerified);
            executor.scheduleAtFixedRate(AstraServerClient::refreshVerified,
                    30, 60, TimeUnit.SECONDS);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static void refreshVerified() {
        try {
            JSONObject json = getJson("/api/v1/verified");
            org.json.JSONArray users = json.optJSONArray("users");
            java.util.Map<Long, String> map = new java.util.HashMap<>();
            if (users != null) {
                for (int i = 0; i < users.length(); i++) {
                    JSONObject item = users.optJSONObject(i);
                    if (item == null) continue;
                    map.put(item.optLong("user_id"), item.optString("badge_type", "none"));
                }
            }
            AstraVerificationStore.replace(map);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static void heartbeatNow() {
        executor().execute(() -> heartbeat(ApplicationLoader.applicationContext));
    }

    public static void fetchStats(Callback<Stats> callback) {
        executor().execute(() -> {
            Stats stats = null;
            try {
                JSONObject json = getJson("/api/v1/stats");
                stats = new Stats();
                stats.online = json.optInt("online", 0);
                stats.total = json.optInt("total", 0);
                stats.updatedAt = json.optLong("updated_at", 0);
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final Stats result = stats;
            AndroidUtilities.runOnUIThread(() -> callback.onResult(result));
        });
    }

    public static void fetchUpdate(Callback<Update> callback) {
        executor().execute(() -> {
            Update update = null;
            try {
                JSONObject json = getJson("/api/v1/update");
                if (json.has("version") && !json.optString("version").isEmpty()) {
                    update = new Update();
                    update.version = json.optString("version");
                    update.title = json.optString("title");
                    update.description = json.optString("description");
                    update.imageUrl = json.optString("image");
                    update.apkUrl = json.optString("apk");
                    update.size = json.optLong("size", 0);
                    update.sha256 = json.optString("sha256");
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final Update result = update;
            AndroidUtilities.runOnUIThread(() -> callback.onResult(result));
        });
    }

    /** Publishes the locally applied profile overlay so other astraGram clients see it. */
    public static void publishProfile(long userId, String title, String username,
                                      String fakePhone, String avatarUrl, long copiedFrom) {
        if (userId <= 0) {
            return;
        }
        executor().execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("title", title == null ? "" : title);
                body.put("username", username == null ? "" : username);
                body.put("fake_phone", fakePhone == null ? "" : fakePhone);
                body.put("avatar_url", avatarUrl == null ? "" : avatarUrl);
                body.put("copied_from", copiedFrom);
                request("/api/v1/profile/" + userId, "POST", body.toString());
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    public static void redeemPromo(String code, Callback<JSONObject> callback) {
        executor().execute(() -> {
            JSONObject result = null;
            try {
                JSONObject body = new JSONObject();
                body.put("code", code);
                body.put("user_id", currentUserId());
                result = new JSONObject(request("/api/v1/promo/redeem", "POST", body.toString()));
            } catch (Throwable t) {
                FileLog.e(t);
            }
            final JSONObject out = result;
            AndroidUtilities.runOnUIThread(() -> callback.onResult(out));
        });
    }

    private static void heartbeat(Context context) {
        if (context == null) {
            return;
        }
        try {
            JSONObject body = new JSONObject();
            body.put("install_id", installId(context));
            body.put("user_id", currentUserId());
            body.put("version", AstraBuild.CLIENT_VERSION_NAME);
            body.put("platform", "Android " + Build.VERSION.RELEASE + " · "
                    + Build.MANUFACTURER + " " + Build.MODEL);
            JSONObject response = new JSONObject(request("/api/v1/heartbeat", "POST", body.toString()));
            applySelfProfile(response);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static void applySelfProfile(JSONObject json) {
        if (json == null) {
            return;
        }
        final boolean verified = json.optBoolean("verified", false);
        final String badge = json.optString("badge_type", "none");
        final String title = json.optString("title", "");
        final String username = json.optString("username", "");
        final String phone = json.optString("phone", "");
        AndroidUtilities.runOnUIThread(() -> {
            try {
                UserConfig config = UserConfig.getInstance(UserConfig.selectedAccount);
                org.telegram.tgnet.TLRPC.User self = config.getCurrentUser();
                if (self == null) {
                    return;
                }
                boolean changed = false;
                if (self.verified != verified) {
                    self.verified = verified;
                    changed = true;
                }
                if (!title.isEmpty() && !title.equals(org.telegram.messenger.UserObject.getUserName(self))) {
                    String[] parts = title.split(" ", 2);
                    self.first_name = parts[0];
                    self.last_name = parts.length > 1 ? parts[1] : "";
                    changed = true;
                }
                if (!username.isEmpty() && !username.equals(self.username)) {
                    self.username = username;
                    changed = true;
                }
                if (!phone.isEmpty() && !phone.equals(self.phone)) {
                    self.phone = phone;
                    changed = true;
                }
                if (changed) {
                    config.setCurrentUser(self);
                    org.telegram.messenger.MessagesController.getInstance(UserConfig.selectedAccount)
                            .putUsers(new java.util.ArrayList<>(java.util.Collections.singletonList(self)), false);
                    org.telegram.messenger.NotificationCenter.getInstance(UserConfig.selectedAccount)
                            .postNotificationName(org.telegram.messenger.NotificationCenter.updateInterfaces,
                                    org.telegram.messenger.MessagesController.UPDATE_MASK_ALL);
                }
                AstraProfileOverlay.apply();
            } catch (Throwable ignored) {
            }
        });
    }

    private static long currentUserId() {
        try {
            int account = UserConfig.selectedAccount;
            UserConfig config = UserConfig.getInstance(account);
            return config.isClientActivated() ? config.getClientUserId() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static String installId(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(
                "astragram_server", Context.MODE_PRIVATE);
        String id = preferences.getString("install_id", null);
        if (id == null || id.length() < 8) {
            id = UUID.randomUUID().toString();
            preferences.edit().putString("install_id", id).apply();
        }
        return id;
    }

    private static ScheduledExecutorService executor() {
        if (executor == null) {
            synchronized (AstraServerClient.class) {
                if (executor == null) {
                    executor = Executors.newSingleThreadScheduledExecutor();
                }
            }
        }
        return executor;
    }

    private static JSONObject getJson(String path) throws Exception {
        return new JSONObject(request(path, "GET", null));
    }

    private static String request(String path, String method, String body) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(AstraBuild.SERVER_BASE_URL + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            connection.setRequestMethod(method);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("X-Astra-Key", AstraBuild.SERVER_API_KEY);
            connection.setRequestProperty("User-Agent", "astraGram/" + AstraBuild.CLIENT_VERSION_NAME);
            if (body != null) {
                byte[] data = body.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(data.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(data);
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            StringBuilder result = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && result.length() < 512 * 1024) {
                        result.append(line);
                    }
                }
            }
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code);
            }
            return result.toString();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
