package com.fireframe.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The Apple TV look: every app as a colourful 16:9 card, and the card that lifts, casts a shadow and
// catches the light when it is focused.
final class Tv {
    private Tv() {}

    // Rendered artwork by "package|WxH". Shared by the app and the overlay copy, which run in one process.
    static final Map<String, Bitmap> ART = new java.util.concurrent.ConcurrentHashMap<>(); // also filled ahead of time on a background thread (HomeScreen.warmUp)
    static final Paint FILTER = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    static void forgetAll() { ART.clear(); }

    // The app's artwork at w x h pixels: its TV banner if it has one, otherwise its icon (or white logo)
    // on a field of the icon's own colour.
    static Bitmap art(HomeScreen s, String p, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        String key = p + "|" + w + "x" + h;
        Bitmap b = ART.get(key);
        if (b != null) return b;
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Drawable banner = banner(s.pm, p);
        if (banner != null && banner.getIntrinsicWidth() > 0 && banner.getIntrinsicHeight() > 0) {
            c.drawColor(0xFF1C1C1E);
            drawBanner(c, banner, w, h);
        } else {
            Bitmap icon = iconBitmap(s.pm, p, 192);
            field(c, w, h, icon == null ? 0xFF3A3A3C : tone(icon));
            String logo = HomeScreen.LOGOS.get(p);
            Bitmap lb = logo != null ? s.logo(logo) : null;
            if (lb != null) {
                float k = Math.min(w * 0.56f / lb.getWidth(), h * 0.42f / lb.getHeight());
                float lw = lb.getWidth() * k, lh = lb.getHeight() * k;
                c.drawBitmap(lb, null, new RectF((w - lw) / 2, (h - lh) / 2, (w + lw) / 2, (h + lh) / 2), FILTER);
            } else if (icon != null) {
                float is = h * 0.58f;
                c.drawBitmap(icon, null, new RectF((w - is) / 2, (h - is) / 2, (w + is) / 2, (h + is) / 2), FILTER);
            }
        }
        ART.put(key, b);
        return b;
    }

    // A folder: a frosted card with its first four apps on it, two by two.
    static Bitmap folderArt(HomeScreen s, List<String> apps, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0x4DFFFFFF);
        int gap = Math.max(2, Math.round(h * 0.08f));
        int cw = (w - gap * 3) / 2, ch = (h - gap * 3) / 2;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Matrix m = new Matrix();
        for (int i = 0; i < Math.min(4, apps.size()); i++) {
            Bitmap a = art(s, apps.get(i), cw, ch);
            float x = gap + (i % 2) * (cw + gap), y = gap + (i / 2) * (ch + gap);
            BitmapShader sh = new BitmapShader(a, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            m.setTranslate(x, y);
            sh.setLocalMatrix(m);
            p.setShader(sh);
            float r = ch * 0.12f;
            c.drawRoundRect(new RectF(x, y, x + cw, y + ch), r, r, p);
        }
        return b;
    }

    static Drawable banner(PackageManager pm, String p) {
        try {
            Intent i = pm.getLeanbackLaunchIntentForPackage(p);
            if (i != null) {
                Drawable d = pm.getActivityBanner(i);
                if (d != null) return d;
            }
        } catch (Exception ignored) {
            // no banner on the activity: try the app's
        }
        try {
            return pm.getApplicationBanner(p);
        } catch (Exception e) {
            return null;
        }
    }

    // A TV banner is 16:9 and the card 5:3: covering the card cut ~3% off each side, and logos that reach the
    // banner's edges (Spotify's) lost their ends. So the whole banner is fitted, and the thin bands left above and
    // below are filled by stretching its own edge rows, which on a banner's plain or graded background can't be seen.
    static void drawBanner(Canvas c, Drawable d, int w, int h) {
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
        float k = Math.min((float) w / iw, (float) h / ih);
        int dw = Math.max(1, Math.round(iw * k)), dh = Math.max(1, Math.round(ih * k));
        if (dw >= w - 1 && dh >= h - 1) { // same shape: nothing to fill
            drawCover(c, d, w, h);
            return;
        }
        Bitmap fit = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, dw, dh);
        d.draw(new Canvas(fit));
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        BitmapShader sh = new BitmapShader(fit, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float[] off = logoOffset(fit);
        m.setTranslate((w - dw) / 2f + off[0], (h - dh) / 2f + off[1]);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        c.drawRect(0, 0, w, h, p);
        fit.recycle();
    }

