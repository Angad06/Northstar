package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
    public void stylesButtonsPillsPlaySearchSeekBarSwitchAndRestoresAll() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            // Slightly wide circular button (48x40) gets centered square InsetDrawable.
            ImageButton back = new ImageButton(activity);
            Drawable origBack = pillDrawable(0x99282828, 20f);
            back.setBackground(origBack);
            root.addView(back);
            layout(back, 48, 40);

            // Neutral gradient pill (+ Add).
            Button addPill = new Button(activity);
            addPill.setText("+ Add");
            Drawable origPill = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF323234, 0xFF242426});
            addPill.setBackground(origPill);
            root.addView(addPill);
            layout(addPill, 108, 36);

            // Saturated accent Play circle.
            ImageButton play = new ImageButton(activity);
            Drawable origPlay = pillDrawable(0xFF1DB954, 28f);
            play.setBackground(origPlay);
            root.addView(play);
            layout(play, 56, 56);

            // Search EditText.
            EditText search = new EditText(activity);
            Drawable origSearch = pillDrawable(0xFF333333, 20f);
            search.setBackground(origSearch);
            root.addView(search);
            layout(search, 220, 44);

            // Playback SeekBar with XML tints + splitTrack.
            SeekBar seekBar = new SeekBar(activity);
            ColorStateList white = ColorStateList.valueOf(Color.WHITE);
            ColorStateList green = ColorStateList.valueOf(0xFF1DB954);
            seekBar.setThumbTintList(white);
            seekBar.setProgressTintList(green);
            seekBar.setProgressBackgroundTintList(white);
            seekBar.setSplitTrack(true);
            Drawable origThumb = seekBar.getThumb();
            Drawable origProgress = seekBar.getProgressDrawable();
            root.addView(seekBar);
            layout(seekBar, 320, 32);

            // Tiny 4dp progress strip must be skipped.
            SeekBar tinyBar = new SeekBar(activity);
            Drawable origTiny = tinyBar.getProgressDrawable();
            root.addView(tinyBar);
            layout(tinyBar, 320, 4);

            // Switch toggle.
            Switch toggle = new Switch(activity);
            Drawable origSwThumb = toggle.getThumbDrawable();
            Drawable origSwTrack = toggle.getTrackDrawable();
            root.addView(toggle);
            layout(toggle, 64, 32);

            // Transparent clickable row must NOT be touched.
            LinearLayout row = new LinearLayout(activity);
            row.setClickable(true);
            row.setBackground(new ColorDrawable(Color.TRANSPARENT));
            root.addView(row);
            layout(row, 200, 44);

            SpotifyGlassChrome.ScanStats stats = SpotifyGlassChrome.styleActivity(activity);
            assertEquals(1, stats.circles);
            assertEquals(1, stats.pills);
            assertEquals(1, stats.accentButtons);
            assertEquals(1, stats.inputs);
            assertEquals(1, stats.sliders);
            assertEquals(1, stats.switches);
            assertTrue(stats.recipe.contains("q=Quality"));
            assertTrue(stats.recipe.contains("film=29%"));

            // Wide circle wrapped to centered square InsetDrawable (no oval stretch / double bubble).
            assertTrue(back.getBackground() instanceof InsetDrawable);
            assertTrue(((InsetDrawable) back.getBackground()).getDrawable() instanceof HexaGunGlassDrawable);
            assertTrue(addPill.getBackground() instanceof HexaGunGlassDrawable);
            assertSame(origPlay, play.getBackground());
            assertTrue(play.getForeground() instanceof HexaGunGlassDrawable);
            assertTrue(search.getBackground() instanceof HexaGunGlassDrawable);
            assertFalse(row.getBackground() instanceof HexaGunGlassDrawable);

            // SeekBar tints & splitTrack cleared; tiny strip untouched.
            assertFalse(seekBar.getSplitTrack());
            assertNull(seekBar.getThumbTintList());
            assertNull(seekBar.getProgressTintList());
            assertNull(seekBar.getProgressBackgroundTintList());
            assertNotSame(origThumb, seekBar.getThumb());
            assertNotSame(origProgress, seekBar.getProgressDrawable());
            assertSame(origTiny, tinyBar.getProgressDrawable());

            // Switch got HexaGun glass drawables.
            assertNotSame(origSwThumb, toggle.getThumbDrawable());
            assertNotSame(origSwTrack, toggle.getTrackDrawable());

            // Live restore restores EVERY property.
            HexaGunGlassConfig.setEverywhere(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertSame(origBack, back.getBackground());
            assertSame(origPill, addPill.getBackground());
            assertSame(origPlay, play.getBackground());
            assertNull(play.getForeground());
            assertSame(origSearch, search.getBackground());
            assertTrue(seekBar.getSplitTrack());
            assertEquals(white, seekBar.getThumbTintList());
            assertEquals(green, seekBar.getProgressTintList());
            assertSame(origThumb, seekBar.getThumb());
            assertSame(origProgress, seekBar.getProgressDrawable());
            assertSame(origSwThumb, toggle.getThumbDrawable());
            assertSame(origSwTrack, toggle.getTrackDrawable());
        }
    }

    @Test
    public void snapsToInnerMiniPlayerCardClearsBackdropsInsetsProgressAndRestores() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            FrameLayout outerWrapper = new FrameLayout(activity);
            FrameLayout innerCard = new FrameLayout(activity);
            Drawable maroonBg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF4A2018, 0xFF28100C});
            innerCard.setBackground(maroonBg);

            View backdropLeaf = new View(activity);
            backdropLeaf.setBackground(new ColorDrawable(0xFF4A2018));
            innerCard.addView(backdropLeaf);

            ImageView wideBanner = new ImageView(activity);
            wideBanner.setImageDrawable(new ColorDrawable(0xFF331111));
            innerCard.addView(wideBanner);

            ImageView art = new ImageView(activity);
            art.setImageDrawable(new ColorDrawable(0xFFAA3344));
            innerCard.addView(art);

            ProgressBar miniProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            innerCard.addView(miniProgress);

            outerWrapper.addView(innerCard);
            root.addView(outerWrapper);

            layout(outerWrapper, 400, 72);
            layout(innerCard, 384, 56);
            layout(backdropLeaf, 384, 56);
            layout(wideBanner, 384, 56);
            layout(art, 40, 40);
            layout(miniProgress, 384, 3);

            assertSame(innerCard, SpotifyGlassChrome.resolveInnerMiniCard(outerWrapper, 1f));
            SpotifyGlassChrome.applyMiniPlayer(innerCard, 1f, SpotifyGlassChrome.Recipe.from(activity, true));

            assertFalse(outerWrapper.getBackground() instanceof HexaGunGlassDrawable);
            assertTrue(innerCard.getBackground() instanceof HexaGunGlassDrawable);
            assertTrue(innerCard.getForeground() instanceof HexaGunGlassDrawable);
            assertEquals(0f, backdropLeaf.getAlpha(), 0.001f);
            assertNotNull(backdropLeaf.getBackground());
            assertEquals(0, backdropLeaf.getBackground().getAlpha());
            assertEquals(0f, wideBanner.getAlpha(), 0.001f);
            assertEquals(1f, art.getAlpha(), 0.001f);
            assertTrue(art.getClipToOutline());
            assertTrue(miniProgress.getPaddingLeft() >= 12);
            assertTrue(miniProgress.getPaddingRight() >= 12);

            HexaGunGlassConfig.setEverywhere(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertSame(maroonBg, innerCard.getBackground());
            assertNull(innerCard.getForeground());
            assertEquals(1f, backdropLeaf.getAlpha(), 0.001f);
            assertEquals(255, backdropLeaf.getBackground().getAlpha());
            assertEquals(1f, wideBanner.getAlpha(), 0.001f);
            assertEquals(0, miniProgress.getPaddingLeft());
            assertEquals(0, miniProgress.getPaddingRight());
        }
    }

    @Test
    public void hexaGunOpticsAndConfigDefaultsWork() {
        int medium = HexaGunOptics.tintedGlassMedium(0x202226, 0x1DB954, 0.5f);
        assertTrue(((medium >> 8) & 0xFF) > (medium & 0xFF));
        assertTrue(HexaGunOptics.luminance(0xFFFFFF) > 0.99f);
        assertTrue(HexaGunOptics.applyVibrancy(0x608070, 1.32f) != 0);

        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        HexaGunGlassConfig.seedIfNeeded(context);
        assertFalse(HexaGunGlassConfig.everywhere(context));
        assertEquals(HexaGunGlassConfig.QUALITY_QUALITY, HexaGunGlassConfig.quality(context));
        assertTrue(HexaGunGlassConfig.ios27(context));
        assertTrue(HexaGunGlassConfig.frost(context));
        assertEquals(70, HexaGunGlassConfig.colourPct(context));
        assertEquals(4, HexaGunGlassConfig.frostDp(context));
        assertEquals(29, HexaGunGlassConfig.filmPct(context));
        assertFalse(HexaGunGlassConfig.dispersion(context));
        assertEquals(24, HexaGunGlassConfig.miniRadiusDp(context));

        HexaGunGlassConfig.setEverywhere(context, true);
        HexaGunGlassConfig.setQuality(context, HexaGunGlassConfig.QUALITY_FASTEST);
        assertFalse(HexaGunGlassConfig.frost(context));
        assertFalse(HexaGunGlassConfig.dispersion(context));
    }

    @Test
    public void gpuDrawablesAndLevelDrivenWidgetsRenderSafely() {
        Bitmap bmp = Bitmap.createBitmap(260, 80, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        for (HexaGunGlassDrawable.Mode mode : HexaGunGlassDrawable.Mode.values()) {
            HexaGunGlassDrawable d = new HexaGunGlassDrawable(
                    mode, null, 2f, mode == HexaGunGlassDrawable.Mode.SURFACE ? 24f : 0f, true, 0xFF1E1E22);
            d.setBounds(0, 0, 260, 80);
            d.draw(canvas);
            d.syncConfig(false, 0xFFF2F2F7, 0.35f, 8f, 1.32f,
                    true, true, true, HexaGunGlassConfig.QUALITY_QUALITY,
                    mode == HexaGunGlassDrawable.Mode.SURFACE ? 24f : 0f);
            d.setState(new int[]{android.R.attr.state_pressed});
            d.draw(canvas);
        }

        Drawable sTrack = SpotifyGlassWidgets.sliderTrack(context, 0xFF1DB954, true);
        Drawable pLayer = ((LayerDrawable) sTrack).findDrawableByLayerId(android.R.id.progress);
        pLayer.setBounds(0, 0, 240, 24);
        for (int lvl : new int[]{0, 2500, 10000}) {
            pLayer.setLevel(lvl);
            pLayer.draw(canvas);
        }

        Drawable swTrack = SpotifyGlassWidgets.switchTrack(context, 0xFF1DB954, true);
        swTrack.setBounds(0, 0, 128, 56);
        swTrack.draw(canvas);

        Drawable swThumb = SpotifyGlassWidgets.switchThumb(context, 0xFF1DB954, true);
        swThumb.setBounds(0, 0, 96, 60);
        swThumb.setState(new int[]{android.R.attr.state_pressed});
        swThumb.draw(canvas);

        Button btn = new Button(context);
        SpotifyGlassWidgets.styleButton(btn, true, true, 0xFF1DB954);
        assertTrue(btn.getBackground() instanceof HexaGunGlassDrawable);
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
