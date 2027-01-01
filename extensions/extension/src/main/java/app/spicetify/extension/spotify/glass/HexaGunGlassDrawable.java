package app.spicetify.extension.spotify.glass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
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
 * Single unified Liquid Glass material ported from {@code lullakhau/HexaGun}
 * ({@code GlassEffect.kt}, {@code Shaders.kt}, and {@code LiquidGlassOptics.kt}):
 * <ul>
 *   <li>Live {@code RenderNode} backdrop capture (Android 12+) with blur + HexaGun vibrancy curve.</li>
 *   <li>AGSL {@code RoundedRectRefractionWithDispersion} shader (Android 13+) with HexaGun's
 *       exact {@code lensHeight=0.4}, {@code lensAmount=0.6}, and optional 7-tap chromatic
 *       dispersion.</li>
 *   <li>HexaGun's dual symmetric directional specular lobes + subtle iridescent corner bevel rim
 *       rendered from {@link HexaGunOptics} so every button, pill, chip, circle, mini-player,
 *       toggle, and slider shares the exact same Liquid Glass material on Android 7–17.</li>
 * </ul>
 */
public final class HexaGunGlassDrawable extends Drawable {
    public enum Mode {
        SURFACE,
        CAPSULE,
        RIM_OVERLAY
    }

    // HexaGun's AGSL RoundedRectRefraction (+ optional 7-tap chromatic dispersion) shader from Shaders.kt.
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
    private float cornerRadiusDp; // <= 0 => full capsule / circle
    private final WeakReference<View> hostRef;

    private final Paint filmPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimBitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF drawRect = new RectF();
    private final Path clipPath = new Path();

    private boolean dark = true;
    private int tintRgb = HexaGunOptics.IDLE_GREY_RGB;
    private float filmOpacity = 0.29f;
    private float frostDp = 4f;
    private float vibrancy = 1.2f;
    private boolean ios27 = true;
    private boolean frost = true;
    private boolean dispersion = false;
    private int quality = HexaGunGlassConfig.QUALITY_QUALITY;
    private float alphaScale = 1f;
    private boolean pressed;

    // Cached procedural HexaGun optical bevel rim slab (renders dual specular lobes + prismatic corners).
    private Bitmap rimBitmap;
    private int rimW, rimH;
    private float rimR;
    private boolean rimDark, rimDispersion, rimIos27, rimPressed;

