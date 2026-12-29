package io.github.robex2005.miliamp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Calcule pure, fara dependente Android (testate pe JVM). */
public final class Core {
    private Core() {}

    public static final class Sample {
        public long t; public int level; public int mA; public int mV; public int dC; public int ccMah;
        /** Ecranul in intervalul dinaintea mostrei: 1 pornit, 0 oprit, -1 necunoscut. */
        public int scr = -1;
        public Sample(long t, int level, int mA, int mV, int dC, int ccMah) {
            this.t = t; this.level = level; this.mA = mA; this.mV = mV; this.dC = dC; this.ccMah = ccMah;
        }
        public float watts() { return mA / 1000f * mV / 1000f; }
    }

    /** Unele telefoane (multe Samsung) raporteaza mA, restul uA. Peste 20000 nu poate fi mA. */
    public static boolean looksMicro(long raw) { return Math.abs(raw) >= 20000; }

    /** Rezultat in mA: plus = intra in baterie, minus = iese. */
    public static int normalize(long raw, boolean micro, int mult, boolean plugged, boolean seenPositiveUnplugged) {
        long v = (micro ? Math.round(raw / 1000.0) : raw) * mult;
        if (!plugged) return (int) -Math.abs(v);
        if (seenPositiveUnplugged) return (int) Math.abs(v);
        return (int) v;
    }

    /** Imediat dupa scoaterea cablului, unele telefoane raporteaza cateva secunde curentul vechi, de incarcare. */
    public static boolean stale(long raw, boolean plugged, boolean seenPositiveUnplugged) {
        return !plugged && raw > 0 && !seenPositiveUnplugged;
    }

    public static int counterToMah(long raw) {
        if (raw <= 0) return 0;
        return (int) (raw >= 20000 ? raw / 1000 : raw);
    }

    /** Sarcina transferata, integrata din curent. Pauzele mai mari de maxGap sunt ignorate. */
    public static double integrateMah(List<Sample> s, long maxGap) {
        double sum = 0;
        for (int i = 1; i < s.size(); i++) {
            long dt = s.get(i).t - s.get(i - 1).t;
            if (dt <= 0 || dt > maxGap) continue;
            sum += (s.get(i).mA + s.get(i - 1).mA) / 2.0 * dt / 3600000.0;
        }
        return sum;
    }

    public static double integrateWh(List<Sample> s, long maxGap) {
        double sum = 0;
        for (int i = 1; i < s.size(); i++) {
            long dt = s.get(i).t - s.get(i - 1).t;
            if (dt <= 0 || dt > maxGap) continue;
            sum += (s.get(i).watts() + s.get(i - 1).watts()) / 2.0 * dt / 3600000.0;
        }
        return sum;
    }

    /** Capacitate estimata (mAh) dintr-o sesiune, 0 daca datele nu ajung. */
    public static int estimateCapacity(List<Sample> s, int minDelta) {
        if (s.size() < 3) return 0;
        Sample a = s.get(0), b = s.get(s.size() - 1);
        int dl = Math.abs(b.level - a.level);
        if (dl < minDelta) return 0;
        double q = 0;
        if (a.ccMah > 0 && b.ccMah > 0) q = Math.abs(b.ccMah - a.ccMah);
        if (q < 1) {
            long covered = 0;
            for (int i = 1; i < s.size(); i++) {
                long dt = s.get(i).t - s.get(i - 1).t;
                if (dt > 0 && dt <= 120000) covered += dt;
            }
            if (covered < (b.t - a.t) * 0.9) return 0;
            q = Math.abs(integrateMah(s, 120000));
        }
        int cap = (int) Math.round(q * 100.0 / dl);
        return cap < 500 || cap > 30000 ? 0 : cap;
    }

    public static int median(List<Integer> v) {
        if (v.isEmpty()) return 0;
        List<Integer> c = new ArrayList<Integer>(v);
        java.util.Collections.sort(c);
        int n = c.size();
        return n % 2 == 1 ? c.get(n / 2) : (c.get(n / 2 - 1) + c.get(n / 2)) / 2;
    }

