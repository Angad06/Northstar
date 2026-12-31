package app.spicetify.extension.spotify.glass;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import app.southstar21.extension.shared.bar.BarIcon;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarSettings;
import app.southstar21.extension.shared.bar.BarTab;
import app.southstar21.extension.shared.bar.FloatingBar;
import app.spicetify.extension.spotify.settings.InstalledPatches;
import app.spicetify.extension.spotify.settings.PatchSettings;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Attaches southstar21's floating Liquid Glass / Material 3 Expressive navigation bar over
 * Spotify's main screen.
 * <p>
 * When Spotify's {@code navigation_bar} exposes Android child tab Views, they are mirrored live
 * via {@link SpotifyTabDiscovery}. When Spotify renders its bar inside a custom/obfuscated Compose
 * view with no child Android Views (e.g. {@code MainLayoutContentContainerView -> yg4} on 9.2.4.2644),
 * this controller falls back to a slot-mapped virtual bar that hides the stock bar visually and
 * forwards synthetic touch taps directly into the matching horizontal slot.
 */
public final class SpotifyFloatingBar {
    private static final String TAG = "SpicetifyGlass";
    private static final String[] NAV_ID_CANDIDATES = {
            "navigation_bar", "bottom_navigation", "bottom_nav_bar", "bottom_bar", "nav_bar", "tab_bar"
    };
    private static final int MIN_VIRTUAL_WIDTH_PX = 200;
    private static final int MIN_VIRTUAL_HEIGHT_PX = 36;
    private static final Map<Activity, Controller> ATTACHED = new WeakHashMap<>();
    private static final Map<Activity, PendingWatcher> PENDING = new WeakHashMap<>();
    private static boolean installed;

    private SpotifyFloatingBar() {}

    public static synchronized void install(Context context) {
        if (installed) return;
        Context appContext = context.getApplicationContext();
        if (!(appContext instanceof Application)) {
            SpotifyGlassDiagnostics.setState("Not installed: context is not an Application");
            return;
        }
        try {
            BarKit.init(appContext, SpotifyBarApp.INSTANCE);
            SpotifyGlassDefaults.seedIfNeeded(SpotifyBarApp.INSTANCE.settings(appContext));
            ((Application) appContext).registerActivityLifecycleCallbacks(new Lifecycle());
            installed = true;
            SpotifyGlassDiagnostics.setState("Installed, waiting for main activity");
        } catch (Throwable error) {
            SpotifyGlassDiagnostics.setState("Install failed");
            SpotifyGlassDiagnostics.recordError("install", error);
            Log.w(TAG, "Could not initialize Liquid Glass navigation bar", error);
        }
    }

