package com.eza.spicyex.hooks;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.eza.spicyex.xposed.platform.XpLog;

import java.util.function.Consumer;

/**
 * Activity result bridge adapted for Northstar without {@code libxposed}.
 * Bytecode hooks (when attached) can call {@link #onDispatch(Activity, int, int, Intent)}
 * and {@link #onActivityDestroyed(Activity)}.
 */
final class ActivityResultBridge {
    private static final String TAG = "[SpicyActivityResult]";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ActivityResultRequests REQUESTS = new ActivityResultRequests(MAIN::post);
    private static volatile boolean ready;

    private ActivityResultBridge() {
    }

    static void install() {
        ready = true;
    }

    static void markUnavailable() {
        ready = false;
    }

    static void start(Activity activity, Intent intent, int requestCode, Consumer<Intent> onResult) {
        if (!ready || activity == null || intent == null) {
            XpLog.log(TAG + " start unavailable in this host mode");
            if (onResult != null) onResult.accept(null);
            return;
        }
        REQUESTS.start(activity, requestCode, onResult, code -> {
            try {
                activity.startActivityForResult(intent, code);
            } catch (Throwable t) {
                XpLog.log(TAG + " launch failed: " + t);
                REQUESTS.destroy(activity);
                if (onResult != null) onResult.accept(null);
            }
        });
    }

    /** Returns true if Spicy EX consumed this Activity result. */
    static boolean onDispatch(Activity activity, int requestCode, int resultCode, Intent data) {
        return activity != null
                && REQUESTS.dispatch(activity, requestCode, resultCode == Activity.RESULT_OK, data);
    }

    static void onActivityDestroyed(Activity activity) {
        if (activity != null) REQUESTS.destroy(activity);
    }
}
