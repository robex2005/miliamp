package io.github.robex2005.miliamp;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.List;

/** Citeste bateria, inregistreaza sesiunile, trimite alarme si afiseaza fereastra flotanta. */
public final class BatteryService extends Service {
    interface Listener { void onSnap(Reader.Snap s); }

    /** Ultimele 5 minute, pentru graficul live. */
    static final ArrayDeque<Core.Sample> live = new ArrayDeque<Core.Sample>();
    static Reader.Snap last;
    /** Incarcat (complet sau pana la limita) de la ultima conectare. */
    static boolean charged;
    /** Limita dedusa din comportament, cand telefonul nu o spune: de cand sta pe loc si la cat. */
    private long holdFrom;
    private int holdAt, held;
    static Listener listener;
    static BatteryService running;

    private final Handler h = new Handler();
    private PowerManager.WakeLock wl;
    private SharedPreferences p;
    private Db db;
    private Db.Session cur;
    private long lastRec, lastNotif, lastWidget, screenMark;
    private static final int LIVE = 1, IDLE = 5;
    private int shownId;
    private boolean force, screenOn, firedHigh, firedLow, firedTemp;
    private TextView bubble;
    private PowerManager.WakeLock aodLock;

    private final Runnable aod = new Runnable() {
        @Override public void run() {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
            if (pm.isInteractive() || am.getMode() != android.media.AudioManager.MODE_NORMAL) return;
            openAod();
            h.postDelayed(wake, 1500);
        }
    };
    /** Rezerva, daca activitatea nu a reusit sa aprinda singura ecranul. */
    private final Runnable wake = new Runnable() {
        @SuppressWarnings("deprecation")
        @Override public void run() {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (AodActivity.current == null || pm.isInteractive()) return;
            try { pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "miliamp:aodwake").acquire(1000); }
            catch (RuntimeException e) { Log.w("MiliAmp", "wake", e); }
        }
    };

    private void openAod() {
        try {
            startActivity(new Intent(this, AodActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                    | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
        } catch (RuntimeException e) { Log.w("MiliAmp", "aod", e); }
    }
    private void closeAod() { h.removeCallbacks(aod); h.removeCallbacks(wake); if (AodActivity.current != null) AodActivity.current.finish(); }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            h.removeCallbacks(this);
            sample();
            h.postDelayed(this, interval());
        }
    };

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_USER_PRESENT.equals(a)) {
                if (AodActivity.current != null) AodActivity.current.unlocked();
                closeAod(); return;
            }
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                force = true; sample(); screenOn = false;
                // ecran stins din AOD (buton sau limita de timp): ramane stins
                if (AodActivity.current != null) closeAod();
                else if (last != null && AodActivity.wanted(BatteryService.this, last.plugged)) {
                    aodLock.acquire(5000);
                    h.removeCallbacks(aod); h.postDelayed(aod, 700);
                }
            }
            else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                if (!screenOn) { force = true; sample(); } // inchide intervalul cu ecranul oprit
                screenOn = true; screenMark = System.currentTimeMillis();
            }
            else if (Intent.ACTION_POWER_CONNECTED.equals(a)) connected();
            tick.run();
        }
    };

    static void start(Context c) { start(c, "app"); }
    /** by: cine a pornit monitorizarea, afisat in setari. */
    static void start(Context c, String by) {
        if (running == null) Compat.startFgs(c, new Intent(c, BatteryService.class).putExtra("by", by));
    }
    static boolean chargeOnly(Context c) { return Reader.prefs(c).getInt("notifMode", 0) == 1; }

    /** Doua notificari cu categorii separate: cea de pe baterie poate fi ascunsa din Android fara sa opreasca MiliAmp. */
    private void foreground(Reader.Snap s, boolean refresh) {
        int id = s.plugged || !chargeOnly(this) ? LIVE : IDLE;
        try {
            // schimbarea id-ului inlocuieste notificarea, fara ca serviciul sa iasa din prim-plan
            if (shownId != id) { startForeground(id, notification(s, id)); shownId = id; }
            else if (refresh) nm().notify(id, notification(s, id));
        } catch (RuntimeException e) { Log.w("MiliAmp", "foreground", e); }
    }

    private void channels() {
        Compat.channel(this, "live", L.t("Monitorizare"), 2);
        Compat.channel(this, "idle", L.t("Pe baterie (poate fi oprită)"), 2);
        Compat.channel(this, "alarm", L.t("Alarme baterie"), 4);
    }
    /** Dupa schimbarea temei, culorii sau limbii. */
    static void restyle() {
        if (running == null) return;
        running.channels();
        running.removeBubble();
        running.lastNotif = running.lastWidget = 0;
        poke();
    }

    /** Nivelul la inceputul sesiunii curente, -1 daca nu se inregistreaza. */
    static int sessionStart(boolean plugged) {
        Db.Session s = running == null ? null : running.cur;
        return s == null || (s.charging == 1) != plugged ? -1 : s.l0;
    }

    static void poke() { if (running != null) { running.applyBubble(); running.tick.run(); } }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        p = Reader.prefs(this);
        db = Db.get(this);
        Theme.load(this);
        channels();
        Reader.Snap first = Reader.read(this);
        int id0 = first == null || first.plugged || !chargeOnly(this) ? LIVE : IDLE;
        try { startForeground(id0, notification(first, id0)); shownId = id0; }
        catch (RuntimeException e) { Log.w("MiliAmp", "start", e); }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miliamp:charge");
        wl.setReferenceCounted(false);
        aodLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "miliamp:aod");
        aodLock.setReferenceCounted(false);
        screenOn = pm.isInteractive();
        screenMark = System.currentTimeMillis();
        cur = db.openSession();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_USER_PRESENT); f.addAction(Intent.ACTION_SCREEN_ON); f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_POWER_CONNECTED); f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(rx, f);
        db.prune();
        applyBubble();
        tick.run();
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        String by = i == null ? "sys" : i.getStringExtra("by");
        if (since == 0) {
            since = System.currentTimeMillis();
            p.edit().putString("startedBy", by == null ? "app" : by).putLong("startedAt", since).apply();
            // pornita de paznic cu incarcatorul deja conectat
            if ("watch".equals(by) && last != null && last.plugged) connected();
        }
        PlugJob.schedule(this);
        return START_STICKY;
    }
    private long since;

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        unregisterReceiver(rx);
        if (wl.isHeld()) wl.release();
        removeBubble();
        running = null;
        super.onDestroy();
    }

    private long interval() {
        // aliniat la schimbarea minutului, ca ceasul sa nu ramana in urma
        if (AodActivity.current != null)
            return Math.min(AodActivity.current.saving ? 60000 : 5000, 60050 - System.currentTimeMillis() % 60000);
        if (listener != null || (bubble != null && screenOn)) return 1000;
        if (last != null && last.plugged) return 10000;
        return screenOn ? 15000 : 60000;
    }

    private void sample() {
        Reader.Snap s = Reader.read(this);
        if (s == null) return;
        boolean flip = last != null && last.plugged != s.plugged;
        hold(s);
        last = s;
        charged = Core.charged(charged, s.plugged, s.s.level, s.limit);
        if (flip) live.clear();
        if (!s.stale) live.addLast(s.s);
        while (!live.isEmpty() && live.getFirst().t < s.s.t - 300000) live.removeFirst();
        if (s.plugged) wl.acquire(60000); else if (wl.isHeld()) wl.release();
        try { if (!s.stale) record(s); } catch (RuntimeException e) { Log.e("MiliAmp", "record", e); }
        alarms(s);
        long now = s.s.t;
        boolean refresh = flip || now - lastNotif >= 5000;
        if (refresh) lastNotif = now;
        foreground(s, refresh);
        if (flip || (screenOn && now - lastWidget >= 60000)) { lastWidget = now; Widgets.updateAll(this); }
        if (bubble != null) bubble.setVisibility(AodActivity.current != null ? View.GONE : View.VISIBLE);
        if (AodActivity.current != null) AodActivity.current.onSnap(s);
        if (bubble != null) bubble.setText(Draw.num(s.s.watts()) + " W\n" + s.s.mA + " mA · " + Draw.num(s.s.dC / 10f) + "°");
        if (listener != null) listener.onSnap(s);
    }

    /** Conectat, sanatos, la 80/85/90/95% si aproape fara curent timp de 5 minute: telefonul a oprit incarcarea. */
    private void hold(Reader.Snap s) {
        int k = Core.step(s.s.level);
        if (!s.plugged || s.limit < 100 || s.s.level > held + 1) held = 0;
        if (!s.plugged || s.limit < 100 || k == 0 || k != holdAt || s.health != 2 || Math.abs(s.s.mA) > 100) { holdFrom = s.s.t; holdAt = k; }
        else if (s.s.t - holdFrom >= 300000) held = Math.min(k, s.s.level);
        if (held > 0) s.limit = held;
    }

    private void record(Reader.Snap s) {
        int type = s.plugged ? 1 : 0;
        // o pauza mare (repornire, aplicatie oprita) incepe o sesiune noua
        if (cur != null && (cur.charging != type || s.s.t - cur.end > 3 * 3600000L)) {
            db.close(cur.id);
            cur = null; lastRec = 0; firedHigh = firedLow = false;
        }
        if (cur == null) {
            db.open(s.plugged, s.s, s.plug);
            cur = db.openSession();
            screenMark = s.s.t;
        }
        if (cur == null) return;
        long every = s.plugged ? 10000 : 30000;
        if (!force && s.s.t - lastRec < every - 500 && s.s.level == cur.l1) return;
        force = false;
        s.s.scr = screenOn ? 1 : 0;
        long scr = screenOn ? Math.max(0, s.s.t - screenMark) : 0;
        if (screenOn) screenMark = s.s.t;
        db.add(cur.id, s.s, scr);
        cur.end = s.s.t; cur.l1 = s.s.level;
        lastRec = s.s.t;
    }

    private void alarms(Reader.Snap s) {
        int hi = p.getInt("alHigh", 80), lo = p.getInt("alLow", 20), tp = p.getInt("alTemp", 42);
        if (s.plugged) firedLow = false; else firedHigh = false;
        if (s.plugged && hi > 0 && s.s.level >= hi && !firedHigh) {
            firedHigh = true;
            alarm(2, L.t("Bateria a ajuns la ") + s.s.level + "%", L.t("Poți scoate încărcătorul."));
        }
        if (!s.plugged && lo > 0 && s.s.level <= lo && !firedLow) {
            firedLow = true;
            alarm(3, L.t("Baterie la ") + s.s.level + "%", L.t("Pune telefonul la încărcat."));
        }
        if (tp > 0 && s.s.dC >= tp * 10 && !firedTemp) {
            firedTemp = true;
            alarm(4, L.t("Baterie caldă: ") + Draw.num(s.s.dC / 10f) + " °C", L.t("Lasă telefonul să se răcească."));
        } else if (s.s.dC < tp * 10 - 20) firedTemp = false;
    }

    private NotificationManager nm() { return (NotificationManager) getSystemService(NOTIFICATION_SERVICE); }

    private PendingIntent openApp() {
        return PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
    }

    private void alarm(int id, String t, String m) {
        nm().notify(id, Compat.builder(this, "alarm").setSmallIcon(R.drawable.ic_stat).setContentTitle(t)
                .setContentText(m).setAutoCancel(true).setColor(Draw.COPPER).setContentIntent(openApp()).build());
    }

    private Notification notification(Reader.Snap s, int id) {
        String t = L.t("MiliAmp pornește…"), m = "";
        if (s != null) {
            t = Draw.num(s.s.watts()) + " W · " + s.s.mA + " mA";
            m = s.s.level + "% · " + Draw.num(s.s.dC / 10f) + " °C · " + (s.atLimit() ? L.t("Încărcat la limita de ") + s.limit + "%" : Reader.plugName(s.plug));
        }
        return Compat.builder(this, id == IDLE ? "idle" : "live").setSmallIcon(R.drawable.ic_stat).setContentTitle(t).setContentText(m)
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setColor(Draw.COPPER)
                .setContentIntent(openApp())
                .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_stat),
                        L.t("Pornește AOD"), showAod()).build())
                .build();
    }

    private PendingIntent showAod() {
        return PendingIntent.getActivity(this, 1, new Intent(this, AodActivity.class).putExtra("preview", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_IMMUTABLE);
    }

    private void connected() {
        if (!p.getBoolean("dockAuto", false) || !Settings.canDrawOverlays(this)) return;
        if (p.getInt("aodFull", 0) == 1 && last != null && last.s.level >= last.limit) return;
        if (AodActivity.current == null) openAod();
    }

    // ---- fereastra flotanta ----
    void applyBubble() {
        boolean want = p.getBoolean("overlay", false) && Settings.canDrawOverlays(this);
        if (!want) { removeBubble(); return; }
        if (bubble != null) return;
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, 2038 /* APPLICATION_OVERLAY */,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = p.getInt("ovX", 40); lp.y = p.getInt("ovY", 200);
        final TextView v = new TextView(this);
        int d = Math.round(getResources().getDisplayMetrics().density);
        v.setPadding(12 * d, 7 * d, 12 * d, 7 * d);
        v.setTextSize(12); v.setTypeface(Theme.face(1)); v.setTextColor(Draw.TEXT); v.setText("…");
        GradientDrawable g = new GradientDrawable();
        g.setColor(Draw.BG & 0xFFFFFF | 0xE6000000); g.setCornerRadius(10 * d); g.setStroke(d, Draw.COPPER);
        v.setBackground(g);
        v.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            @Override public boolean onTouch(View w, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { dx = lp.x - e.getRawX(); dy = lp.y - e.getRawY(); }
                else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    lp.x = (int) (e.getRawX() + dx); lp.y = (int) (e.getRawY() + dy);
                    if (bubble != null) wm.updateViewLayout(v, lp);
                } else if (e.getAction() == MotionEvent.ACTION_UP)
                    p.edit().putInt("ovX", lp.x).putInt("ovY", lp.y).apply();
                return true;
            }
        });
        try { wm.addView(v, lp); bubble = v; }
        catch (RuntimeException e) { Log.w("MiliAmp", "overlay", e); }
    }

    private void removeBubble() {
        if (bubble == null) return;
        ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(bubble);
        bubble = null;
    }

    /** Curentul mediu din ultimele 5 minute. */
    static int avgMa() {
        if (live.isEmpty()) return 0;
        long s = 0;
        for (Core.Sample x : live) s += x.mA;
        return (int) (s / live.size());
    }
}
