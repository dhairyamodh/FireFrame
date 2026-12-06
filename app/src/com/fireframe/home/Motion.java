package com.fireframe.home;

import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

// tvOS 26 motion, measured frame by frame from a screen recording at 60 fps (see the motion spec in the repo's
// research notes). Springs are given as Android's stiffness and damping ratio, played over a fixed time.
final class Motion {
    private Motion() {}

    // Icon gains focus: a quick spring that overshoots 7-9 %, peaks at ~125 ms and settles by ~200 ms.
    static final int FOCUS_MS = 300;
    static final Interpolator FOCUS = spring(1100, 0.65f, FOCUS_MS);
    // Icon loses focus: critically damped, no bounce, ~260 ms.
    static final int UNFOCUS_MS = 280;
    static final Interpolator UNFOCUS = spring(600, 1f, UNFOCUS_MS);
    // A label fades in under the focused icon; the old one goes in a single frame.
    static final int LABEL_MS = 110;
    // App open: the window grows from the icon to full screen, no bounce. Close is a plain dissolve.
    static final int OPEN_MS = 350, CLOSE_MS = 480; // tvOS measures ~550, but on a Fire TV the app itself starts later: quicker feels closer
    static final Interpolator OPEN = new PathInterpolator(0.25f, 0.4f, 0.1f, 1f);
    // Dock to grid and back, and one grid row.
    static final int SCROLL_MS = 700, ROW_MS = 600;
    static final Interpolator SCROLL = new PathInterpolator(0.25f, 0.45f, 0.1f, 1f);
    static final Interpolator ROW = new PathInterpolator(0.2f, 0.65f, 0.2f, 1f);
    // Control Center grows out of its button; tabs slide 29 px.
    static final int CC_OPEN_MS = 300, CC_TAB_MS = 330, CC_CLOSE_MS = 240, CC_UNFOCUS_MS = 350;
    static final Interpolator CC_CLOSE = new PathInterpolator(0.3f, 0f, 0.2f, 1f); // Back: the opening, reversed and quicker
    static final Interpolator CC_OPEN = spring(600, 1.15f, CC_OPEN_MS); // stiffer and shorter than measured: 425 ms felt slow on the TV
    static final Interpolator DECEL = new PathInterpolator(0.35f, 0.2f, 0.3f, 1f);
    // Settings: a new page slides in from the right, the old one slides left and fades.
    static final int PUSH_IN_MS = 450, PUSH_OUT_MS = 135, ROW_UNFOCUS_MS = 80;
    // Back: the page that leaves fades a little slower than on the way in. At 135 ms a full page of pictures (the
    // wallpaper picker) seemed to vanish rather than fade.
    static final int POP_OUT_MS = 240;
    static final Interpolator PUSH = spring(210, 1.15f, PUSH_IN_MS);

    // A damped spring from 0 to 1 (mass 1), sampled over durationMs. A spring cut off at durationMs hasn't quite arrived (PUSH stood at 96.6%): the last frame then jumped the
    // rest of the way, ~4 px, and the page seemed to catch at the end. Scaled so it lands exactly on 1.
    static Interpolator spring(final float stiffness, final float damping, final int durationMs) {
        final double end = raw(stiffness, damping, durationMs, 1f);
        final double k = Math.abs(end) < 1e-3 ? 1 : 1 / end;
        return t -> t >= 1f ? 1f : (float) (raw(stiffness, damping, durationMs, t) * k);
    }

    static double raw(float stiffness, float damping, int durationMs, float t) {
        final double w = Math.sqrt(stiffness), z = damping;
        double s = t * durationMs / 1000.0;
        if (z < 1) {
            double wd = w * Math.sqrt(1 - z * z);
            return 1 - Math.exp(-z * w * s) * (Math.cos(wd * s) + z * w / wd * Math.sin(wd * s));
        }
        if (z == 1) return 1 - (1 + w * s) * Math.exp(-w * s);
        double r1 = -w * (z - Math.sqrt(z * z - 1)), r2 = -w * (z + Math.sqrt(z * z - 1));
        double c2 = r1 / (r2 - r1), c1 = -1 - c2; // x(0)=0, x'(0)=0
        return 1 + c1 * Math.exp(r1 * s) + c2 * Math.exp(r2 * s);
    }
}
