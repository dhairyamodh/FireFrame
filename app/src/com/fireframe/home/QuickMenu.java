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
        FrameLayout t = s.focusTile(19, 1.05f, true);
        View glass = new View(s.ctx);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x52000000);
        g.setCornerRadius(s.px(19));
        glass.setBackground(g);
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        HudIcon icon = new HudIcon(s, kind);
        if (kind == HUD_SLEEP) {
            icon.setFilled(s.look.nightActive());
            nightIcons.add(icon);
        }
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(s.px(36), s.px(36), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        ilp.leftMargin = s.px(18);
        t.addView(icon, ilp);
        TextView name = new TextView(s.ctx);
        s.style(name, 23, s.medium);
        name.setMaxLines(2);
        name.setText(label);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.CENTER_VERTICAL);
        nlp.leftMargin = s.px(70);
        nlp.rightMargin = s.px(10);
        t.addView(name, nlp);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    static final int HEADER = -1; // an entry that is a section heading, not a tile

    // Control Center, opened from the status capsule.
    void openControlCenter(final View from) {
        if (hudLayer != null) return;
        final List<int[]> kinds = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        add(kinds, names, actions, HEADER, "Quick Actions", null);
        add(kinds, names, actions, HUD_APPS, "All Apps", () -> { s.closeLayer(false); s.openDrawer(from); });
        add(kinds, names, actions, HUD_IMAGE, "Next Wallpaper", () -> s.wall.nextWallpaper());
        add(kinds, names, actions, HUD_SLEEP, "Night Mode", () -> {
            if ("off".equals(s.prefs.getString("night", "off"))) s.prefs.edit().putString("night", "manual").apply();
            s.look.toggleNight();
            refreshNight();
        });
        add(kinds, names, actions, HUD_SETTINGS, "Settings", () -> { s.closeLayer(false); s.settings.openSettings(from); });
        add(kinds, names, actions, HEADER, "Connections", null);
        add(kinds, names, actions, HUD_WIFI, "Network", () -> { s.closeLayer(false); s.settings.openSystem("sys_network", from); });
        add(kinds, names, actions, HUD_REMOTE, "Remotes and Devices", () -> { s.closeLayer(false); s.settings.openSystem("sys_remotes", from); });
        panel(from, "Control Center", kinds, names, actions);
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
