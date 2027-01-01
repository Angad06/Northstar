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
import java.lang.ref.WeakReference;

/**
 * Reusable iOS 26 / Figma-style Liquid Glass drawable for Spotify surfaces, mini-player,
 * circular icon buttons, action pills, filter chips, and glossy accent play buttons.
 * <p>
 * <ul>
 *   <li>{@link Mode#SURFACE}: Real live backdrop blur ({@code RenderNode} + {@code RenderEffect},
 *       Android 12+) with AGSL edge refraction ({@link GlassShaders#KYANT_REFRACTION}, Android 13+),
 *       theme-matched translucent frost, upper specular gloss band, multi-stop crisp rim, and
 *       soft floating drop shadow.</li>
 *   <li>{@link Mode#CAPSULE}: Lightweight cached-shader Liquid Glass capsule/circle for buttons
 *       and pills with frosted translucent body, specular gloss, crisp rim, and press highlight.</li>
 *   <li>{@link Mode#RIM_OVERLAY}: Transparent-center foreground sheen + specular rim so vibrant
 *       theme accent Play buttons and Compose-drawn mini-player text/artwork keep full clarity.</li>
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
    private final float cornerRadiusDp; // <= 0 means full capsule / circle (min(w, h) / 2)
    private final float horizontalInsetPx;
    private final WeakReference<View> hostRef;

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawRect = new RectF();
    private final RectF glossRect = new RectF();
    private final RectF rimRect = new RectF();
    private final Path clipPath = new Path();
    private final Matrix matrix = new Matrix();

    private LinearGradient bodyShader;
    private LinearGradient glossShader;
    private LinearGradient rimShader;
    private int shaderTint;
    private int shaderIntensity = -1;
    private boolean shaderDark;
    private boolean shaderPressed;
    private float shaderAlpha = -1f;

    private float alphaScale = 1f;
    private boolean pressed;
    private boolean dark = true;
    private int tintColor = 0xFF1C1C1E;
    private int intensity = 1; // 0 = Subtle, 1 = Balanced, 2 = Vivid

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
            float horizontalInsetPx,
            boolean dark,
            int tintColor,
            int intensity
    ) {
        this.mode = mode;
        this.hostRef = host == null ? null : new WeakReference<>(host);
        this.density = Math.max(0.5f, density);
        this.cornerRadiusDp = cornerRadiusDp;
        this.horizontalInsetPx = Math.max(0f, horizontalInsetPx);
        this.dark = dark;
        this.tintColor = tintColor;
        this.intensity = clamp(intensity, 0, 2);
    }

    public Mode mode() {
        return mode;
    }

    public void updateAppearance(boolean dark, int tintColor, int intensity) {
        int clamped = clamp(intensity, 0, 2);
        if (this.dark == dark && this.tintColor == tintColor && this.intensity == clamped) return;
        this.dark = dark;
        this.tintColor = tintColor;
        this.intensity = clamped;
        invalidateShaders();
        invalidateSelf();
    }

    private void invalidateShaders() {
        bodyShader = null;
        glossShader = null;
        rimShader = null;
    }

    private float resolveRadius(RectF rect) {
        float maxR = Math.min(rect.width(), rect.height()) * 0.5f;
        if (cornerRadiusDp <= 0f) return maxR;
        return Math.min(cornerRadiusDp * density, maxR);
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
            invalidateShaders();
            invalidateSelf();
            return true;
        }
        return false;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;

        float inset = Math.min(horizontalInsetPx, b.width() * 0.15f);
        drawRect.set(b.left + inset, b.top, b.right - inset, b.bottom);
        if (drawRect.width() <= 2f || drawRect.height() <= 2f) return;

        float radius = resolveRadius(drawRect);
        ensureShaders();

        boolean backdropDrawn = false;
        if (mode == Mode.SURFACE && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropDrawn = tryDrawLiveBackdrop(canvas, drawRect, radius);
        }

        if (mode == Mode.SURFACE || mode == Mode.CAPSULE) {
            drawShadow(canvas, drawRect, radius, mode == Mode.SURFACE);
            drawBody(canvas, drawRect, radius, backdropDrawn);
        }

        drawGloss(canvas, drawRect, radius);
        drawInnerRim(canvas, drawRect, radius);
        drawOuterRim(canvas, drawRect, radius);
    }

    private void drawShadow(Canvas canvas, RectF rect, float radius, boolean larger) {
        float strength = intensityFactor();
        int alpha = Math.round((dark ? (larger ? 0x52 : 0x36) : (larger ? 0x26 : 0x16)) * alphaScale * strength);
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.argb(Math.min(255, alpha), 0, 0, 0));
        float shadowRadius = (larger ? 10f : 4f) * density;
        float shadowDy = (larger ? 4f : 1.5f) * density;
        shadowPaint.setShadowLayer(shadowRadius, 0f, shadowDy, shadowPaint.getColor());
        canvas.drawRoundRect(rect, radius, radius, shadowPaint);
        shadowPaint.clearShadowLayer();
    }

    private void drawBody(Canvas canvas, RectF rect, float radius, boolean hasLiveBackdrop) {
        int baseAlpha;
        if (mode == Mode.SURFACE) {
            baseAlpha = hasLiveBackdrop
                    ? (intensity == 0 ? 0x58 : intensity == 2 ? 0x8A : 0x70)
                    : (intensity == 0 ? 0x9E : intensity == 2 ? 0xC8 : 0xB4);
        } else {
            // CAPSULE buttons & pills: sleek translucent frost over whatever is behind them.
            baseAlpha = dark
                    ? (intensity == 0 ? 0x42 : intensity == 2 ? 0x78 : 0x5C)
                    : (intensity == 0 ? 0x62 : intensity == 2 ? 0x9A : 0x7E);
        }
        if (pressed) {
            baseAlpha = Math.min(235, baseAlpha + 0x26);
        }
        int tinted = Color.argb(
                Math.round(baseAlpha * alphaScale),
                Color.red(tintColor),
                Color.green(tintColor),
                Color.blue(tintColor));
        fillPaint.setShader(null);
        fillPaint.setColor(tinted);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        // Top-to-bottom specular body wash.
        placeVertical(fillPaint, bodyShader, rect.top, rect.bottom);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
    }

    private void drawGloss(Canvas canvas, RectF rect, float radius) {
        float padX = Math.min(radius * 0.42f, mode == Mode.SURFACE ? 10f * density : 5f * density);
        float top = rect.top + (mode == Mode.SURFACE ? 1.5f : 1f) * density;
        float bottom = rect.top + rect.height() * (mode == Mode.SURFACE ? 0.42f : 0.50f);
        if (bottom <= top + 1f || rect.right - padX <= rect.left + padX + 1f) return;

        glossRect.set(rect.left + padX, top, rect.right - padX, bottom);
        float gr = Math.min(radius, glossRect.height() * 0.65f);
        placeVertical(glossPaint, glossShader, glossRect.top, glossRect.bottom);
        canvas.drawRoundRect(glossRect, gr, gr, glossPaint);
    }

    private void drawInnerRim(Canvas canvas, RectF rect, float radius) {
        if (mode != Mode.SURFACE && intensity == 0) return;
        float stroke = Math.max(1f, (mode == Mode.SURFACE ? 1.25f : 0.9f) * density);
        innerGlowPaint.setStyle(Paint.Style.STROKE);
        innerGlowPaint.setStrokeWidth(stroke);
        int innerAlpha = Math.round((dark ? (mode == Mode.SURFACE ? 0x26 : 0x1A) : 0x38)
                * alphaScale * intensityFactor());
        innerGlowPaint.setColor(Color.argb(Math.min(255, innerAlpha), 255, 255, 255));
        float inset = stroke * 1.35f;
        rimRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset);
        canvas.drawRoundRect(rimRect, Math.max(0f, radius - inset), Math.max(0f, radius - inset), innerGlowPaint);
    }

    private void drawOuterRim(Canvas canvas, RectF rect, float radius) {
        float stroke = Math.max(1f, (mode == Mode.SURFACE ? 1.15f : 0.95f) * density);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(stroke);
        placeVertical(rimPaint, rimShader, rect.top, rect.bottom);
        float half = stroke * 0.5f;
        rimRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half);
        canvas.drawRoundRect(rimRect, Math.max(0f, radius - half), Math.max(0f, radius - half), rimPaint);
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
                backdropNode = new RenderNode("NorthstarGlassSurfaceBackdrop");
                backdropNode.setUseCompositingLayer(true, null);
                refractNode = new RenderNode("NorthstarGlassSurfaceRefract");
                clipNode = new RenderNode("NorthstarGlassSurfaceClip");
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
        int dp;
        try {
            dp = BarSettings.BLUR_RADIUS.get();
        } catch (Throwable ignored) {
            dp = SpotifyGlassDefaults.defaultBlurRadiusDp();
        }
        int boosted = Math.max(dp, intensity == 0 ? 6 : intensity == 2 ? 18 : 12);
        return Math.round(clamp(boosted, 4, 36) * density);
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
                    shader.setFloatUniform("chromaticAberration", (refractStrength / 100f) * 0.32f);
                    cachedRefract = RenderEffect.createRuntimeShaderEffect(shader, "content");
                } catch (Throwable ignored) {
                    cachedRefract = null;
                }
            }
        }
    }

    private void ensureShaders() {
        if (bodyShader != null
                && shaderTint == tintColor
                && shaderIntensity == intensity
                && shaderDark == dark
                && shaderPressed == pressed
                && shaderAlpha == alphaScale) {
            return;
        }
        shaderTint = tintColor;
        shaderIntensity = intensity;
        shaderDark = dark;
        shaderPressed = pressed;
        shaderAlpha = alphaScale;

        float f = intensityFactor();
        float pressBoost = pressed ? 1.35f : 1f;

        if (mode == Mode.RIM_OVERLAY) {
            int topBody = Color.argb(Math.round(Math.min(255, 0x2E * alphaScale * f * pressBoost)), 255, 255, 255);
            int botBody = Color.argb(0, 255, 255, 255);
            bodyShader = new LinearGradient(0, 0, 0, 1, topBody, botBody, Shader.TileMode.CLAMP);
            glossShader = new LinearGradient(0, 0, 0, 1,
                    Color.argb(Math.round(Math.min(255, 0x42 * alphaScale * f * pressBoost)), 255, 255, 255),
                    Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP);
            rimShader = new LinearGradient(0, 0, 0, 1,
                    new int[]{
                            Color.argb(Math.round(Math.min(255, 0xA8 * alphaScale * f * pressBoost)), 255, 255, 255),
                            Color.argb(Math.round(Math.min(255, 0x1E * alphaScale * f)), 255, 255, 255),
                            Color.argb(Math.round(Math.min(255, 0x56 * alphaScale * f)), 255, 255, 255)
                    },
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
            return;
        }

        int topSheen = Color.argb(Math.round(Math.min(255, (dark ? 0x44 : 0x7A) * alphaScale * f * pressBoost)),
                255, 255, 255);
        int botSheen = Color.argb(Math.round(Math.min(255, (dark ? 0x14 : 0x1E) * alphaScale * f)),
                dark ? 255 : 0, dark ? 255 : 0, dark ? 255 : 0);
        bodyShader = new LinearGradient(0, 0, 0, 1, topSheen, botSheen, Shader.TileMode.CLAMP);

        glossShader = new LinearGradient(0, 0, 0, 1,
                Color.argb(Math.round(Math.min(255, (dark ? 0x3C : 0x6A) * alphaScale * f * pressBoost)),
                        255, 255, 255),
                Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP);

        int rimTop = Color.argb(Math.round(Math.min(255, (dark ? 0xAA : 0xE6) * alphaScale * f * pressBoost)),
                255, 255, 255);
        int rimMid = Color.argb(Math.round(Math.min(255, (dark ? 0x1C : 0x34) * alphaScale * f)),
                255, 255, 255);
        int rimBot = Color.argb(Math.round(Math.min(255, (dark ? 0x50 : 0x7A) * alphaScale * f)),
                255, 255, 255);
        rimShader = new LinearGradient(0, 0, 0, 1,
                new int[]{rimTop, rimMid, rimBot},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
    }

    private float intensityFactor() {
        return intensity == 0 ? 0.68f : intensity == 2 ? 1.28f : 1.0f;
    }

    private void placeVertical(Paint paint, LinearGradient gradient, float top, float bottom) {
        float span = Math.max(1f, bottom - top);
        matrix.setScale(1f, span);
        matrix.postTranslate(0f, top);
        gradient.setLocalMatrix(matrix);
        paint.setShader(gradient);
    }

    @Override
    public void getOutline(Outline outline) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float inset = Math.min(horizontalInsetPx, b.width() * 0.15f);
        int left = Math.round(b.left + inset);
        int right = Math.round(b.right - inset);
        if (right <= left || b.bottom <= b.top) return;
        float maxR = Math.min(right - left, b.bottom - b.top) * 0.5f;
        float r = cornerRadiusDp <= 0f ? maxR : Math.min(cornerRadiusDp * density, maxR);
        outline.setRoundRect(left, b.top, right, b.bottom, r);
        outline.setAlpha(0.75f);
    }

    @Override
    public void setAlpha(int alpha) {
        alphaScale = clamp(alpha, 0, 255) / 255f;
        invalidateShaders();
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
