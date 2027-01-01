package app.spicetify.extension.spotify.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import app.southstar21.extension.shared.bar.BarSettings;
import app.southstar21.extension.shared.liquidglass.GlassShaders;
import app.southstar21.extension.shared.liquidglass.GlassyCapsule;
import java.lang.ref.WeakReference;

/**
 * Reusable Liquid Glass drawable built directly on southstar21's {@link GlassyCapsule} and
 * {@link GlassShaders} engine:
 * <ul>
 *   <li>{@link Mode#SURFACE}: Real live backdrop blur ({@code RenderNode} + {@code RenderEffect},
 *       Android 12+) with AGSL edge refraction ({@link GlassShaders#KYANT_REFRACTION}, Android 13+),
 *       theme-matched translucent frost, and southstar21 {@link GlassyCapsule} sheen/rim. No clipped
 *       internal shadow — relies on hardware {@code View.setElevation} so edges never slice art.</li>
 *   <li>{@link Mode#CAPSULE}: Fast southstar21 {@link GlassyCapsule} frosted pill/circle with
 *       press-state shimmer and theme-aware tint.</li>
 *   <li>{@link Mode#RIM_OVERLAY}: Transparent-center specular sheen + crisp rim overlay so vibrant
 *       theme accent Play buttons, active chips, and Compose artwork stay crystal clear.</li>
 * </ul>
 */
public final class SpotifyGlassSurfaceDrawable extends Drawable {
    public enum Mode {
        SURFACE,
        CAPSULE,
        RIM_OVERLAY
    }

    private static final ThreadLocal<Boolean> RECORDING_BACKDROP = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final Mode mode;
    private final float density;
    private float cornerRadiusDp; // <= 0 means full capsule / circle (min(w, h) / 2)
    private final WeakReference<View> hostRef;

    private final GlassyCapsule glassCapsule = new GlassyCapsule();
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawRect = new RectF();
    private final RectF glossRect = new RectF();
    private final RectF rimRect = new RectF();
    private final Path clipPath = new Path();
    private final Matrix matrix = new Matrix();

    private LinearGradient glossShader;
    private LinearGradient rimShader;
    private int shaderIntensity = -1;
    private boolean shaderDark;
    private boolean shaderPressed;
    private float shaderAlpha = -1f;

    private float alphaScale = 1f;
    private boolean pressed;
    private boolean dark = true;
    private int tintColor = 0xFF1C1C1E;
    private int intensityPercent = 65; // 0..100
    private int blurOverrideDp = -1; // >= 0 overrides default

    // Live RenderNode backdrop (SURFACE mode, Android 12+ hardware canvas).
    private RenderNode backdropNode;
    private RenderNode refractNode;
    private RenderNode clipNode;
    private RenderEffect cachedBlur;
    private RenderEffect cachedRefract;
    private int lastBlurPx = -1;
    private int lastRefractStrength = -1;
    private int lastNodeW = -1;
    private int lastNodeH = -1;
    private float lastNodeRadius = -1f;

    public SpotifyGlassSurfaceDrawable(
            Mode mode,
            View host,
            float density,
            float cornerRadiusDp,
            boolean dark,
            int tintColor,
            int intensityPercent
    ) {
        this(mode, host, density, cornerRadiusDp, dark, tintColor, intensityPercent, -1);
    }

    public SpotifyGlassSurfaceDrawable(
            Mode mode,
            View host,
            float density,
            float cornerRadiusDp,
            boolean dark,
            int tintColor,
            int intensityPercent,
            int blurOverrideDp
    ) {
        this.mode = mode;
        this.hostRef = host == null ? null : new WeakReference<>(host);
        this.density = Math.max(0.5f, density);
        this.cornerRadiusDp = cornerRadiusDp;
        this.dark = dark;
        this.tintColor = tintColor;
        this.intensityPercent = clamp(intensityPercent, 0, 100);
        this.blurOverrideDp = blurOverrideDp;
    }

    public Mode mode() {
        return mode;
    }

