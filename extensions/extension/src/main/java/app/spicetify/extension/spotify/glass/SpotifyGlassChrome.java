package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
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
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Applies iOS 26 / Figma-style Liquid Glass chrome across Spotify's entire Android View tree:
 * <ul>
 *   <li><b>Mini-player / Now Playing bar</b>: floating 24dp rounded capsule with live backdrop
 *       blur, Android 13+ AGSL edge refraction, frosted tint, gloss sheen, and specular rim.</li>
 *   <li><b>Circular header & icon buttons</b> (Back, overflow menu, download, share, etc.):
 *       frosted Liquid Glass circles with crisp specular rims.</li>
 *   <li><b>Action pills & filter chips</b> ({@code + Add}, {@code Video}, {@code Edit}, chips):
 *       translucent Liquid Glass capsules with press shimmer.</li>
 *   <li><b>Saturated accent Play/Pause buttons</b>: keeps your active theme color while adding a
 *       jewel-like glossy glass highlight rim overlay.</li>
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
    static final String KEY_INTENSITY = "spicetify_glass_intensity";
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
    private static final long THROTTLE_MS = 120L;
    private static final int MAX_VISITED_VIEWS = 450;
    private static final int MAX_DEPTH = 14;

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static final Map<Activity, Watcher> WATCHERS = new WeakHashMap<>();
    private static final Map<View, SavedStyle> SAVED = new WeakHashMap<>();
    private static volatile Context appContext;
    private static volatile Boolean defaultEverywhereOverride;

    enum Kind {
        NONE,
        MINI_PLAYER,
        GLASS_CIRCLE,
        GLASS_PILL,
        ACCENT_CIRCLE,
        ACCENT_PILL
    }

    private static final class SavedStyle {
        final Kind kind;
        final Drawable background;
        final Drawable foreground;
        final ViewOutlineProvider outlineProvider;
        final boolean clipToOutline;
        final float elevation;
        final SpotifyGlassSurfaceDrawable glassBg;
        final SpotifyGlassSurfaceDrawable glassFg;

        SavedStyle(Kind kind, View view, SpotifyGlassSurfaceDrawable glassBg, SpotifyGlassSurfaceDrawable glassFg) {
            this.kind = kind;
            this.background = view.getBackground();
            this.foreground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? view.getForeground() : null;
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
        int composeViews;
        String miniInfo = "none";

        String summary() {
            return "mini=" + miniPlayers + " circles=" + circles + " pills=" + pills
                    + " accent=" + accentButtons + " compose=" + composeViews
                    + " miniView=" + miniInfo;
        }
    }

    private SpotifyGlassChrome() {}

    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        appContext = app;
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
                .putInt(KEY_INTENSITY, 1)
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

    public static int intensity(Context context) {
        SharedPreferences p = prefs(context);
        return p == null ? 1 : Math.max(0, Math.min(2, p.getInt(KEY_INTENSITY, 1)));
    }

    public static void setIntensity(Context context, int value) {
        int clamped = Math.max(0, Math.min(2, value));
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(KEY_INTENSITY, clamped).apply();
        refreshAll();
    }

    public static String intensityLabel(int value) {
        if (value <= 0) return "Subtle";
        if (value >= 2) return "Vivid";
        return "Balanced";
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
            view.setBackground(saved.background);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setForeground(saved.foreground);
            }
            view.setOutlineProvider(saved.outlineProvider);
            view.setClipToOutline(saved.clipToOutline);
            view.setElevation(saved.elevation);
        } catch (Throwable ignored) {}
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

        if (!masterOn || (!miniOn && !buttonsOn)) {
            restoreAll();
            SpotifyGlassDiagnostics.setChromeInfo("Disabled");
            return stats;
        }

        boolean dark = SpotifyBarApp.INSTANCE.dark(activity);
        int surfaceTint = resolveSurfaceTint(dark);
        int level = intensity(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        int screenWidth = root.getWidth() > 0 ? root.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = root.getHeight() > 0 ? root.getHeight()
                : activity.getResources().getDisplayMetrics().heightPixels;

        if (!miniOn) {
            restoreByPredicate(Kind.MINI_PLAYER);
        }
        if (!buttonsOn) {
            restoreByPredicate(Kind.GLASS_CIRCLE);
            restoreByPredicate(Kind.GLASS_PILL);
            restoreByPredicate(Kind.ACCENT_CIRCLE);
            restoreByPredicate(Kind.ACCENT_PILL);
        }

        if (miniOn) {
            View mini = findMiniPlayer(activity, root, density, screenWidth, screenHeight);
            if (mini != null) {
                applyMiniPlayer(mini, density, dark, surfaceTint, level);
                stats.miniPlayers++;
                stats.miniInfo = describeView(mini);
            }
        }

        int[] visited = new int[]{0};
        walk(root, 0, density, screenWidth, screenHeight, dark, surfaceTint, level, buttonsOn, visited, stats);

        SpotifyGlassDiagnostics.setChromeInfo(stats.summary());
        return stats;
    }

    private static void restoreByPredicate(Kind target) {
        for (Map.Entry<View, SavedStyle> entry : new ArrayList<>(SAVED.entrySet())) {
            if (entry.getValue().kind == target) {
                restore(entry.getKey(), entry.getValue());
                SAVED.remove(entry.getKey());
            }
        }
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
                    && v.getHeight() >= dp(density, 44) && v.getHeight() <= dp(density, 108)) {
                return v;
            }
        }
        // Fallback heuristic: wide floating bar sitting near the bottom above the nav bar.
        return findMiniPlayerHeuristic(root, 0, density, screenW, screenH);
    }

    private static View findMiniPlayerHeuristic(View view, int depth, float density, int screenW, int screenH) {
        if (view == null || depth > 8 || view.getVisibility() != View.VISIBLE || shouldSkipTree(view)) return null;
        int w = view.getWidth();
        int h = view.getHeight();
        if (view instanceof ViewGroup && w >= screenW * 0.72f && h >= dp(density, 48) && h <= dp(density, 88)) {
            int[] loc = new int[2];
            view.getLocationInWindow(loc);
            int bottom = loc[1] + h;
            if (bottom >= screenH * 0.72f && bottom <= screenH - dp(density, 40)) {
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

    static void applyMiniPlayer(View mini, float density, boolean dark, int tint, int intensity) {
        SavedStyle existing = SAVED.get(mini);
        if (existing != null && existing.kind == Kind.MINI_PLAYER) {
            if (existing.glassBg != null) existing.glassBg.updateAppearance(dark, tint, intensity);
            if (existing.glassFg != null) existing.glassFg.updateAppearance(dark, tint, intensity);
            return;
        }
        if (existing != null) {
            restore(mini, existing);
            SAVED.remove(mini);
        }

        float insetPx = dp(density, 6);
        float radiusDp = 24f;
        SpotifyGlassSurfaceDrawable glassBg = new SpotifyGlassSurfaceDrawable(
                SpotifyGlassSurfaceDrawable.Mode.SURFACE, mini, density, radiusDp, insetPx, dark, tint, intensity);
        SpotifyGlassSurfaceDrawable glassFg = new SpotifyGlassSurfaceDrawable(
                SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY, mini, density, radiusDp, insetPx, dark, tint, intensity);

        SAVED.put(mini, new SavedStyle(Kind.MINI_PLAYER, mini, glassBg, glassFg));

        // Clear a flat opaque card background on the mini-player shell or immediate wrapper
        // so the live blurred Liquid Glass shines cleanly behind the artwork, text, and buttons.
        if (isFlatNeutralBackground(mini.getBackground())) {
            mini.setBackground(glassBg);
        } else {
            clearDirectFlatChildBackground(mini, density);
            mini.setBackground(glassBg);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            mini.setForeground(glassFg);
        }
        final float rPx = radiusDp * density;
        final int hInset = Math.round(insetPx);
        mini.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w <= hInset * 2 || h <= 0) return;
                float r = Math.min(rPx, Math.min(w - hInset * 2, h) * 0.5f);
                outline.setRoundRect(hInset, 0, w - hInset, h, r);
            }
        });
        mini.setClipToOutline(true);
        mini.setElevation(Math.max(mini.getElevation(), 10f * density));
    }

    private static void clearDirectFlatChildBackground(View root, float density) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView || child instanceof TextView) continue;
            if (child.getWidth() >= root.getWidth() * 0.85f
                    && child.getHeight() >= root.getHeight() * 0.75f
                    && isFlatNeutralBackground(child.getBackground())) {
                if (!SAVED.containsKey(child)) {
                    SAVED.put(child, new SavedStyle(Kind.MINI_PLAYER, child, null, null));
                }
                child.setBackground(null);
                clearDirectFlatChildBackground(child, density);
            }
        }
    }

    private static void walk(
            View view,
            int depth,
            float density,
            int screenW,
            int screenH,
            boolean dark,
            int tint,
            int intensity,
            boolean buttonsOn,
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
            return; // Keep mini-player internals crisp; don't overwrite album art or icon tints.
        }

        if (buttonsOn) {
            Kind kind = classifyControl(view, density, screenW, screenH);
            if (kind != Kind.NONE) {
                applyControl(view, kind, density, dark, tint, intensity);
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
                walk(group.getChildAt(i), depth + 1, density, screenW, screenH, dark, tint, intensity,
                        buttonsOn, visited, stats);
            }
        }
    }

    static Kind classifyControl(View view, float density, int screenW, int screenH) {
        if (view instanceof EditText || view instanceof SurfaceView || view instanceof TextureView
                || view instanceof WebView) {
            return Kind.NONE;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || h > dp(density, 76) || w > screenW * 0.72f) return Kind.NONE;

        boolean clickable = view.isClickable() || view.hasOnClickListeners()
                || view instanceof Button || view instanceof ImageButton || view instanceof CompoundButton;
        if (!clickable) return Kind.NONE;

        Drawable bg = view.getBackground();
        Integer bgColor = extractFlatColor(bg);
        // Require a visible background pill/circle OR an explicit Button/ImageButton/Chip style
        // so we never slap glass boxes behind plain transparent text rows or song list items!
        boolean hasPillOrCircleShape = bg != null && bgColor != null;
        if (!hasPillOrCircleShape) return Kind.NONE;

        int alpha = Color.alpha(bgColor);
        if (alpha < 24) return Kind.NONE; // Skip near-transparent ripple-only list items.

        float aspect = (float) w / (float) h;
        boolean isCircle = aspect >= 0.78f && aspect <= 1.28f
                && h >= dp(density, 28) && h <= dp(density, 72);
        boolean isPill = aspect > 1.28f
                && h >= dp(density, 26) && h <= dp(density, 56)
                && w >= dp(density, 44) && w <= dp(density, 280);
        if (!isCircle && !isPill) return Kind.NONE;

        boolean accent = isSaturatedColor(bgColor);
        if (isCircle) {
            return accent ? Kind.ACCENT_CIRCLE : Kind.GLASS_CIRCLE;
        }
        return accent ? Kind.ACCENT_PILL : Kind.GLASS_PILL;
    }

    private static void applyControl(View view, Kind kind, float density, boolean dark, int tint, int intensity) {
        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == kind) {
            if (existing.glassBg != null) existing.glassBg.updateAppearance(dark, tint, intensity);
            if (existing.glassFg != null) existing.glassFg.updateAppearance(dark, tint, intensity);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }

        boolean isAccent = (kind == Kind.ACCENT_CIRCLE || kind == Kind.ACCENT_PILL);
        SpotifyGlassSurfaceDrawable glassBg = null;
        SpotifyGlassSurfaceDrawable glassFg;

        if (isAccent) {
            glassFg = new SpotifyGlassSurfaceDrawable(
                    SpotifyGlassSurfaceDrawable.Mode.RIM_OVERLAY, view, density, 0f, 0f, dark, tint, intensity);
            SAVED.put(view, new SavedStyle(kind, view, null, glassFg));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setForeground(glassFg);
            }
            view.setElevation(Math.max(view.getElevation(), 4f * density));
        } else {
            glassBg = new SpotifyGlassSurfaceDrawable(
                    SpotifyGlassSurfaceDrawable.Mode.CAPSULE, view, density, 0f, 0f, dark, tint, intensity);
            glassFg = null;
            SAVED.put(view, new SavedStyle(kind, view, glassBg, null));
            view.setBackground(glassBg);
            view.setElevation(Math.max(view.getElevation(), 2f * density));
        }

        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.5f);
            }
        });
        view.setClipToOutline(true);
    }

    private static boolean shouldSkipTree(View view) {
        String cls = view.getClass().getName();
        if (cls.startsWith("app.southstar21.") || cls.startsWith("app.spicetify.extension.spotify.settings.")) {
            return true;
        }
        if (view.getId() != View.NO_ID) {
            try {
                String entry = view.getResources().getResourceEntryName(view.getId());
                if ("navigation_bar".equals(entry) || "bottom_navigation".equals(entry)) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    static boolean isFlatNeutralBackground(Drawable drawable) {
        Integer color = extractFlatColor(drawable);
        return color != null && Color.alpha(color) >= 0x60 && !isSaturatedColor(color);
    }

    /** Extracts a solid fill color from common Android flat background drawables, or null. */
    static Integer extractFlatColor(Drawable drawable) {
        if (drawable == null) return null;
        if (drawable instanceof ColorDrawable) {
            return ((ColorDrawable) drawable).getColor();
        }
        if (drawable instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) drawable;
            if (gd.getColor() != null) {
                return gd.getColor().getDefaultColor();
            }
            return null;
        }
        if (drawable instanceof InsetDrawable) {
            return extractFlatColor(((InsetDrawable) drawable).getDrawable());
        }
        if (drawable instanceof StateListDrawable) {
            return extractFlatColor(drawable.getCurrent());
        }
        if (drawable instanceof RippleDrawable) {
            RippleDrawable rd = (RippleDrawable) drawable;
            for (int i = 0; i < rd.getNumberOfLayers(); i++) {
                Integer c = extractFlatColor(rd.getDrawable(i));
                if (c != null) return c;
            }
            return null;
        }
        if (drawable instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) drawable;
            for (int i = ld.getNumberOfLayers() - 1; i >= 0; i--) {
                Integer c = extractFlatColor(ld.getDrawable(i));
                if (c != null) return c;
            }
            return null;
        }
        return null;
    }

    static boolean isSaturatedColor(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] >= 0.36f && hsv[2] >= 0.25f;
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
