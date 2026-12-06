package com.fireframe.home;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The whole home screen as one view. MainActivity shows it as an app; HomeService shows the same view
// as an overlay the instant Amazon's home screen opens, because Fire OS holds app launches back for
// 5 seconds after the Home button.
public class HomeScreen extends FrameLayout {
    // The dock when nothing is saved yet: these, in order, if installed, topped up to six with other apps.
    static final String[] DEFAULT_DOCK = {
        "com.netflix.ninja",
        "com.amazon.firetv.youtube", "com.google.android.youtube.tv",
        "com.disney.disneyplus",
        "com.hulu.plus", "com.hulu.livingroomplus",
        "com.crunchyroll.crunchyroid",
        "com.amazon.firebat", "com.amazon.amazonvideo.livingroom",
        "com.wbd.stream", "com.hbo.hbonow",
        "com.apple.atve.amazon.appletv", "com.apple.atve.androidtv.appletv",
        "com.cbs.ott", "com.plexapp.android", "com.spotify.tv.android",
    };

    // White logos in assets/logos. Apps without one show their own icon in grey.
    static final Map<String, String> LOGOS = new HashMap<>();
    static {
        String[][] m = {
            {"com.netflix.ninja", "netflix"},
            {"com.amazon.firebat", "primevideo"}, {"com.amazon.amazonvideo.livingroom", "primevideo"},
            {"com.amazon.firetv.youtube", "youtube"}, {"com.google.android.youtube.tv", "youtube"},
            {"com.amazon.firetv.youtube.tv", "youtube"}, {"com.google.android.youtube.tvunplugged", "youtube"},
            {"com.crunchyroll.crunchyroid", "crunchyroll"},
            {"com.wbd.stream", "max"}, {"com.hbo.hbonow", "hbo"},
            {"com.apple.atve.amazon.appletv", "appletv"}, {"com.apple.atve.androidtv.appletv", "appletv"},
            {"com.cbs.ott", "paramountplus"}, {"com.plexapp.android", "plex"},
            {"com.spotify.tv.android", "spotify"},
            {"tv.twitch.android.viewer", "twitch"}, {"tv.twitch.android.app", "twitch"},
            {"com.tubitv", "tubi"}, {"com.tubitv.ott", "tubi"},
            {"org.jellyfin.androidtv", "jellyfin"}, {"org.xbmc.kodi", "kodi"},
        };
        for (String[] e : m) LOGOS.put(e[0], e[1]);
    }

    // Other home screens, and Fire OS internals that list themselves as apps, never show up.
    static final Set<String> HIDDEN = new HashSet<>(Arrays.asList(
        HomeService.AMAZON_HOME, "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
        "com.google.android.leanbacklauncher",
        "com.amazon.ftv.profilepicker", "com.amazon.ftv.screensaver", "com.amazon.ssm",
        "com.amazon.vizzini.ftvcds", "com.android.providers.downloads.ui"));

    static final int DOCK = 0, DRAWER = 1, FOLDER = 2, PICK = 3; // where an app's tile is shown; PICK: choosing apps for a folder
    static final String HIDDEN_TOKEN = "hidden"; // the grid of hidden apps; OK on one shows it again

    final DecelerateInterpolator ease = new DecelerateInterpolator(2f);
    final Map<String, Bitmap> logoCache = new HashMap<>();
    final List<ViewGroup> layers = new ArrayList<>();

    SharedPreferences prefs;
    PackageManager pm;
    int screenW, screenH;
    float s;
    Typeface light, display, displayMedium, medium, semibold; // display: Inter Display, cut for large sizes like SF Pro Display
    FrameLayout root, base;
    ImageView wallView, wallFade; // wallFade fades the next photo in over wallView
    GlassView glass;
    LinearLayout dockRow;
    TextView caption, clock, dateLine;
    final SettingsPages settings = new SettingsPages(this);
    final Look look = new Look(this);
    final Wallpapers wall = new Wallpapers(this);
    final WallpaperPicker picker = new WallpaperPicker(this);
    final MoveMode move = new MoveMode(this);
    final QuickMenu hud = new QuickMenu(this);
    final Folders folders = new Folders(this);
    final Welcome welcome = new Welcome(this);
    final List<ObjectAnimator> wiggles = new ArrayList<>(); // tiles wiggling while their menu is open
    final List<View> wiggling = new ArrayList<>();
    TextView moveHint;
    DockScroller dockScroller;

    // TextClock stops ticking in an overlay window, so the time is kept here: updated on the minute.
    // The same minute tick also keeps the date and weather, and moves the slideshow on.
    final Runnable tick = new Runnable() {
        @Override public void run() {
            String clockPref = prefs.getString("clock", "auto");
            boolean h24 = "24".equals(clockPref) || ("auto".equals(clockPref) && android.text.format.DateFormat.is24HourFormat(ctx));
            clock.setText(android.text.format.DateFormat.format(h24 ? "H:mm" : "h:mm a", new java.util.Date()));
            wall.maybeSlide();
            look.applyNight();
            wall.fetchDaily();
            look.updateDateLine();
            Weather.refresh(prefs, look::updateDateLine);
            removeCallbacks(this);
            postDelayed(this, 60000 - System.currentTimeMillis() % 60000);
        }
    };
    List<String> dock = new ArrayList<>();
    boolean appsChanged;
    static int dockVersion;
    static int lastDock; // the dock app last focused, in either copy
    int seenDockVersion = -1;
    int builtTileW; // the dock tile width the dock was last built with
    boolean dockBuilt;
    ValueAnimator dockAnim;

