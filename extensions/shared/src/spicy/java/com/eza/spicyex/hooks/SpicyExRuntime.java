package com.eza.spicyex.hooks;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.media.MediaBrowserService;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.KeyboardShortcutGroup;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import com.eza.spicyex.Diagnostics;
import com.eza.spicyex.References;
import com.eza.spicyex.SpotifyTrack;
import com.eza.spicyex.lyrics.cache.SpotifyArtworkCache;
import com.eza.spicyex.lyrics.language.SpicyJapaneseChineseProcessor;
import com.eza.spicyex.lyrics.session.LyricsMemoryPressure;
import com.eza.spicyex.xposed.platform.SpotifySymbolResolver;
import com.eza.spicyex.xposed.platform.XpLog;
import com.eza.spicyex.xposed.platform.XpPackage;
import com.eza.spicyex.xposed.platform.XpRes;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.WeakHashMap;

import app.spicetify.extension.spotify.extensions.SpicyExBridge;

/**
 * Northstar Morphe runtime entry point for the integrated Spicy EX engine.
 *
 * <p>Replaces {@code SpicyEXModule} (LSPosed entry) with pure Android framework lifecycle
 * callbacks, {@link Window.Callback} wrapping for focus/back events, Spotify's
 * {@link MediaBrowser} for artwork capture, and Northstar's direct Esperanto
 * {@link SpicyExBridge} for live playback state, seeking, transport controls, and auth tokens.
 */
public final class SpicyExRuntime {
    private static final String TAG = "[NorthstarSpicyEX]";
    private static final String SPOTIFY_MEDIA_SERVICE =
            "com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService";
    private static final long TOKEN_REFRESH_INTERVAL_MS = 20L * 60_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean installed;
    private static volatile NativeSpicyLyricsHook activeHook;
    private static volatile Context appContext;
    private static volatile MediaBrowser mediaBrowser;
    private static volatile MediaController mediaController;
    private static volatile long lastTokenRefreshMs;
    private static final WeakHashMap<Activity, Boolean> WRAPPED_WINDOWS = new WeakHashMap<>();

