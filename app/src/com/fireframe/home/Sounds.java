package com.fireframe.home;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Random;

// Soft, quiet navigation sounds in the spirit of Apple TV (made here, not Apple's own files): a light tick as the focus moves, a rounder knock on OK
// and a lower one on Back. They are synthesised here on first use, so the app ships no sound files.
// Fire OS's own click is switched off on every tile (setSoundEffectsEnabled(false)) so the two never double up.
final class Sounds {
    private Sounds() {}

    static final int RATE = 44100;
    static SoundPool pool;
    static int move, select, back, limit;
    static long lastMove;

    static boolean on(Context c) {
        return !"off".equals(c.getSharedPreferences("fireframe", Context.MODE_PRIVATE).getString("sounds", "on"));
    }

    static void init(Context c) {
        if (pool != null) return;
        try {
            pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            File dir = c.getCacheDir();
            move = pool.load(wav(dir, "nav_move2", synth(26, 1500, 1200, 3.5, 0.16, 0.04)), 1);
            select = pool.load(wav(dir, "nav_select2", synth(55, 760, 560, 10, 0.24, 0.03)), 1);
            back = pool.load(wav(dir, "nav_back2", synth(60, 560, 420, 11, 0.22, 0.03)), 1);
            limit = pool.load(wav(dir, "nav_limit2", synth(55, 280, 220, 12, 0.24, 0.02)), 1); // the dull "bonk" at the end of a row
        } catch (Exception e) {
            pool = null; // no sound is better than a crash
        }
    }

    static void move(Context c) { move(c, 0.5f); }

    // As on Apple TV, the tick comes from where the focus landed: panned left or right with the item.
    static void move(Context c, float x) {
        long now = SystemClock.uptimeMillis();
        boolean fast = now - lastMove < 140; // held arrow: quieter, as tvOS does during fast movement
        if (now - lastMove < 45) return; // ...but never a buzz
        lastMove = now;
        float v = fast ? 0.2f : 0.32f, pan = Math.max(0f, Math.min(1f, x));
        play(c, move, v * Math.min(1f, 2f * (1f - pan)), v * Math.min(1f, 2f * pan));
    }

    static void limit(Context c) {
        long now = SystemClock.uptimeMillis();
        if (now - lastMove < 120) return;
        lastMove = now;
        play(c, limit, 0.4f);
    }

    static void select(Context c) { play(c, select, 0.45f); }

    static void back(Context c) { play(c, back, 0.4f); }

    static void play(Context c, int id, float volume) { play(c, id, volume, volume); }

    static void play(Context c, int id, float left, float right) {
        if (!on(c)) return;
        init(c);
        if (pool != null && id != 0) pool.play(id, left, right, 1, 0, 1f);
    }

    // A short tone that glides from f0 to f1 and dies away with time constant tau, with a breath of noise
    // at the very start for the "touch" of it.
    static short[] synth(int ms, double f0, double f1, double tauMs, double amp, double noise) {
        int n = RATE * ms / 1000;
        short[] out = new short[n];
        Random r = new Random(7);
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double tMs = i * 1000.0 / RATE;
            double f = f0 + (f1 - f0) * (tMs / ms);
            phase += 2 * Math.PI * f / RATE;
            double env = Math.exp(-tMs / tauMs) * Math.min(1.0, tMs / 1.2);
            double v = Math.sin(phase) * 0.95 + Math.sin(2 * phase) * 0.05
                    + (r.nextDouble() * 2 - 1) * noise * Math.exp(-tMs / 1.8);
            out[i] = (short) Math.max(-32767, Math.min(32767, v * env * amp * 32767));
        }
        return out;
    }

    static String wav(File dir, String name, short[] pcm) throws Exception {
        File f = new File(dir, name + ".wav");
        int bytes = pcm.length * 2;
        try (OutputStream o = new FileOutputStream(f)) {
            byte[] h = new byte[44];
            put(h, 0, "RIFF");
            le32(h, 4, 36 + bytes);
            put(h, 8, "WAVEfmt ");
            le32(h, 16, 16);
            le16(h, 20, 1); // PCM
            le16(h, 22, 1); // mono
            le32(h, 24, RATE);
            le32(h, 28, RATE * 2);
            le16(h, 32, 2);
            le16(h, 34, 16);
            put(h, 36, "data");
            le32(h, 40, bytes);
            o.write(h);
            byte[] d = new byte[bytes];
            for (int i = 0; i < pcm.length; i++) {
                d[i * 2] = (byte) pcm[i];
                d[i * 2 + 1] = (byte) (pcm[i] >> 8);
            }
            o.write(d);
        }
        return f.getAbsolutePath();
    }

    static void put(byte[] b, int at, String s) {
        for (int i = 0; i < s.length(); i++) b[at + i] = (byte) s.charAt(i);
    }

    static void le16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    static void le32(byte[] b, int at, int v) {
        le16(b, at, v);
        le16(b, at + 2, v >> 16);
    }
}
