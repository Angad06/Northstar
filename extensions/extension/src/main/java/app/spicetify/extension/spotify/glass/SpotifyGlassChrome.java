package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Applies southstar21-powered Liquid Glass chrome across Spotify's entire Android View tree:
 * <ul>
 *   <li><b>Mini-player / Now Playing bar</b>: floating rounded card with live backdrop blur,
 *       Android 13+ AGSL edge refraction, frosted theme tint, and southstar21 {@code GlassyCapsule}
 *       sheen/rim. Clears opaque album-colored gradient wrappers so glass shines cleanly behind
 *       text and icons, and rounds inner album art cleanly without slicing corners.</li>
 *   <li><b>Circular header & icon buttons</b> (Back, overflow menu, download, share, etc.):
 *       frosted Liquid Glass circles with crisp specular rims.</li>
 *   <li><b>Action pills & filter chips</b> ({@code + Add}, {@code Video}, {@code Edit},
 *       {@code All}, {@code Music}, {@code Podcasts}, {@code Audiobooks}): translucent Liquid Glass
 *       capsules (accent gloss overlay on selected/colored pills).</li>
 *   <li><b>Sliders & SeekBars</b> (including Now Playing playback scrubber): southstar21
 *       {@code GlassKnob}-style white-to-glass lens thumb and frosted track.</li>
 *   <li><b>Toggles & Switches</b>: southstar21 iOS 26 glass pill track and lens thumb.</li>
 *   <li><b>Saturated accent Play/Pause buttons</b>: keeps your active theme color while adding a
 *       glossy glass highlight rim overlay.</li>
 * </ul>
 * Original drawables, outlines, clipping, and elevation are saved in a {@link WeakHashMap} and
 * restored immediately when turned off. Zero ABI pins and zero manifest changes.
 */
public final class SpotifyGlassChrome {
    private static final String TAG = "SpicetifyGlassChrome";
    static final String PREFS_NAME = "southstar21_patches";
    static final String KEY_EVERYWHERE = "spicetify_glass_everywhere";
    static final String KEY_MINI_PLAYER = "spicetify_glass_mini_player";
    static final String KEY_BUTTONS = "spicetify_glass_buttons";
    static final String KEY_CONTROLS = "spicetify_glass_controls";
    static final String KEY_INTENSITY_PCT = "spicetify_glass_intensity_pct";
    static final String KEY_MINI_BLUR_DP = "spicetify_glass_mini_blur_dp";
    static final String KEY_MINI_RADIUS_DP = "spicetify_glass_mini_radius_dp";
    static final String KEY_SEEDED = "spicetify_glass_everywhere_seeded";

    private static final String[] MINI_PLAYER_IDS = {
            "now_playing_view_container",
            "now_playing_bar",
            "now_playing_mini_player",
            "mini_player",
            "miniplayer",
            "persistent_player",
            "player_mini"
    };
    private static final long THROTTLE_MS = 100L;
    private static final int MAX_VISITED_VIEWS = 1800;
    private static final int MAX_DEPTH = 28;

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static final Map<Activity, Watcher> WATCHERS = new WeakHashMap<>();
    private static final Map<View, SavedStyle> SAVED = new WeakHashMap<>();
    private static volatile Context appContext;
    private static volatile Boolean defaultEverywhereOverride;

    enum Kind {
        NONE,
        MINI_PLAYER,
        MINI_WRAPPER,
        MINI_ART,
        GLASS_CIRCLE,
        GLASS_PILL,
        ACCENT_CIRCLE,
        ACCENT_PILL,
        GLASS_SLIDER,
        GLASS_SWITCH,
        GLASS_CARD
    }

    private static final class SavedStyle {
        final Kind kind;
        final Drawable background;
        final Drawable foreground;
        final Drawable thumb;
        final Drawable progress;
        final Drawable track;
        final ViewOutlineProvider outlineProvider;
        final boolean clipToOutline;
        final float elevation;
        final SpotifyGlassSurfaceDrawable glassBg;
        final SpotifyGlassSurfaceDrawable glassFg;