    // Some banners are a logo on a plain field but not centred on it (Spotify's sits to the right). If the four
    // corners share one colour, find the logo (everything clearly different from that colour) and return the shift
    // that centres it. Photos and gradients, whose corners differ or whose content fills the banner, stay as they are.
    static float[] logoOffset(Bitmap b) {
        float[] none = {0, 0};
        int w = b.getWidth(), h = b.getHeight();
        if (w < 8 || h < 8) return none;
        int bg = b.getPixel(1, 1);
        int[] corners = {b.getPixel(w - 2, 1), b.getPixel(1, h - 2), b.getPixel(w - 2, h - 2)};
        for (int c : corners) if (dist(c, bg) > 40) return none;
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int l = w, r = -1, t = h, btm = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (dist(px[y * w + x], bg) > 60) {
                    if (x < l) l = x;
                    if (x > r) r = x;
                    if (y < t) t = y;
                    if (y > btm) btm = y;
                }
            }
        }
        if (r < 0 || r - l > w * 0.92f) return none; // nothing found, or it fills the banner
        return new float[] {(w - 1) / 2f - (l + r) / 2f, (h - 1) / 2f - (t + btm) / 2f};
    }

    static int dist(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255))
                + Math.abs((a & 255) - (b & 255));
    }

    // Scales d to cover w x h, keeping its proportions, centred.
    static void drawCover(Canvas c, Drawable d, int w, int h) {
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
        float k = Math.max((float) w / iw, (float) h / ih);
        int dw = Math.round(iw * k), dh = Math.round(ih * k);
        int x = (w - dw) / 2, y = (h - dh) / 2;
        d.setBounds(x, y, x + dw, y + dh);
        d.draw(c);
    }

    static Bitmap iconBitmap(PackageManager pm, String p, int size) {
        try {
            Drawable d = pm.getApplicationIcon(p);
            Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, size, size);
            d.draw(c);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    // The icon's most vivid colour, or graphite for a grey icon.
    static int tone(Bitmap icon) {
        Bitmap small = Bitmap.createScaledBitmap(icon, 24, 24, true);
        int[] px = new int[24 * 24];
        small.getPixels(px, 0, 24, 0, 0, 24, 24);
        float[] hsv = new float[3];
        float max = 0;
        for (int c : px) {
            if (Color.alpha(c) < 160) continue;
            Color.colorToHSV(c, hsv);
            max = Math.max(max, hsv[1] * hsv[2]);
        }
        if (max < 0.18f) return 0xFF2C2C2E;
        long r = 0, g = 0, bl = 0;
        int n = 0;
        for (int c : px) {
            if (Color.alpha(c) < 160) continue;
            Color.colorToHSV(c, hsv);
            if (hsv[1] * hsv[2] >= max * 0.7f) {
                r += Color.red(c);
                g += Color.green(c);
                bl += Color.blue(c);
                n++;
            }
        }
        if (n == 0) return 0xFF2C2C2E;
        Color.colorToHSV(Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n)), hsv);
        hsv[2] = Math.max(0.45f, Math.min(0.85f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    static int shade(int color, float k) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[2] = Math.max(0f, Math.min(1f, hsv[2] * k));
        if (k > 1) hsv[1] *= 0.9f;
        return Color.HSVToColor(hsv);
    }

    // A field of one colour, lit from the top left like a lacquered card.
    static void field(Canvas c, int w, int h, int tone) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w * 0.4f, h, shade(tone, 1.2f), shade(tone, 0.6f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(new RadialGradient(w * 0.3f, 0, w * 0.8f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    // A rounded card that shows one bitmap. Focused, it glows softly from the top (tvOS 26 has no sweeping shine).
    static final class Card extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect = new RectF();
        final Matrix m = new Matrix(), sm = new Matrix();
        final float radius;
        Bitmap bitmap;
        float glow, sweepAt = -1;
        int shaderW, shaderH;
        ValueAnimator glowAnim, sweepAnim;

        Card(Context c, float radius) {
            super(c);
            this.radius = radius;
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(Math.max(1f, radius / 10f));
            edge.setColor(0x26FFFFFF);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Card.this.radius);
                }
            });
            if (Build.VERSION.SDK_INT >= 28) {
                setOutlineAmbientShadowColor(0xFF000000);
                setOutlineSpotShadowColor(0xFF000000);
            }
        }

        void setBitmap(Bitmap b) {
            bitmap = b;
            paint.setShader(b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            if (w == shaderW && h == shaderH) return;
            shaderW = w;
            shaderH = h;
            gloss.setShader(new LinearGradient(0, 0, 0, h * 0.65f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            shine.setShader(new LinearGradient(0, 0, w * 0.45f, h, new int[] {0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF},
                    new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            rect.set(0, 0, w, h);
            if (bitmap != null) {
                m.setScale(w / bitmap.getWidth(), h / bitmap.getHeight());
                paint.getShader().setLocalMatrix(m);
                c.drawRoundRect(rect, radius, radius, paint);
            }
            if (glow > 0) {
                gloss.setAlpha(Math.round(255 * glow));
                c.drawRoundRect(rect, radius, radius, gloss);
            }
            if (sweepAt >= 0 && shine.getShader() != null) {
                // The band runs on a slant, so it must travel from wholly before the card to wholly past it,
                // corners included; it also fades in and out, so it never pops on or off.
                float reach = w * 0.45f + h * h / (w * 0.45f);
                sm.setTranslate(-reach + sweepAt * (reach + w + h * h / (w * 0.45f)), 0);
                shine.getShader().setLocalMatrix(sm);
                shine.setAlpha(Math.round(255 * (float) Math.sin(Math.PI * sweepAt)));
                c.drawRoundRect(rect, radius, radius, shine);
            }
            float e = edge.getStrokeWidth() / 2;
            rect.inset(e, e);
            c.drawRoundRect(rect, radius - e, radius - e, edge);
        }

        void setGlow(float g) {
            if (glowAnim != null) glowAnim.cancel();
            glow = g;
            invalidate();
        }

        void glowTo(float target) {
            if (glowAnim != null) glowAnim.cancel();
            glowAnim = ValueAnimator.ofFloat(glow, target);
            glowAnim.setDuration(220);
            glowAnim.addUpdateListener(a -> { glow = (float) a.getAnimatedValue(); invalidate(); });
            glowAnim.start();
        }

        // One band of light across the card, the way an Apple TV icon catches the light as it lifts.
        void sweep() {
            if (sweepAnim != null) sweepAnim.cancel();
            sweepAnim = ValueAnimator.ofFloat(0f, 1f);
            sweepAnim.setDuration(900);
            sweepAnim.setStartDelay(80);
            sweepAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            sweepAnim.addUpdateListener(a -> { sweepAt = (float) a.getAnimatedValue(); invalidate(); });
            sweepAnim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) { sweepAt = -1; invalidate(); }
            });
            sweepAnim.start();
        }

        void stopSweep() {
            if (sweepAnim != null) sweepAnim.cancel();
            sweepAt = -1;
            invalidate();
        }
    }

    // The Settings icon, drawn rather than scaled up from a small bitmap so it stays sharp at any size:
    // a grey rounded square, lit from the top, with a silver gear on it.
    static final class SettingsIcon extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        final android.graphics.Path gear = new android.graphics.Path();

        SettingsIcon(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h);
            float x0 = (w - s) / 2, y0 = (h - s) / 2, cx = w / 2, cy = h / 2;
            r.set(x0, y0, x0 + s, y0 + s);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, y0, 0, y0 + s, 0xFF9A9AA0, 0xFF4A4A4F, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, s * 0.225f, s * 0.225f, p);
            p.setShader(new LinearGradient(0, y0, 0, y0 + s * 0.5f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, s * 0.225f, s * 0.225f, p);
            // The gear: a ring with twelve rounded teeth, a dark hub and a light axle.
            float ro = s * 0.36f, ri = s * 0.29f, tw = s * 0.075f;
            gear.reset();
            gear.addCircle(cx, cy, ri, android.graphics.Path.Direction.CW);
            for (int i = 0; i < 12; i++) {
                double a = Math.PI * 2 * i / 12;
                android.graphics.Path tooth = new android.graphics.Path();
                tooth.addRoundRect(new RectF(cx - tw / 2, cy - ro, cx + tw / 2, cy - ri + tw), tw * 0.3f, tw * 0.3f,
                        android.graphics.Path.Direction.CW);
                Matrix m = new Matrix();
                m.setRotate((float) Math.toDegrees(a), cx, cy);
                tooth.transform(m);
                gear.op(tooth, android.graphics.Path.Op.UNION);
            }
            p.setShader(new LinearGradient(0, cy - ro, 0, cy + ro, 0xFFF4F4F6, 0xFFB8B8BE, Shader.TileMode.CLAMP));
            c.drawPath(gear, p);
            p.setShader(null);
            p.setColor(0xFF505055);
            c.drawCircle(cx, cy, s * 0.17f, p);
            p.setShader(new LinearGradient(0, cy - s * 0.08f, 0, cy + s * 0.08f, 0xFFE8E8EC, 0xFFA8A8AE, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, s * 0.075f, p);
            p.setShader(null);
        }
    }
}
