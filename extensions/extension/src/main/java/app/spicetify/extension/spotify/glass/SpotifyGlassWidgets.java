package app.spicetify.extension.spotify.glass;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.Button;
import app.southstar21.extension.shared.bar.BarMenu;
import app.southstar21.extension.shared.liquidglass.GlassyCapsule;
import app.southstar21.extension.shared.settings.Fluid;
import app.spicetify.extension.spotify.theme.ThemeRuntime;

/**
 * Shared southstar21-style Liquid Glass drawables for toggles, sliders, and buttons across both
 * Spotify itself and Northstar's Spicetify settings screens.
 * <p>
 * Keeps Android {@code Switch} and {@code SeekBar} widget types intact (preserving accessibility,
 * drag physics, and existing UI tests) while rendering iOS 26 Liquid Glass capsule tracks,
 * glowing white-to-glass lens thumbs (inspired by {@code GlassKnob}), and {@link GlassyCapsule}
 * button sheen. Also wires {@link Fluid#setControlStyle} so southstar21's {@code Fluid.PillSlider}
 * uses full AGSL magnifying lens thumbs when Liquid Glass is active.
 */
public final class SpotifyGlassWidgets {
    private static final int STOCK_ACCENT = 0xFF1DB954;

    private SpotifyGlassWidgets() {}

    /** Wires southstar21's Fluid control style & accent to match the active bar & theme. */
    public static void wireFluidControls() {
        try {
            Fluid.setControlStyle(() -> {
                try {
                    return BarMenu.style() == BarMenu.GLASS;
                } catch (Throwable ignored) {
                    return true;
                }
            });
            Fluid.setAccentSource(() -> {
                try {
                    return SpotifyBarApp.INSTANCE.badgeColor(true);
                } catch (Throwable ignored) {
                    return STOCK_ACCENT;
                }
            });
        } catch (Throwable ignored) {}
    }

    /** Creates an iOS 26 Liquid Glass switch track (grey frost off, tinted accent glass on). */
    public static Drawable switchTrack(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable track = new StateListDrawable();
        track.addState(
                new int[]{android.R.attr.state_checked},
                new GlassTrackDrawable(density, 60f, 28f, accentColor, true, dark));
        track.addState(
                new int[0],
                new GlassTrackDrawable(density, 60f, 28f, dark ? 0xFF39393D : 0xFFC4C4C9, false, dark));
        return track;
    }

    /** Creates an iOS 26 GlassKnob-inspired capsule thumb (white at rest, clear glass lens when pressed). */
    public static Drawable switchThumb(Context context, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(
                new int[]{android.R.attr.state_pressed},
                new GlassLensThumbDrawable(density, 40f, 28f, true, dark));
        thumb.addState(
                new int[0],
                new GlassLensThumbDrawable(density, 32f, 22f, false, dark));
        return thumb;
    }

    /** Creates an iOS 26 GlassKnob-inspired capsule thumb for SeekBars and playback scrubbers. */
    public static Drawable sliderThumb(Context context, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(
                new int[]{android.R.attr.state_pressed},
                new GlassLensThumbDrawable(density, 38f, 26f, true, dark));
        thumb.addState(
                new int[0],
                new GlassLensThumbDrawable(density, 26f, 18f, false, dark));
        return thumb;
    }

