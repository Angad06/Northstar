package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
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
import android.widget.ProgressBar;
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
 * Clean, crash-proof, single-pass HexaGun Liquid Glass styler for Spotify {@code 9.2.4.2644}.
 * <ul>
 *   <li><b>Zero Bitmap churn / zero layout loops</b> — GPU-only {@link HexaGunGlassDrawable},
 *       re-entry guarded {@link Watcher} with 250ms throttle, and no recursive CardView styling.</li>
 *   <li><b>Tight mini-player pill</b> — snaps to the inner card, clears solid/gradient/tinted/CardView
 *       fills and wide backdrop leaves, rounds square art to 10dp, and insets bottom progress strips.</li>
 *   <li><b>Zero double bubbles</b> — icon-only {@code MaterialButton}s ({@code EncoreAddToButtonView}
 *       {@code +}/{@code ✓}) get one circular frosted bubble with no outer pill foreground; text pills
 *       clear duplicate native strokes so {@code RIM_OVERLAY} is the single crisp bevel edge.</li>
 *   <li><b>Full Spotify coverage</b> — all 18 {@code StateListAnimatorImageButton} icons, all
 *       {@code StateListAnimatorButton} pills, {@code EncoreButton}/{@code MaterialButton},
 *       {@code PlayButtonView}, {@code Material Chip}, {@code LibraryChipBackgroundView},
 *       search {@code EditText}, {@code SeekBar}, {@code Switch}, and {@code SwitchCompat}.</li>
 * </ul>
 */
public final class SpotifyGlassChrome {
    private static final String TAG = "SpicetifyGlassChrome";
    static final String PREFS_NAME = HexaGunGlassConfig.PREFS_NAME;

    private static final String[] MINI_PLAYER_IDS = {
            "now_playing_view_container",
            "now_playing_bar",
            "now_playing_mini_player",
            "mini_player",
            "miniplayer",
            "persistent_player",
            "player_mini"
    };
    private static final long THROTTLE_MS = 250L;
    private static final int MAX_VISITED_VIEWS = 1800;
    private static final int MAX_DEPTH = 28;

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static final Map<Activity, Watcher> WATCHERS = new WeakHashMap<>();
    private static final Map<View, SavedStyle> SAVED = new WeakHashMap<>();

    enum Kind {
        NONE,
        MINI_PLAYER,
        MINI_WRAPPER,
        MINI_BG_VIEW,
        MINI_PROGRESS,
        MINI_ART,
        GLASS_CIRCLE,
        GLASS_PILL,
        ACCENT_CIRCLE,
        ACCENT_PILL,
        MATERIAL_BUTTON,
        MATERIAL_CHIP,
        GLASS_INPUT,
        GLASS_SLIDER,
        GLASS_SWITCH,
        GLASS_SWITCH_COMPAT
    }

    private static final class SavedStyle {
        final Kind kind;
        final Drawable background;
        final Drawable foreground;
        final Drawable thumb;
        final Drawable progress;
        final Drawable track;
        final ColorStateList bgTint;
        final ColorStateList cardBg;
        final ColorStateList strokeColor;
        final int strokeWidth;
        final float strokeWidthF;
        final ColorStateList thumbTint;
        final ColorStateList trackTint;
        final ColorStateList progressTint;
        final ColorStateList progressBgTint;
        final ColorStateList secondaryTint;
        final boolean splitTrack;
        final float origAlpha;
        final int bgAlpha;
        final int bgColor;
        final int padL, padT, padR, padB;
        final ViewOutlineProvider outlineProvider;
        final boolean clipToOutline;
        final float elevation;
        final HexaGunGlassDrawable glassBg;
        final HexaGunGlassDrawable glassFg;

        SavedStyle(Kind kind, View view, HexaGunGlassDrawable glassBg, HexaGunGlassDrawable glassFg) {
            this.kind = kind;
            this.background = view.getBackground();
            this.bgAlpha = this.background != null ? this.background.getAlpha() : 255;
            this.bgColor = this.background instanceof ColorDrawable ? ((ColorDrawable) this.background).getColor() : 0;
            this.foreground = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? view.getForeground() : null;
            this.thumb = view instanceof SeekBar ? ((SeekBar) view).getThumb()
                    : view instanceof Switch ? ((Switch) view).getThumbDrawable()
                    : kind == Kind.GLASS_SWITCH_COMPAT ? invokeDrawableGetter(view, "getThumbDrawable") : null;
            this.progress = view instanceof SeekBar ? ((SeekBar) view).getProgressDrawable() : null;
            this.track = view instanceof Switch ? ((Switch) view).getTrackDrawable()
                    : kind == Kind.GLASS_SWITCH_COMPAT ? invokeDrawableGetter(view, "getTrackDrawable") : null;
            this.bgTint = kind == Kind.MATERIAL_BUTTON ? invokeCslGetter(view, "getBackgroundTintList")
                    : kind == Kind.MATERIAL_CHIP ? invokeCslGetter(view, "getChipBackgroundColor")
                    : view.getBackgroundTintList();
            this.cardBg = (kind == Kind.MINI_PLAYER || kind == Kind.MINI_WRAPPER) && isCardView(view)
                    ? invokeCslGetter(view, "getCardBackgroundColor") : null;
            this.strokeColor = kind == Kind.MATERIAL_BUTTON ? invokeCslGetter(view, "getStrokeColor")
                    : kind == Kind.MATERIAL_CHIP ? invokeCslGetter(view, "getChipStrokeColor") : null;
            this.strokeWidth = kind == Kind.MATERIAL_BUTTON ? invokeIntGetter(view, "getStrokeWidth") : 0;
            this.strokeWidthF = kind == Kind.MATERIAL_CHIP ? invokeFloatGetter(view, "getChipStrokeWidth") : 0f;
            this.thumbTint = kind == Kind.GLASS_SWITCH_COMPAT ? invokeCslGetter(view, "getThumbTintList")
                    : view instanceof SeekBar ? ((SeekBar) view).getThumbTintList()
                    : view instanceof Switch ? ((Switch) view).getThumbTintList() : null;
            this.trackTint = kind == Kind.GLASS_SWITCH_COMPAT ? invokeCslGetter(view, "getTrackTintList")
                    : view instanceof Switch ? ((Switch) view).getTrackTintList() : null;
            this.progressTint = view instanceof SeekBar ? ((SeekBar) view).getProgressTintList() : null;
            this.progressBgTint = view instanceof SeekBar ? ((SeekBar) view).getProgressBackgroundTintList() : null;
            this.secondaryTint = view instanceof SeekBar ? ((SeekBar) view).getSecondaryProgressTintList() : null;
            this.splitTrack = view instanceof SeekBar && ((SeekBar) view).getSplitTrack();
            this.origAlpha = view.getAlpha();
            this.padL = view.getPaddingLeft();
            this.padT = view.getPaddingTop();
            this.padR = view.getPaddingRight();
            this.padB = view.getPaddingBottom();
            this.outlineProvider = view.getOutlineProvider();
            this.clipToOutline = view.getClipToOutline();
            this.elevation = view.getElevation();
            this.glassBg = glassBg;
            this.glassFg = glassFg;
        }
    }

