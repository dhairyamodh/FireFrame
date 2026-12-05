package com.fireframe.home;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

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
    ViewGroup hudLayer;

    // A Control Center button: a rounded glass square with an icon and a name; focused, it turns white.
    View hudTile(int kind, String label, final int which) {
        FrameLayout t = s.focusTile(30, 1.06f, true);
        View glass = new View(s.ctx);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x2EFFFFFF);
        g.setCornerRadius(s.px(30));
        glass.setBackground(g);
        t.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        t.addView(new HudIcon(s, kind), s.at(28, 26, 56, 56));
        TextView name = new TextView(s.ctx);
        s.style(name, 24, s.semibold);
        name.setMaxLines(2);
        name.setText(label);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.BOTTOM);
        nlp.leftMargin = s.px(28);
        nlp.bottomMargin = s.px(22);
        nlp.rightMargin = s.px(16);
        t.addView(name, nlp);
        t.setOnClickListener(v -> {
            hudLayer = null; // chosen, not just closed
            s.closeLayer();
            if (s.ctx instanceof HomeService) HomeService.hudClosed(which);
        });
        return t;
    }

    // Like Apple TV's Control Center: a glass panel down the right of the screen, the time at its top and the
    // controls under it, two by two. The rest of the screen dims behind it.
    void openHud() {
        if (hudLayer != null) return;
        FrameLayout layer = new FrameLayout(s.ctx);
        View dim = new View(s.ctx);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0x33000000, 0xAA000000}));
        layer.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        int pw = 600, px0 = 1920 - pw - 56;
        GlassView panel = new GlassView(s, 48, 0x8C1C1C1E);
        layer.addView(panel, s.at(px0, 56, pw, 1080 - 112));
        TextView time = new TextView(s.ctx);
        s.style(time, 64, s.semibold);
        time.setText(s.clock.getText());
        layer.addView(time, s.at(px0 + 44, 96, -2, -2));
        TextView date = new TextView(s.ctx);
        s.style(date, 26, s.medium);
        date.setAlpha(0.7f);
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(L.locale(), "EEEEdMMMM");
        date.setText(new java.text.SimpleDateFormat(pattern, L.locale()).format(new java.util.Date()));
        layer.addView(date, s.at(px0 + 46, 180, -2, -2));

        int[] kinds = {HUD_PROFILE, HUD_APPS, HUD_SLEEP, HUD_MIRROR, HUD_SETTINGS};
        String[] labels = {"Profiles", "Apps", "Sleep", "Mirror display", "Settings"};
        boolean sleep = android.os.Build.VERSION.SDK_INT >= 28; // the sleep action comes with Android 9
        GridLayout grid = new GridLayout(s.ctx);
        grid.setColumnCount(2);
        grid.setClipChildren(false);
        View first = null;
        for (int i = 0; i < kinds.length; i++) {
            if (kinds[i] == HUD_SLEEP && !sleep) continue;
            View t = hudTile(kinds[i], L.t(labels[i]), kinds[i]);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = s.px(244);
            lp.height = s.px(170);
            lp.setMargins(s.px(8), s.px(8), s.px(8), s.px(8));
            grid.addView(t, lp);
            if (first == null) first = t;
        }
        layer.addView(grid, s.at(px0 + 36, 260, pw - 72, -2));
        hudLayer = layer;
        s.openLayer(layer, null, first);
    }
}
