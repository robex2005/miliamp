package io.github.robex2005.miliamp;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;

/** Citeste starea bateriei si corecteaza diferentele dintre producatori. */
final class Reader {
    static final class Snap {
        Core.Sample s; boolean plugged, stale; int plug, status, health, cycles, limit = 100; String tech;
        /** Oprit la limita stabilita in telefon, sub 100%. */
        boolean atLimit() { return plugged && limit < 100 && s.level >= limit; }
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("miliamp", 0); }

    static Snap read(Context c) {
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return null;
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        SharedPreferences p = prefs(c);
        Snap r = new Snap();
        r.plug = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        r.plugged = r.plug != 0;
        r.status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 1);
        r.health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 1);
        r.cycles = i.getIntExtra("android.os.extra.CYCLE_COUNT", -1);
        r.tech = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        r.limit = Core.limit(global(c, "protect_battery"), global(c, "battery_protection_threshold"));
        int scale = Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale;
        int mV = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        if (mV > 0 && mV < 100) mV *= 1000;
        int dC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);

        long raw = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (raw == Long.MIN_VALUE || raw == Integer.MIN_VALUE || raw == Integer.MAX_VALUE) raw = 0;
        if (Core.looksMicro(raw) && !p.getBoolean("seenMicro", false)) p.edit().putBoolean("seenMicro", true).apply();
        // imediat dupa scoatere, curentul poate ramane pozitiv cateva secunde: cerem confirmari repetate
        if (!r.plugged && raw != 0) {
            int n = p.getInt("posCount", 0);
            int m = raw > 0 ? Math.min(20, n + 1) : 0;
            if (m != n) p.edit().putInt("posCount", m).apply();
            boolean pos = p.getBoolean("seenPos", false);
            if (m >= 20 && !pos) p.edit().putBoolean("seenPos", true).apply();
            else if (raw < 0 && pos) p.edit().putBoolean("seenPos", false).apply();
        }
        int unit = p.getInt("unit", 0); // 0 auto, 1 uA, 2 mA
        boolean micro = unit == 1 || (unit == 0 && p.getBoolean("seenMicro", false));
        int mA = Core.normalize(raw, micro, p.getInt("mult", 1), r.plugged, p.getBoolean("seenPos", false));
        r.stale = Core.stale(raw, r.plugged, p.getBoolean("seenPos", false));
        if (r.stale) mA = 0;
        int cc = Core.counterToMah(bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER));
        r.s = new Core.Sample(System.currentTimeMillis(), level, mA, mV, dC, cc);
        return r;
    }

    private static int global(Context c, String key) {
        try { return android.provider.Settings.Global.getInt(c.getContentResolver(), key, -1); }
        catch (RuntimeException e) { return -1; } // cheie interzisa pe unele versiuni
    }
    /** Starea in cuvinte, aceeasi peste tot. */
    static String state(Snap s, String idle) {
        if (s.atLimit()) return L.t("Încărcat la limita de ") + s.limit + "%";
        return s.status == BatteryManager.BATTERY_STATUS_FULL ? L.t("Plină") : !s.plugged ? idle
                : s.s.mA > 0 ? L.t("Se încarcă") : L.t("Conectat, fără încărcare");
    }

    /** Capacitatea din fabrica: valoarea introdusa de utilizator sau cea declarata de producator. */
    static int designMah(Context c) {
        int m = prefs(c).getInt("design", 0);
        if (m > 0) return m;
        try {
            Class<?> k = Class.forName("com.android.internal.os.PowerProfile");
            Object o = k.getConstructor(Context.class).newInstance(c);
            double d = (Double) k.getMethod("getBatteryCapacity").invoke(o);
            return d >= 1000 ? (int) Math.round(d) : 0;
        } catch (Throwable e) { return 0; }
    }

    static String plugName(int p) {
        switch (p) {
            case BatteryManager.BATTERY_PLUGGED_AC: return L.t("Priză");
            case BatteryManager.BATTERY_PLUGGED_USB: return "USB";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS: return "Wireless";
            case 8: return "Dock";
            default: return L.t("Baterie");
        }
    }

    static String healthName(int h) {
        switch (h) {
            case 2: return L.t("Bună"); case 3: return L.t("Supraîncălzită"); case 4: return L.t("Defectă");
            case 5: return L.t("Supratensiune"); case 6: return L.t("Eroare"); case 7: return L.t("Rece");
            default: return L.t("Necunoscută");
        }
    }
}
