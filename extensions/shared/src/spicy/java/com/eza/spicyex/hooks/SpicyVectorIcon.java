package com.eza.spicyex.hooks;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import com.eza.spicyex.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-Java vector icon renderer for Spicy EX's 4 custom icons (lyrics mic+sparkles,
 * romanization glyph, translation glyph, AI sparkle) with zero Android resource table IDs.
 */
final class SpicyVectorIcon extends Drawable {
    private static final String[] PATHS_LYRICS_PAGE = {
            "M18.9962,5.00357C18.5208,4.52802 17.9233,4.19298 17.2696,4.03541C16.6159,3.87784 15.9313,3.90387 15.2915,4.11061C14.6516,4.31735 14.0813,4.69678 13.6433,5.20705C13.2054,5.71733 12.9169,6.33862 12.8097,7.00242L16.9973,11.1897C17.6611,11.0825 18.2824,10.794 18.7927,10.3561C19.303,9.91824 19.6825,9.34793 19.8893,8.7081C20.096,8.06827 20.122,7.38377 19.9645,6.73009C19.8069,6.07641 19.4718,5.47894 18.9962,5.00357ZM15.2227,12.153L11.845,8.77431C10.4947,10.3119 9.14443,11.8495 7.79421,13.3871L4.34436,17.3139C4.06732,17.6308 3.92106,18.0412 3.93518,18.4618C3.94929,18.8825 4.12273,19.2821 4.42039,19.5798C4.71804,19.8774 5.11767,20.0508 5.53838,20.0649C5.9591,20.0791 6.36945,19.9328 6.68639,19.6558L10.6328,16.1894L15.224,12.1543L15.2227,12.153ZM10.8636,6.96374C10.9806,5.9186 11.3904,4.92775 12.0457,4.10518C12.701,3.28261 13.5752,2.66176 14.5678,2.31407C15.5604,1.96638 16.631,1.90598 17.6564,2.13981C18.6818,2.37365 19.6203,2.89222 20.364,3.63586C21.1077,4.3795 21.6263,5.31798 21.8602,6.34331C22.094,7.36865 22.0336,8.43917 21.6859,9.43169C21.3382,10.4242 20.7173,11.2984 19.8947,11.9537C19.0721,12.6089 18.0811,13.0187 17.0359,13.1357L11.9108,17.6402L7.96445,21.1079C7.27835,21.7096 6.38902,22.0279 5.47687,21.9981C4.56473,21.9683 3.69808,21.5926 3.05275,20.9473C2.40742,20.302 2.03174,19.4354 2.00192,18.5234C1.97211,17.6113 2.29039,16.722 2.8922,16.0359L6.34334,12.1092L10.8636,6.96374Z",
            "M8.35932,0.380176C8.40765,0.249583 8.59235,0.249583 8.64068,0.380176L9.15129,1.76009C9.16648,1.80114 9.19886,1.83352 9.23991,1.84871L10.6198,2.35932C10.7504,2.40765 10.7504,2.59235 10.6198,2.64068L9.23991,3.15129C9.19886,3.16648 9.16648,3.19886 9.15129,3.23991L8.64068,4.61982C8.59235,4.75042 8.40765,4.75042 8.35932,4.61982L7.84871,3.23991C7.83352,3.19886 7.80114,3.16648 7.76009,3.15129L6.38018,2.64068C6.24958,2.59235 6.24958,2.40765 6.38018,2.35932L7.76009,1.84871C7.80114,1.83352 7.83352,1.80114 7.84871,1.76009L8.35932,0.380176Z",
            "M19.8593,14.3802C19.9076,14.2496 20.0924,14.2496 20.1407,14.3802L21.0564,16.855C21.0716,16.896 21.104,16.9284 21.145,16.9436L23.6198,17.8593C23.7504,17.9076 23.7504,18.0924 23.6198,18.1407L21.145,19.0564C21.104,19.0716 21.0716,19.104 21.0564,19.145L20.1407,21.6198C20.0924,21.7504 19.9076,21.7504 19.8593,21.6198L18.9436,19.145C18.9284,19.104 18.896,19.0716 18.855,19.0564L16.3802,18.1407C16.2496,18.0924 16.2496,17.9076 16.3802,17.8593L18.855,16.9436C18.896,16.9284 18.9284,16.896 18.9436,16.855L19.8593,14.3802Z",
            "M13.3593,18.3802C13.4076,18.2496 13.5924,18.2496 13.6407,18.3802L14.1513,19.7601C14.1665,19.8011 14.1989,19.8335 14.2399,19.8487L15.6198,20.3593C15.7504,20.4076 15.7504,20.5924 15.6198,20.6407L14.2399,21.1513C14.1989,21.1665 14.1665,21.1989 14.1513,21.2399L13.6407,22.6198C13.5924,22.7504 13.4076,22.7504 13.3593,22.6198L12.8487,21.2399C12.8335,21.1989 12.8011,21.1665 12.7601,21.1513L11.3802,20.6407C11.2496,20.5924 11.2496,20.4076 11.3802,20.3593L12.7601,19.8487C12.8011,19.8335 12.8335,19.8011 12.8487,19.7601L13.3593,18.3802Z",
            "M3.85932,3.38018C3.90765,3.24958 4.09235,3.24958 4.14068,3.38018L5.05643,5.85495C5.07162,5.89601 5.10399,5.92838 5.14505,5.94357L7.61982,6.85932C7.75042,6.90765 7.75042,7.09235 7.61982,7.14068L5.14505,8.05643C5.10399,8.07162 5.07162,8.10399 5.05643,8.14505L4.14068,10.6198C4.09235,10.7504 3.90765,10.7504 3.85932,10.6198L2.94357,8.14505C2.92838,8.10399 2.89601,8.07162 2.85495,8.05643L0.380176,7.14068C0.249583,7.09235 0.249583,6.90765 0.380176,6.85932L2.85495,5.94357C2.89601,5.92838 2.92838,5.89601 2.94357,5.85495L3.85932,3.38018Z"
    };

