package app.spicetify.extension.spotify.glass;

/**
 * Optical bevel profile, per-channel dispersion, tinted-glass medium, vibrancy curve, and dual
 * directional specular lobes ported from {@code lullakhau/HexaGun}'s {@code LiquidGlassOptics.kt}
 * (GPL-3.0; original optical equations from QWEA0/Liquid-Glass-Android, MIT).
 */
public final class HexaGunOptics {
    public static final int IDLE_GREY_RGB = 0x8A8E96;
    /** Unified edge highlight alpha from HexaGun's {@code GlassSurface.BarHighlightAlpha}. */
    public static final float BAR_HIGHLIGHT_ALPHA = 0.30f;

    public static final class SdfSample {
        public final float distance;
        public final float nx;
        public final float ny;

        SdfSample(float distance, float nx, float ny) {
            this.distance = distance;
            this.nx = nx;
            this.ny = ny;
        }
    }

    public static final class SpecularSample {
        public final float hairline;
        public final float inwardGlow;
        public final float frontLobe;
        public final float backLobe;

        SpecularSample(float hairline, float inwardGlow, float frontLobe, float backLobe) {
            this.hairline = hairline;
            this.inwardGlow = inwardGlow;
            this.frontLobe = frontLobe;
            this.backLobe = backLobe;
        }

        public float totalWhite() {
            return hairline * 0.78f * (frontLobe + backLobe) + inwardGlow * 0.22f * frontLobe;
        }
    }

    private HexaGunOptics() {}

    /** Signed distance and outward unit normal for a rounded rectangle centered at (0, 0). */
    public static SdfSample roundedRectSdf(float px, float py, float halfW, float halfH, float radius) {
        float r = clamp(radius, 0f, Math.min(halfW, halfH));
        float bx = halfW - r;
        float by = halfH - r;
        float qx = Math.abs(px) - bx;
        float qy = Math.abs(py) - by;
        float sx = px >= 0f ? 1f : -1f;
        float sy = py >= 0f ? 1f : -1f;

        if (qx > 0f || qy > 0f) {
            float ox = Math.max(qx, 0f);
            float oy = Math.max(qy, 0f);
            float len = (float) Math.hypot(ox, oy);
            float inv = len > 1e-5f ? 1f / len : 0f;
            return new SdfSample(len - r, ox * inv * sx, oy * inv * sy);
        }
        float dist = Math.max(qx, qy) - r;
        if (qx > qy) return new SdfSample(dist, sx, 0f);
        return new SdfSample(dist, 0f, sy);
    }

    public static float smoothstep(float edge0, float edge1, float x) {
        if (edge0 == edge1) return x < edge0 ? 0f : 1f;
        float t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Anti-aliased coverage across an SDF edge (1.5px feather). */
    public static float edgeCoverage(float signedDist, float aaWidth) {
        return clamp(0.5f - signedDist / Math.max(aaWidth, 0.01f), 0f, 1f);
    }

    /**
     * Inverse-power ("gravitational lens") bevel slope from HexaGun:
     * {@code ((1 + 4t)^-falloff - 5^-falloff) / (1 - 5^-falloff)}.
     */
    public static float bevelSlope(float signedDist, float bezelWidth, float falloff) {
        if (signedDist >= 0f || bezelWidth <= 1e-4f) return 0f;
        float t = clamp(-signedDist / bezelWidth, 0f, 1f);
        if (falloff <= 0.001f) {
            float edge = 1f - t;
            return edge * edge;
        }
        float gB = (float) Math.pow(5.0, -falloff);
        return clamp(((float) Math.pow(1f + 4f * t, -falloff) - gB) / (1f - gB), 0f, 1f);
    }

    /** Dual symmetric directional specular lobes (front hairline + glow, opposing wall reflection). */
    public static SpecularSample directionalSpecular(
            float nx, float ny, float signedDist, float bevelWidth, float coverage,
            float lightX, float lightY, float rimBandMax
    ) {
        if (signedDist > 1.2f || coverage <= 0.002f) {
            return new SpecularSample(0f, 0f, 0f, 0f);
        }
        float facing = nx * -lightX + ny * -lightY;
        float lobeF = (float) Math.pow(Math.max(facing, 0f), 4.5);
        float lobeB = (float) Math.pow(Math.max(-facing, 0f), 4.5);

        float bandW = clamp(bevelWidth * 0.34f, 2.5f, rimBandMax);
        float glowIn = clamp((-signedDist - 1.0f) / 2.0f, 0f, 1f);
        float glow = glowIn * (float) Math.pow(clamp(1f - (-signedDist - 3.0f) / bandW, 0f, 1f), 1.5) * coverage;
        float hair = clamp(1f - Math.abs(signedDist + 1.1f) / 2.1f, 0f, 1f) * coverage;
        return new SpecularSample(hair, glow, lobeF, lobeB);
    }

    /** Subtle iridescent prismatic spectral fringe sweeping curved corners (cyan/ice-blue/violet/rose). */
    public static int prismaticRimRgb(float px, float py, float nx, float ny, float phase) {
        float angle = (nx * 1.9f - ny * 2.2f) + (px * 0.008f + py * 0.011f) + phase;
        float r = clamp(0.55f + 0.45f * (float) Math.cos(angle + 0.15f), 0f, 1f);
        float g = clamp(0.62f + 0.38f * (float) Math.cos(angle + 2.25f), 0f, 1f);
        float b = clamp(0.72f + 0.28f * (float) Math.cos(angle + 4.05f), 0f, 1f);
        return (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    /** Corner boost so the rim shines brightest along 45° corners and diagonal arcs. */
    public static float cornerRimBoost(float nx, float ny) {
        float cornerness = Math.abs(nx * ny) * 2f;
        float diagBias = 0.5f + 0.5f * Math.abs(nx - ny) * 0.707f;
        return clamp(0.48f + 0.52f * (float) Math.pow(cornerness, 0.75) + 0.22f * diagBias, 0f, 1.35f);
    }

    /** Physical tinted-glass medium (absorption + scattering), applied before specular highlights. */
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

    /** Non-linear vibrancy lift from HexaGun: lifts muted tones while protecting highlights. */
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

    public static float luminance(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }

    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
