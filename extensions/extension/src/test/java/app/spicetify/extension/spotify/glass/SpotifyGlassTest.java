package app.spicetify.extension.spotify.glass;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarSettings;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpotifyGlassTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        SpotifyBarApp.INSTANCE.settings(context).edit().clear().commit();
        BarKit.init(context, SpotifyBarApp.INSTANCE);
    }

    @Test
    public void defaultsSeedOnceWithoutOverwritingGarageEdits() {
        SharedPreferences prefs = SpotifyBarApp.INSTANCE.settings(context);
        SpotifyGlassDefaults.seedIfNeeded(prefs);

        assertFalse(prefs.getBoolean(BarSettings.SOLID.key, true));
        assertFalse(prefs.getBoolean(BarSettings.EXPRESSIVE.key, true));
        assertEquals(4, prefs.getInt(BarSettings.BLUR_RADIUS.key, -1));
        assertEquals(60, prefs.getInt(BarSettings.REFRACTION.key, -1));
        assertTrue(prefs.getBoolean(BarSettings.SOUTHSTAR21_STYLE.key, false));
        assertTrue(prefs.getBoolean(SpotifyGlassDefaults.SYNC_THEME_KEY, false));

        // User edits a value in the Garage; re-seeding must leave it untouched.
        prefs.edit().putInt(BarSettings.BLUR_RADIUS.key, 18).apply();
        SpotifyGlassDefaults.seedIfNeeded(prefs);
        assertEquals(18, prefs.getInt(BarSettings.BLUR_RADIUS.key, -1));
    }

    @Test
    public void barAppUsesSpotifyIdentityAndCodeLetter() {
        assertEquals("Spotify", SpotifyBarApp.INSTANCE.name());
        assertEquals('S', SpotifyBarApp.INSTANCE.codeLetter());
        assertTrue(SpotifyBarApp.INSTANCE.dark(context));
        assertEquals(4, SpotifyBarApp.INSTANCE.previewTabs(null).size());
    }

    @Test
    public void discoversHorizontalTabsAndMarksCreateAsButton() {
        LinearLayout navBar = new LinearLayout(context);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.layout(0, 0, 1080, 180);

        addTab(navBar, 0, "Home", true);
        addTab(navBar, 270, "Search", false);
        addTab(navBar, 540, "Your Library", false);
        addTab(navBar, 810, "Create", false);

        List<SpotifyTabDiscovery.DiscoveredTab> tabs = SpotifyTabDiscovery.discover(navBar);
        assertEquals(4, tabs.size());
        assertEquals("home", tabs.get(0).id);
        assertTrue(tabs.get(0).selected);
        assertTrue(tabs.get(0).opens);
        assertNotNull(tabs.get(0).iconView);

        assertEquals("search", tabs.get(1).id);
        assertFalse(tabs.get(1).selected);
        assertEquals("your_library", tabs.get(2).id);

        assertEquals("create", tabs.get(3).id);
        assertFalse(tabs.get(3).opens);
    }

    @Test
    public void ignoresDividersAndBackgroundScrimsWhenDiscoveringTabs() {
        android.widget.FrameLayout container = new android.widget.FrameLayout(context);
        container.layout(0, 0, 1080, 200);

        View scrim = new View(context);
        scrim.layout(0, 0, 1080, 200);
        container.addView(scrim);

        View divider = new View(context);
        divider.layout(0, 0, 1080, 2);
        container.addView(divider);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.layout(0, 10, 1080, 190);
        addTab(row, 0, "Home", true);
        addTab(row, 270, "Search", false);
        addTab(row, 540, "Your Library", false);
        addTab(row, 810, "Create", false);
        container.addView(row);

        List<SpotifyTabDiscovery.DiscoveredTab> tabs = SpotifyTabDiscovery.discover(container);
        assertEquals(4, tabs.size());
        assertEquals("home", tabs.get(0).id);
        assertEquals("create", tabs.get(3).id);
        assertFalse(tabs.get(3).opens);
    }

    @Test
    public void computesVirtualSlotCentersAndResolvesInnerChild() {
        float[] ltr0 = SpotifyFloatingBar.slotCenter(720, 92, 0, 4, false);
        float[] ltr3 = SpotifyFloatingBar.slotCenter(720, 92, 3, 4, false);
        assertEquals(90f, ltr0[0], 0.01f);
        assertEquals(46f, ltr0[1], 0.01f);
        assertEquals(630f, ltr3[0], 0.01f);

        float[] rtl0 = SpotifyFloatingBar.slotCenter(720, 92, 0, 4, true);
        assertEquals(630f, rtl0[0], 0.01f);

        android.widget.FrameLayout container = new android.widget.FrameLayout(context);
        container.layout(0, 0, 720, 92);
        View yg4 = new View(context);
        yg4.layout(0, 0, 720, 92);
        container.addView(yg4);
        assertEquals(yg4, SpotifyFloatingBar.resolveTouchTarget(container));

        assertEquals(4, SpotifyBarApp.spotifyTabs(null, false).size());
        assertEquals(5, SpotifyBarApp.spotifyTabs(null, true).size());
    }

    private void addTab(LinearLayout parent, int left, String label, boolean selected) {
        LinearLayout item = new LinearLayout(context);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setClickable(true);
        item.setSelected(selected);

        ImageView icon = new ImageView(context);
        icon.setImageDrawable(new ColorDrawable(0xFFFFFFFF));
        icon.layout(0, 0, 72, 72);
        item.addView(icon);

        TextView text = new TextView(context);
        text.setText(label);
        text.layout(0, 72, 270, 140);
        item.addView(text);

        item.layout(left, 0, left + 270, 180);
        parent.addView(item);
    }
}
