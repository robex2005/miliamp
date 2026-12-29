package io.github.robex2005.miliamp;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Ecran mereu aprins cu datele bateriei, afisat peste ecranul de blocare. */
public final class AodActivity extends Activity implements SensorEventListener {
    /** Mod: 0 oprit, 1 la incarcare, 2 mereu. */
    static final String[] MODES = {"Oprit", "La încărcare", "Mereu"};
    static final String[] LIMIT = {"Niciodată", "10 minute", "30 de minute", "1 oră"};
    static final String[] HOURS = {"Tot timpul", "22:00 – 07:00", "23:00 – 07:00", "07:00 – 23:00"};
    private static final int[][] SPAN = {{0, 24}, {22, 7}, {23, 7}, {7, 23}};
    private static final int[] LIMIT_MIN = {0, 10, 30, 60};
    /** Ce face AOD-ul cand bateria ajunge la 100% sau la limita din telefon. */
    static final String[] AT_FULL = {"Rămâne", "Dispare"};
    static final String[] WAITS = {"30 de secunde", "1 minut", "5 minute", "15 minute", "Niciodată"};
    private static final int[] WAIT_SEC = {30, 60, 300, 900, 0};
    static AodActivity current;
    boolean saving;
    private String torchId;

    /** Setarile de aspect, comune cu previzualizarea din aplicatie. */
    static void configure(SharedPreferences p, AodDraw.Data d) {
        d.style = p.getInt("aodStyle", 0); d.clock = p.getInt("aodClock", 0); d.main = p.getInt("aodMain", 0);
        d.showDate = p.getBoolean("aodDate", true); d.color = p.getInt("aodColor", 0);
        d.glow = p.getInt("aodGlow", 100) / 100f;
        d.info = new int[]{p.getInt("aodI1", 3), p.getInt("aodI2", 4), p.getInt("aodI3", 5)}; d.names = p.getBoolean("aodNames", true);
        d.byLevel = p.getBoolean("aodLevelColor", true);
        d.torch = p.getBoolean("aodTorch", false); d.camera = p.getBoolean("aodCam", false);
    }
    static void now(AodDraw.Data d) {
        Date n = new Date();
        d.hh = new SimpleDateFormat("HH", Locale.US).format(n);
        d.mm = new SimpleDateFormat("mm", Locale.US).format(n);
        d.date = new SimpleDateFormat("EEEE, d MMMM", L.loc()).format(n);
    }
    private static String clockAt(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(System.currentTimeMillis() + ms)); }
    /** Valorile reale ale bateriei, comune AOD-ului si previzualizarii din aplicatie. */
    static void fill(Context c, AodDraw.Data data, Reader.Snap s, int full) {
        now(data);
        data.level = s.s.level; data.watts = s.s.watts(); data.mA = s.s.mA;
        data.volts = s.s.mV / 1000f; data.temp = s.s.dC / 10f; data.plugged = s.plugged; data.limit = s.limit;
        int avg = BatteryService.avgMa();
        long ms = -1;
        if (s.plugged && s.s.level < s.limit) {
            // estimarea Android nu spune pana la ce nivel, deci cu limita calculam noi
            if (s.limit == 100) ms = Compat.chargeTimeRemaining((BatteryManager) c.getSystemService(BATTERY_SERVICE));
            if (ms <= 0 && avg > 0) ms = Core.timeTo(s.s.level, s.limit, avg, full);
        } else if (!s.plugged && avg < 0) ms = Core.timeTo(s.s.level, 0, avg, full);
        data.leftShort = ms <= 0 ? "" : Core.dur(ms);
        data.at = ms <= 0 ? "" : clockAt(ms);
        data.cc = s.s.ccMah;
        int from = BatteryService.sessionStart(s.plugged), diff = s.s.level - from;
        data.ses = from < 0 ? "" : (diff > 0 ? "+" : diff < 0 ? "−" : "") + Math.abs(diff) + "%";
        float[] w = new float[BatteryService.live.size()];
        int i = 0;
        for (Core.Sample q : BatteryService.live) w[i++] = q.watts();
        data.wave = w;
    }

    /** Reporneste cronometrele de economisire si estompare la fiecare atingere. */
    private void touched() {
        boolean was = saving;
        saving = false;
        dimming = false; dim = 0; apply(true);
        if (was) BatteryService.poke();
        h.removeCallbacks(save); h.removeCallbacks(dimmer);
        if (p.getBoolean("aodSave", true)) h.postDelayed(save, 30000);
        int m = WAIT_SEC[p.getInt("aodWait", 1)];
        if (m > 0) h.postDelayed(dimmer, m * 1000L);
    }
    private final Runnable save = new Runnable() { @Override public void run() { saving = true; } };
    private final Runnable dimmer = new Runnable() { @Override public void run() { dimming = true; h.removeCallbacks(ramp); ramp.run(); } };

    // ---- luminozitate ----
    private boolean auto, dimming, unlocking, lit;
    private float room, roomTarget, dim, shown;
    /** Ruleaza doar cat timp se schimba ceva: estompare in 2 secunde, lumina camerei netezita pe cateva secunde. */
    private final Runnable ramp = new Runnable() {
        @Override public void run() {
            if (dimming && dim < 1) dim = Math.min(1, dim + .05f);
            room += (roomTarget - room) * .06f;
            if (Math.abs(roomTarget - room) < .005f) room = roomTarget;
            boolean more = room != roomTarget || (dimming && dim < 1);
            apply(!more); // ultimul pas se aplica exact
            if (more) h.postDelayed(this, 100);
        }
    };
    private void apply(boolean force) {
        float l = Core.aodLevel(auto, p.getInt("aodMin", 2), p.getInt("aodMax", 30), p.getInt("aodFix", 8), room, dim, p.getInt("aodKeep", 40));
        if (unlocking || (!force && Math.abs(l - shown) < .02f * Math.max(1, shown))) return;
        shown = l;
        brightness(Math.max(1, l) / 100);
        // ecranul nu coboara sub 1%: de acolo se inchid culorile
        data.dim = Math.max(.1f, Math.min(1, l));
        face.invalidate();
    }
    private void onLight(float lux) {
        float f = Core.ambient(lux);
        if (!lit) { lit = true; room = roomTarget = f; apply(true); return; }
        if (Math.abs(f - roomTarget) < .04f) return; // variatii mici, inclusiv lumina propriului ecran
        roomTarget = f;
        h.removeCallbacks(ramp); ramp.run();
    }
    private final Runnable relock = new Runnable() { @Override public void run() { unlocking = false; apply(true); } };
    private final CameraManager.TorchCallback torchCb = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String id, boolean on) {
            if (id.equals(torchId)) { data.torchOn = on; face.invalidate(); }
        }
    };

    private void setupTools() {
        if (!data.torch) return;
        try {
            CameraManager m = (CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : m.getCameraIdList()) {
                CameraCharacteristics k = m.getCameraCharacteristics(id);
                Integer face = k.get(CameraCharacteristics.LENS_FACING);
                if (Boolean.TRUE.equals(k.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)) && face != null
                        && face == CameraCharacteristics.LENS_FACING_BACK) { torchId = id; break; }
            }
            if (torchId != null) m.registerTorchCallback(torchCb, h);
        } catch (Exception e) { Log.w("MiliAmp", "torch", e); }
        data.torch = torchId != null;
    }

    private void tool(int k) {
        face.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        try {
            if (k == AodDraw.TORCH) ((CameraManager) getSystemService(CAMERA_SERVICE)).setTorchMode(torchId, !data.torchOn);
            else {
                boolean locked = ((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
                startActivity(new Intent(locked ? "android.media.action.STILL_IMAGE_CAMERA_SECURE" : "android.media.action.STILL_IMAGE_CAMERA"));
                finish();
            }
        } catch (Exception e) { Log.w("MiliAmp", "tool", e); hint(L.t("Nu este disponibil acum")); }
    }

    private final Handler h = new Handler();
    private final AodDraw.Data data = new AodDraw.Data();
    private SharedPreferences p;
    private Face face;
    private boolean covered, gone, preview, plugged0;
    private IconPainter icons;
    private float dx, dy;
    private IconPainter.App waiting;
    private long waitingAt;
    private int full;

    private final Runnable hide = new Runnable() { @Override public void run() { covered = true; face.invalidate(); } };
    private final Runnable noHint = new Runnable() { @Override public void run() { data.hint = null; face.invalidate(); } };
    /** Nu inchide ecranul brusc: il lasa sa se stinga singur, iar serviciul inchide AOD-ul. */
    private final Runnable expire = new Runnable() {
        @Override public void run() { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); }
    };

    private static boolean hiddenAtFull(Context c, boolean plugged) {
        return plugged && BatteryService.charged && Reader.prefs(c).getInt("aodFull", 0) == 1;
    }
    /** Ecran negru imediat, apoi se stinge singur. Inchiderea directa ar aprinde ecranul de blocare. */
    private void vanish(boolean on) {
        if (gone == on) return;
        gone = on;
        if (on) { getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); dimming = true; dim = 1; }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        apply(true);
    }

    static boolean wanted(Context c, boolean plugged) {
        int m = Reader.prefs(c).getInt("aod", 0);
        int now = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (!Core.inHours(now, SPAN[Reader.prefs(c).getInt("aodHours", 0)])) return false;
        if (hiddenAtFull(c, plugged)) return false;
        return (m == 2 || (m == 1 && plugged)) && Settings.canDrawOverlays(c);
    }

    @Override protected void onCreate(Bundle b) {
        Theme.load(this);
        super.onCreate(b);
        current = this;
        p = Reader.prefs(this);
        configure(p, data);
        setupTools();
        preview = getIntent().getBooleanExtra("preview", false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        int f = Db.get(this).measuredFull();
        full = f > 0 ? f : Reader.designMah(this);
        face = new Face(this);
        face.setBackgroundColor(0xFF000000);
        auto = p.getBoolean("aodAuto", true) && ((SensorManager) getSystemService(SENSOR_SERVICE)).getDefaultSensor(Sensor.TYPE_LIGHT) != null;
        apply(true); // pana la prima citire: nivelul de intuneric
        final GestureDetector g = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) {
                if (gone) { finish(); return true; }
                touched();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (covered || gone) return;
                float x = e.getX() - dx, y = e.getY() - dy;
                int k = AodDraw.hitTool(data, x, y), n = AodDraw.hitApp(data, x, y);
                if (k != 0) tool(k); else if (n >= 0 && n < icons.apps.size()) openApp(icons.apps.get(n));
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { 
                if (covered) return true;
                if (!free(e)) hint(L.t("Ține apăsat"));
                else {
                    hint(L.t("Atinge de două ori pentru a închide"));
                }
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (covered) return true;
                if (free(e)) finish();
                return true;
            }
        });
        face.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) { return g.onTouchEvent(e); }
        });
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        fullscreen(); // inainte de prima asezare, altfel continutul sare cand dispar barele
        setContentView(face);
        BatteryService.start(this);
        Reader.Snap s = BatteryService.last != null ? BatteryService.last : Reader.read(this);
        plugged0 = s != null && s.plugged;
        icons = new IconPainter(this);
        data.painter = icons;
        data.icons = icons.apps.size();
        if (s != null) onSnap(s);
        hint(L.t("Atinge de două ori pentru a închide"));
        touched();
        int lim = LIMIT_MIN[p.getInt("aodLimit", 0)];
        if (lim > 0) h.postDelayed(expire, lim * 60000L);
        BatteryService.poke();
    }

    // ---- atingeri ----
    private boolean free(MotionEvent e) {
        float x = e.getX() - dx, y = e.getY() - dy;
        return AodDraw.hitTool(data, x, y) == 0 && AodDraw.hitApp(data, x, y) < 0;
    }
    private void openApp(IconPainter.App n) {
        face.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (!k.isKeyguardLocked()) { launch(n); return; }
        waiting = n; waitingAt = SystemClock.elapsedRealtime();
        hint(L.t("Deblochează pentru ") + n.name);
        unlocking = true;
        h.removeCallbacks(relock); h.postDelayed(relock, 30000);
        brightness(-1); // ecranul de deblocare trebuie sa fie lizibil
        try {
            KeyguardManager.class.getMethod("requestDismissKeyguard", Activity.class,
                    Class.forName("android.app.KeyguardManager$KeyguardDismissCallback")).invoke(k, this, null);
        } catch (Exception e) { Log.w("MiliAmp", "dismiss", e); }
    }
    private void launch(IconPainter.App n) {
        Intent i = getPackageManager().getLaunchIntentForPackage(n.pkg);
        try { if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { Log.w("MiliAmp", "launch", e); }
        finish();
    }
    /** Chemat de serviciu dupa deblocare. */
    void unlocked() {
        IconPainter.App n = waiting;
        waiting = null;
        if (n != null && SystemClock.elapsedRealtime() - waitingAt < 60000) launch(n); else finish();
    }
    private void brightness(float v) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = v;
        getWindow().setAttributes(lp);
    }

    private void hint(String s) { data.hint = s; h.removeCallbacks(noHint); h.postDelayed(noHint, 6000); face.invalidate(); }

    private void fullscreen() {
        face.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) { h.removeCallbacks(relock); relock.run(); }
        if (f) fullscreen();
    }

    @Override protected void onResume() {
        super.onResume();
        SensorManager m = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor s = m.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        if (s != null) m.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL);
        if (auto) m.registerListener(this, m.getDefaultSensor(Sensor.TYPE_LIGHT), SensorManager.SENSOR_DELAY_NORMAL);
    }
    @Override protected void onPause() {
        ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(this);
        h.removeCallbacks(hide); covered = false;
        super.onPause();
    }
    @Override protected void onUserLeaveHint() { super.onUserLeaveHint(); finish(); }
    @Override protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (torchId != null) ((CameraManager) getSystemService(CAMERA_SERVICE)).unregisterTorchCallback(torchCb);
        if (current == this) current = null;
        BatteryService.poke();
        super.onDestroy();
    }

    /** In buzunar sau cu fata in jos: ecran complet negru. */
    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_LIGHT) { if (!covered) onLight(e.values[0]); return; }
        boolean near = e.values[0] < Math.min(5f, e.sensor.getMaximumRange());
        h.removeCallbacks(hide);
        if (near) h.postDelayed(hide, 2000);
        else if (covered) { covered = false; face.invalidate(); }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    void onSnap(Reader.Snap s) {
        if (plugged0 && !s.plugged && !preview && !wanted(this, false)) { finish(); return; }
        if (s.plugged) plugged0 = true;
        vanish(!preview && hiddenAtFull(this, s.plugged));
        fill(this, data, s, full);
        face.invalidate();
    }

    private final class Face extends View {
        Face(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            if (covered || gone) return;
            // deriva continua contra burn-in: sub 1 dp pe minut, deci miscarea nu se observa
            float d = getResources().getDisplayMetrics().density;
            double t = System.currentTimeMillis() / 60000.0;
            dx = Core.drift(t, 97) * 8 * d;
            dy = Core.drift(t, 131) * (getHeight() > getWidth() ? 12 : 3) * d;
            c.translate(dx, dy);
            AodDraw.draw(c, getWidth(), getHeight(), data);
        }
    }
}
