package app.spicetify.extension.spotify.lyrics;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import app.spicetify.extension.spotify.settings.SpotifyStyle;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Adds an optional floating "Lyrics" pill over Spotify's main screen so Spicy EX synced lyrics
 * can be opened in one tap while listening.
 */
public final class SpicyLyricsOverlay {
    private static final Map<Activity, View> PILLS = new WeakHashMap<>();
    private static boolean installed;

    private SpicyLyricsOverlay() {}

    public static synchronized void install(Context context) {
        if (installed) return;
        Context appContext = context.getApplicationContext();
        if (!(appContext instanceof Application)) return;
        SpicyLyricsDefaults.seedIfNeeded(SpicyLyricsConfig.prefs(appContext));
        ((Application) appContext).registerActivityLifecycleCallbacks(new Lifecycle());
        installed = true;
    }

    public static void refreshAll() {
        for (Map.Entry<Activity, View> entry : PILLS.entrySet()) {
            Activity activity = entry.getKey();
            View pill = entry.getValue();
            if (activity != null && pill != null) {
                pill.setVisibility(shouldShow(activity) ? View.VISIBLE : View.GONE);
            }
        }
    }

    private static boolean shouldShow(Activity activity) {
        return SpicyLyricsConfig.enabled(activity) && SpicyLyricsConfig.showFloatingPill(activity);
    }

    private static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        View existing = PILLS.get(activity);
        if (existing != null) {
            existing.setVisibility(shouldShow(activity) ? View.VISIBLE : View.GONE);
            return;
        }
        if (findByName(activity, "main_content") == null) return;
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) return;

        TextView pill = new TextView(activity);
        pill.setText("Lyrics");
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        pill.setTextColor(0xFFFFFFFF);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        int h = SpotifyStyle.dp(activity, 14);
        int v = SpotifyStyle.dp(activity, 8);
        pill.setPadding(h, v, h, v);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC16181D);
        bg.setCornerRadius(SpotifyStyle.dp(activity, 20));
        bg.setStroke(SpotifyStyle.dp(activity, 1), 0x44FFFFFF);
        pill.setBackground(bg);
        pill.setElevation(SpotifyStyle.dp(activity, 6));
        pill.setVisibility(shouldShow(activity) ? View.VISIBLE : View.GONE);
        pill.setOnClickListener(view -> SpicyLyricsScreen.open(activity));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        params.rightMargin = SpotifyStyle.dp(activity, 16);
        params.bottomMargin = SpotifyStyle.dp(activity, 168);
        ((FrameLayout) content).addView(pill, params);
        PILLS.put(activity, pill);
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
            attach(activity);
        }

        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

        @Override
        public void onActivityDestroyed(Activity activity) {
            PILLS.remove(activity);
        }
    }
}