    /** Creates a frosted glass track with glowing fill for SeekBars and playback scrubbers. */
    public static Drawable sliderTrack(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        Drawable bg = new GlassTrackDrawable(density, 0f, 5.5f, dark ? 0x80FFFFFF : 0x55000000, false, dark);
        Drawable secondary = new ClipDrawable(
                new GlassTrackDrawable(density, 0f, 5.5f, dark ? 0x55FFFFFF : 0x33000000, false, dark),
                Gravity.START, ClipDrawable.HORIZONTAL);
        Drawable progress = new ClipDrawable(
                new GlassTrackDrawable(density, 0f, 5.5f, accentColor, true, dark),
                Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bg, secondary, progress});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.secondaryProgress);
        layers.setId(2, android.R.id.progress);
        return layers;
    }

    /** Styles a settings/sheet Button with southstar21's GlassyCapsule sheen and crisp specular rim. */
    public static void styleButton(Button button, boolean primary, boolean dark, int accentColor) {
        float density = button.getResources().getDisplayMetrics().density;
        if (primary) {
            button.setBackground(new GlassButtonDrawable(density, accentColor, true, dark));
            button.setTextColor(Color.BLACK);
        } else {
            int neutral = dark ? 0xFF28282C : 0xFFE5E5EA;
            button.setBackground(new GlassButtonDrawable(density, neutral, false, dark));
            button.setTextColor(dark ? Color.WHITE : 0xFF121212);
        }
        button.setElevation(Math.max(button.getElevation(), (primary ? 4f : 2f) * density));
    }

    public static int resolveAccent() {
        try {
            return ThemeRuntime.color("button", STOCK_ACCENT);
        } catch (Throwable ignored) {
            return STOCK_ACCENT;
        }
    }

    public static int resolveTextTint(ColorStateList list, int fallback) {
        return list == null ? fallback : list.getDefaultColor();
    }

    private static final class GlassTrackDrawable extends Drawable {
        private final float density;
        private final float widthDp;
        private final float heightDp;
        private final int color;
        private final boolean active;
        private final boolean dark;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        GlassTrackDrawable(float density, float widthDp, float heightDp, int color, boolean active, boolean dark) {
            this.density = Math.max(0.5f, density);
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.color = color;
            this.active = active;
            this.dark = dark;
            this.rim.setStyle(Paint.Style.STROKE);
            this.rim.setStrokeWidth(Math.max(1f, 0.85f * this.density));
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float h = Math.min(b.height(), Math.max(4f * density, heightDp * density));
            float cy = b.exactCenterY();
            rect.set(b.left, cy - h * 0.5f, b.right, cy + h * 0.5f);
            float r = h * 0.5f;

            int alpha = active ? Math.max(0xCC, Color.alpha(color)) : (widthDp > 0f ? 0xB8 : Color.alpha(color));
            fill.setColor(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)));
            canvas.drawRoundRect(rect, r, r, fill);

            rim.setColor(Color.argb(active ? 0x7A : (dark ? 0x4C : 0x60), 255, 255, 255));
            float half = rim.getStrokeWidth() * 0.5f;
            rect.inset(half, half);
            canvas.drawRoundRect(rect, Math.max(0f, r - half), Math.max(0f, r - half), rim);
        }

        @Override
        public int getIntrinsicWidth() {
            return widthDp <= 0f ? -1 : Math.round(widthDp * density);
        }

        @Override
        public int getIntrinsicHeight() {
            return Math.round(heightDp * density);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Inspired by southstar21's {@code GlassKnob}: glowing white capsule with shadow at rest,
     * expanding into a clear refractive-looking frosted lens with bright specular top/bottom
     * edge highlights while held or dragged.
     */
    private static final class GlassLensThumbDrawable extends Drawable {
        private final float density;
        private final float widthDp;
        private final float heightDp;
        private final boolean lens;
        private final boolean dark;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final RectF glossBox = new RectF();
        private final Matrix matrix = new Matrix();
        private LinearGradient glossShader;
        private LinearGradient rimShader;

        GlassLensThumbDrawable(float density, float widthDp, float heightDp, boolean lens, boolean dark) {
            this.density = Math.max(0.5f, density);
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.lens = lens;
            this.dark = dark;
            this.rim.setStyle(Paint.Style.STROKE);
            this.rim.setStrokeWidth(Math.max(1f, (lens ? 1.25f : 0.85f) * this.density));
            this.glossShader = new LinearGradient(0, 0, 0, 1,
                    Color.argb(lens ? 0x90 : 0x55, 255, 255, 255),
                    Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP);
            this.rimShader = new LinearGradient(0, 0, 0, 1,
                    new int[]{
                            Color.argb(lens ? 0xF0 : 0xC0, 255, 255, 255),
                            Color.argb(lens ? 0x35 : 0x20, 255, 255, 255),
                            Color.argb(lens ? 0xA8 : 0x70, 255, 255, 255)
                    },
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = widthDp * density;
            float h = heightDp * density;
            float cx = b.isEmpty() ? w * 0.5f : b.exactCenterX();
            float cy = b.isEmpty() ? h * 0.5f : b.exactCenterY();
            box.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
            float r = Math.min(w, h) * 0.5f;

            // Shadow + body.
            fill.setColor(lens ? Color.argb(dark ? 0x58 : 0x7A, 255, 255, 255) : Color.WHITE);
            fill.setShadowLayer((lens ? 6f : 3f) * density, 0f, (lens ? 2f : 1f) * density,
                    Color.argb(dark ? 0x80 : 0x44, 0, 0, 0));
            canvas.drawRoundRect(box, r, r, fill);
            fill.clearShadowLayer();

            // Upper glass gloss reflection.
            float gx = Math.min(r * 0.35f, 4f * density);
            glossBox.set(box.left + gx, box.top + density, box.right - gx, box.centerY());
            matrix.setScale(1f, Math.max(1f, glossBox.height()));
            matrix.postTranslate(0f, glossBox.top);
            glossShader.setLocalMatrix(matrix);
            gloss.setShader(glossShader);
            canvas.drawRoundRect(glossBox, glossBox.height() * 0.5f, glossBox.height() * 0.5f, gloss);

            // Specular rim.
            matrix.setScale(1f, Math.max(1f, box.height()));
            matrix.postTranslate(0f, box.top);
            rimShader.setLocalMatrix(matrix);
            rim.setShader(rimShader);
            float half = rim.getStrokeWidth() * 0.5f;
            glossBox.set(box.left + half, box.top + half, box.right - half, box.bottom - half);
            canvas.drawRoundRect(glossBox, Math.max(0f, r - half), Math.max(0f, r - half), rim);
        }

        @Override
        public int getIntrinsicWidth() {
            return Math.round(widthDp * density);
        }

        @Override
        public int getIntrinsicHeight() {
            return Math.round(heightDp * density);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Pill button backed by southstar21's {@link GlassyCapsule} with optional vibrant accent tint. */
    private static final class GlassButtonDrawable extends Drawable {
        private final float density;
        private final int tint;
        private final boolean primary;
        private final boolean dark;
        private final GlassyCapsule capsule = new GlassyCapsule();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean pressed;

        GlassButtonDrawable(float density, int tint, boolean primary, boolean dark) {
            this.density = Math.max(0.5f, density);
            this.tint = tint;
            this.primary = primary;
            this.dark = dark;
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean next = false;
            if (state != null) {
                for (int s : state) {
                    if (s == android.R.attr.state_pressed) {
                        next = true;
                        break;
                    }
                }
            }
            if (next != pressed) {
                pressed = next;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            rect.set(b);
            float r = Math.min(rect.width(), rect.height()) * 0.5f;
            int alpha = primary ? (pressed ? 0xEE : 0xD4) : (pressed ? 0xAA : 0x76);
            fill.setColor(Color.argb(alpha, Color.red(tint), Color.green(tint), Color.blue(tint)));
            canvas.drawRoundRect(rect, r, r, fill);
            capsule.draw(canvas, rect, r, dark, primary ? 0.65f : (pressed ? 1.0f : 0.85f), density);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
