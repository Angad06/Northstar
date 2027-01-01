package com.eza.spicyex.hooks;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import com.eza.spicyex.xposed.platform.XpLog;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Persists Spicy EX fatal and gracefully caught errors so crashes on live Spotify builds
 * can be inspected and copied straight from Spicetify -> Spicy EX settings.
 */
public final class SpicyExCrashRecorder {
    private static final String PREFS_NAME = "spicyex_runtime_crash";
    private static final String KEY_LAST_CRASH = "last_crash";
    private static final int MAX_STACK_LENGTH = 3500;
    private static final long OPEN_ATTRIBUTION_WINDOW_MS = 20_000L;
    private static final long TOAST_COOLDOWN_MS = 8_000L;

    private static volatile Context appContext;
    private static volatile boolean handlerInstalled;
    private static volatile String lastCrashMemory = "";
    private static volatile long lastOpenElapsedMs;
    private static volatile long lastToastElapsedMs;

    private SpicyExCrashRecorder() {
    }

    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        appContext = app != null ? app : context;
        try {
            SharedPreferences prefs = prefs(appContext);
            if (prefs != null) {
                lastCrashMemory = prefs.getString(KEY_LAST_CRASH, "");
            }
        } catch (Throwable ignored) {
        }
        if (handlerInstalled) return;
        handlerInstalled = true;
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                if (shouldRecordUncaught(throwable)) {
                    String threadName = thread == null ? "unknown" : thread.getName();
                    record("uncaught:" + threadName, throwable);
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    public static void markSurfaceOpened() {
        lastOpenElapsedMs = SystemClock.elapsedRealtime();
    }

    private static boolean shouldRecordUncaught(Throwable throwable) {
        long openAt = lastOpenElapsedMs;
        if (openAt > 0L && SystemClock.elapsedRealtime() - openAt <= OPEN_ATTRIBUTION_WINDOW_MS) {
            return true;
        }
        Throwable cur = throwable;
        int depth = 0;
        while (cur != null && depth++ < 6) {
            StackTraceElement[] frames = cur.getStackTrace();
            if (frames != null) {
                for (StackTraceElement frame : frames) {
                    if (frame != null && frame.getClassName().startsWith("com.eza.spicyex.")) {
                        return true;
                    }
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    public static void record(String where, Throwable throwable) {
        if (throwable == null) return;
        try {
            XpLog.log("[SpicyEXCrash] " + where, throwable);
        } catch (Throwable ignored) {
        }
        try {
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            StringWriter sw = new StringWriter();
            sw.append('[').append(time).append("] ").append(where == null ? "unknown" : where).append('\n');
            throwable.printStackTrace(new PrintWriter(sw));
            String text = sw.toString();
            if (text.length() > MAX_STACK_LENGTH) {
                text = text.substring(0, MAX_STACK_LENGTH) + "\n...";
            }
            lastCrashMemory = text;
            SharedPreferences prefs = prefs(appContext);
            if (prefs != null) {
                prefs.edit().putString(KEY_LAST_CRASH, text).commit();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void recordAndToast(Activity activity, String where, Throwable throwable) {
        record(where, throwable);
        long now = SystemClock.elapsedRealtime();
        if (now - lastToastElapsedMs < TOAST_COOLDOWN_MS) return;
        lastToastElapsedMs = now;
        Context target = activity != null ? activity : appContext;
        if (target == null) return;
        String summary = "Spicy EX (" + where + "): "
                + (throwable == null ? "error" : throwable.getClass().getSimpleName()
                + (throwable.getMessage() == null ? "" : ": " + throwable.getMessage()));
        Runnable show = () -> {
            try {
                Toast.makeText(target, summary, Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            new Handler(Looper.getMainLooper()).post(show);
        }
    }

    public static String lastCrash(Context context) {
        if (context != null && appContext == null) {
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
        }
        try {
            SharedPreferences prefs = prefs(context != null ? context : appContext);
            if (prefs != null) {
                String stored = prefs.getString(KEY_LAST_CRASH, "");
                if (!stored.isEmpty()) {
                    lastCrashMemory = stored;
                    return stored;
                }
            }
        } catch (Throwable ignored) {
        }
        return lastCrashMemory == null ? "" : lastCrashMemory;
    }

    public static void clear(Context context) {
        lastCrashMemory = "";
        try {
            SharedPreferences prefs = prefs(context != null ? context : appContext);
            if (prefs != null) {
                prefs.edit().remove(KEY_LAST_CRASH).commit();
            }
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences prefs(Context context) {
        if (context == null) return null;
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
