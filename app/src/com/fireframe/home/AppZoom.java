package com.fireframe.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

// An app opening, the tvOS 26 way: a window grows out of the icon's place until it fills the screen. Its colour
// is the icon's own, softly blurred; the icon itself only grows a little, staying sharp in the middle, and
// fades as the window takes over. (Scaling the icon itself to full screen looked coarse.)
final class AppZoom extends View {
    final RectF from = new RectF(), now = new RectF();
    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Matrix m = new Matrix(), im = new Matrix();
    final Bitmap icon, soft;
    final float fromRadius;
    float t;

    AppZoom(Context c, Bitmap icon, RectF from, float radius) {
        super(c);
        this.icon = icon;
        this.from.set(from);
        this.fromRadius = radius;
        // The window takes the icon's own background colour (its corner), like an app's launch screen.
        soft = null;
        int bg = 0xFF1C1C1E;
        try {
            if (icon != null) bg = icon.getPixel(Math.min(4, icon.getWidth() - 1), Math.min(4, icon.getHeight() - 1)) | 0xFF000000;
        } catch (Exception e) { /* a hardware bitmap can't be read: keep the dark grey */ }
        fill.setColor(bg);
        if (icon != null) iconPaint.setShader(new BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        shade.setColor(0x33000000);
    }

    void setProgress(float p) {
        t = p;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        now.set(lerp(from.left, 0, t), lerp(from.top, 0, t), lerp(from.right, w, t), lerp(from.bottom, h, t));
        float r = lerp(fromRadius, 0, Math.min(1f, t * 1.4f));
        if (soft != null) {
            float k = Math.max(now.width() / soft.getWidth(), now.height() / soft.getHeight());
            m.setScale(k, k);
            m.postTranslate(now.centerX() - soft.getWidth() * k / 2, now.centerY() - soft.getHeight() * k / 2);
            fill.getShader().setLocalMatrix(m);
        }
        c.drawRoundRect(now, r, r, fill);
        c.drawRoundRect(now, r, r, shade);
        // The icon: from its own size to a third larger, centred on the window, gone by half-way.
        float a = t < 0.15f ? 1f : Math.max(0f, 1f - (t - 0.15f) / 0.35f); // gone by half-way
        if (icon != null && a > 0) {
            float s = 1f + 0.35f * t;
            float iw = from.width() * s, ih = from.height() * s;
            float x = now.centerX() - iw / 2, y = now.centerY() - ih / 2;
            im.setScale(iw / icon.getWidth(), ih / icon.getHeight());
            im.postTranslate(x, y);
            iconPaint.getShader().setLocalMatrix(im);
            iconPaint.setAlpha(Math.round(255 * a));
            float ir = fromRadius * s;
            c.drawRoundRect(x, y, x + iw, y + ih, ir, ir, iconPaint);
        }
    }

    static float lerp(float a, float b, float t) { return a + (b - a) * t; }
}
