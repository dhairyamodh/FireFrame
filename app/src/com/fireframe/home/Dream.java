package com.fireframe.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.dreams.DreamService;
import android.text.format.DateFormat;
import android.view.View;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

// The screensaver, in the spirit of tvOS 26: one of the wallpapers drifts slowly (a gentle zoom and pan), and a
// large clock of frosted glass floats over it, the picture showing softly through its digits. Every 40 s (a setting) the next
// picture fades in. Any key ends it. Made here, not Apple's: our own pictures and a free rounded font (Quicksand, OFL).
public class Dream extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false); // a key press wakes the TV up
        setFullscreen(true);
        setScreenBright(true);
        setContentView(new Saver(this));
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        HomeService.hideOverlay(); // the overlay is above the screensaver's window: out of the way while it shows
    }

    static final class Saver extends View {
        static final long FADE_MS = 2500;
        final long SHOW_MS; // Settings > Screensaver > Change every
        final boolean clock; // Settings > Screensaver > Clock
        final Handler main = new Handler(Looper.getMainLooper());
        final List<String> keys = new ArrayList<>();
        final Paint photo = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix m = new Matrix(), bm = new Matrix();
        final Path digits = new Path();
        final RectF bounds = new RectF();
        Slide cur, prev;
        int next;
        String shown = "";
        boolean running;

        static final class Slide {
            Bitmap pic, blur;
            BitmapShader shader;
            long start;
            int dir; // which way it drifts
        }

        Saver(Context c) {
            super(c);
            android.content.SharedPreferences p = c.getSharedPreferences("fireframe", Context.MODE_PRIVATE);
            String pics = p.getString("saver_pics", "all");
            for (String[] w : Wallpapers.WALLPAPERS) if (pics.equals("all") || pics.equals(w[2])) keys.add(w[0]);
            if (keys.isEmpty()) for (String[] w : Wallpapers.WALLPAPERS) keys.add(w[0]);
            long every;
            try { every = Long.parseLong(p.getString("saver_every", "40")) * 1000; } catch (Exception e) { every = 40000; }
            SHOW_MS = every;
            clock = !"off".equals(p.getString("saver_clock", "on"));
            Collections.shuffle(keys);
            Typeface face;
            try {
                face = new Typeface.Builder(c.getAssets(), "fonts/Quicksand.ttf").setFontVariationSettings("'wght' 700").build();
            } catch (Exception e) {
                face = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            }
            text.setTypeface(face);
            text.setTextAlign(Paint.Align.LEFT);
            tint.setColor(0x33FFFFFF); // a light white wash over the frost, as on the dock
            rim.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            running = true;
            advance();
            postInvalidateOnAnimation();
        }

        @Override
        protected void onDetachedFromWindow() {
            running = false;
            main.removeCallbacksAndMessages(null);
            super.onDetachedFromWindow();
        }

        // The next picture is decoded off the main thread; it starts fading in once it's ready.
        void advance() {
            if (!running || keys.isEmpty()) return;
            final String key = keys.get(next++ % keys.size());
            final Context c = getContext();
            new Thread(() -> {
                Slide s = new Slide();
                try (InputStream in = c.getAssets().open("wallpapers/" + key + ".jpg")) {
                    s.pic = BitmapFactory.decodeStream(in);
                } catch (Exception | OutOfMemoryError e) {
                    s.pic = null;
                }
                if (s.pic == null) { main.post(this::advance); return; }
                s.blur = Wallpapers.blurred(s.pic, 480, 1, 2); // the dock's light frost: the picture stays recognisable
                s.pic.prepareToDraw();
                s.dir = next % 4;
                main.post(() -> {
                    if (!running) return;
                    if (prev != null && prev != cur) recycle(prev);
                    prev = cur;
                    s.start = SystemClock.uptimeMillis();
                    cur = s;
                    main.postDelayed(this::advance, SHOW_MS);
                    invalidate();
                });
            }, "saver").start();
        }

        static void recycle(Slide s) {
            if (s.pic != null) s.pic.recycle();
            if (s.blur != null) s.blur.recycle();
        }

        // A slow drift: 1.0 -> 1.03 over the picture's time, panning a little. Kept small: the pictures are screen-sized,
        // and every bit of zoom softens them.
        void place(Slide s, long now, Matrix out) {
            float w = getWidth(), h = getHeight();
            float t = Math.min(1f, (now - s.start) / (float) (SHOW_MS + FADE_MS));
            float base = Math.max(w / s.pic.getWidth(), h / s.pic.getHeight());
            float k = base * (1f + 0.03f * t);
            float sw = s.pic.getWidth() * k, sh = s.pic.getHeight() * k;
            float px = (s.dir & 1) == 0 ? t : 1 - t, py = (s.dir & 2) == 0 ? t : 1 - t;
            out.setScale(k, k);
            out.postTranslate(-(sw - w) * px, -(sh - h) * (0.3f + 0.4f * py));
        }

        // The picture's frost, scaled up onto exactly the place the photo is drawn, inside the digits.
        void frost(Canvas c, Slide s, long now, float alpha) {
            place(s, now, bm);
            bm.preScale(s.pic.getWidth() / (float) s.blur.getWidth(), s.pic.getHeight() / (float) s.blur.getHeight());
            if (s.shader == null) s.shader = new BitmapShader(s.blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            s.shader.setLocalMatrix(bm);
            glass.setShader(s.shader);
            glass.setAlpha(Math.round(255 * alpha));
            c.drawPath(digits, glass);
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            c.drawColor(0xFF000000);
            if (cur == null) { if (running) postInvalidateOnAnimation(); return; }
            float fade = Math.min(1f, (now - cur.start) / (float) FADE_MS);
            if (prev != null && fade < 1f) drawSlide(c, prev, now, 1f);
            drawSlide(c, cur, now, fade);
            if (fade >= 1f && prev != null) { recycle(prev); prev = null; }
            if (clock) drawClock(c, now, fade);
            if (running) postInvalidateOnAnimation();
        }

        void drawSlide(Canvas c, Slide s, long now, float alpha) {
            place(s, now, m);
            photo.setAlpha(Math.round(255 * alpha));
            c.drawBitmap(s.pic, m, photo);
        }

        // The clock: each digit is a piece of frosted glass. Inside it the blurred picture (exactly under it, so it
        // drifts with the photo), washed with a cool white, and a thin bright rim.
        void drawClock(Canvas c, long now, float fade) {
            Calendar cal = Calendar.getInstance();
            boolean h24 = DateFormat.is24HourFormat(getContext());
            int hr = cal.get(h24 ? Calendar.HOUR_OF_DAY : Calendar.HOUR);
            if (!h24 && hr == 0) hr = 12;
            String time = hr + ":" + String.format(java.util.Locale.US, "%02d", cal.get(Calendar.MINUTE));
            float w = getWidth(), h = getHeight();
            float size = h * 0.42f;
            if (!time.equals(shown) || text.getTextSize() != size) {
                shown = time;
                text.setTextSize(size);
                digits.reset();
                text.getTextPath(time, 0, time.length(), 0, 0, digits);
                digits.op(digits, Path.Op.UNION); // a variable font's glyphs overlap themselves: one outline, or the rim shows the seams
                digits.computeBounds(bounds, true);
                digits.offset((w - bounds.width()) / 2f - bounds.left, h * 0.5f - bounds.centerY());
                // The dock's liquid glass, at the clock's size: a sheen over the top half and a rim of light that is
                // brightest along the top edges and catches again at the bottom.
                float top = bounds.top + (h * 0.5f - bounds.centerY()), bh = bounds.height();
                sheen.setShader(new android.graphics.LinearGradient(0, top, 0, top + bh * 0.55f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                rim.setShader(new android.graphics.LinearGradient(0, top, 0, top + bh, new int[] {0xC0FFFFFF, 0x50FFFFFF, 0x1AFFFFFF, 0x60FFFFFF},
                        new float[] {0f, 0.25f, 0.75f, 1f}, Shader.TileMode.CLAMP));
                rim.setStrokeWidth(Math.max(2f, h / 360f));
            }
            // The glass shows what is under it: while a picture fades in, the old one's frost fades out inside it too.
            if (prev != null && fade < 1f) frost(c, prev, now, 1f);
            frost(c, cur, now, prev != null ? fade : 1f);
            c.drawPath(digits, tint);
            c.drawPath(digits, sheen);
            c.drawPath(digits, rim);
        }
    }
}
