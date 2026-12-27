package io.github.robex2005.miliamp;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.view.View;

/** Tema, culoarea aplicatiei si limba. Culorile stau in Draw, folosite de ecrane si widgeturi. */
final class Theme {
    private Theme() {}
    static final String[] THEMES = {"Ca sistemul", "Întunecată", "Neagră (OLED)", "Luminoasă"};
    static final String[] LANGS = {"Ca sistemul", "Română", "English"};
    static final String[] ACCENTS = {"Cupru", "Miere", "Salvie", "Turcoaz", "Azur", "Liliac", "Trandafir", "Nisip"};
    static final int[] DARK = {0xFFE9945C, 0xFFE8C15A, 0xFFA9C47F, 0xFF7DBFB2, 0xFF8FB1E3, 0xFFC3A0DC, 0xFFE58FA5, 0xFFE6DED5};
    static final int[] LIGHT = {0xFFA8521F, 0xFF86630A, 0xFF55742A, 0xFF2E7F72, 0xFF2F62AE, 0xFF7B4BA3, 0xFFB03A5B, 0xFF5E5348};
    private static final int[] SD = {R.style.D0, R.style.D1, R.style.D2, R.style.D3, R.style.D4, R.style.D5, R.style.D6, R.style.D7};
    private static final int[] SL = {R.style.L0, R.style.L1, R.style.L2, R.style.L3, R.style.L4, R.style.L5, R.style.L6, R.style.L7};
    static boolean light;

    static final String[] SIZES = {"Foarte mic", "Mic", "Normal", "Mare", "Foarte mare"};
    private static final float[] SCALE = {.85f, .92f, 1, 1.06f, 1.14f};
    /** Doar fonturi aflate deja in Android; "Al telefonului" urmeaza fontul ales in sistem. */
    static final String[] FONTS = {"Al telefonului", "Îngust", "Cu serife", "Monospațiat", "Scris de mână"};
    private static final String[] FAMILY = {"sans-serif", "sans-serif-condensed", "serif", "monospace", "casual"};
    private static float size = 1;

    static float sp(float v) { return v * size; }
    /** weight: 0 subtire, 1 normal, 2 accentuat. */
    static android.graphics.Typeface face(int weight) {
        boolean own = Draw.family.equals("sans-serif"), narrow = Draw.family.equals("sans-serif-condensed");
        if (weight == 1) return android.graphics.Typeface.create(Draw.family, 0);
        if (weight == 0) return android.graphics.Typeface.create(own ? "sans-serif-light" : narrow ? "sans-serif-condensed-light" : Draw.family, 0);
        return android.graphics.Typeface.create(own ? "sans-serif-medium" : narrow ? "sans-serif-condensed-medium" : Draw.family, own || narrow ? 0 : 1);
    }

    static void load(Context c) {
        SharedPreferences p = Reader.prefs(c);
        Configuration k = c.getResources().getConfiguration();
        int l = p.getInt("lang", 0), t = p.getInt("theme", 1), a = p.getInt("accent", 0);
        size = SCALE[p.getInt("fontSize", 2)];
        Draw.font = size;
        Draw.family = FAMILY[p.getInt("font", 0)];
        L.en = l == 2 || (l == 0 && !"ro".equals(k.locale.getLanguage()));
        light = t == 3 || (t == 0 && (k.uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES);
        int[] set = light ? LIGHT : DARK;
        Draw.COPPER = set[a];
        Draw.TEAL = set[a]; // aceeasi culoare la incarcare si pe baterie
        Draw.AOD = DARK[a];
        int k0 = set[a];
        if (light) {
            Draw.BG = mix(0xFFF3F4F6, k0, .05f); Draw.CARD = 0xFFFFFFFF; Draw.LINE = mix(0xFFDFE1E5, k0, .10f); Draw.TEXT = 0xFF1C1D20;
            Draw.MUTED = 0xFF5D6168; Draw.RED = 0xFFB93424; Draw.ON = 0xFFFFFFFF;
        } else {
            boolean black = t == 2;
            Draw.BG = black ? 0xFF000000 : mix(0xFF101114, k0, .03f); Draw.CARD = mix(black ? 0xFF111214 : 0xFF1B1C20, k0, .05f);
            Draw.LINE = mix(black ? 0xFF26282C : 0xFF303237, k0, .10f); Draw.TEXT = 0xFFF1F2F4;
            Draw.MUTED = 0xFFA8ACB3; Draw.RED = 0xFFF0705E; Draw.ON = 0xFF101114;
        }
    }
    private static int mix(int a, int b, float f) {
        int r = 0xFF;
        for (int k = 16; k >= 0; k -= 8) r = r << 8 | Math.round((a >> k & 255) * (1 - f) + (b >> k & 255) * f);
        return r;
    }

    /** Inainte de super.onCreate. */
    static void apply(Activity a) {
        load(a);
        a.setTheme(light ? R.style.AppLight : R.style.App);
        a.getTheme().applyStyle((light ? SL : SD)[Reader.prefs(a).getInt("accent", 0)], true);
    }

    /** Dupa super.onCreate. */
    static void bars(Activity a) {
        a.getWindow().setBackgroundDrawable(new ColorDrawable(Draw.BG));
        a.getWindow().setStatusBarColor(Draw.BG);
        a.getWindow().setNavigationBarColor(a instanceof MainActivity ? Draw.CARD : Draw.BG);
        a.getWindow().getDecorView().setSystemUiVisibility(light ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10 /* LIGHT_NAVIGATION_BAR */ : 0);
    }
}