    static final class Recipe {
        final boolean dark;
        final int tint;
        final int accent;
        final float filmOpacity;
        final float frostDp;
        final float vibrancy;
        final boolean ios27;
        final boolean frost;
        final boolean dispersion;
        final int quality;
        final int miniRadiusDp;

        Recipe(boolean dark, int tint, int accent, float filmOpacity, float frostDp,
               float vibrancy, boolean ios27, boolean frost, boolean dispersion,
               int quality, int miniRadiusDp) {
            this.dark = dark;
            this.tint = tint;
            this.accent = accent;
            this.filmOpacity = filmOpacity;
            this.frostDp = frostDp;
            this.vibrancy = vibrancy;
            this.ios27 = ios27;
            this.frost = frost;
            this.dispersion = dispersion;
            this.quality = quality;
            this.miniRadiusDp = miniRadiusDp;
        }

        static Recipe from(Context context, boolean dark) {
            return new Recipe(
                    dark,
                    resolveSurfaceTint(dark),
                    SpotifyGlassWidgets.resolveAccent(),
                    HexaGunGlassConfig.filmOpacity(context),
                    HexaGunGlassConfig.frostDp(context),
                    HexaGunGlassConfig.vibrancy(context),
                    HexaGunGlassConfig.ios27(context),
                    HexaGunGlassConfig.frost(context),
                    HexaGunGlassConfig.dispersion(context),
                    HexaGunGlassConfig.quality(context),
                    HexaGunGlassConfig.miniRadiusDp(context));
        }

        void applyTo(HexaGunGlassDrawable drawable, float cornerRadiusDp) {
            if (drawable == null) return;
            drawable.syncConfig(dark, tint, filmOpacity, frostDp, vibrancy,
                    ios27, frost, dispersion, quality, cornerRadiusDp);
        }

        String summary() {
            return "q=" + HexaGunGlassConfig.qualityLabel(quality)
                    + " ios27=" + ios27
                    + " frost=" + (frost ? Math.round(frostDp) + "dp" : "off")
                    + " film=" + Math.round(filmOpacity * 100f) + "%"
                    + " disp=" + dispersion;
        }
    }

    static final class ScanStats {
        int miniPlayers, circles, pills, matButtons, chips, inputs, accentButtons, sliders, switches, composeViews;
        String recipe = "";
        String miniInfo = "none";
        String miniTree = "";

        String summary() {
            return (recipe.isEmpty() ? "" : recipe + " | ")
                    + "mini=" + miniPlayers + " circles=" + circles + " pills=" + pills
                    + " matBtn=" + matButtons + " chips=" + chips + " inputs=" + inputs
                    + " accent=" + accentButtons + " sliders=" + sliders
                    + " switches=" + switches + " compose=" + composeViews
                    + " miniView=" + miniInfo;
        }
    }

