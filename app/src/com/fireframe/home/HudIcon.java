package com.fireframe.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

// Thin line icons to match the buttons at the top: the grid and the gear are the ones from there.
final class HudIcon extends View {
    final HomeScreen s;
    final int kind;
    final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final RectF box = new RectF();
    Bitmap bmp;
    android.graphics.drawable.Drawable sym; // a Material Symbols Rounded glyph (res/drawable/sym_*), the nearest free cousin of SF Symbols
    int symColor = 0xFFFFFFFF;
    boolean filled;

    void setFilled(boolean f) {
        if (f != filled) {
            filled = f;
            invalidate();
        }
    }

    // Dark on a focused white button, white otherwise; the bitmap icons are white, so they are tinted too.
    int baseColor = 0xFFFFFFFF; // its colour at rest: white, or e.g. blue for a connected Wi-Fi

    void setBaseColor(int color) {
        baseColor = color;
        setTint(color);
    }

    void setTint(int color) {
        if (color == 0xFFFFFFFF) color = baseColor;
        symColor = color;
        if (sym != null) sym.setTint(color);
        line.setColor(color);
        line.setColorFilter(color == 0xFFFFFFFF ? null
                : new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
        invalidate();
    }

    HudIcon(HomeScreen s, int kind) {
        super(s.ctx);
        this.s = s;
        this.kind = kind;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(2, s.px(3.5f)));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(0xFFFFFFFF);
        String name = kind == QuickMenu.HUD_APPS ? "apps" : kind == QuickMenu.HUD_SETTINGS ? "settings"
                : kind == QuickMenu.HUD_IMAGE ? "wallpaper" : kind == QuickMenu.HUD_WIFI ? "wifi" : kind == QuickMenu.HUD_WIFI_OFF ? "wifi_off"
                : kind == QuickMenu.HUD_SLEEP ? "dark_mode" : kind == QuickMenu.HUD_REMOTE ? "settings_remote"
                : kind == QuickMenu.HUD_PROFILE ? "person" : kind == QuickMenu.HUD_POWER ? "power"
                : kind == QuickMenu.HUD_AUDIO ? "volume" : kind == QuickMenu.HUD_CONTROLS ? "toggle_on"
                : kind == QuickMenu.HUD_DISPLAY ? "brightness" : kind == QuickMenu.HUD_TUNE ? "tune" : null;
        if (name != null) {
            int id = s.ctx.getResources().getIdentifier("sym_" + name, "drawable", s.ctx.getPackageName());
            if (id != 0) {
                sym = s.ctx.getResources().getDrawable(id, null).mutate();
                sym.setTint(symColor);
            }
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (sym != null) {
            sym.setBounds(0, 0, (int) w, (int) h);
            sym.draw(c);
            return;
        }
        if (bmp != null) {
            box.set(w * 0.14f, h * 0.14f, w * 0.86f, h * 0.86f);
            c.drawBitmap(bmp, null, box, line);
            return;
        }
        if (kind == QuickMenu.HUD_CONTROLS) { // Control Center: two switches, one on each side
            float r = h * 0.13f;
            box.set(w * 0.12f, h * 0.34f - r, w * 0.88f, h * 0.34f + r);
            c.drawRoundRect(box, r, r, line);
            box.set(w * 0.12f, h * 0.68f - r, w * 0.88f, h * 0.68f + r);
            c.drawRoundRect(box, r, r, line);
            line.setStyle(Paint.Style.FILL);
            c.drawCircle(w * 0.12f + r, h * 0.34f, r * 0.62f, line);
            c.drawCircle(w * 0.88f - r, h * 0.68f, r * 0.62f, line);
            line.setStyle(Paint.Style.STROKE);
            return;
        }
        if (kind == QuickMenu.HUD_WIFI) {
            float cx = w * 0.5f, cy = h * 0.8f;
            for (float r : new float[] {w * 0.2f, w * 0.38f, w * 0.56f}) {
                box.set(cx - r, cy - r, cx + r, cy + r);
                c.drawArc(box, 225, 90, false, line);
            }
            line.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, w * 0.06f, line);
            line.setStyle(Paint.Style.STROKE);
            return;
        }
        if (kind == QuickMenu.HUD_REMOTE) {
            box.set(w * 0.32f, h * 0.08f, w * 0.68f, h * 0.92f);
            c.drawRoundRect(box, w * 0.18f, w * 0.18f, line);
            c.drawCircle(w * 0.5f, h * 0.3f, w * 0.09f, line);
            line.setStyle(Paint.Style.FILL);
            c.drawCircle(w * 0.5f, h * 0.58f, w * 0.035f, line);
            c.drawCircle(w * 0.5f, h * 0.72f, w * 0.035f, line);
            line.setStyle(Paint.Style.STROKE);
            return;
        }
        if (kind == QuickMenu.HUD_PROFILE) {
            c.drawCircle(w * 0.5f, h * 0.34f, w * 0.17f, line);
            box.set(w * 0.2f, h * 0.6f, w * 0.8f, h * 1.2f);
            c.drawArc(box, 180, 180, false, line); // shoulders
        } else if (kind == QuickMenu.HUD_SLEEP) {
            Path moon = new Path(), bite = new Path();
            moon.addCircle(w * 0.48f, h * 0.52f, w * 0.34f, Path.Direction.CW);
            bite.addCircle(w * 0.64f, h * 0.4f, w * 0.3f, Path.Direction.CW);
            moon.op(bite, Path.Op.DIFFERENCE);
            line.setStyle(filled ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
            c.drawPath(moon, line);
            line.setStyle(Paint.Style.STROKE);
        } else { // mirroring: a screen with waves reaching it
            box.set(w * 0.1f, h * 0.2f, w * 0.9f, h * 0.72f);
            c.drawRoundRect(box, s.px(6), s.px(6), line);
            c.drawLine(w * 0.36f, h * 0.84f, w * 0.64f, h * 0.84f, line);
            float cx = w * 0.2f, cy = h * 0.62f;
            for (float r : new float[] {w * 0.1f, w * 0.18f, w * 0.26f}) {
                box.set(cx - r, cy - r, cx + r, cy + r);
                c.drawArc(box, 270, 90, false, line);
            }
        }
    }
}
