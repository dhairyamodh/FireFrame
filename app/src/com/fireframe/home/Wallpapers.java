package com.fireframe.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.view.ViewGroup;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

// The wallpaper: the photos and the picture of the day, the slideshow, and the blur behind the glass.
final class Wallpapers {
    // Bundled wallpapers (assets/wallpapers) and the credit shown when one is picked.
    static final String[][] WALLPAPERS = {
        // key, "name  ·  credit", category, cropped to 1920x1080. Space, Aurora and Earth: NASA (public domain).
        {"aurora", "Aurora over Antarctica  ·  ISS Expedition 40, NASA", "Aurora"},
        {"citylights", "City lights under an aurora  ·  ISS Expedition 58, NASA", "Aurora"},
        {"southernlights", "Aurora over the South Pacific  ·  ISS Expedition 67, NASA", "Aurora"},
        {"auroracity", "Aurora above the city lights  ·  ISS Expedition 29, NASA", "Aurora"},
        {"auroraveil", "Aurora curtain  ·  ISS Expedition 30, NASA", "Aurora"},
        {"greenaurora", "Aurora australis  ·  ISS Expedition 23, NASA", "Aurora"},
        {"nighthorizon", "Night horizon  ·  ISS Expedition 39, NASA", "Aurora"},
        {"nightcity", "A city at night  ·  ISS Expedition 40, NASA", "Aurora"},
        {"earthrise", "Earthrise  ·  Apollo 17, NASA", "Space"},
        {"carina", "Cosmic Cliffs, Carina Nebula  ·  NASA, ESA, CSA, STScI (Webb)", "Space"},
        {"pillars", "Pillars of Creation  ·  NASA, ESA, Hubble Heritage Team", "Space"},
        {"jupiter", "Crescent Jupiter  ·  NASA/JPL-Caltech/SwRI/MSSS, Juno", "Space"},
        {"bluemarble", "Blue Marble  ·  NASA Goddard", "Space"},
        {"moonset", "Moon setting over Earth  ·  ISS Expedition 40, NASA", "Space"},
        {"moonlimb", "Moon over the station  ·  ISS Expedition 37, NASA", "Space"},
        {"sunrise", "Sunrise over the horizon  ·  ISS Expedition 40, NASA", "Earth"},
        {"redsunset", "Sunset from orbit  ·  ISS Expedition 36, NASA", "Earth"},
        {"bahamas", "The Bahamas  ·  ISS Expedition 71, NASA", "Earth"},
        {"caribbean", "Cuba and the Bahamas  ·  ISS Expedition 58, NASA", "Earth"},
        {"himalayas", "The Himalayas  ·  ISS Expedition 72, NASA", "Earth"},
        {"glaciers", "Himalayan glaciers  ·  ISS Expedition 74, NASA", "Earth"},
        {"karakoram", "Himalayan range  ·  STS-1, NASA", "Earth"},
        {"sahara", "Eye of the Sahara  ·  ISS Expedition 69, NASA", "Earth"},
        // Nature: public domain (US National Park Service) and CC0 photos from Wikimedia Commons.
        {"halfdomesunset", "Half Dome at sunset, Yosemite  ·  NPS / Damon Joyce", "Nature"},
        {"yosemitefalls", "Yosemite Falls  ·  NPS / Damon Joyce", "Nature"},
        {"halfdome", "Half Dome, Yosemite  ·  NPS", "Nature"},
        {"tetonflowers", "Wildflowers, Grand Teton  ·  NPS", "Nature"},
        {"tetonmeadow", "Teton Range meadow  ·  NPS", "Nature"},
        {"tetondawn", "Dawn on the Tetons  ·  NPS", "Nature"},
        {"tetonlake", "Mountains over the lake, Grand Teton  ·  Cecil W. Stoughton, NPS", "Nature"},
        {"glacierautumn", "Autumn, Glacier National Park  ·  NPS", "Nature"},
        {"glaciersunset", "Spring sunset, Glacier National Park  ·  NPS", "Nature"},
        {"crete", "Mount Ida from Phaistos, Crete  ·  Jebulon (CC0)", "Nature"},
        {"murlough", "Murlough Bay, Northern Ireland  ·  Salvatore Gerace (CC0)", "Nature"},
        {"gobi", "Flaming Cliffs, Gobi Desert  ·  Bernard Gagnon (CC0)", "Nature"},
        {"mistypond", "Misty pond, Komargorod  ·  George Chernilevsky (public domain)", "Nature"},
        {"wilderness", "Unspoilt wilderness  ·  David Marcu (CC0)", "Nature"},
    };
    static final String[] CATEGORIES = {"Nature", "Space", "Aurora", "Earth"}; // as the picker lists them
    static final String CAT = "cat:"; // a picker category: "cat:Space"
    static final String CUSTOM = "custom";
    static final String PHOTO = "photo:"; // a photo from the slideshow folder, by file name
    static final String DAILY = "daily:"; // the picture of the day: "daily:wiki" or "daily:nasa"

