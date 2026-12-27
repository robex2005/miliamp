package io.github.robex2005.miliamp;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.Locale;

/** Desenarea graficelor, comuna pentru ecrane si widgeturi. */
final class Draw {
    static float font = 1;
    static String family = "sans-serif";

    /** Setate de Theme. COPPER este culoarea aplicatiei, TEAL cea pentru functionarea pe baterie. */
    static int BG = 0xFF15110F, CARD = 0xFF221B17, LINE = 0xFF3A302A, TEXT = 0xFFF4EBE1, MUTED = 0xFFB0A397, ON = 0xFF15110F,
            COPPER = 0xFFE9945C, TEAL = 0xFF7DBFB2, RED = 0xFFF0705E, AOD = 0xFFE9945C;

    static String num(float v) {
        float a = Math.abs(v);
        return String.format(Locale.US, a >= 100 ? "%.0f" : a >= 10 ? "%.1f" : "%.2f", v).replace('.', L.dot());
    }

    /** x crescator; y poate contine NaN. breakGap: distanta pe x peste care linia se intrerupe. */
    static void line(Canvas c, float w, float h, float d, double[] x, float[] y, int color, String unit,
                     String left, String right, double breakGap, boolean zero) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (float v : y) if (!Float.isNaN(v)) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
        p.setTextSize(11 * d * font); p.setTypeface(Typeface.create(family, 0));
        if (x.length < 2 || lo > hi) {
            p.setColor(MUTED); p.setTextAlign(Paint.Align.CENTER);
            c.drawText(L.t("Se adună date…"), w / 2, h / 2, p);
            return;
        }
        if (zero) { lo = Math.min(0, lo); hi = Math.max(0, hi); }
        float pad = Math.max((hi - lo) * 0.12f, Math.max(Math.abs(hi) * 0.01f, 0.01f));
        if (!(zero && lo == 0)) lo -= pad;
        if (!(zero && hi == 0)) hi += pad;
        float top = 8 * d, bot = h - (left == null ? 6 * d : 20 * d), l = 0, r = w - (unit.length() > 2 ? 64 : 50) * d;
        p.setStrokeWidth(d);
        for (int i = 0; i <= 2; i++) {
            float gy = top + (bot - top) * i / 2f;
            p.setColor(LINE); c.drawLine(l, gy, r, gy, p);
            p.setColor(MUTED); p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(num(hi - (hi - lo) * i / 2f) + (i == 0 ? " " + unit : ""), w, gy + 4 * d, p);
        }
        if (left != null) {
            p.setTextAlign(Paint.Align.LEFT); c.drawText(left, l, h - 4 * d, p);
            p.setTextAlign(Paint.Align.RIGHT); c.drawText(right, r, h - 4 * d, p);
        }
        double x0 = x[0], xr = Math.max(1e-9, x[x.length - 1] - x[0]);
        float base = top + (hi - Math.max(lo, Math.min(hi, 0))) / (hi - lo) * (bot - top);
        if (!zero) base = bot;
        Path path = new Path(), fill = new Path();
        boolean pen = false; float px = 0; double lastX = 0;
        for (int i = 0; i < x.length; i++) {
            if (Float.isNaN(y[i])) continue;
            float cx = l + (float) ((x[i] - x0) / xr) * (r - l), cy = top + (hi - y[i]) / (hi - lo) * (bot - top);
            if (pen && x[i] - lastX > breakGap) { fill.lineTo(px, base); fill.close(); pen = false; }
            if (!pen) { path.moveTo(cx, cy); fill.moveTo(cx, base); fill.lineTo(cx, cy); pen = true; }
            else { path.lineTo(cx, cy); fill.lineTo(cx, cy); }
            px = cx; lastX = x[i];
        }
        if (pen) { fill.lineTo(px, base); fill.close(); }
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, top, 0, bot, (color & 0xFFFFFF) | 0x55000000, (color & 0xFFFFFF) | 0x08000000, Shader.TileMode.CLAMP));
        c.drawPath(fill, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * d); p.setColor(color);
        p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Mini-grafic pentru dale: linie cu punct la valoarea curenta. */
    static void spark(Canvas c, float w, float h, float d, float[] y, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE, m = 4 * d;
        for (float v : y) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
        p.setStrokeWidth(2 * d); p.setStrokeCap(Paint.Cap.ROUND);
        if (y.length < 2) { p.setColor(LINE); c.drawLine(m, h / 2, w - m, h / 2, p); return; }
        // variatiile foarte mici raman aproape plate
        float min = Math.max(Math.abs(hi) * .03f, .001f), mid = (hi + lo) / 2, r = Math.max(hi - lo, min);
        Path q = new Path(); float cx = 0, cy = 0;
        for (int i = 0; i < y.length; i++) {
            cx = m + (w - 2 * m) * i / (y.length - 1); cy = h / 2 - (y[i] - mid) / r * (h - 2 * m);
            if (i == 0) q.moveTo(cx, cy); else q.lineTo(cx, cy);
        }
        p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color);
        c.drawPath(q, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(cx - 3.5f * d, cy - 3.5f * d, cx + 3.5f * d, cy + 3.5f * d), 3.5f * d, 3.5f * d, p);
    }

    private static final int[] STOPS = {0xFFF0705E, 0xFFF0705E, 0xFFF0A04E, 0xFFE8C858, 0xFFA5CC66, 0xFF63C27A};

    /** Culoarea nivelului, continua: rosu pana la 20%, portocaliu, galben, verde spre 100%. */
    static int level(float l) {
        float x = Math.max(0, Math.min(100, l)) / 20;
        int i = Math.min(4, (int) x);
        return AodDraw.scale(STOPS[i + 1], x - i, STOPS[i]);
    }
    /** Varianta pentru ecranele aplicatiei: mai inchisa pe tema luminoasa. */
    static int levelUi(float l) { return (TEXT & 255) < 128 ? AodDraw.scale(level(l), .74f) : level(l); }
    /** 25 °C verde, 45 °C rosu. */
    static int heatUi(float c) { return levelUi(100 - (c - 25) * 4); }

    /** Bara plina, fara intreruperi. */
    static void bar(Canvas c, float w, float h, float f, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(LINE);
        c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
        if (f <= 0) return;
        p.setColor(color);
        c.drawRoundRect(new RectF(0, 0, Math.max(h, w * Math.min(1, f)), h), h / 2, h / 2, p);
    }

    /** sel: bara aleasa; doar ea isi arata valoarea. */
    static void bars(Canvas c, float w, float h, float d, float[] v, String[] lab, int color, String unit, int sel) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(11 * d * font); p.setTypeface(Typeface.create(family, 0)); p.setTextAlign(Paint.Align.CENTER);
        float max = 0;
        for (float x : v) if (!Float.isNaN(x)) max = Math.max(max, x);
        float top = 20 * d, bot = h - 20 * d, step = w / v.length;
        p.setColor(LINE); p.setStrokeWidth(d); c.drawLine(0, bot, w, bot, p);
        for (int i = 0; i < v.length; i++) {
            float cx = step * (i + .5f);
            if (lab[i] != null) { p.setColor(sel == i ? color : MUTED); c.drawText(lab[i], cx, h - 4 * d, p); }
            if (Float.isNaN(v[i]) || v[i] <= 0 || max <= 0) continue;
            float y = bot - (bot - top) * v[i] / max, bw = Math.min(step * .34f, 14 * d);
            int day = unit.equals("%") ? levelUi(v[i]) : color;
            p.setColor(sel < 0 || sel == i ? day : AodDraw.scale(day, .42f, CARD));
            c.drawRoundRect(new RectF(cx - bw, y, cx + bw, bot), 3 * d, 3 * d, p);
            if (sel == i || (sel < 0 && v[i] == max)) { p.setColor(TEXT); c.drawText(v[i] >= 10 ? Math.round(v[i]) + unit : num(v[i]) + unit, cx, y - 5 * d, p); }
        }
    }
}