    final BroadcastReceiver timeChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { tick.run(); }
    };

    final BroadcastReceiver packagesChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            appsChanged = true;
            Tv.forgetAll();
            if (hasWindowFocus() && layers.isEmpty()) buildDock();
            removeCallbacks(warmUp);
            postDelayed(warmUp, 6000);
        }
    };

    final Context ctx;

    HomeScreen(Context c) {
        super(c);
        ctx = c;
        prefs = ctx.getSharedPreferences("fireframe", Context.MODE_PRIVATE);
        L.lang = prefs.getString("lang", "auto");
        pm = ctx.getPackageManager();
        DisplayMetrics dm = new DisplayMetrics();
        ((WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        screenH = Math.min(dm.widthPixels, dm.heightPixels);
        s = screenW / 1920f; // laid out at 1920x1080, scaled to the real screen
        light = Typeface.createFromAsset(ctx.getAssets(), "fonts/InterDisplay-Light.ttf");
        display = Typeface.createFromAsset(ctx.getAssets(), "fonts/InterDisplay-SemiBold.ttf");
        displayMedium = Typeface.createFromAsset(ctx.getAssets(), "fonts/InterDisplay-Medium.ttf");
        medium = Typeface.createFromAsset(ctx.getAssets(), "fonts/Inter-Medium.ttf");
        semibold = Typeface.createFromAsset(ctx.getAssets(), "fonts/Inter-SemiBold.ttf");
        Sounds.init(ctx);
        // tvOS 26 shows no names under the home screen's icons: once, switch earlier installs to that too.
        if (!prefs.contains("labels_tvos26")) prefs.edit().putString("labels", "never").putBoolean("labels_tvos26", true).apply();

        root = this;
        root.setBackgroundColor(0xFF000000);
        wallView = new ImageView(ctx);
        wallView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wallView, new FrameLayout.LayoutParams(-1, -1));
        wallFade = new ImageView(ctx);
        wallFade.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallFade.setAlpha(0f);
        root.addView(wallFade, new FrameLayout.LayoutParams(-1, -1));
        // Scrolled down into all the apps, the wallpaper frosts over, as on tvOS.
        backdrop = new GlassView(this, 0, 0x47000000);
        backdrop.setAlpha(0f);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(ctx);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x66000000, 0}));
        root.addView(scrim, new FrameLayout.LayoutParams(-1, px(300)));

        base = new FrameLayout(ctx);
        root.addView(base, new FrameLayout.LayoutParams(-1, -1));
        // Night mode: a dark, warm veil over everything, kept on top of the menus too.
        nightScrim = new View(ctx);
        nightScrim.setBackgroundColor(0xFF140A02);
        nightScrim.setAlpha(0f);
        root.addView(nightScrim, new FrameLayout.LayoutParams(-1, -1));

        // The date and weather line of the old layout: kept for the settings that feed it, not shown.
        dateLine = new TextView(ctx);
        style(dateLine, 28, medium);
        dateLine.setVisibility(View.GONE);
        base.addView(dateLine, new FrameLayout.LayoutParams(-2, -2));

        // Top right, as on tvOS 26: a small dark glass capsule with the time and the profile picture. The picture
        // opens Control Center, which turns this into its row of tabs (see QuickMenu).
        statusPill = new GlassView(this, 28, look.glassTint()).liquid().light();
        LinearLayout pillRow = new LinearLayout(ctx);
        statusRow = pillRow;
        pillRow.setGravity(Gravity.CENTER_VERTICAL);
        pillRow.setPadding(px(24), 0, px(6), 0);
        pillRow.setClipChildren(false);
        // No network: a struck-through Wi-Fi sign and a word, before the time, as Fire OS's own home tells it.
        netBadge = new LinearLayout(ctx);
        netBadge.setGravity(Gravity.CENTER_VERTICAL);
        netBadge.setVisibility(View.GONE);
        netIcon = new HudIcon(this, QuickMenu.HUD_WIFI_OFF);
        netBadge.addView(netIcon, new LinearLayout.LayoutParams(px(30), px(30)));
        netText = new TextView(ctx);
        style(netText, 24, medium);
        netText.setAlpha(0.75f);
        netText.setSingleLine(true); // cut, never wrapped, while the capsule opens around it
        LinearLayout.LayoutParams ntp = new LinearLayout.LayoutParams(-2, -2);
        ntp.leftMargin = px(10);
        netBadge.addView(netText, ntp);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.rightMargin = px(20);
        pillRow.addView(netBadge, nlp);
        clock = new TextView(ctx);
        style(clock, 28, medium);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.rightMargin = px(18);
        pillRow.addView(clock, tlp);
        settingsBtn = pillButton(pillRow, avatar(), 44, v -> hud.openControlCenter(v, 1));
        LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) settingsBtn.getLayoutParams();
        alp.width = alp.height = px(48);
        alp.leftMargin = alp.rightMargin = px(4);
        // Kept for the code that still knows them, never shown: their controls are in Control Center now.
        gridBtn = pillButton(pillRow, new HudIcon(this, QuickMenu.HUD_CONTROLS), 30, v -> hud.openControlCenter(v, 1));
        imageBtn = pillButton(pillRow, new HudIcon(this, QuickMenu.HUD_IMAGE), 30, v -> hud.openControlCenter(v, 0));
        moonBtn = pillButton(pillRow, new HudIcon(this, QuickMenu.HUD_SLEEP), 30, v -> look.toggleNight());
        gridBtn.setVisibility(View.GONE);
        imageBtn.setVisibility(View.GONE);
        moonBtn.setVisibility(View.GONE);
        statusPill.addView(pillRow, new FrameLayout.LayoutParams(-2, -1));
        statusPill.setClipChildren(false);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-2, px(56), Gravity.TOP | Gravity.RIGHT);
        plp.topMargin = px(52);
        plp.rightMargin = px(52);
        base.addView(statusPill, plp);
        fixTopFocus();

        caption = new TextView(ctx);
        style(caption, 22, medium);
        caption.setAlpha(0);
        caption.setShadowLayer(px(10), 0, px(1), 0x80000000);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        clp.topMargin = px(158);
        clp.rightMargin = px(140);
        base.addView(caption, clp);

        // While a dock tile is being moved: what the remote does.
        // A small dark capsule at the top centre, like a tvOS banner, instead of a line of text over the apps.
        moveHint = new TextView(ctx);
        style(moveHint, 24, medium);
        moveHint.setGravity(Gravity.CENTER);
        moveHint.setAlpha(0.9f);
        moveHint.setPadding(px(30), px(14), px(30), px(14));
        GradientDrawable hintPill = new GradientDrawable();
        hintPill.setColor(0xB31C1C1E);
        hintPill.setCornerRadius(px(28));
        moveHint.setBackground(hintPill);
        moveHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hlp.topMargin = px(52);
        base.addView(moveHint, hlp);

        // The dock: a frosted glass bar, its apps scrolling sideways inside it.
        glass = new GlassView(this, 70, look.glassTint()).liquid().light(); // tvOS 26's dock: ~70 px corners
        DockScroller scroller = new DockScroller(ctx);
        dockScroller = scroller;
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroller.setPadding(px(24), px(12), px(14), px(13)); // first icon at x 90, as measured on tvOS 26
        scroller.setClipToPadding(false);
        dockRow = new LinearLayout(ctx);
        dockRow.setClipChildren(false); // focused tiles grow a little past the row
        scroller.setClipChildren(false);
        scroller.addView(dockRow, new FrameLayout.LayoutParams(-2, -1));
        glass.addView(scroller, new FrameLayout.LayoutParams(-1, -1));
        glass.setClipChildren(false);
        base.setClipChildren(false); // a focused card and its name reach past the dock, up and down
        // ...but never past its sides: cards scroll inside the glass.
        // The clip is on the row, not the glass, so the glass keeps its rounded ends and rim.
        scroller.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setClipBounds(new android.graphics.Rect(px(8), -px(400), r - l - px(8), b - t + px(400))));
        base.addView(glass, at(100, 910 - (tileH() + 30), 1720, tileH() + 30));

        peekRow = new LinearLayout(ctx);
        peekRow.setClipChildren(false);
        base.addView(peekRow, at(66, 1052, -2, cardH(tileW())));

        wall.showWallpaper(wall.wallpaperKey());
        buildDock();
        look.applyNight();
        look.applyClockSize();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        ctx.registerReceiver(packagesChanged, f);
        IntentFilter time = new IntentFilter(Intent.ACTION_TIME_CHANGED); // the TV syncs its clock after boot
        time.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        ctx.registerReceiver(timeChanged, time);
        tick.run();
        netWatch = Net.watch(ctx, netCheck);
        netCheck.run();
        removeCallbacks(warmUp);
        postDelayed(warmUp, 6000);
    }

    @Override
    protected void onDetachedFromWindow() {
        ctx.unregisterReceiver(packagesChanged);
        ctx.unregisterReceiver(timeChanged);
        removeCallbacks(tick);
        Net.unwatch(ctx, netWatch);
        netWatch = null;
        removeCallbacks(netShow);
        removeCallbacks(warmUp);
        move.cancelMoveQuiet();
        super.onDetachedFromWindow();
    }

    // fireframe.sh wallpaper starts the app with --es wallpaper custom (or a bundled name), and
    // --es from <photo in /data/local/tmp>: since Android 11 adb can't write into the app's folder.
    // More extras, for fireframe.sh: --es fromdir <folder of photos in /data/local/tmp> for the slideshow,
    // --es slide <minutes>, --es weather_city <city or off>, and --es welcome run for the setup guide, and --es set key=value,key=value for any setting with a list of values.
    void applyExtras(Intent intent) {
        String w = intent == null ? null : intent.getStringExtra("wallpaper");
        String from = intent == null ? null : intent.getStringExtra("from");
        String fromDir = intent == null ? null : intent.getStringExtra("fromdir");
        String slide = intent == null ? null : intent.getStringExtra("slide");
        String city = intent == null ? null : intent.getStringExtra("weather_city");
        if (intent != null && "run".equals(intent.getStringExtra("welcome"))) post(welcome::start); // from fireframe.sh setup
        if (intent != null && "apps".equals(intent.getStringExtra("open"))) { // from the quick menu
            post(() -> { if (layers.isEmpty() && move.moving == null) openDrawer(dockRow.getChildCount() > 0 ? dockRow.getChildAt(0) : base); });
        }
        String set = intent == null ? null : intent.getStringExtra("set"); // "night=manual,dock_size=compact"
        if (set != null) {
            for (String kv : set.split(",")) {
                String[] p = kv.split("=", 2);
                SettingsPages.Setting st = SettingsPages.find(p[0]);
                if (p.length == 2 && st != null && st.values != null && Arrays.asList(st.values).contains(p[1])) settings.set(st, p[1]);
            }
        }
        if (slide != null && Arrays.asList(SettingsPages.SLIDE_VALUES).contains(slide)) {
            prefs.edit().putString("slide", slide).putLong("slide_at", System.currentTimeMillis()).apply();
        }
        if (city != null) settings.setCity(city.trim(), null);
        if (fromDir != null && wall.copyPhotos(new File(fromDir)) && w == null) {
            List<String> c = wall.choices();
            for (String k : c) if (k.startsWith(Wallpapers.PHOTO)) { w = k; break; }
        }
        if (from != null && wall.customWallpaper() != null) {
            try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(wall.customWallpaper())) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            } catch (Exception e) {
                return;
            }
        }
        if (w == null || !wall.choices().contains(w)) return;
        if (Wallpapers.CUSTOM.equals(w)) { Wallpapers.cachedKey = null; Wallpapers.photoVersion++; } // a new photo under the same name
        prefs.edit().putString("wallpaper", w).apply();
    }

    // Called whenever this screen comes to the front: catch up on changes made by the other copy
    // (the app or the overlay) or by installs and uninstalls. reset: Home was pressed, so close any
    // menus and go back to the dock.
    static long homeResetAt; // when the overlay last took a Home press
    boolean snap; // while set, a focus change shows at once instead of fading
    View nightScrim, moonBtn, imageBtn, gridBtn, settingsBtn;
    GlassView statusPill, backdrop;
    View statusRow;
    LinearLayout netBadge;
    HudIcon netIcon;
    TextView netText;
    android.net.ConnectivityManager.NetworkCallback netWatch;
    int netShown = -1;

    // Shows or hides the no-network sign. A short loss (a router hiccup, the moment after boot) waits 3 s before it
    // shows, so the capsule doesn't flicker; coming back online hides it at once.
    final Runnable netCheck = new Runnable() {
        @Override public void run() {
            int st = Net.state(ctx);
            if (st == netShown || netBadge == null) return;
            removeCallbacks(netShow);
            if (st == Net.ONLINE) applyNet(st);
            else postDelayed(netShow, 3000);
        }
    };
    final Runnable netShow = new Runnable() {
        @Override public void run() { applyNet(Net.state(ctx)); }
    };

    void applyNet(int st) {
        if (netBadge == null) return;
        netShown = st;
        String label = Net.label(st);
        if (label != null) netText.setText(L.t(label));
        animateNet(label != null);
    }

    android.animation.ValueAnimator netAnim;

    // The capsule widens to make room (or closes up) with the sign fading in (or out) as it goes, the way
    // tvOS 26's capsule grows when something joins it. Off screen it just switches.
    void animateNet(final boolean show) {
        if (netAnim != null) netAnim.cancel();
        if (!show && netBadge.getVisibility() != View.VISIBLE) return; // already gone
        final LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) netBadge.getLayoutParams();
        final int gap = px(20);
        if (!isShown()) {
            lp.width = LinearLayout.LayoutParams.WRAP_CONTENT;
            lp.rightMargin = gap;
            netBadge.setAlpha(1f);
            netBadge.setVisibility(show ? View.VISIBLE : View.GONE);
            netBadge.setLayoutParams(lp);
            return;
        }
        netBadge.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        final int full = netBadge.getMeasuredWidth();
        final float from = netBadge.getVisibility() == View.VISIBLE
                ? (lp.width >= 0 && full > 0 ? lp.width / (float) full : 1f) : 0f;
        final float to = show ? 1f : 0f;
        netBadge.setVisibility(View.VISIBLE);
        netAnim = android.animation.ValueAnimator.ofFloat(from, to);
        netAnim.setDuration(show ? 450 : 320);
        netAnim.setInterpolator(show ? Motion.OPEN : Motion.DECEL);
        netAnim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            lp.width = Math.round(full * f);
            lp.rightMargin = Math.round(gap * f);
            // the words come in over the second half of the opening, and leave in the first half of the closing
            netBadge.setAlpha(Math.max(0f, Math.min(1f, show ? (f - 0.35f) / 0.65f : f / 0.6f)));
            netBadge.setLayoutParams(lp);
        });
        netAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (cancelled) return;
                lp.width = LinearLayout.LayoutParams.WRAP_CONTENT;
                lp.rightMargin = gap;
                netBadge.setAlpha(1f);
                netBadge.setVisibility(show ? View.VISIBLE : View.GONE);
                netBadge.setLayoutParams(lp);
            }
        });
        netAnim.start();
    }

    // Control Center takes over the capsule: its glass fades and its contents give way to Control Center's row.
    android.animation.ObjectAnimator statusFade;

    void statusGlass(boolean on) {
        statusRow.setAlpha(on ? 1f : 0f);
        if (statusFade != null) statusFade.cancel(); // a fade still running must not undo this one
        statusFade = null;
        if (snap || !isShown()) statusPill.setGlassAlpha(on ? 1f : 0f);
        else {
            statusFade = android.animation.ObjectAnimator.ofFloat(statusPill, "glassAlpha", statusPill.glassAlpha, on ? 1f : 0f);
            statusFade.setDuration(on ? 260 : 200);
            statusFade.start();
        }
    }

    // The overlay must not pass its focus on to the first button when it hides or shows: that button would be lit
    // for a moment and the focus would seem to jump from there to the dock. So focus is blocked until onShown
    // has put it on the dock.
    @Override
    public void setVisibility(int visibility) {
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        if (visibility != VISIBLE && zoom != null) zoomDone(); // hidden behind the app: nothing to show later
        super.setVisibility(visibility);
    }

    void onShown(boolean reset) {
        // Home opens the overlay first and the app a moment later. Both must end up the same, or the focus
        // would jump from the dock back to where it was: so the app does the overlay's reset too.
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        long now = System.currentTimeMillis();
        // Back on the home screen: the launch window is simply gone, with nothing left to fade (fading the
        // icon's window out again showed as a flicker).
        if (zoom != null) zoomDone();
        if (reset) homeResetAt = now;
        else if (ctx instanceof Activity && now - homeResetAt < 15000) {
            reset = true;
            homeResetAt = 0;
        }
        if (move.moving != null) move.endMove(false); // Home pressed mid-move: put the tile back
        // Settings changed in the other copy (the app or the overlay) show up here too.
        L.lang = prefs.getString("lang", "auto");
        look.applyGlass();
        look.applyNight();
        look.applyClockSize();
        tick.run();
        Updater.check(ctx, () -> showCaption(String.format(L.t("FireFrame %s is out. Update it from Settings, top right."), Updater.available(ctx))));
        if (reset) while (!layers.isEmpty()) closeLayer(false);
        if (!wall.wallpaperKey().equals(wall.shownWallpaper) || wall.seenPhotoVersion != Wallpapers.photoVersion) wall.showWallpaper(wall.wallpaperKey());
        if ((appsChanged || seenDockVersion != dockVersion || builtTileW != tileW()) && layers.isEmpty()) buildDock();
        if (!layers.isEmpty() || dockRow.getChildCount() == 0) return;
        View f = findFocus();
        // Both copies keep focus on the same dock app, so swapping one for the other can't be seen.
        if (reset || f == null || f.getParent() == dockRow) {
            snap = true;
            dockRow.getChildAt(Math.min(lastDock, dockRow.getChildCount() - 1)).requestFocus();
            snap = false;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (move.moving != null) return move.moveKey(e);
        // A held OK that arrives as a long-press event (adb, some remotes) picks up the dock tile too.
        if ((e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER)
                && e.getAction() == KeyEvent.ACTION_DOWN && (e.getFlags() & KeyEvent.FLAG_LONG_PRESS) != 0 && layers.isEmpty()) {
            View f = findFocus();
            if (f != null && f.getParent() == dockRow) {
                move.startMove(f);
                return true;
            }
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && !layers.isEmpty()) closeLayer();
            return true; // home screen: nothing behind it
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            View f = findFocus();
            if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN && layers.isEmpty() && f != null && f.getParent() == dockRow) {
                openDrawer(f);
                return true;
            }
            if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP && drawerLayer != null && top() == drawerLayer && f != null) {
                View next = f.focusSearch(View.FOCUS_UP);
                if (next == null || !isInside(next, drawerLayer)) {
                    closeLayer();
                    return true;
                }
            }
            if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER) Sounds.select(ctx);
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                boolean done = super.dispatchKeyEvent(e);
                if (f != null && findFocus() == f) Sounds.limit(ctx); // the end of a row: a dull knock, as on tvOS
                return done;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    static boolean isInside(View v, View parent) {
        for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == parent) return true;
        return false;
    }

    // The keys a move does not take come here, to the usual handling.
    boolean superDispatchKeyEvent(KeyEvent e) { return super.dispatchKeyEvent(e); }

    // ---- Apps ----

    // Every app that can be opened, by name, except the ones the user hid.
    Map<String, String> installed() {
        Map<String, String> all = installedAll(), shown = new LinkedHashMap<>();
        String hidden = prefs.getString("hidden_apps", "");
        for (Map.Entry<String, String> a : all.entrySet()) if (!CsvList.has(hidden, a.getKey())) shown.put(a.getKey(), a.getValue());
        return shown;
    }

    // Every app that can be opened, hidden ones too.
    Map<String, String> installedAll() {
        final Map<String, String> labels = new HashMap<>();
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = r.activityInfo.packageName;
                if (!p.equals(ctx.getPackageName()) && !HIDDEN.contains(p) && !labels.containsKey(p))
                    labels.put(p, r.activityInfo.applicationInfo.loadLabel(pm).toString());
            }
        }
        List<String> names = new ArrayList<>(labels.keySet());
        Collections.sort(names, (a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
        Map<String, String> sorted = new LinkedHashMap<>();
        for (String p : names) sorted.put(p, labels.get(p));
        return sorted;
    }

    List<String> dockApps(Map<String, String> apps) {
        List<String> out = new ArrayList<>();
        String saved = prefs.getString("dock", null);
        if (saved != null) {
            for (String p : saved.split(",")) {
                if (p.startsWith(Folders.FOLDER_PREFIX) ? !folders.folderApps(p, apps).isEmpty() : apps.containsKey(p)) out.add(p); // empty folders go
            }
            return out;
        }
        for (String p : DEFAULT_DOCK) if (apps.containsKey(p) && !out.contains(p)) out.add(p);
        for (String p : apps.keySet()) {
            if (out.size() >= 6) break;
            if (!out.contains(p) && !isSystem(p)) out.add(p);
        }
        return out;
    }

    boolean isSystem(String p) {
        try {
            return (pm.getApplicationInfo(p, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return true;
        }
    }

    // Dock size, in the 1920x1080 layout. Compact fits a seventh app on the dock.
    // tvOS: 6 icons a row on its 6-column grid (260 x 156 icons, 40 gaps, 80 margins), 5 with "Large" items (320 x 192).
    boolean compact() { return "large".equals(prefs.getString("dock_size", "normal")); }
    int tileW() { return compact() ? 360 : 298; } // tvOS 26: 250 x 150 icons, 48 apart (measured from a 1080p capture)
    int tileH() { return cardH(tileW()) + 52; } // the icon and its margins; the name hangs below it

    void saveDock() {
        // Hidden apps aren't in the shown dock, but they keep a place in the saved one: shown again, they are back on the dock.
        List<String> saved = new ArrayList<>(dock);
        for (String p : prefs.getString("dock", "").split(",")) {
            if (!p.isEmpty() && !saved.contains(p) && CsvList.has(prefs.getString("hidden_apps", ""), p)) saved.add(p);
        }
        prefs.edit().putString("dock", TextUtils.join(",", saved)).apply();
        dockVersion++;
    }

    LinearLayout peekRow;

    // Under the dock, the tops of the next row of apps show at the bottom of the screen, as on Apple TV:
    // a hint that Down leads to all of them.
    void buildPeek(Map<String, String> apps) {
        if (peekRow == null) return;
        peekRow.removeAllViews();
        int n = 0;
        for (String p : apps.keySet()) {
            if (dock.contains(p)) continue;
            if (n++ == 6) break; // a row of six, inside the margins like the dock
            Tv.Card c = new Tv.Card(ctx, px(24));
            c.setBitmap(Tv.art(this, p, px(cardW(tileW())), px(cardH(tileW()))));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(cardW(tileW())), px(cardH(tileW())));
            lp.leftMargin = lp.rightMargin = px(24);
            peekRow.addView(c, lp);
        }
    }

    void buildDock() {
        move.cancelMoveQuiet(); // the tiles are about to be replaced
        appsChanged = false;
        seenDockVersion = dockVersion;
        Map<String, String> apps = installed();
        View focused = findFocus();
        int keep = focused != null && focused.getParent() == dockRow ? dockRow.indexOfChild(focused) : 0;
        dock = dockApps(apps);
        builtTileW = tileW();
        layoutDock(dockBuilt);
        dockBuilt = true;
        dockRow.removeAllViews();
        for (String p : dock) {
            View t = p.startsWith(Folders.FOLDER_PREFIX) ? folders.folderTile(p, tileW(), tileH()) : tile(p, apps.get(p), tileW(), tileH(), DOCK, null);
            dockRow.addView(t, new LinearLayout.LayoutParams(px(tileW()), px(tileH())));
        }
        if (dock.isEmpty()) {
            View add = plusTile();
            add.setOnClickListener(folders::openDockPicker);
            dockRow.addView(add, new LinearLayout.LayoutParams(px(tileW()), px(tileH())));
        }
        fixDockEdges();
        buildPeek(apps);
        if (layers.isEmpty()) dockRow.getChildAt(Math.min(keep, dockRow.getChildCount() - 1)).requestFocus();
    }

    boolean dockFit() { return "on".equals(prefs.getString("dock_fit", "off")); }

    // Where a dock for this many tiles sits, in the 1920x1080 layout: the full width, or with "Dynamic dock" on,
    // centred and only as wide as its tiles. The quick menu uses it too, so both docks are the same size.
    // High enough that a focused app's name, below the glass, clears the next row peeking at the bottom.
    static final int DOCK_Y = 785;

    int[] dockBox(int tiles) {
        int h = cardH(tileW()) + 77; // 38 above and 39 below the icons
        if (dockFit()) {
            int w = Math.min(1826, Math.max(1, tiles) * tileW() + 28);
            return new int[] {(1920 - w) / 2, DOCK_Y, w, h};
        }
        return new int[] {42, DOCK_Y, 1826, h}; // tvOS 26's band: x 42-1868, y 785-1012
    }

    // The dock's place. A change of width glides smoothly, always around the centre.
    void layoutDock(boolean animate) {
        int[] box = dockBox(dock.size()); // an empty dock still shows its plus tile
        final FrameLayout.LayoutParams to = at(box[0], box[1], box[2], box[3]);
        if (dockAnim != null) dockAnim.cancel();
        final FrameLayout.LayoutParams now = (FrameLayout.LayoutParams) glass.getLayoutParams();
        if (!animate || glass.getWidth() == 0 || (now.width == to.width && now.leftMargin == to.leftMargin && now.height == to.height)) {
            glass.setLayoutParams(to);
            return;
        }
        final int fromWidth = now.width;
        dockAnim = ValueAnimator.ofFloat(0f, 1f);
        dockAnim.setDuration(260);
        dockAnim.setInterpolator(move.smooth);
        dockAnim.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) glass.getLayoutParams();
            int width = Math.round(fromWidth + (to.width - fromWidth) * f);
            lp.width = width;
            lp.leftMargin = Math.round(1920f / 2 - width / 2f);
            lp.topMargin = to.topMargin;
            lp.height = to.height;
            glass.setLayoutParams(lp);
        });
        dockAnim.start();
    }

    // Left of the first tile and right of the last one stay on the dock. Only Up leads to the buttons above.
    void fixDockEdges() {
        int n = dockRow.getChildCount();
        for (int i = 0; i < n; i++) {
            View v = dockRow.getChildAt(i);
            if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
            v.setNextFocusLeftId(i == 0 ? v.getId() : View.NO_ID);
            v.setNextFocusRightId(i == n - 1 ? v.getId() : View.NO_ID);
        }
    }

    // The apps opened from FireFrame, latest first, for the "Recently used" row of the app drawer.
    void noteRecent(String p) {
        List<String> r = new ArrayList<>();
        for (String x : prefs.getString("recent_apps", "").split(",")) if (!x.isEmpty() && !x.equals(p)) r.add(x);
        r.add(0, p);
        if (r.size() > 12) r = r.subList(0, 12);
        prefs.edit().putString("recent_apps", TextUtils.join(",", r)).apply();
    }

    void launch(final String p, String label) { launch(p, label, null); }

    void launch(final String p, final String label, Tv.Card from) {
        noteRecent(p);
        // The icon starts to grow the moment OK is pressed, whichever way the app is then opened.
        View f = findFocus();
        Tv.Card card = from != null ? from : f instanceof FrameLayout && ((FrameLayout) f).getChildCount() > 0
                && ((FrameLayout) f).getChildAt(0) instanceof Tv.Card ? (Tv.Card) ((FrameLayout) f).getChildAt(0) : null;
        boolean zoomed = card != null && card.bitmap != null && isShown();
        if (zoomed) zoomOpen(card);
        // Starting an app keeps a Fire TV Stick's CPU (and, on the overlay, this thread: it searches Amazon's
        // screen for the app's tile) busy for a few hundred ms, which made the window stutter. So the window
        // grows first and the app is started as it finishes, as on tvOS where the app appears in the window.
        Runnable go = () -> {
            // The Appstore's screens are Amazon's launcher on Fire OS 7: leave them alone until Home.
            if (p.equals(HomeService.APPSTORE)) {
                HomeService.pause(false);
                startApp(p);
                return;
            }
            // On the overlay, in the 5 seconds after Home, only Amazon's launcher can open apps right away.
            if (ctx instanceof HomeService) ((HomeService) ctx).launchThroughAmazon(label, () -> startApp(p), 0);
            else startApp(p);
        };
        if (zoomed) postDelayed(go, Motion.OPEN_MS - 50);
        else go.run();
    }

    void startApp(String p) {
        Intent i = pm.getLeanbackLaunchIntentForPackage(p);
        if (i == null) i = pm.getLaunchIntentForPackage(p);
        if (i == null) {
            zoomDone();
            showCaption(L.t("Couldn't open that app"));
            return;
        }
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            // The app fades in over the icon that has just filled the screen, instead of Fire OS's slide.
            if (ctx instanceof Activity) ((Activity) ctx).overridePendingTransition(android.R.anim.fade_in, 0);
        } catch (Exception e) {
            zoomDone();
            showCaption(L.t("Couldn't open that app"));
        }
    }

    // ---- App open and close, as on tvOS: the icon grows to fill the screen; coming back, it shrinks home ----
    AppZoom zoom; // the window growing out of the icon while an app opens
    View zoomFrom; // the dock or grid icon it came from
    long zoomAt;
    android.animation.ValueAnimator zoomAnim;

    void zoomOpen(Tv.Card from) {
        zoomDone();
        zoomFrom = from;
        zoomAt = System.currentTimeMillis();
        int[] at = new int[2], me = new int[2];
        from.getLocationOnScreen(at);
        getLocationOnScreen(me);
        float w = from.getWidth() * from.getScaleX(), h = from.getHeight() * from.getScaleY();
        float x = at[0] - me[0], y = at[1] - me[1];
        zoom = new AppZoom(ctx, from.bitmap, new android.graphics.RectF(x, y, x + w, y + h), px(24) * from.getScaleX());
        root.addView(zoom, new FrameLayout.LayoutParams(-1, -1));
        final AppZoom z = zoom;
        // tvOS 26 (measured): ~550 ms, no bounce, the home screen fading back behind it.
        zoomAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        zoomAnim.setDuration(Motion.OPEN_MS);
        zoomAnim.setInterpolator(Motion.OPEN);
        zoomAnim.addUpdateListener(an -> z.setProgress((float) an.getAnimatedValue()));
        // The home screen isn't faded: fading a whole screen of glass costs a Fire TV Stick an extra full-screen
        // pass on every frame, just while the app is starting. The window covers it anyway; once it does,
        // the home screen stops being drawn at all.
        zoomAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (zoom == z) base.setVisibility(View.INVISIBLE);
            }
        });
        zoomAnim.start();
        // Should the app never come up, don't leave the screen covered.
        postDelayed(() -> { if (zoom != null && System.currentTimeMillis() - zoomAt > 7000) zoomClose(); }, 7500);
    }

    // Back from the app. tvOS 26 doesn't shrink the app back into its icon: it is a plain ~480 ms dissolve
    // from the app to the home screen (measured from a recording).
    void zoomClose() {
        if (zoom == null) return;
        if (zoomAnim != null) zoomAnim.end();
        base.setVisibility(View.VISIBLE);
        final View z = zoom;
        z.animate().cancel();
        z.animate().alpha(0).setDuration(Motion.CLOSE_MS).setInterpolator(null).withEndAction(() -> root.removeView(z)).start();
        zoom = null;
        zoomFrom = null;
        base.animate().cancel();
        base.setScaleX(1f);
        base.setScaleY(1f);
        base.animate().alpha(1f).setDuration(Motion.CLOSE_MS).setInterpolator(null).setUpdateListener(null).start();
    }

    void zoomDone() {
        if (zoomAnim != null) zoomAnim.cancel();
        base.setVisibility(View.VISIBLE);
        if (zoom != null) root.removeView(zoom);
        zoom = null;
        zoomFrom = null;
        base.animate().cancel();
        base.setAlpha(1f);
        base.setScaleX(1f);
        base.setScaleY(1f);
    }

    // The dock's row. Android jumps a scroll view to the focused child; this glides instead, the way Apple TV's
    // rows move, and keeps the focused card a margin in from the glass's edges so it never sits half outside.
    class DockScroller extends HorizontalScrollView {
        android.animation.ObjectAnimator glideAnim;

        DockScroller(Context c) { super(c); }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
            return 0; // no jump: requestChildFocus below glides there
        }

        @Override
        public void requestChildFocus(View child, View focused) {
            super.requestChildFocus(child, focused);
            reveal(focused);
        }

        // Glides so focused is on screen with a margin; returns how far the row will scroll (0 if it doesn't).
        // Also called once a moved tile has been laid out in its new place: at focus time it still had its old one.
        int reveal(View focused) {
            if (getChildCount() == 0 || focused == null || focused.getParent() != getChildAt(0)) return 0;
            int margin = px(70), w = getWidth(), x = getScrollX();
            int left = focused.getLeft() + getPaddingLeft(), right = focused.getRight() + getPaddingLeft();
            int target = x;
            if (left - x < margin) target = left - margin;
            else if (right - x > w - margin) target = right - w + margin;
            int max = Math.max(0, getChildAt(0).getWidth() + getPaddingLeft() + getPaddingRight() - w);
            target = Math.max(0, Math.min(max, target));
            if (target == x) return 0;
            if (glideAnim != null) glideAnim.cancel();
            if (snap || !isShown()) {
                scrollTo(target, 0);
                return 0;
            }
            glideAnim = android.animation.ObjectAnimator.ofInt(this, "scrollX", x, target);
            glideAnim.setDuration(300);
            glideAnim.setInterpolator(liftCurve);
            glideAnim.start();
            return target - x;
        }
    }

    // ---- Tiles ----

    // How a tile shows its name: 0 always, 1 only while focused (as on Apple TV), 2 never.
    int dockLabelMode() { return look.labelsNever() ? 2 : look.labelsOnFocus() ? 1 : 0; }
    int gridLabelMode() { return "off".equals(prefs.getString("drawer_labels", "on")) ? 2 : 1; }

    int cardW(int w) { return w - 48; } // a 48 gap between icons, as on tvOS 26
    int cardH(int w) { return Math.round(cardW(w) * 0.6f); } // Apple TV's app icons are 5:3

    View tile(final String p, String label, int w, int h, final int where, final String folder) {
        Tv.Card card = new Tv.Card(ctx, px(24));
        card.setBitmap(Tv.art(this, p, px(cardW(w)), px(cardH(w))));
        FrameLayout t = where == DOCK ? cardTile(card, label, w, (h - cardH(w)) / 2, dockLabelMode())
                : cardTile(card, label, w, gridLabelMode());

        t.setOnClickListener(v -> {
            if (where == PICK) { // choosing apps for a folder: this one goes in
                folders.pickApp(p, folder);
                return;
            }
            Tv.Card own = t.getChildAt(0) instanceof Tv.Card ? (Tv.Card) t.getChildAt(0) : null; // before the folder closes
            if (where == FOLDER) closeLayer(); // the folder closes as the app opens
            launch(p, label, own);
        });
        t.setOnLongClickListener(v -> {
            if (where == DOCK) move.startMove(v); // holding a dock tile picks it up
            else if (where != PICK) appMenu(v, p, where, folder);
            return true;
        });
        t.setOnKeyListener((v, k, e) -> {
            if (k != KeyEvent.KEYCODE_MENU) return false;
            if (e.getAction() == KeyEvent.ACTION_UP && where == DOCK) move.startMove(v); // Menu does what holding OK does
            else if (e.getAction() == KeyEvent.ACTION_UP && where != PICK) appMenu(v, p, where, folder);
            return true;
        });
        return t;
    }

    // Apple's focus motion: quick out of the blocks, long soft landing, no bounce.
    final android.view.animation.Interpolator liftCurve = new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.25f, 1f);

    // An Apple TV style tile: the card on top, its name underneath. Focused, the card lifts towards you
    // with a soft shadow, glows and catches a band of light, and the name fades in below it.
    FrameLayout cardTile(final Tv.Card card, String label, int w, final int labelMode) {
        return cardTile(card, label, w, 16, labelMode);
    }

    FrameLayout cardTile(final Tv.Card card, String label, int w, int top, final int labelMode) {
        final FrameLayout t = new FrameLayout(ctx);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true); // TVs have no touch; this just lets focus land after adb or a reboot
        t.setClickable(true);
        t.setSoundEffectsEnabled(false); // our own sounds instead, see Sounds
        t.setClipChildren(false);
        t.setClipToPadding(false);
        int cw = cardW(w), ch = cardH(w);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(px(cw), px(ch), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        clp.topMargin = px(top);
        t.addView(card, clp); // the first child: what wiggles in edit mode
        final TextView name = new TextView(ctx);
        style(name, 25, medium); // tvOS Caption 1: 25 pt Medium
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        name.setMaxWidth(px(cw + 24));
        name.setText(label);
        name.setShadowLayer(px(8), 0, px(1), 0x99000000);
        // A fixed height: on the dock the name sits below the tile's own box, where wrap_content would measure to nothing.
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, px(40), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        nlp.topMargin = px(top + ch + 20);
        t.addView(name, nlp);
        if (labelMode == 2) name.setVisibility(View.GONE);
        final float rest = labelMode == 1 ? 0f : 0.7f;
        name.setAlpha(rest);
        t.setOnFocusChangeListener((v, has) -> {
            if (has && t.getParent() == dockRow) lastDock = dockRow.indexOfChild(t);
            if (has && !snap && isShown()) {
                int[] at = new int[2];
                t.getLocationOnScreen(at);
                Sounds.move(ctx, (at[0] + t.getWidth() / 2f) / screenW);
            }
            float k = has ? 1.21f : 1f, z = has ? px(14) : 0, ny = has ? px(9) : 0, na = has ? 1f : rest;
            t.setTranslationZ(has ? px(2) : 0); // over its neighbours while it is bigger than its place
            card.animate().cancel();
            name.animate().cancel();
            if (snap || !isShown()) { // out of sight, or put in place by onShown: no animation
                card.setScaleX(k);
                card.setScaleY(k);
                card.setTranslationZ(z);
                card.setGlow(has ? 1f : 0f);
                name.setAlpha(na);
                name.setTranslationY(ny);
                return;
            }
            // tvOS 26 (measured): focus-in is a quick spring with a small overshoot, focus-out a soft,
            // bounce-free settle that starts on the same frame. The name doesn't slide: the new one fades in,
            // the old one is gone at once.
            card.animate().scaleX(k).scaleY(k).translationZ(z).setDuration(has ? Motion.FOCUS_MS : Motion.UNFOCUS_MS)
                    .setInterpolator(has ? Motion.FOCUS : Motion.UNFOCUS).start();
            name.setTranslationY(ny);
            if (has) name.animate().alpha(na).setDuration(Motion.LABEL_MS).setInterpolator(ease).start();
            else name.setAlpha(na);
            card.glowTo(has ? 1f : 0f);
        });
        return t;
    }

    static final float HIDDEN_LABEL_SCALE = 1.2f; // the icon grows a little when there is no name under it

    // "Labels: Only when selected". An unselected tile shows just its icon, a little larger and in the middle of
    // the tile; the selected one moves its icon up and smaller and fades its name in underneath.
    class Reveal {
        final View name, icon;
        final float shift;

        Reveal(View name, View icon) {
            this.name = name;
            this.icon = icon;
            this.shift = px(29); // half the room the name takes: the icon is moved down by this to sit in the middle
            set(false, false);
        }

        void set(boolean selected, boolean animate) {
            float a = selected ? 1f : 0f, y = selected ? 0f : shift, k = selected ? 1f : HIDDEN_LABEL_SCALE;
            if (!animate) {
                name.setAlpha(a);
                icon.setTranslationY(y);
                icon.setScaleX(k);
                icon.setScaleY(k);
                return;
            }
            name.animate().alpha(a).setDuration(selected ? 220 : 120).setStartDelay(selected ? 60 : 0).start();
            icon.animate().translationY(y).scaleX(k).scaleY(k).setDuration(220).setInterpolator(ease).start();
        }
    }

    ColorMatrixColorFilter grey() {
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0);
        return new ColorMatrixColorFilter(m);
    }

    View textTile(String text, int w, int h) {
        FrameLayout t = focusTile(32, 1.04f);
        TextView label = new TextView(ctx);
        style(label, 32, medium);
        label.setText(text);
        label.setGravity(Gravity.CENTER);
        t.addView(label, new FrameLayout.LayoutParams(-1, -1));
        return t;
    }

    // A thin plus, centred in its tile: the way to add apps to an open folder.
    class PlusView extends View {
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);

        PlusView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(2, px(4)));
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(0xFFFFFFFF);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) * 0.4f;
            c.drawLine(cx - r, cy, cx + r, cy, stroke);
            c.drawLine(cx, cy - r, cx, cy + r, stroke);
        }
    }

    View plusTile() {
        FrameLayout t = focusTile(32, 1.04f);
        t.addView(new PlusView(ctx), new FrameLayout.LayoutParams(px(56), px(56), Gravity.CENTER));
        return t;
    }

    // A focusable tile: a soft glass pill fades in behind it and it lifts slightly when focused.
    FrameLayout focusTile(int radius, final float lift) {
        return focusTile(radius, lift, false);
    }

    // Every text inside v in one colour: dark on a focused white row, white otherwise.
    static void tintTexts(View v, int color) {
        if (v instanceof TextView) ((TextView) v).setTextColor(color);
        else if (v instanceof ImageView) ((ImageView) v).setColorFilter(color == 0xFFFFFFFF ? null
                : new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
        else if (v instanceof HudIcon) ((HudIcon) v).setTint(color);
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) tintTexts(((ViewGroup) v).getChildAt(i), color);
    }

    // invert: Apple TV's focus for rows and buttons, a solid white pill with dark text and icons.
    FrameLayout focusTile(int radius, final float lift, final boolean invert) {
        final FrameLayout t = new FrameLayout(ctx);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true); // TVs have no touch; this just lets focus land after adb or a reboot
        t.setClickable(true);
        t.setSoundEffectsEnabled(false); // our own sounds instead, see Sounds
        // The pill is the tile's background, so it never changes the tile's size.
        final GradientDrawable pill = new GradientDrawable();
        pill.setColor(invert ? 0xFFF2F2F7 : 0x33FFFFFF);
        pill.setCornerRadius(px(radius));
        pill.setAlpha(0);
        t.setBackground(pill);
        if (invert) t.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        final ObjectAnimator[] fading = new ObjectAnimator[1];
        t.setOnFocusChangeListener((v, has) -> {
            if (has && t.getParent() == dockRow) lastDock = dockRow.indexOfChild(t);
            if (has && !snap && isShown()) Sounds.move(ctx);
            if (invert) {
                for (int i = 0; i < t.getChildCount(); i++) tintTexts(t.getChildAt(i), has ? 0xFF1C1C1E : 0xFFFFFFFF);
                if (fading[0] != null) fading[0].cancel();
                if (snap || !isShown()) {
                    pill.setAlpha(has ? 255 : 0);
                    t.setScaleX(has ? lift : 1);
                    t.setScaleY(has ? lift : 1);
                    t.setTranslationZ(has ? px(16) : 0);
                    return;
                }
                // tvOS 26: the new item turns white at once; the old one lets go slowly in Control Center
                // (~350 ms), quickly in a Settings list (~80 ms).
                int out = lift >= 1.05f ? Motion.CC_UNFOCUS_MS : Motion.ROW_UNFOCUS_MS;
                if (has) pill.setAlpha(255);
                else {
                    ObjectAnimator f = ObjectAnimator.ofInt(pill, "alpha", pill.getAlpha(), 0);
                    f.setDuration(out);
                    f.setInterpolator(Motion.DECEL);
                    f.start();
                    fading[0] = f;
                }
                t.animate().scaleX(has ? lift : 1).scaleY(has ? lift : 1).translationZ(has ? px(16) : 0)
                        .setDuration(has ? Motion.FOCUS_MS : out).setInterpolator(has ? Motion.FOCUS : Motion.DECEL).start();
                return;
            }
            // The old highlight fades out quickly and the new one comes in just after, so two neighbours
            // are never lit at the same time.
            if (fading[0] != null) fading[0].cancel(); // a delayed fade-in must not outlive a quick focus change
            Object nm = t.getTag(); // a dock tile whose name shows only when it is selected
            if (nm instanceof Reveal) ((Reveal) nm).set(has, !(snap || !isShown()));
            if (snap || !isShown()) { // out of sight, or put in place by onShown: no fade
                pill.setAlpha(has ? 255 : 0);
                t.animate().cancel();
                t.setScaleX(has ? lift : 1);
                t.setScaleY(has ? lift : 1);
                return;
            }
            ObjectAnimator fade = ObjectAnimator.ofInt(pill, "alpha", pill.getAlpha(), has ? 255 : 0);
            fade.setDuration(has ? 140 : 70);
            fade.setStartDelay(has ? 60 : 0);
            fade.start();
            fading[0] = fade;
            t.animate().scaleX(has ? lift : 1).scaleY(has ? lift : 1).setDuration(has ? 180 : 100).setInterpolator(ease).start();
        });
        return t;
    }

    // A round button in the status capsule.
    View pillButton(LinearLayout row, View content, int size, View.OnClickListener click) {
        FrameLayout b = focusTile(28, 1.08f, true);
        b.setId(View.generateViewId());
        b.addView(content, new FrameLayout.LayoutParams(px(size), px(size), Gravity.CENTER));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(56), px(56));
        lp.leftMargin = lp.rightMargin = px(3);
        row.addView(b, lp);
        return b;
    }

    // The profile picture at the end of the capsule: the TV's first initial on a warm circle.
    static android.graphics.Bitmap avatarCache;
    static long avatarStamp;

    // Decoded once, small: a camera photo at full size would be tens of megabytes.
    static android.graphics.Bitmap avatarPhoto(java.io.File f) {
        if (avatarCache != null && avatarStamp == f.lastModified()) return avatarCache;
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        o.inSampleSize = 1;
        while (Math.min(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 128) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        try {
            avatarCache = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            avatarStamp = f.lastModified();
        } catch (OutOfMemoryError e) {
            avatarCache = null;
        }
        return avatarCache;
    }

    View avatar() {
        // A photo, when there is one: Fire OS keeps the Amazon profile picture to itself, so it is sent with
        // adb push (files/avatar.jpg in the app's external files folder).
        java.io.File f = ctx.getExternalFilesDir(null) == null ? null : new java.io.File(ctx.getExternalFilesDir(null), "avatar.jpg");
        android.graphics.Bitmap photo = f != null && f.exists() ? avatarPhoto(f) : null;
        if (photo != null) {
            ImageView img = new ImageView(ctx);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(photo);
            img.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
            });
            img.setClipToOutline(true);
            return img;
        }
        TextView a = new TextView(ctx);
        style(a, 22, semibold);
        a.setGravity(Gravity.CENTER);
        String name = Settings.Global.getString(ctx.getContentResolver(), "device_name");
        a.setText(name == null || name.isEmpty() ? "TV" : name.substring(0, 1).toUpperCase());
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFFFFB340, 0xFFFF4F7B});
        d.setShape(GradientDrawable.OVAL);
        a.setBackground(d);
        return a;
    }

    View addIcon(String asset, int x, View.OnClickListener click) {
        ImageView img = new ImageView(ctx);
        img.setImageBitmap(bitmap("ui/" + asset + ".png"));
        return addIconView(img, x, click);
    }

    View addIconView(View content, int x, View.OnClickListener click) {
        FrameLayout b = focusTile(38, 1.12f, true);
        b.setId(View.generateViewId());
        // A round glass button, as on Apple TV; focused, it turns white with a dark icon.
        View disc = new View(ctx);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0x2EFFFFFF);
        disc.setBackground(d);
        b.addView(disc, new FrameLayout.LayoutParams(-1, -1));
        b.addView(content, new FrameLayout.LayoutParams(px(40), px(40), Gravity.CENTER));
        b.setOnClickListener(click);
        base.addView(b, at(x, 56, 76, 76));
        return b;
    }

    // Left of the first button and right of the last one (the night mode button comes and goes) stay in the row.
    void fixTopFocus() {
        View first = null, last = null;
        for (View v : new View[] {moonBtn, imageBtn, gridBtn, settingsBtn}) {
            v.setNextFocusLeftId(View.NO_ID);
            v.setNextFocusRightId(View.NO_ID);
            if (v.getVisibility() == View.VISIBLE) {
                if (first == null) first = v;
                last = v;
            }
        }
        if (first != null) first.setNextFocusLeftId(first.getId());
        if (last != null) last.setNextFocusRightId(last.getId());
    }

    Bitmap logo(String name) {
        synchronized (logoCache) { // warmUp draws cards on its own thread too
            Bitmap b = logoCache.get(name);
            if (b == null) logoCache.put(name, b = bitmap("logos/" + name + ".png"));
            return b;
        }
    }

    // Ahead of time, while the home screen sits idle: every app's card at grid size, drawn on a background thread
    // and handed to the GPU, and the wallpaper thumbnails decoded. The first All Apps or Choose Wallpaper after a
    // start or an update then has nothing to load mid-animation. Once per change: both copies of the home screen
    // share the cards.
    static final java.util.concurrent.ExecutorService WARM = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "fireframe-warm");
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    static volatile int warmedFor = -1;

    final Runnable warmUp = new Runnable() {
        @Override public void run() {
            if (!layers.isEmpty() || move.moving != null) { postDelayed(this, 3000); return; } // busy: later
            int stamp = Tv.ART.size() == 0 ? -2 : warmedFor; // cards forgotten (an app installed or removed): again
            if (stamp == dockVersion) return;
            warmedFor = dockVersion;
            final List<String> apps = new ArrayList<>(installed().keySet());
            final int w = px(cardW(tileW())), h = px(cardH(tileW()));
            WARM.execute(() -> {
                for (String p : apps) {
                    if (Tv.ART.containsKey(p + "|" + w + "x" + h)) continue;
                    final Bitmap b = Tv.art(HomeScreen.this, p, w, h);
                    post(b::prepareToDraw);
                    try {
                        Thread.sleep(60); // a little at a time, so it never competes with something moving on screen
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            });
            picker.warmUp();
        }
    };

    // ---- Menus and the app drawer ----

    interface Pick { void pick(int i); }

    void appMenu(final View anchor, final String p, int where, final String folder) {
        final List<String> items = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        final int i = dock.indexOf(p);
        if (where == DOCK) {
            items.add(L.t("Remove from Home"));
            actions.add(() -> removeFromDock(i));
        } else if (where == FOLDER) {
            items.add(L.t("Take out of folder"));
            actions.add(() -> folders.takeOut(p, folder));
        } else {
            items.add(L.t(i >= 0 ? "Remove from Home" : "Add to Home"));
            actions.add(() -> {
                if (i >= 0) {
                    dock.remove(p);
                    saveDock();
                    buildDock();
                    showCaption(L.t("Removed from Home"));
                    return;
                }
                folders.addToDockAndMove(p);
            });
        }
        if (where != FOLDER) {
            items.add(L.t("Create folder"));
            actions.add(() -> folders.createFolder(p));
        }
        if (where != DOCK) {
            items.add(L.t("App info"));
            actions.add(() -> start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p))));
        }
        if (canUninstall(p)) {
            items.add(L.t("Uninstall"));
            actions.add(() -> uninstall(p));
        }
        items.add(L.t("Hide app"));
        actions.add(() -> hideApp(p));
        startWiggle(anchor);
        menu(anchor, items.toArray(new String[0]), which -> actions.get(which).run());
    }

    // ---- Dock and folders ----

    // Like the iPhone's home screen when you hold an icon: the tiles around it wiggle while its menu is open.
    void startWiggle(View anchor) {
        startWiggle(anchor, null);
    }

    void startWiggle(View anchor, View skip) {
        stopWiggle();
        if (!(anchor.getParent() instanceof ViewGroup)) return;
        ViewGroup row = (ViewGroup) anchor.getParent();
        java.util.Random random = new java.util.Random();
        for (int i = 0; i < row.getChildCount(); i++) {
            View tile = row.getChildAt(i);
            if (tile == skip || !(tile instanceof FrameLayout)) continue; // headers like "Recently used" stay still
            // The icon and the name wiggle, not the soft pill behind them: that's the tile's first child.
            View target = tile instanceof FrameLayout && ((FrameLayout) tile).getChildCount() > 0 ? ((FrameLayout) tile).getChildAt(0) : tile;
            ObjectAnimator a = ObjectAnimator.ofFloat(target, View.ROTATION, -2.0f, 2.0f);
            a.setDuration(110 + random.nextInt(50));
            a.setRepeatCount(ObjectAnimator.INFINITE);
            a.setRepeatMode(ObjectAnimator.REVERSE);
            a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            a.setCurrentPlayTime(random.nextInt(110)); // so they don't all swing together
            a.start();
            wiggles.add(a);
            wiggling.add(target);
        }
    }

    void stopWiggle() {
        for (ObjectAnimator a : wiggles) a.cancel();
        for (View v : wiggling) v.setRotation(0);
        wiggles.clear();
        wiggling.clear();
    }

    void focusDock(int at) {
        if (at >= 0 && at < dockRow.getChildCount()) dockRow.getChildAt(at).requestFocus();
    }

    boolean canUninstall(String p) {
        return !p.equals(ctx.getPackageName()) && !p.equals(HomeService.AMAZON_HOME) && !isSystem(p);
    }

    // The standard Android dialog asks for the OK.
    void uninstall(String p) {
        if (!start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p)))) showCaption(L.t("Couldn't open that app"));
    }

    // Takes the app out of FireFrame's lists only. Its dock and folder places stay saved, so it comes back there.
    void hideApp(String p) {
        prefs.edit().putString("hidden_apps", CsvList.add(prefs.getString("hidden_apps", ""), p)).apply();
        while (!layers.isEmpty()) closeLayer(); // the drawer or folder it was opened from
        buildDock();
        showCaption(L.t("App hidden"));
    }

    // The hidden apps, as the grid of them shows: the installed ones only.
    Map<String, String> hiddenMap() {
        Map<String, String> all = installedAll(), out = new LinkedHashMap<>();
        String hidden = prefs.getString("hidden_apps", "");
        for (Map.Entry<String, String> a : all.entrySet()) if (CsvList.has(hidden, a.getKey())) out.put(a.getKey(), a.getValue());
        return out;
    }

    void openHidden(View anchor) {
        Map<String, String> hidden = hiddenMap();
        if (hidden.isEmpty()) { // checked before anything opens, so the toast shows over the settings
            Toast.makeText(ctx, L.t("No hidden apps"), Toast.LENGTH_SHORT).show();
            return;
        }
        showGrid(L.t("Hidden apps"), L.t("Press OK on an app to show it again"), hidden, PICK, HIDDEN_TOKEN, anchor);
    }

    void removeFromDock(int i) {
        if (i < 0 || i >= dock.size()) return;
        dock.remove(i);
        saveDock();
        buildDock();
        focusDock(Math.min(i, dock.size() - 1));
    }

    void openSettingsMenu(final View anchor) {
        boolean amazon = isInstalled(HomeService.AMAZON_HOME);
        final List<String> items = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        items.add(L.t("FireFrame settings"));
        actions.add(() -> settings.openSettings(anchor));
        items.add(L.t(amazon ? "Fire TV settings" : "TV settings"));
        actions.add(this::openTvSettings);
        if (amazon) {
            items.add(L.t("Amazon home screen"));
            actions.add(() -> {
                HomeService.pause(false);
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .setPackage(HomeService.AMAZON_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!start(home)) showCaption(L.t("Amazon's home screen isn't available"));
                else if (ctx instanceof Activity) ((Activity) ctx).finish();
            });
        }
        final String update = Updater.available(ctx);
        if (update != null) {
            items.add(String.format(L.t("Update to FireFrame %s"), update));
            actions.add(() -> {
                showCaption(String.format(L.t("Downloading FireFrame %s…"), update));
                Updater.install(ctx, () -> showCaption(L.t("Couldn't download the update. Check the Wi-Fi and try again.")));
            });
        }
        menu(anchor, items.toArray(new String[0]), which -> actions.get(which).run());
    }

    // Amazon's own settings screen. Settings.ACTION_SETTINGS goes through Amazon's home screen on Fire OS 7 and 8.
    void openTvSettings() {
        HomeService.pause(true);
        if (!start(new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_SETTINGS")
                .setPackage(HomeService.AMAZON_HOME))) start(new Intent(Settings.ACTION_SETTINGS));
    }

    boolean start(Intent i) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    boolean isInstalled(String p) {
        try { pm.getPackageInfo(p, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    // A small glass menu by the anchor. Back closes it.
    void menu(View anchor, String[] items, final Pick pick) {
        FrameLayout layer = new FrameLayout(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEB26262A);
        bg.setCornerRadius(px(34));
        bg.setStroke(Math.max(1, px(1.5f)), 0x1FFFFFFF);
        box.setBackground(bg);
        box.setPadding(px(10), px(10), px(10), px(10));
        View first = null;
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            FrameLayout row = focusTile(20, 1.03f, true);
            TextView t = new TextView(ctx);
            style(t, 28, medium);
            t.setText(items[i]);
            t.setPadding(px(28), px(18), px(48), px(18));
            row.addView(t, new FrameLayout.LayoutParams(-2, -2));
            row.setOnClickListener(v -> { closeLayer(); pick.pick(which); });
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (first == null) first = row;
        }
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.leftMargin = Math.max(px(40), Math.min(loc[0], screenW - box.getMeasuredWidth() - px(40)));
        int below = loc[1] + anchor.getHeight() + px(16);
        lp.topMargin = below + box.getMeasuredHeight() < screenH - px(40) ? below : loc[1] - box.getMeasuredHeight() - px(16);
        layer.addView(box, lp);
        openLayer(layer, anchor, first);
    }

    void openDrawer(View anchor) {
        showAllApps(installed(), anchor);
    }

    static final int GRID_W = 320, GRID_H = 252, GRID_COLUMNS = 5;

    View gridTile(GridLayout grid, String p, String label, int where, String folder) {
        View t = tile(p, label, GRID_W, GRID_H, where, folder);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = px(GRID_W);
        lp.height = px(GRID_H);
        lp.setMargins(px(5), px(5), px(5), px(5));
        grid.addView(t, lp);
        return t;
    }

    // A line of small text across the whole grid, to name a group of apps.
    void gridHeader(GridLayout grid, String text) {
        TextView h = new TextView(ctx);
        style(h, 24, medium);
        h.setAlpha(0.6f);
        h.setText(text);
        h.setPadding(px(10), px(14), 0, px(4));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, GRID_COLUMNS));
        lp.width = px(GRID_COLUMNS * (GRID_W + 10));
        grid.addView(h, lp);
    }

    // A full screen grid of apps: the app drawer, or the inside of a folder.
    static final int DRAWER_MS = Motion.SCROLL_MS; // dock <-> grid, measured
    static final int GRID_FROM = 1052 - (415 + 16); // grid moved down so its first row sits on the peek row

    // All the apps, as on tvOS 26: the dock's row moves to the top and the other apps follow in rows of six,
    // the same size as on the dock, with no title; only the focused one shows its name.
    ViewGroup showAllApps(Map<String, String> apps, View anchor) {
        FrameLayout layer = new FrameLayout(ctx);
        layer.setClipChildren(false);
        ScrollView sv = new ScrollView(ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setPadding(px(42 + 24), 0, px(66), px(120));
        sv.setClipChildren(false); // the focused icon grows past the grid; clipped, its left edge showed as a straight line
        GridLayout grid = new GridLayout(ctx);
        grid.setClipChildren(false);
        grid.setColumnCount(tileW() == 298 ? 6 : 5);
        View first = null;
        for (Map.Entry<String, String> a : apps.entrySet()) {
            if (dock.contains(a.getKey())) continue; // those are in the row above
            View t = tile(a.getKey(), a.getValue(), tileW(), cardH(tileW()) + 112, DRAWER, null);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = px(tileW());
            lp.height = px(cardH(tileW()) + 112);
            grid.addView(t, lp);
            if (first == null) first = t;
        }
        sv.addView(grid);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1);
        slp.topMargin = px(415);
        layer.addView(sv, slp);
        drawerLayer = layer;
        openLayer(layer, anchor, first, true);
        return layer;
    }

    ViewGroup showGrid(String titleText, String hintText, Map<String, String> apps, int where, String folder, View anchor) {
        FrameLayout layer = new FrameLayout(ctx);
        layer.addView(new GlassView(this, 0, 0x59000000), new FrameLayout.LayoutParams(-1, -1));
        TextView title = new TextView(ctx);
        style(title, 52, display);
        title.setText(titleText);
        layer.addView(title, at(140, 64, -2, -2));
        TextView hint = new TextView(ctx);
        style(hint, 24, medium);
        hint.setAlpha(0.6f);
        hint.setText(hintText);
        layer.addView(hint, at(140, 136, -2, -2));

        ScrollView sv = new ScrollView(ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setPadding(px(125), px(20), px(125), px(80));
        GridLayout grid = new GridLayout(ctx);
        grid.setClipChildren(false);
        grid.setColumnCount(GRID_COLUMNS);
        View first = null;
        List<String> recent = new ArrayList<>();
        if (where == DRAWER && "on".equals(prefs.getString("recent", "on"))) {
            for (String r : prefs.getString("recent_apps", "").split(",")) if (apps.containsKey(r) && recent.size() < 6) recent.add(r);
        }
        if (!recent.isEmpty()) gridHeader(grid, L.t("Recently used"));
        for (String r : recent) {
            View t = gridTile(grid, r, apps.get(r), where, folder);
            if (first == null) first = t;
        }
        if (!recent.isEmpty()) gridHeader(grid, L.t("All apps"));
        for (Map.Entry<String, String> a : apps.entrySet()) {
            View t = gridTile(grid, a.getKey(), a.getValue(), where, folder);
            if (first == null) first = t;
        }
        if (where == FOLDER) { // the way to put more apps in
            View add = plusTile();
            add.setOnClickListener(v -> folders.openPicker(folder, v));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = px(GRID_W);
            lp.height = px(GRID_H);
            lp.setMargins(px(5), px(5), px(5), px(5));
            grid.addView(add, lp);
            if (first == null) first = add;
        }
        sv.addView(grid);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1);
        slp.topMargin = px(190);
        layer.addView(sv, slp);
        if (where == DRAWER) drawerLayer = layer;
        openLayer(layer, anchor, first, where == DRAWER);
        return layer;
    }

    // Layers stack over the home screen; only the top one can take focus.
    void openLayer(ViewGroup layer, View returnFocus, View focus) {
        openLayer(layer, returnFocus, focus, false);
    }

    ViewGroup drawerLayer; // the app grid, when it is open: Up from its top row slides it away again
    final DecelerateInterpolator glide = new DecelerateInterpolator(2.4f);

    // slide: the app grid rises from below, the way Apple TV scrolls from the top row into all the apps.
    // Everything else zooms in softly from a little larger, as Apple TV's screens do.
    void openLayer(ViewGroup layer, View returnFocus, View focus, boolean slide) {
        openLayer(layer, returnFocus, focus, slide, true);
    }

    // zoom false: the layer is in place at once (Control Center, whose tab row sits exactly on the capsule and
    // must not move); it animates its own parts.
    void openLayer(ViewGroup layer, View returnFocus, View focus, boolean slide, boolean zoom) {
        layer.setTag(returnFocus);
        layer.setClickable(true);
        top().setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        layers.add(layer);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        nightScrim.bringToFront();
        if (!zoom) {
            if (focus != null) focus.requestFocus();
            return;
        }
        layer.setAlpha(0);
        layer.setLayerType(View.LAYER_TYPE_HARDWARE, null); // one texture while it moves: smooth on a Fire TV Stick
        if (slide) {
            // The grid's first row starts exactly where the peek row is, and takes its place at once: the peek
            // row lives in the home screen's frame, which cut its icons off as the frame moved up.
            layer.setTranslationY(px(GRID_FROM));
            layer.setAlpha(1f);
            // No texture for the grid while it scrolls up: the focused app's lift and shadow animate as it
            // arrives, and a shadow isn't drawn inside a hardware layer (it appeared only once it landed).
            layer.setLayerType(View.LAYER_TYPE_NONE, null);
            peekRow.animate().cancel();
            peekRow.setAlpha(0f);
            // tvOS: the whole home screen scrolls up; the dock's band comes to rest at the top, the grid follows.
            afterFirstFrame(layer, () -> {
                base.animate().translationY(-px(DOCK_Y - 110)).setDuration(DRAWER_MS).setInterpolator(Motion.SCROLL)
                        .setUpdateListener(an -> wall.invalidateGlass(glass)).start(); // the dock's glass follows the picture as it moves
                backdrop.animate().alpha(1f).setDuration(DRAWER_MS).start();
            });
        } else {
            layer.setScaleX(1.04f);
            layer.setScaleY(1.04f);
        }
        final ViewGroup prev = layers.size() >= 2 ? layers.get(layers.size() - 2) : null;
        if (!slide && prev != null && pages.contains(layer) && pages.contains(prev)) {
            // A page opened from a page (Settings). tvOS 26 slides the old content 75 px left as it fades out
            // (~135 ms) and brings the new one in from 126 px right on a soft spring. Only the content moves:
            // the frosted background is the same on both pages, so it stays put (moving a full-screen glass
            // cost a Fire TV Stick frames and left an empty strip at the edge).
            layer.setLayerType(View.LAYER_TYPE_NONE, null);
            layer.setScaleX(1f);
            layer.setScaleY(1f);
            layer.setAlpha(1f);
            pushed.add(prev);
            settled.add(layer);
            refreshCover();
            prev.getChildAt(0).setVisibility(View.INVISIBLE); // the new page's frost is the same: draw only one
            // A large picture on both pages stays put; one that only one page has (the wallpaper picker has none)
            // leaves or arrives with the rest of its page instead of popping.
            final boolean share = still(layer) != null && still(prev) != null;
            slideContent(prev, 0, -px(75), 1f, 0f, Motion.PUSH_OUT_MS, ease, () -> prev.setVisibility(View.INVISIBLE), share);
            slideContent(layer, px(126), 0, 0.35f, 1f, Motion.PUSH_IN_MS, Motion.PUSH, null, share);
            // Both pages carry the same large picture in the same place: draw it (and its shadow) once.
            if (still(layer) != null && still(prev) != null) still(prev).setVisibility(View.INVISIBLE);
            // The rows move inside one texture each; a focus animation inside them would redraw that texture
            // every frame. The new row is simply lit, as it arrives already focused on tvOS.
            snapFocus(focus);
            return;
        }
        afterFirstFrame(layer, () -> layer.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setDuration(slide ? DRAWER_MS : 260).setInterpolator(slide ? Motion.SCROLL : glide)
                .withEndAction(() -> {
                    layer.setLayerType(View.LAYER_TYPE_NONE, null);
                    if (pages.contains(layer) && layers.contains(layer)) {
                        settled.add(layer);
                        refreshCover();
                    }
                }).start());
        if (focus != null) focus.requestFocus();
    }

    // Runs r once the frame that lays out and first paints a new layer is done. That frame is slow on a Fire TV
    // Stick (every picture in it goes to the GPU), and an animation already running would jump by its length.
    // Skipped if the layer was closed in the meantime.
    void afterFirstFrame(final ViewGroup layer, final Runnable r) {
        layer.postOnAnimation(() -> layer.postOnAnimation(() -> { if (layers.contains(layer)) r.run(); }));
    }

    // The part of a page that stays put while pages slide (Settings' large picture), or null.
    static View still(ViewGroup page) {
        for (int i = 1; i < page.getChildCount(); i++) if ("still".equals(page.getChildAt(i).getTag())) return page.getChildAt(i);
        return null;
    }

    // Focus without the focus animation (and without the move tick: the page change has its own sound).
    void snapFocus(View v) {
        if (v == null) return;
        boolean was = snap;
        snap = true;
        v.requestFocus();
        snap = was;
    }

    // Full-screen pages that have finished arriving. Their frost is opaque (the blurred picture itself), so while
    // one is up nothing under the lowest of them is drawn: the home screen, wallpaper and dock behind Settings
    // were several full-screen passes a frame for nothing, and the Fire TV Stick's GPU is what limits it.
    final java.util.Set<View> settled = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<View, Boolean>());
    View cover;

    void refreshCover() {
        View c = null;
        if (wall.blur != null) for (ViewGroup l : layers) if (settled.contains(l)) { c = l; break; }
        if (c != cover) {
            cover = c;
            invalidate();
        }
    }

    @Override
    protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        if (cover != null && cover.getParent() == this && indexOfChild(child) < indexOfChild(cover)) return false;
        return super.drawChild(canvas, child, drawingTime);
    }

    // Each slide gets a number; a slide started later makes an earlier one's pending start a no-op.
    final java.util.Map<View, Integer> slideGen = new java.util.WeakHashMap<>();
    int slideCount;

    final java.util.Set<View> pushed = new java.util.HashSet<>(); // pages hidden under a page pushed over them
    // Full-screen pages (Settings, the wallpaper picker): only these slide over each other. Weak, so a closed
    // page isn't kept alive.
    final java.util.Set<View> pages = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<View, Boolean>());

    // Moves a page's content (every child but its background, child 0) from one place and opacity to another.
    void slideContent(ViewGroup page, float fromX, float toX, float fromA, float toA, int ms,
                      android.animation.TimeInterpolator curve, final Runnable end, final boolean keepStill) {
        // end runs once, after the last child that moves (or at once when nothing moves)
        View lastMoving = null;
        for (int i = 1; i < page.getChildCount(); i++) if (!keepStill || !"still".equals(page.getChildAt(i).getTag())) lastMoving = page.getChildAt(i);
        for (int i = 1; i < page.getChildCount(); i++) {
            final View c = page.getChildAt(i);
            c.animate().cancel();
            if (keepStill && "still".equals(c.getTag())) { // shared by both pages: it doesn't move
                c.setTranslationX(0);
                c.setAlpha(1f);
                continue;
            }
            final float rest = "title".equals(c.getTag()) ? 0.5f : 1f; // a page title rests in soft grey
            c.setTranslationX(fromX);
            c.setAlpha(fromA * rest);
            c.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            final boolean last = c == lastMoving;
            final int gen = ++slideCount;
            slideGen.put(c, gen);
            final Runnable go = () -> {
                Integer now = slideGen.get(c);
                if (now == null || now != gen) return; // a newer slide of this view took over
                c.animate().translationX(toX).alpha(toA * rest).setDuration(ms)
                    .setInterpolator(curve).withEndAction(() -> {
                c.setLayerType(View.LAYER_TYPE_NONE, null);
                if (last && end != null) end.run();
            }).start();
            };
            // Started once the frame that lays out and paints the new page is done (slow on a Fire TV Stick):
            // an animation already running would jump by that frame's length.
            if (ms == 0) go.run();
            else c.postOnAnimation(() -> c.postOnAnimation(go));
        }
        if (lastMoving == null && end != null) end.run();
    }

    void closeLayer() {
        closeLayer(isShown());
    }

    void closeLayer(boolean animate) {
        stopWiggle();
        final ViewGroup layer = layers.remove(layers.size() - 1);
        pushed.remove(layer);
        settled.remove(layer);
        refreshCover(); // the home screen shows again as the last page leaves
        boolean slide = layer == drawerLayer;
        if (slide) {
            drawerLayer = null;
            base.animate().cancel();
            backdrop.animate().cancel();
            if (animate) {
                base.animate().translationY(0).alpha(1).setDuration(DRAWER_MS).setInterpolator(Motion.SCROLL)
                        .setUpdateListener(an -> wall.invalidateGlass(glass)).start();
                backdrop.animate().alpha(0f).setDuration(DRAWER_MS).start();
                // the peek row comes back only once the grid's first row has landed on its place (below)
            } else { base.setTranslationY(0); base.setAlpha(1); backdrop.setAlpha(0f); peekRow.setAlpha(1f); }
        }
        final boolean still = layer == hud.hudLayer; // Control Center: its tab row stays put as it fades
        if (still) statusGlass(true);
        if (layer == hud.hudLayer) { // the quick menu was closed (Back, or Home): Amazon's menu under it goes too
            hud.hudLayer = null;
            if (ctx instanceof HomeService) HomeService.hudClosed(-1);
        }
        layer.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS); // it is on its way out
        final ViewGroup under = layers.isEmpty() ? null : layers.get(layers.size() - 1);
        boolean pop = !slide && !still && under != null && pushed.remove(under);
        if (pop) {
            under.setVisibility(View.VISIBLE);
            under.getChildAt(0).setVisibility(View.VISIBLE);
            layer.getChildAt(0).setVisibility(View.INVISIBLE); // one frost while the pages cross
            if (still(under) != null) {
                still(under).setVisibility(View.VISIBLE);
                if (still(layer) != null) still(layer).setVisibility(View.INVISIBLE); // one picture, as on the way in
            }
        }
        if (pop && !animate) slideContent(under, 0, 0, 1f, 1f, 0, ease, null, true);
        if (animate && pop) {
            // Back: the mirror of the push. This page's content leaves to the right, the one under it returns
            // from the left; the background stays.
            Sounds.back(ctx);
            layer.animate().cancel();
            final boolean share = still(layer) != null && still(under) != null;
            slideContent(layer, 0, px(82), 1f, 0f, Motion.PUSH_OUT_MS, ease, () -> root.removeView(layer), share);
            slideContent(under, -px(97), 0, 0.35f, 1f, Motion.PUSH_IN_MS, Motion.PUSH, null, share);
        } else if (animate && still) {
            // Control Center folds back into the capsule; the capsule's own time and picture show again only on
            // the last frame, where Control Center's copies have landed on them.
            Sounds.back(ctx);
            statusRow.setAlpha(0f);
            hud.animateClose(() -> {
                if (hud.hudLayer == null) statusRow.setAlpha(1f);
                root.removeView(layer);
            });
        } else if (animate) {
            Sounds.back(ctx);
            layer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            layer.animate().cancel();
            // The grid's first row lands exactly on the peek row: swap them on that frame, not on a timer (a
            // timer that ran early showed the peek row behind the still-moving grid, like a ghost shadow).
            final boolean wasSlide = slide;
            layer.animate().alpha(slide ? 1 : 0).translationY(slide ? px(GRID_FROM) : 0).scaleX(slide || still ? 1 : 1.03f).scaleY(slide || still ? 1 : 1.03f)
                    .setDuration(slide ? DRAWER_MS : still ? Motion.CC_CLOSE_MS : 180).setInterpolator(slide ? Motion.SCROLL : glide).withEndAction(() -> {
                        if (wasSlide && drawerLayer == null) peekRow.setAlpha(1f);
                        root.removeView(layer);
                    }).start();
        } else {
            root.removeView(layer);
        }
        top().setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        View back = (View) layer.getTag();
        if (back != null && back.isAttachedToWindow()) {
            if (pop && animate) snapFocus(back); // same reason as the push: the page under is sliding back in
            else back.requestFocus();
        }
        else if (layers.isEmpty() && dockRow.getChildCount() > 0) dockRow.getChildAt(0).requestFocus();
        if (layers.isEmpty()) { // the settings are closed: the update rows start again from the version
            settings.pageRedraws.clear();
            settings.checkStatus = settings.installStatus = null;
        }
        if (layers.isEmpty() && appsChanged) buildDock();
        if (layers.isEmpty() && (ctx instanceof HomeService || ctx instanceof HomeWatcher)) HomeService.menusClosed();
    }

    ViewGroup top() {
        return layers.isEmpty() ? base : layers.get(layers.size() - 1);
    }

    // ---- Helpers ----

    void showCaption(String text) {
        caption.setText(text);
        caption.animate().cancel();
        caption.animate().alpha(1).setDuration(160).withEndAction(() ->
                caption.animate().alpha(0).setStartDelay(2600).setDuration(400).start()).start();
    }

    Bitmap bitmap(String asset) {
        try (InputStream in = ctx.getAssets().open(asset)) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    void rounded(View v, final int radius) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px(radius));
            }
        });
        v.setClipToOutline(true);
    }

    void style(TextView t, float size, Typeface face) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTypeface(face);
        t.setTextColor(0xFFFFFFFF);
        t.setIncludeFontPadding(false);
    }

    FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w < 0 ? w : px(w), h < 0 ? h : px(h));
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = px(x);
        lp.topMargin = px(y);
        return lp;
    }

    int px(float v) {
        return Math.round(v * s);
    }
}
