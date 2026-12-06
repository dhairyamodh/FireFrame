package com.fireframe.home;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.widget.ImageView;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

// FireFrame's own settings: the settings pages, and the screens that type a city or a name.
final class SettingsPages {
    final HomeScreen s;

    SettingsPages(HomeScreen s) { this.s = s; }

    Runnable settingsRefresh; // redraws the open settings screen, if there is one
    final List<Runnable> pageRedraws = new ArrayList<>(); // the settings pages that are open, to redraw together
    String checkStatus, installStatus; // what the Updates rows show after a check or an install; null shows the version

    // ---- FireFrame's own settings ----

    // One row in the settings: OK moves to the next value. values are what's stored, shown what's displayed
    // (English, translated on the way out). A setting with no values is typed in instead: the weather city.
    static class Setting {
        final String key, label, def;
        final String[] values, shown;
        final Setting[] sub; // a row that opens a page of settings of its own

        Setting(String key, String label, String def, String[] values, String[] shown) {
            this.key = key;
            this.label = label;
            this.def = def;
            this.values = values;
            this.shown = shown;
            this.sub = null;
        }

        Setting(String label, Setting[] sub) {
            this.key = null;
            this.label = label;
            this.def = "";
            this.values = null;
            this.shown = null;
            this.sub = sub;
        }
    }

    // A grey CAPS heading over a group of rows, as tvOS 26 Settings has; not a row, never focused.
    static final String HEADER = "\u00a7header";
    static Setting header(String label) { return new Setting(HEADER, label, "", null, null); }

    static final String[] SLIDE_VALUES = {"0", "1", "5", "15", "60"}; // minutes; 0 is off
    static final String[] OFF_ON = {"off", "on"}, OFF_ON_SHOWN = {"Off", "On"}, OFF_ON_SHOWN_REV = {"On", "Off"};
    static final int[] GLASS_TINTS = {0x26FFFFFF, 0x1AFFFFFF, 0x47000000}; // tvOS 26 dock: ~10% white over a light blur // light, normal, dark: smoky glass over the wallpaper
    static final String[] NIGHT_STRENGTHS = {"light", "medium", "strong"};
    static final float[] NIGHT_ALPHAS = {0.28f, 0.42f, 0.58f};

