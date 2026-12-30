// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.hearing;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * The engine of the app on a computer, through the same door (its name must stay that of the app's class): the same
 * library, the same settings, and speech cut where ai/EarPlan.kt cuts it. Used by words.py.
 *
 * Hearing LIBRARY MODEL LANGUAGE FILE... : each file is raw sound, one channel, 16 000 samples of 16 bits a second.
 */
public class Hearing {
    native long open(String p);
    native String listen(long h, float[] s, String l, int t);
    native void close(long h);

    static final int STEP = 320, MOST = 1400, PAUSE = 50, EDGE = 10, WORD = 5;

    static List<int[]> pieces(float[] v) {
        List<int[]> out = new ArrayList<>();
        float[] o = v.clone(); Arrays.sort(o);
        float noise = o[o.length / 10], loud = o[Math.min(o.length * 95 / 100, o.length - 1)];
        float voice = Math.max(Math.max(Math.min(noise * 2.2f, loud * 0.35f), loud * 0.07f), 80f);
        int from = -1, last = -1, count = 0;
        for (int i = 0; i <= v.length; i++) {
            if (i == v.length || v[i] > voice && from >= 0 && i - last > PAUSE) {
                if (from >= 0 && count >= WORD) {
                    int a = Math.max(from - EDGE, out.isEmpty() ? 0 : out.get(out.size() - 1)[1] + 1), z = Math.min(last + EDGE, v.length - 1);
                    while (z - a + 1 > MOST) {
                        int at = a + MOST * 2 / 3;
                        for (int k = at; k < a + MOST; k++) if (v[k] < v[at]) at = k;
                        out.add(new int[] {a, at}); a = at + 1;
                    }
                    out.add(new int[] {a, z});
                }
                from = -1; count = 0;
            }
            if (i < v.length && v[i] > voice) { if (from < 0) from = i; last = i; count++; }
        }
        return out;
    }

    public static void main(String[] a) throws Exception {
        System.load(new File(a[0]).getAbsolutePath());
        Hearing x = new Hearing();
        long h = x.open(a[1]);
        if (h == 0) throw new IllegalStateException("no model");
        PrintStream say = new PrintStream(System.out, true, "UTF-8");
        for (int f = 3; f < a.length; f++) {
            byte[] b = Files.readAllBytes(Path.of(a[f]));
            float[] s = new float[b.length / 2];
            for (int i = 0; i < s.length; i++) s[i] = (short) (b[2 * i] & 255 | b[2 * i + 1] << 8);
            float[] v = new float[s.length / STEP];
            for (int i = 0; i < v.length; i++) { double q = 0; for (int k = 0; k < STEP; k++) q += s[i * STEP + k] * s[i * STEP + k]; v[i] = (float) Math.sqrt(q / STEP); }
            long t = System.nanoTime();
            StringBuilder out = new StringBuilder();
            for (int[] p : pieces(v)) {
                int n = (p[1] - p[0] + 1) * STEP;
                float[] w = new float[Math.max(n, 17600)];
                for (int i = 0; i < n; i++) w[i] = s[p[0] * STEP + i] / 32768f;
                String r = x.listen(h, w, a[2], Runtime.getRuntime().availableProcessors());
                if (r != null) for (String l : r.split("\n")) { String[] c = l.split("\t", 5); if (c.length == 5) out.append(' ').append(c[4].trim()); }
            }
            say.println(a[f] + "\t" + (System.nanoTime() - t) / 1_000_000 + "\t" + s.length / 16 + "\t" + out.toString().trim());
        }
        x.close(h);
    }
}