    private static final MediaController.Callback MEDIA_CALLBACK = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            if (metadata != null) {
                try {
                    SpotifyArtworkCache.capture(metadata);
                } catch (Throwable ignored) {
                }
            }
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            if (state != null && activeHook != null) {
                activeHook.onMediaPlaybackState(state);
            }
        }
    };

    private SpicyExRuntime() {
    }

    public static synchronized void install(Context context) {
        if (installed || context == null) return;
        Context app = context.getApplicationContext();
        appContext = app != null ? app : context;
        installed = true;

        try {
            SpicyExCrashRecorder.install(appContext);
            XpRes.attachHostContext(appContext);
            Diagnostics.markHookRuntimeActive();
            Diagnostics.initialize(appContext);
            SpotifyTokenStore.restore(appContext);
            LyricsMemoryPressure.install(appContext);
            SpicyJapaneseChineseProcessor.attachContext(appContext);

            Typeface font = XpRes.loadFont(appContext, "spotifymix-medium.ttf");
            if (font != null) {
                References.beautifulFont = new WeakReference<>(font);
            }

            NativeSpicyLyricsHook hook = new NativeSpicyLyricsHook(appContext);
            activeHook = hook;
            XpPackage pkg = new XpPackage(appContext.getPackageName(), appContext.getClassLoader());
            try (SpotifySymbolResolver symbols = new SpotifySymbolResolver(
                    appContext, appContext.getClassLoader(), "northstar-spicyex")) {
                hook.init(pkg, symbols);
            }

            SpicyExBridge.addListener(snapshot -> {
                if (snapshot == null) return;
                hook.onBridgeState(snapshot);
                maybeRefreshToken();
            });

            if (appContext instanceof Application) {
                ((Application) appContext).registerActivityLifecycleCallbacks(new Lifecycle(hook));
            }

            connectMediaBrowser(appContext);
            maybeRefreshToken();
            Diagnostics.markHookBootstrapComplete();
            XpLog.log(TAG + " Spicy EX engine installed inside Northstar");
        } catch (Throwable t) {
            XpLog.log(TAG + " failed to install Spicy EX engine", t);
        }
    }

    public static void openSettings(Context context) {
        Activity activity = resolveActivity(context);
        if (activity == null) return;
        NativeSpicyLyricsHook hook = activeHook;
        if (hook == null) {
            install(activity);
            hook = activeHook;
        }
        if (hook == null) return;
        final NativeSpicyLyricsHook target = hook;
        MAIN.post(() -> {
            try {
                new LyricsSettingsDialogController(
                        activity,
                        () -> {},
                        null,
                        target,
                        () -> {},
                        null,
                        () -> {},
                        () -> false,
                        TAG
                ).show();
            } catch (Throwable t) {
                SpicyExCrashRecorder.recordAndToast(activity, "openSettings", t);
            }
        });
    }

    public static void openLyrics(Context context) {
        Activity activity = resolveActivity(context);
        if (activity == null) return;
        NativeSpicyLyricsHook hook = activeHook;
        if (hook == null) {
            install(activity);
            hook = activeHook;
        }
        if (hook == null) return;
        final NativeSpicyLyricsHook target = hook;
        MAIN.post(() -> {
            try {
                target.launchNativeLyricsFullscreen(activity);
            } catch (Throwable t) {
                SpicyExCrashRecorder.recordAndToast(activity, "openLyrics", t);
            }
        });
    }

    public static String lastCrash(Context context) {
        return SpicyExCrashRecorder.lastCrash(context);
    }

    public static String diagnostics(Context context) {
        return SpicyExCrashRecorder.diagnostics(context);
    }

    public static void clearLastCrash(Context context) {
        SpicyExCrashRecorder.clear(context);
    }

    static SpotifyTrack trackFromSnapshot(SpicyExBridge.TrackSnapshot s) {
        if (s == null || s.uri == null || s.uri.isEmpty()) return null;
        if (s.advertisement || s.episode) return null;
        long pos = s.positionAt(System.currentTimeMillis());
        return new SpotifyTrack(
                s.title,
                s.artist,
                s.album,
                s.uri,
                pos,
                s.extractedColor,
                s.timestampMs,
                s.imageUrl,
                s.durationMs,
                s.liked
        );
    }

    private static Activity resolveActivity(Context context) {
        if (context instanceof Activity) return (Activity) context;
        return References.currentActivity();
    }

    private static void maybeRefreshToken() {
        long now = System.currentTimeMillis();
        if (now - lastTokenRefreshMs < TOKEN_REFRESH_INTERVAL_MS && !References.accessToken.isEmpty()) {
            return;
        }
        if (!SpicyExBridge.isConnected()) return;
        lastTokenRefreshMs = now;
        SpicyExBridge.fetchAccessToken((token, expiresAt) -> {
            try {
                SpotifyTokenStore.store(token, System.currentTimeMillis(), expiresAt, "northstar_cosmos");
            } catch (Throwable t) {
                XpLog.log(TAG + " token store failed", t);
            }
        });
    }

    private static void connectMediaBrowser(Context context) {
        if (mediaBrowser != null) return;
        try {
            ComponentName service = new ComponentName(context.getPackageName(), SPOTIFY_MEDIA_SERVICE);
            if (context.getPackageManager().resolveService(
                    new Intent(MediaBrowserService.SERVICE_INTERFACE).setComponent(service), 0) == null) {
                return;
            }
            mediaBrowser = new MediaBrowser(context, service, new MediaBrowser.ConnectionCallback() {
                @Override
                public void onConnected() {
                    try {
                        MediaBrowser b = mediaBrowser;
                        if (b == null) return;
                        mediaController = new MediaController(context, b.getSessionToken());
                        mediaController.registerCallback(MEDIA_CALLBACK, MAIN);
                        MediaMetadata meta = mediaController.getMetadata();
                        if (meta != null) SpotifyArtworkCache.capture(meta);
                        PlaybackState ps = mediaController.getPlaybackState();
                        if (ps != null && activeHook != null) activeHook.onMediaPlaybackState(ps);
                    } catch (Throwable t) {
                        XpLog.log(TAG + " MediaController bind failed", t);
                    }
                }

                @Override
                public void onConnectionSuspended() {
                    if (mediaController != null) {
                        try {
                            mediaController.unregisterCallback(MEDIA_CALLBACK);
                        } catch (Throwable ignored) {
                        }
                        mediaController = null;
                    }
                }

                @Override
                public void onConnectionFailed() {
                    mediaBrowser = null;
                }
            }, null);
            mediaBrowser.connect();
        } catch (Throwable t) {
            XpLog.log(TAG + " MediaBrowser connect skipped: " + t.getClass().getSimpleName());
            mediaBrowser = null;
        }
    }

    private static void wrapWindowCallback(Activity activity, NativeSpicyLyricsHook hook) {
        if (activity == null) return;
        Window window = activity.getWindow();
        if (window == null) return;
        synchronized (WRAPPED_WINDOWS) {
            if (Boolean.TRUE.equals(WRAPPED_WINDOWS.get(activity))) return;
            WRAPPED_WINDOWS.put(activity, Boolean.TRUE);
        }
        Window.Callback original = window.getCallback();
        if (original == null || original instanceof SpicyWindowCallback) return;
        window.setCallback(new SpicyWindowCallback(original, activity, hook));
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        private final NativeSpicyLyricsHook hook;

        Lifecycle(NativeSpicyLyricsHook hook) {
            this.hook = hook;
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle state) {
            References.setCurrentActivity(activity);
            if (References.beautifulFont.get() == null) {
                Typeface font = XpRes.loadFont(activity, "spotifymix-medium.ttf");
                if (font != null) References.beautifulFont = new WeakReference<>(font);
            }
            wrapWindowCallback(activity, hook);
            hook.onActivityCreated(activity);
        }

        @Override
        public void onActivityStarted(Activity activity) {
            hook.onActivityStarted(activity);
        }

        @Override
        public void onActivityResumed(Activity activity) {
            References.setCurrentActivity(activity);
            wrapWindowCallback(activity, hook);
            hook.onActivityResumed(activity);
            maybeRefreshToken();
        }

        @Override
        public void onActivityPaused(Activity activity) {
            hook.onActivityPaused(activity);
        }

        @Override
        public void onActivityStopped(Activity activity) {
            hook.onActivityStopped(activity);
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
            synchronized (WRAPPED_WINDOWS) {
                WRAPPED_WINDOWS.remove(activity);
            }
            ActivityResultBridge.onActivityDestroyed(activity);
            hook.onActivityDestroyed(activity);
            References.clearCurrentActivity(activity);
        }
    }

    private static final class SpicyWindowCallback implements Window.Callback {
        private final Window.Callback delegate;
        private final WeakReference<Activity> activityRef;
        private final NativeSpicyLyricsHook hook;

        SpicyWindowCallback(Window.Callback delegate, Activity activity, NativeSpicyLyricsHook hook) {
            this.delegate = delegate;
            this.activityRef = new WeakReference<>(activity);
            this.hook = hook;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            Activity activity = activityRef.get();
            if (activity != null && hook.onDispatchKeyEvent(activity, event)) {
                return true;
            }
            return delegate.dispatchKeyEvent(event);
        }

        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            delegate.onWindowFocusChanged(hasFocus);
            Activity activity = activityRef.get();
            if (activity != null) {
                hook.onActivityWindowFocusChanged(activity, hasFocus);
            }
        }

        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) { return delegate.dispatchKeyShortcutEvent(event); }
        @Override public boolean dispatchTouchEvent(MotionEvent event) { return delegate.dispatchTouchEvent(event); }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) { return delegate.dispatchTrackballEvent(event); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) { return delegate.dispatchGenericMotionEvent(event); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) { return delegate.dispatchPopulateAccessibilityEvent(event); }
        @Override public View onCreatePanelView(int featureId) { return delegate.onCreatePanelView(featureId); }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) { return delegate.onCreatePanelMenu(featureId, menu); }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) { return delegate.onPreparePanel(featureId, view, menu); }
        @Override public boolean onMenuOpened(int featureId, Menu menu) { return delegate.onMenuOpened(featureId, menu); }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) { return delegate.onMenuItemSelected(featureId, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) { delegate.onWindowAttributesChanged(attrs); }
        @Override public void onContentChanged() { delegate.onContentChanged(); }
        @Override public void onAttachedToWindow() { delegate.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { delegate.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int featureId, Menu menu) { delegate.onPanelClosed(featureId, menu); }
        @Override public boolean onSearchRequested() { return delegate.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) { return delegate.onSearchRequested(searchEvent); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) { return delegate.onWindowStartingActionMode(callback); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) { return delegate.onWindowStartingActionMode(callback, type); }
        @Override public void onActionModeStarted(ActionMode mode) { delegate.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { delegate.onActionModeFinished(mode); }
        @Override public void onProvideKeyboardShortcuts(List<KeyboardShortcutGroup> data, Menu menu, int deviceId) { delegate.onProvideKeyboardShortcuts(data, menu, deviceId); }
        @Override public void onPointerCaptureChanged(boolean hasCapture) { delegate.onPointerCaptureChanged(hasCapture); }
    }
}
