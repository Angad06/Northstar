package app.spicetify.extension.spotify.glass;

import android.content.Context;
import android.content.SharedPreferences;
import app.southstar21.extension.shared.bar.BarSettings;

/**
 * Unified Liquid Glass material configuration mirroring {@code lullakhau/HexaGun}'s
 * {@code GlassEffectConfig} (see {@code docs/screenshots/glass-3.png}):
 * quality presets ({@code Fastest}, {@code Balanced}, {@code Quality}), iOS 27 face-model toggle,
 * frost cloud toggle, colour/vibrancy, frost radius (dp), film opacity (%), chromatic dispersion,
 * and mini-player corner radius. Every glass surface in Northstar reads from this single recipe.
 */
public final class HexaGunGlassConfig {
    static final String PREFS_NAME = "southstar21_patches";
    static final String KEY_SEEDED = "hexagun_glass_seeded";
    static final String KEY_EVERYWHERE = "spicetify_glass_everywhere";
    static final String KEY_MINI_PLAYER = "spicetify_glass_mini_player";
    static final String KEY_BUTTONS = "spicetify_glass_buttons";
    static final String KEY_CONTROLS = "spicetify_glass_controls";

    static final String KEY_QUALITY = "hexagun_quality"; // 0=Fastest, 1=Balanced, 2=Quality
    static final String KEY_IOS27 = "hexagun_ios27";
    static final String KEY_FROST = "hexagun_frost";
    static final String KEY_COLOUR_PCT = "hexagun_colour_pct"; // 0..100 (default 70%)
    static final String KEY_FROST_DP = "hexagun_frost_dp"; // 0..24 (default 4dp)
    static final String KEY_FILM_PCT = "hexagun_film_pct"; // 0..80 (default 29%)
    static final String KEY_DISPERSION = "hexagun_dispersion";
    static final String KEY_MINI_RADIUS_DP = "hexagun_mini_radius_dp"; // 14..32 (default 24dp)

    public static final int QUALITY_FASTEST = 0;
    public static final int QUALITY_BALANCED = 1;
    public static final int QUALITY_QUALITY = 2;

    private static volatile Context appContext;
    private static volatile Boolean defaultEverywhereOverride;

    private HexaGunGlassConfig() {}

    public static void init(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        seedIfNeeded(appContext);
    }

    public static void seedIfNeeded(Context context) {
        SharedPreferences p = prefs(context);
        if (p == null || p.getBoolean(KEY_SEEDED, false)) return;
        boolean everywhere = defaultEverywhereOverride != null
                ? defaultEverywhereOverride
                : SpotifyGlassDefaults.defaultGlassEverywhere();
        p.edit()
                .putBoolean(KEY_EVERYWHERE, everywhere)
                .putBoolean(KEY_MINI_PLAYER, true)
                .putBoolean(KEY_BUTTONS, true)
                .putBoolean(KEY_CONTROLS, true)
                .putInt(KEY_QUALITY, QUALITY_QUALITY)
                .putBoolean(KEY_IOS27, true)
                .putBoolean(KEY_FROST, true)
                .putInt(KEY_COLOUR_PCT, 70)
                .putInt(KEY_FROST_DP, 4)
                .putInt(KEY_FILM_PCT, 29)
                .putBoolean(KEY_DISPERSION, false)
                .putInt(KEY_MINI_RADIUS_DP, 24)
                .putBoolean(KEY_SEEDED, true)
                .apply();
    }

    static void resetForTest(Boolean defaultOverride) {
        defaultEverywhereOverride = defaultOverride;
    }

    private static SharedPreferences prefs(Context context) {
        Context target = context != null ? context.getApplicationContext() : appContext;
        return target == null ? null : target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean everywhere(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_EVERYWHERE, true);
    }

    public static void setEverywhere(Context context, boolean value) {
        putBoolean(context, KEY_EVERYWHERE, value);
    }

