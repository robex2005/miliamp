package io.github.robex2005.miliamp;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Stilurile AOD. Fundal negru si forme subtiri, ca sa ramana putini pixeli aprinsi. */
final class AodDraw {
    static final String[] STYLES = {"Inel", "Coloană", "Undă", "Segmente", "Puncte"};
    static final String[] CLOCKS = {"Subțire", "Normal", "Gros", "Fără"};
    static final String[] MAINS = {"Putere", "Curent", "Procent"};
    /** Informatiile de sub desen; ordinea este salvata in setari. */
    static final String[] INFO = {"Nimic", "Curent", "Putere", "Tensiune", "Temperatură", "Timp rămas", "Ora estimată", "Sesiunea curentă", "mAh în baterie"};
    /** 0 = culoarea aplicatiei, 1 = dupa nivel, restul fixe. */
    static final int[] COLORS = {0, 1, 0xFFE9945C, 0xFFE8C15A, 0xFFA9C47F, 0xFF7DBFB2, 0xFF8FB1E3, 0xFFC3A0DC, 0xFFE58FA5, 0xFFE6DED5};

    static final class Data {
        String hh = "", mm = "", date = "", leftShort = ""; int level; float watts, volts, temp; int mA, limit = 100; boolean plugged;
        float[] wave = new float[0]; String hint;
        int style, clock, main, color; float glow = 1, dim = 1; // setari
        int[] info = {3, 4, 5}; boolean names = true, showDate = true; int cc; String at = "", ses = ""; // cele trei locuri de sub desen
        float[] ax = new float[0], ay = ax;                  // centrele aplicatiilor
        int icons; Icons painter;                    // aplicatiile alese
        boolean torch, camera, torchOn;              // scurtaturi, prin apasare lunga
        float nx, ny, nu;                            // randul de aplicatii, pentru atingeri
        float tx, cx, ty, tu;                        // scurtaturile
        boolean byLevel = true;                      // cercul si barele isi iau culoarea din nivel
        int bar, col, white, soft;                        // calculate la desenare
    }
    static final int TORCH = -1, CAMERA = -2;
    interface Icons { void draw(Canvas c, int i, float cx, float cy, float size, int color); }

    private static final float STEP = 56;
    private static final int WHITE = 0xFFDCDEE1, DIM = 0xFF8B8F95, TRACK = 0xFF2A2C30;

    /** Culoarea c amestecata cu fundalul bg. */
    static int scale(int c, float k, int bg) {
        int r = 0xFF;
        for (int b = 16; b >= 0; b -= 8) r = r << 8 | Math.round((c >> b & 255) * k + (bg >> b & 255) * (1 - k));
        return r;
    }
    static int scale(int c, float k) {
        return 0xFF000000 | Math.round((c >> 16 & 255) * k) << 16 | Math.round((c >> 8 & 255) * k) << 8 | Math.round((c & 255) * k);
    }
    static int accent(int i, int level, boolean plugged) {
        if (i == 0) return Draw.AOD;
        if (i == 1) return Draw.level(level);
        return COLORS[i];
    }