        SavedStyle(Kind kind, View view, SpotifyGlassSurfaceDrawable glassBg, SpotifyGlassSurfaceDrawable glassFg) {
            this.kind = kind;
            this.background = view.getBackground();
            this.foreground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? view.getForeground() : null;
            this.thumb = view instanceof SeekBar ? ((SeekBar) view).getThumb()
                    : view instanceof Switch ? ((Switch) view).getThumbDrawable() : null;
            this.progress = view instanceof SeekBar ? ((SeekBar) view).getProgressDrawable() : null;
            this.track = view instanceof Switch ? ((Switch) view).getTrackDrawable() : null;
            this.outlineProvider = view.getOutlineProvider();
            this.clipToOutline = view.getClipToOutline();
            this.elevation = view.getElevation();
            this.glassBg = glassBg;
            this.glassFg = glassFg;
        }
    }

    static final class ScanStats {
        int miniPlayers;
        int circles;
        int pills;
        int accentButtons;
        int sliders;
        int switches;
        int composeViews;
        String miniInfo = "none";
        String miniTree = "";

        String summary() {
            return "mini=" + miniPlayers + " circles=" + circles + " pills=" + pills
                    + " accent=" + accentButtons + " sliders=" + sliders
                    + " switches=" + switches + " compose=" + composeViews
                    + " miniView=" + miniInfo;
        }
    }

