package app.spicetify.extension.spotify.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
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
import java.lang.ref.WeakReference;

/**
 * Clean, zero-Bitmap, GPU-rendered HexaGun Liquid Glass drawable (ported from
 * {@code lullakhau/HexaGun}, GPL-3.0).
 * <ul>
 *   <li><b>Zero Bitmap allocations / zero CPU pixel loops</b> — draws crisp dual symmetric
 *       diagonal specular bevel lobes, iOS 27 curved top sheen, {@code BarHighlightAlpha = 0.30}
 *       hairline, and optional subtle prismatic corner fringe purely with cached GPU shaders.
 *       Uses 0 bytes of Bitmap RAM and never causes OOM/ANR even across dozens of controls.</li>
 *   <li><b>Live backdrop blur + vibrancy</b> (Android 12+) and HexaGun's exact AGSL
 *       {@code RoundedRectRefractionWithDispersion} shader (Android 13+) on {@link Mode#SURFACE}.</li>
 * </ul>
 */
public final class HexaGunGlassDrawable extends Drawable {
    public enum Mode {
        SURFACE,
        CAPSULE,
        RIM_OVERLAY
    }

    private static final String REFRACTION_SHADER = ""
            + "uniform shader content;\n"
            + "uniform float2 size;\n"
            + "uniform float radius;\n"
            + "uniform float refractionHeight;\n"
            + "uniform float refractionAmount;\n"
            + "uniform float depthEffect;\n"
            + "uniform float chromaticAberration;\n"
            + "float sdRoundedRect(float2 coord, float2 halfSize, float r) {\n"
            + "  float2 cc = abs(coord) - (halfSize - float2(r));\n"
            + "  return length(max(cc, 0.0)) - r + min(max(cc.x, cc.y), 0.0);\n"
            + "}\n"
            + "float2 gradSdRoundedRect(float2 coord, float2 halfSize, float r) {\n"
            + "  float2 cc = abs(coord) - (halfSize - float2(r));\n"
            + "  float2 s = float2(coord.x < 0.0 ? -1.0 : 1.0, coord.y < 0.0 ? -1.0 : 1.0);\n"
            + "  if (cc.x >= 0.0 || cc.y >= 0.0) {\n"
            + "    float2 corner = max(cc, 0.0);\n"
            + "    float len = length(corner);\n"
            + "    if (len > 1e-4) return s * (corner / len);\n"
            + "  }\n"
            + "  float gx = step(cc.y, cc.x);\n"
            + "  return s * float2(gx, 1.0 - gx);\n"
            + "}\n"
            + "float circleMap(float x) {\n"
            + "  float c = clamp(x, -1.0, 1.0);\n"
            + "  return 1.0 - sqrt(max(0.0, 1.0 - c * c));\n"
            + "}\n"
            + "half4 main(float2 coord) {\n"
            + "  float2 halfSize = size * 0.5;\n"
            + "  float2 centered = coord - halfSize;\n"
            + "  float sd = sdRoundedRect(centered, halfSize, radius);\n"
            + "  if (-sd >= refractionHeight) return content.eval(coord);\n"
            + "  sd = min(sd, 0.0);\n"
            + "  float safeH = max(refractionHeight, 1e-4);\n"
            + "  float d = circleMap(clamp(1.0 - -sd / safeH, 0.0, 1.0)) * refractionAmount;\n"
            + "  float gradR = min(radius * 1.5, min(halfSize.x, halfSize.y));\n"
            + "  float2 baseGrad = gradSdRoundedRect(centered, halfSize, gradR);\n"
            + "  float cl = length(centered);\n"
            + "  float2 cdir = cl > 1e-4 ? (centered / cl) : float2(0.0);\n"
            + "  float2 comb = baseGrad + depthEffect * cdir;\n"
            + "  float2 grad = length(comb) > 1e-4 ? (comb / length(comb)) : baseGrad;\n"
            + "  float2 rc = coord + d * grad;\n"
            + "  if (chromaticAberration <= 0.001) return content.eval(rc);\n"
            + "  float area = max(halfSize.x * halfSize.y, 1e-4);\n"
            + "  float disp = chromaticAberration * ((centered.x * centered.y) / area);\n"
            + "  float2 dc = d * grad * disp;\n"
            + "  half4 col = half4(0.0);\n"
            + "  half4 red = content.eval(rc + dc);\n"
            + "  col.r += red.r / 3.5; col.a += red.a / 7.0;\n"
            + "  half4 orange = content.eval(rc + dc * (2.0 / 3.0));\n"
            + "  col.r += orange.r / 3.5; col.g += orange.g / 7.0; col.a += orange.a / 7.0;\n"
            + "  half4 yellow = content.eval(rc + dc * (1.0 / 3.0));\n"
            + "  col.r += yellow.r / 3.5; col.g += yellow.g / 3.5; col.a += yellow.a / 7.0;\n"
            + "  half4 green = content.eval(rc);\n"
            + "  col.g += green.g / 3.5; col.a += green.a / 7.0;\n"
            + "  half4 cyan = content.eval(rc - dc * (1.0 / 3.0));\n"
            + "  col.g += cyan.g / 3.5; col.b += cyan.b / 3.0; col.a += cyan.a / 7.0;\n"
            + "  half4 blue = content.eval(rc - dc * (2.0 / 3.0));\n"
            + "  col.b += blue.b / 3.0; col.a += blue.a / 7.0;\n"
            + "  half4 purple = content.eval(rc - dc);\n"
            + "  col.r += purple.r / 7.0; col.b += purple.b / 3.0; col.a += purple.a / 7.0;\n"
            + "  return col;\n"
            + "}\n";