    static final Setting[] WEATHER_SETTINGS = {
        new Setting("weather", "Weather", "off", OFF_ON, OFF_ON_SHOWN),
        header("Location"),
        new Setting("weather_city", "Weather city", "", null, null),
        new Setting("temp", "Temperature", "auto", new String[] {"auto", "c", "f"}, new String[] {"Auto", "°C", "°F"}),
    };
    static final Setting[] BACKGROUND_SETTINGS = {
        new Setting("wall_pick", "Choose wallpaper", "", null, null), // not a value: OK opens the picker
        new Setting("bg_source", "Wallpaper source", "all", new String[] {"all", "builtin", "photos", "wiki", "nasa"},
                new String[] {"All", "Built-in", "My photos", "Wikimedia daily", "NASA daily"}),
        new Setting("slide", "Slideshow", "0", SLIDE_VALUES, new String[] {"Off", "1 min", "5 min", "15 min", "1 hour"}),
    };
    static final Setting[] SAVER_SETTINGS = {
        new Setting("saver_pics", "Pictures", "all", new String[] {"all", "Nature", "Space", "Aurora", "Earth"},
                new String[] {"All", "Nature", "Space", "Aurora and Night", "Earth"}),
        new Setting("saver_every", "Change every", "40", new String[] {"20", "40", "60", "180"}, new String[] {"20 sec", "40 sec", "1 min", "3 min"}),
        new Setting("saver_clock", "Clock", "on", new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        new Setting("saver_after", "Start after", "10", new String[] {"5", "10", "15", "30"}, new String[] {"5 min", "10 min", "15 min", "30 min"}),
        new Setting("saver_preview", "Preview", "", null, null), // not a value: OK shows it
    };
    static final Setting[] NIGHT_SETTINGS = {
        new Setting("night", "Night mode", "off", new String[] {"off", "manual", "schedule"}, new String[] {"Off", "Manual", "Schedule"}),
        header("Appearance"),
        new Setting("night_strength", "Night strength", "medium", NIGHT_STRENGTHS, new String[] {"Light", "Medium", "Strong"}),
        new Setting("night_all", "Also in other apps (Beta)", "off", OFF_ON, OFF_ON_SHOWN),
        header("Schedule"),
        new Setting("night_from", "Night from", "22", new String[] {"20", "21", "22", "23"}, new String[] {"20:00", "21:00", "22:00", "23:00"}),
        new Setting("night_until", "Night until", "6", new String[] {"5", "6", "7", "8"}, new String[] {"5:00", "6:00", "7:00", "8:00"}),
    };
    static final Setting[] DOCK_SETTINGS = {
        new Setting("dock_size", "Onscreen item size", "normal", new String[] {"normal", "large"}, new String[] {"Default", "Large"}),
        new Setting("dock_fit", "Dynamic dock", "off", OFF_ON, OFF_ON_SHOWN),
        new Setting("labels", "Labels", "never", new String[] {"always", "focus", "never"}, new String[] {"Always", "Only when selected", "Never"}),
        new Setting("drawer_labels", "App names in the drawer", "on", new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        header("Look"),
        new Setting("glass", "Glass", "normal", new String[] {"light", "normal", "dark"}, new String[] {"Light", "Normal", "Dark"}),
        new Setting("recent", "Recently used apps", "on", new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        new Setting("hidden_apps_open", "Hidden apps", "", null, null), // not a value: OK opens the list (openSettingsPage)
    };
    static final Setting[] UPDATE_SETTINGS = {
        new Setting("update_now", "Check for updates", "", null, null), // not a value: OK checks now, the row shows the result
        new Setting("update_check", "Automatic update check", "daily", new String[] {"daily", "off"}, OFF_ON_SHOWN_REV),
        new Setting("update_install", "Install update", "", null, null), // shown only while a newer release is known (openSettingsPage)
    };
    // The launcher's own settings, one page down from the top, like an app's page in Apple TV's Settings.
    static final Setting[] HOME_SETTINGS = {
        header("General"),
        new Setting("lang", "Language", "auto", new String[] {"auto", "en", "de"}, new String[] {"Auto", "English", "Deutsch"}),
        header("Clock and Weather"),
        new Setting("clock", "Clock", "auto", new String[] {"auto", "12", "24"}, new String[] {"Auto", "12-hour", "24-hour"}),
        new Setting("clock_size", "Clock size", "normal", new String[] {"small", "normal", "large"}, new String[] {"Small", "Normal", "Large"}),
        new Setting("date", "Date", "on", OFF_ON, OFF_ON_SHOWN),
        new Setting("Weather", WEATHER_SETTINGS),
        header("Appearance"),
        new Setting("Background", BACKGROUND_SETTINGS),
        new Setting("Screensaver", SAVER_SETTINGS),
        new Setting("Night mode", NIGHT_SETTINGS),
        new Setting("Dock and apps", DOCK_SETTINGS),
        header("System"),
        new Setting("amazon_block", "Block Amazon home screen", "on", new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        new Setting("Updates", UPDATE_SETTINGS),
        new Setting("hud", "Quick menu (Beta)", QuickMenu.HUD_DEFAULT, new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        new Setting("sounds", "Navigation sounds", "on", new String[] {"on", "off"}, OFF_ON_SHOWN_REV),
        new Setting("welcome_open", "Setup guide", "", null, null), // not a value: OK opens the guide (Welcome)
    };

    // The top of Settings, laid out like Apple TV's. "sys_" rows open Fire OS's own screens (or this app's About).
    static final Setting[] SETTINGS = {
        new Setting("sys_about", "About", "", null, null),
        new Setting("Home Screen", HOME_SETTINGS),
        header("Fire TV"),
        new Setting("sys_network", "Network", "", null, null),
        new Setting("sys_video", "Video and Audio", "", null, null),
        new Setting("sys_remotes", "Remotes and Devices", "", null, null),
        new Setting("sys_apps", "Apps", "", null, null),
        new Setting("sys_device", "System", "", null, null),
        new Setting("sys_all", "All Fire TV Settings", "", null, null),
    };

    static final String AMAZON_SETTINGS = "com.amazon.tv.settings.v2";

    // Fire OS's own screen for a "sys_" row. The ones Amazon locks to its launcher open its main settings instead.
    void openSystem(String key, View anchor) {
        if ("sys_about".equals(key)) {
            openAbout(anchor);
            return;
        }
        String cls = null;
        if ("sys_network".equals(key)) cls = ".tv.network.NetworkActivity";
        else if ("sys_remotes".equals(key)) cls = ".tv.controllers_bluetooth_devices.ControllersAndBluetoothActivity";
        else if ("sys_apps".equals(key)) cls = ".tv.applications.ApplicationsActivity";
        else if ("sys_device".equals(key)) cls = ".tv.device.DeviceActivity";
        else if ("sys_sound".equals(key)) cls = ".tv.display_sounds.DisplayAndSoundsActivity";
        HomeService.pause(true);
        if (cls != null && s.start(new Intent().setClassName(AMAZON_SETTINGS, AMAZON_SETTINGS + cls))) return;
        s.openTvSettings();
    }

    static String sysProp(String name) {
        try {
            Object v = Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, name);
            return v == null ? "" : v.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String modelName() {
        String m = Build.MODEL;
        if ("AFTSSS".equals(m)) return "Fire TV Stick (3rd Gen)";
        if ("AFTSS".equals(m)) return "Fire TV Stick Lite";
        return m;
    }

    static String ipAddress() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {
            // no network
        }
        return L.t("Not connected");
    }

    static String gb(long bytes) {
        return String.format(java.util.Locale.US, "%.1f GB", bytes / 1e9);
    }

    // About: what this TV is, in this app's own look.
    void openAbout(View anchor) {
        String name = Settings.Global.getString(s.ctx.getContentResolver(), "device_name");
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        ((ActivityManager) s.ctx.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mem);
        String os = sysProp("ro.build.version.name");
        String[][] rows = {
            {"Name", name == null || name.isEmpty() ? modelName() : name},
            {"Model", modelName() + (modelName().equals(Build.MODEL) ? "" : "  ·  " + Build.MODEL)},
            {"Software", os.isEmpty() ? Build.DISPLAY : os},
            {"Android", Build.VERSION.RELEASE},
            {"Resolution", s.screenW + " × " + s.screenH},
            {"IP Address", ipAddress()},
            {"Storage", String.format(L.t("%s free of %s"), gb(fs.getAvailableBytes()), gb(fs.getTotalBytes()))},
            {"Memory", gb(mem.totalMem)},
            {"Home Screen", currentVersion()},
        };
        FrameLayout layer = pageLayer(L.t("About"));
        LinearLayout list = new LinearLayout(s.ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        View first = null;
        for (String[] r : rows) {
            FrameLayout row = row(L.t(r[0]), r[1]);
            list.addView(row, rowParams());
            if (first == null) first = row;
        }
        addList(layer, list);
        s.openLayer(layer, anchor, first);
    }

    // A page of Settings: dark glass, the title centred at the top, a large icon on the left, the list on the right.
    FrameLayout pageLayer(String titleText) {
        FrameLayout layer = new FrameLayout(s.ctx);
        s.pages.add(layer);
        layer.addView(new GlassView(s, 0, 0x9E0C0D12), new FrameLayout.LayoutParams(-1, -1)); // tvOS 26 Settings: a deep, faintly cool smoke over the blurred wallpaper
        TextView title = new TextView(s.ctx);
        s.style(title, 57, s.display); // Title 2, in the soft grey tvOS 26 uses for page titles
        title.setAlpha(0.5f);
        title.setGravity(Gravity.CENTER);
        title.setText(titleText);
        title.setTag("title");
        layer.addView(title, s.at(0, 54, 1920, -2));
        View icon = new Tv.SettingsIcon(s.ctx);
        icon.setElevation(s.px(24));
        icon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() * 0.225f);
            }
        });
        icon.setTag("still"); // the same picture on every page: it stays put as pages slide
        layer.addView(icon, s.at(255, 237, 540, 540)); // as large as tvOS 26's device picture
        return layer;
    }

    FrameLayout row(String labelText, String valueText) {
        // tvOS 26: every row is a pill of faint glass; the focused one turns white and grows a little.
        FrameLayout row = s.focusTile(33, 1.02f, true);
        View glass = new View(s.ctx);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0x1CFFFFFF);
        g.setCornerRadius(s.px(33));
        glass.setBackground(g);
        row.addView(glass, new FrameLayout.LayoutParams(-1, -1));
        TextView label = new TextView(s.ctx), value = new TextView(s.ctx);
        s.style(label, 34, s.medium);
        s.style(value, 34, s.medium);
        value.setAlpha(0.5f);
        label.setPadding(s.px(30), 0, 0, 0);
        value.setPadding(0, 0, s.px(30), 0);
        label.setText(labelText);
        valueText(value, valueText);
        row.addView(label, new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.CENTER_VERTICAL));
        row.addView(value, new FrameLayout.LayoutParams(-2, -2, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        return row;
    }

    // A row's value; a chevron is drawn larger and thinner, in grey, as tvOS does.
    void valueText(TextView value, String text) {
        value.setText(text);
        boolean chevron = "›".equals(text);
        value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, s.px(chevron ? 50 : 34));
        value.setTypeface(chevron ? android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL) : s.medium);
        value.setTranslationY(chevron ? -s.px(3) : 0);
        value.setAlpha(chevron ? 0.4f : 0.5f);
    }

    LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s.px(778), s.px(66));
        lp.bottomMargin = s.px(14);
        return lp;
    }

    void addList(FrameLayout layer, LinearLayout list) {
        ScrollView sv = new ScrollView(s.ctx);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        list.setClipChildren(false);
        // Only as wide as the list (plus room for a focused row to grow): it moves as one texture when pages
        // slide, and a full-width one cost the Fire TV Stick more than half its frames.
        sv.setPadding(s.px(20), s.px(30), s.px(20), s.px(120));
        sv.addView(list);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(s.px(778 + 40), -1);
        slp.leftMargin = s.px(1060 - 20);
        slp.topMargin = s.px(160);
        layer.addView(sv, slp);
    }

    String settingValue(Setting st) {
        if (st.sub != null) return "›";
        if (st.key != null && st.key.startsWith("sys_")) return "sys_about".equals(st.key) ? modelName() : "›";
        if ("hidden_apps_open".equals(st.key)) {
            int n = s.hiddenMap().size();
            return n == 0 ? "›" : String.valueOf(n);
        }
        if ("welcome_open".equals(st.key) || "wall_pick".equals(st.key) || "saver_preview".equals(st.key)) return "›";
        if ("update_now".equals(st.key)) return checkStatus != null ? checkStatus : currentVersion();
        if ("update_install".equals(st.key)) return installStatus != null ? installStatus : Updater.available(s.ctx);
        if (st.values == null) {
            String c = s.prefs.getString(st.key, st.def);
            return c.isEmpty() ? L.t("Not set") : c;
        }
        int i = Arrays.asList(st.values).indexOf(s.prefs.getString(st.key, st.def));
        return L.t(st.shown[Math.max(i, 0)]);
    }

    // Moves a setting to its next value and applies it.
    // The options of one setting, the current one ticked; OK picks it and goes back, as on tvOS 26.
    void openChoices(final Setting st, View anchor) {
        FrameLayout layer = pageLayer(L.t(st.label));
        LinearLayout list = new LinearLayout(s.ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        String now = s.prefs.getString(st.key, st.def);
        View current = null;
        for (int i = 0; i < st.values.length; i++) {
            final String val = st.values[i];
            boolean on = val.equals(now);
            FrameLayout row = row(L.t(st.shown[i]), on ? "\u2713" : "");
            if (on) {
                current = row;
                ((TextView) row.getChildAt(2)).setAlpha(1f);
            }
            row.setOnClickListener(v -> {
                set(st, val);
                s.closeLayer();
                for (Runnable r : pageRedraws) r.run();
            });
            list.addView(row, rowParams());
            if (current == null && i == 0) current = row;
        }
        addList(layer, list);
        s.openLayer(layer, anchor, current);
    }

    void cycle(Setting st) {
        int i = Arrays.asList(st.values).indexOf(s.prefs.getString(st.key, st.def));
        set(st, st.values[(i + 1) % st.values.length]);
    }

    // The setting named key, also inside the sub pages; null if there is none.
    static Setting find(String key) {
        return find(SETTINGS, key);
    }

    private static Setting find(Setting[] rows, String key) {
        for (Setting st : rows) {
            if (key.equals(st.key)) return st;
            Setting in = st.sub == null ? null : find(st.sub, key);
            if (in != null) return in;
        }
        return null;
    }

    // Stores a value and applies it.
    void set(Setting st, String next) {
        s.prefs.edit().putString(st.key, next).apply();
        if (st.key.equals("lang")) { L.lang = next; s.buildDock(); } // folder names and labels come out in the new language
        if (st.key.equals("slide")) s.prefs.edit().putLong("slide_at", System.currentTimeMillis()).apply();
        if (st.key.equals("weather") || st.key.equals("temp")) s.prefs.edit().putLong("weather_at", 0).apply(); // fetch again now
        s.look.applyGlass();
        if (st.key.equals("dock_size") || st.key.equals("dock_fit") || st.key.equals("labels")) s.buildDock();
        if (st.key.equals("clock_size")) s.look.applyClockSize();
        if (st.key.startsWith("night")) {
            s.prefs.edit().remove("night_ov").apply(); // a change of the setting overrides the moon button
            s.look.applyNight();
            // The overlay's copy drives the veil over other apps; without this it would only hear of the change on its next minute.
            if (HomeService.running != null && HomeService.running.overlay != null) HomeService.running.overlay.look.applyNight();
        }
        if (st.key.equals("bg_source")) s.wall.newSource();
        if (st.key.equals("saver_after")) {
            // The screensaver starts when Fire OS's own timeout runs out; changing it needs "modify system settings",
            // granted once with adb (appops set com.fireframe.home WRITE_SETTINGS allow).
            try {
                android.provider.Settings.System.putInt(s.ctx.getContentResolver(), android.provider.Settings.System.SCREEN_OFF_TIMEOUT,
                        Integer.parseInt(next) * 60000);
            } catch (Exception e) {
                s.showCaption(L.t("FireFrame may not change the screensaver time. Allow it once with adb: appops set com.fireframe.home WRITE_SETTINGS allow"));
            }
        }
        s.tick.run();
    }

    void openSettings(View anchor) {
        openSettingsPage(L.t("Settings"), SETTINGS, anchor, true);
    }

    String currentVersion() {
        try { return s.pm.getPackageInfo(s.ctx.getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    // One page of settings: a list of rows. Some rows open a page of their own.
    void openSettingsPage(String titleText, final Setting[] rows, View anchor, boolean top) {
        FrameLayout layer = pageLayer("");
        final TextView title = (TextView) layer.findViewWithTag("title");

        final List<Runnable> redraw = new ArrayList<>();
        final String titleKey = titleText;
        redraw.add(() -> title.setText(top ? L.t("Settings") : L.t(titleKey)));
        LinearLayout list = new LinearLayout(s.ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        View first = null;
        boolean firstHeader = true;
        for (final Setting st : rows) {
            if (HEADER.equals(st.key)) {
                final TextView h = new TextView(s.ctx);
                s.style(h, 24, s.semibold);
                h.setAlpha(0.45f);
                h.setLetterSpacing(0.05f);
                h.setPadding(s.px(30), 0, 0, 0);
                redraw.add(() -> h.setText(L.t(st.label).toUpperCase(L.locale())));
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-2, -2);
                hlp.topMargin = s.px(firstHeader && first == null ? 0 : 26);
                hlp.bottomMargin = s.px(12);
                firstHeader = false;
                list.addView(h, hlp);
                continue;
            }
            final FrameLayout row = row("", "");
            final TextView label = (TextView) row.getChildAt(1), value = (TextView) row.getChildAt(2); // 0 is the glass
            redraw.add(() -> {
                label.setText(L.t(st.label));
                valueText(value, settingValue(st));
                // Shown as soon as a check finds a newer release, not only on the next open of this page.
                if ("update_install".equals(st.key)) row.setVisibility(Updater.available(s.ctx) == null ? View.GONE : View.VISIBLE);
            });
            row.setOnClickListener(v -> {
                if (st.sub != null) {
                    openSettingsPage(st.label, st.sub, v, false);
                } else if (st.key != null && st.key.startsWith("sys_")) {
                    openSystem(st.key, v);
                } else if ("hidden_apps_open".equals(st.key)) {
                    s.openHidden(v);
                } else if ("wall_pick".equals(st.key)) {
                    s.picker.open(v);
                } else if ("saver_preview".equals(st.key)) {
                    s.ctx.startActivity(new android.content.Intent(s.ctx, DreamPreview.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                } else if ("welcome_open".equals(st.key)) {
                    s.welcome.start();
                } else if ("update_now".equals(st.key)) {
                    checkStatus = L.t("Checking…");
                    settingsRefresh.run();
                    Updater.checkNow(s.ctx, (state, version) -> {
                        checkStatus = state == Updater.FAILED ? L.t("Check failed")
                                : state == Updater.AVAILABLE ? String.format(L.t("Update available: %s"), version) : L.t("Up to date");
                        settingsRefresh.run();
                    });
                } else if ("update_install".equals(st.key)) {
                    installStatus = L.t("Downloading…");
                    settingsRefresh.run();
                    Updater.install(s.ctx, () -> {
                        installStatus = L.t("Confirm on the TV");
                        settingsRefresh.run();
                    }, () -> {
                        installStatus = L.t("Couldn't download");
                        settingsRefresh.run();
                    });
                } else if (st.values == null) {
                    openCityEntry(v);
                } else if (st.values.length > 2) {
                    openChoices(st, v); // tvOS: a choice of several opens its own list with a checkmark
                } else {
                    cycle(st); // ...while On/Off flips in place
                    for (Runnable r : pageRedraws) r.run();
                }
            });
            list.addView(row, rowParams());
            if (first == null) first = row;
        }
        Runnable all = () -> { for (Runnable r : redraw) r.run(); };
        pageRedraws.add(all);
        all.run();
        settingsRefresh = () -> { for (Runnable r : pageRedraws) r.run(); };

        addList(layer, list);
        s.openLayer(layer, anchor, first);
    }


    interface Done { void done(String name); }

    // Looks a city up and keeps it for the weather. "" or "off" clears it. done gets the name found,
    // "" when cleared, or null if there was no such city or no connection.
    void setCity(final String city, final Done done) {
        if (city.isEmpty() || city.equalsIgnoreCase("off")) {
            s.prefs.edit().remove("weather_city").remove("weather_lat").remove("weather_lon").putLong("weather_at", 0).apply();
            s.look.updateDateLine();
            if (done != null) done.done("");
            return;
        }
        new Thread(() -> {
            String[] found = null;
            try { found = Weather.lookup(city); } catch (Exception e) { /* offline: found stays null */ }
            final String[] r = found;
            s.post(() -> {
                if (r != null) {
                    // Picking a city is a clear sign you want the weather, so it turns on.
                    s.prefs.edit().putString("weather_city", r[0]).putString("weather_lat", r[1])
                            .putString("weather_lon", r[2]).putString("weather", "on").putLong("weather_at", 0).apply();
                    Weather.tried = 0;
                    s.tick.run();
                }
                if (done != null) done.done(r == null ? null : r[0]);
            });
        }).start();
    }

    interface Entry { void submit(String text, TextView status, Runnable close); }

    void openCityEntry(View returnFocus) {
        openTextEntry(returnFocus, L.t("Weather city"), s.prefs.getString("weather_city", ""), (text, status, close) -> {
            status.setText(L.t("Looking up…"));
            setCity(text, name -> {
                if (name == null) status.setText(L.t("Couldn't find that city. Check the Wi-Fi and the spelling."));
                else close.run();
            });
        });
    }

    // A screen with a text box. Typing needs the keyboard, which only the app can show: not the overlay in
    // the 5 seconds after Home. entry gets the text on OK; it calls close when it's done.
    void openTextEntry(View returnFocus, String titleText, String initial, final Entry entry) {
        if (!(s.ctx instanceof Activity)) {
            Toast.makeText(s.ctx, L.t("Open FireFrame from the app list to type text."), Toast.LENGTH_LONG).show();
            return;
        }
        final FrameLayout layer = new FrameLayout(s.ctx);
        layer.addView(new GlassView(s, 0, 0xCC000000), new FrameLayout.LayoutParams(-1, -1));
        TextView title = new TextView(s.ctx);
        s.style(title, 48, s.semibold);
        title.setText(titleText);
        layer.addView(title, s.at(140, 64, -2, -2));

        final EditText input = new EditText(s.ctx);
        s.style(input, 40, s.medium);
        input.setSingleLine(true);
        input.setHint(L.t("Type a name and press OK"));
        input.setHintTextColor(0x80FFFFFF);
        input.setText(initial);
        input.setSelection(input.length());
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setPadding(s.px(28), s.px(18), s.px(28), s.px(18));
        GradientDrawable box = new GradientDrawable();
        box.setColor(0x33FFFFFF);
        box.setCornerRadius(s.px(24));
        input.setBackground(box);
        layer.addView(input, s.at(140, 190, 1100, 100));

        final TextView status = new TextView(s.ctx);
        s.style(status, 26, s.medium);
        status.setAlpha(0.75f);
        layer.addView(status, s.at(144, 312, -2, -2));

        final Runnable close = () -> {
            if (!s.layers.isEmpty() && s.layers.get(s.layers.size() - 1) == layer) {
                ((InputMethodManager) s.ctx.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(s.getWindowToken(), 0);
                s.closeLayer();
            }
            if (settingsRefresh != null) settingsRefresh.run();
        };
        input.setOnEditorActionListener((view, action, ev) -> {
            entry.submit(input.getText().toString().trim(), status, close);
            return true;
        });
        s.openLayer(layer, returnFocus, input);
    }
}
