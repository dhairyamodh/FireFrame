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

    // A Control Center tile: a rounded glass square, the icon at the top left and the name at the bottom left.
    // Focused, it turns white with dark ink, as on Apple TV.
    View hudTile(int kind, String label, final Runnable action) {
        FrameLayout t = s.focusTile(32, 1.06f, true);
        View glass = new View(s.ctx);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x26FFFFFF);
        g.setCornerRadius(s.px(32));
        glass.setBackground(g);
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        HudIcon icon = new HudIcon(s, kind);
        if (kind == HUD_SLEEP) icon.setFilled(s.look.nightActive());
        t.addView(icon, s.at(26, 24, 52, 52));
        TextView name = new TextView(s.ctx);
        s.style(name, 24, s.semibold);
        name.setMaxLines(2);
        name.setText(label);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.BOTTOM);
        nlp.leftMargin = s.px(26);
        nlp.bottomMargin = s.px(22);
        nlp.rightMargin = s.px(14);
        t.addView(name, nlp);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    // Control Center, opened from the home screen: the top right button, or Menu on the remote.
    void openControlCenter(final View from) {
        if (hudLayer != null) return;
        final List<int[]> kinds = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        add(kinds, names, actions, HUD_APPS, "Apps", () -> { s.closeLayer(false); s.openDrawer(from); });
        add(kinds, names, actions, HUD_IMAGE, "Wallpaper", () -> s.wall.nextWallpaper());
        add(kinds, names, actions, HUD_SLEEP, "Night Mode", () -> {
            if ("off".equals(s.prefs.getString("night", "off"))) s.prefs.edit().putString("night", "manual").apply();
            s.look.toggleNight();
            refreshNight();
        });
        add(kinds, names, actions, HUD_WIFI, "Network", () -> { s.closeLayer(false); s.settings.openSystem("sys_network", from); });
        add(kinds, names, actions, HUD_REMOTE, "Remotes", () -> { s.closeLayer(false); s.settings.openSystem("sys_remotes", from); });
        add(kinds, names, actions, HUD_SETTINGS, "Settings", () -> { s.closeLayer(false); s.settings.openSettings(from); });
        panel(from, kinds, names, actions);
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
        panel(null, kinds, names, actions);
    }

    // Like Apple TV's Control Center: a glass panel in the top right corner, the time large at its top, the
    // controls two by two under it. It grows out of the corner; the rest of the screen dims behind it.
    void panel(View returnFocus, List<int[]> kinds, List<String> names, List<Runnable> actions) {
        nightIcons.clear();
        FrameLayout layer = new FrameLayout(s.ctx);
        View dim = new View(s.ctx);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0x26000000, 0x99000000}));
        layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        int rows = (kinds.size() + 1) / 2;
        int pw = 600, ph = 250 + rows * 186 + 30, px0 = 1920 - pw - 56;
        FrameLayout panel = new FrameLayout(s.ctx);
        panel.setClipChildren(false);
        GlassView glass = new GlassView(s, 52, 0x40202024).liquid();
        panel.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        TextView time = new TextView(s.ctx);
        s.style(time, 76, s.light);
        time.setText(s.clock.getText());
        panel.addView(time, s.at(42, 36, -2, -2));
        TextView date = new TextView(s.ctx);
        s.style(date, 28, s.displayMedium);
        date.setAlpha(0.75f);
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(L.locale(), "EEEEdMMMM");
        date.setText(new java.text.SimpleDateFormat(pattern, L.locale()).format(new java.util.Date()));
        panel.addView(date, s.at(46, 140, -2, -2));
        GridLayout grid = new GridLayout(s.ctx);
        grid.setColumnCount(2);
        grid.setClipChildren(false);
        View first = null;
        for (int i = 0; i < kinds.size(); i++) {
            View t = hudTile(kinds.get(i)[0], L.t(names.get(i)), actions.get(i));
            if (kinds.get(i)[0] == HUD_SLEEP) {
                FrameLayout f = (FrameLayout) t;
                for (int c = 0; c < f.getChildCount(); c++) if (f.getChildAt(c) instanceof HudIcon) nightIcons.add((HudIcon) f.getChildAt(c));
            }
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = s.px(254);
            lp.height = s.px(170);
            lp.setMargins(s.px(8), s.px(8), s.px(8), s.px(8));
            grid.addView(t, lp);
            if (first == null) first = t;
        }
        panel.addView(grid, s.at(30, 232, pw - 60, -2));
        layer.addView(panel, s.at(px0, 56, pw, ph));
        hudLayer = layer;
        s.openLayer(layer, returnFocus, first);
        // Out of the corner: from a little smaller and higher, pinned at the top right.
        panel.setPivotX(s.px(pw));
        panel.setPivotY(0);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setTranslationY(-s.px(16));
        panel.animate().scaleX(1).scaleY(1).translationY(0).setDuration(340).setInterpolator(s.liftCurve).start();
    }
}