    public static boolean miniPlayer(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_MINI_PLAYER, true);
    }

    public static void setMiniPlayer(Context context, boolean value) {
        putBoolean(context, KEY_MINI_PLAYER, value);
    }

    public static boolean buttons(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_BUTTONS, true);
    }

    public static void setButtons(Context context, boolean value) {
        putBoolean(context, KEY_BUTTONS, value);
    }

    public static boolean controls(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_CONTROLS, true);
    }

    public static void setControls(Context context, boolean value) {
        putBoolean(context, KEY_CONTROLS, value);
    }

    public static int quality(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? QUALITY_QUALITY : clamp(p.getInt(KEY_QUALITY, QUALITY_QUALITY), 0, 2);
    }

    public static void setQuality(Context context, int quality) {
        SharedPreferences p = prefs(context);
        if (p != null) {
            int q = clamp(quality, 0, 2);
            p.edit()
                    .putInt(KEY_QUALITY, q)
                    .putBoolean(KEY_FROST, q != QUALITY_FASTEST)
                    .putBoolean(KEY_DISPERSION, q == QUALITY_QUALITY && p.getBoolean(KEY_DISPERSION, false))
                    .apply();
        }
        SpotifyGlassChrome.refreshAll();
    }

    public static String qualityLabel(int quality) {
        if (quality == QUALITY_FASTEST) return "Fastest";
        if (quality == QUALITY_BALANCED) return "Balanced";
        return "Quality";
    }

    public static boolean ios27(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_IOS27, true);
    }

    public static void setIos27(Context context, boolean value) {
        putBoolean(context, KEY_IOS27, value);
    }

    public static boolean frost(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_FROST, true);
    }

    public static void setFrost(Context context, boolean value) {
        putBoolean(context, KEY_FROST, value);
    }

    public static int colourPct(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 70 : clamp(p.getInt(KEY_COLOUR_PCT, 70), 0, 100);
    }

    public static void setColourPct(Context context, int value) {
        putInt(context, KEY_COLOUR_PCT, clamp(value, 0, 100));
    }

    public static int frostDp(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 4 : clamp(p.getInt(KEY_FROST_DP, 4), 0, 24);
    }

    public static void setFrostDp(Context context, int value) {
        int clamped = clamp(value, 0, 24);
        SharedPreferences p = prefs(context);
        if (p != null) {
            p.edit()
                    .putInt(KEY_FROST_DP, clamped)
                    .putInt(BarSettings.BLUR_RADIUS.key, clamped)
                    .apply();
        }
        SpotifyGlassChrome.refreshAll();
    }

    public static int filmPct(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 29 : clamp(p.getInt(KEY_FILM_PCT, 29), 0, 80);
    }

    public static void setFilmPct(Context context, int value) {
        putInt(context, KEY_FILM_PCT, clamp(value, 0, 80));
    }

    public static boolean dispersion(Context context) {
        SharedPreferences p = prefs(context);
        return p != null && p.getBoolean(KEY_DISPERSION, false);
    }

    public static void setDispersion(Context context, boolean value) {
        putBoolean(context, KEY_DISPERSION, value);
    }

    public static int miniRadiusDp(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 24 : clamp(p.getInt(KEY_MINI_RADIUS_DP, 24), 14, 32);
    }

    public static void setMiniRadiusDp(Context context, int value) {
        putInt(context, KEY_MINI_RADIUS_DP, clamp(value, 14, 32));
    }

    /** Vibrancy factor (1.0..1.6) derived from HexaGun's Colour slider (default 70% -> 1.21). */
    public static float vibrancy(Context context) {
        return 0.90f + (colourPct(context) / 100f) * 0.60f;
    }

    /** Film opacity (0..0.80) matching HexaGun's Film slider (default 29%). */
    public static float filmOpacity(Context context) {
        return filmPct(context) / 100f;
    }

    private static void putBoolean(Context context, String key, boolean value) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(key, value).putBoolean(KEY_SEEDED, true).apply();
        SpotifyGlassChrome.refreshAll();
    }

    private static void putInt(Context context, String key, int value) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(key, value).putBoolean(KEY_SEEDED, true).apply();
        SpotifyGlassChrome.refreshAll();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
