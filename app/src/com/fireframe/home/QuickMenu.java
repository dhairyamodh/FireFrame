package com.fireframe.home;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

// ---- The quick menu: what a long press on Home brings up ----
// Amazon's own menu (profiles, apps, sleep, mirroring, settings) is a screen of its own. HomeService spots it
// opening and puts this in front, in FireFrame's style: the wallpaper dimmed, the clock, and the choices
// on a glass dock.
final class QuickMenu {
    final HomeScreen s;

    QuickMenu(HomeScreen s) { this.s = s; }

    // The quick menu is a Beta feature. This is its default for a new install.
    static final String HUD_DEFAULT = "off";

    static final int HUD_PROFILE = 0, HUD_APPS = 1, HUD_SLEEP = 2, HUD_MIRROR = 3, HUD_SETTINGS = 4;
    // Only drawn here, never sent to Amazon's menu: Control Center's own controls.
    static final int HUD_CONTROLS = 10, HUD_WIFI = 11, HUD_REMOTE = 12, HUD_IMAGE = 13, HUD_WIFI_OFF = 18;
    ViewGroup hudLayer;

    // A Control Center tile, as in tvOS: a small dark rounded rectangle, the icon on the left and the name
    // beside it on up to two lines. Focused, it turns white with dark ink.
    View hudTile(int kind, String label, final Runnable action) {
        FrameLayout t = s.focusTile(24, 1.06f, true);
        View glass = new View(s.ctx);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x24FFFFFF);
        g.setCornerRadius(s.px(24));
        glass.setBackground(g);
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        HudIcon icon = new HudIcon(s, kind);
        if (kind == HUD_SLEEP) {
            icon.setFilled(s.look.nightActive());
            nightIcons.add(icon);
        }
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(s.px(38), s.px(38), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = s.px(22);
        t.addView(icon, ilp);
        TextView name = new TextView(s.ctx);
        s.style(name, 25, s.medium); // Caption 1
        name.setMaxLines(2);
        name.setLineSpacing(0, 0.95f);
        name.setText(label);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        nlp.leftMargin = s.px(76);
        nlp.rightMargin = s.px(10);
        t.addView(name, nlp);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    static final int HEADER = -1; // an entry that is a section heading, not a tile

    // Control Center, as measured from a tvOS 26 capture. The capsule's glass fades away, the time slides left
    // and round tabs fade in beside the profile picture, which stays where it was. Below, no panel: loose
    // pill-shaped tiles of clear glass, white when focused.
    static final String[] CC_TABS = {"Display", "General", "Profile"};
    static final int TILE_W = 220, TILE_H = 88, TAB = 58;
    GridLayout ccGrid;
    final View[] ccTabDiscs = new View[3];
    int ccTab = -1;
    View ccFrom;
    TextView ccClock;
    LinearLayout ccTabs;
    View ccDim;

    void openControlCenter(final View from) { openControlCenter(from, 1); }

    void openControlCenter(final View from, int startTab) {
        if (hudLayer != null) return;
        ccFrom = from;
        ccTab = -1;
        nightIcons.clear();
        FrameLayout layer = new FrameLayout(s.ctx);
        layer.setClipChildren(false); // a focused tile grows past the grid's edge
        View dim = new View(s.ctx);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0x26000000, 0x40000000, 0x8C000000}));
        layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        // The row: laid out like the capsule (same padding, same right edge), so the picture lands on itself.
        LinearLayout tabs = new LinearLayout(s.ctx);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(s.px(24), 0, s.px(6), 0);
        tabs.setClipChildren(false);
        ccClock = new TextView(s.ctx);
        s.style(ccClock, 28, s.medium);
        ccClock.setText(s.clock.getText());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.rightMargin = s.px(18);
        tabs.addView(ccClock, clp);
        View start = null;
        final List<View> fadeIn = new ArrayList<>();
        for (int i = 0; i < CC_TABS.length; i++) {
            View t = tab(tabs, i);
            if (i == startTab) start = t;
            if (i < 2) fadeIn.add(t);
        }
        // Taller than the capsule (the tabs are 58 and grow on focus) but centred on the same line, y 80.
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, s.px(88), Gravity.TOP | Gravity.RIGHT);
        rlp.topMargin = s.px(36);
        rlp.rightMargin = s.px(52);
        layer.addView(tabs, rlp);
        ccTabs = tabs;
        ccDim = dim;

        ccGrid = new GridLayout(s.ctx);
        ccGrid.setColumnCount(2);
        ccGrid.setClipChildren(false);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        glp.topMargin = s.px(133);
        glp.rightMargin = s.px(66);
        layer.addView(ccGrid, glp);

        hudLayer = layer;
        showTab(startTab, false);
        s.statusGlass(false);
        s.openLayer(layer, from, start, false, false);
        // The morph: the time glides left as the tabs come in; the dim and the tiles fade up.
        float shift = s.px(2 * (TAB + 6));
        ccClock.setTranslationX(shift);
        ccClock.animate().translationX(0).setDuration(320).setInterpolator(s.liftCurve).start();
        for (View t : fadeIn) {
            t.setAlpha(0f);
            t.setScaleX(0.6f);
            t.setScaleY(0.6f);
            float to = t.isFocused() ? 1.08f : 1f; // the focused tab keeps its lift
            t.animate().alpha(1).scaleX(to).scaleY(to).setStartDelay(60).setDuration(260).setInterpolator(s.liftCurve)
                    .withEndAction(() -> t.animate().setStartDelay(0)).start();
        }
        dim.setAlpha(0f);
        dim.animate().alpha(1).setDuration(260).start();
        // tvOS 26 (measured): the tiles grow together out of the Control Center button, 0.55 -> 1 in ~425 ms.
        ccGrid.setPivotX(ccGrid.getLayoutParams().width > 0 ? ccGrid.getLayoutParams().width : s.px(2 * TILE_W + 18));
        ccGrid.setPivotY(0);
        ccGrid.setScaleX(0.55f);
        ccGrid.setScaleY(0.55f);
        ccGrid.setAlpha(0f);
        // The tiles' glass is anchored to where the tiles end up, so it is right from the first frame and the
        // grid can grow as a single texture.
        final View grid = ccGrid;
        grid.setLayerType(View.LAYER_TYPE_HARDWARE, null); // one texture, scaled: smooth on a Fire TV Stick
        ccGrid.animate().scaleX(1).scaleY(1).setDuration(Motion.CC_OPEN_MS).setInterpolator(Motion.CC_OPEN)
                .withEndAction(() -> grid.setLayerType(View.LAYER_TYPE_NONE, null)).start();
        ccGrid.animate().alpha(1).setDuration(100).start();
    }

    // Back: the opening played backwards. The tiles shrink into the Control Center button as they fade, the
    // first two tabs give way and the time glides back to its place in the capsule, where the home screen's own
    // row takes over on the last frame (done).
    void animateClose(final Runnable done) {
        final View grid = ccGrid;
        if (grid == null || ccTabs == null) { done.run(); return; }
        int ms = Motion.CC_CLOSE_MS;
        for (int i = 1; i <= 2 && i < ccTabs.getChildCount(); i++) {
            View t = ccTabs.getChildAt(i);
            t.animate().cancel();
            t.animate().alpha(0).scaleX(0.6f).scaleY(0.6f).setStartDelay(0).setDuration(ms - 60).setInterpolator(Motion.CC_CLOSE).start();
        }
        ccClock.animate().cancel();
        ccClock.animate().translationX(s.px(2 * (TAB + 6))).setDuration(ms).setInterpolator(Motion.CC_CLOSE).start();
        if (ccDim != null) ccDim.animate().alpha(0).setDuration(ms).start();
        grid.animate().cancel();
        grid.setPivotX(grid.getWidth());
        grid.setPivotY(0);
        grid.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        grid.animate().scaleX(0.55f).scaleY(0.55f).alpha(0).setDuration(ms).setInterpolator(Motion.CC_CLOSE)
                .withEndAction(done).start();
    }

    // A tab switch: the new tiles slide 29 px in from the side of the tab that was chosen.
    void slideTiles(int dir) {
        for (int i = 0; i < ccGrid.getChildCount(); i++) {
            View t = ccGrid.getChildAt(i);
            t.setAlpha(0f);
            t.setTranslationX(dir * s.px(29));
            final View tile = t;
            tile.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            t.animate().alpha(1).translationX(0).setStartDelay(0).setDuration(Motion.CC_TAB_MS).setInterpolator(Motion.DECEL)
                    .withEndAction(() -> tile.setLayerType(View.LAYER_TYPE_NONE, null)).start();
        }
    }

    void dropTiles() {
        for (int i = 0; i < ccGrid.getChildCount(); i++) {
            View t = ccGrid.getChildAt(i);
            t.setAlpha(0f);
            t.setTranslationY(-s.px(18));
            t.setScaleX(0.92f);
            t.setScaleY(0.92f);
            t.animate().alpha(1).translationY(0).scaleX(1).scaleY(1).setStartDelay(40 + 22 * i).setDuration(300)
                    .setInterpolator(s.liftCurve).start();
        }
    }

    // A round tab: a white disc when focused, a faint one while its tiles are showing.
    View tab(LinearLayout row, final int index) {
        final FrameLayout b = s.focusTile(TAB / 2, 1.08f, true);
        b.setId(View.generateViewId());
        View disc = new View(s.ctx);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(0x47FFFFFF);
        disc.setBackground(d);
        disc.setAlpha(0f);
        ccTabDiscs[index] = disc;
        b.addView(disc, new FrameLayout.LayoutParams(-1, -1));
        boolean pic = index == 2;
        View content = pic ? s.avatar() : new HudIcon(s, index == 1 ? HUD_CONTROLS : HUD_DISPLAY);
        int size = pic ? 44 : 32;
        b.addView(content, new FrameLayout.LayoutParams(s.px(size), s.px(size), Gravity.CENTER));
        final View.OnFocusChangeListener look = b.getOnFocusChangeListener();
        b.setOnFocusChangeListener((v, has) -> {
            look.onFocusChange(v, has);
            if (has) showTab(index, true);
        });
        b.setOnClickListener(v -> {
            View t = b.focusSearch(View.FOCUS_DOWN);
            if (t != null) t.requestFocus();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s.px(pic ? 48 : TAB), s.px(pic ? 48 : TAB));
        lp.leftMargin = lp.rightMargin = s.px(pic ? 4 : 3);
        row.addView(b, lp);
        return b;
    }

    void showTab(int i, boolean animate) {
        if (i == ccTab || ccGrid == null) return;
        int prevTab = ccTab;
        ccTab = i;
        for (int k = 0; k < ccTabDiscs.length; k++) if (ccTabDiscs[k] != null) ccTabDiscs[k].setAlpha(k == i && k != 2 ? 1f : 0f);
        nightIcons.clear();
        ccGrid.removeAllViews();
        final View from = ccFrom;
        if (i == 2) {
            cc(HUD_SETTINGS, "Settings", null, () -> { s.closeLayer(false); s.settings.openSettings(from); });
            cc(HUD_PROFILE, "About This TV", null, () -> { s.closeLayer(false); s.settings.openAbout(from); });
        } else if (i == 1) {
            // As on tvOS 26: a large Power Off square, pills beside and below it, a row of round buttons.
            View power = cc(HUD_POWER, "Power Off", null, () -> {
                s.closeLayer(false);
                if (HomeService.running != null) HomeService.running.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG);
            });
            place(power, 0, 0, 2);
            bigTile(power);
            int net = Net.state(s.ctx);
            place(cc(net == Net.ONLINE ? HUD_WIFI : HUD_WIFI_OFF, "Wi-Fi",
                    net == Net.ONLINE ? wifiName() : L.t(Net.label(net)), () -> { s.closeLayer(false); s.settings.openSystem("sys_network", from); }), 0, 1, 1);
            place(cc(HUD_SLEEP, "Night Mode", null, () -> {
                if ("off".equals(s.prefs.getString("night", "off"))) s.prefs.edit().putString("night", "manual").apply();
                s.look.toggleNight();
                refreshNight();
            }), 1, 1, 1);
            place(cc(HUD_AUDIO, "Audio", null, () -> { s.closeLayer(false); s.settings.openSystem("sys_sound", from); }), 2, 0, 1);
            place(cc(HUD_SETTINGS, "Settings", null, () -> { s.closeLayer(false); s.settings.openSettings(from); }), 2, 1, 1);
            LinearLayout circles = new LinearLayout(s.ctx);
            circles.setClipChildren(false);
            circle(circles, HUD_REMOTE, () -> { s.closeLayer(false); s.settings.openSystem("sys_remotes", from); });
            circle(circles, HUD_APPS, () -> { s.closeLayer(false); s.openDrawer(from); });
            circle(circles, HUD_IMAGE, () -> { s.closeLayer(false); s.picker.open(from); });
            circle(circles, HUD_PROFILE, () -> { s.closeLayer(false); s.settings.openAbout(from); });
            GridLayout.LayoutParams clp = new GridLayout.LayoutParams(GridLayout.spec(3), GridLayout.spec(0, 2));
            clp.topMargin = s.px(16);
            ccGrid.addView(circles, clp);
        } else {
            cc(HUD_IMAGE, "Wallpaper", null, () -> { s.closeLayer(false); s.picker.open(from); });
            ccToggle(HUD_APPS, "dock_size", "Item Size");
            ccToggle(HUD_AUDIO, "sounds", "Sounds");
            ccToggle(HUD_TUNE, "glass", "Glass");
        }
        if (animate) slideTiles(i > prevTab ? 1 : -1);
    }

    // Pins a tile to a cell, so the big square and the pills beside it sit exactly as on tvOS.
    void place(View t, int row, int col, int rows) {
        GridLayout.LayoutParams lp = (GridLayout.LayoutParams) t.getLayoutParams();
        lp.rowSpec = GridLayout.spec(row, rows);
        lp.columnSpec = GridLayout.spec(col);
        lp.leftMargin = col == 1 ? s.px(18) : 0;
        if (rows > 1) lp.height = s.px(rows * TILE_H + (rows - 1) * 14);
        t.setLayoutParams(lp);
        t.setNextFocusLeftId(col == 0 ? t.getId() : View.NO_ID);
        t.setNextFocusRightId(col == 1 ? t.getId() : View.NO_ID);
    }

    boolean ccRight, ccAfterBig;
    static final int HUD_POWER = 14, HUD_AUDIO = 15, HUD_DISPLAY = 16, HUD_TUNE = 17;

    // The Power Off square: the glyph large and centred, the name under it.
    void bigTile(View t) {
        ViewGroup g = (ViewGroup) t;
        View icon = g.getChildAt(1), name = g.getChildAt(2);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(s.px(84), s.px(84), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        ilp.topMargin = s.px(34);
        icon.setLayoutParams(ilp);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        nlp.bottomMargin = s.px(26);
        name.setLayoutParams(nlp);
        ((GlassView) g.getChildAt(0)).radiusTo(s.px(44));
        ccAfterBig = false;
    }

    // A round button in the row under the tiles.
    void circle(LinearLayout row, int kind, final Runnable action) {
        final FrameLayout t = s.focusTile(46, 1.08f, true);
        t.setId(View.generateViewId());
        final GlassView glass = new GlassView(s, 46, s.look.glassTint()).liquid().light().anchored();
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        t.addView(new HudIcon(s, kind), new FrameLayout.LayoutParams(s.px(38), s.px(38), Gravity.CENTER));
        final View.OnFocusChangeListener look = t.getOnFocusChangeListener();
        t.setOnFocusChangeListener((v, has) -> {
            look.onFocusChange(v, has);
            glass.animate().alpha(has ? 0f : 1f).setDuration(has ? 0 : Motion.CC_UNFOCUS_MS).start();
        });
        t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s.px(92), s.px(92));
        lp.rightMargin = row.getChildCount() < 3 ? s.px(30) : 0;
        row.addView(t, lp);
        if (row.getChildCount() == 1) t.setNextFocusLeftId(t.getId());
    }

    String wifiName() {
        try {
            android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) s.ctx.getApplicationContext().getSystemService(android.content.Context.WIFI_SERVICE);
            String n = w.getConnectionInfo().getSSID();
            if (n == null || n.contains("unknown")) return null;
            return n.replace("\"", "");
        } catch (Exception e) {
            return null;
        }
    }

    String deviceName() {
        String n = android.provider.Settings.Global.getString(s.ctx.getContentResolver(), "device_name");
        return n == null || n.isEmpty() ? "Fire TV" : n;
    }

    // A Control Center tile: a pill of clear glass (the blurred picture behind it, a bright rim along the top),
    // the glyph on the left, the name beside it. Focused, the glass gives way to solid white with dark ink.
    View cc(int kind, String label, String sub, final Runnable action) {
        final FrameLayout t = s.focusTile(TILE_H / 2, 1.06f, true);
        t.setId(View.generateViewId());
        final GlassView glass = new GlassView(s, TILE_H / 2, s.look.glassTint()).liquid().light().anchored();
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        HudIcon icon = new HudIcon(s, kind);
        if (kind == HUD_WIFI && sub != null) icon.setBaseColor(0xFF0091FF); // connected: tvOS blue
        if (kind == HUD_SLEEP) {
            icon.setFilled(s.look.nightActive());
            nightIcons.add(icon);
        }
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(s.px(34), s.px(34), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = s.px(22);
        t.addView(icon, ilp);
        TextView name = new TextView(s.ctx);
        s.style(name, 23, s.medium);
        name.setMaxLines(2);
        name.setLineSpacing(0, 0.92f);
        name.setText(sub == null ? L.t(label) : L.t(label) + "\n" + sub);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        nlp.leftMargin = s.px(70);
        nlp.rightMargin = s.px(16);
        t.addView(name, nlp);
        final View.OnFocusChangeListener look = t.getOnFocusChangeListener();
        t.setOnFocusChangeListener((v, has) -> {
            look.onFocusChange(v, has);
            glass.animate().alpha(has ? 0f : 1f).setDuration(has ? 0 : Motion.CC_UNFOCUS_MS).start();
        });
        t.setOnClickListener(v -> action.run());
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = s.px(TILE_W);
        lp.height = s.px(TILE_H);
        lp.bottomMargin = s.px(14);
        boolean right = ccRight || (ccGrid.getChildCount() % 2 == 1 && !ccAfterBig);
        ccRight = false;
        if (right) lp.leftMargin = s.px(18);
        ccGrid.addView(t, lp);
        // Left and right stop at the sides; only Up leaves, back to the tabs.
        if (right) t.setNextFocusRightId(t.getId());
        else t.setNextFocusLeftId(t.getId());
        return t;
    }

    // A setting that flips in place; the tile's second line says what it is now.
    void ccToggle(int kind, final String key, final String label) {
        final SettingsPages.Setting st = SettingsPages.find(key);
        if (st == null) return;
        final View[] self = new View[1];
        self[0] = cc(kind, label, s.settings.settingValue(st), () -> {
            s.settings.cycle(st);
            TextView name = findText(self[0]);
            if (name != null) name.setText(L.t(label) + "\n" + s.settings.settingValue(st));
        });
    }

    static TextView findText(View v) {
        if (v instanceof TextView) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            TextView t = findText(((ViewGroup) v).getChildAt(i));
            if (t != null) return t;
        }
        return null;
    }

    static void add(List<int[]> kinds, List<String> names, List<Runnable> actions, int kind, String name, Runnable a) {
        kinds.add(new int[] {kind});
        names.add(name);
        actions.add(a);
    }

    final List<HudIcon> nightIcons = new ArrayList<>();

    void refreshNight() {
        for (HudIcon i : nightIcons) i.setFilled(s.look.nightActive());
    }

    // The quick menu that stands in for Amazon's (a long press on Home): the same panel, Amazon's choices.
    void openHud() {
        if (hudLayer != null) return;
        final List<int[]> kinds = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        add(kinds, names, actions, HEADER, "Fire TV", null);
        int[] k = {HUD_PROFILE, HUD_APPS, HUD_SLEEP, HUD_MIRROR, HUD_SETTINGS};
        String[] labels = {"Profiles", "Apps", "Sleep", "Mirror display", "Settings"};
        boolean sleep = android.os.Build.VERSION.SDK_INT >= 28; // the sleep action comes with Android 9
        for (int i = 0; i < k.length; i++) {
            if (k[i] == HUD_SLEEP && !sleep) continue;
            final int which = k[i];
            add(kinds, names, actions, which, labels[i], () -> {
                hudLayer = null; // chosen, not just closed
                s.closeLayer();
                if (s.ctx instanceof HomeService) HomeService.hudClosed(which);
            });
        }
        panel(null, L.t("Quick Menu"), kinds, names, actions);
    }

    // Apple TV's Control Center: a grey glass panel hanging under the status capsule in the top right corner,
    // a bold title over a hairline, small grey capital headings, and the tiles two by two. It grows out of the
    // corner; the screen dims a little behind it.
    void panel(View returnFocus, String titleText, List<int[]> kinds, List<String> names, List<Runnable> actions) {
        nightIcons.clear();
        FrameLayout layer = new FrameLayout(s.ctx);
        View dim = new View(s.ctx);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0x14000000, 0x73000000}));
        layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        final int pw = 493;
        FrameLayout panel = new FrameLayout(s.ctx);
        panel.setClipChildren(false);
        panel.addView(new GlassView(s, 40, 0x9E4A4A50).liquid(), new FrameLayout.LayoutParams(-1, -1));
        LinearLayout col = new LinearLayout(s.ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(s.px(28), s.px(24), s.px(28), s.px(28));
        col.setClipChildren(false);
        TextView title = new TextView(s.ctx);
        s.style(title, 37, s.display);
        title.setText(L.t(titleText));
        col.addView(title, new LinearLayout.LayoutParams(-2, -2));
        View rule = new View(s.ctx);
        rule.setBackgroundColor(0x40FFFFFF);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, Math.max(1, s.px(1.5f)));
        rlp.topMargin = s.px(16);
        rlp.bottomMargin = s.px(6);
        col.addView(rule, rlp);
        GridLayout grid = null;
        View first = null;
        for (int i = 0; i < kinds.size(); i++) {
            int kind = kinds.get(i)[0];
            if (kind == HEADER) {
                TextView h = new TextView(s.ctx);
                s.style(h, 22, s.semibold);
                h.setAlpha(0.6f);
                h.setText(L.t(names.get(i)).toUpperCase(L.locale()));
                h.setLetterSpacing(0.04f);
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
                hlp.topMargin = s.px(18);
                hlp.bottomMargin = s.px(10);
                col.addView(h, hlp);
                grid = new GridLayout(s.ctx);
                grid.setColumnCount(2);
                grid.setClipChildren(false);
                col.addView(grid, new LinearLayout.LayoutParams(-2, -2));
                continue;
            }
            View t = hudTile(kind, L.t(names.get(i)), actions.get(i));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = s.px(207);
            lp.height = s.px(90);
            lp.setMargins(0, 0, s.px(i % 2 == 0 ? 0 : 0), s.px(12));
            if (grid.getChildCount() % 2 == 1) lp.leftMargin = s.px(15);
            grid.addView(t, lp);
            if (first == null) first = t;
        }
        panel.addView(col, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(s.px(pw), -2, Gravity.TOP | Gravity.RIGHT);
        plp.topMargin = s.px(128);
        plp.rightMargin = s.px(43);
        layer.addView(panel, plp);
        hudLayer = layer;
        s.openLayer(layer, returnFocus, first);
        // Out from under the capsule: a little smaller and higher at first, pinned at the top right.
        panel.setPivotX(s.px(pw));
        panel.setPivotY(0);
        panel.setScaleX(0.92f);
        panel.setScaleY(0.92f);
        panel.setTranslationY(-s.px(14));
        panel.animate().scaleX(1).scaleY(1).translationY(0).setDuration(320).setInterpolator(s.liftCurve).start();
    }
}