    /** Procent cu zecimale, doar daca ramane compatibil cu procentul sistemului. */
    public static float decimalLevel(int level, int ccMah, int fullMah) {
        if (ccMah <= 0 || fullMah <= 0) return level;
        float d = ccMah * 100f / fullMah;
        return Math.abs(d - level) <= 1f ? Math.max(0, Math.min(100, d)) : level;
    }

    /** Milisecunde pana la nivelul tinta, -1 daca nu se poate estima. Peste 80% incarcarea incetineste. */
    public static long timeTo(float level, int target, int avgMa, int fullMah) {
        if (fullMah <= 0 || Math.abs(avgMa) < 20) return -1;
        if (avgMa > 0 && target <= level) return 0;
        if (avgMa < 0) return (long) (Math.max(0, level - target) / 100.0 * fullMah / -avgMa * 3600000);
        double h = 0;
        double fast = Math.max(0, Math.min(target, 80) - level);
        h += fast / 100.0 * fullMah / avgMa;
        double slow = Math.max(0, target - Math.max(level, 80f));
        h += slow / 100.0 * fullMah / (avgMa * (level < 80 ? 0.45 : 0.75));
        return (long) (h * 3600000);
    }

    /** Puterea medie pe trepte de 5% nivel; NaN unde nu exista date. */
    public static float[] powerByLevel(List<Sample> s) {
        float[] sum = new float[20]; int[] n = new int[20];
        for (Sample x : s) {
            int b = Math.max(0, Math.min(19, x.level / 5));
            sum[b] += x.watts(); n[b]++;
        }
        for (int i = 0; i < 20; i++) sum[i] = n[i] == 0 ? Float.NaN : sum[i] / n[i];
        return sum;
    }

    public static final class Span {
        public String pkg; public long from, to;
        public Span(String p, long f, long t) { pkg = p; from = f; to = t; }
    }

    /** Imparte descarcarea masurata intre aplicatiile din prim-plan. Cheia "" = ecran oprit / sistem. */
    public static Map<String, Double> attribute(List<Sample> s, List<Span> spans) {
        Map<String, Double> out = new HashMap<String, Double>();
        int k = 0;
        for (int i = 1; i < s.size(); i++) {
            Sample a = s.get(i - 1), b = s.get(i);
            long dt = b.t - a.t;
            if (dt <= 0 || dt > 900000 || a.mA >= 0 || b.mA >= 0) continue;
            double mah = -(a.mA + b.mA) / 2.0 * dt / 3600000.0;
            while (k < spans.size() && spans.get(k).to <= a.t) k++;
            long used = 0;
            for (int j = k; j < spans.size() && spans.get(j).from < b.t; j++) {
                Span p = spans.get(j);
                long ov = Math.min(b.t, p.to) - Math.max(a.t, p.from);
                if (ov <= 0) continue;
                used += ov;
                add(out, p.pkg, mah * ov / dt);
            }
            if (used < dt) add(out, "", mah * (dt - used) / dt);
        }
        return out;
    }

    private static void add(Map<String, Double> m, String k, double v) {
        Double o = m.get(k);
        m.put(k, o == null ? v : o + v);
    }

    /** Foloseste numele existent daca difera doar prin spatii sau majuscule. */
    public static String sameName(String s, List<String> known) {
        String n = s.trim().replaceAll("\\s+", " "), k = n.replace(" ", "");
        for (String x : known) if (x.replace(" ", "").equalsIgnoreCase(k)) return x;
        return n;
    }

    /** Oscilatie lenta intre -1 si 1; period in minute. */
    public static float drift(double minutes, int period) {
        return (float) Math.sin(2 * Math.PI * (minutes % period) / period);
    }

