package app.spicetify.extension.spotify.glass;

import android.content.SharedPreferences;
import app.southstar21.extension.shared.bar.BarMenu;
import app.southstar21.extension.shared.bar.BarSettings;

/**
 * Default Liquid Glass bar settings, optionally overridden at patch time by Morphe Manager options.
 * Seeded once into {@code southstar21_patches} preferences so user changes in the Garage persist.
 */
public final class SpotifyGlassDefaults {
    static final String SEEDED_KEY = "spicetify_glass_defaults_seeded";
    static final String SYNC_THEME_KEY = "spicetify_glass_sync_theme";

    private SpotifyGlassDefaults() {}

    // Replaced by LiquidGlassNavBarPatch when the user chooses patch options in Morphe Manager.
    public static int defaultStyle() {
        return BarMenu.GLASS;
    }

    public static int defaultBlurRadiusDp() {
        return 4;
    }

    public static int defaultRefractionPercent() {
        return 60;
    }

    public static boolean defaultSouthstar21Style() {
        return true;
    }

    public static boolean defaultSyncTheme() {
        return true;
    }

    public static boolean defaultGlassEverywhere() {
        return true;
    }

    /** Seeds Morphe Manager patch-option defaults on first launch without clobbering Garage edits. */
    public static void seedIfNeeded(SharedPreferences prefs) {
        if (prefs == null || prefs.getBoolean(SEEDED_KEY, false)) return;
        int style = defaultStyle();
        int blur = clamp(defaultBlurRadiusDp(), 0, 40);
        int refraction = clamp(defaultRefractionPercent(), 0, 100);
        prefs.edit()
                .putBoolean(BarSettings.SOLID.key, style != BarMenu.GLASS)
                .putBoolean(BarSettings.EXPRESSIVE.key, style == BarMenu.EXPRESSIVE)
                .putInt(BarSettings.BLUR_RADIUS.key, blur)
                .putInt(BarSettings.REFRACTION.key, refraction)
                .putBoolean(BarSettings.SOUTHSTAR21_STYLE.key, defaultSouthstar21Style())
                .putBoolean(SYNC_THEME_KEY, defaultSyncTheme())
                .putBoolean(SEEDED_KEY, true)
                .apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
