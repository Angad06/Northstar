package app.spicetify.extension.spotify.lyrics;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

/**
 * Animated ambient background inspired by spicy-ex's AGSL mesh-gradient shaders (Apache-2.0
 * Paper Shaders technique). Uses {@link RuntimeShader} on Android 13+ and a smooth animated
 * gradient fallback on older releases.
 */
final class SpicyLyricsShader extends View {
    private static final String MESH_AGSL =
            "uniform float2 u_resolution;\n"
            + "uniform float u_time;\n"
            + "uniform half4 u_c0;\n"
            + "uniform half4 u_c1;\n"
            + "uniform half4 u_c2;\n"
            + "uniform half4 u_c3;\n"
            + "half4 main(float2 fragCoord) {\n"
            + "  float2 uv = fragCoord / max(u_resolution, float2(1.0));\n"
            + "  float t = u_time * 0.22;\n"
            + "  float2 p0 = float2(0.25 + 0.18 * sin(t * 1.1), 0.22 + 0.16 * cos(t * 0.9));\n"
            + "  float2 p1 = float2(0.78 + 0.16 * cos(t * 0.8), 0.28 + 0.18 * sin(t * 1.2));\n"
            + "  float2 p2 = float2(0.28 + 0.20 * cos(t * 1.3), 0.78 + 0.14 * sin(t * 0.7));\n"
            + "  float2 p3 = float2(0.75 + 0.15 * sin(t * 0.9), 0.74 + 0.18 * cos(t * 1.1));\n"
            + "  float w0 = 1.0 / (pow(length(uv - p0), 2.1) + 0.08);\n"
            + "  float w1 = 1.0 / (pow(length(uv - p1), 2.1) + 0.08);\n"
            + "  float w2 = 1.0 / (pow(length(uv - p2), 2.1) + 0.08);\n"
            + "  float w3 = 1.0 / (pow(length(uv - p3), 2.1) + 0.08);\n"
            + "  half3 col = (u_c0.rgb * w0 + u_c1.rgb * w1 + u_c2.rgb * w2 + u_c3.rgb * w3) / (w0 + w1 + w2 + w3);\n"
            + "  col *= 0.58;\n"
            + "  return half4(col, 1.0);\n"
            + "}\n";

    private final Paint paint = new Paint();
    private final long startMs = SystemClock.uptimeMillis();
    private boolean animated = true;
    private int c0 = 0xFF1A2A3A;
    private int c1 = 0xFF2B1B3E;
    private int c2 = 0xFF0E3B2E;
    private int c3 = 0xFF101318;
    private Object runtimeShader;

    SpicyLyricsShader(Context context) {
        super(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                runtimeShader = new RuntimeShader(MESH_AGSL);
            } catch (Throwable ignored) {
                runtimeShader = null;
            }
        }
    }

    void setAnimated(boolean animated) {
        this.animated = animated;
        invalidate();
    }

    void setPalette(int base, int surface, int accent) {
        c0 = blend(base, accent, 0.35f);
        c1 = blend(surface, accent, 0.25f);
        c2 = blend(0xFF080A0F, accent, 0.45f);
        c3 = blend(0xFF06070A, base, 0.55f);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float t = animated ? (SystemClock.uptimeMillis() - startMs) / 1000f : 0f;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader instanceof RuntimeShader) {
            RuntimeShader shader = (RuntimeShader) runtimeShader;
            shader.setFloatUniform("u_resolution", w, h);
            shader.setFloatUniform("u_time", t);
            setColor(shader, "u_c0", c0);
            setColor(shader, "u_c1", c1);
            setColor(shader, "u_c2", c2);
            setColor(shader, "u_c3", c3);
            paint.setShader(shader);
            canvas.drawRect(0, 0, w, h, paint);
        } else {
            float shift = (float) (Math.sin(t * 0.25f) * 0.15f);
            paint.setShader(new LinearGradient(
                    0, h * shift, w, h * (1f - shift),
                    new int[]{c0, c1, c3}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
        }
        if (animated && isShown()) {
            postInvalidateOnAnimation();
        }
    }

    private static void setColor(RuntimeShader shader, String name, int argb) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shader.setFloatUniform(name,
                    Color.red(argb) / 255f,
                    Color.green(argb) / 255f,
                    Color.blue(argb) / 255f,
                    1f);
        }
    }

    private static int blend(int a, int b, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(a) * inv + Color.red(b) * ratio);
        int g = Math.round(Color.green(a) * inv + Color.green(b) * ratio);
        int bl = Math.round(Color.blue(a) * inv + Color.blue(b) * ratio);
        return Color.rgb(r, g, bl);
    }
}
