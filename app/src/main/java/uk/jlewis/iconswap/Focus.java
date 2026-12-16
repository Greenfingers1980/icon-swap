package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Focus mode: for a set time after starting a lesson, home shows only study apps, and opening anything
 * else asks once ("Open anyway?") rather than blocking. Calm notifications keep holding the noise.
 */
final class Focus {

    /** Apps that belong to study. Phone calls stay open too. */
    static final Set<String> STUDY = new HashSet<>(Arrays.asList(
            "com.anthropic.claude", "org.jw.jwlibrary.mobile",
            "com.google.android.apps.docs.editors.docs", "com.google.android.apps.docs", "com.google.android.keep",
            "com.google.android.calendar", "org.readera", "com.google.android.apps.labs.language.tailwind",
            "com.google.android.dialer", "com.samsung.android.dialer",
            HomeStore.BHI, HomeStore.NOTEBOOK, HomeStore.READING, HomeStore.TIMERS));

    private Focus() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("focus", Context.MODE_PRIVATE); }

    static boolean auto(Context c) { return p(c).getBoolean("auto", true); }
    static void setAuto(Context c, boolean on) { p(c).edit().putBoolean("auto", on).apply(); }

    static int length(Context c) { return p(c).getInt("len", 45); }
    static void setLength(Context c, int min) { p(c).edit().putInt("len", min).apply(); }

    static void start(Context c, String label, int minutes) {
        p(c).edit().putLong("until", System.currentTimeMillis() + minutes * 60_000L).putString("label", label).apply();
    }

    static void end(Context c) { p(c).edit().remove("until").remove("label").apply(); }

    static boolean active(Context c) { return p(c).getLong("until", 0) > System.currentTimeMillis(); }

    static String label(Context c) { return p(c).getString("label", "study"); }

    static int minutesLeft(Context c) {
        long ms = p(c).getLong("until", 0) - System.currentTimeMillis();
        return ms <= 0 ? 0 : (int) Math.ceil(ms / 60000.0);
    }

    static boolean allowed(String pkg) { return STUDY.contains(pkg); }
}
