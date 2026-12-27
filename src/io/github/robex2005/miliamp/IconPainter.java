package io.github.robex2005.miliamp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.List;

/** Iconitele de pe AOD: scurtaturile si aplicatiile alese, in tonuri de gri. */
final class IconPainter implements AodDraw.Icons {
    static final int MAX = 5;
    static final class App { String pkg, name; Drawable icon; }
    final List<App> apps = new ArrayList<App>();
    private final Drawable torch, cam;

    static List<String> chosen(Context c) {
        List<String> r = new ArrayList<String>();
        for (String k : Reader.prefs(c).getString("aodApps", "").split(",")) if (!k.isEmpty()) r.add(k);
        return r;
    }

    IconPainter(Context c) {
        torch = c.getDrawable(R.drawable.ic_torch).mutate();
        cam = c.getDrawable(R.drawable.ic_cam).mutate();
        PackageManager pm = c.getPackageManager();
        ColorMatrix m = new ColorMatrix();
        m.setSaturation(0);
        for (String k : chosen(c)) {
            try {
                App a = new App();
                a.pkg = k;
                a.name = pm.getApplicationLabel(pm.getApplicationInfo(k, 0)).toString();
                a.icon = pm.getApplicationIcon(k).mutate();
                a.icon.setColorFilter(new ColorMatrixColorFilter(m));
                apps.add(a);
            } catch (PackageManager.NameNotFoundException e) { /* dezinstalata intre timp */ }
        }
    }

    @Override public void draw(Canvas c, int i, float cx, float cy, float size, int color) {
        Drawable q;
        if (i >= 0) {
            if (i >= apps.size()) return;
            q = apps.get(i).icon;
            q.setAlpha(Math.min(255, color >> 16 & 255)); // urmeaza estomparea
        } else { q = i == AodDraw.TORCH ? torch : cam; q.setTint(color); }
        int r = Math.round(size / 2), x = Math.round(cx), y = Math.round(cy);
        q.setBounds(x - r, y - r, x + r, y + r);
        q.draw(c);
    }
}
