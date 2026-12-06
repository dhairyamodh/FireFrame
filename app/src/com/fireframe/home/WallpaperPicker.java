package com.fireframe.home;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Choosing a wallpaper the way tvOS 26 chooses Aerials: the kinds in a list on the left, the pictures in a
// grid on the right with their names under them, the one in use ticked. Focusing a kind shows only those.
final class WallpaperPicker {
    static final int THUMB_W = 380, THUMB_H = 214, COLS = 3, GAP = 40;

    final HomeScreen s;
    GridLayout grid;
    String category = "";

    WallpaperPicker(HomeScreen s) {
        this.s = s;
    }

    static final java.util.concurrent.ExecutorService LOADER = java.util.concurrent.Executors.newSingleThreadExecutor();
    int generation; // thumbnails still loading for a grid that has since been refilled are dropped

    long holdUntil;

    // Decoded thumbnails of the built-in pictures (they never change), kept so the picker opens with them in
    // place. Photos and pictures of the day can change under the same key, so those are loaded each time.
    static final int KEEP = 9; // thumbnails kept in memory between visits: the first three rows
    static final Map<String, Bitmap> THUMBS = new java.util.concurrent.ConcurrentHashMap<>();

    static boolean keep(String key) {
        return !key.startsWith(Wallpapers.PHOTO) && !key.startsWith(Wallpapers.DAILY) && !key.equals(Wallpapers.CUSTOM);
    }

    void warmUp() {
        // Only the first rows, the ones on screen as the picker opens: all 37 thumbnails were 12 MB that Fire OS
        // swapped out while an app ran, and paging them back in made the home screen stutter after Home.
        List<String> k = keys("all");
        final List<String> all = new ArrayList<>(k.subList(0, Math.min(KEEP, k.size())));
        LOADER.execute(() -> {
            for (String key : all) {
                if (!keep(key) || THUMBS.containsKey(key)) continue;
                final Bitmap b = s.wall.thumb(key, THUMB_W);
                if (b == null) continue;
                THUMBS.put(key, b);
                s.post(b::prepareToDraw);
                try { Thread.sleep(60); } catch (InterruptedException e) { return; } // 23 pictures: leave the CPU to the UI between them
            }
        });
    }

