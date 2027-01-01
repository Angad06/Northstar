package app.spicetify.extension.spotify.settings;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.spicetify.extension.spotify.extensions.AdaptivePlayback;
import app.spicetify.extension.spotify.extensions.Extensions;
import app.spicetify.extension.spotify.glass.GlassSettings;
import java.util.ArrayList;
import java.util.List;

/**
 * One Spicetify settings page, shown as a full-screen dialog over Spotify's activity.
 * <p>
 * A root mount install keeps Spotify's stock manifest, so an activity the patch adds never exists
 * there, and starting one threw {@code ActivityNotFoundException}. Pages stack the way activities
 * did: Back closes the top one, and the open pages come back when Spotify recreates its activity,
 * for example on rotation. Each page is a Material-themed context for its views, because Spotify's
 * own theme restyles framework widgets.
 */
public final class SpicetifySettingsScreen extends ContextThemeWrapper {
    public static final String PAGE_ADS = "ads";
    public static final String PAGE_HOME = "home";
    public static final String PAGE_PLAYBACK = "playback";
    public static final String PAGE_SHARING = "sharing";
    public static final String PAGE_APPEARANCE = "appearance";
    public static final String PAGE_GLASS = "glass";
    public static final String PAGE_SPICY_EX = "spicy_ex";
    public static final String PAGE_SERVER = "server";
    public static final String PAGE_MARKETPLACE = "marketplace";
    /** The Marketplace, opened on its Extensions tab. */
    public static final String PAGE_EXTENSIONS = "extensions";
    /** The extensions that are on, and the way to the Marketplace. */
    public static final String PAGE_INSTALLED = "installed";
    private static final String OPEN_PAGES = "app.spicetify.extension.spotify.settings.pages";
    private static final List<SpicetifySettingsScreen> shown = new ArrayList<>();
    private static Application tracked;

    private final Activity activity;
    private final String page;
    private final Dialog dialog;
    private final LinearLayout content;
    /** This is the root page, which a null or unknown page opens. */
    private boolean root;
    private View restartBar;

    public static void open(Activity activity) {
        open(activity, null);
    }

    /** Shows a page above the open ones; a null or unknown page is the root. */
    public static void open(Activity activity, String page) {
        // Showing a dialog on a finishing activity throws, which would crash Spotify.
        if (activity.isFinishing() || activity.isDestroyed()) return;
        track(activity.getApplication());
        SpicetifySettingsScreen screen = new SpicetifySettingsScreen(activity, page);
        screen.dialog.show();
        shown.add(screen);
    }

    private SpicetifySettingsScreen(Activity activity, String page) {
        super(activity, android.R.style.Theme_Material_NoActionBar);
        this.activity = activity;
        this.page = page;
        dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
        content = SpotifyStyle.column(this);
        String title;
        if (PAGE_ADS.equals(page)) {
            title = "Ads";
            buildAds(content);
        } else if (PAGE_HOME.equals(page)) {
            title = "Home and navigation";
            buildHome(content);
        } else if (PAGE_PLAYBACK.equals(page)) {
            title = "Playback";
            buildPlayback(content);
        } else if (PAGE_SHARING.equals(page)) {
            title = "Sharing";
            buildSharing(content);
        } else if (PAGE_APPEARANCE.equals(page)) {
            title = "Appearance";
            buildAppearance(content);
        } else if (PAGE_GLASS.equals(page)) {
            title = "Liquid Glass bar";
            buildGlass(content);
        } else if (PAGE_SPICY_EX.equals(page)) {
            title = "Spicy EX lyrics";
            buildSpicyEx(content);
        } else if (PAGE_SERVER.equals(page)) {
            title = "Server files";
            buildServer(content);
        } else if (PAGE_INSTALLED.equals(page)) {
            title = "Extensions";
            ExtensionSettings.build(this, content);
        } else if (PAGE_MARKETPLACE.equals(page) || PAGE_EXTENSIONS.equals(page)) {
            title = "Spicetify Marketplace";
            buildMarketplace(content);
        } else {
            title = "Spicetify";
            root = true;
            buildRoot(content);
        }
        dialog.setTitle(title);
        restartBar = SpotifyStyle.restartBar(this, view -> SpotifyRestart.restart(this));
        // The Marketplace's list scrolls on its own.
        dialog.setContentView(SpotifyStyle.screen(dialog, title, content, restartBar,
                !PAGE_MARKETPLACE.equals(page) && !PAGE_EXTENSIONS.equals(page)));
        refreshRestartBar();
        dialog.setOnDismissListener(closed -> {
            shown.remove(this);
            // The page below shows again; refresh it as the activity did when it resumed.
            for (SpicetifySettingsScreen below : shown) below.refresh();
        });
    }

