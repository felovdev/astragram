package com.astragram.android;

import com.astragram.core.ai.ModelDescriptor;
import com.astragram.core.util.Strings;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** App-private storage for downloaded/imported local AI models with SHA-256 verification. */
public final class AstraModelStore {

    public static final String DIR = "astra_models";

    private AstraModelStore() {
    }

    public static File modelsDir() {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), DIR);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File fileFor(ModelDescriptor descriptor) {
        String name = descriptor.fileName;
        if (name == null || name.isEmpty()) {
            name = descriptor.id;
        }
        name = name.replace('/', '_').replace('\\', '_');
        return new File(modelsDir(), name);
    }

    public static boolean isInstalled(ModelDescriptor descriptor) {
        File file = fileFor(descriptor);
        return file.exists() && file.length() == descriptor.sizeBytes;
    }

    public static long installedSize() {
        long total = 0;
        File[] files = modelsDir().listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.isFile() && !file.getName().endsWith(".part")) {
                    total += file.length();
                }
            }
        }
        return total;
    }

    public interface Progress {
        void onProgress(long read, long total);
    }

    public static boolean download(ModelDescriptor descriptor, Progress progress)
            throws IOException {
        File target = fileFor(descriptor);
        File part = new File(target.getAbsolutePath() + ".part");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(descriptor.url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent", "astraGram");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            long total = connection.getContentLengthLong() > 0
                    ? connection.getContentLengthLong() : descriptor.sizeBytes;
            MessageDigest digest;
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IOException(e);
            }
            long read = 0;
            try (InputStream input = connection.getInputStream();
                 OutputStream output = new FileOutputStream(part)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) > 0) {
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    read += count;
                    if (progress != null) {
                        progress.onProgress(read, total);
                    }
                }
            }
            String sha = Strings.hex(digest.digest());
            if (descriptor.sha256 != null && !descriptor.sha256.isEmpty()
                    && !sha.equalsIgnoreCase(descriptor.sha256)) {
                //noinspection ResultOfMethodCallIgnored
                part.delete();
                throw new IOException("SHA-256 не совпал: файл повреждён или подменён");
            }
            if (!part.renameTo(target)) {
                throw new IOException("Не удалось сохранить модель");
            }
            return true;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public static void importFile(InputStream input, String fileName, ModelDescriptor descriptor)
            throws IOException {
        File target = new File(modelsDir(), sanitize(fileName));
        MessageDigest digest = sha256(input, target);
        if (descriptor != null && descriptor.sha256 != null && !descriptor.sha256.isEmpty()) {
            String sha = Strings.hex(digest.digest());
            if (!sha.equalsIgnoreCase(descriptor.sha256)) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                throw new IOException("SHA-256 не совпал с каталогом");
            }
        }
    }

    private static MessageDigest sha256(InputStream input, File target) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (OutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) > 0) {
                output.write(buffer, 0, count);
                digest.update(buffer, 0, count);
            }
        }
        return digest;
    }

    public static boolean delete(ModelDescriptor descriptor) {
        File file = fileFor(descriptor);
        if (file.isFile()) {
            return file.delete();
        }
        return true;
    }

    public static String sha256Of(File file) {
        try (InputStream input = new FileInputStream(file)) {
            MessageDigest digest;
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new IOException(e);
            }
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) > 0) {
                digest.update(buffer, 0, count);
            }
            return Strings.hex(digest.digest());
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    private static String sanitize(String name) {
        String value = name == null ? "model.bin" : name;
        value = value.replace('/', '_').replace('\\', '_');
        if (value.startsWith(".")) {
            value = "_" + value;
        }
        return value;
    }
}