    private SpotifyGlassChrome() {}

    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        SpotifyGlassDiagnostics.installCrashRecorder(app);
        SpotifyGlassWidgets.wireFluidControls();
        HexaGunGlassConfig.init(app);
        if (!installed.compareAndSet(false, true)) return;
        if (app instanceof Application) {
            ((Application) app).registerActivityLifecycleCallbacks(new Lifecycle());
        }
    }

    public static void seedIfNeeded(Context context) { HexaGunGlassConfig.seedIfNeeded(context); }
    public static boolean everywhereEnabled(Context context) { return HexaGunGlassConfig.everywhere(context); }
    public static void setEverywhereEnabled(Context context, boolean enabled) { HexaGunGlassConfig.setEverywhere(context, enabled); }
    public static void onThemeOrSettingChanged() { refreshAll(); }

    public static void refreshAll() {
        for (Watcher watcher : new ArrayList<>(WATCHERS.values())) {
            watcher.applyNow();
        }
    }

    public static void rescan(Activity activity) {
        if (activity == null) return;
        Watcher watcher = WATCHERS.get(activity);
        if (watcher != null) watcher.applyNow();
        else attach(activity);
    }

    static void resetForTest(Boolean defaultOverride) {
        restoreAll();
        WATCHERS.clear();
        installed.set(false);
        HexaGunGlassConfig.resetForTest(defaultOverride);
    }

    private static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        String name = activity.getClass().getName();
        if (name.contains("southstar21") || name.contains("SpicetifySettings")) return;
        Watcher existing = WATCHERS.get(activity);
        if (existing != null) {
            existing.schedule();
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

    private static void restore(View view, SavedStyle saved) {
        if (view == null || saved == null) return;
        try {
            if (saved.kind == Kind.GLASS_SLIDER && view instanceof SeekBar) {
                SeekBar sb = (SeekBar) view;
                if (saved.thumb != null) sb.setThumb(saved.thumb);
                if (saved.progress != null) sb.setProgressDrawable(saved.progress);
                sb.setThumbTintList(saved.thumbTint);
                sb.setProgressTintList(saved.progressTint);
                sb.setProgressBackgroundTintList(saved.progressBgTint);
                sb.setSecondaryProgressTintList(saved.secondaryTint);
                sb.setSplitTrack(saved.splitTrack);
                return;
            }
            if (saved.kind == Kind.GLASS_SWITCH && view instanceof Switch) {
                Switch sw = (Switch) view;
                if (saved.thumb != null) sw.setThumbDrawable(saved.thumb);
                if (saved.track != null) sw.setTrackDrawable(saved.track);
                sw.setThumbTintList(saved.thumbTint);
                sw.setTrackTintList(saved.trackTint);
                return;
            }
            if (saved.kind == Kind.GLASS_SWITCH_COMPAT) {
                if (saved.thumb != null) invokeSetter(view, "setThumbDrawable", Drawable.class, saved.thumb);
                if (saved.track != null) invokeSetter(view, "setTrackDrawable", Drawable.class, saved.track);
                invokeSetter(view, "setThumbTintList", ColorStateList.class, saved.thumbTint);
                invokeSetter(view, "setTrackTintList", ColorStateList.class, saved.trackTint);
                return;
            }
            if (saved.kind == Kind.MATERIAL_BUTTON) {
                invokeSetter(view, "setBackgroundTintList", ColorStateList.class, saved.bgTint);
                invokeSetter(view, "setStrokeColor", ColorStateList.class, saved.strokeColor);
                invokeIntSetter(view, "setStrokeWidth", saved.strokeWidth);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) view.setForeground(saved.foreground);
                view.setElevation(saved.elevation);
                return;
            }
            if (saved.kind == Kind.MATERIAL_CHIP) {
                invokeSetter(view, "setChipBackgroundColor", ColorStateList.class, saved.bgTint);
                invokeSetter(view, "setChipStrokeColor", ColorStateList.class, saved.strokeColor);
                invokeFloatSetter(view, "setChipStrokeWidth", saved.strokeWidthF);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) view.setForeground(saved.foreground);
                return;
            }
            if (saved.kind == Kind.MINI_PROGRESS) {
                view.setPadding(saved.padL, saved.padT, saved.padR, saved.padB);
                return;
            }
            if (saved.kind == Kind.MINI_BG_VIEW) {
                view.setAlpha(saved.origAlpha);
                if (saved.background != null) {
                    saved.background.setAlpha(saved.bgAlpha);
                    if (saved.background instanceof ColorDrawable) ((ColorDrawable) saved.background).setColor(saved.bgColor);
                }
                view.setBackground(saved.background);
                view.setBackgroundTintList(saved.bgTint);
                return;
            }
            if (saved.kind == Kind.MINI_WRAPPER) {
                if (saved.background != null) {
                    saved.background.setAlpha(saved.bgAlpha);
                    if (saved.background instanceof ColorDrawable) ((ColorDrawable) saved.background).setColor(saved.bgColor);
                }
                view.setBackground(saved.background);
                view.setBackgroundTintList(saved.bgTint);
                if (saved.cardBg != null || isCardView(view)) {
                    invokeSetter(view, "setCardBackgroundColor", ColorStateList.class, saved.cardBg);
                }
                return;
            }
            view.setBackground(saved.background);
            if (saved.kind == Kind.MINI_PLAYER || saved.kind == Kind.GLASS_INPUT) {
                view.setBackgroundTintList(saved.bgTint);
            }
            if (saved.kind == Kind.MINI_PLAYER && isCardView(view)) {
                invokeSetter(view, "setCardBackgroundColor", ColorStateList.class, saved.cardBg);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) view.setForeground(saved.foreground);
            view.setOutlineProvider(saved.outlineProvider);
            view.setClipToOutline(saved.clipToOutline);
            view.setElevation(saved.elevation);
        } catch (Throwable ignored) {}
    }

    static ScanStats styleActivity(Activity activity) {
        ScanStats stats = new ScanStats();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return stats;
        View root = activity.findViewById(android.R.id.content);
        if (root == null) root = activity.getWindow().getDecorView();
        if (root == null) return stats;

        boolean masterOn = HexaGunGlassConfig.everywhere(activity);
        boolean miniOn = masterOn && HexaGunGlassConfig.miniPlayer(activity);
        boolean buttonsOn = masterOn && HexaGunGlassConfig.buttons(activity);
        boolean controlsOn = masterOn && HexaGunGlassConfig.controls(activity);

        if (!masterOn || (!miniOn && !buttonsOn && !controlsOn)) {
            restoreAll();
            SpotifyGlassDiagnostics.setChromeInfo("Disabled");
            SpotifyGlassDiagnostics.setMiniTree("");
            return stats;
        }

        boolean dark = SpotifyBarApp.INSTANCE.dark(activity);
        Recipe recipe = Recipe.from(activity, dark);
        stats.recipe = recipe.summary();
        float density = activity.getResources().getDisplayMetrics().density;
        int screenW = root.getWidth() > 0 ? root.getWidth() : activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = root.getHeight() > 0 ? root.getHeight() : activity.getResources().getDisplayMetrics().heightPixels;

        if (!miniOn) restoreKinds(Kind.MINI_PLAYER, Kind.MINI_WRAPPER, Kind.MINI_BG_VIEW, Kind.MINI_PROGRESS, Kind.MINI_ART);
        if (!buttonsOn) restoreKinds(Kind.GLASS_CIRCLE, Kind.GLASS_PILL, Kind.ACCENT_CIRCLE, Kind.ACCENT_PILL, Kind.MATERIAL_BUTTON, Kind.MATERIAL_CHIP, Kind.GLASS_INPUT);
        if (!controlsOn) restoreKinds(Kind.GLASS_SLIDER, Kind.GLASS_SWITCH, Kind.GLASS_SWITCH_COMPAT);

        if (miniOn) {
            View mini = findMiniPlayer(activity, root, density, screenW, screenH);
            if (mini != null) {
                View target = resolveInnerMiniCard(mini, density);
                if (target != mini) clearViewFill(mini);
                applyMiniPlayer(target, density, recipe);
                stats.miniPlayers++;
                stats.miniInfo = describeView(target) + (target != mini ? " (in " + describeView(mini) + ")" : "");
                stats.miniTree = dumpMiniTree(mini, 0);
            }
        }

        int[] visited = new int[]{0};
        walk(root, 0, density, screenW, recipe, buttonsOn, controlsOn, visited, stats);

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
            if (v != null && v.getVisibility() == View.VISIBLE
                    && v.getWidth() >= screenW * 0.65f
                    && v.getHeight() >= dp(density, 44) && v.getHeight() <= dp(density, 104)) {
                return v;
            }
        }
        return findMiniPlayerHeuristic(root, 0, density, screenW, screenH);
    }

    private static View findMiniPlayerHeuristic(View view, int depth, float density, int screenW, int screenH) {
        if (view == null || depth > 18 || view.getVisibility() != View.VISIBLE || shouldSkipTree(view)) return null;
        String full = view.getClass().getName();
        if (full.equals("com.spotify.nowplayingbar.nowplayingbar.view.carousel.TrackInfoView")
                || full.equals("com.spotify.nowplayingmini.uicomponents.trackinfo.TrackInfoView")) {
            View cur = view;
            for (int up = 0; up < 5 && cur.getParent() instanceof View; up++) {
                View p = (View) cur.getParent();
                if (p.getWidth() >= screenW * 0.72f && p.getHeight() >= dp(density, 44) && p.getHeight() <= dp(density, 104)) {
                    cur = p;
                } else if (cur.getWidth() >= screenW * 0.72f && cur.getHeight() >= dp(density, 44) && cur.getHeight() <= dp(density, 104)) {
                    return cur;
                } else {
                    cur = p;
                }
            }
            if (cur.getWidth() >= screenW * 0.72f && cur.getHeight() >= dp(density, 44) && cur.getHeight() <= dp(density, 104)) {
                return cur;
            }
        }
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
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findMiniPlayerHeuristic(g.getChildAt(i), depth + 1, density, screenW, screenH);
                if (found != null) return found;
            }
        }
        return null;
    }

    static View resolveInnerMiniCard(View mini, float density) {
        View cur = mini;
        int minH = dp(density, 40);
        for (int depth = 0; depth < 4 && cur instanceof ViewGroup; depth++) {
            ViewGroup g = (ViewGroup) cur;
            View best = null;
            int wideCards = 0;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == null || c.getVisibility() != View.VISIBLE || !(c instanceof ViewGroup)) continue;
                int cw = c.getWidth();
                int ch = c.getHeight();
                if (cw >= cur.getWidth() * 0.80f && ch >= minH && ch <= cur.getHeight()) {
                    wideCards++;
                    if (ch < cur.getHeight() - dp(density, 2) || cw < cur.getWidth() - dp(density, 2)
                            || hasOpaqueCardLikeFill(c)) {
                        best = c;
                    }
                }
            }
            if (wideCards == 1 && best != null && ((ViewGroup) best).getChildCount() >= 2) {
                cur = best;
            } else {
                break;
            }
        }
        return cur;
    }

    static void applyMiniPlayer(View mini, float density, Recipe recipe) {
        float radiusDp = mini.getHeight() > 0
                ? Math.min(recipe.miniRadiusDp, (mini.getHeight() / density) * 0.5f)
                : recipe.miniRadiusDp;

        SavedStyle existing = SAVED.get(mini);
        if (existing != null && existing.kind == Kind.MINI_PLAYER) {
            recipe.applyTo(existing.glassBg, radiusDp);
            recipe.applyTo(existing.glassFg, radiusDp);
            clearMiniPlayerCardBackgrounds(mini, mini.getWidth(), mini.getHeight(), 0);
            roundMiniPlayerArtwork(mini, density, 0);
            insetMiniPlayerProgress(mini, mini.getWidth(), density, radiusDp, 0);
            return;
        }
        if (existing != null) {
            restore(mini, existing);
            SAVED.remove(mini);
        }

        HexaGunGlassDrawable glassBg = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.SURFACE, mini, density, radiusDp, recipe.dark, recipe.tint);
        recipe.applyTo(glassBg, radiusDp);
        HexaGunGlassDrawable glassFg = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.RIM_OVERLAY, mini, density, radiusDp, recipe.dark, recipe.tint);
        recipe.applyTo(glassFg, radiusDp);

        SAVED.put(mini, new SavedStyle(Kind.MINI_PLAYER, mini, glassBg, glassFg));

        if (isCardView(mini)) {
            invokeSetter(mini, "setCardBackgroundColor", ColorStateList.class, ColorStateList.valueOf(Color.TRANSPARENT));
        }
        mini.setBackgroundTintList(null);
        clearMiniPlayerCardBackgrounds(mini, mini.getWidth(), mini.getHeight(), 0);
        mini.setBackground(glassBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) mini.setForeground(glassFg);
        mini.setOutlineProvider(roundedOutline(radiusDp * density));
        mini.setClipToOutline(true);
        mini.setElevation(Math.max(mini.getElevation(), 10f * density));

        roundMiniPlayerArtwork(mini, density, 0);
        insetMiniPlayerProgress(mini, mini.getWidth(), density, radiusDp, 0);
    }

    private static void clearViewFill(View view) {
        if (view == null) return;
        Drawable bg = view.getBackground();
        boolean hasBg = bg != null && !(bg instanceof HexaGunGlassDrawable) && !isPureTransparent(bg);
        boolean hasTint = view.getBackgroundTintList() != null;
        boolean isCard = isCardView(view);
        if (!hasBg && !hasTint && !isCard) return;
        if (!SAVED.containsKey(view)) {
            SAVED.put(view, new SavedStyle(Kind.MINI_WRAPPER, view, null, null));
        }
        // Non-destructive clearing: NEVER null out view.getBackground() inside Spotify's
        // NowPlayingBar, because playback color animators may call mutate()/setColor() on it.
        if (hasBg) {
            try {
                Drawable mut = bg.mutate();
                mut.setAlpha(0);
                if (mut instanceof ColorDrawable) ((ColorDrawable) mut).setColor(Color.TRANSPARENT);
            } catch (Throwable ignored) {}
        }
        if (hasTint) view.setBackgroundTintList(null);
        if (isCard) {
            invokeSetter(view, "setCardBackgroundColor", ColorStateList.class, ColorStateList.valueOf(Color.TRANSPARENT));
        }
    }

    private static void clearMiniPlayerCardBackgrounds(View root, int miniW, int miniH, int depth) {
        if (!(root instanceof ViewGroup) || depth > 8) return;
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child instanceof TextView || child instanceof ProgressBar) continue;
            int cw = child.getWidth();
            int ch = child.getHeight();
            boolean isWide = miniW <= 0 || miniH <= 0 || (cw >= miniW * 0.72f && ch >= miniH * 0.45f);
            if (!isWide) continue;

            boolean isLeafBackdrop = (!(child instanceof ViewGroup) && !(child instanceof ImageView))
                    || (child instanceof ImageView && cw > 0 && ch > 0 && cw >= ch * 3f);
            if (isLeafBackdrop) {
                if (child.getAlpha() > 0f || child.getBackground() != null || child.getBackgroundTintList() != null) {
                    if (!SAVED.containsKey(child)) {
                        SAVED.put(child, new SavedStyle(Kind.MINI_BG_VIEW, child, null, null));
                    }
                    child.setAlpha(0f);
                    Drawable bg = child.getBackground();
                    if (bg != null && !(bg instanceof HexaGunGlassDrawable)) {
                        try { bg.mutate().setAlpha(0); } catch (Throwable ignored) {}
                    }
                    child.setBackgroundTintList(null);
                }
                continue;
            }
            if (child instanceof ImageView) continue;

            clearViewFill(child);
            clearMiniPlayerCardBackgrounds(child, miniW, miniH, depth + 1);
        }
    }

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

    private static void insetMiniPlayerProgress(View root, int miniW, float density, float radiusDp, int depth) {
        if (root == null || depth > 6) return;
        if (root instanceof ProgressBar) {
            int w = root.getWidth();
            int h = root.getHeight();
            if ((miniW <= 0 || w >= miniW * 0.65f) && h > 0 && h <= dp(density, 10)) {
                int pad = Math.max(dp(density, 12), Math.round(radiusDp * 0.70f * density));
                if (root.getPaddingLeft() < pad || root.getPaddingRight() < pad) {
                    if (!SAVED.containsKey(root)) {
                        SAVED.put(root, new SavedStyle(Kind.MINI_PROGRESS, root, null, null));
                    }
                    int pl = Math.max(root.getPaddingLeft(), pad);
                    int pt = root.getPaddingTop();
                    int pr = Math.max(root.getPaddingRight(), pad);
                    int pb = root.getPaddingBottom();
                    if (root.isInLayout()) {
                        root.post(() -> {
                            try { root.setPadding(pl, pt, pr, pb); } catch (Throwable ignored) {}
                        });
                    } else {
                        root.setPadding(pl, pt, pr, pb);
                    }
                }
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                insetMiniPlayerProgress(g.getChildAt(i), miniW, density, radiusDp, depth + 1);
            }
        }
    }

    private static void walk(
            View view, int depth, float density, int screenW,
            Recipe recipe, boolean buttonsOn, boolean controlsOn,
            int[] visited, ScanStats stats
    ) {
        if (view == null || depth > MAX_DEPTH || visited[0] >= MAX_VISITED_VIEWS) return;
        if (view.getVisibility() != View.VISIBLE || shouldSkipTree(view)) return;
        visited[0]++;

        if (view.getClass().getName().contains("AndroidComposeView")) stats.composeViews++;
        SavedStyle saved = SAVED.get(view);
        if (saved != null && saved.kind == Kind.MINI_PLAYER) return;

        if (controlsOn) {
            if (view instanceof SeekBar) {
                if (applySlider((SeekBar) view, density, recipe.dark, recipe.accent)) stats.sliders++;
                return;
            }
            if (view instanceof Switch) {
                applySwitch((Switch) view, recipe.dark, recipe.accent);
                stats.switches++;
                return;
            }
            if (isSwitchCompat(view)) {
                applySwitchCompat(view, recipe.dark, recipe.accent);
                stats.switches++;
                return;
            }
        }

        if (buttonsOn) {
            if (isGlassInputCandidate(view, density, screenW)) {
                applyGlassInput(view, density, recipe);
                stats.inputs++;
                return;
            }
            if (isMaterialChip(view)) {
                applyMaterialChip(view, density, recipe);
                stats.chips++;
                return;
            }
            if (isMaterialButton(view)) {
                applyMaterialButton(view, density, recipe);
                stats.matButtons++;
                return;
            }
            if (isPlayButtonView(view)) {
                applyControl(view, Kind.ACCENT_CIRCLE, density, recipe);
                stats.accentButtons++;
                return;
            }
            if (isLibraryChipBackground(view)) {
                Integer c = extractViewColor(view);
                Kind ck = (c != null && (isSaturatedColor(c) || isBrightWhite(c))) ? Kind.ACCENT_PILL : Kind.GLASS_PILL;
                applyControl(view, ck, density, recipe);
                stats.chips++;
                return;
            }
            Kind kind = classifyControl(view, density, screenW);
            if (kind != Kind.NONE) {
                applyControl(view, kind, density, recipe);
                if (kind == Kind.GLASS_CIRCLE) stats.circles++;
                else if (kind == Kind.GLASS_PILL) stats.pills++;
                else stats.accentButtons++;
                return;
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            int count = g.getChildCount();
            for (int i = 0; i < count && visited[0] < MAX_VISITED_VIEWS; i++) {
                walk(g.getChildAt(i), depth + 1, density, screenW, recipe, buttonsOn, controlsOn, visited, stats);
            }
        }
    }

    static Kind classifyControl(View view, float density, int screenW) {
        if (view instanceof EditText || view instanceof SurfaceView || view instanceof TextureView
                || view instanceof WebView || view instanceof CheckBox || view instanceof RadioButton
                || view instanceof SeekBar) {
            return Kind.NONE;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || h > dp(density, 78) || w > screenW * 0.78f) return Kind.NONE;

        boolean forceEncore = isEncoreIconOrPillButton(view);
        String cls = view.getClass().getSimpleName().toLowerCase();
        boolean looksLikeButton = forceEncore || view instanceof Button || view instanceof ImageButton
                || view instanceof CompoundButton || cls.contains("chip") || cls.contains("pill") || cls.contains("button");
        if (!(view.isClickable() || view.hasOnClickListeners() || looksLikeButton)) return Kind.NONE;

        Drawable bg = view.getBackground();
        Integer bgColor = extractViewColor(view);
        if (!forceEncore) {
            if (bg == null && bgColor == null) return Kind.NONE;
            if (bgColor == null && !looksLikeButton) return Kind.NONE;
            if (bgColor != null && Color.alpha(bgColor) < 20) return Kind.NONE;
        }

        float aspect = (float) w / (float) h;
        boolean isCircle = aspect >= 0.72f && aspect <= 1.38f && h >= dp(density, 24) && h <= dp(density, 76);
        boolean isPill = aspect > 1.38f && h >= dp(density, 24) && h <= dp(density, 58)
                && w >= dp(density, 40) && w <= dp(density, 320);
        if (!isCircle && !isPill) return Kind.NONE;

        boolean accent = bgColor != null && (isSaturatedColor(bgColor) || isBrightWhite(bgColor));
        if (isCircle) return accent ? Kind.ACCENT_CIRCLE : Kind.GLASS_CIRCLE;
        return accent ? Kind.ACCENT_PILL : Kind.GLASS_PILL;
    }

    private static void applyControl(View view, Kind kind, float density, Recipe recipe) {
        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == kind) {
            recipe.applyTo(existing.glassBg, 0f);
            recipe.applyTo(existing.glassFg, 0f);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }

        boolean isAccent = (kind == Kind.ACCENT_CIRCLE || kind == Kind.ACCENT_PILL);
        Drawable existingBg = view.getBackground();
        boolean preserveBg = existingBg != null
                && !(existingBg instanceof ColorDrawable)
                && !(existingBg instanceof GradientDrawable)
                && isEncoreIconOrPillButton(view);
        if (isAccent || preserveBg) {
            HexaGunGlassDrawable fg = new HexaGunGlassDrawable(
                    HexaGunGlassDrawable.Mode.RIM_OVERLAY, view, density, 0f, recipe.dark, recipe.tint);
            recipe.applyTo(fg, 0f);
            SAVED.put(view, new SavedStyle(kind, view, null, fg));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                view.setForeground(wrapToSquareIfNeeded(kind, view, fg));
            }
            view.setElevation(Math.max(view.getElevation(), (isAccent ? 4f : 2f) * density));
        } else {
            HexaGunGlassDrawable bg = new HexaGunGlassDrawable(
                    HexaGunGlassDrawable.Mode.CAPSULE, view, density, 0f, recipe.dark, recipe.tint);
            recipe.applyTo(bg, 0f);
            SAVED.put(view, new SavedStyle(kind, view, bg, null));
            view.setBackground(wrapToSquareIfNeeded(kind, view, bg));
            view.setElevation(Math.max(view.getElevation(), 2f * density));
        }
        view.setOutlineProvider(roundedOutline(Math.max(view.getWidth(), view.getHeight())));
        view.setClipToOutline(true);
    }

    private static Drawable wrapToSquareIfNeeded(Kind kind, View view, Drawable drawable) {
        if (kind != Kind.GLASS_CIRCLE && kind != Kind.ACCENT_CIRCLE) return drawable;
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || Math.abs(w - h) <= 4) return drawable;
        int side = Math.min(w, h);
        int dx = (w - side) / 2;
        int dy = (h - side) / 2;
        return new InsetDrawable(drawable, dx, dy, w - side - dx, h - side - dy);
    }

    /**
     * Styles {@code EncoreButton} / {@code MaterialButton}:
     * icon-only buttons ({@code EncoreAddToButtonView} {@code +}/{@code ✓}) get ONE single
     * circular frosted bubble with zero outer pill foreground; text pills ({@code + Add},
     * {@code Video}, {@code Edit}) clear their duplicate native stroke so {@code RIM_OVERLAY}
     * is the single crisp bevel edge.
     */
    private static void applyMaterialButton(View view, float density, Recipe recipe) {
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0 || h > dp(density, 72) || w > dp(density, 340)) return;

        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == Kind.MATERIAL_BUTTON) {
            recipe.applyTo(existing.glassFg, 0f);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }

        ColorStateList origTint = invokeCslGetter(view, "getBackgroundTintList");
        Integer color = origTint != null ? origTint.getDefaultColor() : extractDrawableColor(view.getBackground());
        boolean keepColor = color != null && (isSaturatedColor(color) || isBrightWhite(color));

        boolean isAddTo = hasClassInHierarchy(view.getClass(),
                "com.spotify.encoreconsumermobile.elements.addtobutton.EncoreAddToButtonView");
        CharSequence label = view instanceof Button ? ((Button) view).getText() : null;
        boolean iconOnly = isAddTo || label == null || label.toString().trim().isEmpty();

        if (iconOnly) {
            SAVED.put(view, new SavedStyle(Kind.MATERIAL_BUTTON, view, null, null));
            if (!keepColor) {
                int rgb = HexaGunOptics.tintedGlassMedium(
                        recipe.dark ? 0x222429 : 0xF0F2F6, recipe.tint & 0x00FFFFFF, recipe.dark ? 0.50f : 0.30f);
                int alpha = Math.round(HexaGunOptics.clamp(Math.max(recipe.filmOpacity, recipe.dark ? 0.34f : 0.42f), 0f, 0.85f) * 255f);
                invokeSetter(view, "setBackgroundTintList", ColorStateList.class,
                        ColorStateList.valueOf(Color.argb(alpha, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF)));
                invokeSetter(view, "setStrokeColor", ColorStateList.class,
                        ColorStateList.valueOf(Color.argb(Math.round(HexaGunOptics.BAR_HIGHLIGHT_ALPHA * 1.4f * 255f), 255, 255, 255)));
                invokeIntSetter(view, "setStrokeWidth", Math.max(1, Math.round(0.9f * density)));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) view.setForeground(null);
            return;
        }

        HexaGunGlassDrawable rim = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.RIM_OVERLAY, view, density, 0f, recipe.dark, recipe.tint);
        recipe.applyTo(rim, 0f);
        SAVED.put(view, new SavedStyle(Kind.MATERIAL_BUTTON, view, null, rim));

        if (!keepColor) {
            int rgb = HexaGunOptics.tintedGlassMedium(
                    recipe.dark ? 0x222429 : 0xF0F2F6, recipe.tint & 0x00FFFFFF, recipe.dark ? 0.50f : 0.30f);
            int alpha = Math.round(HexaGunOptics.clamp(Math.max(recipe.filmOpacity, recipe.dark ? 0.38f : 0.46f), 0f, 0.85f) * 255f);
            invokeSetter(view, "setBackgroundTintList", ColorStateList.class,
                    ColorStateList.valueOf(Color.argb(alpha, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF)));
            invokeIntSetter(view, "setStrokeWidth", 0);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int insetTop = invokeIntGetter(view, "getInsetTop");
            int insetBottom = invokeIntGetter(view, "getInsetBottom");
            view.setForeground((insetTop > 0 || insetBottom > 0)
                    ? new InsetDrawable(rim, 0, insetTop, 0, insetBottom) : rim);
        }
        view.setElevation(Math.max(view.getElevation(), (keepColor ? 4f : 2f) * density));
    }

    private static void applyMaterialChip(View view, float density, Recipe recipe) {
        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == Kind.MATERIAL_CHIP) {
            recipe.applyTo(existing.glassFg, 0f);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }

        ColorStateList origBg = invokeCslGetter(view, "getChipBackgroundColor");
        Integer color = origBg != null ? origBg.getDefaultColor() : null;
        boolean keepColor = color != null && (isSaturatedColor(color) || isBrightWhite(color));

        HexaGunGlassDrawable rim = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.RIM_OVERLAY, view, density, 0f, recipe.dark, recipe.tint);
        recipe.applyTo(rim, 0f);
        SAVED.put(view, new SavedStyle(Kind.MATERIAL_CHIP, view, null, rim));

        if (!keepColor) {
            int rgb = HexaGunOptics.tintedGlassMedium(
                    recipe.dark ? 0x222429 : 0xF0F2F6, recipe.tint & 0x00FFFFFF, recipe.dark ? 0.50f : 0.30f);
            int alpha = Math.round(HexaGunOptics.clamp(Math.max(recipe.filmOpacity, recipe.dark ? 0.38f : 0.46f), 0f, 0.85f) * 255f);
            invokeSetter(view, "setChipBackgroundColor", ColorStateList.class,
                    ColorStateList.valueOf(Color.argb(alpha, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF)));
            invokeFloatSetter(view, "setChipStrokeWidth", 0f);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) view.setForeground(rim);
    }

    private static void applyGlassInput(View view, float density, Recipe recipe) {
        SavedStyle existing = SAVED.get(view);
        if (existing != null && existing.kind == Kind.GLASS_INPUT) {
            recipe.applyTo(existing.glassBg, 0f);
            return;
        }
        if (existing != null) {
            restore(view, existing);
            SAVED.remove(view);
        }
        HexaGunGlassDrawable bg = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.CAPSULE, view, density, 0f, recipe.dark, recipe.tint);
        recipe.applyTo(bg, 0f);
        SAVED.put(view, new SavedStyle(Kind.GLASS_INPUT, view, bg, null));
        view.setBackgroundTintList(null);
        view.setBackground(bg);
        view.setOutlineProvider(roundedOutline(Math.max(view.getWidth(), view.getHeight())));
        view.setClipToOutline(true);
        view.setElevation(Math.max(view.getElevation(), 2f * density));
    }

    private static boolean applySlider(SeekBar slider, float density, boolean dark, int accent) {
        if (SAVED.containsKey(slider)) return true;
        int h = slider.getHeight();
        if (h > 0 && h < dp(density, 12)) return false;
        if (!slider.isEnabled() && slider.getThumb() == null) return false;
        SAVED.put(slider, new SavedStyle(Kind.GLASS_SLIDER, slider, null, null));
        slider.setSplitTrack(false);
        slider.setThumbTintList(null);
        slider.setProgressTintList(null);
        slider.setProgressBackgroundTintList(null);
        slider.setSecondaryProgressTintList(null);
        slider.setProgressDrawable(SpotifyGlassWidgets.sliderTrack(slider.getContext(), accent, dark));
        slider.setThumb(SpotifyGlassWidgets.sliderThumb(slider.getContext(), accent, dark));
        slider.setThumbOffset(0);
        return true;
    }

    private static void applySwitch(Switch toggle, boolean dark, int accent) {
        if (SAVED.containsKey(toggle)) return;
        SAVED.put(toggle, new SavedStyle(Kind.GLASS_SWITCH, toggle, null, null));
        toggle.setTrackTintList(null);
        toggle.setThumbTintList(null);
        toggle.setTrackDrawable(SpotifyGlassWidgets.switchTrack(toggle.getContext(), accent, dark));
        toggle.setThumbDrawable(SpotifyGlassWidgets.switchThumb(toggle.getContext(), accent, dark));
    }

    private static void applySwitchCompat(View toggle, boolean dark, int accent) {
        if (SAVED.containsKey(toggle)) return;
        SAVED.put(toggle, new SavedStyle(Kind.GLASS_SWITCH_COMPAT, toggle, null, null));
        invokeSetter(toggle, "setTrackTintList", ColorStateList.class, null);
        invokeSetter(toggle, "setThumbTintList", ColorStateList.class, null);
        invokeSetter(toggle, "setTrackDrawable", Drawable.class, SpotifyGlassWidgets.switchTrack(toggle.getContext(), accent, dark));
        invokeSetter(toggle, "setThumbDrawable", Drawable.class, SpotifyGlassWidgets.switchThumb(toggle.getContext(), accent, dark));
    }

    static boolean isSwitchCompat(View v) {
        return v instanceof CompoundButton && !(v instanceof Switch)
                && hasClassInHierarchy(v.getClass(), "androidx.appcompat.widget.SwitchCompat");
    }

    static boolean isMaterialButton(View v) {
        return v instanceof Button && hasClassInHierarchy(v.getClass(), "com.google.android.material.button.MaterialButton");
    }

    static boolean isMaterialChip(View v) {
        return hasClassInHierarchy(v.getClass(), "com.google.android.material.chip.Chip");
    }

    static boolean isPlayButtonView(View v) {
        return hasClassInHierarchy(v.getClass(), "com.spotify.encoreconsumermobile.elements.playbutton.PlayButtonView");
    }

    static boolean isLibraryChipBackground(View v) {
        return hasClassInHierarchy(v.getClass(), "com.spotify.yourlibrary.uiusecases.filterrow.chips.LibraryChipBackgroundView");
    }

    static boolean isCardView(View v) {
        return v != null && hasClassInHierarchy(v.getClass(), "androidx.cardview.widget.CardView");
    }

    static boolean isEncoreIconOrPillButton(View v) {
        if (v == null) return false;
        if (hasClassInHierarchy(v.getClass(), "com.spotify.legacyglue.widgetstate.StateListAnimatorImageButton")
                || hasClassInHierarchy(v.getClass(), "com.spotify.legacyglue.widgetstate.StateListAnimatorButton")) {
            return true;
        }
        String pkg = v.getClass().getName();
        return (v instanceof Button || v instanceof ImageButton)
                && (pkg.startsWith("com.spotify.encoreconsumermobile.")
                || pkg.startsWith("com.spotify.encoremobile.")
                || pkg.startsWith("com.spotify.prerelease.uiusecases.mutebutton."));
    }

    static boolean isGlassInputCandidate(View v, float density, int screenW) {
        return v instanceof EditText
                && v.getWidth() >= dp(density, 120) && v.getWidth() <= screenW * 0.96f
                && v.getHeight() >= dp(density, 32) && v.getHeight() <= dp(density, 64);
    }

    private static boolean hasClassInHierarchy(Class<?> cls, String target) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            if (target.equals(c.getName())) return true;
        }
        return false;
    }

    private static boolean hasOpaqueCardLikeFill(View v) {
        if (v == null) return false;
        if (isCardView(v)) {
            ColorStateList cbg = invokeCslGetter(v, "getCardBackgroundColor");
            if (cbg != null && Color.alpha(cbg.getDefaultColor()) >= 0x30) return true;
        }
        return isOpaqueCardBackground(v.getBackground()) || v.getBackgroundTintList() != null;
    }

    private static boolean isPureTransparent(Drawable d) {
        return d instanceof ColorDrawable && Color.alpha(((ColorDrawable) d).getColor()) == 0;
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

    static boolean isOpaqueCardBackground(Drawable drawable) {
        Integer color = extractDrawableColor(drawable);
        return color != null && Color.alpha(color) >= 0x50;
    }

    private static Integer extractViewColor(View view) {
        if (view == null) return null;
        ColorStateList tint = view.getBackgroundTintList();
        if (tint != null && Color.alpha(tint.getDefaultColor()) >= 20) return tint.getDefaultColor();
        return extractDrawableColor(view.getBackground());
    }

    static Integer extractDrawableColor(Drawable drawable) {
        if (drawable == null) return null;
        if (drawable instanceof ColorDrawable) return ((ColorDrawable) drawable).getColor();
        if (drawable instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) drawable;
            if (gd.getColor() != null) return gd.getColor().getDefaultColor();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                int[] colors = gd.getColors();
                if (colors != null && colors.length > 0) return colors[0];
            }
            return null;
        }
        if (drawable instanceof ShapeDrawable) return ((ShapeDrawable) drawable).getPaint().getColor();
        if (drawable instanceof InsetDrawable) return extractDrawableColor(((InsetDrawable) drawable).getDrawable());
        if (drawable instanceof StateListDrawable) return extractDrawableColor(drawable.getCurrent());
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
        if (drawable.getClass().getName().contains("MaterialShapeDrawable")) {
            try {
                Method m = drawable.getClass().getMethod("getFillColor");
                Object res = m.invoke(drawable);
                if (res instanceof ColorStateList) return ((ColorStateList) res).getDefaultColor();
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

    private static ViewOutlineProvider roundedOutline(float radiusPx) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w <= 0 || h <= 0) return;
                outline.setRoundRect(0, 0, w, h, Math.min(radiusPx, Math.min(w, h) * 0.5f));
            }
        };
    }

    private static String describeView(View v) {
        String id = "";
        if (v.getId() != View.NO_ID) {
            try { id = "#" + v.getResources().getResourceEntryName(v.getId()); } catch (Throwable ignored) {}
        }
        return v.getClass().getSimpleName() + id + " " + v.getWidth() + "x" + v.getHeight();
    }

    private static String dumpMiniTree(View v, int depth) {
        if (v == null || depth > 4) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(v.getClass().getSimpleName()).append(" ").append(v.getWidth()).append("x").append(v.getHeight());
        Drawable bg = v.getBackground();
        if (bg != null) sb.append(" bg=").append(bg.getClass().getSimpleName());
        ColorStateList tint = v.getBackgroundTintList();
        if (tint != null) sb.append(" tint=#").append(Integer.toHexString(tint.getDefaultColor()));
        if (isCardView(v)) {
            ColorStateList cbg = invokeCslGetter(v, "getCardBackgroundColor");
            if (cbg != null) sb.append(" cardBg=#").append(Integer.toHexString(cbg.getDefaultColor()));
        }
        if (v.getAlpha() < 0.99f) sb.append(" a=").append(v.getAlpha());
        sb.append('\n');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < Math.min(g.getChildCount(), 10); i++) {
                sb.append(dumpMiniTree(g.getChildAt(i), depth + 1));
            }
        }
        return sb.toString();
    }

    private static Drawable invokeDrawableGetter(View t, String name) {
        try { Object r = t.getClass().getMethod(name).invoke(t); return r instanceof Drawable ? (Drawable) r : null; }
        catch (Throwable ignored) { return null; }
    }

    private static ColorStateList invokeCslGetter(View t, String name) {
        try { Object r = t.getClass().getMethod(name).invoke(t); return r instanceof ColorStateList ? (ColorStateList) r : null; }
        catch (Throwable ignored) { return null; }
    }

    private static int invokeIntGetter(View t, String name) {
        try { Object r = t.getClass().getMethod(name).invoke(t); return r instanceof Integer ? (Integer) r : 0; }
        catch (Throwable ignored) { return 0; }
    }

    private static float invokeFloatGetter(View t, String name) {
        try { Object r = t.getClass().getMethod(name).invoke(t); return r instanceof Float ? (Float) r : 0f; }
        catch (Throwable ignored) { return 0f; }
    }

    private static void invokeSetter(View t, String name, Class<?> type, Object val) {
        try { t.getClass().getMethod(name, type).invoke(t, val); } catch (Throwable ignored) {}
    }

    private static void invokeIntSetter(View t, String name, int val) {
        try { t.getClass().getMethod(name, int.class).invoke(t, val); } catch (Throwable ignored) {}
    }

    private static void invokeFloatSetter(View t, String name, float val) {
        try { t.getClass().getMethod(name, float.class).invoke(t, val); } catch (Throwable ignored) {}
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity a, Bundle b) {}
        @Override public void onActivityStarted(Activity a) { attach(a); }
        @Override public void onActivityResumed(Activity a) { attach(a); }
        @Override public void onActivityPaused(Activity a) {}
        @Override public void onActivityStopped(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
        @Override public void onActivityDestroyed(Activity a) { detach(a); }
    }

    private static final class Watcher {
        private final WeakReference<Activity> activityRef;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::schedule;
        private final ViewTreeObserver.OnScrollChangedListener scrollListener = this::schedule;
        private final Runnable applyTask;
        private boolean scheduled;
        private boolean applying;
        private boolean stopped;

        Watcher(Activity activity) {
            this.activityRef = new WeakReference<>(activity);
            this.applyTask = () -> {
                scheduled = false;
                if (stopped || applying) return;
                Activity current = this.activityRef.get();
                if (current == null || current.isFinishing() || current.isDestroyed()) {
                    stop();
                    return;
                }
                applying = true;
                try {
                    styleActivity(current);
                } catch (Throwable error) {
                    Log.w(TAG, "Liquid Glass pass failed", error);
                    SpotifyGlassDiagnostics.recordError("chrome", error);
                } finally {
                    applying = false;
                }
            };
        }

        void start() {
            Activity a = activityRef.get();
            if (a == null) return;
            try {
                ViewTreeObserver vto = a.getWindow().getDecorView().getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.addOnGlobalLayoutListener(layoutListener);
                    vto.addOnScrollChangedListener(scrollListener);
                }
            } catch (Throwable ignored) {}
            applyNow();
        }

        void schedule() {
            if (stopped || scheduled || applying) return;
            scheduled = true;
            handler.postDelayed(applyTask, THROTTLE_MS);
        }

        void applyNow() {
            if (stopped || applying) return;
            handler.removeCallbacks(applyTask);
            scheduled = false;
            handler.post(applyTask);
        }

        void stop() {
            if (stopped) return;
            stopped = true;
            handler.removeCallbacks(applyTask);
            Activity a = activityRef.get();
            if (a == null) return;
            try {
                ViewTreeObserver vto = a.getWindow().getDecorView().getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnGlobalLayoutListener(layoutListener);
                    vto.removeOnScrollChangedListener(scrollListener);
                }
            } catch (Throwable ignored) {}
        }
    }
}
