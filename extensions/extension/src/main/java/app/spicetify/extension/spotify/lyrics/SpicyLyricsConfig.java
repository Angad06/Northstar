package app.spicetify.extension.spotify.lyrics;

import android.content.Context;
import android.content.SharedPreferences;

/** Persistent settings for Spicy EX synced lyrics. */
public final class SpicyLyricsConfig {
    private static final String FILE = "spicy_ex_lyrics_prefs";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_ANIMATED_BG = "animated_bg";
    static final String KEY_FLOATING_PILL = "floating_pill";
    static final String KEY_ENABLE_AMLL = "enable_amll";
    static final String KEY_ENABLE_LRCLIB = "enable_lrclib";
    static final String KEY_ENABLE_SPICY_ORG = "enable_spicy_org";
    static final String KEY_SPICY_ORG_KEY = "spicy_org_key";

    private SpicyLyricsConfig() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean enabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply();
    }

    public static boolean animatedBackground(Context context) {
        return prefs(context).getBoolean(KEY_ANIMATED_BG, SpicyLyricsDefaults.defaultAnimatedBackground());
    }

    public static void setAnimatedBackground(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_ANIMATED_BG, value).apply();
    }

    public static boolean showFloatingPill(Context context) {
        return prefs(context).getBoolean(KEY_FLOATING_PILL, SpicyLyricsDefaults.defaultShowFloatingPill());
    }

    public static void setShowFloatingPill(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_FLOATING_PILL, value).apply();
    }

    public static boolean enableAmll(Context context) {
        return prefs(context).getBoolean(KEY_ENABLE_AMLL, SpicyLyricsDefaults.defaultEnableAmll());
    }

    public static void setEnableAmll(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_ENABLE_AMLL, value).apply();
    }

    public static boolean enableLrclib(Context context) {
        return prefs(context).getBoolean(KEY_ENABLE_LRCLIB, SpicyLyricsDefaults.defaultEnableLrclib());
    }

    public static void setEnableLrclib(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_ENABLE_LRCLIB, value).apply();
    }

    public static boolean enableSpicyOrg(Context context) {
        return prefs(context).getBoolean(KEY_ENABLE_SPICY_ORG, false);
    }

    public static void setEnableSpicyOrg(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_ENABLE_SPICY_ORG, value).apply();
    }

    public static String spicyOrgKey(Context context) {
        return prefs(context).getString(KEY_SPICY_ORG_KEY, "").trim();
    }

    public static void setSpicyOrgKey(Context context, String key) {
        prefs(context).edit().putString(KEY_SPICY_ORG_KEY, key == null ? "" : key.trim()).apply();
    }
}
