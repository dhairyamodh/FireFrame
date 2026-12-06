package com.fireframe.home;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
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
    Bitmap shaderFor, oldFor;
    final Paint old = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); // the picture fading out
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

    // Anchored glass takes its picture from where it is laid out, ignoring moves and scales on the way there,
    // so it is drawn once and can be animated as a texture (Control Center's tiles grow and slide).
    boolean anchored;
    GlassView anchored() {
        anchored = true;
        return this;
    }

    void layoutLocation(int[] out) {
        int x = 0, y = 0;
        View v = this;
        while (v != null) {
            x += v.getLeft() - (v == this ? 0 : v.getScrollX());
            y += v.getTop() - (v == this ? 0 : v.getScrollY());
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        out[0] = x;
        out[1] = y;
    }

    boolean light; // the dock: a light frost that keeps the photo behind it recognisable
    GlassView light() {
        light = true;
        return this;
    }

    GlassView liquid() {
        liquid = true;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1.5f, s.px(2f)));
        return this;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (!liquid || h == sheenH) return;
        sheenH = h;
        sheen.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.55f, 0x2EFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new android.graphics.LinearGradient(0, 0, 0, h, new int[] {0x73FFFFFF, 0x26FFFFFF, 0x0FFFFFFF, 0x2EFFFFFF},
                new float[] {0f, 0.25f, 0.75f, 1f}, Shader.TileMode.CLAMP));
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

    // Same centre-crop as the wallpaper, shifted to this view's place on screen (loc).
    void place(Bitmap bg) {
        float k = Math.max((float) s.screenW / bg.getWidth(), (float) s.screenH / bg.getHeight());
        m.setScale(k, k);
        m.postTranslate((s.screenW - bg.getWidth() * k) / 2 - loc[0], (s.screenH - bg.getHeight() * k) / 2 - loc[1]);
    }

    void drawGlass(Canvas c) {
        rect.set(0, 0, getWidth(), getHeight());
        Bitmap bg = light && s.wall.frost != null ? s.wall.frost : s.wall.blur;
        // While a new wallpaper fades in, the glass fades from the old picture to the new one with it: switching
        // at once showed the new picture in the glass before it was on screen.
        Bitmap was = s.wall.glassFade < 1f ? (light && s.wall.oldFrost != null ? s.wall.oldFrost : s.wall.oldBlur) : null;
        if (bg != null) {
            if (shaderFor != bg) {
                photo.setShader(new BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                shaderFor = bg;
            }
            if (anchored) layoutLocation(loc);
            else getLocationInWindow(loc);
            if (was != null) {
                if (oldFor != was) {
                    old.setShader(new BitmapShader(was, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                    oldFor = was;
                }
                place(was);
                old.getShader().setLocalMatrix(m);
                c.drawRoundRect(rect, radius, radius, old);
                photo.setAlpha(Math.round(255 * s.wall.glassFade));
            } else photo.setAlpha(255);
            place(bg);
            photo.getShader().setLocalMatrix(m);
            c.drawRoundRect(rect, radius, radius, photo);
        }
        c.drawRoundRect(rect, radius, radius, tint);
        if (!light && mood != 0) {
            moodPaint.setColor(mood);
            c.drawRoundRect(rect, radius, radius, moodPaint);
        }
        if (liquid) {
            c.drawRoundRect(rect, radius, radius, sheen);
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