    public void updateAppearance(boolean dark, int tintColor, int intensityPercent, float cornerRadiusDp, int blurOverrideDp) {
        int clamped = clamp(intensityPercent, 0, 100);
        if (this.dark == dark
                && this.tintColor == tintColor
                && this.intensityPercent == clamped
                && Math.abs(this.cornerRadiusDp - cornerRadiusDp) < 0.25f
                && this.blurOverrideDp == blurOverrideDp) {
            return;
        }
        this.dark = dark;
        this.tintColor = tintColor;
        this.intensityPercent = clamped;
        this.cornerRadiusDp = cornerRadiusDp;
        this.blurOverrideDp = blurOverrideDp;
        glossShader = null;
        rimShader = null;
        invalidateSelf();
    }

    private float resolveRadius(RectF rect) {
        float maxR = Math.min(rect.width(), rect.height()) * 0.5f;
        if (cornerRadiusDp <= 0f) return maxR;
        return Math.min(cornerRadiusDp * density, maxR);
    }

    private float factor() {
        // Maps 0..100% intensity smoothly to 0.35..1.25.
        return 0.35f + (intensityPercent / 100f) * 0.90f;
    }

    @Override
    public boolean isStateful() {
        return mode == Mode.CAPSULE || mode == Mode.RIM_OVERLAY;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean nextPressed = false;
        if (state != null) {
            for (int s : state) {
                if (s == android.R.attr.state_pressed) {
                    nextPressed = true;
                    break;
                }
            }
        }
        if (nextPressed != pressed) {
            pressed = nextPressed;
            glossShader = null;
            rimShader = null;
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        drawRect.set(b);
        if (drawRect.width() <= 2f || drawRect.height() <= 2f) return;

        float radius = resolveRadius(drawRect);
        float f = factor();

        boolean backdropDrawn = false;
        if (mode == Mode.SURFACE && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropDrawn = tryDrawLiveBackdrop(canvas, drawRect, radius);
        }

        if (mode == Mode.SURFACE || mode == Mode.CAPSULE) {
            int baseAlpha;
            if (mode == Mode.SURFACE) {
                baseAlpha = backdropDrawn
                        ? Math.round(0x36 + (intensityPercent / 100f) * 0x52)
                        : Math.round(0x7A + (intensityPercent / 100f) * 0x4A);
            } else {
                baseAlpha = dark
                        ? Math.round(0x34 + (intensityPercent / 100f) * 0x4A)
                        : Math.round(0x52 + (intensityPercent / 100f) * 0x4C);
            }
            if (pressed) baseAlpha = Math.min(230, baseAlpha + 0x26);
            fillPaint.setShader(null);
            fillPaint.setColor(Color.argb(
                    Math.round(clamp(baseAlpha, 0, 255) * alphaScale),
                    Color.red(tintColor),
                    Color.green(tintColor),
                    Color.blue(tintColor)));
            canvas.drawRoundRect(drawRect, radius, radius, fillPaint);

            // Real southstar21 GlassyCapsule highlight, upper gloss band, and bright top rim.
            float capsuleAlpha = Math.min(1f, (mode == Mode.SURFACE ? 0.72f : 0.90f) * f * alphaScale
                    * (pressed ? 1.25f : 1f));
            glassCapsule.draw(canvas, drawRect, radius, dark, capsuleAlpha, density);
            return;
        }

        // RIM_OVERLAY: transparent center so accent Play button colors & Compose content stay crisp.
        ensureOverlayShaders(f);
        float padX = Math.min(radius * 0.42f, 8f * density);
        float top = drawRect.top + density;
        float bottom = drawRect.top + drawRect.height() * 0.44f;
        if (bottom > top + 1f && drawRect.right - padX > drawRect.left + padX + 1f) {
            glossRect.set(drawRect.left + padX, top, drawRect.right - padX, bottom);
            matrix.setScale(1f, Math.max(1f, glossRect.height()));
            matrix.postTranslate(0f, glossRect.top);
            glossShader.setLocalMatrix(matrix);
            glossPaint.setShader(glossShader);
            canvas.drawRoundRect(glossRect, glossRect.height() * 0.55f, glossRect.height() * 0.55f, glossPaint);
        }

        float stroke = Math.max(1f, 1.15f * density);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(stroke);
        matrix.setScale(1f, Math.max(1f, drawRect.height()));
        matrix.postTranslate(0f, drawRect.top);
        rimShader.setLocalMatrix(matrix);
        rimPaint.setShader(rimShader);
        float half = stroke * 0.5f;
        rimRect.set(drawRect.left + half, drawRect.top + half, drawRect.right - half, drawRect.bottom - half);
        canvas.drawRoundRect(rimRect, Math.max(0f, radius - half), Math.max(0f, radius - half), rimPaint);
    }

    private void ensureOverlayShaders(float f) {
        if (glossShader != null
                && shaderIntensity == intensityPercent
                && shaderDark == dark
                && shaderPressed == pressed
                && shaderAlpha == alphaScale) {
            return;
        }
        shaderIntensity = intensityPercent;
        shaderDark = dark;
        shaderPressed = pressed;
        shaderAlpha = alphaScale;
        float boost = pressed ? 1.35f : 1f;
        glossShader = new LinearGradient(0, 0, 0, 1,
                Color.argb(Math.round(Math.min(255, 0x4C * alphaScale * f * boost)), 255, 255, 255),
                Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP);
        rimShader = new LinearGradient(0, 0, 0, 1,
                new int[]{
                        Color.argb(Math.round(Math.min(255, 0xC4 * alphaScale * f * boost)), 255, 255, 255),
                        Color.argb(Math.round(Math.min(255, 0x24 * alphaScale * f)), 255, 255, 255),
                        Color.argb(Math.round(Math.min(255, 0x6A * alphaScale * f)), 255, 255, 255)
                },
                new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
    }

    private boolean tryDrawLiveBackdrop(Canvas canvas, RectF rect, float radius) {
        if (Boolean.TRUE.equals(RECORDING_BACKDROP.get())) return false;
        View host = hostRef == null ? null : hostRef.get();
        if (host == null || !host.isAttachedToWindow()) return false;
        ViewParent p = host.getParent();
        if (!(p instanceof ViewGroup)) return false;
        ViewGroup parent = (ViewGroup) p;
        int hostIndex = parent.indexOfChild(host);
        if (hostIndex <= 0) return false;

        int w = Math.round(rect.width());
        int h = Math.round(rect.height());
        if (w <= 4 || h <= 4) return false;

        try {
            if (backdropNode == null) {
                backdropNode = new RenderNode("NorthstarGlassBackdrop");
                backdropNode.setUseCompositingLayer(true, null);
                refractNode = new RenderNode("NorthstarGlassRefract");
                clipNode = new RenderNode("NorthstarGlassClip");
            }
            float originX = host.getLeft() + host.getTranslationX() + rect.left;
            float originY = host.getTop() + host.getTranslationY() + rect.top;

            backdropNode.setPosition(0, 0, w, h);
            var rc = backdropNode.beginRecording(w, h);
            RECORDING_BACKDROP.set(Boolean.TRUE);
            try {
                rc.translate(-originX, -originY);
                for (int i = 0; i < hostIndex; i++) {
                    View sibling = parent.getChildAt(i);
                    if (sibling == null || sibling.getVisibility() != View.VISIBLE || sibling.getAlpha() <= 0.01f) {
                        continue;
                    }
                    if (sibling.getRight() + sibling.getTranslationX() < originX
                            || sibling.getLeft() + sibling.getTranslationX() > originX + w
                            || sibling.getBottom() + sibling.getTranslationY() < originY
                            || sibling.getTop() + sibling.getTranslationY() > originY + h) {
                        continue;
                    }
                    int save = rc.save();
                    rc.translate(sibling.getLeft() + sibling.getTranslationX(),
                            sibling.getTop() + sibling.getTranslationY());
                    sibling.draw(rc);
                    rc.restoreToCount(save);
                }
                rc.drawColor(dark ? Color.BLACK : Color.WHITE, PorterDuff.Mode.DST_OVER);
            } finally {
                RECORDING_BACKDROP.set(Boolean.FALSE);
                backdropNode.endRecording();
            }

            int blurPx = resolveBlurPx();
            int refractStrength = resolveRefractStrength();
            ensureEffects(w, h, radius, blurPx, refractStrength);
            backdropNode.setRenderEffect(cachedBlur);

            RenderNode source = backdropNode;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cachedRefract != null && refractNode != null) {
                refractNode.setPosition(0, 0, w, h);
                var gc = refractNode.beginRecording(w, h);
                gc.drawRenderNode(backdropNode);
                refractNode.endRecording();
                refractNode.setRenderEffect(cachedRefract);
                source = refractNode;
            }

            clipNode.setPosition(0, 0, w, h);
            var cc = clipNode.beginRecording(w, h);
            clipPath.reset();
            clipPath.addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW);
            cc.clipPath(clipPath);
            cc.drawRenderNode(source);
            clipNode.endRecording();

            int save = canvas.save();
            canvas.translate(rect.left, rect.top);
            canvas.drawRenderNode(clipNode);
            canvas.restoreToCount(save);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private int resolveBlurPx() {
        int dp = blurOverrideDp;
        if (dp < 0) {
            try {
                dp = BarSettings.BLUR_RADIUS.get();
            } catch (Throwable ignored) {
                dp = 14;
            }
            dp = Math.max(dp, 12);
        }
        return Math.round(clamp(dp, 0, 36) * density);
    }

    private int resolveRefractStrength() {
        try {
            return clamp(BarSettings.REFRACTION.get(), 0, 100);
        } catch (Throwable ignored) {
            return SpotifyGlassDefaults.defaultRefractionPercent();
        }
    }

    private void ensureEffects(int w, int h, float radius, int blurPx, int refractStrength) {
        if (blurPx != lastBlurPx) {
            lastBlurPx = blurPx;
            cachedBlur = blurPx > 0
                    ? RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                    : null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && (w != lastNodeW || h != lastNodeH || Math.abs(radius - lastNodeRadius) > 0.5f
                || refractStrength != lastRefractStrength)) {
            lastNodeW = w;
            lastNodeH = h;
            lastNodeRadius = radius;
            lastRefractStrength = refractStrength;
            if (refractStrength <= 0) {
                cachedRefract = null;
            } else {
                try {
                    String src = "uniform shader content;\n"
                            + "uniform float2 size;\n"
                            + "uniform float radius;\n"
                            + "uniform float band;\n"
                            + "uniform float amount;\n"
                            + "uniform float chromaticAberration;\n"
                            + GlassShaders.KYANT_ROUNDED_RECT
                            + "half4 main(float2 coord) {\n"
                            + "  float2 halfSize = size * 0.5;\n"
                            + "  float2 c = coord - halfSize;\n"
                            + "  float sd = sdRoundedRect(c, halfSize, radius);\n"
                            + "  float2 grad = gradSdRoundedRect(c, halfSize, radius);\n"
                            + "  float2 base = coord;\n"
                            + GlassShaders.KYANT_REFRACTION
                            + "  return color;\n"
                            + "}\n";
                    RuntimeShader shader = new RuntimeShader(src);
                    shader.setFloatUniform("size", (float) w, (float) h);
                    shader.setFloatUniform("radius", radius);
                    shader.setFloatUniform("band", Math.max(8f, Math.min(radius, 18f * density)));
                    shader.setFloatUniform("amount", (refractStrength / 100f) * 14f * density);
                    shader.setFloatUniform("chromaticAberration", (refractStrength / 100f) * 0.30f);
                    cachedRefract = RenderEffect.createRuntimeShaderEffect(shader, "content");
                } catch (Throwable ignored) {
                    cachedRefract = null;
                }
            }
        }
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float maxR = Math.min(b.width(), b.height()) * 0.5f;
        float r = cornerRadiusDp <= 0f ? maxR : Math.min(cornerRadiusDp * density, maxR);
        outline.setRoundRect(b.left, b.top, b.right, b.bottom, r);
        outline.setAlpha(0.75f);
    }

    @Override
    public void setAlpha(int alpha) {
        alphaScale = clamp(alpha, 0, 255) / 255f;
        glossShader = null;
        rimShader = null;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        glossPaint.setColorFilter(colorFilter);
        rimPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
