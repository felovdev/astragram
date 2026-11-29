package com.astragram.android;

import android.content.Context;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Last-resort Java crash recorder. debug logs are often unavailable on a phone without a PC, so
 * the stack trace is written next to the app's private files and can be copied from
 * astraGram → «Последняя ошибка». The platform's previous handler is always called afterwards.
 */
public final class AstraCrashLogger {

    private static final String FILE_NAME = "astra_last_crash.txt";
    private static final int MAX_CHARS = 24 * 1024;

    private AstraCrashLogger() {
    }

    public static void install() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                write(ApplicationLoader.applicationContext, thread, throwable);
            } catch (Throwable ignored) {
                FileLog.e(ignored);
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    private static synchronized void write(Context context, Thread thread, Throwable throwable) {
        if (context == null) {
            return;
        }
        StringWriter buffer = new StringWriter();
        PrintWriter writer = new PrintWriter(buffer);
        writer.println("astraGram crash");
        writer.println("time: " + new java.util.Date().toString());
        writer.println("thread: " + (thread == null ? "?" : thread.getName()));
        writer.println("device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " / Android " + android.os.Build.VERSION.RELEASE
                + " (API " + android.os.Build.VERSION.SDK_INT + ")");
        writer.println();
        throwable.printStackTrace(writer);
        writer.flush();
        String text = buffer.toString();
        if (text.length() > MAX_CHARS) {
            text = text.substring(0, MAX_CHARS);
        }
        try (FileWriter fileWriter = new FileWriter(new File(context.getFilesDir(), FILE_NAME))) {
            fileWriter.write(text);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static boolean hasCrash(Context context) {
        return context != null && new File(context.getFilesDir(), FILE_NAME).isFile();
    }

    public static String read(Context context) {
        if (context == null) {
            return "";
        }
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.isFile()) {
            return "";
        }
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] data = new byte[(int) Math.min(file.length(), MAX_CHARS)];
            int offset = 0;
            int read;
            while (offset < data.length && (read = input.read(data, offset, data.length - offset)) > 0) {
                offset += read;
            }
            return new String(data, 0, offset, "UTF-8");
        } catch (Throwable t) {
            FileLog.e(t);
            return "";
        }
    }

    public static void clear(Context context) {
        if (context != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(context.getFilesDir(), FILE_NAME).delete();
        }
    }
}
