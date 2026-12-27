package io.github.robex2005.miliamp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;

/** Alegerea numelui de incarcator: din cele folosite deja sau unul nou. */
final class Chargers {
    private Chargers() {}
    interface Pick { void on(String name); }

    /** name este gol daca utilizatorul sterge numele. */
    static void ask(final Activity a, String title, String now, String cancel, final Pick pick) {
        final List<String> known = Db.get(a).labels();
        LinearLayout box = U.col(a);
        int m = U.dp(a, 22);
        box.setPadding(m, m / 3, m, 0);
        final EditText e = new EditText(a);
        e.setSingleLine();
        e.setHint(L.t("ex. Samsung 45 W + cablu 5 A"));
        e.setText(now == null ? "" : now);
        ScrollView sc = new ScrollView(a);
        sc.addView(box);
        final AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(sc).setNegativeButton(cancel, null)
                .setPositiveButton(L.t("Salvează"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) { pick.on(Core.sameName(e.getText().toString(), known)); }
                }).create();
        if (!known.isEmpty()) {
            box.addView(U.text(a, L.t("Folosite deja"), 13, Draw.MUTED));
            for (final String k : known) {
                boolean on = k.equals(now);
                TextView t = U.text(a, k, 16, on ? Draw.COPPER : Draw.TEXT);
                if (on) U.bold(t);
                t.setSelected(on);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setMinHeight(U.dp(a, 48));
                U.tap(t, 0, new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); pick.on(k); } });
                box.addView(t, new LinearLayout.LayoutParams(-1, -2));
            }
            TextView t = U.text(a, L.t("Sau scrie un nume nou"), 13, Draw.MUTED);
            t.setPadding(0, U.dp(a, 12), 0, 0);
            box.addView(t);
        }
        box.addView(e);
        d.show();
    }
}
