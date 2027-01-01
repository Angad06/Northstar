package androidx.swiperefreshlayout.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;

/** Lightweight Material-style indeterminate circular progress spinner with zero AndroidX dependency. */
public class CircularProgressDrawable extends Drawable implements Animatable {
    public static final int DEFAULT = 1;
    public static final int LARGE = 0;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();
    private final float density;
    private int[] colors = {0xFFFFFFFF};
    private int colorIndex;
    private float strokeWidthPx;
    private float centerRadiusPx;
    private float rotationDeg;
    private float sweepDeg = 72f;
    private ValueAnimator animator;
    private boolean running;

    public CircularProgressDrawable(Context context) {
        density = context != null ? context.getResources().getDisplayMetrics().density : 1f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setStyle(DEFAULT);
    }

    public void setStyle(int size) {
        if (size == LARGE) {
            strokeWidthPx = 3f * density;
            centerRadiusPx = 11f * density;
        } else {
            strokeWidthPx = 2.5f * density;
            centerRadiusPx = 7.5f * density;
        }
        paint.setStrokeWidth(strokeWidthPx);
        invalidateSelf();
    }

    public void setStrokeWidth(float strokeWidth) {
        strokeWidthPx = strokeWidth;
        paint.setStrokeWidth(strokeWidthPx);
        invalidateSelf();
    }

    public float getStrokeWidth() {
        return strokeWidthPx;
    }

    public void setCenterRadius(float radius) {
        centerRadiusPx = radius;
        invalidateSelf();
    }

    public float getCenterRadius() {
        return centerRadiusPx;
    }

    public void setStrokeCap(Paint.Cap cap) {
        paint.setStrokeCap(cap);
        invalidateSelf();
    }

    public void setColorSchemeColors(int... scheme) {
        if (scheme != null && scheme.length > 0) {
            colors = scheme.clone();
            colorIndex = 0;
            paint.setColor(colors[0]);
            invalidateSelf();
        }
    }

    public void setStartEndTrim(float start, float end) {
        sweepDeg = Math.max(15f, Math.abs(end - start) * 360f);
        invalidateSelf();
    }

    public void setProgressRotation(float rotation) {
        rotationDeg = rotation * 360f;
        invalidateSelf();
    }

    public void setArrowEnabled(boolean enabled) {
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        float size = Math.min(bounds.width(), bounds.height());
        float inset = Math.max(strokeWidthPx * 0.5f, (size - centerRadiusPx * 2f) * 0.5f);
        float cx = bounds.exactCenterX();
        float cy = bounds.exactCenterY();
        float radius = Math.max(1f, Math.min(centerRadiusPx, size * 0.5f - strokeWidthPx * 0.5f));
        if (radius <= 0f) radius = Math.max(1f, size * 0.5f - inset);
        arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        paint.setColor(colors[colorIndex % colors.length]);
        canvas.save();
        canvas.rotate(rotationDeg, cx, cy);
        canvas.drawArc(arcBounds, -90f, sweepDeg, false, paint);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return paint.getAlpha();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public void start() {
        if (running) return;
        running = true;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1332L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                rotationDeg = t * 720f;
                float wave = (float) Math.sin(t * Math.PI);
                sweepDeg = 28f + wave * 230f;
                invalidateSelf();
            });
        }
        animator.start();
    }

    @Override
    public void stop() {
        running = false;
        if (animator != null) animator.cancel();
        invalidateSelf();
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
