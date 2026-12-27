package io.github.robex2005.miliamp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class Db extends SQLiteOpenHelper {
    static final long GAP = 120000;
    private static Db inst;
    static synchronized Db get(Context c) {
        if (inst == null) inst = new Db(c.getApplicationContext());
        return inst;
    }
    private Db(Context c) { super(c, "miliamp.db", null, 1); setWriteAheadLoggingEnabled(true); }

    static final class Session {
        long id, start, end, screenMs; int charging, l0, l1, plug, cap, maxT; double mah, wh; float maxW; String label; boolean open;
        long dur() { return end - start; }
        float avgW() { return dur() <= 0 ? 0 : (float) (wh * 3600000.0 / dur()); }
    }
    static final class Test { long t; String label; float avg, max, min; int plug, level; }

    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE session(id INTEGER PRIMARY KEY AUTOINCREMENT,charging INT,start INT,end INT,l0 INT,l1 INT,plug INT,mah REAL DEFAULT 0,wh REAL DEFAULT 0,maxw REAL DEFAULT 0,maxt INT DEFAULT 0,cap INT DEFAULT 0,screen INT DEFAULT 0,label TEXT,open INT DEFAULT 1)");
        d.execSQL("CREATE TABLE sample(sid INT,t INT,level INT,ma INT,mv INT,dc INT,cc INT,scr INT)");
        d.execSQL("CREATE INDEX i1 ON sample(sid,t)");
        d.execSQL("CREATE INDEX i2 ON sample(t)");
        d.execSQL("CREATE TABLE test(t INT,label TEXT,avg REAL,max REAL,min REAL,plug INT,level INT)");
    }
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) {}

    long open(boolean charging, Core.Sample s, int plug) {
        ContentValues v = new ContentValues();
        v.put("charging", charging ? 1 : 0); v.put("start", s.t); v.put("end", s.t);
        v.put("l0", s.level); v.put("l1", s.level); v.put("plug", plug);
        return getWritableDatabase().insert("session", null, v);
    }

    void add(long sid, Core.Sample s, long screenDelta) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("sid", sid); v.put("t", s.t); v.put("level", s.level); v.put("ma", s.mA);
            v.put("mv", s.mV); v.put("dc", s.dC); v.put("cc", s.ccMah);
            if (s.scr >= 0) v.put("scr", s.scr);
            d.insert("sample", null, v);
            d.execSQL("UPDATE session SET end=?,l1=?,maxt=max(maxt,?),maxw=max(maxw,?),screen=screen+? WHERE id=?",
                    new Object[]{s.t, s.level, s.dC, Math.abs(s.watts()), screenDelta, sid});
            d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
    }

    /** Calculeaza totalurile; sterge sesiunile prea scurte. */
    void close(long sid) {
        SQLiteDatabase d = getWritableDatabase();
        List<Core.Sample> s = samples(sid);
        if (s.size() < 2 || s.get(s.size() - 1).t - s.get(0).t < 60000) { delete(sid); return; }
        ContentValues v = totals(s);
        v.put("open", 0);
        d.update("session", v, "id=" + sid, null);
    }

    void refresh(long sid) {
        List<Core.Sample> s = samples(sid);
        if (s.size() > 1) getWritableDatabase().update("session", totals(s), "id=" + sid, null);
    }

    private static ContentValues totals(List<Core.Sample> s) {
        ContentValues v = new ContentValues();
        long gap = s.get(0).mA < 0 ? 900000 : GAP;
        double mah = Math.abs(Core.integrateMah(s, gap));
        int a = s.get(0).ccMah, b = s.get(s.size() - 1).ccMah;
        if (a > 0 && b > 0 && Math.abs(b - a) >= 20) mah = Math.abs(b - a);
        v.put("mah", mah);
        v.put("wh", Math.abs(Core.integrateWh(s, gap)));
        v.put("cap", Core.estimateCapacity(s, 25));
        return v;
    }

    void delete(long sid) {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("sample", "sid=" + sid, null);
        d.delete("session", "id=" + sid, null);
    }

    void wipe() {
        SQLiteDatabase d = getWritableDatabase();
        d.delete("sample", "sid NOT IN (SELECT id FROM session WHERE open=1)", null);
        d.delete("session", "open=0", null);
        d.delete("test", null, null);
    }

    /** Mostrele brute se pastreaza 90 de zile; sesiunile raman. */
    void prune() { getWritableDatabase().delete("sample", "t<" + (System.currentTimeMillis() - 90L * 86400000), null); }

    void label(long sid, String l) {
        ContentValues v = new ContentValues(); v.put("label", l);
        getWritableDatabase().update("session", v, "id=" + sid, null);
    }

    /** Numele de incarcatoare folosite, cele mai recente primele. */
    List<String> labels() {
        List<String> r = new ArrayList<String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT label,max(x) FROM (SELECT label,start AS x FROM session WHERE label IS NOT NULL"
                + " UNION ALL SELECT label,t FROM test WHERE label IS NOT NULL) WHERE label<>'' GROUP BY label ORDER BY max(x) DESC LIMIT 30", null);
        while (c.moveToNext()) r.add(c.getString(0));
        c.close();
        return r;
    }

    List<Session> sessions(String where, int limit) {
        List<Session> r = new ArrayList<Session>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,charging,start,end,l0,l1,plug,mah,wh,maxw,maxt,cap,screen,label,open FROM session"
                + (where == null ? "" : " WHERE " + where) + " ORDER BY start DESC LIMIT " + limit, null);
        while (c.moveToNext()) {
            Session s = new Session();
            s.id = c.getLong(0); s.charging = c.getInt(1); s.start = c.getLong(2); s.end = c.getLong(3);
            s.l0 = c.getInt(4); s.l1 = c.getInt(5); s.plug = c.getInt(6); s.mah = c.getDouble(7); s.wh = c.getDouble(8);
            s.maxW = c.getFloat(9); s.maxT = c.getInt(10); s.cap = c.getInt(11); s.screenMs = c.getLong(12);
            s.label = c.getString(13); s.open = c.getInt(14) == 1;
            r.add(s);
        }
        c.close();
        return r;
    }

    Session openSession() { List<Session> l = sessions("open=1", 1); return l.isEmpty() ? null : l.get(0); }

    List<Core.Sample> samples(long sid) { return query("sid=" + sid); }
    List<Core.Sample> since(long t) { return query("t>=" + t); }
    private List<Core.Sample> query(String w) {
        List<Core.Sample> r = new ArrayList<Core.Sample>();
        Cursor c = getReadableDatabase().rawQuery("SELECT t,level,ma,mv,dc,cc,scr FROM sample WHERE " + w + " ORDER BY t", null);
        while (c.moveToNext()) {
            Core.Sample s = new Core.Sample(c.getLong(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5));
            if (!c.isNull(6)) s.scr = c.getInt(6);
            r.add(s);
        }
        c.close();
        return r;
    }

    /** Capacitati estimate, de la cea mai veche la cea mai noua. */
    List<Session> capacities() {
        List<Session> l = sessions("cap>0 AND charging=1 AND open=0", 60);
        java.util.Collections.reverse(l);
        return l;
    }

    int measuredFull() {
        List<Integer> v = new ArrayList<Integer>();
        List<Session> l = capacities();
        for (int i = Math.max(0, l.size() - 7); i < l.size(); i++) v.add(l.get(i).cap);
        return Core.median(v);
    }

    void addTest(Test t) {
        ContentValues v = new ContentValues();
        v.put("t", t.t); v.put("label", t.label); v.put("avg", t.avg); v.put("max", t.max); v.put("min", t.min);
        v.put("plug", t.plug); v.put("level", t.level);
        getWritableDatabase().insert("test", null, v);
    }
    List<Test> tests() {
        List<Test> r = new ArrayList<Test>();
        Cursor c = getReadableDatabase().rawQuery("SELECT t,label,avg,max,min,plug,level FROM test ORDER BY avg DESC LIMIT 50", null);
        while (c.moveToNext()) {
            Test t = new Test(); t.t = c.getLong(0); t.label = c.getString(1); t.avg = c.getFloat(2); t.max = c.getFloat(3);
            t.min = c.getFloat(4); t.plug = c.getInt(5); t.level = c.getInt(6); r.add(t);
        }
        c.close();
        return r;
    }
}