    private static final String[] PATHS_ROMANIZATION = {
            "m53.38,130.41c-12.54,-2.87 -20.86,-14.36 -19.98,-27.42c0.59,-7.62 5.8,-15.12 13.07,-18.69c4.28,-2.11 11.02,-3.4 17.75,-3.46h4.8v-12.71c0.06,-16 0.64,-17.99 5.98,-20.74c4.86,-2.46 10.96,-0.47 13.3,4.34c1.17,2.34 1.23,3.52 1.23,17.23v14.65l2.81,1.05c13.59,5.1 30.59,17.87 32.34,24.38c1.17,4.34 -0.88,8.79 -4.92,10.72c-4.1,1.93 -5.63,1.41 -13.89,-5.27c-4.69,-3.69 -12.83,-9.02 -15.29,-9.96c-0.88,-0.29 -1.05,0 -1.05,1.64c0,2.93 -1.58,8.5 -3.34,11.78c-1.93,3.46 -6.74,8.03 -10.43,9.79c-6.21,2.99 -15.88,4.16 -22.38,2.7v-0.03zM65.22,109.9c1.05,-0.47 2.4,-1.46 2.87,-2.29c1,-1.52 1.41,-5.39 0.7,-6.15c-0.64,-0.59 -12.66,-0.18 -13.95,0.53c-1.23,0.64 -1.46,4.92 -0.29,6.45c1.82,2.34 6.86,3.05 10.66,1.46h0z",
            "m6.33,103.4c-4.39,-1.99 -6.91,-6.04 -6.21,-9.9c0.23,-1.11 2.23,-4.8 4.51,-8.32c7.21,-11.19 17.64,-31.23 18.98,-36.56l0.35,-1.46h-8.67c-7.62,0 -8.91,-0.18 -10.66,-1.17c-2.99,-1.76 -4.34,-3.93 -4.34,-6.91c0,-3.52 1.64,-6.04 5.1,-7.73c2.81,-1.41 3.4,-1.46 13.89,-1.46h10.96l0.64,-3.93c0.35,-2.23 1.05,-6.86 1.58,-10.43c1,-7.21 1.93,-9.79 4.22,-12.19c2.34,-2.46 4.39,-3.34 7.85,-3.34c5.74,0 9.26,3.34 9.26,8.79c0,1.46 -0.64,5.8 -1.46,9.67c-0.76,3.87 -1.46,7.27 -1.46,7.56c0,0.94 2.99,-0.29 7.97,-3.28c6.04,-3.57 9.32,-4.22 12.42,-2.23c4.51,2.81 4.92,10.84 0.82,16.35c-2.7,3.63 -10.9,6.33 -20.92,6.91l-6.45,0.35l-1.99,5.33c-3.63,9.67 -9.43,22.73 -15.35,34.34c-6.74,13.3 -9.43,17.64 -11.72,18.98c-2.46,1.46 -6.86,1.76 -9.32,0.64h0z",
            "m109.17,57.17c-11.19,-4.69 -29.82,-13.3 -30.88,-14.24c-4.69,-4.22 -3.46,-12.42 2.17,-15.12c4.28,-1.99 6.56,-1.29 24.9,7.73c15.12,7.38 16.88,8.44 18.34,10.61c1.99,2.87 2.34,6.8 0.76,9.2c-1.29,1.99 -5.21,3.81 -8.26,3.81c-1.35,0 -4.34,-0.88 -7.03,-1.99z"
    };

