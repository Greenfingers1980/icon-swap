package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/** Keeps the last copy of the Home Watch files, and which two Drive files to read them from. */
final class Electric {
    private Electric() {}

    /** Home Watch copies its files once an hour, so there's no point asking Drive more often than this. */
    private static final long FRESH_MS = 10 * 60_000L;
    private static final int MAX = 1_000_000;
    private static boolean loading;

    static SharedPreferences p(Context c) { return c.getSharedPreferences("electric", Context.MODE_PRIVATE); }

    static boolean connected(Context c) { return p(c).contains("status_uri") && p(c).contains("days_uri"); }
    static ElectricData.Status status(Context c) { return ElectricData.status(p(c).getString("status_text", "")); }
    static String daysText(Context c) { return p(c).getString("days_text", ""); }
    /** Drive said no to the last read (for example the file was removed, or the permission ended). */
    static boolean failed(Context c) { return p(c).getBoolean("failed", false); }

    static LocalDate date(Context c, String key) {
        try { return LocalDate.parse(p(c).getString(key, "")); } catch (Exception e) { return null; }
    }

    /** Sorts out which picked file is which by what's inside it. Returns what to tell him. */
    static String connect(Context c, List<Uri> uris) {
        SharedPreferences.Editor e = p(c).edit();
        boolean unread = false;
        for (Uri u : uris) {
            String t;
            try { t = read(c, u); } catch (Exception x) { unread = true; continue; }
            if (ElectricData.isStatus(t)) e.putString("status_uri", u.toString()).putString("status_text", t);
            else if (ElectricData.isDays(t)) e.putString("days_uri", u.toString()).putString("days_text", t);
        }
        e.putLong("read_at", System.currentTimeMillis()).putBoolean("failed", false).commit();
        boolean st = p(c).contains("status_uri"), dy = p(c).contains("days_uri");
        if (st && dy) return "Connected to Home Watch.";
        if (unread) return "Couldn't read that from Drive. Check you're online and try again.";
        if (st) return "Got status.txt. Now connect days.csv too.";
        if (dy) return "Got days.csv. Now connect status.txt too.";
        return "Those aren't the Home Watch files. Pick status.txt and days.csv.";
    }

    static boolean due(Context c) {
        return connected(c) && Math.abs(System.currentTimeMillis() - p(c).getLong("read_at", 0)) > FRESH_MS;
    }

    /** Reads both files again. Call off the main thread. Returns false if another read is already going. */
    static boolean load(Context c) {
        synchronized (Electric.class) { if (loading) return false; loading = true; }
        try {
            String s = null, d = null;
            try { s = read(c, Uri.parse(p(c).getString("status_uri", ""))); } catch (Exception ignored) {}
            try { d = read(c, Uri.parse(p(c).getString("days_uri", ""))); } catch (Exception ignored) {}
            SharedPreferences.Editor e = p(c).edit();
            if (ElectricData.isStatus(s)) e.putString("status_text", s);
            if (ElectricData.isDays(d)) e.putString("days_text", d);
            e.putBoolean("failed", s == null || d == null);
            e.putLong("read_at", System.currentTimeMillis()).commit();
            return true;
        } finally {
            synchronized (Electric.class) { loading = false; }
        }
    }

    private static String read(Context c, Uri u) throws Exception {
        try { c.getContentResolver().refresh(u, null, null); } catch (Exception ignored) {}   // ask Drive for the newest copy
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            if (in == null) throw new java.io.IOException("nothing there");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() < MAX) out.write(buf, 0, n);
            String t = new String(out.toByteArray(), StandardCharsets.UTF_8);
            return t.startsWith("\uFEFF") ? t.substring(1) : t;
        }
    }
}
