package com.eza.spicyex.xposed.platform;

import android.util.Log;

/** Log facade with zero Xposed dependency, forwarding to Android Logcat with stdout fallback. */
public final class XpLog {
    private static final String TAG = "SpicyEX";

    private XpLog() {
    }

    public static void attach(Object unused) {
    }

    public static int apiVersion() {
        return 0;
    }

    public static String frameworkName() {
        return "Northstar-Morphe";
    }

    public static String frameworkVersion() {
        return "1.11.1";
    }

    public static long frameworkVersionCode() {
        return 0L;
    }

    public static void log(String message) {
        log(Log.INFO, TAG, message == null ? "null" : message, null);
    }

    public static void log(Throwable throwable) {
        if (throwable == null) {
            log("null");
            return;
        }
        log(Log.WARN, TAG, throwable.toString(), throwable);
    }

    public static void log(String message, Throwable throwable) {
        log(Log.WARN, TAG, message == null ? String.valueOf(throwable) : message, throwable);
    }

    public static void log(int priority, String tag, String message) {
        log(priority, tag, message, null);
    }

    public static void log(int priority, String tag, String message, Throwable throwable) {
        String safeTag = tag == null ? TAG : tag;
        String safeMessage = message == null ? "null" : message;
        try {
            Log.println(priority, safeTag,
                    safeMessage + (throwable == null ? "" : "\n" + Log.getStackTraceString(throwable)));
        } catch (Throwable ignored) {
            System.out.println(safeTag + ": " + safeMessage);
            if (throwable != null) throwable.printStackTrace(System.out);
        }
    }
}
