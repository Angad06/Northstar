package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class SpotifyGlassChromeTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences(SpotifyGlassChrome.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit();
        SpotifyGlassChrome.resetForTest(null);
    }

    @After
    public void tearDown() {
        SpotifyGlassChrome.resetForTest(null);
    }

    @Test
    public void stylesMiniPlayerCirclesPillsAccentWhitePlaySlidersSwitchesAndRestores() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            // Mini-player with SATURATED album-matched green gradient wrapper + square album art.
            FrameLayout mini = new FrameLayout(activity);
            Drawable originalMiniBg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF1DB954, 0xFF0E4A25});
            mini.setBackground(originalMiniBg);
            FrameLayout innerWrapper = new FrameLayout(activity);
            Drawable originalInnerBg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF215E34, 0xFF12361D});
            innerWrapper.setBackground(originalInnerBg);
            ImageView albumArt = new ImageView(activity);
            Drawable artDrawable = new ColorDrawable(0xFFCC3344);
            albumArt.setImageDrawable(artDrawable);
            innerWrapper.addView(albumArt);
            mini.addView(innerWrapper);
            root.addView(mini);
            layout(mini, 400, 64);
            layout(innerWrapper, 400, 64);
            layout(albumArt, 48, 48);

            SpotifyGlassChrome.applyMiniPlayer(mini, 1f, true, 0xFF1E1E22, 72, 16, 18);
            assertTrue(mini.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.SURFACE,
                    ((SpotifyGlassSurfaceDrawable) mini.getBackground()).mode());
            assertTrue(mini.getForeground() instanceof SpotifyGlassSurfaceDrawable);
            // Gradient wrapper cleared so live blur shines through!
            assertNull(innerWrapper.getBackground());
            // Album art untouched and rounded cleanly!
            assertSame(artDrawable, albumArt.getDrawable());
            assertTrue(albumArt.getClipToOutline());

            // Neutral circular back button (40x40).
            ImageButton back = new ImageButton(activity);
            Drawable originalBackBg = pillDrawable(0x99282828, 20f);
            back.setBackground(originalBackBg);
            root.addView(back);
            layout(back, 40, 40);

            // Neutral action pill (+ Add, 108x36) with gradient fill.
            Button addPill = new Button(activity);
            addPill.setText("+ Add");
            Drawable originalPillBg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF323234, 0xFF242426});
            addPill.setBackground(originalPillBg);
            root.addView(addPill);
            layout(addPill, 108, 36);

            // Saturated accent Play button (56x56 purple circle).
            ImageButton play = new ImageButton(activity);
            Drawable originalPlayBg = pillDrawable(0xFF8B7CFF, 28f);
            play.setBackground(originalPlayBg);
            root.addView(play);
            layout(play, 56, 56);

            // Bright white Now Playing Play/Pause circle (64x64).
            ImageButton whitePlay = new ImageButton(activity);
            Drawable originalWhiteBg = pillDrawable(0xFFFFFFFF, 32f);
            whitePlay.setBackground(originalWhiteBg);
            root.addView(whitePlay);
            layout(whitePlay, 64, 64);

            // Playback SeekBar slider.
            SeekBar seekBar = new SeekBar(activity);
            Drawable origThumb = seekBar.getThumb();
            Drawable origProgress = seekBar.getProgressDrawable();
            root.addView(seekBar);
            layout(seekBar, 320, 32);

            // Switch toggle.
            Switch toggle = new Switch(activity);
            Drawable origSwitchThumb = toggle.getThumbDrawable();
            Drawable origSwitchTrack = toggle.getTrackDrawable();
            root.addView(toggle);
            layout(toggle, 64, 32);

            // Transparent clickable list row should NOT be touched.
            LinearLayout row = new LinearLayout(activity);
            row.setClickable(true);
            row.setBackground(new ColorDrawable(Color.TRANSPARENT));
            root.addView(row);
            layout(row, 200, 44);

            // EditText input should NOT be touched.
            EditText search = new EditText(activity);
            Drawable searchBg = pillDrawable(0xFF333333, 20f);
            search.setBackground(searchBg);
            root.addView(search);
            layout(search, 220, 44);

            SpotifyGlassChrome.ScanStats stats = SpotifyGlassChrome.styleActivity(activity);
            assertEquals(1, stats.circles);
            assertEquals(1, stats.pills);
            assertEquals(2, stats.accentButtons);
            assertEquals(1, stats.sliders);
            assertEquals(1, stats.switches);

            // Back circle -> CAPSULE glass background.
            assertTrue(back.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            // Gradient pill -> CAPSULE glass background.
            assertTrue(addPill.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            // Accent & white Play circles keep original bg + get RIM_OVERLAY sheen.
            assertSame(originalPlayBg, play.getBackground());
            assertTrue(play.getForeground() instanceof SpotifyGlassSurfaceDrawable);
            assertSame(originalWhiteBg, whitePlay.getBackground());
            assertTrue(whitePlay.getForeground() instanceof SpotifyGlassSurfaceDrawable);
            // Slider & Switch got southstar21 glass drawables!
            assertNotSame(origThumb, seekBar.getThumb());
            assertNotSame(origProgress, seekBar.getProgressDrawable());
            assertNotSame(origSwitchThumb, toggle.getThumbDrawable());
            assertNotSame(origSwitchTrack, toggle.getTrackDrawable());
            // Ignored views remain stock.
            assertFalse(row.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertSame(searchBg, search.getBackground());

            // Turning off restores EVERY modified view immediately.
            SpotifyGlassChrome.setEverywhereEnabled(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertSame(originalMiniBg, mini.getBackground());
            assertNull(mini.getForeground());
            assertSame(originalInnerBg, innerWrapper.getBackground());
            assertSame(originalBackBg, back.getBackground());
            assertSame(originalPillBg, addPill.getBackground());
            assertSame(originalPlayBg, play.getBackground());
            assertNull(play.getForeground());
            assertSame(origThumb, seekBar.getThumb());
            assertSame(origProgress, seekBar.getProgressDrawable());
            assertSame(origSwitchThumb, toggle.getThumbDrawable());
            assertSame(origSwitchTrack, toggle.getTrackDrawable());
        }
    }

    @Test
    public void classifiesGradientBrightWhiteAndOpaqueCardColors() {
        assertTrue(SpotifyGlassChrome.isSaturatedColor(0xFF1DB954));
        assertTrue(SpotifyGlassChrome.isSaturatedColor(0xFF8B7CFF));
        assertTrue(SpotifyGlassChrome.isBrightWhite(0xFFFFFFFF));
        assertFalse(SpotifyGlassChrome.isBrightWhite(0xFF282828));
        assertTrue(SpotifyGlassChrome.isOpaqueCardBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF1DB954, 0xFF0E4A25})));
        assertFalse(SpotifyGlassChrome.isOpaqueCardBackground(new ColorDrawable(Color.TRANSPARENT)));
    }

    @Test
    public void seedsPatchDefaultOnceAndPersistsSliderValues() {
        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        SpotifyGlassChrome.seedIfNeeded(context);
        assertFalse(SpotifyGlassChrome.everywhereEnabled(context));

        SpotifyGlassChrome.setEverywhereEnabled(context, true);
        SpotifyGlassChrome.setIntensityPercent(context, 90);
        SpotifyGlassChrome.setMiniBlurDp(context, 24);
        SpotifyGlassChrome.setMiniRadiusDp(context, 22);
        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        SpotifyGlassChrome.seedIfNeeded(context);
        assertTrue(SpotifyGlassChrome.everywhereEnabled(context));
        assertEquals(90, SpotifyGlassChrome.intensityPercent(context));
        assertEquals(24, SpotifyGlassChrome.miniBlurDp(context));
        assertEquals(22, SpotifyGlassChrome.miniRadiusDp(context));
    }

    @Test
    public void allGlassDrawablesRenderSafelyOnSoftwareCanvas() {
        Bitmap bmp = Bitmap.createBitmap(260, 80, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        for (SpotifyGlassSurfaceDrawable.Mode mode : SpotifyGlassSurfaceDrawable.Mode.values()) {
            SpotifyGlassSurfaceDrawable drawable = new SpotifyGlassSurfaceDrawable(
                    mode, null, 2f, mode == SpotifyGlassSurfaceDrawable.Mode.SURFACE ? 18f : 0f,
                    true, 0xFF1E1E22, 72, 16);
            drawable.setBounds(0, 0, 260, 80);
            drawable.draw(canvas);
            drawable.updateAppearance(false, 0xFFF2F2F7, 90, 22f, 20);
            drawable.draw(canvas);
        }
        Drawable track = SpotifyGlassWidgets.switchTrack(context, 0xFF1DB954, true);
        track.setBounds(0, 0, 120, 56);
        track.draw(canvas);
        Drawable thumb = SpotifyGlassWidgets.switchThumb(context, true);
        thumb.setBounds(0, 0, 80, 56);
        thumb.draw(canvas);
        Drawable sThumb = SpotifyGlassWidgets.sliderThumb(context, true);
        sThumb.setBounds(0, 0, 80, 56);
        sThumb.draw(canvas);
        Drawable sTrack = SpotifyGlassWidgets.sliderTrack(context, 0xFF1DB954, true);
        sTrack.setBounds(0, 0, 240, 24);
        sTrack.draw(canvas);
    }

    private static GradientDrawable pillDrawable(int color, float radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radius);
        return gd;
    }

    private static void layout(View v, int w, int h) {
        v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
    }
}
