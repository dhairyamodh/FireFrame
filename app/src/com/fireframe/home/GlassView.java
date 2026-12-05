package com.fireframe.home;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.FrameLayout;

// Draws the blurred photo exactly behind itself, so it looks like frosted glass over the wallpaper.
final class GlassView extends FrameLayout {
    final HomeScreen s;
    float radius;
    final Paint photo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    final Matrix m = new Matrix();
    final int[] loc = new int[2];
    Bitmap shaderFor;
    // Liquid glass, as on Apple TV since tvOS 26: a light frost, a sheen across the top, and a rim of light that is
    // bright along the top edge and fades down the sides.
    boolean liquid;
    final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    int sheenH;

    static int mood; // the "Glass" setting's shade over every glass but the dock's, which has its own tint
    final Paint moodPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    float glassAlpha = 1f; // the glass alone, not what is on it: Control Center fades the capsule's glass away

    public void setGlassAlpha(float a) {
        glassAlpha = a;
        invalidate();
    }

    boolean light; // the dock: a light frost that keeps the photo behind it recognisable
    GlassView light() {
        light = true;
        return this;
    }

    final Paint lens = new Paint(Paint.ANTI_ALIAS_FLAG);

    GlassView liquid() {
        liquid = true;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(2f, s.px(2.6f)));
        lens.setStyle(Paint.Style.STROKE);
        lens.setStrokeWidth(s.px(10));
        // tvOS 26 glass is vivid, not grey: the colours behind it come through stronger and a touch brighter.
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        cm.setSaturation(1.7f);
        android.graphics.ColorMatrix lift = new android.graphics.ColorMatrix();
        lift.setScale(1.12f, 1.12f, 1.12f, 1f);
        cm.postConcat(lift);
        photo.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        return this;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!liquid || h == sheenH) return;
        sheenH = h;
        sheen.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.4f, 0x0FFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        // The rim catches light from the top left and, more weakly, the bottom right, as tvOS 26's glass does.
        float d = Math.max(w, h);
        rim.setShader(new android.graphics.LinearGradient(0, 0, d * 0.7f, d * 0.7f,
                new int[] {0xCCFFFFFF, 0x40FFFFFF, 0x14FFFFFF, 0x40FFFFFF, 0x99FFFFFF},
                new float[] {0f, 0.25f, 0.5f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        // Just inside the rim, a soft band of light: the thickness of the glass bending the picture at its edge.
        lens.setShader(new android.graphics.LinearGradient(0, 0, d * 0.7f, d * 0.7f,
                new int[] {0x29FFFFFF, 0x08FFFFFF, 0x00FFFFFF, 0x08FFFFFF, 0x1FFFFFFF},
                new float[] {0f, 0.3f, 0.5f, 0.7f, 1f}, Shader.TileMode.CLAMP));
    }

    void radiusTo(float r) {
        radius = r;
        invalidate();
    }

    void setTint(int color) {
        tint.setColor(color);
        invalidate();
    }

    GlassView(HomeScreen s, int radius, int tintColor) {
        super(s.ctx);
        this.s = s;
        this.radius = s.px(radius);
        tint.setColor(tintColor);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1, s.px(1.5f)));
        edge.setColor(radius > 0 ? 0x1FFFFFFF : 0);
        setWillNotDraw(false);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (glassAlpha <= 0f) return;
        int saved = glassAlpha < 1f ? c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(glassAlpha * 255)) : -1;
        drawGlass(c);
        if (saved >= 0) c.restoreToCount(saved);
    }

    void drawGlass(Canvas c) {
        rect.set(0, 0, getWidth(), getHeight());
        Bitmap bg = light && s.wall.frost != null ? s.wall.frost : s.wall.blur;
        if (bg != null) {
            if (shaderFor != bg) {
                photo.setShader(new BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                shaderFor = bg;
            }
            // Same centre-crop as the wallpaper, shifted to this view's place on screen.
            float k = Math.max((float) s.screenW / bg.getWidth(), (float) s.screenH / bg.getHeight());
            getLocationInWindow(loc);
            m.setScale(k, k);
            m.postTranslate((s.screenW - bg.getWidth() * k) / 2 - loc[0], (s.screenH - bg.getHeight() * k) / 2 - loc[1]);
            photo.getShader().setLocalMatrix(m);
            c.drawRoundRect(rect, radius, radius, photo);
        }
        c.drawRoundRect(rect, radius, radius, tint);
        if (!light && mood != 0) {
            // Liquid tiles take only half the shade, so they stay clear rather than going grey.
            moodPaint.setColor(liquid ? (mood & 0x00FFFFFF) | (((mood >>> 24) / 2) << 24) : mood);
            c.drawRoundRect(rect, radius, radius, moodPaint);
        }
        if (liquid) {
            c.drawRoundRect(rect, radius, radius, sheen);
            float l = lens.getStrokeWidth() / 2;
            rect.inset(l, l);
            c.drawRoundRect(rect, Math.max(0, radius - l), Math.max(0, radius - l), lens);
            rect.set(0, 0, getWidth(), getHeight());
            float e = rim.getStrokeWidth() / 2;
            rect.inset(e, e);
            c.drawRoundRect(rect, radius - e, radius - e, rim);
            return;
        }
        if (radius > 0) {
            float e = edge.getStrokeWidth() / 2;
            rect.inset(e, e);
            c.drawRoundRect(rect, radius - e, radius - e, edge);
        }
    }
}
