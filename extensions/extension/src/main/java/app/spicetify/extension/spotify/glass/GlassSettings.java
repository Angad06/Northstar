package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarMenu;
import app.southstar21.extension.shared.bar.GarageSource;
import app.spicetify.extension.spotify.settings.SpotifyStyle;

/**
 * Settings page for southstar21's Liquid Glass / Material 3 Expressive floating navigation bar
 * inside Spicetify's settings screen (works in both standard and root-mount installs).
 */
public final class GlassSettings {
    private GlassSettings() {}

    public static void build(Activity activity, LinearLayout content, Runnable refresh) {
        BarKit.init(activity, SpotifyBarApp.INSTANCE);
        int pad = SpotifyStyle.dp(activity, 16);

        SpotifyStyle.toggleRow(content, "Floating navigation bar",
                "Replace Spotify's bottom tab bar with a floating Liquid Glass, Material 3 Expressive, or Solid bar. "
                        + "Changes take effect right away when turned off; restart Spotify after turning on.",
                SpotifyFloatingBar.enabled(),
                (button, enabled) -> SpotifyFloatingBar.setEnabled(enabled));

        SpotifyStyle.toggleRow(content, "Match Spicetify theme",
                "Automatically tint the floating bar's surface, text, and badges from your active Spicetify theme.",
                SpotifyBarApp.syncThemeEnabled(),
                (button, enabled) -> {
                    SpotifyBarApp.setSyncThemeEnabled(enabled);
                    if (refresh != null) refresh.run();
                });

        TextView previewHeader = SpotifyStyle.body(activity, "Preview");
        previewHeader.setPadding(pad, SpotifyStyle.dp(activity, 16), pad, SpotifyStyle.dp(activity, 8));
        content.addView(previewHeader);

        View stage = BarMenu.stage(activity, SpotifyBarApp.INSTANCE.dark(activity));
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, SpotifyStyle.dp(activity, BarMenu.STAGE_DP));
        stageParams.setMargins(pad, 0, pad, SpotifyStyle.dp(activity, 16));
        content.addView(stage, stageParams);

        TextView styleHeader = SpotifyStyle.body(activity, "Style");
        styleHeader.setPadding(pad, 0, pad, SpotifyStyle.dp(activity, 8));
        content.addView(styleHeader);

        LinearLayout choiceWrap = new LinearLayout(activity);
        choiceWrap.setPadding(pad, 0, pad, SpotifyStyle.dp(activity, 16));
        choiceWrap.addView(BarMenu.choice(activity, refresh), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(choiceWrap);

        GarageSource current = BarMenu.garage(BarMenu.style());
        View card = BarMenu.garageCard(activity, current, refresh);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(pad, 0, pad, SpotifyStyle.dp(activity, 24));
        content.addView(card, cardParams);
    }
}
