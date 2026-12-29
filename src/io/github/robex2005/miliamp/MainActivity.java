package io.github.robex2005.miliamp;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class MainActivity extends Activity implements BatteryService.Listener {
    private static final String[] TABS = {"Acum", "Istoric", "Sănătate", "Aplicații", "AOD", "Setări"};
    private static final int[] ICONS = {R.drawable.t_now, R.drawable.t_history, R.drawable.t_health, R.drawable.t_apps, R.drawable.t_aod, R.drawable.t_settings};
    private int tab;
    private TextView[] facts;
    private int minMa, maxMa;
    private ScrollView scroll;
    private LinearLayout page, bar;
    private SharedPreferences p;
    private Db db;
    private int full; // capacitate folosita la estimari
    // campuri live
    private TextView big, sub;
    private TextView watt;
    private View strip;
    private final U.Gauge[] gauges = new U.Gauge[4];
    private final TextView[] tv = new TextView[6], ti = new TextView[6];
    private double[] rates = new double[4];
    private long ratesAt;
    private int design, measured;
    private Db.Session session;
    private android.widget.FrameLayout pin;
    private Preview preview;

    @Override protected void onCreate(Bundle b) {
        Theme.apply(this);
        super.onCreate(b);
        Theme.bars(this);
        p = Reader.prefs(this);
        db = Db.get(this);
        if (b != null) tab = b.getInt("tab");
        LinearLayout root = U.col(this);
        root.setBackgroundColor(Draw.BG);
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        page = U.col(this);
        int m = U.dp(this, 12);
        page.setPadding(m, m, m, m);
        scroll.addView(page);
        pin = new android.widget.FrameLayout(this);
        root.addView(pin);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        bar = U.row(this);
        bar.setBackgroundColor(Draw.CARD);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            LinearLayout cell = U.col(this);
            cell.setGravity(Gravity.CENTER);
            ImageView im = new ImageView(this);
            im.setImageResource(ICONS[i]);
            cell.addView(im, new LinearLayout.LayoutParams(U.dp(this, 22), U.dp(this, 22)));
            TextView t = U.bold(U.text(this, L.t(TABS[i]), 10.5f, Draw.MUTED));
            t.setTextSize(10.5f * Math.min(1.06f, Theme.sp(1)));
            if (Draw.family.equals("monospace")) t.setTextScaleX(.82f);
            t.setSingleLine();
            t.setPadding(0, U.dp(this, 3), 0, 0);
            t.setGravity(Gravity.CENTER);
            cell.addView(t, new LinearLayout.LayoutParams(-1, -2));
            cell.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { show(k); } });
            bar.addView(cell, new LinearLayout.LayoutParams(0, U.dp(this, 54), 1));
        }
        final int side = U.dp(this, 4), pill = U.dp(this, 14);
        bar.setPadding(side, side, side, pill);
        // butoanele stau deasupra barei de gesturi
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets w) {
                v.setPadding(0, w.getSystemWindowInsetTop(), 0, 0);
                bar.setPadding(side, side, side, Math.max(pill, w.getSystemWindowInsetBottom()));
                return w;
            }
        });
        root.addView(bar);
        setContentView(root);
        BatteryService.start(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }
    @Override protected void onResume() {
        super.onResume();
        BatteryService.listener = this;
        show(tab);
        BatteryService.poke();
    }
    @Override protected void onPause() {
        if (BatteryService.listener == this) BatteryService.listener = null;
        super.onPause();
    }

    private void show(int k) {
        boolean same = k == tab && page.getChildCount() > 0;
        tab = k;
        for (int i = 0; i < TABS.length; i++) {
            LinearLayout b = (LinearLayout) bar.getChildAt(i);
            int col = i == k ? Draw.COPPER : Draw.MUTED;
            ((ImageView) b.getChildAt(0)).setColorFilter(col);
            ((TextView) b.getChildAt(1)).setTextColor(col);
            b.setSelected(i == k);
            b.setBackground(i == k ? U.shape(this, Draw.LINE, 0) : null);
        }
        page.removeAllViews();
        pin.removeAllViews();
        if (!same) { week = 0; day = -1; }
        preview = null;
        facts = null;
        big = null;
        int f = db.measuredFull();
        full = f > 0 ? f : Reader.designMah(this);
        switch (k) {
            case 0: now(); break;
            case 1: history(); break;
            case 2: health(); break;
            case 3: apps(); break;
            case 4: aod(); break;
            default: settings();
        }
        if (!same) scroll.scrollTo(0, 0);
    }

    // ---------------- Acum ----------------
    private void now() {
        LinearLayout h = U.row(this);
        h.setBaselineAligned(true);
        h.setGravity(Gravity.BOTTOM);
        big = U.bold(U.text(this, "—", 42, Draw.TEXT));
        big.setIncludeFontPadding(false);
        h.addView(big, new LinearLayout.LayoutParams(0, -2, 1));
        watt = U.bold(U.text(this, "", 18, Draw.COPPER));
        h.addView(watt);
        page.addView(h);
        strip = new View(this) {
            @Override protected void onDraw(android.graphics.Canvas c) {
                if (BatteryService.last == null) return;
                int l = BatteryService.last.s.level;
                Draw.bar(c, getWidth(), getHeight(), l / 100f, Draw.levelUi(l));
            }
        };
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, U.dp(this, 12));
        sp.topMargin = U.dp(this, 8);
        page.addView(strip, sp);
        strip.setOnClickListener(metric(MetricActivity.LEVEL));
        sub = U.text(this, "", 13, Draw.MUTED);
        sub.setPadding(0, U.dp(this, 6), 0, U.dp(this, 10));
        page.addView(sub);

        LinearLayout c = U.card(page, null);
        String[] g = {L.t("Putere"), L.t("Curent"), L.t("Temperatură"), L.t("Tensiune")};
        int[] m = {MetricActivity.POWER, MetricActivity.CURRENT, MetricActivity.TEMP, MetricActivity.VOLT};
        for (int i = 0; i < 4; i++) gauges[i] = new U.Gauge(c, g[i], metric(m[i]));

        String[] names = {L.t("Sesiunea curentă"), L.t("Estimare"), L.t("Ecran pornit"), L.t("Ecran oprit"), L.t("Medie combinată"), L.t("Sănătate")};
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setBaselineAligned(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = U.dp(this, 8);
                page.addView(row, lp);
            }
            LinearLayout t = U.col(this);
            int q = U.dp(this, 10);
            t.setPadding(q, q, q, q);
            t.addView(U.text(this, names[i], 12, Draw.MUTED));
            tv[i] = U.bold(U.text(this, "—", 18, Draw.TEXT));
            ti[i] = U.text(this, " ", 12, Draw.COPPER);
            for (TextView z : new TextView[]{tv[i], ti[i]}) { z.setSingleLine(); z.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(z); }
            U.tap(t, Draw.CARD, new View.OnClickListener() { @Override public void onClick(View v) { tile(k); } });
            row.addView(t, U.weight(this, i % 2 == 0 ? 0 : 8));
        }
        design = Reader.designMah(this);
        measured = db.measuredFull();
        ratesAt = 0;
        if (BatteryService.last != null) onSnap(BatteryService.last);
    }

    private View.OnClickListener metric(final int k) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, MetricActivity.class).putExtra("k", k)); }
        };
    }

    private View.OnClickListener go(final Class<?> k) {
        return new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, k)); } };
    }

    @Override public void onSnap(Reader.Snap s) {
        if (tab == 2 && facts != null) facts(s);
        if (preview != null) preview.refresh();
        if (tab != 0 || big == null) return;
        float lv = Core.decimalLevel(s.s.level, s.s.ccMah, full);
        big.setText(s.s.level + "%");
        watt.setText(Draw.num(s.s.watts()) + " W");
        strip.invalidate();
        // sesiunea si ritmurile vin din istoric: la 30 de secunde
        if (session == null || (session.charging == 1) != s.plugged || s.s.t - ratesAt > 30000) {
            session = db.openSession();
            rates = session == null ? new double[4] : Core.byScreen(db.samples(session.id));
            ratesAt = s.s.t;
        }
        String st = s.status == BatteryManager.BATTERY_STATUS_FULL ? L.t("Plină") : !s.plugged ? L.t("Pe baterie") : s.s.mA > 0 ? L.t("Se încarcă") : L.t("Conectat, fără încărcare");
        sub.setText(session == null ? st : st + (L.en ? " since " :  L.t(" din ")) + (s.s.t - session.start > 20 * 3600000L ? U.date(session.start) : U.time(session.start)) + ", " + Core.dur(s.s.t - session.start));

        // capatul riglei: 45 W si 5 A la incarcare, 10 W si 2,5 A pe baterie
        float w = Math.abs(s.s.watts()), a = Math.abs(s.s.mA);
        gauges[0].set(MetricActivity.fmt(s.s.watts(), 0), w / (s.plugged ? 45 : 10), Draw.COPPER);
        gauges[1].set(s.s.mA + " mA", a / (s.plugged ? 10000 : 2500), Draw.COPPER);
        gauges[2].set(Draw.num(s.s.dC / 10f) + " °C", (s.s.dC / 10f - 10) / 40, Draw.heatUi(s.s.dC / 10f));
        gauges[3].set(MetricActivity.fmt(s.s.mV / 1000f, 2), (s.s.mV - 3300) / 1200f, Draw.levelUi(s.s.level));

        int d = session == null ? 0 : s.s.level - session.l0;
        double on = rates[0], off = rates[2];
        tile(0, session == null ? "—" : sign(d) + "%", session == null ? L.t("nu se înregistrează") : Math.round(Math.abs(on + off)) + " mAh");
        tile(1, MetricActivity.eta(this, s, lv, BatteryService.avgMa(), full), MetricActivity.etaLabel(s));
        rate(2, on, rates[1]);
        rate(3, off, rates[3]);
        rate(4, on + off, rates[1] + rates[3]);
        if (measured > 0 && design > 0) tile(5, Math.min(100, Math.round(measured * 100f / design)) + "%", measured + L.t(" din ") + design + " mAh");
        else tile(5, Reader.healthName(s.health), L.t("se măsoară la încărcare"));
    }

    private static String sign(int d) { return (d > 0 ? "+" : d < 0 ? "−" : "") + Math.abs(d); }
    private void tile(int i, String v, String info) { tv[i].setText(v); ti[i].setText(info); }
    /** Ritm in %/h si curentul mediu. */
    private void rate(int i, double mah, double ms) {
        float r = Core.rate(mah, ms, full);
        if (Float.isNaN(r)) tile(i, "—", ms < 60000 ? L.t("fără date") : L.t("se măsoară…"));
        else tile(i, Draw.num(r) + " %/h", Math.round(mah / (ms / 3600000)) + " mA, " + Core.dur((long) ms));
    }

    private void tile(int k) {
        if (k == 1) startActivity(new Intent(this, MetricActivity.class).putExtra("k", MetricActivity.ETA));
        else if (k == 5) show(2);
        else if (session != null) {
            db.refresh(session.id);
            startActivity(new Intent(this, SessionActivity.class).putExtra("id", session.id));
        }
    }

    // ---------------- Istoric ----------------
    private int week, day = -1; // saptamani in urma; bara aleasa
    private void history() {
        final Db.Session open = db.openSession();
        if (open != null) db.refresh(open.id);
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, -6 - 7 * week);
        final float[] v = new float[7]; final String[] lab = new String[7]; final long[] st = new long[8];
        String[] zi = L.en ? new String[]{"Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"} : new String[]{"D", "L", "Ma", "Mi", "J", "V", "S"};
        for (int i = 0; i < 8; i++) {
            st[i] = c.getTimeInMillis();
            if (i < 7) lab[i] = zi[c.get(Calendar.DAY_OF_WEEK) - 1];
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        final List<Db.Session> all = db.sessions("start>=" + st[0] + " AND start<" + st[7], 1000);
        int newest = -1;
        for (Db.Session s : all) for (int i = 0; i < 7; i++) if (s.start >= st[i] && s.start < st[i + 1]) {
            if (s.charging == 1) v[i] += Math.max(0, s.l1 - s.l0);
            newest = Math.max(newest, i);
        }
        if (day < 0) day = newest < 0 ? 6 : newest;

        LinearLayout card = U.card(page, null);
        LinearLayout nav = U.row(this);
        nav.addView(arrow("‹", L.t("Săptămâna anterioară"), 1));
        TextView t = U.bold(U.text(this, U.day(st[0]) + " – " + U.day(st[6]), 14, Draw.TEXT));
        t.setGravity(Gravity.CENTER);
        nav.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        View next = arrow("›", L.t("Săptămâna următoare"), -1);
        next.setVisibility(week == 0 ? View.INVISIBLE : View.VISIBLE);
        nav.addView(next);
        card.addView(nav);
        final U.Chart ch = U.chart(card, 140);
        ch.sel = day;
        ch.bars(v, lab, Draw.COPPER, "%");
        final LinearLayout box = U.col(this);
        page.addView(box);
        ch.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View w, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                    day = Math.max(0, Math.min(6, (int) (e.getX() * 7 / Math.max(1, w.getWidth()))));
                    ch.sel = day;
                    ch.invalidate();
                    dayInfo(box, all, st[day], st[day + 1]);
                }
                return true;
            }
        });
        dayInfo(box, all, st[day], st[day + 1]);
        chargers(db.sessions(null, 150));
        page.addView(U.button(this, L.t("Test încărcător"), false, go(TestActivity.class)));
    }

    private View arrow(String s, String what, final int step) {
        TextView t = U.text(this, s, 24, Draw.COPPER);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(what);
        t.setLayoutParams(new LinearLayout.LayoutParams(U.dp(this, 40), U.dp(this, 40)));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { week = Math.max(0, week + step); day = -1; show(tab); }
        });
        return t;
    }

    /** Rand care isi arata continutul abia la atingere. */
    private LinearLayout fold(LinearLayout c, String name) {
        final TextView v = U.kv(c, name, "▾");
        final LinearLayout body = U.col(this);
        body.setVisibility(View.GONE);
        c.addView(body);
        clickRow(v, new View.OnClickListener() {
            @Override public void onClick(View w) {
                boolean on = body.getVisibility() != View.VISIBLE;
                body.setVisibility(on ? View.VISIBLE : View.GONE);
                v.setText(on ? "▴" : "▾");
            }
        });
        return body;
    }

    /** Rezumatul unei singure zile; sesiunile sunt pliate. */
    private void dayInfo(LinearLayout box, List<Db.Session> all, long from, long to) {
        box.removeAllViews();
        int in = 0, out = 0, n = 0; double mi = 0, mo = 0; long scr = 0;
        for (Db.Session s : all) if (s.start >= from && s.start < to) {
            n++;
            if (s.charging == 1) { in += Math.max(0, s.l1 - s.l0); mi += s.mah; }
            else { out += Math.max(0, s.l0 - s.l1); mo += s.mah; scr += s.screenMs; }
        }
        LinearLayout c = U.card(box, U.dayLong(from));
        if (n == 0) { U.note(c, L.t("Nicio sesiune începută în această zi.")); return; }
        U.kv(c, L.t("Încărcat"), "+" + in + "%, " + Math.round(mi) + " mAh");
        U.kv(c, L.t("Consumat"), "−" + out + "%, " + Math.round(mo) + " mAh");
        U.kv(c, L.t("Ecran pornit, pe baterie"), Core.dur(scr));
        final LinearLayout list = fold(c, L.t("Sesiuni") + " (" + n + ")");
        for (final Db.Session s : all) {
            if (s.start < from || s.start >= to) continue;
            LinearLayout r = U.row(this);
            r.setPadding(0, U.dp(this, 7), 0, U.dp(this, 7));
            list.addView(r);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout l = U.col(this);
            String name = s.charging == 1 ? L.t("Încărcare ") + Reader.plugName(s.plug) + (s.label != null ? ", " + s.label : "") : L.t("Pe baterie");
            l.addView(U.bold(U.text(this, name, 13.5f, Draw.TEXT)));
            l.addView(U.text(this, U.time(s.start) + " – " + (s.open ? L.en ? "now" : "acum" : U.time(s.end)) + ", " + Core.dur(s.dur()), 12, Draw.MUTED));
            r.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout e = U.col(this);
            TextView a = U.bold(U.text(this, s.l0 + " → " + s.l1 + "%", 13.5f, s.charging == 1 ? Draw.COPPER : Draw.TEXT));
            a.setGravity(Gravity.RIGHT);
            TextView b = U.text(this, Draw.num(s.avgW()) + L.t(" W mediu"), 12, Draw.MUTED);
            b.setGravity(Gravity.RIGHT);
            e.addView(a); e.addView(b);
            r.addView(e);
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View w) { startActivity(new Intent(MainActivity.this, SessionActivity.class).putExtra("id", s.id)); }
            });
        }
    }

    private void chargers(List<Db.Session> all) {
        Map<String, float[]> m = new HashMap<String, float[]>();
        for (Db.Session s : all) {
            if (s.charging != 1 || s.label == null || s.dur() < 300000) continue;
            float[] f = m.get(s.label);
            if (f == null) m.put(s.label, f = new float[3]);
            f[0] += s.avgW(); f[1] = Math.max(f[1], s.maxW); f[2]++;
        }
        if (m.isEmpty()) return;
        LinearLayout c = fold(U.card(page, null), L.t("Încărcătoarele tale"));
        for (Map.Entry<String, float[]> e : m.entrySet()) {
            float[] f = e.getValue();
            U.kv(c, e.getKey() + " (" + (int) f[2] + ")", Draw.num(f[0] / f[2]) + L.t(" W mediu, ") + Draw.num(f[1]) + L.t(" W vârf"));
        }
    }

    // ---------------- Sanatate ----------------
    private void health() {
        int design = Reader.designMah(this), meas = db.measuredFull();
        List<Db.Session> l = db.capacities();
        LinearLayout c = U.card(page, L.t("Capacitate"));
        TextView t = U.text(this, meas > 0 && design > 0 ? Math.min(100, Math.round(meas * 100f / design)) + "%" : L.t("Se măsoară…"), 34, Draw.COPPER);
        t.setTypeface(Theme.face(0));
        c.addView(t);
        U.kv(c, L.t("Măsurată"), meas > 0 ? meas + " mAh" : "—");
        U.kv(c, L.t("Din fabrică"), design > 0 ? design + " mAh" : L.t("necunoscută"));
        U.kv(c, L.t("Încărcări folosite"), String.valueOf(l.size()));
        if (meas <= 0) U.note(c, L.t("E nevoie de o încărcare de cel puțin 25%, fără întrerupere."));
        c.addView(space(10));
        c.addView(U.button(this, L.t("Schimbă capacitatea din fabrică"), false, new View.OnClickListener() {
            @Override public void onClick(View v) { number(L.t("Capacitate din fabrică (mAh)"), "design", L.t("0 = valoarea declarată de telefon")); }
        }));
        c = U.card(page, L.t("Evoluție"));
        double[] x = new double[l.size()]; float[] y = new float[x.length];
        for (int i = 0; i < x.length; i++) { x[i] = i; y[i] = l.get(i).cap; }
        U.chart(c, 160).line(x, y, Draw.COPPER, "mAh", x.length > 0 ? U.date(l.get(0).end) : "", x.length > 0 ? U.date(l.get(x.length - 1).end) : "", 1e9, false);
        c = U.card(page, L.t("Baterie acum"));
        String[] names = {L.t("Stare"), L.t("Sursă"), L.t("Nivel"), L.t("Curent"), L.t("Minim în sesiune"), L.t("Maxim în sesiune"), L.t("Tensiune"), L.t("Temperatură"), L.t("Sănătate declarată"), L.t("Tehnologie"), L.t("Cicluri")};
        TextView[] f = new TextView[names.length];
        for (int i = 0; i < f.length; i++) f[i] = U.kv(c, names[i], "—");
        Db.Session o = db.openSession();
        minMa = Integer.MAX_VALUE; maxMa = Integer.MIN_VALUE;
        if (o != null) for (Core.Sample q : db.samples(o.id)) { minMa = Math.min(minMa, q.mA); maxMa = Math.max(maxMa, q.mA); }
        facts = f;
        Reader.Snap s = Reader.read(this);
        if (s != null) facts(s);
        double pct = 0;
        for (Db.Session q : db.sessions("charging=1", 100000)) pct += Math.max(0, q.l1 - q.l0);
        U.kv(c, L.t("Cicluri de când folosești MiliAmp"), Draw.num((float) (pct / 100)));

        c = U.card(page, L.t("Telefon"));
        String mk = Build.MANUFACTURER;
        U.kv(c, L.t("Producător"), mk.isEmpty() ? "—" : Character.toUpperCase(mk.charAt(0)) + mk.substring(1));
        U.kv(c, "Model", Build.MODEL);
        U.kv(c, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        U.kv(c, L.t("Actualizare de securitate"), Build.VERSION.SECURITY_PATCH);
        U.kv(c, L.t("Versiune sistem"), Build.ID);
    }

    /** Randurile din „Baterie acum”, actualizate cat timp tabul e deschis. */
    private void facts(Reader.Snap s) {
        minMa = Math.min(minMa, s.s.mA); maxMa = Math.max(maxMa, s.s.mA);
        String[] v = {
            s.status == BatteryManager.BATTERY_STATUS_FULL ? L.t("Plină") : !s.plugged ? L.t("Se descarcă") : s.s.mA > 0 ? L.t("Se încarcă") : L.t("Conectat, fără încărcare"),
            Reader.plugName(s.plug), s.s.level + "%", s.s.mA + " mA", minMa + " mA", maxMa + " mA",
            MetricActivity.fmt(s.s.mV / 1000f, 2), Draw.num(s.s.dC / 10f) + " °C", Reader.healthName(s.health),
            s.tech == null ? "—" : s.tech, s.cycles > 0 ? String.valueOf(s.cycles) : L.t("nu sunt raportate")};
        for (int i = 0; i < v.length; i++) facts[i].setText(v[i]);
    }

    // ---------------- Aplicatii ----------------
    private boolean usageAllowed() {
        AppOpsManager o = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
        return o.checkOpNoThrow("android:get_usage_stats", android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private void apps() {
        final LinearLayout c = U.card(page, L.t("Consum estimat, ultimele 24 de ore"));
        if (!usageAllowed()) {
            U.note(c, L.t("MiliAmp are nevoie de „Acces la utilizare” ca să știe ce aplicație era pe ecran."));
            c.addView(space(12));
            c.addView(U.button(this, L.t("Deschide setările"), true, new View.OnClickListener() {
                @Override public void onClick(View v) { open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); }
            }));
            U.note(c, L.t("Dacă opțiunea e gri: Informații aplicație → ⋮ → Permite setările restricționate."));
            return;
        }
        final TextView wait = U.text(this, L.t("Se calculează…"), 14, Draw.MUTED);
        c.addView(wait);
        new Thread(new Runnable() {
            @Override public void run() {
                final Map<String, Double> m = usage();
                final List<String> k = new ArrayList<String>(m.keySet());
                Collections.sort(k, new Comparator<String>() {
                    @Override public int compare(String a, String b) { return Double.compare(m.get(b), m.get(a)); }
                });
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isDestroyed() || c.getParent() == null) return;
                        c.removeView(wait);
                        fillApps(c, k, m);
                    }
                });
            }
        }).start();
    }

    private void fillApps(LinearLayout c, List<String> k, Map<String, Double> m) {
        double tot = 0;
        for (Double d : m.values()) tot += d;
        if (tot < 1) { U.note(c, L.t("Încă nu sunt destule date. Folosește telefonul pe baterie o vreme.")); return; }
        PackageManager pm = getPackageManager();
        int n = 0;
        for (String q : k) {
            double d = m.get(q);
            if (d < 1 || n++ >= 25) break;
            LinearLayout r = U.row(this);
            r.setPadding(0, U.dp(this, 6), 0, U.dp(this, 6));
            ImageView im = new ImageView(this);
            String name = q.isEmpty() ? L.t("Ecran oprit și sistem") : q;
            try {
                if (!q.isEmpty()) {
                    name = pm.getApplicationLabel(pm.getApplicationInfo(q, 0)).toString();
                    im.setImageDrawable(pm.getApplicationIcon(q));
                } else im.setImageResource(R.drawable.ic_stat);
            } catch (PackageManager.NameNotFoundException e) { im.setImageResource(R.drawable.ic_stat); }
            r.addView(im, new LinearLayout.LayoutParams(U.dp(this, 32), U.dp(this, 32)));
            TextView t = U.text(this, name, 14, Draw.TEXT);
            t.setPadding(U.dp(this, 12), 0, U.dp(this, 8), 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(U.bold(U.text(this, Math.round(d) + " mAh, " + Math.round(d * 100 / tot) + "%", 14, Draw.TEAL)));
            c.addView(r);
        }
    }

    private Map<String, Double> usage() {
        long now = System.currentTimeMillis(), from = now - 86400000L;
        List<Core.Span> sp = new ArrayList<Core.Span>();
        UsageStatsManager us = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
        UsageEvents ev = us.queryEvents(from, now);
        UsageEvents.Event e = new UsageEvents.Event();
        String cur = null; long st = 0;
        while (ev != null && ev.hasNextEvent()) {
            ev.getNextEvent(e);
            int ty = e.getEventType();
            boolean fg = ty == 1, end = (ty == 2 && e.getPackageName().equals(cur)) || ty == 16;
            if (!fg && !end) continue;
            if (fg && e.getPackageName().equals(cur)) continue;
            if (cur != null && e.getTimeStamp() > st) sp.add(new Core.Span(cur, st, e.getTimeStamp()));
            cur = fg ? e.getPackageName() : null;
            st = e.getTimeStamp();
        }
        if (cur != null) sp.add(new Core.Span(cur, st, now));
        return Core.attribute(db.since(from), sp);
    }

    // ---------------- AOD ----------------
    /** Partea centrala a AOD-ului real, desenata cu setarile curente. */
    private final class Preview extends View {
        final AodDraw.Data d = new AodDraw.Data();
        Preview(Context c) {
            super(c);
            setBackgroundColor(0xFF000000);
            IconPainter q = new IconPainter(c);
            d.painter = q; d.icons = q.apps.size();
        }
        void refresh() {
            AodActivity.configure(p, d);
            Reader.Snap s = BatteryService.last != null ? BatteryService.last : Reader.read(MainActivity.this);
            if (s != null) AodActivity.fill(MainActivity.this, d, s, full);
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float top = 780 * .465f - 268, u = getHeight() / (268 + 238f);
            c.translate((getWidth() - 360 * u) / 2, -top * u);
            AodDraw.draw(c, 360 * u, 780 * u, d);
        }
    }

    private static int openMask = 1; // sectiunile desfasurate

    /** Sectiune care se desfasoara la atingere. */
    private LinearLayout section(final int bit, final String title) {
        LinearLayout card = U.card(page, null);
        card.setPadding(U.dp(this, 16), U.dp(this, 4), U.dp(this, 16), U.dp(this, 4));
        final TextView v = U.kv(card, title, "");
        final TextView name = (TextView) ((ViewGroup) v.getParent()).getChildAt(0);
        U.bold(name).setTextSize(Theme.sp(14.5f));
        name.setTextColor(Draw.TEXT);
        v.setTextSize(Theme.sp(14.5f));
        v.setTextColor(Draw.COPPER);
        final LinearLayout body = U.col(this);
        body.setPadding(0, 0, 0, U.dp(this, 12));
        card.addView(body);
        boolean on = (openMask & bit) != 0;
        body.setVisibility(on ? View.VISIBLE : View.GONE);
        v.setText(on ? "▴" : "▾");
        View head = (View) v.getParent();
        head.setMinimumHeight(U.dp(this, 44));
        head.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View w) {
                openMask ^= bit;
                boolean on = (openMask & bit) != 0;
                body.setVisibility(on ? View.VISIBLE : View.GONE);
                v.setText(on ? "▴" : "▾");
            }
        });
        return body;
    }

    private void aod() {
        preview = new Preview(this);
        pin.addView(preview, new android.widget.FrameLayout.LayoutParams(-1, U.dp(this, 270)));
        preview.refresh();

        LinearLayout c = section(1, L.t("Când apare"));
        choice(c, L.t("La stingerea ecranului"), "aod", L.a(AodActivity.MODES), 0);
        choice(c, L.t("Program"), "aodHours", L.a(AodActivity.HOURS), 0);
        choice(c, L.t("La 100%"), "aodFull", L.a(AodActivity.AT_FULL), 0);
        toggle(c, L.t("Deschide imediat la conectare"), "dockAuto");

        c = section(2, L.t("Aspect"));
        choice(c, L.t("Stil"), "aodStyle", L.a(AodDraw.STYLES), 0);
        choice(c, L.t("Ceas"), "aodClock", L.a(AodDraw.CLOCKS), 0);
        String[] names = new String[AodDraw.COLORS.length];
        names[0] = L.t("Culoarea aplicației"); names[1] = L.t("După nivel");
        for (int i = 2; i < names.length; i++) names[i] = L.t(Theme.ACCENTS[i - 2]);
        drop(c, L.t("Culoare"), "aodColor", names, 0, 0, AodDraw.COLORS);
        simpleToggle(c, L.t("Bare colorate după nivel"), "aodLevelColor", true).setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { p.edit().putBoolean("aodLevelColor", on).apply(); preview.refresh(); }
        });
        slider(c, L.t("Intensitatea culorii"), "aodGlow", 100, 30, 100, 1);

        c = section(4, L.t("Ce afișează"));
        choice(c, L.t("Valoare principală"), "aodMain", L.a(AodDraw.MAINS), 0);
        for (int i = 0; i < 3; i++) infoRow(c, L.t("Informația ") + (i + 1), i);
        redraw(simpleToggle(c, L.t("Numele sub valori"), "aodNames", true), "aodNames");
        redraw(simpleToggle(c, L.t("Data"), "aodDate", true), "aodDate");

        c = section(8, L.t("Scurtături și aplicații"));
        int n = IconPainter.chosen(this).size();
        clickRow(U.kv(c, L.t("Aplicații pe AOD"), (n == 0 ? L.t("niciuna") : String.valueOf(n)) + "  ▾"),
                new View.OnClickListener() { @Override public void onClick(View v) { pickApps(); } });
        simpleToggle(c, L.t("Lanternă"), "aodTorch", false);
        simpleToggle(c, L.t("Cameră foto"), "aodCam", false);

        c = section(16, L.t("Consum și ecran"));
        boolean auto = p.getBoolean("aodAuto", true);
        Switch sw = simpleToggle(c, L.t("Luminozitate automată"), "aodAuto", true);
        final LinearLayout a = U.col(this), fix = U.col(this);
        c.addView(a); c.addView(fix);
        slider(a, L.t("Minim, pe întuneric"), "aodMin", 2, 1, 20, 1);
        slider(a, L.t("Maxim, la lumină puternică"), "aodMax", 30, 20, 60, 1);
        slider(fix, L.t("Luminozitate ecran"), "aodFix", 8, 1, 60, 1);
        a.setVisibility(auto ? View.VISIBLE : View.GONE);
        fix.setVisibility(auto ? View.GONE : View.VISIBLE);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                p.edit().putBoolean("aodAuto", on).apply();
                a.setVisibility(on ? View.VISIBLE : View.GONE);
                fix.setVisibility(on ? View.GONE : View.VISIBLE);
            }
        });
        choice(c, L.t("Estompează după"), "aodWait", L.a(AodActivity.WAITS), 1, 0);
        slider(c, L.t("Cât rămâne după estompare"), "aodKeep", 40, 10, 100, 5);
        choice(c, L.t("Se stinge după"), "aodLimit", L.a(AodActivity.LIMIT), 0);
        simpleToggle(c, L.t("Economisire: actualizare la un minut"), "aodSave", true);

        page.addView(U.button(this, L.t("Testează AOD"), true, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, AodActivity.class).putExtra("preview", true)); }
        }));
        page.addView(space(14));
        TextView rs = U.button(this, L.t("Resetează setările AOD"), false, new View.OnClickListener() {
            @Override public void onClick(View v) { resetAod(); }
        });
        rs.setTextColor(Draw.RED);
        page.addView(rs);
    }

    private void slider(LinearLayout c, String name, final String key, int def, final int min, int max, final int step) {
        int v = Math.max(min, Math.min(max, p.getInt(key, def)));
        final String unit = key.equals("fxWidth") || key.equals("fxCount") ? "" : "%";
        final TextView out = U.kv(c, name, v + unit);
        out.setTextColor(Draw.COPPER);
        ((View) out.getParent()).setPadding(0, U.dp(this, 10), 0, 0);
        android.widget.SeekBar s = new android.widget.SeekBar(this);
        s.setMax((max - min) / step);
        s.setProgress((v - min) / step);
        s.setMinimumHeight(U.dp(this, 40));
        s.setContentDescription(name);
        s.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar b, int i, boolean user) {
                if (!user) return;
                int v = min + i * step;
                out.setText(v + unit);
                p.edit().putInt(key, v).apply();
                if (preview != null) preview.refresh();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b) {}
        });
        c.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Comutator care actualizeaza imediat previzualizarea. */
    private void redraw(Switch s, final String key) {
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { p.edit().putBoolean(key, on).apply(); preview.refresh(); }
        });
    }

    private void resetAod() {
        new AlertDialog.Builder(this).setTitle(L.t("Resetezi setările AOD?"))
                .setMessage(L.t("Stilul, culorile, informațiile, efectul, luminozitatea, programul și aplicațiile alese revin la valorile implicite. AOD-ul rămâne pornit sau oprit, cum e acum."))
                .setNegativeButton(L.t("Renunță"), null).setPositiveButton(L.t("Resetează"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        SharedPreferences.Editor e = p.edit();
                        for (String k : p.getAll().keySet()) if (Core.aodSetting(k)) e.remove(k);
                        e.apply();
                        show(tab);
                        toast(L.t("Setările AOD au fost resetate."));
                    }
                }).show();
    }


    private Switch simpleToggle(LinearLayout c, String name, final String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(name); s.setTextSize(Theme.sp(13)); s.setTypeface(Theme.face(1)); s.setTextColor(Draw.TEXT);
        s.setMinHeight(U.dp(this, 40));
        s.setChecked(p.getBoolean(key, def));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { p.edit().putBoolean(key, on).apply(); }
        });
        c.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    // ---------------- Setari ----------------
    private void settings() {
        LinearLayout c = U.card(page, L.t("Personalizare"));
        drop(c, L.t("Temă"), "theme", L.a(Theme.THEMES), 0, 1, null);
        drop(c, L.t("Culoarea aplicației"), "accent", L.a(Theme.ACCENTS), 0, 0, Theme.light ? Theme.LIGHT : Theme.DARK);
        drop(c, L.t("Mărimea textului"), "fontSize", L.a(Theme.SIZES), 0, 2, null);
        drop(c, "Font", "font", L.a(Theme.FONTS), 0, 0, null);
        drop(c, L.t("Limbă"), "lang", L.a(Theme.LANGS), 0, 0, null);

        c = U.card(page, L.t("Alarme"));
        numRow(c, L.t("Încărcat până la"), "alHigh", 80, "%", L.t("0 = oprit"));
        numRow(c, L.t("Baterie scăzută la"), "alLow", 20, "%", L.t("0 = oprit"));
        numRow(c, L.t("Temperatură peste"), "alTemp", 42, " °C", L.t("0 = oprit"));
        c.addView(space(6));
        c.addView(U.button(this, L.t("Sunet și vibrație"), false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                open(new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS")
                        .putExtra("android.provider.extra.APP_PACKAGE", getPackageName())
                        .putExtra("android.provider.extra.CHANNEL_ID", "alarm"));
            }
        }));
        c = U.card(page, L.t("Afișare"));
        toggle(c, L.t("Fereastră flotantă"), "overlay");

        c = U.card(page, L.t("Calibrare"));
        choice(c, L.t("Unitate raportată de telefon"), "unit", new String[]{L.t("Automat"), L.t("Microamperi"), L.t("MiliAmperi")}, 0);
        choice(c, L.t("Multiplicator curent"), "mult", new String[]{"×1", L.t("×2 (baterie dublă)")}, 1);

        c = U.card(page, L.t("Funcționare în fundal"));
        choice(c, L.t("Notificarea aplicației"), "notifMode", new String[]{L.t("Permanent"), L.t("Doar la încărcare")}, 0);
        if (BatteryService.chargeOnly(this)) {
            boolean off = Compat.channelOff(this, "idle");
            clickRow(U.kv(c, L.t("Notificarea pe baterie"), off ? L.t("ascunsă") : L.t("vizibilă, ascunde-o")), new View.OnClickListener() {
                @Override public void onClick(View v) { hideIdle(); }
            });
        }
        if (p.getLong("startedAt", 0) > 0) U.kv(c, L.t("Activă din"), U.date(p.getLong("startedAt", 0)));
        long[] x = Compat.lastExit(this);
        if (x != null) U.kv(c, L.t("Ultima oprire"), U.date(x[0]) + "\n" + exit((int) x[1]));
        c.addView(space(10));
        c.addView(U.button(this, L.t("Optimizare baterie"), false, new View.OnClickListener() {
            @Override public void onClick(View v) { open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
        }));
        boolean free = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName());
        U.kv(c, L.t("Restricții de baterie"), free ? L.t("fără") : L.t("active"));

        c = U.card(page, L.t("Date"));
        c.addView(U.button(this, L.t("Exportă CSV"), false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/csv").putExtra(Intent.EXTRA_TITLE, "miliamp.csv"), 7);
                } catch (RuntimeException e) { toast(L.t("Nu există o aplicație de fișiere.")); }
            }
        }));
        c.addView(space(10));
        TextView del = U.button(this, L.t("Șterge istoricul"), false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle(L.t("Ștergi tot istoricul?"))
                        .setMessage(L.t("Se șterg sesiunile, testele și măsurătorile de capacitate."))
                        .setNegativeButton(L.t("Renunță"), null)
                        .setPositiveButton(L.t("Șterge"), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { db.wipe(); toast(L.t("Istoric șters.")); }
                        }).show();
            }
        });
        del.setTextColor(Draw.RED);
        c.addView(del);

        c = U.card(page, "MiliAmp");
        String v = "—";
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException x2) { android.util.Log.w("MiliAmp", "version", x2); }
        U.kv(c, L.t("Versiune"), v);
        U.kv(c, L.t("Licență"), "GPL-3.0");
    }

    private View space(int h) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(-1, U.dp(this, h))); return v; }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void open(Intent i) {
        try { startActivity(i); } catch (RuntimeException e) { toast(L.t("Setarea nu este disponibilă pe acest telefon.")); }
    }

    private void clickRow(TextView v, View.OnClickListener l) {
        View r = (View) v.getParent();
        r.setMinimumHeight(U.dp(this, 40));
        v.setTextColor(Draw.COPPER);
        r.setOnClickListener(l);
    }

    private void numRow(LinearLayout c, final String name, final String key, int def, String unit, final String hint) {
        int v = p.getInt(key, def);
        clickRow(U.kv(c, name, v == 0 ? L.t("oprit") : v + unit), new View.OnClickListener() {
            @Override public void onClick(View w) { number(name, key, hint); }
        });
    }

    private void number(String title, final String key, String hint) {
        final EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHint(hint);
        LinearLayout box = U.col(this);
        int m = U.dp(this, 22);
        box.setPadding(m, U.dp(this, 8), m, 0);
        box.addView(e);
        new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton(L.t("Renunță"), null)
                .setPositiveButton(L.t("Salvează"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            int v = Integer.parseInt(e.getText().toString().trim());
                            int max = key.equals("design") ? 30000 : 100;
                            if (v < 0 || v > max || (max == 30000 && v > 0 && v < 500)) { toast(L.t("Valoare în afara limitelor.")); return; }
                            p.edit().putInt(key, v).apply();
                            show(tab);
                        } catch (NumberFormatException x) { toast(L.t("Scrie un număr.")); }
                    }
                }).show();
    }

    private void choice(LinearLayout c, String name, String key, String[] opt, int base) { drop(c, name, key, opt, base, base, null); }

    private void choice(LinearLayout c, String name, String key, String[] opt, int def, int base) { drop(c, name, key, opt, base, def, null); }

    /** Rand cu meniu drop-down. dots: culori aratate langa nume (0 si 1 = fara). */
    private void drop(LinearLayout c, String name, final String key, final String[] opt, final int base, int def, final int[] dots) {
        final int[] cur = {Math.max(0, Math.min(opt.length - 1, p.getInt(key, def) - base))};
        final TextView v = U.kv(c, name, "");
        v.setText(android.text.TextUtils.concat(dot(opt, dots, cur[0]), "  ▾"));
        clickRow(v, new View.OnClickListener() {
            @Override public void onClick(View w) {
                CharSequence[] all = new CharSequence[opt.length];
                for (int i = 0; i < all.length; i++) all[i] = dot(opt, dots, i);
                menu((View) v.getParent(), all, cur[0], new Pick() {
                    @Override public void on(int i) {
                        if (i == cur[0]) return;
                        cur[0] = i;
                        p.edit().putInt(key, i + base).apply();
                        v.setText(android.text.TextUtils.concat(dot(opt, dots, i), "  ▾"));
                        if (preview != null) preview.refresh();
                        picked(key, i);
                    }
                });
            }
        });
    }
    private interface Pick { void on(int i); }

    private void menu(View anchor, final CharSequence[] opt, final int cur, final Pick pick) {
        final android.widget.ListPopupWindow m = new android.widget.ListPopupWindow(this);
        m.setAnchorView(anchor);
        m.setModal(true);
        m.setWidth(U.dp(this, 240));
        m.setDropDownGravity(Gravity.END);
        m.setBackgroundDrawable(U.shape(this, Draw.CARD, Draw.LINE));
        m.setAdapter(new android.widget.BaseAdapter() {
            @Override public int getCount() { return opt.length; }
            @Override public Object getItem(int i) { return opt[i]; }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, ViewGroup g) {
                TextView t = U.text(MainActivity.this, opt[i], 15, i == cur ? Draw.COPPER : Draw.TEXT);
                if (i == cur) U.bold(t);
                t.setSelected(i == cur);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setMinHeight(U.dp(MainActivity.this, 48));
                t.setPadding(U.dp(MainActivity.this, 18), 0, U.dp(MainActivity.this, 18), 0);
                return t;
            }
        });
        m.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override public void onItemClick(android.widget.AdapterView<?> l, View x, int i, long id) { m.dismiss(); pick.on(i); }
        });
        m.show();
    }

    /** Un loc din cerc. Lista nu contine ce e deja pe randul principal; alegerea celuilalt loc le schimba intre ele. */
    private static final String[] SLOT = {"aodI1", "aodI2", "aodI3"};
    private void infoRow(LinearLayout c, String name, final int slot) {
        final int used = AodDraw.shown(p.getInt("aodMain", 0));
        final int now = p.getInt(SLOT[slot], 3 + slot);
        final TextView v = U.kv(c, name, L.t(AodDraw.INFO[now]) + "  ▾");
        clickRow(v, new View.OnClickListener() {
            @Override public void onClick(View w) {
                final List<Integer> ids = new ArrayList<Integer>();
                for (int i = 0; i < AodDraw.INFO.length; i++) if (i != used) ids.add(i);
                CharSequence[] opt = new CharSequence[ids.size()];
                for (int i = 0; i < opt.length; i++) opt[i] = L.t(AodDraw.INFO[ids.get(i)]);
                menu((View) v.getParent(), opt, ids.indexOf(now), new Pick() {
                    @Override public void on(int i) {
                        int k = ids.get(i);
                        SharedPreferences.Editor e = p.edit().putInt(SLOT[slot], k);
                        for (int o = 0; o < 3; o++) if (o != slot && k != 0 && p.getInt(SLOT[o], 3 + o) == k) e.putInt(SLOT[o], now);
                        e.apply();
                        show(tab);
                    }
                });
            }
        });
    }

    private CharSequence dot(String[] opt, int[] dots, int i) {
        if (dots == null || (dots[i] >>> 24) == 0) return opt[i];
        android.text.SpannableString s = new android.text.SpannableString("●  " + opt[i]);
        s.setSpan(new android.text.style.ForegroundColorSpan(dots[i]), 0, 1, 0);
        return s;
    }

    private void hideIdle() {
        toast(L.t("Oprește aici notificările pentru categoria „Pe baterie”."));
        open(new Intent("android.settings.CHANNEL_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", getPackageName())
                .putExtra("android.provider.extra.CHANNEL_ID", "idle"));
    }
    /** Codurile ApplicationExitInfo. */
    private static String exit(int r) {
        switch (r) {
            case 3: return L.t("memorie insuficientă");
            case 4: case 5: return L.t("eroare în aplicație");
            case 6: return L.t("aplicația nu răspundea");
            case 9: return L.t("consum prea mare, oprită de sistem");
            case 10: case 11: return L.t("oprită de utilizator sau de sistem");
            case 14: return L.t("înghețată de sistem");
            case 15: case 16: return L.t("actualizare");
            default: return L.t("oprită de sistem, cod ") + r;
        }
    }

    private void picked(String key, int i) {
        if (key.equals("theme") || key.equals("accent") || key.equals("lang") || key.equals("font") || key.equals("fontSize")) {
            Theme.load(this);
            BatteryService.restyle();
            recreate();
        } else if (key.equals("aodMain")) {
            // ce a ajuns pe randul principal iese din cele doua locuri
            int used = AodDraw.shown(i);
            SharedPreferences.Editor e = p.edit();
            for (int o = 0; o < 3; o++) if (p.getInt(SLOT[o], 3 + o) == used) e.putInt(SLOT[o], 0);
            e.apply();
            show(tab);
        } else if (key.equals("notifMode")) {
            if (i == 1 && !Compat.channelOff(this, "idle")) hideIdle();
            show(tab);
            BatteryService.poke();
        } else if (key.equals("aod") && i > 0 && !Settings.canDrawOverlays(this)) {
            toast(L.t("Permite MiliAmp să apară peste alte aplicații."));
            open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
    }

    /** Pana la 5 aplicatii, in ordinea alegerii. */
    private void pickApps() {
        toast(L.t("Se încarcă aplicațiile…"));
        new Thread(new Runnable() {
            @Override public void run() {
                PackageManager pm = getPackageManager();
                final java.util.TreeMap<String, String> m = new java.util.TreeMap<String, String>(java.text.Collator.getInstance(L.loc()));
                for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                    String k = r.activityInfo.packageName, n = r.activityInfo.applicationInfo.loadLabel(pm).toString();
                    if (k.equals(getPackageName())) continue;
                    if (m.containsKey(n) && !m.get(n).equals(k)) n += " (" + k + ")";
                    m.put(n, k);
                }
                runOnUiThread(new Runnable() { @Override public void run() { if (!isFinishing() && !isDestroyed()) appDialog(m); } });
            }
        }).start();
    }
    private void appDialog(Map<String, String> m) {
        final String[] names = m.keySet().toArray(new String[0]), pk = m.values().toArray(new String[0]);
        final List<String> sel = IconPainter.chosen(this);
        sel.retainAll(m.values());
        final boolean[] on = new boolean[pk.length];
        for (int i = 0; i < on.length; i++) on[i] = sel.contains(pk[i]);
        new AlertDialog.Builder(this).setTitle(L.t("Aplicații pe AOD (maximum 5)")).setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
            @Override public void onClick(DialogInterface d, int i, boolean c) {
                if (!c) sel.remove(pk[i]);
                else if (sel.size() < IconPainter.MAX) sel.add(pk[i]);
                else {
                    on[i] = false;
                    ((AlertDialog) d).getListView().setItemChecked(i, false);
                    toast(L.t("Poți alege cel mult 5 aplicații."));
                }
            }
        }).setNegativeButton(L.t("Renunță"), null).setPositiveButton(L.t("Salvează"), new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int w) {
                p.edit().putString("aodApps", android.text.TextUtils.join(",", sel)).apply();
                show(tab);
            }
        }).show();
    }

    private void toggle(LinearLayout c, String name, final String key) {
        Switch s = new Switch(this);
        s.setText(name); s.setTextSize(Theme.sp(13)); s.setTypeface(Theme.face(1)); s.setTextColor(Draw.TEXT);
        s.setMinHeight(U.dp(this, 40));
        s.setChecked(p.getBoolean(key, false) && Settings.canDrawOverlays(this));
        s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                p.edit().putBoolean(key, on).apply();
                if (on && !Settings.canDrawOverlays(MainActivity.this))
                    open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                BatteryService.poke();
            }
        });
        c.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    @Override protected void onActivityResult(int q, int r, final Intent d) {
        super.onActivityResult(q, r, d);
        if (q != 7 || r != RESULT_OK || d == null || d.getData() == null) return;
        new Thread(new Runnable() {
            @Override public void run() {
                String msg = L.t("Export terminat.");
                try {
                    Writer w = new OutputStreamWriter(getContentResolver().openOutputStream(d.getData()), "UTF-8");
                    try {
                        w.write("timp_ms,nivel,mA,mV,temperatura_C,sarcina_mAh\n");
                        for (Core.Sample s : db.since(0))
                            w.write(s.t + "," + s.level + "," + s.mA + "," + s.mV + "," + (s.dC / 10f) + "," + s.ccMah + "\n");
                    } finally { w.close(); }
                } catch (Exception e) { msg = L.t("Exportul a eșuat: ") + e.getMessage(); }
                final String m = msg;
                runOnUiThread(new Runnable() { @Override public void run() { toast(m); } });
            }
        }).start();
    }
}
