package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.view.View;
import app.southstar21.extension.shared.bar.BarApp;
import app.southstar21.extension.shared.bar.BarIcon;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarTab;
import app.southstar21.extension.shared.bar.BooleanSetting;
import app.southstar21.extension.shared.bar.Setting;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Connects southstar21's Liquid Glass / Material 3 Expressive navigation bar kit to Spotify and
 * synchronizes its surface, ink, page fade, and badge colors with Spicetify's active theme.
 */
public final class SpotifyBarApp extends BarApp {
    public static final SpotifyBarApp INSTANCE = new SpotifyBarApp();

    /** When enabled, the floating bar reads its colors from Spicetify's active theme. */
    public static final BooleanSetting SYNC_THEME = new BooleanSetting(
            SpotifyGlassDefaults.SYNC_THEME_KEY,
            "Match Spicetify theme",
            "Tint the navigation bar using your active Spicetify theme colors.",
            false,
            true);

    private static final int STOCK_PAGE_DARK = 0xFF121212;
    private static final int STOCK_SURFACE_DARK = 0xFF212121;
    private static final int STOCK_INK_SELECTED_DARK = 0xFFFFFFFF;
    private static final int STOCK_INK_UNSELECTED_DARK = 0xFFB3B3B3;
    private static final int STOCK_ACCENT = 0xFF1DB954;

    private SpotifyBarApp() {}

    @Override
    public String name() {
        return "Spotify";
    }

    @Override
    public char codeLetter() {
        return 'S';
    }

    @Override
    public SharedPreferences settings(Context application) {
        return application.getSharedPreferences("southstar21_patches", Context.MODE_PRIVATE);
    }

    @Override
    public SharedPreferences state(Context application) {
        return application.getSharedPreferences("southstar21_patches_state", Context.MODE_PRIVATE);
    }

    @Override
    public boolean dark(Context context) {
        if (!syncThemeEnabled()) return true;
        int main = ThemeRuntime.color("main", STOCK_PAGE_DARK);
        return luminance(main) < 0.5;
    }

    @Override
    public List<BarTab> previewTabs(Activity activity) {
        return spotifyTabs(activity, false);
    }

    /**
     * Builds Spotify's bottom navigation tabs using Encore drawables (with vector fallbacks),
     * matching the 4-tab layout when Premium is hidden or 5-tab layout when Premium is shown.
     */
    public static List<BarTab> spotifyTabs(Activity activity, boolean includePremium) {
        List<BarTab> tabs = new java.util.ArrayList<>(includePremium ? 5 : 4);
        tabs.add(new BarTab("home", "Home",
                encoreOrFallback(activity, "encore_icon_home_active_24", "encore_icon_home_24", 0)));
        tabs.add(new BarTab("search", "Search",
                encoreOrFallback(activity, "encore_icon_search_active_24", "encore_icon_search_24", 1)));
        tabs.add(new BarTab("library", "Your Library",
                encoreOrFallback(activity, "encore_icon_collection_active_24", "encore_icon_collection_24", 2)));
        tabs.add(new BarTab("create", "Create",
                encoreOrFallback(activity, "encore_icon_plus_alt_24", "encore_icon_plus_alt_24", 3)).button());
        if (includePremium) {
            tabs.add(new BarTab("premium", "Premium",
                    encoreOrFallback(activity, "encore_icon_spotify_logo_24", "encore_icon_spotify_logo_24", 4)));
        }
        return tabs;
    }

    @Override
    public List<Setting> ownBehavior() {
        return Collections.singletonList(SYNC_THEME);
    }

    @Override
    public int badgeColor(boolean dark) {
        if (!syncThemeEnabled()) return STOCK_ACCENT;
        return opaque(ThemeRuntime.color("button", STOCK_ACCENT));
    }

    @Override
    public int surface(boolean dark) {
        if (!syncThemeEnabled()) return 0;
        int fallback = dark ? STOCK_SURFACE_DARK : 0xFFF4F4F4;
        return opaque(ThemeRuntime.color("card", ThemeRuntime.color("main-elevated", fallback)));
    }

    @Override
    public int page(boolean dark) {
        if (!syncThemeEnabled()) return 0;
        int fallback = dark ? STOCK_PAGE_DARK : 0xFFFFFFFF;
        return opaque(ThemeRuntime.color("main", fallback));
    }