    /** Sarcina (mAh) si timpul (ms), separat pentru ecran pornit si oprit: {mAh on, ms on, mAh off, ms off}. */
    public static double[] byScreen(List<Sample> s) {
        double[] r = new double[4];
        for (int i = 1; i < s.size(); i++) {
            Sample a = s.get(i - 1), b = s.get(i);
            long dt = b.t - a.t;
            if (b.scr < 0 || dt <= 0 || dt > 3 * 3600000L) continue;
            double q;
            if (a.ccMah > 0 && b.ccMah > 0) q = b.ccMah - a.ccMah;
            else if (dt <= 900000) q = (a.mA + b.mA) / 2.0 * dt / 3600000;
            else continue;
            int k = b.scr == 1 ? 0 : 2;
            r[k] += q; r[k + 1] += dt;
        }
        return r;
    }
    /** Procente pe ora; NaN sub 3 minute de date. */
    public static float rate(double mah, double ms, int full) {
        return full <= 0 || ms < 180000 ? Float.NaN : (float) (mah * 100 / full / (ms / 3600000));
    }

    /** Limita din „Protectia bateriei” Samsung. mode: 1 = maximum, altfel fara limita fixa; pct: -1 = lipseste. */
    public static int limit(int mode, int pct) {
        if (mode != 1) return 100;
        return pct >= 50 && pct < 100 ? pct : 80;
    }
    /** Limita probabila cand telefonul nu o spune: 80, 85, 90 sau 95, la cel mult 1% distanta; 0 = niciuna. */
    public static int step(int level) {
        for (int k = 80; k <= 95; k += 5) if (Math.abs(level - k) <= 1) return k;
        return 0;
    }
    /**
     * Incarcare incheiata: adevarat de la limita (100 = fara limita) pana la deconectare. Telefonul mai coboara
     * putin si reincarca, de aceea se reia abia la peste 5% sub limita.
     */
    public static boolean charged(boolean was, boolean plugged, int level, int limit) {
        return plugged && (level >= limit || (was && level >= limit - 5));
    }

    /** Setari sterse la resetarea AOD. "aod" (pornit/oprit) se pastreaza. */
    public static boolean aodSetting(String key) {
        return (key.startsWith("aod") && key.length() > 3) || key.startsWith("fx") || key.equals("dockAuto");
    }

    /** Lumina camerei pe scara 0..1, logaritmica: 0 lux = 0, circa 2000 lux = 1. */
    public static float ambient(float lux) {
        return (float) Math.max(0, Math.min(1, Math.log10(1 + Math.max(0, lux)) / 3.3));
    }
    /** Luminozitatea AOD in procente. f: lumina camerei, dim: 0 = activ, 1 = estompat complet, keep: cat ramane (%). */
    public static float aodLevel(boolean auto, int min, int max, int fix, float f, float dim, int keep) {
        float base = auto ? min + (max - min) * f : fix;
        return base * (1 - (1 - keep / 100f) * dim);
    }

    /** Media pe intervale egale de timp; NaN unde nu exista date. */
    public static float[] bucket(long[] t, float[] v, long from, long to, int n) {
        float[] s = new float[n]; int[] c = new int[n];
        for (int i = 0; i < t.length; i++) {
            if (t[i] < from || t[i] > to) continue;
            int b = (int) Math.min(n - 1, (t[i] - from) * n / Math.max(1, to - from));
            s[b] += v[i]; c[b]++;
        }
        for (int i = 0; i < n; i++) s[i] = c[i] == 0 ? Float.NaN : s[i] / c[i];
        return s;
    }

    /** Interval de ore, inclusiv peste miezul noptii. */
    public static boolean inHours(int h, int[] s) {
        return s[0] < s[1] ? h >= s[0] && h < s[1] : h >= s[0] || h < s[1];
    }

    public static String dur(long ms) {
        if (ms < 0) return "—";
        long min = ms / 60000;
        if (min < 1) return L.t("sub 1 min");
        if (min < 60) return min + " min";
        long h = min / 60;
        if (h >= 48) return (h / 24) + L.t(" z ") + (h % 24) + " h";
        return h + " h " + (min % 60) + " min";
    }
}
