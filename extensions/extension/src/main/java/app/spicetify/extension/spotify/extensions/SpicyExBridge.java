package app.spicetify.extension.spotify.extensions;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Public typed bridge exposing Northstar's Esperanto {@link PlayerBridge} and Spotify auth token
 * endpoint to the integrated Spicy EX lyrics engine without reflection or DexKit.
 */
public final class SpicyExBridge {
    private static final String TAG = "SpicyExBridge";

    public static final class TrackSnapshot {
        public final String title;
        public final String artist;
        public final String album;
        public final String uri;
        public final String imageUrl;
        public final String extractedColor;
        public final long durationMs;
        public final long positionAsOfTimestampMs;
        public final long timestampMs;
        public final double playbackSpeed;
        public final boolean playing;
        public final boolean paused;
        public final boolean liked;
        public final boolean canSeek;
        public final boolean advertisement;
        public final boolean episode;

        TrackSnapshot(Esperanto.PlayerState s) {
            this.title = s.title;
            this.artist = s.fullArtistName != null && !s.fullArtistName.isEmpty() ? s.fullArtistName : s.artistName;
            this.album = s.albumName;
            this.uri = s.trackUri;
            this.imageUrl = s.imageUrl;
            this.extractedColor = s.extractedColor;
            this.durationMs = s.duration;
            this.positionAsOfTimestampMs = s.positionAsOfTimestamp;
            this.timestampMs = s.timestamp;
            this.playbackSpeed = s.playbackSpeed > 0d && s.playbackSpeed < 8d ? s.playbackSpeed : 1d;
            this.playing = s.playing;
            this.paused = s.paused;
            this.liked = s.liked;
            this.canSeek = s.noSeeking.isEmpty();
            this.advertisement = s.advertisement;
            this.episode = s.episode;
        }

        public long positionAt(long wallNowMs) {
            if (!playing || paused || timestampMs <= 0L) return Math.max(0L, positionAsOfTimestampMs);
            long elapsed = Math.max(0L, wallNowMs - timestampMs);
            return Math.max(0L, positionAsOfTimestampMs + Math.round(elapsed * playbackSpeed));
        }

        public boolean isActivelyPlaying() {
            return playing && !paused;
        }
    }

    public interface StateConsumer {
        void onState(TrackSnapshot snapshot);
    }

    public interface TokenConsumer {
        void onToken(String accessToken, long expiresAtMillis);
    }

    private static final CopyOnWriteArrayList<StateConsumer> CONSUMERS = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean LISTENER_ATTACHED = new AtomicBoolean(false);
    private static final PlayerBridge.StateListener INTERNAL = state -> {
        if (state == null) return;
        TrackSnapshot snapshot = new TrackSnapshot(state);
        for (StateConsumer consumer : CONSUMERS) {
            try {
                consumer.onState(snapshot);
            } catch (Throwable t) {
                Log.w(TAG, "State consumer failed", t);
            }
        }
    };

    private SpicyExBridge() {
    }