    static void draw(Canvas c, float w, float h, Data a) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean tall = h > w, extra = a.icons > 0;
        float u = Math.min(w, h) / (tall ? 360f : 440f); // unitate relativa la latura mica
        float cx = tall ? w / 2 : w * .28f, cy = h * (tall ? .465f : .47f);
        a.col = scale(accent(a.color, a.level, a.plugged), a.glow * a.dim);
        a.bar = a.byLevel ? scale(Draw.level(a.level), a.glow * a.dim) : a.col;
        a.white = scale(WHITE, a.dim); a.soft = scale(DIM, a.dim);
        frame(c, p, w, cx, cy, u, a, tall);
        a.nu = 0;
        if (extra && a.painter != null) {
            a.nx = tall ? cx : w * .68f; a.ny = tall ? h * .42f + 338 * u : h * .5f + 145 * u; a.nu = u;
            if (a.ax.length != a.icons) { a.ax = new float[a.icons]; a.ay = new float[a.icons]; }
            for (int i = 0; i < a.icons; i++) {
                a.ax[i] = a.nx + STEP * u * (i - (a.icons - 1) / 2f);
                a.ay[i] = a.ny;
                a.painter.draw(c, i, a.ax[i], a.ay[i], 36 * u, a.white);
            }
        }
        a.tx = tall ? 36 * u : w - 84 * u; a.cx = tall ? w - 36 * u : w - 36 * u; a.ty = h - (tall ? 38 : 34) * u; a.tu = u;
        if (a.painter != null) {
            if (a.torch) a.painter.draw(c, TORCH, a.tx, a.ty, 22 * u, a.torchOn ? a.col : a.soft);
            if (a.camera) a.painter.draw(c, CAMERA, a.cx, a.ty, 22 * u, a.soft);
        }
        if (a.hint != null) t(c, p, a.hint, w / 2, h - (tall ? 34 : 22) * u, 13 * u, a.soft, Paint.Align.CENTER, false);
    }

    /** 0 subtire, 1 normal, 2 gros; familiile fara varianta subtire raman normale. */
    private static Typeface face(int w) {
        boolean own = Draw.family.equals("sans-serif");
        if (w == 2) return Typeface.create(own ? "sans-serif-medium" : Draw.family, 1);
        return Typeface.create(own && w == 0 ? "sans-serif-thin" : Draw.family.equals("sans-serif-condensed") && w == 0 ? "sans-serif-condensed-light" : Draw.family, 0);
    }

    /** Text in greutatea aleasa pentru ceas. */
    private static void clock(Canvas c, Paint p, Data a, String s, float x, float y, float size, int color, Paint.Align al) {
        p.setTypeface(face(a.clock));
        p.setTextSize(size); p.setColor(color); p.setTextAlign(al);
        c.drawText(s, x, y, p);
    }

    /**
     * Cadrul comun: ceasul deasupra, desenul stilului in mijloc, trei informatii la alegere si starea dedesubt.
     * Stilurile difera doar prin desen. In peisaj, textul trece in dreapta.
     */
    private static void frame(Canvas c, Paint p, float w, float cx, float cy, float u, Data a, boolean tall) {
        float tx = tall ? cx : w * .68f, top = tall ? cy - 196 * u : cy - 78 * u;
        if (a.clock != 3) clock(c, p, a, a.hh + ":" + a.mm, tx, top, (a.clock == 2 ? 66 : 74) * u, a.white, Paint.Align.CENTER);
        if (a.showDate) t(c, p, a.date, tx, top + 27 * u, 14 * u, a.soft, Paint.Align.CENTER, false);

        // desenul ocupa mereu zona cy ± 112; vx, vy: unde sta procentul
        boolean only = a.main == 2;
        float vx = cx, vy = cy + 9 * u;
        if (a.style == 0) ring(c, p, cx, cy, u, a);
        else if (a.style == 1) { column(c, p, cx - 78 * u, cy, u, a); vx = cx + 42 * u; }
        else { band(c, p, cx, cy, u, a); vy = cy + 62 * u; }
        clock(c, p, a, a.level + "%", vx, vy + (only ? 10 : 0) * u, 54 * u, a.white, Paint.Align.CENTER);
        if (!only) fit(c, p, a.main == 1 ? a.mA + " mA" : Draw.num(a.watts) + " W", vx, vy + 33 * u, 21 * u, a.col, 140 * u);

        int used = shown(a.main), m = 0;
        int[] k = new int[a.info.length];
        for (int q : a.info) {
            boolean twice = q == 0 || q == used;
            for (int i = 0; i < m; i++) twice |= k[i] == q;
            if (!twice) k[m++] = q;
        }
        float y = tall ? cy + 163 * u : cy + 6 * u, st = (tall ? 112 : 124) * u;
        for (int i = 0; i < m; i++) {
            float x = tx + st * (i - (m - 1) / 2f);
            fit(c, p, value(a, k[i]), x, y, 18 * u, a.white, st - 12 * u);
            if (a.names) fit(c, p, name(a, k[i]), x, y + 18 * u, 12.5f * u, a.soft, st - 8 * u);
        }
        String state = done(a) ? a.limit < 100 ? L.t("Încărcat la limita de ") + a.limit + "%" : L.t("Încărcat complet") : !a.plugged ? L.t("Pe baterie") : a.mA > 0 ? L.t("Se încarcă") : L.t("Conectat, fără încărcare");
        fit(c, p, only || done(a) ? state : state + "  ·  " + (a.main == 1 ? Draw.num(a.watts) + " W" : a.mA + " mA"), tx, y + 62 * u, 15 * u, a.col, 320 * u);
    }

    /** Informatia aflata deja pe randul principal. */
    static int shown(int main) { return main == 1 ? 1 : main == 0 ? 2 : -1; }

    private static boolean done(Data a) { return a.plugged && a.level >= a.limit; }
    private static String name(Data a, int k) {
        if (k == 5 && done(a)) return L.t("Încărcare");
        return L.t(k == 6 ? a.plugged ? a.limit < 100 ? a.limit + L.t("% la") : L.t("Plin la") : L.t("Gol la") : k == 7 ? L.t("În sesiune") : k == 8 ? L.t("În baterie") : INFO[k]);
    }
    private static String value(Data a, int k) {
        switch (k) {
            case 1: return a.mA + " mA";
            case 2: return Draw.num(a.watts) + " W";
            case 3: return Draw.num(a.volts) + " V";
            case 4: return Draw.num(a.temp) + " °C";
            case 5: return done(a) ? a.limit < 100 ? L.t("oprită") : L.t("completă") : dash(a.leftShort);
            case 6: return dash(a.at);
            case 7: return dash(a.ses);
            default: return a.cc > 0 ? a.cc + " mAh" : "—";
        }
    }
    private static String dash(String s) { return s.isEmpty() ? "—" : s; }

    /** Text centrat, micsorat daca nu incape. */
    private static void fit(Canvas c, Paint p, String s, float x, float y, float size, int color, float max) {
        p.setTypeface(face(1));
        p.setTextSize(size);
        float w = p.measureText(s);
        t(c, p, s, x, y, w > max ? size * max / w : size, color, Paint.Align.CENTER, false);
    }

    private static void ring(Canvas c, Paint p, float cx, float cy, float u, Data a) {
        float r = 108 * u;
        RectF o = new RectF(cx - r, cy - r, cx + r, cy + r);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(8 * u);
        p.setColor(TRACK); c.drawArc(o, 0, 360, false, p);
        p.setColor(a.bar); c.drawArc(o, -90, 360 * a.level / 100f, false, p);
        p.setStyle(Paint.Style.FILL);
    }

    /** Coloana verticala, umpluta de jos in sus. */
    private static void column(Canvas c, Paint p, float x, float cy, float u, Data a) {
        float half = 27 * u, top = cy - 108 * u, bot = cy + 108 * u, k = 14 * u;
        p.setColor(TRACK); c.drawRoundRect(new RectF(x - half, top, x + half, bot), k, k, p);
        if (a.level <= 0) return;
        float y = bot - Math.max(2 * k, (bot - top) * a.level / 100f);
        p.setColor(a.bar); c.drawRoundRect(new RectF(x - half, y, x + half, bot), k, k, p);
    }

    /** Unda, Segmente si Puncte: o banda lata deasupra procentului. */
    private static void band(Canvas c, Paint p, float cx, float cy, float u, Data a) {
        float l = cx - 136 * u, r = cx + 136 * u, top = cy - 98 * u, bot = cy - 14 * u;
        if (a.style == 2) {
            p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(2 * u);
            p.setColor(TRACK); c.drawLine(l, bot, r, bot, p);
            if (a.wave.length < 2) return;
            float max = 1;
            for (float v : a.wave) max = Math.max(max, Math.abs(v));
            Path q = new Path();
            for (int i = 0; i < a.wave.length; i++) {
                float x = l + (r - l) * i / (a.wave.length - 1), y = bot - 4 * u - (bot - 4 * u - top) * Math.abs(a.wave[i]) / max;
                if (i == 0) q.moveTo(x, y); else q.lineTo(x, y);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.5f * u); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(a.bar);
            c.drawPath(q, p);
            p.setStyle(Paint.Style.FILL);
        } else if (a.style == 3) {
            // baterie culcata: contur, borna in dreapta, 10 segmente a cate 10%; ultimul se umple partial
            float body = r - 11 * u, mid = (top + bot) / 2, in = 9 * u, gap = 5 * u;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * u); p.setColor(a.soft);
            c.drawRoundRect(new RectF(l + 1.5f * u, top + 1.5f * u, body, bot - 1.5f * u), 17 * u, 17 * u, p);
            p.setStyle(Paint.Style.FILL);
            c.drawRoundRect(new RectF(body + 5 * u, mid - 15 * u, r, mid + 15 * u), 3 * u, 3 * u, p);
            float x0 = l + in, st = (body + 1.5f * u - in - x0 + gap) / 10, z = st - gap;
            for (int i = 0; i < 10; i++) {
                float x = x0 + st * i, f = Math.max(0, Math.min(1, (a.level - i * 10) / 10f));
                RectF q = new RectF(x, top + in, x + z, bot - in);
                p.setColor(TRACK); c.drawRoundRect(q, 5 * u, 5 * u, p);
                if (f <= 0) continue;
                p.setColor(a.bar);
                c.save(); c.clipRect(x, top, x + z * f, bot);
                c.drawRoundRect(q, 5 * u, 5 * u, p);
                c.restore();
            }
        } else {
            // 100 de puncte, unul pentru fiecare procent, pe coloane
            float st = (r - l) / 20, sy = (bot - top) / 5;
            for (int i = 0; i < 100; i++) {
                float z = (i < a.level ? 4.5f : 2.2f) * u, x = l + st * (i / 5 + .5f), y = bot - sy * (i % 5 + .5f);
                p.setColor(i < a.level ? a.bar : TRACK);
                c.drawRoundRect(new RectF(x - z, y - z, x + z, y + z), z, z, p);
            }
        }
    }

    /** TORCH, CAMERA sau 0. */
    static int hitTool(Data a, float x, float y) {
        if (a.tu == 0 || Math.abs(y - a.ty) > 26 * a.tu) return 0;
        if (a.torch && Math.abs(x - a.tx) < 24 * a.tu) return TORCH;
        return a.camera && Math.abs(x - a.cx) < 24 * a.tu ? CAMERA : 0;
    }

    /** Indexul aplicatiei atinse sau -1. */
    static int hitApp(Data a, float x, float y) {
        if (a.nu == 0) return -1;
        for (int i = 0; i < a.ax.length; i++)
            if (Math.abs(x - a.ax[i]) <= STEP / 2 * a.nu && Math.abs(y - a.ay[i]) <= STEP / 2 * a.nu) return i;
        return -1;
    }

    private static void t(Canvas c, Paint p, String s, float x, float y, float size, int color, Paint.Align al, boolean thin) {
        t(c, p, s, x, y, size, color, al, thin, 0);
    }
    private static void t(Canvas c, Paint p, String s, float x, float y, float size, int color, Paint.Align al, boolean thin, float max) {
        p.setTypeface(face(thin ? 0 : 1));
        p.setTextSize(size); p.setColor(color); p.setTextAlign(al);
        if (max > 0 && p.measureText(s) > max) {
            int n = s.length();
            while (n > 1 && p.measureText(s.substring(0, n) + "…") > max) n--;
            if (Character.isHighSurrogate(s.charAt(n - 1))) n--;
            s = s.substring(0, n).trim() + "…";
        }
        c.drawText(s, x, y, p);
    }
}
