package app.spicetify.extension.spotify.lyrics;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import app.spicetify.extension.spotify.settings.SpotifyStyle;

/**
 * Settings UI for Spicy EX synced lyrics inside Spicetify settings.
 */
public final class SpicyLyricsSettings {
    private SpicyLyricsSettings() {}

    public static void build(Activity activity, LinearLayout content, Runnable refresh) {
        SpotifyStyle.actionRow(content, "Open live lyrics",
                "Launch animated synced lyrics for the song currently playing on Spotify",
                view -> SpicyLyricsScreen.open(activity));

        SpotifyStyle.toggleRow(content, "Enable Spicy EX lyrics",
                "Turns the synced lyrics viewer and pill on or off.",
                SpicyLyricsConfig.enabled(activity),
                (button, enabled) -> {
                    SpicyLyricsConfig.setEnabled(activity, enabled);
                    SpicyLyricsOverlay.refreshAll();
                });

        SpotifyStyle.toggleRow(content, "Floating Lyrics pill",
                "Show a quick-open Lyrics button on Spotify's main screen.",
                SpicyLyricsConfig.showFloatingPill(activity),
                (button, enabled) -> {
                    SpicyLyricsConfig.setShowFloatingPill(activity, enabled);
                    SpicyLyricsOverlay.refreshAll();
                });

        SpotifyStyle.toggleRow(content, "Animated shader background",
                "AGSL mesh-gradient background on Android 13+ (animated gradient fallback on older versions).",
                SpicyLyricsConfig.animatedBackground(activity),
                (button, enabled) -> SpicyLyricsConfig.setAnimatedBackground(activity, enabled));

        SpotifyStyle.toggleRow(content, "AMLL TTML DB",
                "Fetch word/syllable-synced TTML lyrics by Spotify track ID.",
                SpicyLyricsConfig.enableAmll(activity),
                (button, enabled) -> SpicyLyricsConfig.setEnableAmll(activity, enabled));

        SpotifyStyle.toggleRow(content, "LRCLIB",
                "Fetch line-synced LRC (and plain fallback) lyrics with remaster/remix normalization.",
                SpicyLyricsConfig.enableLrclib(activity),
                (button, enabled) -> SpicyLyricsConfig.setEnableLrclib(activity, enabled));

        SpotifyStyle.toggleRow(content, "SpicyLyrics.org (personal key)",
                "Optional v1 provider. Requires your own sl_pk_... client key; responses expire after 30 days.",
                SpicyLyricsConfig.enableSpicyOrg(activity),
                (button, enabled) -> SpicyLyricsConfig.setEnableSpicyOrg(activity, enabled));

        String currentKey = SpicyLyricsConfig.spicyOrgKey(activity);
        String keySummary = currentKey.isEmpty() ? "Not set" : "Saved (" + Math.min(currentKey.length(), 10) + "+ chars)";
        SpotifyStyle.actionRow(content, "Set SpicyLyrics.org client key", keySummary, view -> {
            EditText input = new EditText(activity);
            input.setHint("sl_pk_...");
            input.setText(currentKey);
            new AlertDialog.Builder(activity)
                    .setTitle("SpicyLyrics.org client key")
                    .setMessage("Paste your personal key from developers.spicylyrics.org. Leave blank to clear.")
                    .setView(input)
                    .setPositiveButton("Save", (d, w) -> {
                        SpicyLyricsConfig.setSpicyOrgKey(activity, input.getText().toString());
                        if (refresh != null) refresh.run();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        int cachedCount = SpicyLyricsCache.count(activity);
        SpotifyStyle.actionRow(content, "Clear cached lyrics",
                cachedCount + " cached tracks (auto-expires after 30 days)",
                view -> {
                    int cleared = SpicyLyricsCache.clear(activity);
                    Toast.makeText(activity, "Cleared " + cleared + " cached tracks", Toast.LENGTH_SHORT).show();
                    if (refresh != null) refresh.run();
                });
    }
}
