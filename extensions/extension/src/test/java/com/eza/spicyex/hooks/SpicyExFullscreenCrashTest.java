package com.eza.spicyex.hooks;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageButton;

import com.eza.spicyex.R;
import com.eza.spicyex.xposed.platform.XpRes;
import com.google.android.flexbox.FlexWrap;
import com.google.android.flexbox.FlexboxLayout;
import com.google.android.flexbox.AlignItems;
import com.google.android.flexbox.JustifyContent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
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
    public void fullscreenDialogOpensMeasuresDrawsAndDismissesWithoutCrash() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        XpRes.attachHostContext(activity);

        NativeSpicyLyricsHook hook = new NativeSpicyLyricsHook(activity);
        Field takeoverField = NativeSpicyLyricsHook.class.getDeclaredField("activityTakeoverHook");
        takeoverField.setAccessible(true);
        LyricsActivityTakeoverHook takeover = (LyricsActivityTakeoverHook) takeoverField.get(hook);

        boolean launched = takeover.launchNativeLyricsFullscreen(activity);
        assertTrue("Expected launchNativeLyricsFullscreen to succeed", launched);

        Field shellsField = LyricsActivityTakeoverHook.class.getDeclaredField("fullscreenShells");
        shellsField.setAccessible(true);
        WeakHashMap<Activity, NativeSpicyShellView> shells =
                (WeakHashMap<Activity, NativeSpicyShellView>) shellsField.get(takeover);
        NativeSpicyShellView shell = shells.get(activity);
        assertNotNull("Expected shell view mounted in dialog", shell);

        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull("Expected dialog to be shown", dialog);
        assertTrue(dialog.isShowing());

        // Exercise full measure -> layout -> draw cycle
        int wSpec = View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY);
        shell.measure(wSpec, hSpec);
        shell.layout(0, 0, 360, 640);
        Bitmap bmp = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bmp);
            shell.draw(canvas);
        } finally {
            bmp.recycle();
        }

        // Tick frame loop & idle looper tasks
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();

        // Back key dismisses dialog without finishing host activity
        boolean handled = takeover.dismissFullscreenDialog(activity);
        assertTrue(handled);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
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
    public void crashRecorderPersistsAndClearsError() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        SpicyExCrashRecorder.install(activity);
        SpicyExCrashRecorder.clear(activity);
        assertEquals("", SpicyExCrashRecorder.lastCrash(activity));

        SpicyExCrashRecorder.record("unit_test_where", new IllegalStateException("boom"));
        String recorded = SpicyExCrashRecorder.lastCrash(activity);
        assertTrue("Expected location in saved crash", recorded.contains("unit_test_where"));
        assertTrue("Expected exception in saved crash", recorded.contains("IllegalStateException: boom"));

        SpicyExCrashRecorder.clear(activity);
        assertEquals("", SpicyExCrashRecorder.lastCrash(activity));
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
}
