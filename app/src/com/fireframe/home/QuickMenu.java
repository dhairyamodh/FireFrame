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
    static final int HUD_CONTROLS = 10, HUD_WIFI = 11, HUD_REMOTE = 12, HUD_IMAGE = 13;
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

    // Control Center, as on tvOS 17-26: the status capsule becomes a row of round tabs in the top right corner
    // (clear glass; the focused one a white disc), and the focused tab's panel hangs below it in denser glass.
    // It opens on General. The picture behind stays in view: only a light shade on the right.
    static final String[] CC_TABS = {"Profile", "General", "Display"};
    LinearLayout ccCol;
    FrameLayout ccPanel;
    int ccTab = -1;
    View ccFrom;

    static final int[] TAB_SIZES = {46, 32, 34}; // the glyphs of the capsule's buttons and of the tabs: the same

    void openControlCenter(final View from) { openControlCenter(from, 1); }

    void openControlCenter(final View from, int startTab) {
        if (hudLayer != null) return;
        ccFrom = from;
        ccTab = -1;
        nightIcons.clear();
        FrameLayout layer = new FrameLayout(s.ctx);
        View dim = new View(s.ctx);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0x00000000, 0x14000000, 0x59000000}));
        layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        // The tab row: an exact copy of the status capsule (see HomeScreen), drawn over it.
        GlassView row = new GlassView(s, 34, 0x73202024).liquid();
        LinearLayout tabs = new LinearLayout(s.ctx);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(s.px(26), 0, s.px(6), 0);
        tabs.setClipChildren(false);
        TextView clock = new TextView(s.ctx);
        s.style(clock, 29, s.medium);
        clock.setText(s.clock.getText());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.rightMargin = s.px(14);
        tabs.addView(clock, clp);
        View start = null;
        for (int i = 0; i < CC_TABS.length; i++) {
            View content = i == 0 ? s.avatar() : new HudIcon(s, i == 1 ? HUD_CONTROLS : HUD_IMAGE);
            View t = tab(tabs, content, TAB_SIZES[i], i);
            if (i == startTab) start = t;
        }
        row.addView(tabs, new FrameLayout.LayoutParams(-2, -1));
        row.setClipChildren(false);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, s.px(68), Gravity.TOP | Gravity.RIGHT);
        rlp.topMargin = s.px(43);
        rlp.rightMargin = s.px(43);
        layer.addView(row, rlp);

        // The panel: 2 x 260 tiles, 16 apart, 28 padding: 600 wide.
        ccPanel = new FrameLayout(s.ctx);
        ccPanel.setClipChildren(false);
        ccPanel.addView(new GlassView(s, 40, 0x6B1C1C1E).liquid(), new FrameLayout.LayoutParams(-1, -1));
        ccCol = new LinearLayout(s.ctx);
        ccCol.setOrientation(LinearLayout.VERTICAL);
        ccCol.setPadding(s.px(28), s.px(22), s.px(28), s.px(16));
        ccCol.setClipChildren(false);
        ccCol.setClipToPadding(false); // a focused tile grows past the padding
        ccPanel.addView(ccCol, new FrameLayout.LayoutParams(-1, -2));
        android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
        lt.enableTransitionType(android.animation.LayoutTransition.CHANGING);
        ccPanel.setLayoutTransition(lt);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(s.px(600), -2, Gravity.TOP | Gravity.RIGHT);
        plp.topMargin = s.px(43 + 68 + 18);
        plp.rightMargin = s.px(43);
        layer.addView(ccPanel, plp);

        hudLayer = layer;
        showTab(startTab, false);
        s.openLayer(layer, from, start, false, false);
        // The panel drops down out of the row.
        ccPanel.setPivotX(s.px(600));
        ccPanel.setPivotY(0);
        ccPanel.setScaleX(0.94f);
        ccPanel.setScaleY(0.6f);
        ccPanel.setAlpha(0f);
        ccPanel.animate().scaleX(1).scaleY(1).alpha(1).setDuration(300).setInterpolator(s.liftCurve).start();
    }

    // A round tab: clear until focused, then a white disc with a dark glyph. Focusing it shows its panel.
    View tab(LinearLayout row, View content, int size, final int index) {
        final FrameLayout b = s.focusTile(28, 1.08f, true);
        b.setId(View.generateViewId());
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
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s.px(56), s.px(56));
        lp.leftMargin = lp.rightMargin = s.px(3);
        row.addView(b, lp);
        return b;
    }

    void showTab(int i, boolean animate) {
        if (i == ccTab || ccCol == null) return;
        ccTab = i;
        nightIcons.clear();
        ccCol.removeAllViews();
        final View from = ccFrom;
        TextView title = new TextView(s.ctx);
        s.style(title, 38, s.displayMedium); // Headline: 38 Medium
        title.setText(L.t(i == 0 ? deviceName() : CC_TABS[i]));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.bottomMargin = s.px(18);
        ccCol.addView(title, tlp);
        GridLayout grid = new GridLayout(s.ctx);
        grid.setColumnCount(2);
        grid.setClipChildren(false);
        ccCol.addView(grid, new LinearLayout.LayoutParams(-2, -2));
        if (i == 0) {
            cc(grid, HUD_SETTINGS, "Settings", () -> { s.closeLayer(false); s.settings.openSettings(from); });
            cc(grid, HUD_PROFILE, "About This TV", () -> { s.closeLayer(false); s.settings.openAbout(from); });
        } else if (i == 1) {
            cc(grid, HUD_WIFI, "Wi-Fi", () -> { s.closeLayer(false); s.settings.openSystem("sys_network", from); });
            cc(grid, HUD_SLEEP, "Night Mode", () -> {
                if ("off".equals(s.prefs.getString("night", "off"))) s.prefs.edit().putString("night", "manual").apply();
                s.look.toggleNight();
                refreshNight();
            });
            cc(grid, HUD_REMOTE, "Remotes and Devices", () -> { s.closeLayer(false); s.settings.openSystem("sys_remotes", from); });
            cc(grid, HUD_APPS, "All Apps", () -> { s.closeLayer(false); s.openDrawer(from); });
            cc(grid, HUD_SETTINGS, "Settings", () -> { s.closeLayer(false); s.settings.openSettings(from); });
            cc(grid, HUD_CONTROLS, "Display and Sounds", () -> { s.closeLayer(false); s.settings.openSystem("sys_video", from); });
        } else {
            cc(grid, HUD_IMAGE, "Next Wallpaper", () -> s.wall.nextWallpaper());
            ccToggle(grid, HUD_APPS, "dock_size", "Item Size");
            ccToggle(grid, HUD_CONTROLS, "sounds", "Sounds");
            ccToggle(grid, HUD_IMAGE, "glass", "Glass");
        }
        if (animate) {
            ccCol.setAlpha(0f);
            ccCol.animate().alpha(1).setDuration(160).start();
        }
    }

    String deviceName() {
        String n = android.provider.Settings.Global.getString(s.ctx.getContentResolver(), "device_name");
        return n == null || n.isEmpty() ? "Fire TV" : n;
    }

    void cc(GridLayout grid, int kind, String label, Runnable action) {
        View t = hudTile(kind, L.t(label), action);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = s.px(264);
        lp.height = s.px(96);
        lp.bottomMargin = s.px(16);
        boolean right = grid.getChildCount() % 2 == 1;
        if (right) lp.leftMargin = s.px(16);
        grid.addView(t, lp);
        // Left and right stop at the panel's sides; only Up leaves it, back to the tabs.
        t.setId(View.generateViewId());
        if (right) t.setNextFocusRightId(t.getId());
        else t.setNextFocusLeftId(t.getId());
    }

    // A setting that flips in place; the tile's second line says what it is now.
    void ccToggle(GridLayout grid, int kind, final String key, final String label) {
        final SettingsPages.Setting st = SettingsPages.find(key);
        if (st == null) return;
        final View[] self = new View[1];
        cc(grid, kind, label + "\n" + s.settings.settingValue(st), () -> {
            s.settings.cycle(st);
            TextView name = findText(self[0]);
            if (name != null) name.setText(L.t(label) + "\n" + s.settings.settingValue(st));
        });
        self[0] = grid.getChildAt(grid.getChildCount() - 1);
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
