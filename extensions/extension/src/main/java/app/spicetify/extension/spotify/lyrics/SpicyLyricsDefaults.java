package app.spicetify.extension.spotify.lyrics;

import android.content.SharedPreferences;

/**
 * Default Spicy EX lyrics settings, overridden at patch time by Morphe Manager options.
 */
public final class SpicyLyricsDefaults {
    static final String SEEDED_KEY = "spicy_lyrics_defaults_seeded";

    private SpicyLyricsDefaults() {}

    public static boolean defaultAnimatedBackground() {
        return true;
    }

    public static boolean defaultShowFloatingPill() {
        return true;
    }

    public static boolean defaultEnableAmll() {
        return true;
    }

    public static boolean defaultEnableLrclib() {
        return true;
    }

    public static void seedIfNeeded(SharedPreferences prefs) {
        if (prefs == null || prefs.getBoolean(SEEDED_KEY, false)) return;
        prefs.edit()
                .putBoolean(SpicyLyricsConfig.KEY_ANIMATED_BG, defaultAnimatedBackground())
                .putBoolean(SpicyLyricsConfig.KEY_FLOATING_PILL, defaultShowFloatingPill())
                .putBoolean(SpicyLyricsConfig.KEY_ENABLE_AMLL, defaultEnableAmll())
                .putBoolean(SpicyLyricsConfig.KEY_ENABLE_LRCLIB, defaultEnableLrclib())
                .putBoolean(SEEDED_KEY, true)
                .apply();
    }
}
