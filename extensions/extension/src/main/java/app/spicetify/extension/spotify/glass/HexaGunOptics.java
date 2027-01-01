package app.spicetify.extension.spotify.glass;

/**
 * Core optical constants and color math ported from {@code lullakhau/HexaGun}'s
 * {@code LiquidGlassOptics.kt} (GPL-3.0; original equations from QWEA0/Liquid-Glass-Android, MIT).
 * Pure lightweight scalar math — zero allocations, safe on every Android version.
 */
public final class HexaGunOptics {
    public static final int IDLE_GREY_RGB = 0x8A8E96;
    /** Unified edge highlight alpha from HexaGun's {@code GlassSurface.BarHighlightAlpha}. */
    public static final float BAR_HIGHLIGHT_ALPHA = 0.30f;

    private HexaGunOptics() {}

    /** Physical tinted-glass medium (absorption + scattering) applied before specular highlights. */
    public static int tintedGlassMedium(int baseRgb, int tintRgb, float amount) {
        float a = clamp(amount, 0f, 1f);
        if (a <= 0.002f) return baseRgb & 0x00FFFFFF;
        float br = ((baseRgb >> 16) & 0xFF) / 255f;
        float bg = ((baseRgb >> 8) & 0xFF) / 255f;
        float bb = (baseRgb & 0xFF) / 255f;
        float tr = ((tintRgb >> 16) & 0xFF) / 255f;
        float tg = ((tintRgb >> 8) & 0xFF) / 255f;
        float tb = (tintRgb & 0xFF) / 255f;

        float lum = 0.2126f * br + 0.7152f * bg + 0.0722f * bb;
        float scatter = 0.44f * (1f - lum);
        float outR = clamp(br * (0.15f + tr * 0.85f) + tr * scatter, 0f, 1f);
        float outG = clamp(bg * (0.15f + tg * 0.85f) + tg * scatter, 0f, 1f);
        float outB = clamp(bb * (0.15f + tb * 0.85f) + tb * scatter, 0f, 1f);

        int r = Math.round(clamp(br + (outR - br) * a, 0f, 1f) * 255f);
        int g = Math.round(clamp(bg + (outG - bg) * a, 0f, 1f) * 255f);
        int b = Math.round(clamp(bb + (outB - bb) * a, 0f, 1f) * 255f);
        return (r << 16) | (g << 8) | b;
    }

    /** Non-linear vibrancy curve from HexaGun: lifts muted tones while protecting highlights. */
    public static int applyVibrancy(int rgb, float satFactor) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
        float amount = satFactor;
        if (satFactor > 1f) {
            float satNow = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            float room = 1f - smoothstep(0.20f, 0.85f, satNow);
            float hl = 1f - smoothstep(0.75f, 0.98f, lum);
            amount = 1f + (satFactor - 1f) * (0.3f + 0.7f * room * hl);
        }
        int rr = Math.round(clamp(lum + (r - lum) * amount, 0f, 1f) * 255f);
        int gg = Math.round(clamp(lum + (g - lum) * amount, 0f, 1f) * 255f);
        int bb = Math.round(clamp(lum + (b - lum) * amount, 0f, 1f) * 255f);
        return (rr << 16) | (gg << 8) | bb;
    }

    public static float smoothstep(float edge0, float edge1, float x) {
        if (edge0 == edge1) return x < edge0 ? 0f : 1f;
        float t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    public static float luminance(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    public static int blendWhite(int rgb, float t) {
        float k = clamp(t, 0f, 1f);
        int r = Math.round(((rgb >> 16) & 0xFF) * (1f - k) + 255f * k);
        int g = Math.round(((rgb >> 8) & 0xFF) * (1f - k) + 255f * k);
        int b = Math.round((rgb & 0xFF) * (1f - k) + 255f * k);
        return (r << 16) | (g << 8) | b;
    }

    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
