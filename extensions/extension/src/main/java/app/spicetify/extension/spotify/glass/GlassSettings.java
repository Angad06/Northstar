package app.spicetify.extension.spotify.glass;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import app.southstar21.extension.shared.bar.BarKit;
import app.southstar21.extension.shared.bar.BarMenu;
import app.southstar21.extension.shared.bar.GarageSource;
import app.southstar21.extension.shared.settings.Fluid;
import app.spicetify.extension.spotify.settings.SpotifyStyle;

/**
 * Clean settings page for Northstar's floating navigation bar and HexaGun Liquid Glass controls.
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

        TextView header = SpotifyStyle.body(activity, "HexaGun Liquid Glass");
        header.setPadding(pad, SpotifyStyle.dp(activity, 12), pad, SpotifyStyle.dp(activity, 4));
        content.addView(header);

        SpotifyGlassWidgets.wireFluidControls();
        boolean dark = SpotifyBarApp.INSTANCE.dark(activity);
        boolean everywhereOn = HexaGunGlassConfig.everywhere(activity);
        SpotifyStyle.toggleRow(content, "Liquid Glass everywhere",
                "Apply GPU-only HexaGun Liquid Glass across the mini-player, buttons, pills, chips, search bar, sliders, and toggles.",
                everywhereOn,
                (button, enabled) -> {
                    HexaGunGlassConfig.setEverywhere(activity, enabled);
                    if (refresh != null) refresh.run();
                });

        if (everywhereOn) {
            content.addView(buildQualityRow(activity, pad, dark, refresh));

            SpotifyStyle.toggleRow(content, "iOS 27 glass",
                    "Curved top sheen and iOS 27 depth across Liquid Glass surfaces.",
                    HexaGunGlassConfig.ios27(activity),
                    (button, enabled) -> HexaGunGlassConfig.setIos27(activity, enabled));

            SpotifyStyle.toggleRow(content, "Frost",
                    "Live frosted backdrop blur behind the mini-player bar (Android 12+).",
                    HexaGunGlassConfig.frost(activity),
                    (button, enabled) -> HexaGunGlassConfig.setFrost(activity, enabled));

            SpotifyStyle.toggleRow(content, "Chromatic dispersion",
                    "Subtle prismatic corner sheen and 7-tap refraction splitting (Quality mode, Android 13+).",
                    HexaGunGlassConfig.dispersion(activity),
                    (button, enabled) -> HexaGunGlassConfig.setDispersion(activity, enabled));

            Fluid.Palette palette = new Fluid.Palette(dark);
            addSlider(content, activity, palette, pad, "Colour", 0, 100, HexaGunGlassConfig.colourPct(activity), "%",
                    v -> HexaGunGlassConfig.setColourPct(activity, v));
            addSlider(content, activity, palette, pad, "Frost", 0, 24, HexaGunGlassConfig.frostDp(activity), " dp",
                    v -> HexaGunGlassConfig.setFrostDp(activity, v));
            addSlider(content, activity, palette, pad, "Film", 0, 80, HexaGunGlassConfig.filmPct(activity), "%",
                    v -> HexaGunGlassConfig.setFilmPct(activity, v));
            addSlider(content, activity, palette, pad, "Mini-player corners", 14, 32, HexaGunGlassConfig.miniRadiusDp(activity), " dp",
                    v -> HexaGunGlassConfig.setMiniRadiusDp(activity, v));

            SpotifyStyle.toggleRow(content, "Mini-player bar",
                    "Float the inner mini-player card in a tight HexaGun Liquid Glass pill.",
                    HexaGunGlassConfig.miniPlayer(activity),
                    (button, enabled) -> HexaGunGlassConfig.setMiniPlayer(activity, enabled));

            SpotifyStyle.toggleRow(content, "Buttons, pills & chips",
                    "Style circles, +/−/✓ icons, pills (+ Add, Video, Edit), Play buttons, chips, and search bars.",
                    HexaGunGlassConfig.buttons(activity),
                    (button, enabled) -> HexaGunGlassConfig.setButtons(activity, enabled));

            SpotifyStyle.toggleRow(content, "Sliders & switches",
                    "Apply HexaGun glass lens thumbs and rounded tracks to SeekBars, Switches, and SwitchCompat toggles.",
                    HexaGunGlassConfig.controls(activity),
                    (button, enabled) -> HexaGunGlassConfig.setControls(activity, enabled));
        }

        TextView previewHeader = SpotifyStyle.body(activity, "Preview");
        previewHeader.setPadding(pad, SpotifyStyle.dp(activity, 16), pad, SpotifyStyle.dp(activity, 8));
        content.addView(previewHeader);

        View stage = BarMenu.stage(activity, dark);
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
                "Copy navigation bar, mini-player, and HexaGun glass status to clipboard",
                view -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Northstar Glass Diagnostics", SpotifyGlassDiagnostics.summary()));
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

    private static View buildQualityRow(Activity activity, int pad, boolean dark, Runnable refresh) {
        int current = HexaGunGlassConfig.quality(activity);
        int accent = SpotifyGlassWidgets.resolveAccent();
        float density = activity.getResources().getDisplayMetrics().density;

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(pad, SpotifyStyle.dp(activity, 6), pad, SpotifyStyle.dp(activity, 8));

        int[] values = {
                HexaGunGlassConfig.QUALITY_FASTEST,
                HexaGunGlassConfig.QUALITY_BALANCED,
                HexaGunGlassConfig.QUALITY_QUALITY
        };
        for (int i = 0; i < values.length; i++) {
            int q = values[i];
            boolean selected = q == current;
            TextView pill = new TextView(activity);
            pill.setText(HexaGunGlassConfig.qualityLabel(q));
            pill.setGravity(Gravity.CENTER);
            pill.setTextSize(13f);
            pill.setTypeface(Typeface.create(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL));
            pill.setTextColor(selected ? Color.BLACK : (dark ? Color.WHITE : 0xFF121212));
            pill.setPadding(SpotifyStyle.dp(activity, 12), SpotifyStyle.dp(activity, 10),
                    SpotifyStyle.dp(activity, 12), SpotifyStyle.dp(activity, 10));

            int tint = selected ? accent : (dark ? 0xFF2C2C30 : 0xFFE5E5EA);
            HexaGunGlassDrawable bg = new HexaGunGlassDrawable(
                    HexaGunGlassDrawable.Mode.CAPSULE, pill, density, 0f, dark, tint);
            bg.syncConfig(dark, tint, selected ? 0.78f : HexaGunGlassConfig.filmOpacity(activity),
                    HexaGunGlassConfig.frostDp(activity), HexaGunGlassConfig.vibrancy(activity),
                    HexaGunGlassConfig.ios27(activity), HexaGunGlassConfig.frost(activity),
                    HexaGunGlassConfig.dispersion(activity), current, 0f);
            pill.setBackground(bg);
            pill.setClickable(true);
            pill.setOnClickListener(v -> {
                HexaGunGlassConfig.setQuality(activity, q);
                if (refresh != null) refresh.run();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = SpotifyStyle.dp(activity, 8);
            row.addView(pill, lp);
        }
        return row;
    }

    private static void addSlider(
            LinearLayout content, Activity activity, Fluid.Palette palette, int pad,
            String label, int min, int max, int initial, String unit,
            java.util.function.IntConsumer onChange
    ) {
        Fluid.PillSlider slider = new Fluid.PillSlider(activity, palette, label, min, max, initial);
        slider.setFormat(v -> v + unit);
        slider.setListener((val, fromUser) -> {
            if (fromUser) onChange.accept(val);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(pad, SpotifyStyle.dp(activity, 4), pad, SpotifyStyle.dp(activity, 4));
        content.addView(slider, lp);
    }
}
