package io.github.robex2005.miliamp;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Test de 60 s, ca sa compari incarcatoare si cabluri. */
public final class TestActivity extends Activity implements BatteryService.Listener {
    private static final int SECS = 60;
    private final List<Float> v = new ArrayList<Float>();
    private long t0;
    private TextView big, info, btn;
    private U.Chart chart;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        Theme.apply(this);
        super.onCreate(b);
        Theme.bars(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Draw.BG);
        LinearLayout pg = U.col(this);
        int m = U.dp(this, 12);
        pg.setPadding(m, m, m, m);
        sc.addView(pg);
        pg.addView(U.bold(U.text(this, L.t("Test încărcător"), 18, Draw.TEXT)));
        big = U.text(this, "—", 40, Draw.COPPER);
        big.setTypeface(Theme.face(0));
        pg.addView(big);
        info = U.text(this, "", 13, Draw.TEXT);
        info.setPadding(0, 0, 0, m);
        pg.addView(info);
        chart = U.chart(U.card(pg, L.t("Putere în timpul testului")), 150);
        btn = U.button(this, L.t("Pornește testul"), true, new View.OnClickListener() {
            @Override public void onClick(View x) { if (t0 == 0) begin(); else stop(L.t("Test oprit.")); }
        });
        pg.addView(btn);
        list = U.col(this);
        list.setPadding(0, m, 0, 0);
        pg.addView(list);
        setContentView(sc);
        BatteryService.start(this);
        results();
    }
    @Override protected void onResume() { super.onResume(); BatteryService.listener = this; BatteryService.poke(); }
    @Override protected void onPause() {
        if (BatteryService.listener == this) BatteryService.listener = null;
        if (t0 != 0) stop(L.t("Test oprit: ai părăsit ecranul."));
        super.onPause();
    }

    private void begin() {
        Reader.Snap s = BatteryService.last;
        if (s == null || !s.plugged) { info.setText(L.t("Conectează mai întâi încărcătorul.")); return; }
        v.clear(); t0 = SystemClock.elapsedRealtime();
        btn.setText(L.t("Oprește"));
    }
    private void stop(String msg) { t0 = 0; btn.setText(L.t("Pornește testul")); info.setText(msg); }

    @Override public void onSnap(Reader.Snap s) {
        big.setText(Draw.num(s.s.watts()) + " W");
        if (t0 == 0) { if (v.isEmpty()) info.setText(s.plugged ? L.t("Gata de test pe ") + Reader.plugName(s.plug) + "." : L.t("Conectează încărcătorul.")); return; }
        if (!s.plugged) { stop(L.t("Test oprit: încărcătorul a fost deconectat.")); return; }
        v.add(s.s.watts());
        long left = SECS - (SystemClock.elapsedRealtime() - t0) / 1000;
        info.setText(L.t("Mai sunt ") + Math.max(0, left) + " s");
        double[] x = new double[v.size()]; float[] y = new float[x.length];
        for (int i = 0; i < x.length; i++) { x[i] = i; y[i] = v.get(i); }
        chart.line(x, y, Draw.COPPER, "W", "0 s", x.length + " s", 1e9, true);
        if (left <= 0) done(s);
    }

    private void done(Reader.Snap s) {
        final Db.Test t = new Db.Test();
        // primele 10 secunde sunt negociere si stabilizare
        int from = Math.min(10, v.size() / 4); float sum = 0;
        t.min = Float.MAX_VALUE; t.max = -Float.MAX_VALUE;
        for (int i = from; i < v.size(); i++) { float w = v.get(i); sum += w; t.min = Math.min(t.min, w); t.max = Math.max(t.max, w); }
        t.avg = sum / (v.size() - from);
        t.t = s.s.t; t.plug = s.plug; t.level = s.s.level;
        stop(L.t("Medie ") + Draw.num(t.avg) + L.t(" W, între ") + Draw.num(t.min) + L.t(" și ") + Draw.num(t.max) + " W");
        Chargers.ask(this, Draw.num(t.avg) + L.t(" W în medie"), null, L.t("Nu salva"), new Chargers.Pick() {
            @Override public void on(String n) {
                t.label = n.isEmpty() ? Reader.plugName(t.plug) : n;
                Db.get(TestActivity.this).addTest(t);
                results();
            }
        });
    }

    private void results() {
        list.removeAllViews();
        List<Db.Test> l = Db.get(this).tests();
        if (l.isEmpty()) return;
        LinearLayout c = U.card(list, L.t("Rezultate"));
        for (Db.Test t : l) U.kv(c, t.label + "\n" + U.date(t.t) + L.t(", la ") + t.level + "%", Draw.num(t.avg) + " W");
    }
}
