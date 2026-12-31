package app.spicetify.extension.spotify.glass;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import app.southstar21.extension.shared.bar.BarIcon;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarSettings;
import app.southstar21.extension.shared.bar.BarTab;
import app.southstar21.extension.shared.bar.FloatingBar;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Attaches southstar21's floating Liquid Glass / Material 3 Expressive navigation bar over
 * Spotify's main screen while delegating clicks and live icon rendering to Spotify's stock
 * {@code navigation_bar} view hierarchy.
 */
public final class SpotifyFloatingBar {
    private static final String TAG = "SpicetifyGlass";
    private static final Map<Activity, Controller> ATTACHED = new WeakHashMap<>();
    private static boolean installed;

    private SpotifyFloatingBar() {}

    public static synchronized void install(Context context) {
        if (installed) return;
        Context appContext = context.getApplicationContext();
        if (!(appContext instanceof Application)) return;
        try {
            BarKit.init(appContext, SpotifyBarApp.INSTANCE);
            SpotifyGlassDefaults.seedIfNeeded(SpotifyBarApp.INSTANCE.settings(appContext));
            ((Application) appContext).registerActivityLifecycleCallbacks(new Lifecycle());
            installed = true;
        } catch (Throwable error) {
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

    private static void tryAttach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!enabled()) return;
        Controller existing = ATTACHED.get(activity);
        if (existing != null) {
            existing.sync();
            return;
        }
        try {
            View mainContent = findByName(activity, "main_content");
            View navBar = findByName(activity, "navigation_bar");
            View content = activity.findViewById(android.R.id.content);
            if (mainContent == null || navBar == null || !(content instanceof FrameLayout)) return;
            Controller controller = new Controller(activity, (FrameLayout) content, navBar);
            ATTACHED.put(activity, controller);
            controller.start();
        } catch (Throwable error) {
            Log.w(TAG, "Could not attach floating bar to " + activity.getClass().getName(), error);
        }
    }

    private static void detach(Activity activity) {
        Controller controller = ATTACHED.remove(activity);
        if (controller != null) controller.stop();
    }

    @SuppressLint("DiscouragedApi")
    private static View findByName(Activity activity, String idName) {
        int id = activity.getResources().getIdentifier(idName, "id", activity.getPackageName());
        return id == 0 ? null : activity.getWindow().getDecorView().findViewById(id);
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityCreated(Activity activity, Bundle state) {}
        @Override public void onActivityStarted(Activity activity) {}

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
        private FloatingBar floatingBar;
        private final Map<String, SpotifyTabDiscovery.DiscoveredTab> tabMap = new HashMap<>();
        private final Map<String, BarIcon> iconCache = new HashMap<>();
        private final Rect visibleFrame = new Rect();
        private String lastSignature = "";
        private int lastReservedPx;
        private boolean stopped;
        private int originalNavA11y;
        private float originalNavAlpha = 1f;
        private View liftedMiniPlayer;

        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::syncSafe;

        Controller(Activity activity, FrameLayout host, View navBar) {
            this.activityRef = new WeakReference<>(activity);
            this.host = host;
            this.decorView = activity.getWindow().getDecorView();
            this.navBar = navBar;
            this.originalNavA11y = navBar.getImportantForAccessibility();
            this.originalNavAlpha = navBar.getAlpha();
        }

        void start() {
            floatingBar = FloatingBar.attach(host, this);
            decorView.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
            host.post(this::syncSafe);
        }

        void updateEnabled(boolean on) {
            if (!on) {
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
            // Refresh navBar reference in case Spotify recreated its main view tree.
            View currentNav = findByName(activity, "navigation_bar");
            if (currentNav == null) {
                floatingBar.setHidden(true);
                restoreMiniPlayerOffset();
                return;
            }
            if (currentNav != navBar) {
                if (navBar != null) {
                    navBar.setAlpha(originalNavAlpha);
                    navBar.setImportantForAccessibility(originalNavA11y);
                }
                navBar = currentNav;
                originalNavA11y = navBar.getImportantForAccessibility();
                originalNavAlpha = navBar.getAlpha();
                lastSignature = "";
                iconCache.clear();
            }

            boolean keyboardOpen = isKeyboardOpen();
            boolean stockVisible = navBar.getVisibility() == View.VISIBLE && navBar.getHeight() > 0 && navBar.isShown();
            if (keyboardOpen || !stockVisible) {
                floatingBar.setHidden(true);
                restoreMiniPlayerOffset();
                return;
            }

            List<SpotifyTabDiscovery.DiscoveredTab> discovered = SpotifyTabDiscovery.discover(navBar);
            if (discovered.isEmpty()) {
                // Leave Spotify's stock bar untouched until valid tabs are laid out.
                floatingBar.setHidden(true);
                navBar.setAlpha(originalNavAlpha);
                navBar.setImportantForAccessibility(originalNavA11y);
                restoreMiniPlayerOffset();
                return;
            }

            // Keep Spotify's bar VISIBLE at alpha 0 so live icons continue receiving updates and
            // Spotify's own layout/click handlers remain active.
            navBar.setAlpha(0f);
            navBar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

            StringBuilder sig = new StringBuilder();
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
            // Shift the mini player upward only by the extra space our floating bar needs beyond
            // Spotify's stock navigation_bar height.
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
            SpotifyTabDiscovery.DiscoveredTab target = tabMap.get(tab.id);
            return target != null && target.clickTarget != null && target.clickTarget.performLongClick();
        }

        @Override
        public void onReserve(int px, boolean floating) {
            lastReservedPx = px;
            Activity activity = activityRef.get();
            if (activity != null) positionMiniPlayer(activity, px);
        }

        @Override
        public void onStopped() {
            stop();
            Activity activity = activityRef.get();
            if (activity != null) ATTACHED.remove(activity);
        }
    }
}