    /** Keeps the open pages when Spotify recreates its activity, for example on rotation. */
    private static void track(Application application) {
        if (tracked == application) return;
        tracked = application;
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle state) {
                ArrayList<String> pages = state == null ? null : state.getStringArrayList(OPEN_PAGES);
                // Reopen them once Spotify has finished creating the new activity.
                if (pages != null) new Handler(Looper.getMainLooper()).post(() -> {
                    for (String page : pages) open(activity, page);
                });
            }

            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {
                ArrayList<String> pages = new ArrayList<>();
                for (SpicetifySettingsScreen screen : shown) if (screen.activity == activity) pages.add(screen.page);
                if (!pages.isEmpty()) state.putStringArrayList(OPEN_PAGES, pages);
            }

            @Override public void onActivityDestroyed(Activity activity) {
                // Close its pages before its windows go, so none of them leaks.
                for (SpicetifySettingsScreen screen : new ArrayList<>(shown)) {
                    if (screen.activity != activity) continue;
                    shown.remove(screen);
                    screen.dialog.dismiss();
                }
            }

            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
        });
    }

    /** Shows the restart bar while a setting read at startup is waiting for Spotify to restart. */
    void refreshRestartBar() {
        if (restartBar != null) restartBar.setVisibility(PatchSettings.restartRequired() ? View.VISIBLE : View.GONE);
    }

    /**
     * The restart bar, on Appearance the theme in use, which the Marketplace above it can change, and
     * on the root and Extensions pages the extensions that are on, which the Marketplace and their sheets can change.
     */
    void refresh() {
        refreshRestartBar();
        if (PAGE_APPEARANCE.equals(page)) {
            content.removeAllViews();
            buildAppearance(content);
        } else if (PAGE_GLASS.equals(page)) {
            content.removeAllViews();
            buildGlass(content);
        } else if (PAGE_PLAYBACK.equals(page)) {
            content.removeAllViews();
            buildPlayback(content);
        } else if (PAGE_INSTALLED.equals(page)) {
            content.removeAllViews();
            ExtensionSettings.build(this, content);
        } else if (root) {
            content.removeAllViews();
            buildRoot(content);
        }
    }

    /** Opens another page above this one. */
    void openPage(String page) {
        open(activity, page);
    }

    private void buildRoot(LinearLayout content) {
        content.setPadding(0, SpotifyStyle.dp(this, 8), 0, 0);
        boolean any = false;
        List<String> ads = new ArrayList<>();
        if (InstalledPatches.hideBrandAds()) ads.add("Home and Browse");
        if (InstalledPatches.hidePlayerAdCards()) ads.add("Now Playing");
        any |= category(content, "encore_icon_ad_free_24", "Ads", ads, PAGE_ADS);
        List<String> home = new ArrayList<>();
        if (InstalledPatches.hidePremiumTab()) home.add("Premium tab");
        if (InstalledPatches.homePins()) home.add("Home shortcuts");
        any |= category(content, "encore_icon_home_24", "Home and navigation", home, PAGE_HOME);
        any |= category(content, "encore_icon_play_24", "Playback",
                InstalledPatches.adaptivePlayback() ? List.of("Adaptive playback") : List.of(), PAGE_PLAYBACK);
        any |= category(content, "encore_icon_share_android_24", "Sharing",
                InstalledPatches.cleanSharing() ? List.of("Clean sharing links") : List.of(), PAGE_SHARING);
        any |= category(content, "encore_icon_edit_24", "Appearance",
                InstalledPatches.themeColors() ? List.of("Theme colors") : List.of(), PAGE_APPEARANCE);
        any |= category(content, "encore_icon_enhance_24", "Liquid Glass bar",
                InstalledPatches.liquidGlassNavBar() ? List.of("Liquid Glass", "Material 3 Expressive", "Garage") : List.of(),
                PAGE_GLASS);
        any |= category(content, "encore_icon_lyrics_24", "Spicy EX lyrics",
                InstalledPatches.spicyEx() ? List.of("Player cards", "Animations", "Shaders", "Translation", "AI") : List.of(),
                PAGE_SPICY_EX);
        any |= category(content, "encore_icon_folder_24", "Server files",
                InstalledPatches.serverFiles() ? List.of("WebDAV", "Jellyfin") : List.of(), PAGE_SERVER);
        if (InstalledPatches.extensions()) {
            int on = Extensions.enabled(this).size();
            any |= category(content, "encore_icon_plus_alt_24", "Extensions",
                    List.of(on == 0 ? "Turn them on in the Marketplace" : on + " on"), PAGE_INSTALLED);
        }
        if (!any) {
            TextView empty = SpotifyStyle.body(this, "No configurable Spicetify patches are installed.");
            empty.setPadding(SpotifyStyle.dp(this, 16), SpotifyStyle.dp(this, 16), SpotifyStyle.dp(this, 16), 0);
            content.addView(empty);
        }
    }

    private boolean category(LinearLayout content, String icon, String title, List<String> items, String page) {
        if (items.isEmpty()) return false;
        SpotifyStyle.categoryRow(content, icon, title, TextUtils.join(" \u2022 ", items),
                view -> open(activity, page));
        return true;
    }

    private void buildAds(LinearLayout content) {
        if (InstalledPatches.hideBrandAds()) {
            SpotifyStyle.toggleRow(content, "Hide Home and Browse ads",
                    "Hide image and video brand-ad sections on Home and Browse. Audio ads and upgrade prompts are unchanged.",
                    PatchSettings.hideBrandAdsEnabled(), (button, enabled) -> {
                        PatchSettings.setHideBrandAdsEnabled(enabled);
                        refreshRestartBar();
                    });
        }
        if (InstalledPatches.hidePlayerAdCards()) {
            SpotifyStyle.toggleRow(content, "Hide player ad cards",
                    "Hide brand-ad cards and ads that replace the cover art in Now Playing. Audio ads are unchanged.",
                    PatchSettings.hidePlayerAdCardsEnabled(), (button, enabled) -> {
                        PatchSettings.setHidePlayerAdCardsEnabled(enabled);
                        refreshRestartBar();
                    });
        }
    }

    private void buildHome(LinearLayout content) {
        if (InstalledPatches.hidePremiumTab()) {
            SpotifyStyle.toggleRow(content, "Hide Premium tab",
                    "Hide the Premium tab in navigation. Your subscription and other ads are unchanged.",
                    PatchSettings.hidePremiumTabEnabled(), (button, enabled) -> {
                        PatchSettings.setHidePremiumTabEnabled(enabled);
                        refreshRestartBar();
                    });
        }
        if (InstalledPatches.homePins()) HomePinsSettings.build(this, content);
    }

    private void buildPlayback(LinearLayout content) {
        if (!InstalledPatches.adaptivePlayback()) return;
        SpotifyStyle.toggleRow(content, "Adaptive playback",
                "Pause Spotify when media volume drops to 0 (or is muted) and resume when you raise it back up. "
                        + "Changes apply immediately.",
                AdaptivePlayback.isEnabled(this),
                (button, enabled) -> {
                    AdaptivePlayback.setEnabled(this, enabled);
                    refresh();
                });
        TextView status = SpotifyStyle.body(this, "Status: " + AdaptivePlayback.status());
        int pad = SpotifyStyle.dp(this, 16);
        status.setPadding(pad, SpotifyStyle.dp(this, 4), pad, pad);
        content.addView(status);
    }

    private void buildSharing(LinearLayout content) {
        if (InstalledPatches.cleanSharing()) {
            SpotifyStyle.toggleRow(content, "Clean sharing links",
                    "Remove tracking parameters from Spotify links you share. "
                            + "Timestamps and playback context are preserved. Changes apply immediately.",
                    PatchSettings.cleanSharingEnabled(), (button, enabled) -> PatchSettings.setCleanSharingEnabled(enabled));
        }
    }

    private void buildAppearance(LinearLayout content) {
        if (InstalledPatches.themeColors()) ThemeSettings.build(this, content);
    }

    private void buildGlass(LinearLayout content) {
        if (InstalledPatches.liquidGlassNavBar()) GlassSettings.build(activity, content, this::refresh);
    }

    private void buildSpicyEx(LinearLayout content) {
        if (!InstalledPatches.spicyEx()) return;
        content.setPadding(0, SpotifyStyle.dp(this, 8), 0, 0);
        SpotifyStyle.categoryRow(content, "encore_icon_lyrics_24", "Open Spicy EX settings",
                "Player cards, animations, fonts, AGSL shaders, sources, readings, translation, AI & share cards",
                view -> app.spicetify.extension.spotify.extensions.SpicyExBridge.openSettings(activity));
        SpotifyStyle.categoryRow(content, "encore_icon_play_24", "Open fullscreen synced lyrics",
                "Launch the animated Spicy EX lyrics screen for the currently playing track",
                view -> {
                    dialog.dismiss();
                    app.spicetify.extension.spotify.extensions.SpicyExBridge.openLyrics(activity);
                });
        String diagnostics = app.spicetify.extension.spotify.extensions.SpicyExBridge.diagnostics(this);
        String lastCrash = app.spicetify.extension.spotify.extensions.SpicyExBridge.lastCrash(this);
        String diagSubtitle = lastCrash.isEmpty()
                ? "Copy device info and last launch steps for debugging"
                : lastCrash.split("\n")[0] + " — tap to copy full trace";
        SpotifyStyle.actionRow(content, "Copy diagnostics", diagSubtitle,
                view -> {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        String payload = diagnostics.isEmpty() ? "(no Spicy EX diagnostics recorded)" : diagnostics;
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Spicy EX diagnostics", payload));
                    }
                    android.widget.Toast.makeText(this, "Copied Spicy EX diagnostics",
                            android.widget.Toast.LENGTH_SHORT).show();
                });
        if (!lastCrash.isEmpty() || diagnostics.contains("click:") || diagnostics.contains("launch:")) {
            SpotifyStyle.actionRow(content, "Clear diagnostics",
                    "Remove the saved Spicy EX steps and error trace",
                    view -> {
                        app.spicetify.extension.spotify.extensions.SpicyExBridge.clearLastCrash(this);
                        android.widget.Toast.makeText(this, "Cleared Spicy EX diagnostics",
                                android.widget.Toast.LENGTH_SHORT).show();
                    });
        }
        TextView note = SpotifyStyle.body(this,
                "All in-Spotify Spicy EX features are included (Now Playing live lyric card, theater view, "
                        + "artwork overlay, share cards, 30+ AGSL shaders, providers, readings & AI translation). "
                        + "Android Auto lyrics are excluded because they require hooking a separate root/LSPosed app.");
        int pad = SpotifyStyle.dp(this, 16);
        note.setPadding(pad, SpotifyStyle.dp(this, 12), pad, pad);
        content.addView(note);
    }

    private void buildServer(LinearLayout content) {
        if (!InstalledPatches.serverFiles()) return;
        int padding = SpotifyStyle.dp(this, 16);
        content.setPadding(padding, 0, padding, 0);
        content.addView(new ServerFilesSettings(this));
    }

    private void buildMarketplace(LinearLayout content) {
        content.addView(new MarketplaceSettings(this, PAGE_EXTENSIONS.equals(page)),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

}