    public static boolean enabled() {
        try {
            return BarSettings.ON.get();
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(boolean value) {
        BarSettings.ON.set(value);
        for (Controller controller : new ArrayList<>(ATTACHED.values())) {
            controller.updateEnabled(value);
        }
    }

    /** Re-runs bar discovery on the given activity (for diagnostics / settings). */
    public static void rescan(Activity activity) {
        if (activity == null) return;
        tryAttach(activity);
    }

    /** Computes the horizontal tap center X/Y for slot {@code index} out of {@code count}, RTL-aware. */
    static float[] slotCenter(int width, int height, int index, int count, boolean rtl) {
        int safeCount = Math.max(1, count);
        int slot = Math.max(0, Math.min(safeCount - 1, rtl ? (safeCount - 1 - index) : index));
        return new float[]{
                width * ((slot + 0.5f) / safeCount),
                height * 0.5f
        };
    }

    /** Returns the inner full-size child (such as Spotify's {@code yg4}) if present, else {@code navBar}. */
    static View resolveTouchTarget(View navBar) {
        if (navBar instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) navBar;
            if (group.getChildCount() == 1) {
                View child = group.getChildAt(0);
                if (child.getVisibility() == View.VISIBLE && child.getWidth() > 0 && child.getHeight() > 0) {
                    return child;
                }
            }
        }
        return navBar;
    }

    /** Dispatches a realistic ACTION_DOWN + ACTION_UP pair into a virtual tab slot. */
    static boolean dispatchSlotTap(View navBar, int index, int count) {
        if (navBar == null || count <= 0) return false;
        View target = resolveTouchTarget(navBar);
        int w = target.getWidth();
        int h = target.getHeight();
        if (w <= 0 || h <= 0) return false;
        boolean rtl = target.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float[] center = slotCenter(w, h, index, count, rtl);
        long downTime = SystemClock.uptimeMillis();

        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, center[0], center[1], 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(down);
        down.recycle();

        target.postDelayed(() -> {
            long upTime = SystemClock.uptimeMillis();
            MotionEvent up = MotionEvent.obtain(downTime, Math.max(downTime + 16L, upTime),
                    MotionEvent.ACTION_UP, center[0], center[1], 0);
            up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            target.dispatchTouchEvent(up);
            up.recycle();
        }, 16L);
        return true;
    }

    private static boolean isSpotifyMain(Activity activity) {
        return activity.getClass().getName().endsWith("SpotifyMainActivity");
    }

    private static void tryAttach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        SpotifyGlassDiagnostics.setActivity(activity.getClass().getName());
        if (!enabled()) {
            SpotifyGlassDiagnostics.setState("Disabled in settings");
            return;
        }
        Controller existing = ATTACHED.get(activity);
        if (existing != null) {
            existing.sync();
            return;
        }
        try {
            View mainContent = findByName(activity, "main_content");
            FoundView nav = findNavBar(activity);
            View content = activity.findViewById(android.R.id.content);
            SpotifyGlassDiagnostics.setMainContent(mainContent, "main_content");
            SpotifyGlassDiagnostics.setNavBar(nav == null ? null : nav.view, nav == null ? "none" : nav.idName);
            boolean hostEligible = mainContent != null || isSpotifyMain(activity);
            if (!hostEligible || nav == null || !(content instanceof FrameLayout)) {
                SpotifyGlassDiagnostics.setState("Waiting for Spotify views (navigation_bar)");
                watchUntilReady(activity);
                return;
            }
            stopWatching(activity);
            Controller controller = new Controller(activity, (FrameLayout) content, nav.view, nav.idName);
            ATTACHED.put(activity, controller);
            controller.start();
        } catch (Throwable error) {
            SpotifyGlassDiagnostics.setState("Attach failed");
            SpotifyGlassDiagnostics.recordError("tryAttach", error);
            Log.w(TAG, "Could not attach floating bar to " + activity.getClass().getName(), error);
        }
    }

    private static void watchUntilReady(Activity activity) {
        if (PENDING.containsKey(activity)) return;
        View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (decor == null) return;
        PendingWatcher watcher = new PendingWatcher(activity, decor);
        PENDING.put(activity, watcher);
        decor.getViewTreeObserver().addOnGlobalLayoutListener(watcher);
    }

    private static void stopWatching(Activity activity) {
        PendingWatcher watcher = PENDING.remove(activity);
        if (watcher != null) watcher.detach();
    }

    private static void detach(Activity activity) {
        stopWatching(activity);
        Controller controller = ATTACHED.remove(activity);
        if (controller != null) controller.stop();
    }

    private static FoundView findNavBar(Activity activity) {
        for (String name : NAV_ID_CANDIDATES) {
            View view = findByName(activity, name);
            if (view != null) return new FoundView(name, view);
        }
        return null;
    }

    @SuppressLint("DiscouragedApi")
    private static View findByName(Activity activity, String idName) {
        int id = activity.getResources().getIdentifier(idName, "id", activity.getPackageName());
        return id == 0 ? null : activity.getWindow().getDecorView().findViewById(id);
    }

    private static final class FoundView {
        final String idName;
        final View view;

        FoundView(String idName, View view) {
            this.idName = idName;
            this.view = view;
        }
    }

