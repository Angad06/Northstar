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

            SpotifyGlassChrome.Recipe recipe = SpotifyGlassChrome.Recipe.from(activity, true);
            SpotifyGlassChrome.applyMiniPlayer(mini, 1f, recipe);
            assertTrue(mini.getBackground() instanceof HexaGunGlassDrawable);
            assertEquals(HexaGunGlassDrawable.Mode.SURFACE,
                    ((HexaGunGlassDrawable) mini.getBackground()).mode());
            assertTrue(mini.getForeground() instanceof HexaGunGlassDrawable);
            assertEquals(HexaGunGlassDrawable.Mode.RIM_OVERLAY,
                    ((HexaGunGlassDrawable) mini.getForeground()).mode());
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

            // Search EditText gets a frosted HexaGun Liquid Glass capsule pill.
            EditText search = new EditText(activity);
            Drawable searchBg = pillDrawable(0xFF333333, 20f);
            search.setBackground(searchBg);
            root.addView(search);
            layout(search, 220, 44);

            SpotifyGlassChrome.ScanStats stats = SpotifyGlassChrome.styleActivity(activity);
            assertEquals(1, stats.circles);
            assertEquals(1, stats.pills);
            assertEquals(2, stats.accentButtons);
            assertEquals(1, stats.inputs);
            assertEquals(1, stats.sliders);
            assertEquals(1, stats.switches);
            assertTrue(stats.recipe.contains("q=Quality"));
            assertTrue(stats.recipe.contains("ios27=true"));
            assertTrue(stats.recipe.contains("film=29%"));

            // Back circle -> HexaGun CAPSULE glass background.
            assertTrue(back.getBackground() instanceof HexaGunGlassDrawable);
            // Gradient pill -> HexaGun CAPSULE glass background.
            assertTrue(addPill.getBackground() instanceof HexaGunGlassDrawable);
            // Accent & white Play circles keep original bg + get HexaGun RIM_OVERLAY sheen.
            assertSame(originalPlayBg, play.getBackground());
            assertTrue(play.getForeground() instanceof HexaGunGlassDrawable);
            assertSame(originalWhiteBg, whitePlay.getBackground());
            assertTrue(whitePlay.getForeground() instanceof HexaGunGlassDrawable);
            // Slider & Switch got HexaGun glass drawables!
            assertNotSame(origThumb, seekBar.getThumb());
            assertNotSame(origProgress, seekBar.getProgressDrawable());
            assertNotSame(origSwitchThumb, toggle.getThumbDrawable());
            assertNotSame(origSwitchTrack, toggle.getTrackDrawable());
            // Search input got HexaGun CAPSULE glass pill; transparent row stayed untouched.
            assertFalse(row.getBackground() instanceof HexaGunGlassDrawable);
            assertTrue(search.getBackground() instanceof HexaGunGlassDrawable);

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
            assertSame(searchBg, search.getBackground());
            assertSame(origThumb, seekBar.getThumb());
            assertSame(origProgress, seekBar.getProgressDrawable());
            assertSame(origSwitchThumb, toggle.getThumbDrawable());
            assertSame(origSwitchTrack, toggle.getTrackDrawable());
        }
    }

    @Test
    public void hexaGunOpticsProducesValidSdfBevelSpecularAndVibrancy() {
        HexaGunOptics.SdfSample inside = HexaGunOptics.roundedRectSdf(0f, 0f, 50f, 20f, 12f);
        assertTrue(inside.distance < -10f);
        HexaGunOptics.SdfSample corner = HexaGunOptics.roundedRectSdf(48f, 18f, 50f, 20f, 12f);
        assertTrue(corner.nx > 0f && corner.ny > 0f);
        assertEquals(1f, (float) Math.hypot(corner.nx, corner.ny), 0.01f);

        assertEquals(1f, HexaGunOptics.edgeCoverage(-10f, 1.5f), 0.001f);
        assertEquals(0f, HexaGunOptics.edgeCoverage(10f, 1.5f), 0.001f);
        assertTrue(HexaGunOptics.bevelSlope(-0.5f, 10f, 2f) > HexaGunOptics.bevelSlope(-8f, 10f, 2f));
        assertEquals(0f, HexaGunOptics.bevelSlope(1f, 10f, 2f), 0.001f);

        HexaGunOptics.SpecularSample spec = HexaGunOptics.directionalSpecular(
                -0.6f, -0.8f, -1.0f, 10f, 1.0f, -0.58f, -0.81f, 9f);
        assertTrue(spec.totalWhite() > 0f);

        assertTrue(HexaGunOptics.cornerRimBoost(0.7f, 0.7f) > HexaGunOptics.cornerRimBoost(1f, 0f));
        int prgb = HexaGunOptics.prismaticRimRgb(10f, -5f, 0.7f, 0.7f, 0f);
        assertTrue(HexaGunOptics.luminance(prgb) > 0.2f);
        int medium = HexaGunOptics.tintedGlassMedium(0x202226, 0x1DB954, 0.5f);
        assertTrue(((medium >> 8) & 0xFF) > (medium & 0xFF));
        int vibrant = HexaGunOptics.applyVibrancy(0x608070, 1.3f);
        assertTrue(((vibrant >> 8) & 0xFF) >= ((0x608070 >> 8) & 0xFF));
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
    public void seedsHexaGunDefaultsOnceAndPersistsControls() {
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

        HexaGunGlassConfig.setQuality(context, HexaGunGlassConfig.QUALITY_QUALITY);
        HexaGunGlassConfig.setDispersion(context, true);
        HexaGunGlassConfig.setColourPct(context, 85);
        HexaGunGlassConfig.setFrostDp(context, 12);
        HexaGunGlassConfig.setFilmPct(context, 35);
        HexaGunGlassConfig.setMiniRadiusDp(context, 28);

        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        HexaGunGlassConfig.seedIfNeeded(context);
        assertTrue(HexaGunGlassConfig.everywhere(context));
        assertEquals(HexaGunGlassConfig.QUALITY_QUALITY, HexaGunGlassConfig.quality(context));
        assertTrue(HexaGunGlassConfig.dispersion(context));
        assertEquals(85, HexaGunGlassConfig.colourPct(context));
        assertEquals(12, HexaGunGlassConfig.frostDp(context));
        assertEquals(35, HexaGunGlassConfig.filmPct(context));
        assertEquals(28, HexaGunGlassConfig.miniRadiusDp(context));
    }

    @Test
    public void allHexaGunDrawablesAndWidgetsRenderSafelyOnSoftwareCanvas() {
        Bitmap bmp = Bitmap.createBitmap(260, 80, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        for (HexaGunGlassDrawable.Mode mode : HexaGunGlassDrawable.Mode.values()) {
            HexaGunGlassDrawable drawable = new HexaGunGlassDrawable(
                    mode, null, 2f, mode == HexaGunGlassDrawable.Mode.SURFACE ? 24f : 0f,
                    true, 0xFF1E1E22);
            drawable.setBounds(0, 0, 260, 80);
            drawable.draw(canvas);
            drawable.syncConfig(false, 0xFFF2F2F7, 0.35f, 8f, 1.35f,
                    true, true, true, HexaGunGlassConfig.QUALITY_QUALITY,
                    mode == HexaGunGlassDrawable.Mode.SURFACE ? 24f : 0f);
            drawable.setState(new int[]{android.R.attr.state_pressed});
            drawable.draw(canvas);
        }
        Drawable track = SpotifyGlassWidgets.switchTrack(context, 0xFF1DB954, true);
        track.setBounds(0, 0, 128, 56);
        track.draw(canvas);
        Drawable thumb = SpotifyGlassWidgets.switchThumb(context, 0xFF1DB954, true);
        thumb.setBounds(0, 0, 96, 60);
        thumb.setState(new int[]{android.R.attr.state_pressed});
        thumb.draw(canvas);
        Drawable sThumb = SpotifyGlassWidgets.sliderThumb(context, 0xFF1DB954, true);
        sThumb.setBounds(0, 0, 72, 72);
        sThumb.setState(new int[]{android.R.attr.state_pressed});
        sThumb.draw(canvas);
        Drawable sTrack = SpotifyGlassWidgets.sliderTrack(context, 0xFF1DB954, true);
        sTrack.setBounds(0, 0, 240, 24);
        sTrack.draw(canvas);

        Button btn = new Button(context);
        SpotifyGlassWidgets.styleButton(btn, true, true, 0xFF1DB954);
        assertTrue(btn.getBackground() instanceof HexaGunGlassDrawable);
    }

    @Test
    public void seekBarClearsXmlTintsDisablesSplitTrackSkipsTinyBarsAndRestores() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            SeekBar scrubber = new SeekBar(activity);
            android.content.res.ColorStateList white = android.content.res.ColorStateList.valueOf(Color.WHITE);
            android.content.res.ColorStateList green = android.content.res.ColorStateList.valueOf(0xFF1DB954);
            scrubber.setThumbTintList(white);
            scrubber.setProgressTintList(green);
            scrubber.setProgressBackgroundTintList(white);
            scrubber.setSplitTrack(true);
            Drawable origThumb = scrubber.getThumb();
            Drawable origProgress = scrubber.getProgressDrawable();
            root.addView(scrubber);
            layout(scrubber, 320, 32);

            // Tiny 4dp mini-player progress strip should NOT be touched.
            SeekBar miniStrip = new SeekBar(activity);
            Drawable origStripProgress = miniStrip.getProgressDrawable();
            root.addView(miniStrip);
            layout(miniStrip, 360, 4);

            SpotifyGlassChrome.ScanStats stats = SpotifyGlassChrome.styleActivity(activity);
            assertEquals(1, stats.sliders);
            assertFalse(scrubber.getSplitTrack());
            assertNull(scrubber.getThumbTintList());
            assertNull(scrubber.getProgressTintList());
            assertNull(scrubber.getProgressBackgroundTintList());
            assertNotSame(origThumb, scrubber.getThumb());
            assertNotSame(origProgress, scrubber.getProgressDrawable());
            // Tiny strip stayed stock.
            assertSame(origStripProgress, miniStrip.getProgressDrawable());

            // Level-driven progress renders cleanly at 0%, 25%, 100%.
            Bitmap bmp = Bitmap.createBitmap(240, 24, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            Drawable progressLayer = ((android.graphics.drawable.LayerDrawable) scrubber.getProgressDrawable())
                    .findDrawableByLayerId(android.R.id.progress);
            progressLayer.setBounds(0, 0, 240, 24);
            for (int lvl : new int[]{0, 2500, 10000}) {
                progressLayer.setLevel(lvl);
                progressLayer.draw(canvas);
            }

            // Turning off restores tints, splitTrack, thumb, and progressDrawable.
            SpotifyGlassChrome.setEverywhereEnabled(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertTrue(scrubber.getSplitTrack());
            assertEquals(white, scrubber.getThumbTintList());
            assertEquals(green, scrubber.getProgressTintList());
            assertSame(origThumb, scrubber.getThumb());
            assertSame(origProgress, scrubber.getProgressDrawable());
        }
    }

    @Test
    public void snapsToInnerMiniPlayerCardClearsBackdropAndInsetsProgress() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            // Outer wrapper taller than inner card (exact bug from user screenshot!).
            FrameLayout outerWrapper = new FrameLayout(activity);
            outerWrapper.setId(activity.getResources().getIdentifier("now_playing_bar", "id", activity.getPackageName()));
            FrameLayout innerCard = new FrameLayout(activity);
            Drawable maroonBg = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF4A2018, 0xFF28100C});
            innerCard.setBackground(maroonBg);

            // Wide decorative backdrop leaf View inside innerCard (should be hidden!).
            View backdropLeaf = new View(activity);
            backdropLeaf.setBackground(new ColorDrawable(0xFF4A2018));
            innerCard.addView(backdropLeaf);

            // Wide banner ImageView backdrop (w >= 3*h, should be hidden!).
            ImageView wideBanner = new ImageView(activity);
            wideBanner.setImageDrawable(new ColorDrawable(0xFF331111));
            innerCard.addView(wideBanner);

            // Square album art (must stay visible & get rounded corners!).
            ImageView art = new ImageView(activity);
            art.setImageDrawable(new ColorDrawable(0xFFAA3344));
            innerCard.addView(art);

            // Thin bottom progress strip (must get horizontal padding inset inside pill curve!).
            android.widget.ProgressBar miniProgress = new android.widget.ProgressBar(
                    activity, null, android.R.attr.progressBarStyleHorizontal);
            innerCard.addView(miniProgress);

            outerWrapper.addView(innerCard);
            root.addView(outerWrapper);

            layout(outerWrapper, 400, 72);
            layout(innerCard, 384, 56);
            layout(backdropLeaf, 384, 56);
            layout(wideBanner, 384, 56);
            layout(art, 40, 40);
            layout(miniProgress, 384, 3);

            // resolveInnerMiniCard snaps directly onto innerCard (56dp), NOT outerWrapper (72dp).
            assertSame(innerCard, SpotifyGlassChrome.resolveInnerMiniCard(outerWrapper, 1f));

            SpotifyGlassChrome.Recipe recipe = SpotifyGlassChrome.Recipe.from(activity, true);
            SpotifyGlassChrome.applyMiniPlayer(innerCard, 1f, recipe);

            // Outer wrapper stayed untouched; innerCard got HexaGun glass.
            assertFalse(outerWrapper.getBackground() instanceof HexaGunGlassDrawable);
            assertTrue(innerCard.getBackground() instanceof HexaGunGlassDrawable);
            assertTrue(innerCard.getForeground() instanceof HexaGunGlassDrawable);
            // Wide backdrops cleared & hidden!
            assertEquals(0f, backdropLeaf.getAlpha(), 0.001f);
            assertNull(backdropLeaf.getBackground());
            assertEquals(0f, wideBanner.getAlpha(), 0.001f);
            // Square album art untouched & rounded!
            assertEquals(1f, art.getAlpha(), 0.001f);
            assertTrue(art.getClipToOutline());
            // Bottom progress strip inset cleanly inside curved edge!
            assertTrue(miniProgress.getPaddingLeft() >= 12);
            assertTrue(miniProgress.getPaddingRight() >= 12);

            // Turning off restores everything cleanly!
            SpotifyGlassChrome.setEverywhereEnabled(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertSame(maroonBg, innerCard.getBackground());
            assertNull(innerCard.getForeground());
            assertEquals(1f, backdropLeaf.getAlpha(), 0.001f);
            assertEquals(1f, wideBanner.getAlpha(), 0.001f);
            assertEquals(0, miniProgress.getPaddingLeft());
            assertEquals(0, miniProgress.getPaddingRight());
        }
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
