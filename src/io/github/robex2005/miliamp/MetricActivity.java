package io.github.robex2005.miliamp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Pagina completa a unei dale: valoare live, grafic pe interval, statistici si explicatii. */
public final class MetricActivity extends Activity implements BatteryService.Listener {
    static final int POWER = 0, CURRENT = 1, VOLT = 2, TEMP = 3, LEVEL = 4, ETA = 5;
    private static final String[] NAME = {"Putere", "Curent", "Tensiune", "Temperatură", "Nivel", "Estimare"};
    private static final String[] UNIT = {"W", "mA", "V", "°C", "%", "%"};
    private static final String[] RANGES = {"5 min", "1 oră", "24 de ore", "7 zile"};
    private static final long[] SPAN = {300000L, 3600000L, 86400000L, 7 * 86400000L};
    private static final long[] GAP = {60000L, 300000L, 1800000L, 3 * 3600000L};

    private int k, range, full;
    private TextView big, sub;
    private U.Chart chart;
    private LinearLayout stats, chips;
    private long loaded;

    static float value(Core.Sample s, int k) {
        return k == POWER ? s.watts() : k == CURRENT ? s.mA : k == VOLT ? s.mV / 1000f : k == TEMP ? s.dC / 10f : s.level;
    }
    static String fmt(float v, int k) {
        if (k == VOLT) return String.format(java.util.Locale.US, "%.3f V", v).replace('.', L.dot());
        if (k == CURRENT || k >= LEVEL) return Math.round(v) + " " + UNIT[k];
        return Draw.num(v) + " " + UNIT[k];
    }
    static int fullMah(Context c) { int f = Db.get(c).measuredFull(); return f > 0 ? f : Reader.designMah(c); }

    @Override protected void onCreate(Bundle b) {
        Theme.apply(this);
        super.onCreate(b);
        Theme.bars(this);
        k = Math.max(0, Math.min(5, getIntent().getIntExtra("k", 0)));
        range = b == null ? (k == LEVEL || k == ETA ? 2 : 1) : b.getInt("range");
        full = fullMah(this);
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Draw.BG);
        LinearLayout pg = U.col(this);
        int m = U.dp(this, 12);
        pg.setPadding(m, m, m, m);
        sc.addView(pg);
        pg.addView(U.bold(U.text(this, L.t(NAME[k]), 16, Draw.MUTED)));
        big = U.text(this, "—", 40, Draw.COPPER);
        big.setTypeface(Theme.face(0));
        big.setIncludeFontPadding(false);
        pg.addView(big);
        sub = U.text(this, "", 13, Draw.TEXT);
        sub.setPadding(0, U.dp(this, 4), 0, m);
        pg.addView(sub);