    Bitmap blur, frost; // heavy blur for menus; a light one for the dock, as tvOS 26's dock barely blurs
    Bitmap oldBlur, oldFrost; // the previous picture's, while the new one fades in
    float glassFade = 1f;     // how far the glass is into the new picture (1: done)
    String shownWallpaper;
    static int photoVersion; // bumped when fireframe.sh wallpaper sends a new photo
    int seenPhotoVersion;

    // The wallpaper and its blur, shared by the app and the overlay so they're decoded once.
    static String cachedKey;
    static Bitmap cachedPhoto, cachedBlur, cachedFrost;

    final HomeScreen s;

    Wallpapers(HomeScreen s) {
        this.s = s;
    }

    String wallpaperKey() {
        List<String> c = choices();
        String w = s.prefs.getString("wallpaper", c.get(0));
        return c.contains(w) ? w : c.get(0);
    }

    // Slideshow: every N minutes the wallpaper moves on. Both copies of the screen (the app and the overlay)
    // run this, so the time of the last change is shared and whichever ticks first does it.
    void maybeSlide() {
        int minutes;
        try { minutes = Integer.parseInt(s.prefs.getString("slide", "0")); } catch (NumberFormatException e) { return; }
        if (minutes <= 0) return;
        long now = System.currentTimeMillis();
        if (now - s.prefs.getLong("slide_at", 0) >= minutes * 60000L - 5000) {
            List<String> c = choices();
            if (c.size() > 1) s.prefs.edit().putString("wallpaper", c.get((c.indexOf(wallpaperKey()) + 1) % c.size())).apply();
            s.prefs.edit().putLong("slide_at", now).apply();
        }
        if (!wallpaperKey().equals(shownWallpaper)) showWallpaper(wallpaperKey());
    }

    File customWallpaper() {
        File dir = s.ctx.getExternalFilesDir(null); // wallpaper.sh pushes a photo here
        return dir == null ? null : new File(dir, "wallpaper.jpg");
    }

    // fireframe.sh wallpaper <folder> pushes several photos here, for the slideshow.
    File photosDir() {
        File dir = s.ctx.getExternalFilesDir(null);
        return dir == null ? null : new File(dir, "photos");
    }

    // Replaces the photos with the pictures in dir. True if there were any.
    boolean copyPhotos(File dir) {
        File out = photosDir();
        File[] src = dir.listFiles();
        if (out == null || src == null) return false;
        Arrays.sort(src);
        out.mkdirs();
        File[] old = out.listFiles();
        if (old != null) for (File f : old) f.delete();
        int n = 0;
        for (File f : src) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!(name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png"))) continue;
            File to = new File(out, String.format(Locale.ROOT, "photo%03d.jpg", n + 1));
            try (InputStream in = new FileInputStream(f); OutputStream os = new FileOutputStream(to)) {
                byte[] buf = new byte[65536];
                for (int k; (k = in.read(buf)) > 0; ) os.write(buf, 0, k);
                n++;
            } catch (Exception e) {
                to.delete();
            }
        }
        cachedKey = null;
        photoVersion++;
        return n > 0;
    }

    // The wallpapers to pick from, by the source chosen in the settings.
    List<String> choices() {
        return choices(s.prefs.getString("bg_source", "all"));
    }

    // A wallpaper's name as the picker shows it.
    String name(String key) {
        for (String[] w : WALLPAPERS) if (w[0].equals(key)) return w[1].split("  ·  ")[0];
        if (key.equals(CUSTOM)) return L.t("Your photo");
        if (key.startsWith(PHOTO)) {
            String n = key.substring(PHOTO.length());
            int dot = n.lastIndexOf('.');
            return dot > 0 ? n.substring(0, dot) : n;
        }
        if (key.equals(DAILY + "wiki")) return L.t("Wikipedia picture of the day");
        if (key.equals(DAILY + "nasa")) return L.t("NASA picture of the day");
        return key;
    }

