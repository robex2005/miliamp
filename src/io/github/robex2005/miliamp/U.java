package io.github.robex2005.miliamp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Piese mici de interfata. */
final class U {
    private U() {}
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static String time(long t) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(t)); }
    static String date(long t) { return new SimpleDateFormat("d MMM, HH:mm", L.loc()).format(new Date(t)); }

    static String day(long t) { return new SimpleDateFormat("d MMM", L.loc()).format(new Date(t)); }
    static String dayLong(long t) {
        String s = new SimpleDateFormat("EEEE, d MMMM", L.loc()).format(new Date(t));
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView v = new TextView(c);
        v.setText(s); v.setTextSize(Theme.sp(sp)); v.setTypeface(Theme.face(1)); v.setTextColor(color);
        return v;
    }
    static TextView bold(TextView v) { v.setTypeface(Theme.face(2)); return v; }

    static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    static GradientDrawable shape(Context c, int color, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(c, 14));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static LinearLayout card(LinearLayout parent, String title) {
        Context c = parent.getContext();
        LinearLayout l = col(c);
        l.setBackground(shape(c, Draw.CARD, 0));
        int p = dp(c, 12);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(c, 8);
        parent.addView(l, lp);
        if (title != null) {
            TextView t = bold(text(c, title, 14, Draw.TEXT));
            t.setPadding(0, 0, 0, dp(c, 6));
            l.addView(t);
        }
        return l;
    }

    static void tap(View v, int color, View.OnClickListener l) {
        Context c = v.getContext();
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888), shape(c, color, 0), shape(c, -1, 0)));
        v.setOnClickListener(l);
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView v = bold(text(c, s, 13.5f, primary ? Draw.ON : Draw.TEXT));
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(c, 40));
        v.setPadding(dp(c, 12), dp(c, 5), dp(c, 12), dp(c, 5));
        tap(v, primary ? Draw.COPPER : Draw.LINE, l);
        return v;
    }

    /** Rand eticheta - valoare. Intoarce campul valorii. */
    static TextView kv(LinearLayout parent, String k, String v) {
        Context c = parent.getContext();
        LinearLayout r = row(c);
        r.setPadding(0, dp(c, 3), 0, dp(c, 3));
        r.addView(text(c, k, 13, Draw.MUTED), new LinearLayout.LayoutParams(0, -2, 1));
        TextView t = bold(text(c, v, 13, Draw.TEXT));
        t.setGravity(Gravity.RIGHT);
        r.addView(t);
        parent.addView(r);
        return t;
    }

    static LinearLayout.LayoutParams weight(Context c, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.leftMargin = dp(c, left);
        return p;
    }

    static void note(LinearLayout parent, String s) {
        TextView t = text(parent.getContext(), s, 12, Draw.MUTED);
        t.setPadding(0, dp(parent.getContext(), 4), 0, 0);
        parent.addView(t);
    }

    static final class Chart extends View {
        private double[] x; private float[] y; private String[] lab; private int color; private String unit, l, r;
        private double gap; private boolean zero, bars;
        int sel = -1;
        Chart(Context c) { super(c); }
        void line(double[] x, float[] y, int color, String unit, String l, String r, double gap, boolean zero) {
            this.x = x; this.y = y; this.color = color; this.unit = unit; this.l = l; this.r = r; this.gap = gap; this.zero = zero;
            bars = false; invalidate();
        }
        void bars(float[] y, String[] lab, int color, String unit) {
            this.y = y; this.lab = lab; this.color = color; this.unit = unit; bars = true; invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            if (y == null) return;
            float d = getResources().getDisplayMetrics().density;
            if (bars) Draw.bars(c, getWidth(), getHeight(), d, y, lab, color, unit, sel);
            else Draw.line(c, getWidth(), getHeight(), d, x, y, color, unit, l, r, gap, zero);
        }
    }
    /** Rand cu eticheta, valoare si rigla. */
    static final class Gauge extends LinearLayout {
        final TextView val; private final View strip; private float f; private int color;
        Gauge(LinearLayout parent, String name, OnClickListener l) {
            super(parent.getContext());
            Context c = parent.getContext();
            setOrientation(VERTICAL);
            setPadding(0, dp(c, 4), 0, dp(c, 5));
            val = kv(this, name, "—");
            val.setTextSize(Theme.sp(15));
            strip = new View(c) {
                @Override protected void onDraw(Canvas q) { Draw.bar(q, getWidth(), getHeight(), f, color); }
            };
            LayoutParams lp = new LayoutParams(-1, dp(c, 6));
            lp.topMargin = dp(c, 2);
            addView(strip, lp);
            setOnClickListener(l);
            parent.addView(this);
        }
        void set(String v, float frac, int col) { val.setText(v); f = Math.max(0, Math.min(1, frac)); color = col; strip.invalidate(); }
    }

    static Chart chart(LinearLayout parent, int h) {
        Chart c = new Chart(parent.getContext());
        parent.addView(c, new LinearLayout.LayoutParams(-1, dp(parent.getContext(), h)));
        return c;
    }
}