    @Override
    public int ink(boolean dark, boolean selected) {
        if (!syncThemeEnabled()) return 0;
        int fallback = dark
                ? (selected ? STOCK_INK_SELECTED_DARK : STOCK_INK_UNSELECTED_DARK)
                : (selected ? 0xFF121212 : 0xFF5E5E5E);
        return opaque(ThemeRuntime.color(selected ? "text" : "subtext", fallback));
    }

    @Override
    public boolean isSheet(View view) {
        String name = view.getClass().getName();
        return name.contains("BottomSheet") || name.contains("Modal");
    }

    @Override
    public void report(String part, Throwable error) {
        SpotifyGlassDiagnostics.recordError(part, error);
        super.report(part, error);
    }

    public static boolean syncThemeEnabled() {
        return SYNC_THEME.get();
    }

    public static void setSyncThemeEnabled(boolean enabled) {
        SYNC_THEME.set(enabled);
        BarKit.refresh();
        SpotifyGlassChrome.onThemeOrSettingChanged();
    }

    /** Called by ThemeRuntime / ThemeSettings when the user picks a new Spicetify theme. */
    public static void onThemeChanged() {
        try {
            if (BarKit.application() != null) BarKit.refresh();
            SpotifyGlassChrome.onThemeOrSettingChanged();
        } catch (Throwable ignored) {
            // Bar kit not initialized yet.
        }
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }

    private static double luminance(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
    }

    private static BarIcon encoreOrFallback(Activity activity, String selectedName, String iconName, int kind) {
        if (activity != null) {
            int iconId = activity.getResources().getIdentifier(iconName, "drawable", activity.getPackageName());
            int selectedId = activity.getResources().getIdentifier(selectedName, "drawable", activity.getPackageName());
            if (iconId != 0) {
                Drawable normal = activity.getDrawable(iconId);
                Drawable selected = selectedId != 0 ? activity.getDrawable(selectedId) : null;
                if (normal != null) return BarIcon.of(normal, selected);
            }
        }
        return new FallbackIcon(kind);
    }

    /** Minimal vector-like canvas fallback for previews when Spotify drawables aren't present. */
    private static final class FallbackIcon extends BarIcon {
        private final int kind;

        FallbackIcon(int kind) {
            this.kind = kind;
        }

        @Override
        public void draw(Canvas canvas, int size, int ink, boolean selected) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(ink);
            paint.setStyle(selected && kind == 0 ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, size * 0.09f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            float p = size * 0.14f;
            float s = size - p * 2f;
            switch (kind) {
                case 0: { // Home
                    Path path = new Path();
                    path.moveTo(size * 0.5f, p);
                    path.lineTo(size - p, size * 0.48f);
                    path.lineTo(size * 0.80f, size * 0.48f);
                    path.lineTo(size * 0.80f, size - p);
                    path.lineTo(size * 0.20f, size - p);
                    path.lineTo(size * 0.20f, size * 0.48f);
                    path.lineTo(p, size * 0.48f);
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                }
                case 1: { // Search
                    float r = s * 0.34f;
                    float cx = p + r;
                    float cy = p + r;
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawCircle(cx, cy, r, paint);
                    canvas.drawLine(cx + r * 0.72f, cy + r * 0.72f, size - p, size - p, paint);
                    break;
                }
                case 2: { // Library
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawLine(p + s * 0.1f, p, p + s * 0.1f, size - p, paint);
                    canvas.drawLine(size * 0.44f, p, size * 0.44f, size - p, paint);
                    canvas.drawLine(size * 0.68f, p + s * 0.08f, size - p, size - p, paint);
                    break;
                }
                case 3: { // Create (+)
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawLine(size * 0.5f, p, size * 0.5f, size - p, paint);
                    canvas.drawLine(p, size * 0.5f, size - p, size * 0.5f, paint);
                    break;
                }
                default: { // Premium (badge circle)
                    paint.setStyle(selected ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
                    float r = s * 0.42f;
                    canvas.drawCircle(size * 0.5f, size * 0.5f, r, paint);
                    break;
                }
            }
        }
    }
}