    private SpotifyGlassChrome() {}

    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        appContext = app;
        SpotifyGlassWidgets.wireFluidControls();
        seedIfNeeded(app);
        if (!installed.compareAndSet(false, true)) return;
        if (app instanceof Application) {
            ((Application) app).registerActivityLifecycleCallbacks(new Lifecycle());
        }
    }

    public static void seedIfNeeded(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs == null || prefs.getBoolean(KEY_SEEDED, false)) return;
        boolean enabled = defaultEverywhereOverride != null
                ? defaultEverywhereOverride
                : SpotifyGlassDefaults.defaultGlassEverywhere();
        prefs.edit()
                .putBoolean(KEY_EVERYWHERE, enabled)
                .putBoolean(KEY_MINI_PLAYER, true)
                .putBoolean(KEY_BUTTONS, true)
                .putBoolean(KEY_CONTROLS, true)
                .putInt(KEY_INTENSITY_PCT, 72)
                .putInt(KEY_MINI_BLUR_DP, 16)
                .putInt(KEY_MINI_RADIUS_DP, 18)
                .putBoolean(KEY_SEEDED, true)
                .apply();
    }

    public static boolean everywhereEnabled(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_EVERYWHERE, true);
    }

    public static void setEverywhereEnabled(Context context, boolean enabled) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(KEY_EVERYWHERE, enabled).putBoolean(KEY_SEEDED, true).apply();
        refreshAll();
    }

    public static boolean miniPlayerEnabled(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_MINI_PLAYER, true);
    }

    public static void setMiniPlayerEnabled(Context context, boolean enabled) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(KEY_MINI_PLAYER, enabled).apply();
        refreshAll();
    }

    public static boolean buttonsEnabled(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_BUTTONS, true);
    }

    public static void setButtonsEnabled(Context context, boolean enabled) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(KEY_BUTTONS, enabled).apply();
        refreshAll();
    }

    public static boolean controlsEnabled(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(KEY_CONTROLS, true);
    }

    public static void setControlsEnabled(Context context, boolean enabled) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(KEY_CONTROLS, enabled).apply();
        refreshAll();
    }

    public static int intensityPercent(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 72 : clamp(p.getInt(KEY_INTENSITY_PCT, 72), 0, 100);
    }

    public static void setIntensityPercent(Context context, int value) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(KEY_INTENSITY_PCT, clamp(value, 0, 100)).apply();
        refreshAll();
    }

    public static int miniBlurDp(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 16 : clamp(p.getInt(KEY_MINI_BLUR_DP, 16), 0, 32);
    }

    public static void setMiniBlurDp(Context context, int value) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(KEY_MINI_BLUR_DP, clamp(value, 0, 32)).apply();
        refreshAll();
    }

    public static int miniRadiusDp(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 18 : clamp(p.getInt(KEY_MINI_RADIUS_DP, 18), 10, 28);
    }

    public static void setMiniRadiusDp(Context context, int value) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(KEY_MINI_RADIUS_DP, clamp(value, 10, 28)).apply();
        refreshAll();
    }

    public static void onThemeOrSettingChanged() {
        refreshAll();
    }

    public static void refreshAll() {
        for (Watcher watcher : new ArrayList<>(WATCHERS.values())) {
            watcher.applyNow();
        }
    }

    public static void rescan(Activity activity) {
        if (activity == null) return;
        Watcher watcher = WATCHERS.get(activity);
        if (watcher != null) {
            watcher.applyNow();
        } else {
            attach(activity);
        }
    }

    /** Test hook: resets singleton state between unit tests. */
    static void resetForTest(Boolean defaultOverride) {
        restoreAll();
        WATCHERS.clear();
        installed.set(false);
        defaultEverywhereOverride = defaultOverride;
    }

    private static SharedPreferences prefs(Context context) {
        Context target = context != null ? context.getApplicationContext() : appContext;
        return target == null ? null : target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        String name = activity.getClass().getName();
        if (name.contains("southstar21") || name.contains("SpicetifySettings")) return;
        if (WATCHERS.containsKey(activity)) {
            WATCHERS.get(activity).schedule();
            return;
        }
        Watcher watcher = new Watcher(activity);
        WATCHERS.put(activity, watcher);
        watcher.start();
    }

    private static void detach(Activity activity) {
        Watcher watcher = WATCHERS.remove(activity);
        if (watcher != null) watcher.stop();
    }

    static void restoreAll() {
        for (Map.Entry<View, SavedStyle> entry : new ArrayList<>(SAVED.entrySet())) {
            restore(entry.getKey(), entry.getValue());
        }
        SAVED.clear();
    }

    private static void restore(View view, SavedStyle saved) {
        if (view == null || saved == null) return;
        try {
            if (saved.kind == Kind.GLASS_SLIDER && view instanceof SeekBar) {
                SeekBar sb = (SeekBar) view;
                if (saved.thumb != null) sb.setThumb(saved.thumb);
                if (saved.progress != null) sb.setProgressDrawable(saved.progress);
                return;
            }
            if (saved.kind == Kind.GLASS_SWITCH && view instanceof Switch) {
                Switch sw = (Switch) view;
                if (saved.thumb != null) sw.setThumbDrawable(saved.thumb);
                if (saved.track != null) sw.setTrackDrawable(saved.track);
                return;
            }
            view.setBackground(saved.background);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setForeground(saved.foreground);
            }
            view.setOutlineProvider(saved.outlineProvider);
            view.setClipToOutline(saved.clipToOutline);
            view.setElevation(saved.elevation);
        } catch (Throwable ignored) {}
    }

    private static void restoreKinds(Kind... kinds) {
        for (Map.Entry<View, SavedStyle> entry : new ArrayList<>(SAVED.entrySet())) {
            Kind k = entry.getValue().kind;
            for (Kind target : kinds) {
                if (k == target) {
                    restore(entry.getKey(), entry.getValue());
                    SAVED.remove(entry.getKey());
                    break;
                }
            }
        }
    }

    /** Applies Liquid Glass chrome to a single Activity window and returns scan statistics. */
    static ScanStats styleActivity(Activity activity) {
        ScanStats stats = new ScanStats();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return stats;
        View root = activity.findViewById(android.R.id.content);
        if (root == null) root = activity.getWindow().getDecorView();
        if (root == null) return stats;

        boolean masterOn = everywhereEnabled(activity);
        boolean miniOn = masterOn && miniPlayerEnabled(activity);
        boolean buttonsOn = masterOn && buttonsEnabled(activity);
        boolean controlsOn = masterOn && controlsEnabled(activity);

        if (!masterOn || (!miniOn && !buttonsOn && !controlsOn)) {
            restoreAll();
            SpotifyGlassDiagnostics.setChromeInfo("Disabled");
            SpotifyGlassDiagnostics.setMiniTree("");
            return stats;
        }

        boolean dark = SpotifyBarApp.INSTANCE.dark(activity);
        int surfaceTint = resolveSurfaceTint(dark);
        int accent = SpotifyGlassWidgets.resolveAccent();
        int pct = intensityPercent(activity);
        int blurDp = miniBlurDp(activity);
        int radiusDp = miniRadiusDp(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        int screenWidth = root.getWidth() > 0 ? root.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = root.getHeight() > 0 ? root.getHeight()
                : activity.getResources().getDisplayMetrics().heightPixels;

        if (!miniOn) {
            restoreKinds(Kind.MINI_PLAYER, Kind.MINI_WRAPPER, Kind.MINI_ART);
        }
        if (!buttonsOn) {
            restoreKinds(Kind.GLASS_CIRCLE, Kind.GLASS_PILL, Kind.ACCENT_CIRCLE, Kind.ACCENT_PILL, Kind.GLASS_CARD);
        }
        if (!controlsOn) {
            restoreKinds(Kind.GLASS_SLIDER, Kind.GLASS_SWITCH);
        }

        if (miniOn) {
            View mini = findMiniPlayer(activity, root, density, screenWidth, screenHeight);
            if (mini != null) {
                applyMiniPlayer(mini, density, dark, surfaceTint, pct, blurDp, radiusDp);
                stats.miniPlayers++;
                stats.miniInfo = describeView(mini);
                stats.miniTree = dumpMiniTree(mini, 0);
            }
        }

        int[] visited = new int[]{0};
        walk(root, 0, density, screenWidth, screenHeight, dark, surfaceTint, accent, pct,
                buttonsOn, controlsOn, visited, stats);

        SpotifyGlassDiagnostics.setChromeInfo(stats.summary());
        SpotifyGlassDiagnostics.setMiniTree(stats.miniTree);
        return stats;
    }

    static int resolveSurfaceTint(boolean dark) {
        int fallback = dark ? 0xFF1D1D20 : 0xFFF2F2F7;
        try {
            if (SpotifyBarApp.syncThemeEnabled()) {
                return ThemeRuntime.color("card", ThemeRuntime.color("main-elevated", fallback));
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static View findMiniPlayer(Activity activity, View root, float density, int screenW, int screenH) {
        for (String name : MINI_PLAYER_IDS) {
            int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
            if (id == 0) continue;
            View v = activity.findViewById(id);
            if (v != null && v.getVisibility() == View.VISIBLE && v.getWidth() >= screenW * 0.65f
                    && v.getHeight() >= dp(density, 44) && v.getHeight() <= dp(density, 104)) {
                return v;
            }
        }
        return findMiniPlayerHeuristic(root, 0, density, screenW, screenH);
    }

    private static View findMiniPlayerHeuristic(View view, int depth, float density, int screenW, int screenH) {
        if (view == null || depth > 12 || view.getVisibility() != View.VISIBLE || shouldSkipTree(view)) return null;
        int w = view.getWidth();
        int h = view.getHeight();
        if (view instanceof ViewGroup && w >= screenW * 0.72f && h >= dp(density, 48) && h <= dp(density, 96)) {
            int[] loc = new int[2];
            view.getLocationInWindow(loc);
            int bottom = loc[1] + h;
            if (bottom >= screenH * 0.70f && bottom <= screenH - dp(density, 36)) {
                String cls = view.getClass().getSimpleName().toLowerCase();
                if (cls.contains("nowplaying") || cls.contains("mini") || cls.contains("playerbar")) {
                    return view;
                }
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findMiniPlayerHeuristic(group.getChildAt(i), depth + 1, density, screenW, screenH);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Styles the collapsed mini-player cleanly:
     * <ul>
     *   <li>No unpadded horizontal Outline clip (fixes sliced album art & progress bar!).</li>
     *   <li>Clears opaque flat AND saturated gradient album-colored wrapper backgrounds so live
     *       blurred Liquid Glass shines behind the title, artist, and controls.</li>
     *   <li>Rounds inner square album art {@code ImageView} cleanly to 10dp.</li>
     * </ul>
     */
    static void applyMiniPlayer(
            View mini, float density, boolean dark, int tint, int intensityPct, int blurDp, int radiusDp
    ) {
        SavedStyle existing = SAVED.get(mini);
        if (existing != null && existing.kind == Kind.MINI_PLAYER) {
            if (existing.glassBg != null) {
                existing.glassBg.updateAppearance(dark, tint, intensityPct, radiusDp, blurDp);
            }
            if (existing.glassFg != null) {
                existing.glassFg.updateAppearance(dark, tint, intensityPct, radiusDp, blurDp);
            }
            mini.setOutlineProvider(roundedOutline(radiusDp * density));
            clearMiniPlayerCardBackgrounds(mini, mini.getWidth(), mini.getHeight(), 0);
            roundMiniPlayerArtwork(mini, density, 0);
            return;
        }
        if (existing != null) {
            restore(mini, existing);
            SAVED.remove(mini);
        }

        SpotifyGlassSurfaceDrawable glassBg = new SpotifyGlassSurfaceDrawable(
                SpotifyGlassSurfaceDrawable.Mode.SURFACE, mini, density, radiusDp, dark, tint, intensityPct, blurDp);
        SpotifyGlassSurfaceDrawable glassFg = new SpotifyGlassSurfaceDrawable(
                SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY, mini, density, radiusDp, dark, tint, intensityPct, blurDp);

        SAVED.put(mini, new SavedStyle(Kind.MINI_PLAYER, mini, glassBg, glassFg));

        // Clear any opaque flat OR saturated gradient background inside the mini-player shell.
        clearMiniPlayerCardBackgrounds(mini, mini.getWidth(), mini.getHeight(), 0);
        mini.setBackground(glassBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            mini.setForeground(glassFg);
        }
        mini.setOutlineProvider(roundedOutline(radiusDp * density));
        mini.setClipToOutline(true);
        mini.setElevation(Math.max(mini.getElevation(), 10f * density));

        roundMiniPlayerArtwork(mini, density, 0);
    }

    /** Clears opaque card backgrounds (including album-matched green/purple gradients!) on wrappers. */
    private static void clearMiniPlayerCardBackgrounds(View root, int miniW, int miniH, int depth) {
        if (!(root instanceof ViewGroup) || depth > 4) return;
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child instanceof ImageView || child instanceof TextView
                    || child instanceof SeekBar) {
                continue;
            }
            boolean isFullCardWrapper = miniW <= 0 || miniH <= 0
                    || (child.getWidth() >= miniW * 0.78f && child.getHeight() >= miniH * 0.65f);
            if (isFullCardWrapper && isOpaqueCardBackground(child.getBackground())) {
                if (!SAVED.containsKey(child)) {
                    SAVED.put(child, new SavedStyle(Kind.MINI_WRAPPER, child, null, null));
                }
                child.setBackground(null);
            }
            if (isFullCardWrapper) {
                clearMiniPlayerCardBackgrounds(child, miniW, miniH, depth + 1);
            }
        }
    }

    /** Rounds square album art inside the mini-player cleanly so it never looks chopped by the card radius. */
    private static void roundMiniPlayerArtwork(View root, float density, int depth) {
        if (root == null || depth > 5) return;
        if (root instanceof ImageView) {
            int w = root.getWidth();
            int h = root.getHeight();
            float aspect = h > 0 ? (float) w / h : 0f;
            if (w >= dp(density, 32) && w <= dp(density, 68) && aspect >= 0.85f && aspect <= 1.18f) {
                if (!SAVED.containsKey(root)) {
                    SAVED.put(root, new SavedStyle(Kind.MINI_ART, root, null, null));
                    root.setOutlineProvider(roundedOutline(10f * density));
                    root.setClipToOutline(true);
                }
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                roundMiniPlayerArtwork(g.getChildAt(i), density, depth + 1);
            }
        }
    }

    private static ViewOutlineProvider roundedOutline(float radiusPx) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w <= 0 || h <= 0) return;
                float r = Math.min(radiusPx, Math.min(w, h) * 0.5f);
                outline.setRoundRect(0, 0, w, h, r);
            }
        };
    }

    private static void walk(
            View view,
            int depth,
            float density,
            int screenW,
            int screenH,
            boolean dark,
            int tint,
            int accent,
            int intensityPct,
            boolean buttonsOn,
            boolean controlsOn,
            int[] visited,
            ScanStats stats
    ) {
        if (view == null || depth > MAX_DEPTH || visited[0] >= MAX_VISITED_VIEWS) return;
        if (view.getVisibility() != View.VISIBLE || shouldSkipTree(view)) return;
        visited[0]++;

        String className = view.getClass().getName();
        if (className.contains("AndroidComposeView")) {
            stats.composeViews++;
        }

        SavedStyle saved = SAVED.get(view);
        if (saved != null && saved.kind == Kind.MINI_PLAYER) {
            return; // Mini-player internals already handled cleanly.
        }

        if (controlsOn) {
            if (view instanceof SeekBar) {
                applySlider((SeekBar) view, dark, accent);
                stats.sliders++;
                return;
            }
            if (view instanceof Switch) {
                applySwitch((Switch) view, dark, accent);
                stats.switches++;
                return;
            }
        }

        if (buttonsOn) {
            Kind kind = classifyControl(view, density, screenW, screenH);
            if (kind != Kind.NONE) {
                applyControl(view, kind, density, dark, tint, intensityPct);
                if (kind == Kind.GLASS_CIRCLE) stats.circles++;
                else if (kind == Kind.GLASS_PILL) stats.pills++;
                else if (kind == Kind.ACCENT_CIRCLE || kind == Kind.ACCENT_PILL) stats.accentButtons++;
                return;
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = group.getChildCount();
            for (int i = 0; i < count && visited[0] < MAX_VISITED_VIEWS; i++) {
                walk(group.getChildAt(i), depth + 1, density, screenW, screenH, dark, tint, accent,
                        intensityPct, buttonsOn, controlsOn, visited, stats);
            }
        }
    }

    static Kind classifyControl(View view, float density, int screenW, int screenH) {
        if (view instanceof EditText || view instanceof SurfaceView || view instanceof TextureView
                || view instanceof WebView || view instanceof CheckBox || view instanceof RadioButton
                || view instanceof SeekBar) {
            return Kind.NONE;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || h > dp(density, 78) || w > screenW * 0.78f) return Kind.NONE;

        String cls = view.getClass().getSimpleName().toLowerCase();
        boolean looksLikeChipOrButton = view instanceof Button || view instanceof ImageButton
                || view instanceof CompoundButton
                || cls.contains("chip") || cls.contains("pill") || cls.contains("button");
        boolean clickable = view.isClickable() || view.hasOnClickListeners() || looksLikeChipOrButton;
        if (!clickable) return Kind.NONE;

        Drawable bg = view.getBackground();
        Integer bgColor = extractDrawableColor(bg);
        if (bg == null) return Kind.NONE;
        if (bgColor == null && !looksLikeChipOrButton) return Kind.NONE;
        if (bgColor != null && Color.alpha(bgColor) < 20) return Kind.NONE;

        float aspect = (float) w / (float) h;
        boolean isCircle = aspect >= 0.78f && aspect <= 1.28f
                && h >= dp(density, 28) && h <= dp(density, 72);
        boolean isPill = aspect > 1.28f
                && h >= dp(density, 24) && h <= dp(density, 56)
                && w >= dp(density, 40) && w <= dp(density, 300);
        if (!isCircle && !isPill) return Kind.NONE;

        boolean accent = bgColor != null && isSaturatedColor(bgColor);
        // Also detect bright white primary Play/Pause circle (e.g. Now Playing center || button!).
        boolean brightWhite = bgColor != null && isBrightWhite(bgColor);
        if (isCircle) {
            return (accent || brightWhite) ? Kind.ACCENT_CIRCLE : Kind.GLASS_CIRCLE;
        }
        return (accent || brightWhite) ? Kind.ACCENT_PILL : Kind.GLASS_PILL;
    }

    private static void applyControl(View view, Kind kind, float density, boolean dark, int tint, int intensityPct) {
        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == kind) {
            if (existing.glassBg != null) existing.glassBg.updateAppearance(dark, tint, intensityPct, 0f, -1);
            if (existing.glassFg != null) existing.glassFg.updateAppearance(dark, tint, intensityPct, 0f, -1);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }

        boolean isAccent = (kind == Kind.ACCENT_CIRCLE || kind == Kind.ACCENT_PILL);
        SpotifyGlassSurfaceDrawable glassBg = null;
        SpotifyGlassSurfaceDrawable glassFg = null;

        if (isAccent) {
            glassFg = new SpotifyGlassSurfaceDrawable(
                    SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY, view, density, 0f, dark, tint, intensityPct);
            SAVED.put(view, new SavedStyle(kind, view, null, glassFg));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setForeground(glassFg);
            }
            view.setElevation(Math.max(view.getElevation(), 4f * density));
        } else {
            glassBg = new SpotifyGlassSurfaceDrawable(
                    SpotifyGlassSurfaceDrawable.Mode.CAPSULE, view, density, 0f, dark, tint, intensityPct);
            SAVED.put(view, new SavedStyle(kind, view, glassBg, null));
            view.setBackground(glassBg);
            view.setElevation(Math.max(view.getElevation(), 2f * density));
        }

        view.setOutlineProvider(roundedOutline(Math.max(view.getWidth(), view.getHeight())));
        view.setClipToOutline(true);
    }

    private static void applySlider(SeekBar slider, boolean dark, int accent) {
        if (SAVED.containsKey(slider)) return;
        SAVED.put(slider, new SavedStyle(Kind.GLASS_SLIDER, slider, null, null));
        slider.setThumb(SpotifyGlassWidgets.sliderThumb(slider.getContext(), dark));
        slider.setProgressDrawable(SpotifyGlassWidgets.sliderTrack(slider.getContext(), accent, dark));
    }

    private static void applySwitch(Switch toggle, boolean dark, int accent) {
        if (SAVED.containsKey(toggle)) return;
        SAVED.put(toggle, new SavedStyle(Kind.GLASS_SWITCH, toggle, null, null));
        toggle.setTrackDrawable(SpotifyGlassWidgets.switchTrack(toggle.getContext(), accent, dark));
        toggle.setThumbDrawable(SpotifyGlassWidgets.switchThumb(toggle.getContext(), dark));
    }

    private static boolean shouldSkipTree(View view) {
        String cls = view.getClass().getName();
        if (cls.startsWith("app.southstar21.")
                || cls.startsWith("app.spicetify.extension.spotify.settings.")
                || cls.startsWith("com.eza.spicyex.")) {
            return true;
        }
        Object tag = view.getTag();
        if (tag instanceof Integer) {
            int t = (Integer) tag;
            if (t == 0x53504C41 || t == 0x53504C43 || t == 0x53504C4D
                    || t == 0x53504C50 || t == 0x53504C53 || t == 0x53504C54 || t == 0x53504C58) {
                return true;
            }
        }
        if (view.getId() != View.NO_ID) {
            try {
                String entry = view.getResources().getResourceEntryName(view.getId());
                if ("navigation_bar".equals(entry) || "bottom_navigation".equals(entry)) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    /** True for opaque flat OR gradient card fills (used to clear Spotify's green mini-player card). */
    static boolean isOpaqueCardBackground(Drawable drawable) {
        Integer color = extractDrawableColor(drawable);
        return color != null && Color.alpha(color) >= 0x50;
    }

    static boolean isFlatNeutralBackground(Drawable drawable) {
        Integer color = extractDrawableColor(drawable);
        return color != null && Color.alpha(color) >= 0x60 && !isSaturatedColor(color);
    }

    /**
     * Extracts a representative color from flat, gradient, ripple, state-list, shape, or Material
     * shape drawables so we don't miss Spotify's pill chips and album-colored mini-player cards.
     */
    static Integer extractDrawableColor(Drawable drawable) {
        if (drawable == null) return null;
        if (drawable instanceof ColorDrawable) {
            return ((ColorDrawable) drawable).getColor();
        }
        if (drawable instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) drawable;
            if (gd.getColor() != null) {
                return gd.getColor().getDefaultColor();
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                int[] colors = gd.getColors();
                if (colors != null && colors.length > 0) {
                    return colors[0];
                }
            }
            return null;
        }
        if (drawable instanceof ShapeDrawable) {
            return ((ShapeDrawable) drawable).getPaint().getColor();
        }
        if (drawable instanceof InsetDrawable) {
            return extractDrawableColor(((InsetDrawable) drawable).getDrawable());
        }
        if (drawable instanceof StateListDrawable) {
            return extractDrawableColor(drawable.getCurrent());
        }
        if (drawable instanceof RippleDrawable) {
            RippleDrawable rd = (RippleDrawable) drawable;
            for (int i = 0; i < rd.getNumberOfLayers(); i++) {
                Integer c = extractDrawableColor(rd.getDrawable(i));
                if (c != null) return c;
            }
            return null;
        }
        if (drawable instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) drawable;
            for (int i = ld.getNumberOfLayers() - 1; i >= 0; i--) {
                Integer c = extractDrawableColor(ld.getDrawable(i));
                if (c != null) return c;
            }
            return null;
        }
        // Safe reflection for MaterialShapeDrawable (getFillColor -> ColorStateList).
        if (drawable.getClass().getName().contains("MaterialShapeDrawable")) {
            try {
                Method m = drawable.getClass().getMethod("getFillColor");
                Object result = m.invoke(drawable);
                if (result instanceof ColorStateList) {
                    return ((ColorStateList) result).getDefaultColor();
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    static boolean isSaturatedColor(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] >= 0.36f && hsv[2] >= 0.25f;
    }

    static boolean isBrightWhite(int color) {
        if (Color.alpha(color) < 180) return false;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] <= 0.14f && hsv[2] >= 0.88f;
    }

    private static String describeView(View v) {
        String idName = "";
        if (v.getId() != View.NO_ID) {
            try {
                idName = "#" + v.getResources().getResourceEntryName(v.getId());
            } catch (Throwable ignored) {}
        }
        return v.getClass().getSimpleName() + idName + " " + v.getWidth() + "x" + v.getHeight();
    }

    private static String dumpMiniTree(View v, int depth) {
        if (v == null || depth > 2) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(v.getClass().getSimpleName()).append(" ").append(v.getWidth()).append("x").append(v.getHeight());
        Drawable bg = v.getBackground();
        if (bg != null) sb.append(" bg=").append(bg.getClass().getSimpleName());
        sb.append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < Math.min(g.getChildCount(), 6); i++) {
                sb.append(dumpMiniTree(g.getChildAt(i), depth + 1));
            }
        }
        return sb.toString();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity activity, Bundle state) {}

        @Override
        public void onActivityStarted(Activity activity) {
            attach(activity);
        }

        @Override
        public void onActivityResumed(Activity activity) {
            attach(activity);
        }

        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

        @Override
        public void onActivityDestroyed(Activity activity) {
            detach(activity);
        }
    }

    private static final class Watcher {
        private final WeakReference<Activity> activityRef;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::schedule;
        private final ViewTreeObserver.OnScrollChangedListener scrollListener = this::schedule;
        private boolean scheduled;
        private boolean stopped;
        private final Runnable applyTask;

        Watcher(Activity activity) {
            this.activityRef = new WeakReference<>(activity);
            this.applyTask = () -> {
                scheduled = false;
                if (stopped) return;
                Activity current = this.activityRef.get();
                if (current == null || current.isFinishing() || current.isDestroyed()) {
                    stop();
                    return;
                }
                try {
                    styleActivity(current);
                } catch (Throwable error) {
                    Log.w(TAG, "Liquid Glass chrome pass failed", error);
                    SpotifyGlassDiagnostics.recordError("chrome", error);
                }
            };
        }

        void start() {
            Activity activity = activityRef.get();
            if (activity == null) return;
            View decor = activity.getWindow().getDecorView();
            try {
                ViewTreeObserver vto = decor.getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.addOnGlobalLayoutListener(layoutListener);
                    vto.addOnScrollChangedListener(scrollListener);
                }
            } catch (Throwable ignored) {}
            applyNow();
        }

        void schedule() {
            if (stopped || scheduled) return;
            scheduled = true;
            handler.postDelayed(applyTask, THROTTLE_MS);
        }

        void applyNow() {
            if (stopped) return;
            handler.removeCallbacks(applyTask);
            scheduled = false;
            handler.post(applyTask);
        }

        void stop() {
            if (stopped) return;
            stopped = true;
            handler.removeCallbacks(applyTask);
            Activity activity = activityRef.get();
            if (activity == null) return;
            try {
                ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnGlobalLayoutListener(layoutListener);
                    vto.removeOnScrollChangedListener(scrollListener);
                }
            } catch (Throwable ignored) {}
        }
    }
}
