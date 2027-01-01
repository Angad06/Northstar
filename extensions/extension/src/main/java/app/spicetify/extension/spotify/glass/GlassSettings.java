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
 * Settings page for Northstar's floating navigation bar and HexaGun Liquid Glass controls
 * (mirroring {@code lullakhau/HexaGun}'s {@code glass-3.png} layout: quality selector, iOS 27
 * glass, Frost, Colour, Film, Dispersion, and mini-player corner radius).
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

        TextView everywhereHeader = SpotifyStyle.body(activity, "HexaGun Liquid Glass");
        everywhereHeader.setPadding(pad, SpotifyStyle.dp(activity, 12), pad, SpotifyStyle.dp(activity, 4));
        content.addView(everywhereHeader);

        SpotifyGlassWidgets.wireFluidControls();
        boolean dark = SpotifyBarApp.INSTANCE.dark(activity);
        boolean everywhereOn = HexaGunGlassConfig.everywhere(activity);
        SpotifyStyle.toggleRow(content, "Liquid Glass everywhere",
                "Apply HexaGun's live backdrop blur, AGSL refraction, optical bevel rims, and glass controls across Spotify.",
                everywhereOn,
                (button, enabled) -> {
                    HexaGunGlassConfig.setEverywhere(activity, enabled);
                    if (refresh != null) refresh.run();
                });

        if (everywhereOn) {
            content.addView(buildQualityRow(activity, pad, dark, refresh));

            SpotifyStyle.toggleRow(content, "iOS 27 glass",
                    "Use HexaGun's curved top sheen and iOS 27 face-model depth across glass surfaces.",
                    HexaGunGlassConfig.ios27(activity),
                    (button, enabled) -> HexaGunGlassConfig.setIos27(activity, enabled));

            SpotifyStyle.toggleRow(content, "Frost",
                    "Enable frosted backdrop blur behind the mini-player bar and floating glass cards.",
                    HexaGunGlassConfig.frost(activity),
                    (button, enabled) -> HexaGunGlassConfig.setFrost(activity, enabled));

            SpotifyStyle.toggleRow(content, "Chromatic dispersion",
                    "Add HexaGun's 7-tap prismatic edge splitting along curved glass corners (Quality mode, Android 13+).",
                    HexaGunGlassConfig.dispersion(activity),
                    (button, enabled) -> HexaGunGlassConfig.setDispersion(activity, enabled));

            Fluid.Palette palette = new Fluid.Palette(dark);

            addGlassSlider(content, activity, palette, pad, "Colour",
                    0, 100, HexaGunGlassConfig.colourPct(activity), "%",
                    val -> HexaGunGlassConfig.setColourPct(activity, val));

            addGlassSlider(content, activity, palette, pad, "Frost",
                    0, 24, HexaGunGlassConfig.frostDp(activity), " dp",
                    val -> HexaGunGlassConfig.setFrostDp(activity, val));

            addGlassSlider(content, activity, palette, pad, "Film",
                    0, 80, HexaGunGlassConfig.filmPct(activity), "%",
                    val -> HexaGunGlassConfig.setFilmPct(activity, val));

            addGlassSlider(content, activity, palette, pad, "Mini-player corners",
                    14, 32, HexaGunGlassConfig.miniRadiusDp(activity), " dp",
                    val -> HexaGunGlassConfig.setMiniRadiusDp(activity, val));

            SpotifyStyle.toggleRow(content, "Mini-player bar",
                    "Float the Now Playing mini-player in a HexaGun Liquid Glass card with cleared album gradients.",
                    HexaGunGlassConfig.miniPlayer(activity),
                    (button, enabled) -> HexaGunGlassConfig.setMiniPlayer(activity, enabled));

            SpotifyStyle.toggleRow(content, "Buttons, pills & chips",
                    "Style Back/Menu circles, action pills (+ Add, Video, Edit), Home chips, and Play buttons.",
                    HexaGunGlassConfig.buttons(activity),
                    (button, enabled) -> HexaGunGlassConfig.setButtons(activity, enabled));

            SpotifyStyle.toggleRow(content, "Sliders & switches",
                    "Apply HexaGun LiquidSlider and LiquidToggle glass lens thumbs to SeekBars and Switches.",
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

        // Live runtime diagnostics to inspect Spotify's view tree and active HexaGun recipe.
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
                    String text = SpotifyGlassDiagnostics.summary();
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Northstar Glass Diagnostics", text));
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

    /** Segmented Fastest / Balanced / Quality pill selector matching HexaGun's glass-3.png. */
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
            bg.syncConfig(
                    dark,
                    tint,
                    selected ? 0.78f : HexaGunGlassConfig.filmOpacity(activity),
                    HexaGunGlassConfig.frostDp(activity),
                    HexaGunGlassConfig.vibrancy(activity),
                    HexaGunGlassConfig.ios27(activity),
                    HexaGunGlassConfig.frost(activity),
                    HexaGunGlassConfig.dispersion(activity),
                    current,
                    0f);
            pill.setBackground(bg);
            pill.setClickable(true);
            pill.setOnClickListener(v -> {
                HexaGunGlassConfig.setQuality(activity, q);
                if (refresh != null) refresh.run();
            });

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = SpotifyStyle.dp(activity, 8);
            row.addView(pill, lp);
        }
        return row;
    }

    private static void addGlassSlider(
            LinearLayout content,
            Activity activity,
            Fluid.Palette palette,
            int pad,
            String label,
            int min,
            int max,
            int initial,
            String unit,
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
