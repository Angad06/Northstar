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
    public void stylesMiniPlayerCirclesPillsAndAccentPlayAndRestoresOnDisable() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            FrameLayout root = new FrameLayout(activity);
            activity.setContentView(root);
            layout(root, 400, 900);

            // Mini-player with neutral flat wrapper background + ImageView artwork.
            FrameLayout mini = new FrameLayout(activity);
            mini.setId(activity.getResources().getIdentifier("now_playing_view_container", "id",
                    activity.getPackageName()));
            Drawable originalMiniBg = new ColorDrawable(0xFF242424);
            mini.setBackground(originalMiniBg);
            FrameLayout innerWrapper = new FrameLayout(activity);
            Drawable originalInnerBg = new ColorDrawable(0xFF2A2A2A);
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

            // Apply mini-player directly via helper (id may not exist in test package resources).
            SpotifyGlassChrome.applyMiniPlayer(mini, 1f, true, 0xFF1E1E22, 1);
            assertTrue(mini.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.SURFACE,
                    ((SpotifyGlassSurfaceDrawable) mini.getBackground()).mode());
            assertTrue(mini.getForeground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY,
                    ((SpotifyGlassSurfaceDrawable) mini.getForeground()).mode());
            assertTrue(mini.getClipToOutline());
            assertSame(artDrawable, albumArt.getDrawable());

            // Neutral circular back button (40x40).
            ImageButton back = new ImageButton(activity);
            Drawable originalBackBg = pillDrawable(0x99282828, 20f);
            back.setBackground(originalBackBg);
            root.addView(back);
            layout(back, 40, 40);

            // Neutral action pill (+ Add, 108x36).
            Button addPill = new Button(activity);
            addPill.setText("+ Add");
            Drawable originalPillBg = pillDrawable(0xFF2A2A2A, 18f);
            addPill.setBackground(originalPillBg);
            root.addView(addPill);
            layout(addPill, 108, 36);

            // Saturated accent Play button (56x56 purple circle).
            ImageButton play = new ImageButton(activity);
            Drawable originalPlayBg = pillDrawable(0xFF8B7CFF, 28f);
            play.setBackground(originalPlayBg);
            root.addView(play);
            layout(play, 56, 56);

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
            assertEquals(1, stats.accentButtons);

            // Back circle -> CAPSULE Liquid Glass background.
            assertTrue(back.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.CAPSULE,
                    ((SpotifyGlassSurfaceDrawable) back.getBackground()).mode());
            assertTrue(back.getClipToOutline());

            // Action pill -> CAPSULE Liquid Glass background.
            assertTrue(addPill.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.CAPSULE,
                    ((SpotifyGlassSurfaceDrawable) addPill.getBackground()).mode());

            // Accent play button -> keeps original purple background + RIM_OVERLAY foreground sheen!
            assertSame(originalPlayBg, play.getBackground());
            assertTrue(play.getForeground() instanceof SpotifyGlassSurfaceDrawable);
            assertEquals(SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY,
                    ((SpotifyGlassSurfaceDrawable) play.getForeground()).mode());

            // Ignored views remain stock.
            assertFalse(row.getBackground() instanceof SpotifyGlassSurfaceDrawable);
            assertSame(searchBg, search.getBackground());

            // Diagnostics includes Chrome line.
            assertTrue(SpotifyGlassDiagnostics.summary().contains("Chrome:"));

            // Turning off restores EVERY modified view immediately.
            SpotifyGlassChrome.setEverywhereEnabled(activity, false);
            SpotifyGlassChrome.styleActivity(activity);
            assertSame(originalMiniBg, mini.getBackground());
            assertNull(mini.getForeground());
            assertSame(originalBackBg, back.getBackground());
            assertSame(originalPillBg, addPill.getBackground());
            assertSame(originalPlayBg, play.getBackground());
            assertNull(play.getForeground());
        }
    }

    @Test
    public void classifiesColorDrawablesAndNestedAccentsAccurately() {
        assertTrue(SpotifyGlassChrome.isSaturatedColor(0xFF1DB954)); // Spotify green
        assertTrue(SpotifyGlassChrome.isSaturatedColor(0xFF8B7CFF)); // User's purple theme play button
        assertFalse(SpotifyGlassChrome.isSaturatedColor(0xFF282828)); // Dark neutral gray
        assertFalse(SpotifyGlassChrome.isSaturatedColor(0x99301A1A)); // Dark muted translucent circle

        assertTrue(SpotifyGlassChrome.isFlatNeutralBackground(new ColorDrawable(0xFF242424)));
        assertFalse(SpotifyGlassChrome.isFlatNeutralBackground(new ColorDrawable(0xFF1DB954)));
        assertFalse(SpotifyGlassChrome.isFlatNeutralBackground(new ColorDrawable(Color.TRANSPARENT)));
    }

    @Test
    public void seedsPatchDefaultOnceAndCyclesIntensity() {
        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        SpotifyGlassChrome.seedIfNeeded(context);
        assertFalse(SpotifyGlassChrome.everywhereEnabled(context));

        SpotifyGlassChrome.setEverywhereEnabled(context, true);
        SpotifyGlassChrome.resetForTest(Boolean.FALSE);
        SpotifyGlassChrome.seedIfNeeded(context);
        assertTrue(SpotifyGlassChrome.everywhereEnabled(context));

        SpotifyGlassChrome.setIntensity(context, 0);
        assertEquals("Subtle", SpotifyGlassChrome.intensityLabel(SpotifyGlassChrome.intensity(context)));
        SpotifyGlassChrome.setIntensity(context, 2);
        assertEquals("Vivid", SpotifyGlassChrome.intensityLabel(SpotifyGlassChrome.intensity(context)));
    }

    @Test
    public void surfaceCapsuleAndRimOverlayDrawSafelyOnSoftwareCanvas() {
        Bitmap bmp = Bitmap.createBitmap(240, 80, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        for (SpotifyGlassSurfaceDrawable.Mode mode : SpotifyGlassSurfaceDrawable.Mode.values()) {
            SpotifyGlassSurfaceDrawable drawable = new SpotifyGlassSurfaceDrawable(
                    mode, null, 2f, mode == SpotifyGlassSurfaceDrawable.Mode.SURFACE ? 24f : 0f,
                    mode == SpotifyGlassSurfaceDrawable.Mode.SURFACE ? 6f : 0f, true, 0xFF1E1E22, 1);
            drawable.setBounds(0, 0, 240, 80);
            drawable.draw(canvas);
            drawable.updateAppearance(false, 0xFFF2F2F7, 2);
            drawable.draw(canvas);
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