    // Android 12+ RenderNode live backdrop blur + vibrancy + AGSL refraction.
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
        invalidateRim();
        invalidateSelf();
    }

    private void invalidateRim() {
        rimBitmap = null;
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
            invalidateRim();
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

        drawOpticalRim(canvas, drawRect, radius);
    }

    private void drawMediumFilm(Canvas canvas, RectF rect, float radius, boolean hasLiveBackdrop) {
        // HexaGun physical tinted-glass medium (absorption + scattering) before specular highlights.
        int base = dark ? 0x202226 : 0xF2F3F7;
        int medium = HexaGunOptics.tintedGlassMedium(base, tintRgb, dark ? 0.55f : 0.35f);
        float alpha = filmOpacity;
        if (mode == Mode.CAPSULE) {
            alpha = Math.max(alpha, dark ? 0.34f : 0.42f);
        } else if (!hasLiveBackdrop) {
            alpha = Math.max(alpha, dark ? 0.62f : 0.68f);
        }
        if (ios27 && frost) {
            // Subtle iOS 27 milky frost cloud veil.
            alpha = Math.min(0.88f, alpha + (dark ? 0.08f : 0.14f));
        }
        if (pressed) {
            alpha = Math.min(0.92f, alpha + 0.14f);
            medium = blendWhite(medium, 0.18f);
        }
        filmPaint.setColor(Color.argb(
                Math.round(HexaGunOptics.clamp(alpha * alphaScale, 0f, 1f) * 255f),
                (medium >> 16) & 0xFF, (medium >> 8) & 0xFF, medium & 0xFF));
        canvas.drawRoundRect(rect, radius, radius, filmPaint);
    }

    /** Draws HexaGun's dual specular diagonal lobes + corner iridescent bevel rim. */
    private void drawOpticalRim(Canvas canvas, RectF rect, float radius) {
        int bw = Math.max(2, Math.min(180, Math.round(rect.width() * 0.5f)));
        int bh = Math.max(2, Math.min(90, Math.round(rect.height() * 0.5f)));
        float scale = bw / Math.max(1f, rect.width());
        float br = radius * scale;

        if (rimBitmap == null || rimW != bw || rimH != bh || Math.abs(rimR - br) > 0.5f
                || rimDark != dark || rimDispersion != dispersion
                || rimIos27 != ios27 || rimPressed != pressed) {
            rimW = bw;
            rimH = bh;
            rimR = br;
            rimDark = dark;
            rimDispersion = dispersion;
            rimIos27 = ios27;
            rimPressed = pressed;
            rimBitmap = renderOpticalRimBitmap(bw, bh, br);
        }
        rimBitmapPaint.setAlpha(Math.round(255f * alphaScale));
        canvas.drawBitmap(rimBitmap, null, rect, rimBitmapPaint);
    }

    private Bitmap renderOpticalRimBitmap(int w, int h, float radius) {
        int[] px = new int[w * h];
        float halfW = w * 0.5f;
        float halfH = h * 0.5f;
        float bevel = Math.max(3f, Math.min(radius, 12f));
        float highlightStrength = (mode == Mode.RIM_OVERLAY ? 1.15f : 1.0f)
                * (pressed ? 1.38f : 1.0f)
                * (ios27 ? 1.12f : 0.90f);

        for (int y = 0; y < h; y++) {
            float cy = (y + 0.5f) - halfH;
            for (int x = 0; x < w; x++) {
                float cx = (x + 0.5f) - halfW;
                HexaGunOptics.SdfSample sdf = HexaGunOptics.roundedRectSdf(cx, cy, halfW, halfH, radius);
                if (sdf.distance > 1.2f) continue;

                float cov = HexaGunOptics.edgeCoverage(sdf.distance, 1.4f);
                if (cov <= 0.002f) continue;

                HexaGunOptics.SpecularSample spec = HexaGunOptics.directionalSpecular(
                        sdf.nx, sdf.ny, sdf.distance, bevel, cov, -0.58f, -0.81f, 9f);
                float slope = HexaGunOptics.bevelSlope(sdf.distance, bevel, 2.0f);
                float boost = HexaGunOptics.cornerRimBoost(sdf.nx, sdf.ny);

                // Base uniform hairline edge from HexaGun's BarHighlightAlpha (0.30).
                float baseHair = Math.max(0f, 1f - Math.abs(sdf.distance + 0.9f) / 1.4f) * cov
                        * HexaGunOptics.BAR_HIGHLIGHT_ALPHA * (dark ? 0.95f : 1.2f);
                // Upper curved sheen for iOS 27 face-model feel.
                float topSheen = (mode == Mode.RIM_OVERLAY ? 0.14f : 0.18f) * (ios27 ? 1f : 0.5f)
                        * Math.max(0f, 1f - ((y + 0.5f) / Math.max(1f, h * 0.55f))) * cov * (1f - slope * 0.5f);

                float whiteAlpha = HexaGunOptics.clamp(
                        (spec.totalWhite() * 0.92f * boost + baseHair + topSheen) * highlightStrength, 0f, 1f);

                float r = 1f, g = 1f, b = 1f;
                float outA = whiteAlpha;

                // Subtle prismatic bevel tint along curved corners when dispersion or quality is active.
                if ((dispersion || quality == HexaGunGlassConfig.QUALITY_QUALITY) && slope > 0.08f) {
                    int prgb = HexaGunOptics.prismaticRimRgb(cx, cy, sdf.nx, sdf.ny, 0f);
                    float pMix = slope * boost * (dispersion ? 0.55f : 0.18f);
                    float pr = ((prgb >> 16) & 0xFF) / 255f;
                    float pg = ((prgb >> 8) & 0xFF) / 255f;
                    float pb = (prgb & 0xFF) / 255f;
                    r = r + (pr - r) * pMix;
                    g = g + (pg - g) * pMix;
                    b = b + (pb - b) * pMix;
                    outA = HexaGunOptics.clamp(outA + pMix * 0.24f * cov, 0f, 1f);
                }

                if (outA <= 0.004f) continue;
                int ai = Math.round(outA * 255f);
                int ri = Math.round(HexaGunOptics.clamp(r, 0f, 1f) * 255f);
                int gi = Math.round(HexaGunOptics.clamp(g, 0f, 1f) * 255f);
                int bi = Math.round(HexaGunOptics.clamp(b, 0f, 1f) * 255f);
                px[y * w + x] = (ai << 24) | (ri << 16) | (gi << 8) | bi;
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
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

    private void ensureEffects(int w, int h, float radius) {
        // HexaGun blur + non-linear vibrancy saturation boost.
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
                // HexaGun defaults: lensHeight = 0.4, lensAmount = 0.6.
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

    private static int blendWhite(int rgb, float t) {
        int r = Math.round(((rgb >> 16) & 0xFF) * (1f - t) + 255f * t);
        int g = Math.round(((rgb >> 8) & 0xFF) * (1f - t) + 255f * t);
        int b = Math.round((rgb & 0xFF) * (1f - t) + 255f * t);
        return (r << 16) | (g << 8) | b;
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
        rimBitmapPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