    private static final String[] PATHS_TRANSLATION = {
            "M12.87,15.07l-2.54,-2.51l0.03,-0.03A17.52,17.52 0,0 0,14.07 6H17V4h-7V2H8v2H1v2h11.17C11.5,7.92 10.44,9.75 9,11.35C8.07,10.32 7.3,9.19 6.69,8h-2c0.73,1.63 1.73,3.17 2.98,4.56l-5.09,5.02L4,19l5,-5l3.11,3.11l0.76,-2.04M18.5,10h-2L12,22h2l1.12,-3h4.75L21,22h2l-4.5,-12m-2.62,7l1.62,-4.33L19.12,17h-3.24z"
    };

    private static final String[] PATHS_SPARKLE = {
            "M11.551,0.4179C11.7056,0 12.297,0 12.4515,0.4179L15.3818,8.3373C15.4304,8.4685 15.5341,8.5722 15.6653,8.6208L23.5846,11.551C24.0026,11.7056 24.0026,12.297 23.5846,12.4515L15.6653,15.3818C15.5341,15.4304 15.4304,15.5341 15.3818,15.6653L12.4515,23.5846C12.297,24.0026 11.7056,24.0026 11.551,23.5846L8.6208,15.6653C8.5722,15.5341 8.4685,15.4304 8.3373,15.3818L0.4179,12.4515C0,12.297 0,11.7056 0.4179,11.551L8.3373,8.6208C8.4685,8.5722 8.5722,8.4685 8.6208,8.3373L11.551,0.4179Z"
    };

    private final List<Path> basePaths;
    private final float viewportW;
    private final float viewportH;
    private final int intrinsicPx;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();

    private SpicyVectorIcon(String[] data, float viewportW, float viewportH, float density) {
        this.viewportW = viewportW;
        this.viewportH = viewportH;
        float safeDensity = density > 0f ? density : 1f;
        this.intrinsicPx = Math.max(1, Math.round(24f * safeDensity));
        this.basePaths = new ArrayList<>(data.length);
        for (String d : data) {
            basePaths.add(SvgPathParser.parse(d));
        }
        paint.setColor(0xFFFFFFFF);
        paint.setStyle(Paint.Style.FILL);
    }

    static Drawable forResId(int drawableRes) {
        return forResId(drawableRes, null);
    }

