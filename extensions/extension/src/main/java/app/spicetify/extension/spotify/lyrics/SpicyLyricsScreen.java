package app.spicetify.extension.spotify.lyrics;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import app.spicetify.extension.spotify.settings.SpotifyStyle;
import app.spicetify.extension.spotify.theme.ThemeRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen animated synced lyrics viewer (dialog-based, so it works on root-mount installs
 * without modifying Spotify's AndroidManifest).
 */
public final class SpicyLyricsScreen {
    private static final long TICK_MS = 33L;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SpicyEX-Lyrics");
        t.setDaemon(true);
        return t;
    });

    private final Activity activity;
    private final Dialog dialog;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SpicyLyricsClock clock;
    private final SpicyLyricsShader shader;
    private final TextView titleView;
    private final TextView subtitleView;
    private final TextView badgeView;
    private final TextView statusView;
    private final ScrollView scrollView;
    private final LinearLayout linesContainer;
    private final List<TextView> lineViews = new ArrayList<>();

    private LyricModels.Document currentDoc;
    private LyricModels.TrackInfo currentTrack;
    private int activeIndex = -1;
    private boolean userScrolling;
    private boolean dismissed;
    private int fetchToken;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (dismissed) return;
            updateSyncFrame();
            handler.postDelayed(this, TICK_MS);
        }
    };

    public static void open(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        new SpicyLyricsScreen(activity).show();
    }

    private SpicyLyricsScreen(Activity activity) {
        this.activity = activity;
        dialog = new Dialog(activity, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        }

        int pad = SpotifyStyle.dp(activity, 20);
        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(ThemeRuntime.color("main", 0xFF0A0C10));

        shader = new SpicyLyricsShader(activity);
        shader.setPalette(
                ThemeRuntime.color("main", 0xFF0E131B),
                ThemeRuntime.color("card", 0xFF1F1A2E),
                ThemeRuntime.color("button", 0xFF1DB954));
        boolean animatedBg = SpicyLyricsConfig.animatedBackground(activity);
        shader.setAnimated(animatedBg);
        shader.setVisibility(animatedBg ? View.VISIBLE : View.GONE);
        root.addView(shader, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(pad, SpotifyStyle.dp(activity, 44), pad, SpotifyStyle.dp(activity, 28));

        // Top header bar.
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout meta = new LinearLayout(activity);
        meta.setOrientation(LinearLayout.VERTICAL);
        titleView = makeText("Spicy EX Lyrics", 20, 0xFFFFFFFF, Typeface.DEFAULT_BOLD);
        subtitleView = makeText("Waiting for Spotify playback...", 13, 0xB3FFFFFF, Typeface.DEFAULT);
        badgeView = makeText("", 11, 0xFF1DB954, Typeface.DEFAULT_BOLD);
        meta.addView(titleView);
        meta.addView(subtitleView);
        meta.addView(badgeView);
        header.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView refreshBtn = pillButton("Refresh", v -> {
            if (currentTrack != null) loadLyrics(currentTrack, true);
        });
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        refreshLp.setMarginEnd(SpotifyStyle.dp(activity, 8));
        header.addView(refreshBtn, refreshLp);

        TextView closeBtn = pillButton("Close", v -> dialog.dismiss());
        header.addView(closeBtn);
        column.addView(header);

        statusView = makeText("Connecting to Spotify...", 14, 0xCCFFFFFF, Typeface.DEFAULT);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, SpotifyStyle.dp(activity, 24), 0, SpotifyStyle.dp(activity, 12));
        column.addView(statusView);

        scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOnTouchListener((v, event) -> {
            userScrolling = true;
            handler.removeCallbacks(resumeScroll);
            handler.postDelayed(resumeScroll, 3500L);
            return false;
        });

        linesContainer = new LinearLayout(activity);
        linesContainer.setOrientation(LinearLayout.VERTICAL);
        linesContainer.setPadding(0, SpotifyStyle.dp(activity, 80), 0, SpotifyStyle.dp(activity, 180));
        scrollView.addView(linesContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(root);

        clock = new SpicyLyricsClock(activity, new SpicyLyricsClock.Listener() {
            @Override
            public void onTrackChanged(LyricModels.TrackInfo track) {
                currentTrack = track;
                if (track == null) {
                    titleView.setText("Spicy EX Lyrics");
                    subtitleView.setText("Nothing playing");
                    badgeView.setText("");
                    showStatus("Start playing a song on Spotify.");
                    return;
                }
                titleView.setText(track.title.isEmpty() ? "Unknown track" : track.title);
                subtitleView.setText(track.artist.isEmpty() ? track.album : track.artist);
                loadLyrics(track, false);
            }

            @Override
            public void onPlaybackChanged(boolean playing) {
                updateSyncFrame();
            }
        });

        dialog.setOnDismissListener(d -> {
            dismissed = true;
            handler.removeCallbacksAndMessages(null);
            clock.stop();
        });
    }

    private final Runnable resumeScroll = () -> userScrolling = false;

    private void show() {
        dialog.show();
        clock.start();
        handler.post(ticker);
    }

    private void loadLyrics(LyricModels.TrackInfo track, boolean bypassCache) {
        final int token = ++fetchToken;
        currentDoc = null;
        activeIndex = -1;
        badgeView.setText("");
        showStatus("Loading synced lyrics...");
        EXECUTOR.execute(() -> {
            SpicyLyricsProviders.FetchResult result = SpicyLyricsProviders.fetch(activity, track, bypassCache);
            handler.post(() -> {
                if (dismissed || token != fetchToken) return;
                if (result.document == null) {
                    showStatus(result.error == null ? "No lyrics found." : result.error);
                    return;
                }
                renderDocument(result.document);
            });
        });
    }

    private void showStatus(String text) {
        lineViews.clear();
        linesContainer.removeAllViews();
        statusView.setVisibility(View.VISIBLE);
        statusView.setText(text);
    }

    private void renderDocument(LyricModels.Document doc) {
        currentDoc = doc;
        activeIndex = -1;
        statusView.setVisibility(View.GONE);
        linesContainer.removeAllViews();
        lineViews.clear();

        String mode = doc.isWordSynced() ? "WORD SYNC" : doc.isSynced() ? "SYNCED" : "PLAIN";
        String badge = doc.provider + " \u2022 " + mode;
        if (!doc.credit.isEmpty()) badge += " \u2022 " + doc.credit;
        badgeView.setText(badge);

        int verticalPad = SpotifyStyle.dp(activity, 12);
        for (LyricModels.Line line : doc.lines) {
            TextView tv = makeText(line.text, 24, 0x80FFFFFF, Typeface.DEFAULT_BOLD);
            tv.setPadding(0, verticalPad, 0, verticalPad);
            tv.setLineSpacing(0f, 1.15f);
            tv.setAlpha(0.45f);
            tv.setPivotX(0f);
            tv.setOnClickListener(v -> {
                if (doc.isSynced()) {
                    clock.seekTo(line.startMs);
                    userScrolling = false;
                    updateSyncFrame();
                }
            });
            lineViews.add(tv);
            linesContainer.addView(tv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        updateSyncFrame();
    }

    private void updateSyncFrame() {
        LyricModels.Document doc = currentDoc;
        if (doc == null || lineViews.isEmpty() || !doc.isSynced()) return;
        long pos = clock.currentPositionMs();
        int nextIndex = doc.activeLineIndex(pos);
        if (nextIndex != activeIndex) {
            activeIndex = nextIndex;
            for (int i = 0; i < lineViews.size(); i++) {
                TextView tv = lineViews.get(i);
                int dist = activeIndex < 0 ? 2 : Math.abs(i - activeIndex);
                float targetAlpha = i == activeIndex ? 1.0f : dist == 1 ? 0.55f : dist == 2 ? 0.36f : 0.22f;
                float targetScale = i == activeIndex ? 1.04f : 0.96f;
                tv.animate().alpha(targetAlpha).scaleX(targetScale).scaleY(targetScale).setDuration(220L).start();
                if (i != activeIndex) {
                    tv.setText(doc.lines.get(i).text);
                    tv.setTextColor(0xFFFFFFFF);
                }
            }
            if (activeIndex >= 0 && !userScrolling) {
                View target = lineViews.get(activeIndex);
                int y = Math.max(0, target.getTop() - scrollView.getHeight() / 3);
                scrollView.smoothScrollTo(0, y);
            }
        }
        if (activeIndex >= 0 && activeIndex < doc.lines.size()) {
            LyricModels.Line line = doc.lines.get(activeIndex);
            TextView tv = lineViews.get(activeIndex);
            if (line.hasWordTiming()) {
                tv.setText(renderWordSweep(line, pos));
            } else {
                tv.setTextColor(0xFFFFFFFF);
            }
        }
    }

    private CharSequence renderWordSweep(LyricModels.Line line, long posMs) {
        SpannableStringBuilder ssb = new SpannableStringBuilder();
        for (int i = 0; i < line.words.size(); i++) {
            LyricModels.Word word = line.words.get(i);
            int start = ssb.length();
            ssb.append(word.text);
            int end = ssb.length();
            int color;
            if (posMs >= word.endMs) {
                color = 0xFFFFFFFF;
            } else if (posMs >= word.startMs) {
                float p = word.endMs > word.startMs
                        ? Math.min(1f, (float) (posMs - word.startMs) / (word.endMs - word.startMs))
                        : 1f;
                int alpha = Math.round(165 + 90 * p);
                color = Color.argb(alpha, 255, 255, 255);
            } else {
                color = 0x7AFFFFFF;
            }
            ssb.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (word.trailingSpace && i < line.words.size() - 1) ssb.append(' ');
        }
        return ssb;
    }

    private TextView makeText(String text, float sp, int color, Typeface typeface) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(typeface);
        return tv;
    }

    private TextView pillButton(String label, View.OnClickListener click) {
        TextView tv = makeText(label, 12, 0xFFFFFFFF, Typeface.DEFAULT_BOLD);
        int h = SpotifyStyle.dp(activity, 12);
        int v = SpotifyStyle.dp(activity, 7);
        tv.setPadding(h, v, h, v);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33FFFFFF);
        bg.setCornerRadius(SpotifyStyle.dp(activity, 18));
        bg.setStroke(1, 0x44FFFFFF);
        tv.setBackground(bg);
        tv.setOnClickListener(click);
        return tv;
    }
}