    // The photo cropped and scaled once to exactly the screen, so each frame draws it 1:1 rather than
    // scaling a picture up to twice the screen's size on a Fire TV Stick's small GPU.
    Bitmap fitScreen(Bitmap b) {
        if (b == null || (b.getWidth() == s.screenW && b.getHeight() == s.screenH)) return b;
        try {
            Bitmap out = Bitmap.createBitmap(s.screenW, s.screenH, Bitmap.Config.ARGB_8888);
            float k = Math.max((float) s.screenW / b.getWidth(), (float) s.screenH / b.getHeight());
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(k, k);
            m.postTranslate((s.screenW - b.getWidth() * k) / 2, (s.screenH - b.getHeight() * k) / 2);
            new android.graphics.Canvas(out).drawBitmap(b, m, new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
            b.recycle();
            return out;
        } catch (OutOfMemoryError e) {
            return b;
        }
    }

    // A small copy for the picker's grid, decoded at about the size it is shown.
    Bitmap thumb(String key, int width) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = open(key)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= width) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = open(key)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    // Picks one wallpaper; if the chosen source would not include it, the source becomes "all".
    void pick(String key) {
        if (!choices().contains(key)) s.prefs.edit().putString("bg_source", "all").apply();
        s.prefs.edit().putString("wallpaper", key).apply();
        showWallpaper(key);
    }

    List<String> choices(String src) {
        List<String> c = new ArrayList<>();
        if (src.equals("all") || src.equals("photos")) {
            File f = customWallpaper();
            if (f != null && f.exists()) c.add(CUSTOM);
            File[] photos = photosDir() == null ? null : photosDir().listFiles();
            if (photos != null) {
                Arrays.sort(photos);
                for (File p : photos) c.add(PHOTO + p.getName());
            }
        }
        if (src.equals("all") || src.equals("builtin")) for (String[] w : WALLPAPERS) c.add(w[0]);
        if (src.startsWith(CAT)) for (String[] w : WALLPAPERS) if (src.substring(CAT.length()).equals(w[2])) c.add(w[0]);
        for (String d : new String[] {"wiki", "nasa"}) { // the one chosen, or in "all" any that has been fetched
            if ((src.equals(d) || src.equals("all")) && Daily.usable(s.ctx, d)) c.add(DAILY + d);
        }
        if (c.isEmpty()) for (String[] w : WALLPAPERS) c.add(w[0]); // nothing of that kind yet: the built-in ones
        return c;
    }

    // The source changed: start from its first picture, and fetch today's if it's a picture of the day.
    void newSource() {
        cachedKey = null;
        photoVersion++;
        s.prefs.edit().putLong("daily_at_wiki", 0).putLong("daily_at_nasa", 0).apply();
        Daily.tried = 0;
        List<String> c = choices();
        s.prefs.edit().putString("wallpaper", c.get(0)).apply();
        showWallpaper(c.get(0));
        fetchDaily();
    }

    void fetchDaily() {
        String src = s.prefs.getString("bg_source", "all");
        if (!src.equals("wiki") && !src.equals("nasa")) return;
        Daily.refresh(s.ctx, s.prefs, src, () -> {
            cachedKey = null;
            photoVersion++;
            showWallpaper(wallpaperKey());
        });
    }

    void nextWallpaper() {
        List<String> c = choices();
        String next = c.get((c.indexOf(s.prefs.getString("wallpaper", c.get(0))) + 1) % c.size());
        s.prefs.edit().putString("wallpaper", next).apply();
        showWallpaper(next);
        String credit = L.t("Your photo");
        for (String[] w : WALLPAPERS) if (w[0].equals(next)) credit = w[1];
        if (next.startsWith(DAILY)) credit = s.prefs.getString("daily_credit_" + next.substring(DAILY.length()), next);
        s.showCaption(credit);
    }

    // Decoding a photo takes a moment on a Fire TV Stick, so it happens off the UI thread.
    void showWallpaper(final String key) {
        shownWallpaper = key;
        seenPhotoVersion = photoVersion;
        if (key.equals(cachedKey) && cachedPhoto != null) {
            keepOld();
            setPhoto(cachedPhoto);
            blur = cachedBlur;
            frost = cachedFrost;
            invalidateGlass(s.root);
            return;
        }
        new Thread(() -> {
            Bitmap b = decode(key);
            if (b == null) b = decode(WALLPAPERS[0][0]);
            b = fitScreen(b);
            final Bitmap photo = b, soft = blurred(b), light = blurred(b, 480, 1, 2);
            s.post(() -> {
                cachedKey = key;
                cachedPhoto = photo;
                cachedBlur = soft;
                cachedFrost = light;
                keepOld();
                setPhoto(photo);
                blur = soft;
                frost = light;
                s.root.invalidate();
                invalidateGlass(s.root);
            });
        }).start();
    }

