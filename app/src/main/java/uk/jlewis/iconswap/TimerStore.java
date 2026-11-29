package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** App timer settings and today's minutes. Everything stays on the phone. */
final class TimerStore {
    /** Picked for you the first time, if installed. */
    static final List<String> SHOPPING = Arrays.asList(
            "com.alibaba.aliexpresshd", "fr.vinted", "com.ebay.mobile", "com.einnovation.temu");

    private TimerStore() {}

    static SharedPreferences p(Context c) { return c.getSharedPreferences("timers", Context.MODE_PRIVATE); }

    static boolean on(Context c) { return p(c).getBoolean("on", false); }
    static void setOn(Context c, boolean v) { p(c).edit().putBoolean("on", v).apply(); }

    static Set<String> apps(Context c) { return new HashSet<>(p(c).getStringSet("apps", new HashSet<>())); }
    static void setApps(Context c, Set<String> s) { p(c).edit().putStringSet("apps", s).apply(); }

    /** true: one allowance shared by all the timed apps. false: each app has its own. */
    static boolean shared(Context c) { return p(c).getBoolean("shared", true); }
    static void setShared(Context c, boolean v) { p(c).edit().putBoolean("shared", v).apply(); }

    static int sharedMinutes(Context c) { return p(c).getInt("shared_min", 30); }
    static void setSharedMinutes(Context c, int m) { p(c).edit().putInt("shared_min", m).apply(); }

    static int minutes(Context c, String pkg) { return p(c).getInt("min_" + pkg, 15); }
    static void setMinutes(Context c, String pkg, int m) { p(c).edit().putInt("min_" + pkg, m).apply(); }

    static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.UK).format(new Date()); }

    /** Milliseconds used today in one app. */
    static long used(Context c, String pkg) { return p(c).getLong("used_" + today() + "_" + pkg, 0); }

    static long usedShared(Context c) {
        long t = 0;
        for (String a : apps(c)) t += used(c, a);
        return t;
    }

    static void addUsed(Context c, String pkg, long ms) {
        String k = "used_" + today() + "_" + pkg;
        p(c).edit().putLong(k, p(c).getLong(k, 0) + ms).apply();
    }

    /** The one-off "5 more minutes" for today, in ms. */
    static long extra(Context c) { return p(c).getLong("extra_" + today(), 0); }
    static boolean extraUsed(Context c) { return p(c).getBoolean("extra_used_" + today(), false); }
    static void grantExtra(Context c) {
        p(c).edit().putLong("extra_" + today(), 5 * 60000L).putBoolean("extra_used_" + today(), true).apply();
    }

    /** Milliseconds left today for this app (shared or its own). */
    static long left(Context c, String pkg) {
        long limit = (shared(c) ? sharedMinutes(c) : minutes(c, pkg)) * 60000L + extra(c);
        long used = shared(c) ? usedShared(c) : used(c, pkg);
        return limit - used;
    }

    /** Clears out old days' counts. */
    static void tidy(Context c) {
        String t = today();
        SharedPreferences.Editor e = p(c).edit();
        for (String k : p(c).getAll().keySet())
            if ((k.startsWith("used_") || k.startsWith("extra_")) && !k.contains(t)) e.remove(k);
        e.apply();
    }
}