    static Drawable forResId(int drawableRes, android.content.Context context) {
        float density = 1f;
        try {
            if (context != null && context.getResources() != null) {
                density = context.getResources().getDisplayMetrics().density;
            } else {
                density = android.content.res.Resources.getSystem().getDisplayMetrics().density;
            }
        } catch (Throwable ignored) {
        }
        if (drawableRes == R.drawable.ic_spicy_lyrics_page) {
            return new SpicyVectorIcon(PATHS_LYRICS_PAGE, 24f, 24f, density);
        }
        if (drawableRes == R.drawable.ic_spicy_romanization) {
            return new SpicyVectorIcon(PATHS_ROMANIZATION, 125.45f, 131.07f, density);
        }
        if (drawableRes == R.drawable.ic_spicy_translation) {
            return new SpicyVectorIcon(PATHS_TRANSLATION, 24f, 24f, density);
        }
        if (drawableRes == R.drawable.ic_spicy_ai_sparkle) {
            return new SpicyVectorIcon(PATHS_SPARKLE, 24f, 24f, density);
        }
        return null;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float scale = Math.min(b.width() / viewportW, b.height() / viewportH);
        float dx = b.left + (b.width() - viewportW * scale) * 0.5f;
        float dy = b.top + (b.height() - viewportH * scale) * 0.5f;
        matrix.reset();
        matrix.setScale(scale, scale);
        matrix.postTranslate(dx, dy);
        for (Path p : basePaths) {
            scaled.reset();
            p.transform(matrix, scaled);
            canvas.drawPath(scaled, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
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
    public int getIntrinsicWidth() {
        return intrinsicPx;
    }

    @Override
    public int getIntrinsicHeight() {
        return intrinsicPx;
    }

    /** Minimal SVG path parser covering M/m/L/l/H/h/V/v/C/c/A/a/Z/z used by Spicy EX vector drawables. */
    private static final class SvgPathParser {
        private final String s;
        private int i;
        private final int n;

        private SvgPathParser(String s) {
            this.s = s;
            this.n = s.length();
        }

        static Path parse(String data) {
            return new SvgPathParser(data).read();
        }

        private Path read() {
            Path path = new Path();
            float cx = 0f, cy = 0f, sx = 0f, sy = 0f;
            char cmd = 0;
            while (true) {
                skipWs();
                if (i >= n) break;
                char ch = s.charAt(i);
                if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) {
                    cmd = ch;
                    i++;
                } else if (cmd == 0) {
                    break;
                }
                switch (cmd) {
                    case 'M':
                    case 'm': {
                        float x = nextFloat();
                        float y = nextFloat();
                        if (cmd == 'm') {
                            cx += x;
                            cy += y;
                        } else {
                            cx = x;
                            cy = y;
                        }
                        path.moveTo(cx, cy);
                        sx = cx;
                        sy = cy;
                        cmd = (cmd == 'm') ? 'l' : 'L';
                        break;
                    }
                    case 'L':
                    case 'l': {
                        float x = nextFloat();
                        float y = nextFloat();
                        if (cmd == 'l') {
                            cx += x;
                            cy += y;
                        } else {
                            cx = x;
                            cy = y;
                        }
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'H':
                    case 'h': {
                        float x = nextFloat();
                        cx = (cmd == 'h') ? cx + x : x;
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'V':
                    case 'v': {
                        float y = nextFloat();
                        cy = (cmd == 'v') ? cy + y : y;
                        path.lineTo(cx, cy);
                        break;
                    }
                    case 'C':
                    case 'c': {
                        float x1 = nextFloat(), y1 = nextFloat();
                        float x2 = nextFloat(), y2 = nextFloat();
                        float x = nextFloat(), y = nextFloat();
                        if (cmd == 'c') {
                            x1 += cx;
                            y1 += cy;
                            x2 += cx;
                            y2 += cy;
                            x += cx;
                            y += cy;
                        }
                        path.cubicTo(x1, y1, x2, y2, x, y);
                        cx = x;
                        cy = y;
                        break;
                    }
                    case 'A':
                    case 'a': {
                        float rx = Math.abs(nextFloat());
                        float ry = Math.abs(nextFloat());
                        float rot = nextFloat();
                        boolean large = nextFloat() != 0f;
                        boolean sweep = nextFloat() != 0f;
                        float x = nextFloat();
                        float y = nextFloat();
                        if (cmd == 'a') {
                            x += cx;
                            y += cy;
                        }
                        drawArc(path, cx, cy, x, y, rx, ry, rot, large, sweep);
                        cx = x;
                        cy = y;
                        break;
                    }
                    case 'Z':
                    case 'z': {
                        path.close();
                        cx = sx;
                        cy = sy;
                        cmd = 0;
                        break;
                    }
                    default:
                        i++;
                        break;
                }
            }
            return path;
        }

        private void skipWs() {
            while (i < n) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == ',') i++;
                else break;
            }
        }

        private float nextFloat() {
            skipWs();
            int start = i;
            if (i < n && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
            boolean dot = false;
            while (i < n) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') {
                    i++;
                } else if (c == '.' && !dot) {
                    dot = true;
                    i++;
                } else if ((c == 'e' || c == 'E') && i > start) {
                    i++;
                    if (i < n && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
                } else {
                    break;
                }
            }
            if (i == start) return 0f;
            return Float.parseFloat(s.substring(start, i));
        }

        private static void drawArc(Path p, float x0, float y0, float x1, float y1,
                                    float a, float b, float theta, boolean isMoreThanHalf, boolean isPositiveArc) {
            double thetaD = Math.toRadians(theta);
            double cosTheta = Math.cos(thetaD);
            double sinTheta = Math.sin(thetaD);
            double x0p = (x0 * cosTheta + y0 * sinTheta) / a;
            double y0p = (-x0 * sinTheta + y0 * cosTheta) / b;
            double x1p = (x1 * cosTheta + y1 * sinTheta) / a;
            double y1p = (-x1 * sinTheta + y1 * cosTheta) / b;
            double dx = x0p - x1p;
            double dy = y0p - y1p;
            double xm = (x0p + x1p) / 2;
            double ym = (y0p + y1p) / 2;
            double dsq = dx * dx + dy * dy;
            if (dsq == 0.0 || a == 0f || b == 0f) {
                p.lineTo(x1, y1);
                return;
            }
            double disc = 1.0 / dsq - 1.0 / 4.0;
            if (disc < 0.0) {
                float adjust = (float) (Math.sqrt(dsq) / 1.99999);
                drawArc(p, x0, y0, x1, y1, a * adjust, b * adjust, theta, isMoreThanHalf, isPositiveArc);
                return;
            }
            double s = Math.sqrt(disc);
            double sdx = s * dx;
            double sdy = s * dy;
            double cx, cy;
            if (isMoreThanHalf == isPositiveArc) {
                cx = xm - sdy;
                cy = ym + sdx;
            } else {
                cx = xm + sdy;
                cy = ym - sdx;
            }
            double eta0 = Math.atan2(y0p - cy, x0p - cx);
            double eta1 = Math.atan2(y1p - cy, x1p - cx);
            double sweep = eta1 - eta0;
            if (isPositiveArc != (sweep >= 0)) {
                sweep += sweep > 0 ? -Math.PI * 2 : Math.PI * 2;
            }
            cx *= a;
            cy *= b;
            double tcx = cx;
            cx = cx * cosTheta - cy * sinTheta;
            cy = tcx * sinTheta + cy * cosTheta;
            int numSegments = (int) Math.ceil(Math.abs(sweep * 4 / Math.PI));
            double eta1x = x0, eta1y = y0;
            double ep1x = -a * cosTheta * Math.sin(eta0) - b * sinTheta * Math.cos(eta0);
            double ep1y = -a * sinTheta * Math.sin(eta0) + b * cosTheta * Math.cos(eta0);
            double anglePerSegment = sweep / numSegments;
            for (int seg = 0; seg < numSegments; seg++) {
                double eta2 = eta0 + anglePerSegment;
                double sinEta2 = Math.sin(eta2);
                double cosEta2 = Math.cos(eta2);
                double e2x = cx + a * cosTheta * cosEta2 - b * sinTheta * sinEta2;
                double e2y = cy + a * sinTheta * cosEta2 + b * cosTheta * sinEta2;
                double ep2x = -a * cosTheta * sinEta2 - b * sinTheta * cosEta2;
                double ep2y = -a * sinTheta * sinEta2 + b * cosTheta * cosEta2;
                double tanDiff2 = Math.tan((eta2 - eta0) / 2);
                double alpha = Math.sin(eta2 - eta0) * (Math.sqrt(4 + 3 * tanDiff2 * tanDiff2) - 1) / 3;
                p.cubicTo((float) (eta1x + alpha * ep1x), (float) (eta1y + alpha * ep1y),
                        (float) (e2x - alpha * ep2x), (float) (e2y - alpha * ep2y),
                        (float) e2x, (float) e2y);
                eta0 = eta2;
                eta1x = e2x;
                eta1y = e2y;
                ep1x = ep2x;
                ep1y = ep2y;
            }
        }
    }
}