    // The glass keeps the picture on screen until the new one has faded in (setPhoto drives glassFade).
    void keepOld() {
        boolean fades = s.wallView.getDrawable() != null && s.isShown() && blur != null;
        oldBlur = fades ? blur : null;
        oldFrost = fades ? frost : null;
        glassFade = fades ? 0f : 1f;
    }

    // Shows a photo as the wallpaper. When another one is on screen, the new one fades in over it.
    void setPhoto(final Bitmap photo) {
        s.wallFade.animate().cancel(); // a fade still running ends first, and puts its photo in wallView
        if (s.wallView.getDrawable() == null || !s.isShown()) {
            s.wallView.setImageBitmap(photo);
            s.wallFade.setImageDrawable(null);
            s.wallFade.setAlpha(0f);
            glassFade = 1f;
            oldBlur = oldFrost = null;
            return;
        }
        s.wallFade.setImageBitmap(photo);
        s.wallFade.setAlpha(0f);
        s.wallFade.animate().alpha(1f).setDuration(700).setUpdateListener(an -> {
            glassFade = s.wallFade.getAlpha();
            invalidateGlass(s.root);
        }).withEndAction(() -> {
            s.wallView.setImageBitmap(photo);
            s.wallFade.setImageDrawable(null);
            s.wallFade.setAlpha(0f);
            glassFade = 1f;
            oldBlur = oldFrost = null;
            invalidateGlass(s.root);
        }).start();
    }

    void invalidateGlass(View v) {
        if (v instanceof GlassView) v.invalidate();
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) invalidateGlass(((ViewGroup) v).getChildAt(i));
    }

    Bitmap decode(String key) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = open(key)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1;
            // Halve while the picture still covers the screen, and also while it holds more than twice the
            // screen's pixels: a wide panorama (NASA's hdurl) would otherwise decode to 80 MB and crash.
            long cap = 2L * s.screenW * s.screenH;
            while ((o.outWidth / (o.inSampleSize * 2) >= s.screenW && o.outHeight / (o.inSampleSize * 2) >= s.screenH)
                    || (long) (o.outWidth / o.inSampleSize) * (o.outHeight / o.inSampleSize) > cap) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = open(key)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception | OutOfMemoryError e) { // a bad picture falls back to the built-in one, never a crash loop
            return null;
        }
    }

    InputStream open(String key) throws Exception {
        if (key.startsWith(DAILY)) return new FileInputStream(Daily.file(s.ctx, key.substring(DAILY.length())));
        if (key.startsWith(PHOTO)) return new FileInputStream(new File(photosDir(), new File(key.substring(PHOTO.length())).getName()));
        return key.equals(CUSTOM) ? new FileInputStream(customWallpaper()) : s.ctx.getAssets().open("wallpapers/" + key + ".jpg");
    }

    // The frosted glass: the photo shrunk to 96 pixels wide and box-blurred. Drawn stretched, it reads as blur.
    static Bitmap blurred(Bitmap b) { return blurred(b, 96, 3, 3); }

    static Bitmap blurred(Bitmap b, int w, int r, int passes) {
        int h = Math.max(1, Math.round((float) w * b.getHeight() / b.getWidth()));
        Bitmap mid = w * 4 < b.getWidth() ? Bitmap.createScaledBitmap(b, w * 4, h * 4, true) : b;
        Bitmap small = Bitmap.createScaledBitmap(mid, w, h, true);
        int[] a = new int[w * h], t = new int[w * h];
        small.getPixels(a, 0, w, 0, 0, w, h);
        for (int i = 0; i < passes; i++) {
            boxPass(a, t, h, w, w, 1, r);
            boxPass(t, a, w, h, 1, w, r);
        }
        return Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888);
    }

    static void boxPass(int[] src, int[] dst, int lines, int len, int lineStep, int step, int r) {
        for (int l = 0; l < lines; l++) {
            int start = l * lineStep;
            for (int i = 0; i < len; i++) {
                int red = 0, green = 0, blue = 0, n = 0;
                for (int k = Math.max(0, i - r); k <= Math.min(len - 1, i + r); k++, n++) {
                    int c = src[start + k * step];
                    red += (c >> 16) & 255;
                    green += (c >> 8) & 255;
                    blue += c & 255;
                }
                dst[start + i * step] = 0xFF000000 | (red / n) << 16 | (green / n) << 8 | blue / n;
            }
        }
    }
}