    private static final class PendingWatcher implements ViewTreeObserver.OnGlobalLayoutListener {
        private final WeakReference<Activity> activityRef;
        private final View decor;
        private int attempts;

        PendingWatcher(Activity activity, View decor) {
            this.activityRef = new WeakReference<>(activity);
            this.decor = decor;
        }

        @Override
        public void onGlobalLayout() {
            Activity activity = activityRef.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed() || attempts++ > 60) {
                if (activity != null) PENDING.remove(activity);
                detach();
                return;
            }
            boolean hostReady = findByName(activity, "main_content") != null || isSpotifyMain(activity);
            if (hostReady && findNavBar(activity) != null) {
                PENDING.remove(activity);
                detach();
                tryAttach(activity);
            }
        }

        void detach() {
            try {
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
            } catch (Throwable ignored) {}
        }
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity activity, Bundle state) {}

        @Override
        public void onActivityStarted(Activity activity) {
            tryAttach(activity);
        }

        @Override
        public void onActivityResumed(Activity activity) {
            tryAttach(activity);
        }

        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

        @Override
        public void onActivityDestroyed(Activity activity) {
            detach(activity);
        }
    }

    private static final class Controller implements FloatingBar.Listener {
        private final WeakReference<Activity> activityRef;
        private final FrameLayout host;
        private final View decorView;
        private View navBar;
        private String navIdName;
        private FloatingBar floatingBar;
        private final Map<String, SpotifyTabDiscovery.DiscoveredTab> tabMap = new HashMap<>();
        private final Map<String, BarIcon> iconCache = new HashMap<>();
        private List<BarTab> virtualTabs = new ArrayList<>();
        private boolean virtualMode;
        private String virtualSelectedId = "home";
        private final Rect visibleFrame = new Rect();
        private String lastSignature = "";
        private int lastReservedPx;
        private boolean stopped;
        private int originalNavA11y;
        private float originalNavAlpha = 1f;
        private View liftedMiniPlayer;

        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::syncSafe;

        Controller(Activity activity, FrameLayout host, View navBar, String navIdName) {
            this.activityRef = new WeakReference<>(activity);
            this.host = host;
            this.decorView = activity.getWindow().getDecorView();
            this.navBar = navBar;
            this.navIdName = navIdName;
            this.originalNavA11y = navBar.getImportantForAccessibility();
            this.originalNavAlpha = navBar.getAlpha();
        }

        void start() {
            SpotifyGlassDiagnostics.clearError();
            floatingBar = FloatingBar.attach(host, this);
            SpotifyGlassDiagnostics.setState("Attached, awaiting layout/tabs");
            decorView.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
            host.post(this::syncSafe);
        }

        void updateEnabled(boolean on) {
            if (!on) {
                SpotifyGlassDiagnostics.setState("Disabled by user");
                stop();
                Activity activity = activityRef.get();
                if (activity != null) ATTACHED.remove(activity);
            }
        }

        void stop() {
            if (stopped) return;
            stopped = true;
            try {
                if (decorView.getViewTreeObserver().isAlive()) {
                    decorView.getViewTreeObserver().removeOnGlobalLayoutListener(layoutListener);
                }
            } catch (Throwable ignored) {}
            if (floatingBar != null) {
                try {
                    floatingBar.detach();
                } catch (Throwable ignored) {}
                floatingBar = null;
            }
            restoreStockViews();
        }

        private void restoreStockViews() {
            if (navBar != null) {
                navBar.setAlpha(originalNavAlpha);
                navBar.setImportantForAccessibility(originalNavA11y);
            }
            if (liftedMiniPlayer != null) {
                liftedMiniPlayer.setTranslationY(0f);
                liftedMiniPlayer = null;
            }
        }

        private void syncSafe() {
            if (stopped || floatingBar == null) return;
            try {
                sync();
            } catch (Throwable error) {
                SpotifyGlassDiagnostics.setState("Sync failed; restored stock bar");
                SpotifyGlassDiagnostics.recordError("sync", error);
                Log.w(TAG, "Floating bar sync failed; restoring stock navigation bar", error);
                stop();
                Activity activity = activityRef.get();
                if (activity != null) ATTACHED.remove(activity);
            }
        }

        void sync() {
            if (stopped || floatingBar == null) return;
            Activity activity = activityRef.get();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                stop();
                return;
            }
            FoundView current = findNavBar(activity);
            if (current == null) {
                SpotifyGlassDiagnostics.setNavBar(null, "none");
                SpotifyGlassDiagnostics.setState("Hidden: navigation bar not in view tree");
                floatingBar.setHidden(true);
                restoreMiniPlayerOffset();
                return;
            }
            if (current.view != navBar) {
                if (navBar != null) {
                    navBar.setAlpha(originalNavAlpha);
                    navBar.setImportantForAccessibility(originalNavA11y);
                }
                navBar = current.view;
                navIdName = current.idName;
                originalNavA11y = navBar.getImportantForAccessibility();
                originalNavAlpha = navBar.getAlpha();
                lastSignature = "";
                iconCache.clear();
            }
            SpotifyGlassDiagnostics.setNavBar(navBar, navIdName);

            boolean keyboardOpen = isKeyboardOpen();
            boolean stockVisible = navBar.getVisibility() == View.VISIBLE && navBar.getHeight() > 0 && navBar.isShown();
            if (keyboardOpen || !stockVisible) {
                SpotifyGlassDiagnostics.setState(keyboardOpen ? "Hidden: keyboard open" : "Hidden: stock bar not shown");
                floatingBar.setHidden(true);
                restoreMiniPlayerOffset();
                return;
            }

            List<SpotifyTabDiscovery.DiscoveredTab> discovered = SpotifyTabDiscovery.discover(navBar);
            SpotifyGlassDiagnostics.setTabs(discovered);
            if (!discovered.isEmpty()) {
                applyViewTabs(activity, discovered);
                return;
            }

            // Fallback for custom/obfuscated Compose navigation bars (e.g. MainLayoutContentContainerView -> yg4)
            // that render tabs on canvas with 0 Android child Views.
            if (navBar.getWidth() >= MIN_VIRTUAL_WIDTH_PX && navBar.getHeight() >= MIN_VIRTUAL_HEIGHT_PX) {
                applyVirtualSlotBar(activity);
                return;
            }

            SpotifyGlassDiagnostics.setState("Hidden: waiting for navigation_bar size");
            floatingBar.setHidden(true);
            navBar.setAlpha(originalNavAlpha);
            navBar.setImportantForAccessibility(originalNavA11y);
            restoreMiniPlayerOffset();
        }

        private void applyViewTabs(Activity activity, List<SpotifyTabDiscovery.DiscoveredTab> discovered) {
            virtualMode = false;
            navBar.setAlpha(0f);
            navBar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

            StringBuilder sig = new StringBuilder("view:");
            String selectedId = null;
            tabMap.clear();
            List<BarTab> barTabs = new ArrayList<>(discovered.size());
            for (SpotifyTabDiscovery.DiscoveredTab item : discovered) {
                tabMap.put(item.id, item);
                BarIcon icon = iconCache.get(item.id);
                if (icon == null && item.iconView != null) {
                    icon = BarIcon.live(item.iconView, false);
                    iconCache.put(item.id, icon);
                }
                BarTab tab = new BarTab(item.id, item.label, icon);
                if (item.hasBadge) tab = tab.badge(BarTab.DOT);
                if (!item.opens) tab = tab.button();
                barTabs.add(tab);
                if (item.selected && item.opens) selectedId = item.id;
                sig.append(item.id).append('|')
                        .append(item.label).append('|')
                        .append(item.hasBadge).append('|')
                        .append(item.opens).append(';');
            }

            String nextSig = sig.toString();
            if (!nextSig.equals(lastSignature)) {
                lastSignature = nextSig;
                floatingBar.setTabs(barTabs);
            }
            floatingBar.setHidden(false);
            if (selectedId != null) floatingBar.select(selectedId);
            positionMiniPlayer(activity, lastReservedPx);
            SpotifyGlassDiagnostics.setState("Active — view mode (" + barTabs.size() + " tabs)");
        }

        private void applyVirtualSlotBar(Activity activity) {
            virtualMode = true;
            boolean premiumVisible = !(InstalledPatches.hidePremiumTab() && PatchSettings.hidePremiumTabEnabled());
            String nextSig = "virtual:" + premiumVisible;
            if (!nextSig.equals(lastSignature)) {
                lastSignature = nextSig;
                virtualTabs = SpotifyBarApp.spotifyTabs(activity, premiumVisible);
                floatingBar.setTabs(virtualTabs);
            }
            navBar.setAlpha(0f);
            navBar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            floatingBar.setHidden(false);
            floatingBar.select(virtualSelectedId);
            positionMiniPlayer(activity, lastReservedPx);
            View target = resolveTouchTarget(navBar);
            SpotifyGlassDiagnostics.setState("Active — virtual slot bar (" + virtualTabs.size()
                    + " tabs, target=" + target.getClass().getSimpleName() + ")");
        }

        private boolean isKeyboardOpen() {
            decorView.getWindowVisibleDisplayFrame(visibleFrame);
            int totalHeight = decorView.getHeight();
            if (totalHeight <= 0) return false;
            int occluded = totalHeight - visibleFrame.bottom;
            return occluded > totalHeight * 0.18f;
        }

        private void positionMiniPlayer(Activity activity, int reservedPx) {
            View mini = findByName(activity, "now_playing_view_container");
            if (mini == null || navBar == null) return;
            if (reservedPx <= 0 || !mini.isShown()) {
                mini.setTranslationY(0f);
                return;
            }
            int extra = Math.max(0, reservedPx - navBar.getHeight());
            mini.setTranslationY(-extra);
            liftedMiniPlayer = mini;
        }

        private void restoreMiniPlayerOffset() {
            if (liftedMiniPlayer != null) {
                liftedMiniPlayer.setTranslationY(0f);
            }
        }

        @Override
        public void onTab(BarTab tab) {
            if (virtualMode) {
                int index = indexOfVirtual(tab.id);
                if (index >= 0) {
                    if (tab.opens) virtualSelectedId = tab.id;
                    dispatchSlotTap(navBar, index, virtualTabs.size());
                    if (tab.opens && floatingBar != null) floatingBar.select(tab.id);
                }
                return;
            }
            SpotifyTabDiscovery.DiscoveredTab target = tabMap.get(tab.id);
            if (target != null && target.clickTarget != null) {
                target.clickTarget.performClick();
                if (tab.opens && floatingBar != null) floatingBar.select(tab.id);
            }
        }

        @Override
        public void onReselect(BarTab tab) {
            onTab(tab);
        }

        @Override
        public boolean onHold(BarTab tab) {
            if (virtualMode) return false;
            SpotifyTabDiscovery.DiscoveredTab target = tabMap.get(tab.id);
            return target != null && target.clickTarget != null && target.clickTarget.performLongClick();
        }

        private int indexOfVirtual(String id) {
            for (int i = 0; i < virtualTabs.size(); i++) {
                if (virtualTabs.get(i).id.equals(id)) return i;
            }
            return -1;
        }

        @Override
        public void onReserve(int px, boolean floating) {
            lastReservedPx = px;
            Activity activity = activityRef.get();
            if (activity != null) positionMiniPlayer(activity, px);
        }

        @Override
        public void onStopped() {
            SpotifyGlassDiagnostics.setState("Stopped by FloatingBar error guard");
            stop();
            Activity activity = activityRef.get();
            if (activity != null) ATTACHED.remove(activity);
        }
    }
}
