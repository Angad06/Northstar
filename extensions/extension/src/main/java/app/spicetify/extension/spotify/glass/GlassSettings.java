package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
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
                "Automatically tint the floating bar and glass elements from your active Spicetify theme.",
                SpotifyBarApp.syncThemeEnabled(),
                (button, enabled) -> {
                    SpotifyBarApp.setSyncThemeEnabled(enabled);
                    if (refresh != null) refresh.run();
                });

        TextView everywhereHeader = SpotifyStyle.body(activity, "Liquid Glass everywhere");
        everywhereHeader.setPadding(pad, SpotifyStyle.dp(activity, 12), pad, SpotifyStyle.dp(activity, 4));
        content.addView(everywhereHeader);

        boolean everywhereOn = SpotifyGlassChrome.everywhereEnabled(activity);
        SpotifyStyle.toggleRow(content, "Liquid Glass everywhere",
                "Apply frosted glass, specular rims, and live blur to the mini-player bar, circular buttons, "
                        + "action pills, filter chips, and glossy accent play buttons. Applies immediately.",
                everywhereOn,
                (button, enabled) -> {
                    SpotifyGlassChrome.setEverywhereEnabled(activity, enabled);
                    if (refresh != null) refresh.run();
                });

        if (everywhereOn) {
            SpotifyStyle.toggleRow(content, "Mini-player bar",
                    "Float the Now Playing mini-player in a 24dp Liquid Glass card with live backdrop blur and refraction.",
                    SpotifyGlassChrome.miniPlayerEnabled(activity),
                    (button, enabled) -> SpotifyGlassChrome.setMiniPlayerEnabled(activity, enabled));

            SpotifyStyle.toggleRow(content, "Buttons, pills & chips",
                    "Style circular Back/Menu buttons, action pills (+ Add, Video, Edit), chips, and accent Play buttons.",
                    SpotifyGlassChrome.buttonsEnabled(activity),
                    (button, enabled) -> SpotifyGlassChrome.setButtonsEnabled(activity, enabled));

            int currentIntensity = SpotifyGlassChrome.intensity(activity);
            SpotifyStyle.actionRow(content, "Glass intensity: " + SpotifyGlassChrome.intensityLabel(currentIntensity),
                    "Tap to cycle Subtle → Balanced → Vivid",
                    view -> {
                        int next = (SpotifyGlassChrome.intensity(activity) + 1) % 3;
                        SpotifyGlassChrome.setIntensity(activity, next);
                        if (refresh != null) refresh.run();
                    });
        }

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
        cardParams.setMargins(pad, 0, pad, SpotifyStyle.dp(activity, 16));
        content.addView(card, cardParams);

        // Live runtime diagnostics to see exactly what Spotify's view tree looks like.
        TextView diagHeader = SpotifyStyle.body(activity, "Diagnostics");
        diagHeader.setPadding(pad, SpotifyStyle.dp(activity, 8), pad, SpotifyStyle.dp(activity, 4));
        content.addView(diagHeader);

        TextView diagBox = new TextView(content.getContext());
        diagBox.setText(SpotifyGlassDiagnostics.summary());
        diagBox.setTextColor(0xFFD0D0D0);
        diagBox.setBackgroundColor(0xFF1A1A1A);
        diagBox.setTypeface(Typeface.MONOSPACE);
        diagBox.setTextSize(11f);
        diagBox.setTextIsSelectable(true);
        diagBox.setPadding(SpotifyStyle.dp(activity, 12), SpotifyStyle.dp(activity, 10),
                SpotifyStyle.dp(activity, 12), SpotifyStyle.dp(activity, 10));
        LinearLayout.LayoutParams diagParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagParams.setMargins(pad, 0, pad, SpotifyStyle.dp(activity, 8));
        content.addView(diagBox, diagParams);

        SpotifyStyle.actionRow(content, "Copy diagnostics",
                "Copy navigation bar, mini-player, and glass chrome status to clipboard",
                view -> {
                    String text = SpotifyGlassDiagnostics.summary();
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Spicetify Glass Diagnostics", text));
                    }
                    Toast.makeText(activity, "Diagnostics copied", Toast.LENGTH_SHORT).show();
                });

        SpotifyStyle.actionRow(content, "Re-scan glass elements",
                "Retry finding navigation bar, mini-player, buttons, and pills right now",
                view -> {
                    SpotifyFloatingBar.rescan(activity);
                    SpotifyGlassChrome.rescan(activity);
                    diagBox.setText(SpotifyGlassDiagnostics.summary());
                });

        View spacer = new View(content.getContext());
        spacer.setBackgroundColor(Color.TRANSPARENT);
        content.addView(spacer, new LinearLayout.LayoutParams(1, SpotifyStyle.dp(activity, 24)));
    }
}
