import io.github.robex2005.miliamp.Core;
import java.util.*;
public class CoreTest {
    static int n;
    static void eq(String m, double a, double b, double tol) { if (Math.abs(a - b) > tol) throw new AssertionError(m + ": " + a + " != " + b); n++; }
    static Core.Sample s(long t, int l, int ma, int cc) { return new Core.Sample(t, l, ma, 4000, 300, cc); }
    public static void main(String[] x) {
        eq("Samsung mA descarcare", Core.normalize(-450, false, 1, false, false), -450, 0);
        eq("uA", Core.normalize(2950000, true, 1, true, false), 2950, 0);
        eq("semn inversat", Core.normalize(-3000, false, 1, true, true), 3000, 0);
        eq("conectat dar consuma", Core.normalize(-300, false, 1, true, false), -300, 0);
        eq("baterie dubla", Core.normalize(1500, false, 2, true, false), 3000, 0);
        List<Core.Sample> l = new ArrayList<Core.Sample>();
        for (int i = 0; i <= 360; i++) l.add(s(i * 10000L, 20 + i / 6, 3000, 0));
        eq("1h x 3A", Core.integrateMah(l, 120000), 3000, 0.01);
        eq("1h x 12W", Core.integrateWh(l, 120000), 12, 0.001);
        eq("cap din curent", Core.estimateCapacity(l, 25), 5000, 0);
        l.get(0).ccMah = 1000; l.get(360).ccMah = 3880;
        eq("cap din contor", Core.estimateCapacity(l, 25), 4800, 0);
        eq("prea scurt", Core.estimateCapacity(l.subList(0, 60), 25), 0, 0);
        eq("mediana", Core.median(Arrays.asList(5000, 100, 4900)), 4900, 0);
        eq("autonomie", Core.timeTo(50, 0, -500, 5000), 5 * 3600000, 1);
        eq("la 80", Core.timeTo(30, 80, 2500, 5000), 3600000, 1);
        eq("deja peste", Core.timeTo(90, 80, 2500, 5000), 0, 0);
        eq("fara curent", Core.timeTo(50, 100, 5, 5000), -1, 0);
        List<Core.Sample> d = new ArrayList<Core.Sample>();
        for (int i = 0; i <= 60; i++) d.add(s(i * 60000L, 50, -600, 0));
        Map<String, Double> m = Core.attribute(d, Arrays.asList(new Core.Span("a", 0, 1800000), new Core.Span("b", 1830000, 2700000)));
        eq("app a", m.get("a"), 300, .01); eq("app b", m.get("b"), 145, .01); eq("rest", m.get(""), 155, .01);
        eq("zecimale", Core.decimalLevel(50, 2520, 5000), 50.4, .001); eq("zecimale respinse", Core.decimalLevel(50, 3000, 5000), 50, 0);
        float[] bk = Core.bucket(new long[]{0, 10, 90, 100}, new float[]{2, 4, 6, 8}, 0, 100, 4);
        eq("medie interval", bk[0], 3, 0); eq("ultimul interval", bk[3], 7, 0); eq("gol", Float.isNaN(bk[1]) ? 1 : 0, 1, 0);
        eq("intuneric", Core.aodLevel(true, 2, 30, 8, Core.ambient(0), 0, 40), 2, 0);
        eq("soare", Core.aodLevel(true, 2, 30, 8, Core.ambient(50000), 0, 40), 30, .001);
        eq("veioza", Core.aodLevel(true, 2, 30, 8, Core.ambient(11), 0, 40), 11.2, .2);
        eq("estompat noaptea", Core.aodLevel(true, 2, 30, 8, 0, 1, 40), .8, .001);
        eq("fix", Core.aodLevel(false, 2, 30, 8, 1, 1, 50), 4, .001);
        List<String> kn = Arrays.asList("Samsung 45 W", "Laptop");
        eq("nume", (Core.sameName(" samsung 45W ", kn).equals("Samsung 45 W") ? 1 : 0) + (Core.sameName("Anker  30 W", kn).equals("Anker 30 W") ? 1 : 0) + (Core.sameName("  ", kn).isEmpty() ? 1 : 0), 3, 0);
        double worst = 0;
        for (int i = 0; i < 20000; i++) worst = Math.max(worst, Math.max(Math.abs(Core.drift(i + 1, 97) - Core.drift(i, 97)) * 8, Math.abs(Core.drift(i + 1, 131) - Core.drift(i, 131)) * 12));
        eq("deriva pe minut sub 1 dp", worst < 1 ? 1 : 0, 1, 0);
        int rs = 0;
        for (String k : new String[]{"aodStyle", "fxMode", "dockAuto", "aodApps"}) if (Core.aodSetting(k)) rs++;
        for (String k : new String[]{"aod", "theme", "accent", "alHigh", "notifMode", "overlay"}) if (Core.aodSetting(k)) rs += 10;
        eq("resetare AOD", rs, 4, 0);
        eq("curent vechi", (Core.stale(5900, false, false) ? 1 : 0) + (Core.stale(-441, false, false) ? 10 : 0) + (Core.stale(5900, true, false) ? 10 : 0) + (Core.stale(441, false, true) ? 10 : 0), 1, 0);
        List<Core.Sample> z = new ArrayList<Core.Sample>();
        int[][] q = {{0, 3000, -1}, {60, 2900, 1}, {90, 2850, 1}, {210, 2830, 0}, {500, 2700, 0}};
        for (int[] e : q) { Core.Sample t = s(e[0] * 60000L, 50, -500, e[1]); t.scr = e[2]; z.add(t); }
        double[] bs = Core.byScreen(z); // ultimul interval depaseste 3 ore si este ignorat
        eq("mAh ecran pornit", bs[0], -150, 0); eq("mAh ecran oprit", bs[2], -20, 0);
        eq("%/h pornit", Core.rate(bs[0], bs[1], 5000), -2, .001); eq("%/h oprit", Core.rate(bs[2], bs[3], 5000), -.2, .001);
        eq("prea putin", Float.isNaN(Core.rate(5, 1000, 5000)) ? 1 : 0, 1, 0);
        int[] night = {22, 7};
        // 99 -> 100 -> 99 (reincarcare) -> 94 -> deconectat la 100
        boolean ch = false; StringBuilder seq = new StringBuilder();
        for (int lv : new int[]{99, 100, 99, 95, 94, 99, 100}) { ch = Core.charged(ch, true, lv, 100); seq.append(ch ? 1 : 0); }
        eq("incarcat complet", Integer.parseInt(seq.toString()), 111001, 0);
        ch = false; seq.setLength(0);
        for (int lv : new int[]{79, 80, 78, 75, 74, 80}) { ch = Core.charged(ch, true, lv, 80); seq.append(ch ? 1 : 0); }
        eq("incarcat la limita", Integer.parseInt(seq.toString()), 11101, 0);
        // S26, One UI 9: oprit | de baza | maximum | in somn
        eq("limita", Core.limit(0, 95) == 100 && Core.limit(3, 95) == 100 && Core.limit(4, 80) == 100 ? Core.limit(1, 85) : 0, 85, 0);
        eq("limita lipsa", Core.limit(-1, -1) + Core.limit(1, -1), 180, 0);
        eq("trepte", Core.step(81) + Core.step(82) + Core.step(94) + Core.step(97), 175, 0);
        eq("deconectat", Core.charged(true, false, 100, 100) ? 1 : 0, 0, 0);
        eq("ore", (Core.inHours(23, night) ? 1 : 0) + (Core.inHours(6, night) ? 1 : 0) + (Core.inHours(7, night) ? 10 : 0) + (Core.inHours(12, new int[]{0, 24}) ? 1 : 0), 3, 0);
        System.out.println(n + " teste OK");
    }
}
