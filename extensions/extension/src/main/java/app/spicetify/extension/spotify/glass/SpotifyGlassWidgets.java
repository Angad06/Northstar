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
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.widget.Button;
import app.southstar21.extension.shared.bar.BarMenu;
import app.southstar21.extension.shared.settings.Fluid;
import app.spicetify.extension.spotify.theme.ThemeRuntime;

/**
 * Shared Liquid Glass drawables for toggles, sliders, and buttons ported from
 * {@code lullakhau/HexaGun} ({@code LiquidToggle.kt}, {@code LiquidSlider.kt},
 * {@code GlassProgressBar.kt}, and {@code LiquidButton.kt}) across both Spotify itself and
 * Northstar's Spicetify settings screens.
 * <p>
 * Keeps Android {@code Switch}/{@code SwitchCompat} and {@code SeekBar} widget classes intact
 * while rendering HexaGun's colors, refractive meniscus lens thumbs, level-driven pill-rounded
 * progress tracks (never flat-chopped by {@code ClipDrawable}), and GPU-safe soft drop shadows.
 */
public final class SpotifyGlassWidgets {
    private static final int STOCK_ACCENT = 0xFF1DB954;
    // Exact inactive track colors from HexaGun LiquidToggle.kt / LiquidSlider.kt:
    private static final int TRACK_OFF_DARK = 0x5C787880;   // #787880 @ 36%
    private static final int TRACK_OFF_LIGHT = 0x33787878;  // #787878 @ 20%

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

    /** Creates HexaGun's 64×28dp LiquidToggle track (#787880@36% dark / #787878@20% light off, accent on). */
    public static Drawable switchTrack(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable track = new StateListDrawable();
        track.addState(
                new int[]{android.R.attr.state_checked},
                new HexaGunTrackDrawable(density, 64f, 28f, accentColor, true, dark, false));
        track.addState(
                new int[0],
                new HexaGunTrackDrawable(density, 64f, 28f, dark ? TRACK_OFF_DARK : TRACK_OFF_LIGHT, false, dark, false));
        return track;
    }

    /** Creates HexaGun's LiquidToggle pill thumb (40×24dp white at rest → 44×28dp clear lens pressed). */
    public static Drawable switchThumb(Context context, boolean dark) {
        return switchThumb(context, resolveAccent(), dark);
    }

    public static Drawable switchThumb(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(
                new int[]{android.R.attr.state_pressed},
                new HexaGunLensThumbDrawable(density, 44f, 28f, true, dark, accentColor));
        thumb.addState(
                new int[0],
                new HexaGunLensThumbDrawable(density, 38f, 22f, false, dark, accentColor));
        return thumb;
    }

    /** Creates a sleek, non-clipping HexaGun SeekBar thumb (18dp white dot → 26dp clear lens held). */
    public static Drawable sliderThumb(Context context, boolean dark) {
        return sliderThumb(context, resolveAccent(), dark);
    }

    public static Drawable sliderThumb(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(
                new int[]{android.R.attr.state_pressed},
                new HexaGunLensThumbDrawable(density, 26f, 26f, true, dark, accentColor));
        thumb.addState(
                new int[0],
                new HexaGunLensThumbDrawable(density, 18f, 18f, false, dark, accentColor));
        return thumb;
    }

