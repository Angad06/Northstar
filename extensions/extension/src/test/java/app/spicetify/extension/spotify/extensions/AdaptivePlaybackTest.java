package app.spicetify.extension.spotify.extensions;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import app.spicetify.extension.spotify.settings.InstalledPatches;
import app.spicetify.extension.spotify.settings.SpicetifySettingsScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAudioManager;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class AdaptivePlaybackTest {
    private Context context;
    private AudioManager audio;
    private ShadowAudioManager shadowAudio;
    private FakeBackend backend;
    private AtomicLong now;
    private AdaptivePlayback adaptive;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        shadowAudio = shadowOf(audio);
        shadowAudio.setStreamMaxVolume(15);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0);
        shadowAudio.setIsMusicActive(true);
        audio.setMode(AudioManager.MODE_NORMAL);

        context.getSharedPreferences("spicetify_adaptive_playback", Context.MODE_PRIVATE).edit().clear().commit();
        AdaptivePlayback.resetForTest(null);

        backend = new FakeBackend();
        backend.state = playerState("spotify:track:1", true, false);
        now = new AtomicLong(10_000L);
        adaptive = new AdaptivePlayback(context, audio, backend, now::get);
        adaptive.applyEnabled(true);
    }

    @After
    public void tearDown() {
        adaptive.applyEnabled(false);
        AdaptivePlayback.resetForTest(null);
    }

    @Test
    public void pausesWhenVolumeHitsZeroAndResumesWhenRaised() {
        setVolume(0);
        assertEquals(1, backend.pauses);
        assertEquals(0, backend.resumes);
        assertTrue(adaptive.isPausedByAdaptive());

        // Duplicate 0 event does nothing.
        sendVolumeBroadcast(AudioManager.STREAM_MUSIC);
        assertEquals(1, backend.pauses);

        // Music is now stopped after pause.
        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);

        setVolume(1);
        assertEquals(1, backend.resumes);
        assertFalse(adaptive.isPausedByAdaptive());

        // Further volume increases do not send extra resumes.
        setVolume(6);
        assertEquals(1, backend.resumes);
    }

    @Test
    public void doesNothingIfAlreadyPausedBeforeVolumeHitsZero() {
        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);

        setVolume(0);
        assertEquals(0, backend.pauses);
        assertFalse(adaptive.isPausedByAdaptive());

        setVolume(5);
        assertEquals(0, backend.resumes);
    }

    @Test
    public void doesNotPauseRemoteSpotifyConnectPlayback() {
        // Spotify reports playing, but this phone is not outputting local audio.
        backend.state = playerState("spotify:track:1", true, false);
        shadowAudio.setIsMusicActive(false);

        setVolume(0);
        assertEquals(0, backend.pauses);
        assertFalse(adaptive.isPausedByAdaptive());
    }

    @Test
    public void fallsBackToAudioActiveWhenBridgeStateIsNull() {
        backend.state = null;
        shadowAudio.setIsMusicActive(true);

        setVolume(0);
        assertEquals(1, backend.pauses);
        assertTrue(adaptive.isPausedByAdaptive());

        shadowAudio.setIsMusicActive(false);
        setVolume(4);
        assertEquals(1, backend.resumes);
    }

    @Test
    public void handlesStreamMuteToggleEvenWithPositiveVolume() {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
        // Simulate OEM leaving reported volume > 0 while muted (if supported), else volume becomes 0.
        sendVolumeBroadcast(AudioManager.STREAM_MUSIC);
        if (adaptive.isMediaMuted()) {
            assertEquals(1, backend.pauses);
            assertTrue(adaptive.isPausedByAdaptive());

            backend.state = playerState("spotify:track:1", true, true);
            shadowAudio.setIsMusicActive(false);
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 7, 0);
            sendVolumeBroadcast(AudioManager.STREAM_MUSIC);
            assertEquals(1, backend.resumes);
        }
    }

    @Test
    public void manualResumeAtZeroCancelsAutoResumeAfterGraceWindow() {
        setVolume(0);
        assertEquals(1, backend.pauses);
        assertTrue(adaptive.isPausedByAdaptive());

        // Stale playing state within grace window does NOT cancel auto-resume.
        now.addAndGet(500L);
        backend.emit(playerState("spotify:track:1", true, false));
        assertTrue(adaptive.isPausedByAdaptive());

        // Manual resume after grace window DOES cancel auto-resume.
        now.addAndGet(AdaptivePlayback.PAUSE_GRACE_MS + 100L);
        backend.emit(playerState("spotify:track:1", true, false));
        assertFalse(adaptive.isPausedByAdaptive());

        setVolume(5);
        assertEquals(0, backend.resumes);
    }

    @Test
    public void manualTrackChangeWhilePausedCancelsAutoResume() {
        setVolume(0);
        assertTrue(adaptive.isPausedByAdaptive());

        backend.emit(playerState("spotify:track:2", true, true));
        assertFalse(adaptive.isPausedByAdaptive());

        shadowAudio.setIsMusicActive(false);
        setVolume(4);
        assertEquals(0, backend.resumes);
    }

    @Test
    public void skipsResumeWhenAnotherAppIsPlayingAudio() {
        setVolume(0);
        assertEquals(1, backend.pauses);

        // Spotify is paused, but another app (e.g. YouTube) is now active.
        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(true);

        setVolume(4);
        assertEquals(0, backend.resumes);
        assertFalse(adaptive.isPausedByAdaptive());
    }

    @Test
    public void skipsResumeDuringPhoneCall() {
        setVolume(0);
        assertEquals(1, backend.pauses);

        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);
        audio.setMode(AudioManager.MODE_IN_CALL);

        setVolume(4);
        assertEquals(0, backend.resumes);
    }

    @Test
    public void fallsBackToStrictMediaKeysWhenEsperantoFails() {
        backend.failNextPause = true;
        backend.failNextResume = true;

        setVolume(0);
        assertEquals(1, backend.pauses);
        assertEquals(List.of(KeyEvent.KEYCODE_MEDIA_PAUSE), backend.mediaKeys);

        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);
        setVolume(3);
        assertEquals(1, backend.resumes);
        assertEquals(List.of(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY), backend.mediaKeys);
    }

    @Test
    public void ignoresNonMusicStreamBroadcasts() {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
        sendVolumeBroadcast(AudioManager.STREAM_RING);
        assertEquals(0, backend.pauses);
    }

    @Test
    public void disablingStopsWatchingAndClearsPausedState() {
        setVolume(0);
        assertEquals(1, backend.pauses);
        assertTrue(adaptive.isPausedByAdaptive());

        adaptive.applyEnabled(false);
        assertFalse(adaptive.isPausedByAdaptive());
        assertNull(backend.listener);

        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);
        setVolume(5);
        assertEquals(0, backend.resumes);
    }

    @Test
    public void rapidZeroBounceSendsPauseThenResumeInOrder() {
        setVolume(0);
        backend.state = playerState("spotify:track:1", true, true);
        shadowAudio.setIsMusicActive(false);
        now.addAndGet(150L);
        setVolume(2);
        assertEquals(1, backend.pauses);
        assertEquals(1, backend.resumes);
    }

    @Test
    public void seedsPatchDefaultOnceWithoutOverwritingUserToggle() {
        AdaptivePlayback.resetForTest(Boolean.FALSE);
        assertFalse(AdaptivePlayback.isEnabled(context));

        AdaptivePlayback.setEnabled(context, true);
        AdaptivePlayback.resetForTest(Boolean.FALSE);
        assertTrue(AdaptivePlayback.isEnabled(context));
    }

    @Implements(value = InstalledPatches.class, isInAndroidSdk = false)
    public static class AdaptiveOnly {
        @Implementation public static boolean adaptivePlayback() { return true; }
    }

    @Test
    @Config(shadows = AdaptiveOnly.class)
    public void settingsRootShowsPlaybackAndOpensAdaptivePlaybackToggle() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            SpicetifySettingsScreen.open(controller.get(), null);
            Dialog rootDialog = ShadowDialog.getLatestDialog();
            View row = findClickable(rootDialog.getWindow().getDecorView(), "Playback, Adaptive playback");
            assertNotNull(row);

            row.performClick();
            Dialog playbackDialog = ShadowDialog.getLatestDialog();
            assertEquals("Playback", playbackDialog.getWindow().getAttributes().getTitle().toString());
            assertTrue(hasText(playbackDialog.getWindow().getDecorView(), "Adaptive playback"));
        }
    }

    private void setVolume(int volume) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0);
        sendVolumeBroadcast(AudioManager.STREAM_MUSIC);
    }

    private void sendVolumeBroadcast(int streamType) {
        Intent intent = new Intent(AdaptivePlayback.VOLUME_CHANGED_ACTION);
        intent.putExtra(AdaptivePlayback.EXTRA_VOLUME_STREAM_TYPE, streamType);
        context.sendBroadcast(intent);
        shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    private static Esperanto.PlayerState playerState(String uri, boolean playing, boolean paused) {
        Esperanto.PlayerState s = new Esperanto.PlayerState();
        s.trackUri = uri;
        s.playing = playing;
        s.paused = paused;
        return s;
    }

    private View findClickable(View view, String desc) {
        if (view.isClickable() && view.getContentDescription() != null
                && desc.contentEquals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findClickable(g.getChildAt(i), desc);
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean hasText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return true;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasText(g.getChildAt(i), text)) return true;
            }
        }
        return false;
    }

    private static final class FakeBackend implements AdaptivePlayback.Backend {
        Esperanto.PlayerState state;
        PlayerBridge.StateListener listener;
        int pauses;
        int resumes;
        boolean failNextPause;
        boolean failNextResume;
        final List<Integer> mediaKeys = new ArrayList<>();

        @Override
        public void pause(AdaptivePlayback.CommandCallback callback) {
            pauses++;
            if (failNextPause) {
                failNextPause = false;
                callback.onFailed("bridge not connected");
            }
        }

        @Override
        public void resume(AdaptivePlayback.CommandCallback callback) {
            resumes++;
            if (failNextResume) {
                failNextResume = false;
                callback.onFailed("bridge not connected");
            }
        }

        @Override
        public void mediaKey(int keyCode) {
            mediaKeys.add(keyCode);
        }

        @Override
        public Esperanto.PlayerState lastState() {
            return state;
        }

        @Override
        public void addStateListener(PlayerBridge.StateListener listener) {
            this.listener = listener;
        }

        @Override
        public void removeStateListener(PlayerBridge.StateListener listener) {
            if (this.listener == listener) this.listener = null;
        }

        void emit(Esperanto.PlayerState next) {
            state = next;
            if (listener != null) listener.onState(next);
        }
    }
}