    void open(View anchor) {
        category = ""; // a new grid: fill it whatever was shown last time
        // Thumbnails wait for the page to finish arriving: each one landing mid-zoom repainted the whole moving page.
        holdUntil = android.os.SystemClock.uptimeMillis() + 380;
        FrameLayout layer = new FrameLayout(s.ctx);
        s.pages.add(layer);
        layer.setClipChildren(false);
        layer.addView(new GlassView(s, 0, 0x8C000000), new FrameLayout.LayoutParams(-1, -1));
        TextView title = new TextView(s.ctx);
        s.style(title, 57, s.display);
        title.setAlpha(0.5f);
        title.setGravity(Gravity.CENTER);
        title.setText(L.t("Choose Wallpaper"));
        layer.addView(title, s.at(0, 54, 1920, -2));

        LinearLayout side = new LinearLayout(s.ctx);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setClipChildren(false);
        View first = null;
        for (final String[] cat : categories()) {
            FrameLayout row = s.settings.row(L.t(cat[1]), String.valueOf(keys(cat[0]).size()));
            final View.OnFocusChangeListener look = row.getOnFocusChangeListener();
            row.setOnFocusChangeListener((v, has) -> {
                look.onFocusChange(v, has);
                if (has) fill(cat[0], true);
            });
            row.setOnClickListener(v -> {
                if (grid.getChildCount() > 0) grid.getChildAt(0).requestFocus();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s.px(460), s.px(66));
            lp.bottomMargin = s.px(14);
            side.addView(row, lp);
            if (first == null) first = row;
        }
        layer.addView(side, s.at(90, 190, 460, -2));

        ScrollView sv = new ScrollView(s.ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        sv.setPadding(0, s.px(10), 0, s.px(120));
        grid = new GridLayout(s.ctx);
        grid.setColumnCount(COLS);
        grid.setClipChildren(false);
        sv.addView(grid);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(s.px(COLS * THUMB_W + (COLS - 1) * GAP + 40), -1);
        slp.leftMargin = s.px(620);
        slp.topMargin = s.px(180);
        layer.addView(sv, slp);

        fill("all", false);
        s.openLayer(layer, anchor, first);
    }

    // {key, name} of each kind that has at least one picture.
    List<String[]> categories() {
        List<String[]> c = new ArrayList<>();
        c.add(new String[] {"all", "All Wallpapers"});
        for (String cat : Wallpapers.CATEGORIES) c.add(new String[] {Wallpapers.CAT + cat, cat.equals("Aurora") ? "Aurora and Night" : cat});
        if (!keys("photos").isEmpty() && !keys("photos").equals(keys("builtin"))) c.add(new String[] {"photos", "Your Photos"});
        for (String d : new String[] {"wiki", "nasa"}) {
            if (Daily.usable(s.ctx, d)) c.add(new String[] {d, d.equals("wiki") ? "Wikipedia" : "NASA"});
        }
        return c;
    }

    List<String> keys(String cat) {
        List<String> k = s.wall.choices(cat);
        if (cat.equals("photos")) k.removeIf(x -> !x.startsWith(Wallpapers.PHOTO) && !x.equals(Wallpapers.CUSTOM));
        return k;
    }

    void fill(String cat, boolean animate) {
        if (cat.equals(category)) return;
        category = cat;
        generation++;
        grid.removeAllViews();
        String now = s.wall.wallpaperKey();
        int i = 0;
        for (final String key : keys(cat)) {
            View t = tile(key, key.equals(now), i);
            if (animate) {
                t.setAlpha(0f);
                t.setTranslationY(s.px(14));
                t.animate().alpha(1).translationY(0).setStartDelay(18L * i).setDuration(240).setInterpolator(s.liftCurve).start();
            }
            i++;
        }
    }

    View tile(final String key, boolean current, int index) {
        final FrameLayout t = new FrameLayout(s.ctx);
        t.setFocusable(true);
        t.setClickable(true);
        t.setSoundEffectsEnabled(false);
        t.setClipChildren(false);
        final Tv.Card card = new Tv.Card(s.ctx, s.px(20));
        card.setElevation(s.px(4));
        t.addView(card, new FrameLayout.LayoutParams(s.px(THUMB_W), s.px(THUMB_H), Gravity.TOP));
        final TextView name = new TextView(s.ctx);
        s.style(name, 25, s.medium);
        name.setAlpha(0.6f);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setText((current ? "✓  " : "") + s.wall.name(key));
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(s.px(THUMB_W), -2, Gravity.TOP);
        nlp.topMargin = s.px(THUMB_H + 16);
        t.addView(name, nlp);
        t.setOnFocusChangeListener((v, has) -> {
            if (has) Sounds.move(s.ctx);
            card.animate().scaleX(has ? 1.1f : 1f).scaleY(has ? 1.1f : 1f).translationZ(has ? s.px(18) : 0)
                    .setDuration(has ? 260 : 180).setInterpolator(has ? s.liftCurve : s.ease).start();
            name.animate().alpha(has ? 1f : 0.6f).translationY(has ? s.px(12) : 0).setDuration(200).start();
        });
        t.setOnClickListener(v -> {
            Sounds.select(s.ctx);
            s.wall.pick(key);
            s.closeLayer();
            for (Runnable r : s.settings.pageRedraws) r.run(); // "Wallpaper source" may have become All
        });
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = s.px(THUMB_W);
        lp.height = s.px(THUMB_H + 70);
        lp.rightMargin = index % COLS < COLS - 1 ? s.px(GAP) : 0;
        lp.bottomMargin = s.px(30);
        grid.addView(t, lp);
        final int gen = generation;
        Bitmap ready = keep(key) ? THUMBS.get(key) : null;
        if (ready != null) {
            card.setBitmap(ready);
            return t;
        }
        LOADER.execute(() -> {
            if (gen != generation) return;
            final Bitmap b = s.wall.thumb(key, THUMB_W);
            if (b == null) return;
            if (keep(key) && index < KEEP) THUMBS.put(key, b);
            long wait = Math.max(0, holdUntil - android.os.SystemClock.uptimeMillis());
            s.postDelayed(() -> { if (gen == generation) card.setBitmap(b); }, wait);
        });
        return t;
    }
}
