package io.github.robex2005.miliamp;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.util.Log;

/** API-uri mai noi decat SDK-ul de compilare (23), apelate prin reflexie. */
final class Compat {
    private Compat() {}

    static void channel(Context c, String id, String name, int importance) {
        try {
            Class<?> k = Class.forName("android.app.NotificationChannel");
            Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, importance);
            if (importance >= 4) k.getMethod("enableVibration", boolean.class).invoke(ch, true);
            else k.getMethod("setShowBadge", boolean.class).invoke(ch, false);
            NotificationManager.class.getMethod("createNotificationChannel", k)
                    .invoke(c.getSystemService(Context.NOTIFICATION_SERVICE), ch);
        } catch (Exception e) { Log.e("MiliAmp", "channel", e); }
    }

    static Notification.Builder builder(Context c, String channel) {
        Notification.Builder b = new Notification.Builder(c);
        try { Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, channel); }
        catch (Exception e) { Log.e("MiliAmp", "setChannelId", e); }
        return b;
    }

    static void startFgs(Context c, Intent i) {
        try { Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i); }
        catch (Exception e) { Log.e("MiliAmp", "startForegroundService", e); }
    }

    /** Categoria de notificari este oprita din setarile Android? */
    static boolean channelOff(Context c, String id) {
        try {
            Object ch = NotificationManager.class.getMethod("getNotificationChannel", String.class)
                    .invoke(c.getSystemService(Context.NOTIFICATION_SERVICE), id);
            return ch != null && (Integer) ch.getClass().getMethod("getImportance").invoke(ch) == 0;
        } catch (Exception e) { return false; }
    }

    /** Ultima oprire a aplicatiei, de la Android 11: {moment, cod}, sau null. */
    static long[] lastExit(Context c) {
        try {
            java.util.List<?> l = (java.util.List<?>) android.app.ActivityManager.class
                    .getMethod("getHistoricalProcessExitReasons", String.class, int.class, int.class)
                    .invoke(c.getSystemService(Context.ACTIVITY_SERVICE), null, 0, 1);
            if (l.isEmpty()) return null;
            Object o = l.get(0);
            return new long[]{(Long) o.getClass().getMethod("getTimestamp").invoke(o), (Integer) o.getClass().getMethod("getReason").invoke(o)};
        } catch (Exception e) { return null; }
    }

    static long chargeTimeRemaining(BatteryManager bm) {
        try { return (Long) BatteryManager.class.getMethod("computeChargeTimeRemaining").invoke(bm); }
        catch (Exception e) { return -1; }
    }
}
