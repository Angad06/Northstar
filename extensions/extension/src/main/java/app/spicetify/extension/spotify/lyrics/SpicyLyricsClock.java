package app.spicetify.extension.spotify.lyrics;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.media.MediaBrowserService;

/**
 * Tracks Spotify's currently playing track, interpolated playback position, and seeking via
 * Spotify's {@code MediaBrowserService} / {@link MediaController} (no extra bytecode hooks needed).
 */
final class SpicyLyricsClock {
    private static final String SERVICE = "com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService";

    interface Listener {
        void onTrackChanged(LyricModels.TrackInfo track);

        void onPlaybackChanged(boolean playing);
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaBrowser browser;
    private MediaController controller;
    private LyricModels.TrackInfo currentTrack;
    private String lastTrackKey = "";
    private long anchorPositionMs;
    private long anchorElapsedMs;
    private float speed = 1f;
    private boolean playing;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            updateMetadata(metadata);
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            updatePlayback(state);
        }

        @Override
        public void onSessionDestroyed() {
            currentTrack = null;
            lastTrackKey = "";
            playing = false;
            listener.onTrackChanged(null);
            listener.onPlaybackChanged(false);
        }
    };

    SpicyLyricsClock(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    void start() {
        if (browser != null) return;
        ComponentName service = new ComponentName(context.getPackageName(), SERVICE);
        Intent intent = new Intent(MediaBrowserService.SERVICE_INTERFACE).setComponent(service);
        if (context.getPackageManager().resolveService(intent, 0) == null) return;
        try {
            browser = new MediaBrowser(context, service, new MediaBrowser.ConnectionCallback() {
                @Override
                public void onConnected() {
                    if (browser == null) return;
                    controller = new MediaController(context, browser.getSessionToken());
                    controller.registerCallback(callback, handler);
                    updateMetadata(controller.getMetadata());
                    updatePlayback(controller.getPlaybackState());
                }

                @Override
                public void onConnectionSuspended() {
                    detachController();
                }
            }, null);
            browser.connect();
        } catch (RuntimeException ignored) {
            browser = null;
        }
    }

    void stop() {
        detachController();
        if (browser != null) {
            browser.disconnect();
            browser = null;
        }
    }

    long currentPositionMs() {
        if (!playing) return anchorPositionMs;
        long delta = Math.max(0L, SystemClock.elapsedRealtime() - anchorElapsedMs);
        long pos = anchorPositionMs + Math.round(delta * speed);
        if (currentTrack != null && currentTrack.durationMs > 0) {
            pos = Math.min(pos, currentTrack.durationMs);
        }
        return pos;
    }

    boolean isPlaying() {
        return playing;
    }

    LyricModels.TrackInfo currentTrack() {
        return currentTrack;
    }

    void seekTo(long positionMs) {
        if (controller != null) {
            controller.getTransportControls().seekTo(Math.max(0L, positionMs));
            anchorPositionMs = Math.max(0L, positionMs);
            anchorElapsedMs = SystemClock.elapsedRealtime();
        }
    }

    private void detachController() {
        if (controller != null) {
            controller.unregisterCallback(callback);
            controller = null;
        }
    }

    private void updateMetadata(MediaMetadata metadata) {
        if (metadata == null) {
            currentTrack = null;
            if (!lastTrackKey.isEmpty()) {
                lastTrackKey = "";
                listener.onTrackChanged(null);
            }
            return;
        }
        String rawId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
        String trackId = extractSpotifyTrackId(rawId);
        String title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
        String artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST);
        String album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM);
        long duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION);

        LyricModels.TrackInfo next = new LyricModels.TrackInfo(trackId, title, artist, album, duration);
        String nextKey = next.cacheKey();
        currentTrack = next;
        if (!nextKey.equals(lastTrackKey)) {
            lastTrackKey = nextKey;
            listener.onTrackChanged(next);
        }
    }

    private void updatePlayback(PlaybackState state) {
        if (state == null) return;
        anchorPositionMs = Math.max(0L, state.getPosition());
        anchorElapsedMs = state.getLastPositionUpdateTime() > 0
                ? state.getLastPositionUpdateTime()
                : SystemClock.elapsedRealtime();
        speed = state.getPlaybackSpeed() > 0f ? state.getPlaybackSpeed() : 1f;
        boolean nowPlaying = state.getState() == PlaybackState.STATE_PLAYING;
        if (nowPlaying != playing) {
            playing = nowPlaying;
            listener.onPlaybackChanged(playing);
        }
    }

    static String extractSpotifyTrackId(String mediaId) {
        if (mediaId == null) return "";
        String prefix = "spotify:track:";
        if (mediaId.startsWith(prefix) && mediaId.length() >= prefix.length() + 22) {
            return mediaId.substring(prefix.length(), prefix.length() + 22);
        }
        if (mediaId.matches("[A-Za-z0-9]{22}")) return mediaId;
        return "";
    }
}
