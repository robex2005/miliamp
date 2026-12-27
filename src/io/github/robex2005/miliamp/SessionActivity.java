package io.github.robex2005.miliamp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

public final class SessionActivity extends Activity {
    private long id;
    private Db db;

    @Override protected void onCreate(Bundle b) {
        Theme.apply(this);
        super.onCreate(b);
        Theme.bars(this);
        id = getIntent().getLongExtra("id", -1);
        db = Db.get(this);
        build();
    }

    private void build() {
        List<Db.Session> q = db.sessions("id=" + id, 1);
        if (q.isEmpty()) { finish(); return; }
        final Db.Session s = q.get(0);
        List<Core.Sample> l = db.samples(id);
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(Draw.BG);
        LinearLayout pg = U.col(this);
        int m = U.dp(this, 12);
        pg.setPadding(m, m, m, m);
        sc.addView(pg);
        boolean ch = s.charging == 1;
        int col = ch ? Draw.COPPER : Draw.TEAL;
        pg.addView(U.bold(U.text(this, ch ? L.t("Încărcare ") + Reader.plugName(s.plug) : L.t("Pe baterie"), 18, Draw.TEXT)));
        TextView d = U.text(this, U.date(s.start) + " – " + U.time(s.end), 14, Draw.MUTED);
        d.setPadding(0, U.dp(this, 2), 0, m);
        pg.addView(d);

        LinearLayout c = U.card(pg, null);
        U.kv(c, L.t("Nivel"), s.l0 + " → " + s.l1 + "%");
        U.kv(c, L.t("Durată"), Core.dur(s.dur()));
        U.kv(c, ch ? L.t("Intrat în baterie") : L.t("Consumat"), Math.round(s.mah) + " mAh, " + Draw.num((float) s.wh) + " Wh");
        U.kv(c, L.t("Putere medie"), Draw.num(s.avgW()) + " W");
        U.kv(c, L.t("Putere maximă"), Draw.num(s.maxW) + " W");
        U.kv(c, L.t("Temperatură maximă"), Draw.num(s.maxT / 10f) + " °C");
        U.kv(c, L.t("Ecran pornit"), Core.dur(s.screenMs));
        if (!ch && s.dur() > 600000) U.kv(c, L.t("Ritm"), Draw.num((s.l0 - s.l1) * 3600000f / s.dur()) + " %/h");
        if (s.cap > 0 && ch) U.kv(c, L.t("Capacitate estimată"), s.cap + " mAh");
        if (ch) {
            TextView v = U.kv(c, L.t("Încărcător"), s.label == null ? L.t("adaugă nume") : s.label);
            v.setTextColor(Draw.COPPER);
            View r = (View) v.getParent();
            r.setMinimumHeight(U.dp(this, 40));
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View w) { rename(s); } });
        }
        if (l.isEmpty()) U.note(pg, L.t("Graficele se păstrează 90 de zile."));
        else {
            chart(pg, l, 0, L.t("Putere"), "W", col);
            chart(pg, l, 1, L.t("Curent"), "mA", col);
            chart(pg, l, 2, L.t("Tensiune"), "V", col);
            chart(pg, l, 3, L.t("Temperatură"), "°C", col);
            chart(pg, l, 4, L.t("Nivel"), "%", col);
            if (ch) {
                String[] lab = new String[20];
                for (int i = 0; i < 20; i += 4) lab[i] = i * 5 + "%";
                U.chart(U.card(pg, L.t("Putere (W) în funcție de nivel")), 160).bars(Core.powerByLevel(l), lab, col, "");
            }
        }
        if (!s.open) {
            TextView del = U.button(this, L.t("Șterge sesiunea"), false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    new AlertDialog.Builder(SessionActivity.this).setTitle(L.t("Ștergi sesiunea?")).setNegativeButton(L.t("Renunță"), null)
                            .setPositiveButton(L.t("Șterge"), new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface x, int w) { db.delete(id); finish(); }
                            }).show();
                }
            });
            del.setTextColor(Draw.RED);
            pg.addView(del);
        }
        setContentView(sc);
    }

    private void rename(final Db.Session s) {
        Chargers.ask(this, L.t("Nume încărcător"), s.label, L.t("Renunță"), new Chargers.Pick() {
            @Override public void on(String t) { db.label(id, t.isEmpty() ? null : t); build(); }
        });
    }

    private void chart(LinearLayout pg, List<Core.Sample> l, int k, String title, String unit, int col) {
        int step = Math.max(1, l.size() / 600), n = (l.size() + step - 1) / step;
        double[] x = new double[n]; float[] y = new float[n];
        for (int i = 0; i < n; i++) {
            Core.Sample s = l.get(i * step);
            x[i] = s.t;
            y[i] = k == 0 ? s.watts() : k == 1 ? s.mA : k == 2 ? s.mV / 1000f : k == 3 ? s.dC / 10f : s.level;
        }
        U.chart(U.card(pg, title), 150).line(x, y, col, unit, U.time((long) x[0]), U.time((long) x[n - 1]),
                Math.max(1200000, 30000.0 * step * 2), k < 2);
    }
}
