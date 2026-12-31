package app.spicetify.extension.spotify.extensions;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Android-style adaptive playback: pauses Spotify when media volume drops to 0 (or is muted)
 * while playing locally, and automatically resumes when media volume is raised again.
 * <p>
 * Watches both {@code android.media.VOLUME_CHANGED_ACTION} (for {@link AudioManager#STREAM_MUSIC})
 * and {@link Settings.System#CONTENT_URI} so it stays responsive across OEMs (Samsung One UI,
 * Pixel, OnePlus, Xiaomi) including when Spotify is in the background. Uses Spotify's internal
 * Esperanto {@code ContextPlayer} via {@link PlayerBridge} (with {@code only_for_local_device} on
 * resume), falling back to strict {@code KEYCODE_MEDIA_PAUSE} / {@code KEYCODE_MEDIA_PLAY} media
 * key events if the bridge is unavailable or refuses a command.
 */
public final class AdaptivePlayback {
    private static final String TAG = "SpicetifyAdaptive";
    static final String VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION";
    static final String EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String PREF_NAME = "spicetify_adaptive_playback";
    private static final String KEY_SEEDED = "seeded_from_patch";
    private static final String KEY_ENABLED = "enabled";
    /** Ignore in-flight {@code playing=true} state updates right after we send Pause. */
    static final long PAUSE_GRACE_MS = 1500L;

    interface Backend {
        void pause(CommandCallback callback);

        void resume(CommandCallback callback);

        void mediaKey(int keyCode);

        Esperanto.PlayerState lastState();

        void addStateListener(PlayerBridge.StateListener listener);

        void removeStateListener(PlayerBridge.StateListener listener);
    }

    interface CommandCallback {
        void onFailed(String reason);
    }

    interface Clock {
        long nowMs();
    }

    private static volatile AdaptivePlayback instance;
    private static final AtomicBoolean installed = new AtomicBoolean();
    private static volatile Boolean seededDefaultOverride;

    private final Context appContext;
    private final AudioManager audio;
    private final Backend backend;
    private final Clock clock;
    private final Handler mainHandler;
    private final Object lock = new Object();

    private boolean watching;
    private boolean lastMuted;
    private boolean pausedByAdaptive;
    private long pauseIssuedAtMs;
    private String pausedTrackUri;
    private String statusText = "Off";

    private BroadcastReceiver volumeReceiver;
    private ContentObserver volumeObserver;
    private final PlayerBridge.StateListener stateListener = this::onPlayerState;

    /**
     * Patch-injected default (replaced by {@code AdaptivePlaybackPatch} via bytecode rewrite).
     * Returns 1 for enabled by default, 0 for disabled by default.
     */
    public static int defaultEnabled() {
        return 1;
    }

    /** Seeds the initial preference once from the patch option without clobbering user toggles. */
    public static void seedIfNeeded(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            boolean enabled = seededDefaultOverride != null ? seededDefaultOverride : (defaultEnabled() != 0);
            prefs.edit()
                    .putBoolean(KEY_ENABLED, enabled)
                    .putBoolean(KEY_SEEDED, true)
                    .apply();
        }
    }

    public static boolean isEnabled(Context context) {
        if (context == null) return false;
        seedIfNeeded(context);
        return context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        seedIfNeeded(app);
        if (installed.compareAndSet(false, true)) {
            AudioManager audio = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) {
                Log.w(TAG, "AudioManager unavailable; adaptive playback disabled");
                installed.set(false);
                return;
            }
            instance = new AdaptivePlayback(app, audio, new LiveBackend(audio), SystemClock::elapsedRealtime);
        }
        AdaptivePlayback current = instance;
        if (current != null) {
            current.applyEnabled(isEnabled(app));
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        app.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putBoolean(KEY_SEEDED, true)
                .apply();
        if (enabled && !installed.get()) {
            install(app);
            return;
        }
        AdaptivePlayback current = instance;
        if (current != null) {
            current.applyEnabled(enabled);
        }
    }

    public static String status() {
        AdaptivePlayback current = instance;
        return current == null ? "Off" : current.statusText();
    }

    /** Test hook: resets static singleton state between unit tests. */
    static void resetForTest(Boolean defaultOverride) {
        AdaptivePlayback old = instance;
        if (old != null) old.applyEnabled(false);
        instance = null;
        installed.set(false);
        seededDefaultOverride = defaultOverride;
    }

    AdaptivePlayback(Context appContext, AudioManager audio, Backend backend, Clock clock) {
        this.appContext = appContext;
        this.audio = audio;
        this.backend = backend;
        this.clock = clock;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    synchronized void applyEnabled(boolean enabled) {
        if (enabled == watching) {
            if (!enabled) setStatus("Off");
            return;
        }
        if (enabled) {
            watching = true;
            synchronized (lock) {
                lastMuted = isMediaMuted();
                pausedByAdaptive = false;
                pausedTrackUri = null;
            }
            backend.addStateListener(stateListener);
            registerVolumeWatchers();
            setStatus(lastMuted
                    ? "Volume is 0 — waiting for volume up"
                    : "Active — pauses when volume hits 0");
        } else {
            watching = false;
            unregisterVolumeWatchers();
            backend.removeStateListener(stateListener);
            synchronized (lock) {
                pausedByAdaptive = false;
                pausedTrackUri = null;
            }
            setStatus("Off");
        }
    }

    boolean isPausedByAdaptive() {
        synchronized (lock) {
            return pausedByAdaptive;
        }
    }

    String statusText() {
        synchronized (lock) {
            return statusText;
        }
    }

    private void setStatus(String text) {
        synchronized (lock) {
            statusText = text;
        }
    }

    private void registerVolumeWatchers() {
        if (volumeReceiver == null) {
            volumeReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null || !VOLUME_CHANGED_ACTION.equals(intent.getAction())) return;
                    int streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1);
                    if (streamType != AudioManager.STREAM_MUSIC) return;
                    checkVolume();
                }
            };
            IntentFilter filter = new IntentFilter(VOLUME_CHANGED_ACTION);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    appContext.registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    appContext.registerReceiver(volumeReceiver, filter);
                }
            } catch (Throwable error) {
                Log.w(TAG, "Could not register volume broadcast receiver", error);
                volumeReceiver = null;
            }
        }
        if (volumeObserver == null) {
            volumeObserver = new ContentObserver(mainHandler) {
                @Override
                public void onChange(boolean selfChange) {
                    checkVolume();
                }
            };
            try {
                appContext.getContentResolver().registerContentObserver(
                        Settings.System.CONTENT_URI, true, volumeObserver);
            } catch (Throwable error) {
                Log.w(TAG, "Could not register volume ContentObserver", error);
                volumeObserver = null;
            }
        }
    }

    private void unregisterVolumeWatchers() {
        if (volumeReceiver != null) {
            try {
                appContext.unregisterReceiver(volumeReceiver);
            } catch (Throwable ignored) {
            }
            volumeReceiver = null;
        }
        if (volumeObserver != null) {
            try {
                appContext.getContentResolver().unregisterContentObserver(volumeObserver);
            } catch (Throwable ignored) {
            }
            volumeObserver = null;
        }
    }

    boolean isMediaMuted() {
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (volume <= 0) return true;
        try {
            return audio.isStreamMute(AudioManager.STREAM_MUSIC);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Evaluates current media volume and triggers pause or resume on edge transitions. */
    void checkVolume() {
        final boolean shouldPause;
        final boolean shouldResume;
        final boolean mutedNow = isMediaMuted();

        synchronized (lock) {
            if (!watching) return;
            boolean wasMuted = lastMuted;
            if (mutedNow == wasMuted) return;
            lastMuted = mutedNow;

            Esperanto.PlayerState state = backend.lastState();
            boolean musicActive = audio.isMusicActive();

            if (mutedNow) {
                // Only pause when Spotify is actively outputting audio on this device.
                // Checking musicActive avoids pausing a remote Spotify Connect speaker.
                boolean spotifyPlaying = state == null
                        ? musicActive
                        : (state.playing && !state.paused && musicActive);
                if (spotifyPlaying) {
                    pausedByAdaptive = true;
                    pauseIssuedAtMs = clock.nowMs();
                    pausedTrackUri = state != null ? state.trackUri : null;
                    statusText = "Paused at volume 0 — turn volume up to resume";
                    shouldPause = true;
                    shouldResume = false;
                } else {
                    pausedByAdaptive = false;
                    pausedTrackUri = null;
                    statusText = "Volume is 0 — nothing was playing";
                    shouldPause = false;
                    shouldResume = false;
                }
            } else {
                // Volume raised above 0.
                shouldPause = false;
                if (!pausedByAdaptive) {
                    statusText = "Active — pauses when volume hits 0";
                    shouldResume = false;
                } else {
                    pausedByAdaptive = false;
                    pausedTrackUri = null;
                    boolean inCall = audio.getMode() != AudioManager.MODE_NORMAL;
                    boolean spotifyAlreadyPlaying = state != null && state.playing && !state.paused;
                    if (inCall) {
                        statusText = "Active — skipped resume during call";
                        shouldResume = false;
                    } else if (spotifyAlreadyPlaying) {
                        statusText = "Active — pauses when volume hits 0";
                        shouldResume = false;
                    } else if (musicActive) {
                        // Another app is currently playing audio; do not talk over it.
                        statusText = "Active — skipped resume (another app playing)";
                        shouldResume = false;
                    } else {
                        statusText = "Active — resumed playback";
                        shouldResume = true;
                    }
                }
            }
        }

        if (shouldPause) {
            backend.pause(reason -> {
                Log.w(TAG, "Esperanto Pause failed (" + reason + "), falling back to media key");
                synchronized (lock) {
                    if (!watching || !pausedByAdaptive || !lastMuted) return;
                }
                backend.mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            });
        } else if (shouldResume) {
            backend.resume(reason -> {
                Log.w(TAG, "Esperanto Resume failed (" + reason + "), falling back to media key");
                synchronized (lock) {
                    if (!watching || lastMuted) return;
                    Esperanto.PlayerState state = backend.lastState();
                    if ((state != null && state.playing && !state.paused)
                            || audio.isMusicActive()
                            || audio.getMode() != AudioManager.MODE_NORMAL) {
                        return;
                    }
                }
                backend.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            });
        }
    }

    /** Handles Spotify player state updates to respect manual play/track-change overrides. */
    void onPlayerState(Esperanto.PlayerState state) {
        if (state == null) return;
        synchronized (lock) {
            if (!watching || !pausedByAdaptive) return;
            long elapsed = clock.nowMs() - pauseIssuedAtMs;
            if (state.playing && !state.paused && elapsed > PAUSE_GRACE_MS) {
                // User manually hit Play while volume was still 0.
                pausedByAdaptive = false;
                pausedTrackUri = null;
                statusText = "Active — resumed manually";
                return;
            }
            if (pausedTrackUri != null && state.trackUri != null && !pausedTrackUri.equals(state.trackUri)) {
                // User manually switched to a different track while paused.
                pausedByAdaptive = false;
                pausedTrackUri = null;
                statusText = "Active — track changed manually";
            }
        }
    }

    private static final class LiveBackend implements Backend {
        private final AudioManager audio;

        LiveBackend(AudioManager audio) {
            this.audio = audio;
        }

        @Override
        public void pause(CommandCallback callback) {
            PlayerBridge.post(() -> PlayerBridge.call(
                    Esperanto.CONTEXT_PLAYER, "Pause", new byte[0], result(callback)));
        }

        @Override
        public void resume(CommandCallback callback) {
            PlayerBridge.post(() -> PlayerBridge.call(
                    Esperanto.CONTEXT_PLAYER, "Resume", Esperanto.resumeHere(), result(callback)));
        }

        @Override
        public void mediaKey(int keyCode) {
            try {
                long eventTime = SystemClock.uptimeMillis();
                audio.dispatchMediaKeyEvent(new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0));
                audio.dispatchMediaKeyEvent(new KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0));
            } catch (Throwable error) {
                Log.w(TAG, "Media key fallback failed for keyCode=" + keyCode, error);
            }
        }

        @Override
        public Esperanto.PlayerState lastState() {
            return PlayerBridge.lastState();
        }

        @Override
        public void addStateListener(PlayerBridge.StateListener listener) {
            PlayerBridge.addStateListener(listener);
        }

        @Override
        public void removeStateListener(PlayerBridge.StateListener listener) {
            PlayerBridge.removeStateListener(listener);
        }

        private static PlayerBridge.Result result(CommandCallback callback) {
            return new PlayerBridge.Result() {
                @Override
                public void done(byte[] body) {
                    try {
                        int error = Esperanto.parseResult(body);
                        if (error != Esperanto.OK) {
                            callback.onFailed("error " + error);
                        }
                    } catch (IOException e) {
                        callback.onFailed(String.valueOf(e));
                    }
                }

                @Override
                public void failed(String reason) {
                    callback.onFailed(reason);
                }
            };
        }
    }
}