    /**
     * Creates a sleek 5.5dp rounded capsule SeekBar track with level-driven pill progress (never
     * flat-clipped at the leading edge like {@code ClipDrawable}).
     */
    public static Drawable sliderTrack(Context context, int accentColor, boolean dark) {
        float density = context.getResources().getDisplayMetrics().density;
        Drawable bg = new HexaGunTrackDrawable(density, 0f, 5.5f, dark ? TRACK_OFF_DARK : TRACK_OFF_LIGHT, false, dark, false);
        Drawable secondary = new HexaGunTrackDrawable(density, 0f, 5.5f, withAlpha(accentColor, 0x55), false, dark, true);
        Drawable progress = new HexaGunTrackDrawable(density, 0f, 5.5f, accentColor, true, dark, true);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bg, secondary, progress});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.secondaryProgress);
        layers.setId(2, android.R.id.progress);
        return layers;
    }

    /** Styles a settings/sheet Button with HexaGun's exact {@link HexaGunGlassDrawable.Mode#CAPSULE}. */
    public static void styleButton(Button button, boolean primary, boolean dark, int accentColor) {
        Context ctx = button.getContext();
        float density = button.getResources().getDisplayMetrics().density;
        int tint = primary ? accentColor : (dark ? 0xFF28282C : 0xFFE5E5EA);
        HexaGunGlassDrawable bg = new HexaGunGlassDrawable(
                HexaGunGlassDrawable.Mode.CAPSULE, button, density, 0f, dark, tint);
        bg.syncConfig(
                dark,
                tint,
                primary ? Math.max(0.62f, HexaGunGlassConfig.filmOpacity(ctx)) : HexaGunGlassConfig.filmOpacity(ctx),
                HexaGunGlassConfig.frostDp(ctx),
                HexaGunGlassConfig.vibrancy(ctx),
                HexaGunGlassConfig.ios27(ctx),
                HexaGunGlassConfig.frost(ctx),
                HexaGunGlassConfig.dispersion(ctx),
                HexaGunGlassConfig.quality(ctx),
                0f);
        button.setBackground(bg);
        button.setTextColor(primary ? Color.BLACK : (dark ? Color.WHITE : 0xFF121212));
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

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static final class HexaGunTrackDrawable extends Drawable {
        private final float density;
        private final float widthDp;
        private final float heightDp;
        private final int color;
        private final boolean active;
        private final boolean dark;
        private final boolean useLevel;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        HexaGunTrackDrawable(
                float density, float widthDp, float heightDp, int color,
                boolean active, boolean dark, boolean useLevel
        ) {
            this.density = Math.max(0.5f, density);
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.color = color;
            this.active = active;
            this.dark = dark;
            this.useLevel = useLevel;
            this.rim.setStyle(Paint.Style.STROKE);
            this.rim.setStrokeWidth(Math.max(1f, 0.75f * this.density));
        }

        @Override
        protected boolean onLevelChange(int level) {
            if (useLevel) {
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float h = Math.min(b.height(), Math.max(3f * density, heightDp * density));
            float cy = b.exactCenterY();
            float right = b.right;
            if (useLevel) {
                float frac = Math.max(0f, Math.min(1f, getLevel() / 10000f));
                if (frac <= 0.001f) return;
                right = b.left + Math.max(h, b.width() * frac);
                if (right > b.right) right = b.right;
            }
            rect.set(b.left, cy - h * 0.5f, right, cy + h * 0.5f);
            float r = Math.min(rect.width(), rect.height()) * 0.5f;

            int alpha = active ? Math.max(0xDE, Color.alpha(color)) : Color.alpha(color);
            fill.setColor(Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color)));
            canvas.drawRoundRect(rect, r, r, fill);

            // Unified hairline edge from HexaGun's GlassSurface.BarHighlightAlpha (0.30).
            float rimAlpha = active
                    ? HexaGunOptics.BAR_HIGHLIGHT_ALPHA * 1.15f
                    : HexaGunOptics.BAR_HIGHLIGHT_ALPHA * (dark ? 0.65f : 0.85f);
            rim.setColor(Color.argb(Math.round(rimAlpha * 255f), 255, 255, 255));
            float half = rim.getStrokeWidth() * 0.5f;
            if (rect.width() > rim.getStrokeWidth() * 2f && rect.height() > rim.getStrokeWidth() * 2f) {
                rect.inset(half, half);
                canvas.drawRoundRect(rect, Math.max(0f, r - half), Math.max(0f, r - half), rim);
            }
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
     * Exact visual port of HexaGun's {@code LiquidToggle} / {@code LiquidSlider} thumb:
     * solid crisp white capsule/circle with soft GPU-safe shadow at rest, transforming on press
     * into a clear refractive glass lens with thick horizontal white side meniscus, top/bottom
     * specular curve, and accent-tinted internal rim reflection.
     */
    private static final class HexaGunLensThumbDrawable extends Drawable {
        private final float density;
        private final float widthDp;
        private final float heightDp;
        private final boolean lens;
        private final boolean dark;
        private final int accentColor;
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint meniscus = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentRim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final RectF inner = new RectF();
        private final Matrix matrix = new Matrix();
        private final LinearGradient meniscusShader;
        private final LinearGradient rimShader;

        HexaGunLensThumbDrawable(float density, float widthDp, float heightDp, boolean lens, boolean dark, int accentColor) {
            this.density = Math.max(0.5f, density);
            this.widthDp = widthDp;
            this.heightDp = heightDp;
            this.lens = lens;
            this.dark = dark;
            this.accentColor = accentColor;
            this.rim.setStyle(Paint.Style.STROKE);
            this.rim.setStrokeWidth(Math.max(1f, 1.3f * this.density));
            this.accentRim.setStyle(Paint.Style.STROKE);
            this.accentRim.setStrokeWidth(Math.max(1f, 0.9f * this.density));
            this.meniscusShader = new LinearGradient(0f, 0f, 1f, 0f,
                    new int[]{
                            Color.argb(0xB8, 255, 255, 255), // 0.72
                            Color.argb(0x24, 255, 255, 255), // 0.14
                            Color.TRANSPARENT,
                            Color.argb(0x24, 255, 255, 255), // 0.14
                            Color.argb(0xB8, 255, 255, 255)  // 0.72
                    },
                    new float[]{0f, 0.18f, 0.50f, 0.82f, 1f}, Shader.TileMode.CLAMP);
            this.rimShader = new LinearGradient(0f, 0f, 0f, 1f,
                    new int[]{
                            Color.argb(0x9E, 255, 255, 255), // 0.62
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                            Color.argb(0x6B, 255, 255, 255)  // 0.42
                    },
                    new float[]{0f, 0.22f, 0.78f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float pad = 1.5f * density;
            float w = b.isEmpty() ? widthDp * density : Math.min(widthDp * density, Math.max(8f * density, b.width() - pad * 2f));
            float h = b.isEmpty() ? heightDp * density : Math.min(heightDp * density, Math.max(8f * density, b.height() - pad * 2f));
            float cx = b.isEmpty() ? w * 0.5f : b.exactCenterX();
            float cy = b.isEmpty() ? h * 0.5f : b.exactCenterY();
            box.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
            float r = Math.min(w, h) * 0.5f;

            // Soft GPU-safe drop shadow (avoids Paint.setShadowLayer artifacts on HW SeekBars).
            inner.set(box.left, box.top + density, box.right, box.bottom + density * 1.4f);
            shadow.setColor(Color.argb(dark ? 0x38 : 0x1A, 0, 0, 0));
            canvas.drawRoundRect(inner, r, r, shadow);

            // Body.
            fill.setColor(lens ? Color.argb(dark ? 0x2C : 0x42, 255, 255, 255) : Color.WHITE);
            canvas.drawRoundRect(box, r, r, fill);

            if (!lens) return;

            // Thick glossy white refractive side meniscus.
            matrix.setScale(Math.max(1f, box.width()), 1f);
            matrix.postTranslate(box.left, 0f);
            meniscusShader.setLocalMatrix(matrix);
            meniscus.setShader(meniscusShader);
            canvas.drawRoundRect(box, r, r, meniscus);

            // Top/bottom specular curve.
            matrix.setScale(1f, Math.max(1f, box.height()));
            matrix.postTranslate(0f, box.top);
            rimShader.setLocalMatrix(matrix);
            rim.setShader(rimShader);
            float half = rim.getStrokeWidth() * 0.5f;
            inner.set(box.left + half, box.top + half, box.right - half, box.bottom - half);
            canvas.drawRoundRect(inner, Math.max(0f, r - half), Math.max(0f, r - half), rim);

            // Subtle accent-tinted internal lens rim reflection.
            accentRim.setColor(withAlpha(accentColor, 0xA8));
            float aHalf = accentRim.getStrokeWidth() * 0.5f;
            inner.set(box.left + aHalf, box.top + aHalf, box.right - aHalf, box.bottom - aHalf);
            canvas.drawRoundRect(inner, Math.max(0f, r - aHalf), Math.max(0f, r - aHalf), accentRim);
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
}