    public static void addListener(StateConsumer consumer) {
        if (consumer == null) return;
        CONSUMERS.addIfAbsent(consumer);
        if (LISTENER_ATTACHED.compareAndSet(false, true)) {
            PlayerBridge.addStateListener(INTERNAL);
        }
        Esperanto.PlayerState current = PlayerBridge.lastState();
        if (current != null) {
            try {
                consumer.onState(new TrackSnapshot(current));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void removeListener(StateConsumer consumer) {
        if (consumer == null) return;
        CONSUMERS.remove(consumer);
        if (CONSUMERS.isEmpty() && LISTENER_ATTACHED.compareAndSet(true, false)) {
            PlayerBridge.removeStateListener(INTERNAL);
        }
    }

    public static boolean isConnected() {
        return PlayerBridge.connected();
    }

    public static TrackSnapshot latest() {
        Esperanto.PlayerState state = PlayerBridge.lastState();
        return state == null ? null : new TrackSnapshot(state);
    }

    public static boolean canSeek() {
        Esperanto.PlayerState state = PlayerBridge.lastState();
        return state != null && state.noSeeking.isEmpty() && PlayerBridge.connected();
    }

    public static boolean seekTo(long positionMs) {
        Esperanto.PlayerState state = PlayerBridge.lastState();
        if (state == null || !PlayerBridge.connected() || !state.noSeeking.isEmpty()) return false;
        long clamped = Math.max(0L, positionMs);
        PlayerBridge.call(Esperanto.CONTEXT_PLAYER, "SeekTo",
                Esperanto.seekTo(clamped, state.playbackId),
                new PlayerBridge.Result() {
                    @Override public void done(byte[] body) {}
                    @Override public void failed(String reason) {
                        Log.w(TAG, "Esperanto SeekTo failed: " + reason);
                    }
                });
        return true;
    }

    public static boolean togglePlayPause() {
        Esperanto.PlayerState state = PlayerBridge.lastState();
        if (state == null || !PlayerBridge.connected()) return false;
        String method = state.playing && !state.paused ? "Pause" : "Resume";
        byte[] body = "Pause".equals(method) ? new byte[0] : Esperanto.resumeHere();
        PlayerBridge.call(Esperanto.CONTEXT_PLAYER, method, body,
                new PlayerBridge.Result() {
                    @Override public void done(byte[] resp) {}
                    @Override public void failed(String reason) {
                        Log.w(TAG, "Esperanto " + method + " failed: " + reason);
                    }
                });
        return true;
    }

    public static boolean skipToNext() {
        if (!PlayerBridge.connected()) return false;
        PlayerBridge.call(Esperanto.CONTEXT_PLAYER, "SkipNext", Esperanto.skipNext(),
                new PlayerBridge.Result() {
                    @Override public void done(byte[] body) {}
                    @Override public void failed(String reason) {
                        Log.w(TAG, "Esperanto SkipNext failed: " + reason);
                    }
                });
        return true;
    }

    public static boolean skipToPrevious() {
        if (!PlayerBridge.connected()) return false;
        PlayerBridge.call(Esperanto.CONTEXT_PLAYER, "SkipPrev", new byte[0],
                new PlayerBridge.Result() {
                    @Override public void done(byte[] body) {}
                    @Override public void failed(String reason) {
                        Log.w(TAG, "Esperanto SkipPrev failed: " + reason);
                    }
                });
        return true;
    }

    /** Fetches a Spotify bearer token via Cosmos ({@code sp://auth/v2/token?renew=0}). */
    public static void fetchAccessToken(TokenConsumer consumer) {
        if (consumer == null || !PlayerBridge.connected()) return;
        PlayerBridge.get(WebApi.TOKEN_URI, new PlayerBridge.Result() {
            @Override
            public void done(byte[] body) {
                try {
                    String raw = new String(body, StandardCharsets.UTF_8);
                    JSONObject json = new JSONObject(raw);
                    String token = json.optString("accessToken", "");
                    long expiresIn = json.optLong("expiresIn", 0L);
                    long expiresAt = expiresIn > 0L ? System.currentTimeMillis() + expiresIn * 1000L : 0L;
                    if (!token.isEmpty()) consumer.onToken(token, expiresAt);
                } catch (Throwable t) {
                    Log.w(TAG, "Could not parse Spotify auth token", t);
                }
            }

            @Override
            public void failed(String reason) {
                Log.w(TAG, "Spotify auth token fetch failed: " + reason);
            }
        });
    }

    /** Convenience initializer called from Northstar's PatchSettings when the Spicy EX patch is active. */
    public static void install(Context context) {
        if (context == null) return;
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            runtime.getMethod("install", Context.class).invoke(null, context);
        } catch (Throwable t) {
            Log.w(TAG, "Spicy EX runtime unavailable", t);
        }
    }

    /** Opens the full Spicy EX settings dialog over Spotify's current Activity. */
    public static void openSettings(Context context) {
        if (context == null) return;
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            runtime.getMethod("openSettings", Context.class).invoke(null, context);
        } catch (Throwable t) {
            Log.w(TAG, "Couldn't open Spicy EX settings", t);
        }
    }

    /** Launches Spicy EX fullscreen synced lyrics over Spotify's current Activity. */
    public static void openLyrics(Context context) {
        if (context == null) return;
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            runtime.getMethod("openLyrics", Context.class).invoke(null, context);
        } catch (Throwable t) {
            Log.w(TAG, "Couldn't open Spicy EX lyrics", t);
        }
    }

    /** Returns the most recent persisted Spicy EX crash/error stack trace, or empty string. */
    public static String lastCrash(Context context) {
        if (context == null) return "";
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            Object value = runtime.getMethod("lastCrash", Context.class).invoke(null, context);
            return value instanceof String ? (String) value : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Returns persisted Spicy EX breadcrumbs and last crash trace for debugging. */
    public static String diagnostics(Context context) {
        if (context == null) return "";
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            Object value = runtime.getMethod("diagnostics", Context.class).invoke(null, context);
            return value instanceof String ? (String) value : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Clears the persisted Spicy EX crash/error log. */
    public static void clearLastCrash(Context context) {
        if (context == null) return;
        try {
            Class<?> runtime = Class.forName("com.eza.spicyex.hooks.SpicyExRuntime");
            runtime.getMethod("clearLastCrash", Context.class).invoke(null, context);
        } catch (Throwable ignored) {
        }
    }
}
