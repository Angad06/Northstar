package com.eza.spicyex.hooks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;

import com.eza.spicyex.R;
import com.eza.spicyex.xposed.platform.XpRes;
import com.eza.spicyex.ui.flexbox.AlignItems;
import com.eza.spicyex.ui.flexbox.FlexWrap;
import com.eza.spicyex.ui.flexbox.FlexboxLayout;
import com.eza.spicyex.ui.flexbox.JustifyContent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.util.WeakHashMap;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SpicyExFullscreenCrashTest {

    @Test
    public void vectorIconScalesWithDensity() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        float density = activity.getResources().getDisplayMetrics().density;
        Drawable icon = SpicyVectorIcon.forResId(R.drawable.ic_spicy_lyrics_page, activity);
        assertNotNull(icon);
        int expected = Math.max(1, Math.round(24f * density));
        assertEquals(expected, icon.getIntrinsicWidth());
        assertEquals(expected, icon.getIntrinsicHeight());

        ImageButton btn = new ImageButton(activity);
        NativeIconButtons.setModuleIcon(btn, activity, R.drawable.ic_spicy_lyrics_page);
        assertNotNull(btn.getDrawable());
        assertEquals(expected, btn.getDrawable().getIntrinsicWidth());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void fullscreenOverlayOpensMeasuresDrawsAndClosesOnBackWithoutCrash() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        XpRes.attachHostContext(activity);
        SpicyExCrashRecorder.install(activity);
        SpicyExCrashRecorder.clear(activity);

        NativeSpicyLyricsHook hook = new NativeSpicyLyricsHook(activity);
        Field takeoverField = NativeSpicyLyricsHook.class.getDeclaredField("activityTakeoverHook");
        takeoverField.setAccessible(true);
        LyricsActivityTakeoverHook takeover = (LyricsActivityTakeoverHook) takeoverField.get(hook);

        boolean launched = takeover.launchNativeLyricsFullscreen(activity);
        assertTrue("Expected launchNativeLyricsFullscreen to succeed", launched);

        Field overlaysField = LyricsActivityTakeoverHook.class.getDeclaredField("fullscreenOverlays");
        overlaysField.setAccessible(true);
        WeakHashMap<Activity, FrameLayout> overlays =
                (WeakHashMap<Activity, FrameLayout>) overlaysField.get(takeover);
        FrameLayout overlay = overlays.get(activity);
        assertNotNull("Expected overlay mounted directly in activity content", overlay);

        FrameLayout content = activity.findViewById(android.R.id.content);
        assertEquals(content, overlay.getParent());

        Field shellsField = LyricsActivityTakeoverHook.class.getDeclaredField("fullscreenShells");
        shellsField.setAccessible(true);
        WeakHashMap<Activity, NativeSpicyShellView> shells =
                (WeakHashMap<Activity, NativeSpicyShellView>) shellsField.get(takeover);
        NativeSpicyShellView shell = shells.get(activity);
        assertNotNull("Expected shell view mounted in overlay", shell);

        // Exercise full measure -> layout -> draw cycle
        int wSpec = View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY);
        overlay.measure(wSpec, hSpec);
        overlay.layout(0, 0, 360, 640);
        Bitmap bmp = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bmp);
            overlay.draw(canvas);
        } finally {
            bmp.recycle();
        }

        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        String diag = SpicyExCrashRecorder.diagnostics(activity);
        assertTrue("Expected launch:ok breadcrumb, got: " + diag, diag.contains("launch:ok"));
        assertTrue("Expected shell:frame_start breadcrumb, got: " + diag, diag.contains("shell:frame_start"));

        // Back key closes overlay cleanly without finishing host activity
        assertTrue(takeover.onDispatchKeyEvent(activity,
                new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)));
        assertTrue(takeover.onDispatchKeyEvent(activity,
                new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNull("Expected overlay removed after back", overlay.getParent());
        assertTrue(!activity.isFinishing());
    }

    @Test
    public void flexboxLayoutMeasuresAndLayoutsWithoutCrash() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        FlexboxLayout box = new FlexboxLayout(activity);
        box.setFlexWrap(FlexWrap.WRAP);
        box.setJustifyContent(JustifyContent.CENTER);
        box.setAlignItems(AlignItems.BASELINE);

        for (int i = 0; i < 6; i++) {
            android.widget.TextView tv = new android.widget.TextView(activity);
            tv.setText("Word" + i);
            FlexboxLayout.LayoutParams lp = new FlexboxLayout.LayoutParams(
                    FlexboxLayout.LayoutParams.WRAP_CONTENT,
                    FlexboxLayout.LayoutParams.WRAP_CONTENT);
            if (i == 3) lp.setWrapBefore(true);
            box.addView(tv, lp);
        }

        int wSpec = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST);
        box.measure(wSpec, hSpec);
        box.layout(0, 0, 400, box.getMeasuredHeight());
        assertTrue(box.getMeasuredHeight() > 0);
    }

    @Test
    public void crashRecorderPersistsStepsErrorAndClears() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SpicyExCrashRecorder.install(activity);
        SpicyExCrashRecorder.clear(activity);
        assertEquals("", SpicyExCrashRecorder.lastCrash(activity));
        assertEquals("", SpicyExCrashRecorder.lastSteps(activity));

        SpicyExCrashRecorder.step("click:mini_player_logo");
        SpicyExCrashRecorder.record("unit_test_where", new IllegalStateException("boom"));
        String diag = SpicyExCrashRecorder.diagnostics(activity);
        assertTrue("Expected breadcrumb in diagnostics", diag.contains("click:mini_player_logo"));
        assertTrue("Expected location in diagnostics", diag.contains("unit_test_where"));
        assertTrue("Expected exception in diagnostics", diag.contains("IllegalStateException: boom"));

        SpicyExCrashRecorder.clear(activity);
        assertEquals("", SpicyExCrashRecorder.lastCrash(activity));
        assertEquals("", SpicyExCrashRecorder.lastSteps(activity));
    }

    @Test
    public void vsyncFrameSchedulerStopsGracefullyOnListenerError() {
        Robolectric.buildActivity(Activity.class).setup().get();
        com.eza.spicyex.ui.VsyncFrameScheduler scheduler =
                new com.eza.spicyex.ui.VsyncFrameScheduler(dt -> {
                    throw new RuntimeException("simulated frame failure");
                });
        scheduler.start();
        assertTrue(scheduler.isRunning());
        scheduler.doFrame(16_666_667L);
        assertTrue("Expected scheduler to stop after uncaught frame error", !scheduler.isRunning());
    }

    @Test
    public void nowPlayingTheaterDefaultsOff() {
        assertEquals(Boolean.FALSE, com.eza.spicyex.Settings.NOW_PLAYING_THEATER.defaultValue);
    }
}