        LinearLayout c = U.card(pg, k == ETA ? L.t("Nivelul bateriei") : L.t("Evoluție"));
        chips = U.row(this);
        for (int i = 0; i < 4; i++) {
            final int r = i;
            TextView t = U.bold(U.text(this, L.t(RANGES[i]), 13, Draw.TEXT));
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { range = r; paint(); load(); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(this, 38), 1);
            if (i > 0) lp.leftMargin = U.dp(this, 6);
            chips.addView(t, lp);
        }
        c.addView(chips);
        View gap = new View(this);
        c.addView(gap, new LinearLayout.LayoutParams(-1, U.dp(this, 12)));
        chart = U.chart(c, 170);
        stats = U.card(pg, k == ETA ? L.t("La ritmul din") : L.t("Statistici"));
        setContentView(sc);
        paint();
        BatteryService.start(this);
        if (BatteryService.last != null) live(BatteryService.last);
        load();
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("range", range); }
    @Override protected void onResume() { super.onResume(); BatteryService.listener = this; BatteryService.poke(); }
    @Override protected void onPause() { if (BatteryService.listener == this) BatteryService.listener = null; super.onPause(); }

    private void paint() {
        for (int i = 0; i < 4; i++) {
            TextView t = (TextView) chips.getChildAt(i);
            t.setBackground(U.shape(this, i == range ? Draw.COPPER : Draw.LINE, 0));
            t.setTextColor(i == range ? Draw.ON : Draw.TEXT);
            t.setSelected(i == range);
        }
    }

    @Override public void onSnap(Reader.Snap s) {
        live(s);
        // intervalul scurt curge live; celelalte se reincarca rar
        if (s.s.t - loaded > (range == 0 ? 900 : 30000)) load();
    }

    private void live(Reader.Snap s) {
        big.setTextColor(k == TEMP && s.s.dC >= 420 ? Draw.RED : s.plugged ? Draw.COPPER : Draw.TEAL);
        int avg = BatteryService.avgMa();
        float lv = Core.decimalLevel(s.s.level, s.s.ccMah, full);
        String src = s.plugged ? L.t("Conectat: ") + Reader.plugName(s.plug) : L.t("Pe baterie");
        if (k == LEVEL) {
            big.setText(String.format(java.util.Locale.US, lv == s.s.level ? "%.0f%%" : "%.2f%%", lv).replace('.', L.dot()));
            sub.setText(s.s.ccMah > 0 ? s.s.ccMah + L.t(" mAh în baterie") + (full > 0 ? L.t(", din ") + full : "") : src);
        } else if (k == ETA) {
            big.setText(eta(this, s, lv, avg, full));
            sub.setText(etaLabel(s));
        } else { big.setText(fmt(value(s.s, k), k)); sub.setText(src); }
    }

    static String etaLabel(Reader.Snap s) { return s.plugged ? L.t("până la ") + s.limit + "%" : L.t("la consumul actual"); }
    static String eta(Context c, Reader.Snap s, float lv, int avg, int full) {
        if (!s.plugged) return avg < 0 ? Core.dur(Core.timeTo(lv, 0, avg, full)) : "—";
        if (s.s.level >= s.limit) return L.t("Gata");
        long sys = Compat.chargeTimeRemaining((BatteryManager) c.getSystemService(BATTERY_SERVICE));
        return sys > 0 && s.limit == 100 ? Core.dur(sys) : avg > 0 ? Core.dur(Core.timeTo(lv, s.limit, avg, full)) : "—";
    }

    private void load() {
        loaded = System.currentTimeMillis();
        final int r = range;
        final long now = loaded, from = now - SPAN[r];
        if (r == 0) { show(r, from, now, new java.util.ArrayList<Core.Sample>(BatteryService.live)); return; }
        new Thread(new Runnable() {
            @Override public void run() {
                final List<Core.Sample> l = Db.get(MetricActivity.this).since(from);
                runOnUiThread(new Runnable() { @Override public void run() { if (!isDestroyed() && r == range) show(r, from, now, l); } });
            }
        }).start();
    }

    private void show(int r, long from, long now, List<Core.Sample> l) {
        int n = l.size();
        long[] t = new long[n]; float[] v = new float[n];
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE; double sum = 0, in = 0, out = 0; int ni = 0, no = 0; long tl = 0, th = 0;
        for (int i = 0; i < n; i++) {
            Core.Sample s = l.get(i);
            t[i] = s.t; v[i] = value(s, k);
            if (v[i] < lo) { lo = v[i]; tl = s.t; }
            if (v[i] > hi) { hi = v[i]; th = s.t; }
            sum += v[i];
            if (s.mA > 0) { in += v[i]; ni++; } else if (s.mA < 0) { out += v[i]; no++; }
        }
        double[] x; float[] y;
        if (n > 400) {
            y = Core.bucket(t, v, from, now, 300);
            x = new double[300];
            for (int i = 0; i < 300; i++) x[i] = from + (now - from) * (i + .5) / 300;
        } else { x = new double[n]; for (int i = 0; i < n; i++) x[i] = t[i]; y = v; }
        String a = "", b = "";
        if (x.length > 0) {
            a = r == 3 ? U.date((long) x[0]) : U.time((long) x[0]);
            b = r == 3 ? U.date((long) x[x.length - 1]) : U.time((long) x[x.length - 1]);
        }
        chart.line(x, y, k == TEMP ? Draw.COPPER : BatteryService.last != null && !BatteryService.last.plugged ? Draw.TEAL : Draw.COPPER,
                UNIT[k], a, b, GAP[r], k <= CURRENT);

        while (stats.getChildCount() > 1) stats.removeViewAt(1);
        if (k == ETA) { etaStats(); return; }
        if (n == 0) { U.note(stats, L.t("Încă nu există date pentru acest interval.")); return; }
        boolean days = r == 3;
        U.kv(stats, L.t("Minim"), fmt(lo, k) + ", " + (days ? U.date(tl) : U.time(tl)));
        U.kv(stats, L.t("Maxim"), fmt(hi, k) + ", " + (days ? U.date(th) : U.time(th)));
        U.kv(stats, L.t("Medie"), fmt((float) (sum / n), k));
        if (k != LEVEL) {
            if (ni > 0) U.kv(stats, L.t("Medie la încărcare"), fmt((float) (in / ni), k));
            if (no > 0) U.kv(stats, L.t("Medie la descărcare"), fmt((float) (out / no), k));
        }
        if (k == POWER || k == CURRENT) {
            float up = 0, down = 0;
            for (int i = 1; i < n; i++) {
                List<Core.Sample> two = l.subList(i - 1, i + 1);
                double q = k == POWER ? Core.integrateWh(two, 900000) : Core.integrateMah(two, 900000);
                if (q > 0) up += q; else down -= q;
            }
            String un = k == POWER ? " Wh" : " mAh";
            U.kv(stats, L.t("Intrat în baterie"), (k == POWER ? Draw.num(up) : "" + Math.round(up)) + un);
            U.kv(stats, L.t("Ieșit din baterie"), (k == POWER ? Draw.num(down) : "" + Math.round(down)) + un);
        }
        if (k == TEMP) {
            long hot = 0;
            for (int i = 1; i < n; i++) if (l.get(i).dC >= 400 && t[i] - t[i - 1] < 900000) hot += t[i] - t[i - 1];
            U.kv(stats, L.t("Timp peste 40 °C"), hot == 0 ? L.t("deloc") : Core.dur(hot));
        }
        if (k == LEVEL) {
            int up = 0, down = 0;
            for (int i = 1; i < n; i++) { int d = l.get(i).level - l.get(i - 1).level; if (d > 0) up += d; else down -= d; }
            U.kv(stats, L.t("Încărcat"), "+" + up + "%");
            U.kv(stats, L.t("Consumat"), "−" + down + "%");
        }
    }

    private void etaStats() {
        Reader.Snap s = BatteryService.last;
        if (s == null) return;
        float lv = Core.decimalLevel(s.s.level, s.s.ccMah, full);
        etaRow(L.t("ultimele 5 minute"), s, lv, BatteryService.avgMa());
        etaRow(L.t("ultima oră"), s, lv, avg(Db.get(this).since(System.currentTimeMillis() - 3600000L), s.plugged));
        Db.Session o = Db.get(this).openSession();
        if (o != null) etaRow(L.t("sesiunea curentă"), s, lv, avg(Db.get(this).samples(o.id), s.plugged));
    }
    private void etaRow(String name, Reader.Snap s, float lv, int ma) {
        String v = "—";
        if (s.plugged && ma > 0) v = (lv < 80 && s.limit > 80 ? L.t("80% în ") + Core.dur(Core.timeTo(lv, 80, ma, full)) + "\n" : "") + (s.s.level >= s.limit ? L.t("Gata") : s.limit + L.t("% în ") + Core.dur(Core.timeTo(lv, s.limit, ma, full)));
        else if (!s.plugged && ma < 0) v = Core.dur(Core.timeTo(lv, 0, ma, full));
        U.kv(stats, name + (ma == 0 ? "" : "\n" + ma + " mA"), v);
    }
    /** Media in timp, doar pentru sensul curent. */
    private static int avg(List<Core.Sample> l, boolean plugged) {
        double q = 0; long d = 0;
        for (int i = 1; i < l.size(); i++) {
            Core.Sample a = l.get(i - 1), b = l.get(i);
            long dt = b.t - a.t;
            if (dt <= 0 || dt > 900000 || (plugged ? a.mA <= 0 || b.mA <= 0 : a.mA >= 0 || b.mA >= 0)) continue;
            q += (a.mA + b.mA) / 2.0 * dt; d += dt;
        }
        return d == 0 ? 0 : (int) Math.round(q / d);
    }
}
