package io.github.robex2005.miliamp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.RemoteViews;
import java.util.List;

final class Widgets {
    private Widgets() {}
    public static final class Values extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
    }
    public static final class Graph extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
    }

    private static void style(RemoteViews v) {
        v.setInt(R.id.root, "setBackgroundResource", Theme.light ? R.drawable.w_bg_light : R.drawable.w_bg);
        v.setTextColor(R.id.a, Draw.COPPER);
        v.setTextColor(R.id.c, Draw.MUTED);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        ComponentName a = new ComponentName(c, Values.class), b = new ComponentName(c, Graph.class);
        boolean ha = m.getAppWidgetIds(a).length > 0, hb = m.getAppWidgetIds(b).length > 0;
        if (!ha && !hb) return;
        Reader.Snap s = Reader.read(c);
        if (s == null) return;
        Theme.load(c);
        PendingIntent pi = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        String w = Draw.num(s.s.watts()) + " W", sub = s.s.level + "% · " + Draw.num(s.s.dC / 10f) + " °C";
        if (ha) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_values);
            v.setTextViewText(R.id.a, w);
            v.setTextViewText(R.id.b, s.s.mA + " mA · " + Draw.num(s.s.mV / 1000f) + " V");
            v.setTextViewText(R.id.c, sub);
            style(v);
            v.setTextColor(R.id.b, Draw.TEXT);
            v.setOnClickPendingIntent(R.id.root, pi);
            m.updateAppWidget(a, v);
        }
        if (hb) {
            List<Core.Sample> l = Db.get(c).since(System.currentTimeMillis() - 3 * 3600000L);
            Bitmap bm = Bitmap.createBitmap(840, 330, Bitmap.Config.ARGB_8888);
            double[] x = new double[l.size()]; float[] y = new float[l.size()];
            for (int i = 0; i < x.length; i++) { x[i] = l.get(i).t; y[i] = l.get(i).watts(); }
            Draw.line(new Canvas(bm), 840, 330, 2.6f, x, y, s.plugged ? Draw.COPPER : Draw.TEAL, "W",
                    x.length > 0 ? U.time(l.get(0).t) : "", x.length > 0 ? U.time(l.get(x.length - 1).t) : "", 1200000, true);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.w_graph);
            v.setTextViewText(R.id.a, w);
            v.setTextViewText(R.id.c, sub);
            style(v);
            v.setImageViewBitmap(R.id.img, bm);
            v.setOnClickPendingIntent(R.id.root, pi);
            m.updateAppWidget(b, v);
        }
    }
}