    private static final ThreadLocal<Boolean> RECORDING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final Mode mode;
    private final float density;
    private float cornerRadiusDp;
    private final WeakReference<View> hostRef;

    private final Paint filmPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hairPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint prismPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawRect = new RectF();
    private final RectF insetRect = new RectF();
    private final Path clipPath = new Path();
    private final Matrix shaderMatrix = new Matrix();

    // Unit-normalized reusable GPU gradients (scaled per draw via Matrix — zero allocations!).
    private final LinearGradient sheenShader = new LinearGradient(
            0f, 0f, 0f, 1f,
            Color.argb(0x30, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP);
    private final LinearGradient specShader = new LinearGradient(
            0f, 0f, 1f, 1f,
            new int[]{
                    Color.argb(0xE8, 255, 255, 255),
                    Color.argb(0x28, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(0x18, 255, 255, 255),
                    Color.argb(0xA8, 255, 255, 255)
            },
            new float[]{0f, 0.24f, 0.50f, 0.76f, 1f},
            Shader.TileMode.CLAMP);
    private final LinearGradient prismShader = new LinearGradient(
            0f, 0f, 1f, 1f,
            new int[]{
                    Color.argb(0x52, 165, 232, 255),
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    Color.argb(0x48, 255, 196, 238)
            },
            new float[]{0f, 0.26f, 0.74f, 1f},
            Shader.TileMode.CLAMP);

    private boolean dark = true;
    private int tintRgb = HexaGunOptics.IDLE_GREY_RGB;
    private float filmOpacity = 0.29f;
    private float frostDp = 4f;
    private float vibrancy = 1.32f;
    private boolean ios27 = true;
    private boolean frost = true;
    private boolean dispersion = false;
    private int quality = HexaGunGlassConfig.QUALITY_QUALITY;
    private float alphaScale = 1f;
    private boolean pressed;

    // Android 12+ live backdrop RenderNode (only created for Mode.SURFACE!).
    private RenderNode backdropNode;
    private RenderNode refractNode;
    private RenderNode clipNode;
    private RenderEffect cachedBlur;
    private RenderEffect cachedRefract;
    private int nodeW, nodeH;
    private float nodeR = -1f, nodeBlur = -1f, nodeVibrancy = -1f;
    private boolean nodeDisp, nodeFrost, nodeIos27;

    public HexaGunGlassDrawable(
            Mode mode, View host, float density, float cornerRadiusDp, boolean dark, int tintColor
    ) {
        this.mode = mode;
        this.hostRef = host == null ? null : new WeakReference<>(host);
        this.density = Math.max(0.5f, density);
        this.cornerRadiusDp = cornerRadiusDp;
        this.dark = dark;
        this.tintRgb = tintColor & 0x00FFFFFF;

        this.hairPaint.setStyle(Paint.Style.STROKE);
        this.specPaint.setStyle(Paint.Style.STROKE);
        this.prismPaint.setStyle(Paint.Style.STROKE);
    }

    public Mode mode() {
        return mode;
    }

    public void syncConfig(
            boolean dark, int tintColor, float filmOpacity, float frostDp,
            float vibrancy, boolean ios27, boolean frost, boolean dispersion, int quality,
            float cornerRadiusDp
    ) {
        int rgb = tintColor & 0x00FFFFFF;
        if (this.dark == dark && this.tintRgb == rgb
                && Math.abs(this.filmOpacity - filmOpacity) < 0.005f
                && Math.abs(this.frostDp - frostDp) < 0.25f
                && Math.abs(this.vibrancy - vibrancy) < 0.02f
                && this.ios27 == ios27 && this.frost == frost
                && this.dispersion == dispersion && this.quality == quality
                && Math.abs(this.cornerRadiusDp - cornerRadiusDp) < 0.25f) {
            return;
        }
        this.dark = dark;
        this.tintRgb = rgb;
        this.filmOpacity = HexaGunOptics.clamp(filmOpacity, 0f, 0.85f);
        this.frostDp = HexaGunOptics.clamp(frostDp, 0f, 28f);
        this.vibrancy = HexaGunOptics.clamp(vibrancy, 0.6f, 2.0f);
        this.ios27 = ios27;
        this.frost = frost;
        this.dispersion = dispersion;
        this.quality = quality;
        this.cornerRadiusDp = cornerRadiusDp;
        invalidateSelf();
    }

    private float resolveRadius(RectF rect) {
        float maxR = Math.min(rect.width(), rect.height()) * 0.5f;
        return cornerRadiusDp <= 0f ? maxR : Math.min(cornerRadiusDp * density, maxR);
    }

    @Override
    public boolean isStateful() {
        return mode == Mode.CAPSULE || mode == Mode.RIM_OVERLAY;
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
        drawRect.set(b);
        if (drawRect.width() <= 2f || drawRect.height() <= 2f) return;

        float radius = resolveRadius(drawRect);
        boolean liveBackdrop = false;

        if (mode == Mode.SURFACE
                && quality != HexaGunGlassConfig.QUALITY_FASTEST
                && canvas.isHardwareAccelerated()
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            liveBackdrop = tryDrawLiveBackdrop(canvas, drawRect, radius);
        }

        if (mode == Mode.SURFACE || mode == Mode.CAPSULE) {
            drawMediumFilm(canvas, drawRect, radius, liveBackdrop);
        }

        drawGpuBevelRim(canvas, drawRect, radius);
    }

    private void drawMediumFilm(Canvas canvas, RectF rect, float radius, boolean hasLiveBackdrop) {
        int base = dark ? 0x1E2025 : 0xF2F3F7;
        int medium = HexaGunOptics.tintedGlassMedium(base, tintRgb, dark ? 0.54f : 0.34f);
        float alpha = filmOpacity;
        if (mode == Mode.CAPSULE) {
            alpha = Math.max(alpha, dark ? 0.36f : 0.44f);
        } else if (!hasLiveBackdrop) {
            alpha = Math.max(alpha, dark ? 0.58f : 0.66f);
        }
        if (ios27 && frost) {
            alpha = Math.min(0.86f, alpha + (dark ? 0.06f : 0.12f));
        }
        if (pressed) {
            alpha = Math.min(0.92f, alpha + 0.14f);
            medium = HexaGunOptics.blendWhite(medium, 0.16f);
        }
        filmPaint.setColor(Color.argb(
                Math.round(HexaGunOptics.clamp(alpha * alphaScale, 0f, 1f) * 255f),
                (medium >> 16) & 0xFF, (medium >> 8) & 0xFF, medium & 0xFF));
        canvas.drawRoundRect(rect, radius, radius, filmPaint);
    }

    /** Pure GPU-drawn HexaGun bevel rim: top sheen, BarHighlightAlpha hairline, dual specular lobes, subtle prism. */
    private void drawGpuBevelRim(Canvas canvas, RectF rect, float radius) {
        float w = rect.width();
        float h = rect.height();
        float boost = (pressed ? 1.32f : 1.0f) * (ios27 ? 1.08f : 0.88f) * alphaScale;

        // 1. iOS 27 curved top sheen.
        if (ios27) {
            float sheenH = Math.max(2f, h * 0.52f);
            shaderMatrix.setScale(1f, sheenH);
            shaderMatrix.postTranslate(0f, rect.top);
            sheenShader.setLocalMatrix(shaderMatrix);
            sheenPaint.setShader(sheenShader);
            sheenPaint.setAlpha(Math.round(HexaGunOptics.clamp((mode == Mode.RIM_OVERLAY ? 0.55f : 0.82f) * boost, 0f, 1f) * 255f));
            canvas.drawRoundRect(rect, radius, radius, sheenPaint);
        }

        // 2. Uniform crisp hairline (HexaGun BarHighlightAlpha = 0.30).
        float hairW = Math.max(1f, 0.75f * density);
        float hairHalf = hairW * 0.5f;
        insetRect.set(rect.left + hairHalf, rect.top + hairHalf, rect.right - hairHalf, rect.bottom - hairHalf);
        float hairR = Math.max(0f, radius - hairHalf);
        hairPaint.setStrokeWidth(hairW);
        int hairAlpha = Math.round(HexaGunOptics.clamp(
                HexaGunOptics.BAR_HIGHLIGHT_ALPHA * (dark ? 0.85f : 1.1f) * boost, 0f, 1f) * 255f);
        hairPaint.setColor(Color.argb(hairAlpha, 255, 255, 255));
        canvas.drawRoundRect(insetRect, hairR, hairR, hairPaint);

        // 3. Dual symmetric diagonal specular lobes (top-left light + bottom-right opposing reflection).
        float specW = Math.max(1.2f, 1.15f * density);
        float specHalf = specW * 0.5f;
        insetRect.set(rect.left + specHalf, rect.top + specHalf, rect.right - specHalf, rect.bottom - specHalf);
        float specR = Math.max(0f, radius - specHalf);
        shaderMatrix.setScale(Math.max(1f, w), Math.max(1f, h));
        shaderMatrix.postTranslate(rect.left, rect.top);
        specShader.setLocalMatrix(shaderMatrix);
        specPaint.setShader(specShader);
        specPaint.setStrokeWidth(specW);
        specPaint.setAlpha(Math.round(HexaGunOptics.clamp((mode == Mode.RIM_OVERLAY ? 0.82f : 0.74f) * boost, 0f, 1f) * 255f));
        canvas.drawRoundRect(insetRect, specR, specR, specPaint);

        // 4. Optional subtle prismatic corner sheen when dispersion is enabled.
        if (dispersion) {
            float prismW = Math.max(1.4f, 1.5f * density);
            float prismHalf = prismW * 0.5f;
            insetRect.set(rect.left + prismHalf, rect.top + prismHalf, rect.right - prismHalf, rect.bottom - prismHalf);
            float prismR = Math.max(0f, radius - prismHalf);
            prismShader.setLocalMatrix(shaderMatrix);
            prismPaint.setShader(prismShader);
            prismPaint.setStrokeWidth(prismW);
            prismPaint.setAlpha(Math.round(HexaGunOptics.clamp(0.75f * boost, 0f, 1f) * 255f));
            canvas.drawRoundRect(insetRect, prismR, prismR, prismPaint);
        }
    }

    private boolean tryDrawLiveBackdrop(Canvas canvas, RectF rect, float radius) {
        if (Boolean.TRUE.equals(RECORDING.get())) return false;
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
                backdropNode = new RenderNode("HexaGunGlassBackdrop");
                backdropNode.setUseCompositingLayer(true, null);
                refractNode = new RenderNode("HexaGunGlassRefract");
                clipNode = new RenderNode("HexaGunGlassClip");
            }
            float ox = host.getLeft() + host.getTranslationX() + rect.left;
            float oy = host.getTop() + host.getTranslationY() + rect.top;

            backdropNode.setPosition(0, 0, w, h);
            var rc = backdropNode.beginRecording(w, h);
            RECORDING.set(Boolean.TRUE);
            try {
                rc.translate(-ox, -oy);
                for (int i = 0; i < hostIndex; i++) {
                    View sib = parent.getChildAt(i);
                    if (sib == null || sib.getVisibility() != View.VISIBLE || sib.getAlpha() <= 0.01f) continue;
                    if (sib.getRight() + sib.getTranslationX() < ox
                            || sib.getLeft() + sib.getTranslationX() > ox + w
                            || sib.getBottom() + sib.getTranslationY() < oy
                            || sib.getTop() + sib.getTranslationY() > oy + h) {
                        continue;
                    }
                    if (containsUnsafeHardwareView(sib, 0)) continue;
                    int save = rc.save();
                    rc.translate(sib.getLeft() + sib.getTranslationX(), sib.getTop() + sib.getTranslationY());
                    sib.draw(rc);
                    rc.restoreToCount(save);
                }
                rc.drawColor(dark ? Color.BLACK : Color.WHITE, PorterDuff.Mode.DST_OVER);
            } finally {
                RECORDING.set(Boolean.FALSE);
                backdropNode.endRecording();
            }

            ensureEffects(w, h, radius);
            backdropNode.setRenderEffect(cachedBlur);

            RenderNode source = backdropNode;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && quality == HexaGunGlassConfig.QUALITY_QUALITY
                    && cachedRefract != null && refractNode != null) {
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

    private static boolean containsUnsafeHardwareView(View v, int depth) {
        if (v == null || depth > 4) return false;
        if (v instanceof android.view.SurfaceView
                || v instanceof android.view.TextureView
                || v instanceof android.webkit.WebView) {
            return true;
        }
        String name = v.getClass().getName();
        if (name.contains("ComposeView") || name.contains("AndroidComposeView")) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int n = Math.min(g.getChildCount(), 8);
            for (int i = 0; i < n; i++) {
                if (containsUnsafeHardwareView(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private void ensureEffects(int w, int h, float radius) {
        float blurPx = (frost ? Math.max(frostDp, 0f) : 0f) * density;
        if (Math.abs(blurPx - nodeBlur) > 0.5f || Math.abs(vibrancy - nodeVibrancy) > 0.02f || nodeFrost != frost) {
            nodeBlur = blurPx;
            nodeVibrancy = vibrancy;
            nodeFrost = frost;
            RenderEffect blur = blurPx > 0.5f
                    ? RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                    : null;
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(vibrancy);
            RenderEffect sat = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm));
            cachedBlur = blur == null ? sat : RenderEffect.createChainEffect(sat, blur);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && (w != nodeW || h != nodeH || Math.abs(radius - nodeR) > 0.5f
                        || nodeDisp != dispersion || nodeIos27 != ios27)) {
            nodeW = w;
            nodeH = h;
            nodeR = radius;
            nodeDisp = dispersion;
            nodeIos27 = ios27;
            try {
                RuntimeShader shader = new RuntimeShader(REFRACTION_SHADER);
                float maxDim = Math.min(w, h) * 0.5f;
                shader.setFloatUniform("size", (float) w, (float) h);
                shader.setFloatUniform("radius", Math.min(radius, maxDim));
                shader.setFloatUniform("refractionHeight", Math.max(8f, Math.min(maxDim, 0.40f * 48f * density)));
                shader.setFloatUniform("refractionAmount", Math.max(4f, 0.60f * 26f * density));
                shader.setFloatUniform("depthEffect", ios27 ? 0.12f : 0.0f);
                shader.setFloatUniform("chromaticAberration", dispersion ? 0.45f : 0.0f);
                cachedRefract = RenderEffect.createRuntimeShaderEffect(shader, "content");
            } catch (Throwable ignored) {
                cachedRefract = null;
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
        outline.setAlpha(0.78f);
    }

    @Override
    public void setAlpha(int alpha) {
        alphaScale = Math.max(0, Math.min(255, alpha)) / 255f;
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        filmPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
