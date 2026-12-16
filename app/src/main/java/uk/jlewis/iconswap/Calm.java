package uk.jlewis.iconswap;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Calm notifications: non-urgent notifications (shops, news, apps nagging) are taken out of the shade
 * and kept for a digest at set times. Calls, messages, alarms, calendar, banks and security codes,
 * Claude lessons and Home Watch alerts always come straight through.
 */
final class Calm {

    static final String[] ALWAYS = {
            // calls and messages
            "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer", "com.android.server.telecom",
            "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "com.whatsapp",
            // time and plans
            "com.google.android.calendar", "com.google.android.deskclock", "com.android.deskclock",
            // money, security and sign-in codes
            "com.google.android.apps.walletnfcrel", "com.marksandspencer.msbank", "com.tescobank.mobile", "com.natwest.mettle",
            "com.paypal.android.p2pmobile", "com.google.android.gms", "com.google.android.apps.authenticator2",
            "com.agilebits.onepassword", "com.onepassword.android",
            // Claude lessons, Home Watch power alerts, the system itself
            "com.anthropic.claude", "io.heckel.ntfy", "android", "com.android.systemui", "com.android.vending", "uk.jlewis.iconswap",
    };

    private Calm() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("calm", Context.MODE_PRIVATE); }

    static boolean access(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(new ComponentName(c, Listener.class).flattenToString());
    }

    static boolean on(Context c) { return p(c).getBoolean("on", true) && access(c); }
    static void setOn(Context c, boolean on) { p(c).edit().putBoolean("on", on).apply(); if (on) schedule(c); }

    static String times(Context c) { return p(c).getString("times", "12:30, 18:00, 20:30"); }

    static boolean setTimes(Context c, String s) {
        List<int[]> t = parseTimes(s);
        if (t.isEmpty()) return false;
        p(c).edit().putString("times", s.trim()).apply();
        schedule(c);
        return true;
    }

    private static List<int[]> parseTimes(String s) {
        List<int[]> out = new ArrayList<>();
        for (String part : s.split("[,;\\s]+")) {
            String[] hm = part.trim().split("[:.]");
            try {
                int h = Integer.parseInt(hm[0]), m = hm.length > 1 ? Integer.parseInt(hm[1]) : 0;
                if (h >= 0 && h < 24 && m >= 0 && m < 60) out.add(new int[]{h, m});
            } catch (Exception ignored) {}
        }
        return out;
    }

    static Set<String> through(Context c) {
        Set<String> s = new HashSet<>(Arrays.asList(ALWAYS));
        s.addAll(p(c).getStringSet("through", new HashSet<>()));
        return s;
    }

    static void letThrough(Context c, String pkg) {
        Set<String> s = new HashSet<>(p(c).getStringSet("through", new HashSet<>()));
        s.add(pkg);
        p(c).edit().putStringSet("through", s).apply();
    }

    // ---- what's held ----

    static final class Held { String key, pkg, title, text; long at; }

    /** Tap targets for held notifications (kept while the phone stays on). */
    static final Map<String, PendingIntent> TAPS = new ConcurrentHashMap<>();

    static synchronized List<Held> held(Context c) {
        List<Held> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p(c).getString("held", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject j = a.getJSONObject(i);
                Held h = new Held();
                h.key = j.optString("k"); h.pkg = j.optString("p"); h.title = j.optString("t"); h.text = j.optString("x"); h.at = j.optLong("a");
                out.add(h);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static synchronized void saveHeld(Context c, List<Held> l) {
        JSONArray a = new JSONArray();
        for (Held h : l) {
            try { a.put(new JSONObject().put("k", h.key).put("p", h.pkg).put("t", h.title).put("x", h.text).put("a", h.at)); }
            catch (Exception ignored) {}
        }
        p(c).edit().putString("held", a.toString()).apply();
    }

    static synchronized void hold(Context c, Held h) {
        List<Held> l = held(c);
        l.removeIf(x -> x.key.equals(h.key));            // an app updating its notification replaces the old one
        l.add(h);
        while (l.size() > 150) l.remove(0);
        saveHeld(c, l);
    }

    static synchronized void remove(Context c, String key) {
        List<Held> l = held(c);
        l.removeIf(x -> x.key.equals(key));
        saveHeld(c, l);
        TAPS.remove(key);
    }

    static synchronized void clear(Context c, String pkg) {
        List<Held> l = held(c);
        if (pkg == null) { l.clear(); TAPS.clear(); }
        else l.removeIf(x -> { if (x.pkg.equals(pkg)) { TAPS.remove(x.key); return true; } return false; });
        saveHeld(c, l);
    }

    /** Held notifications grouped by app, most recent app first. */
    static Map<String, List<Held>> byApp(Context c) {
        List<Held> l = held(c);
        l.sort((a, b) -> Long.compare(b.at, a.at));
        Map<String, List<Held>> m = new LinkedHashMap<>();
        for (Held h : l) m.computeIfAbsent(h.pkg, k -> new ArrayList<>()).add(h);
        return m;
    }

    // ---- digest times ----

    static long next(Context c) {
        Calendar now = Calendar.getInstance();
        long best = Long.MAX_VALUE;
        for (int[] t : parseTimes(times(c))) {
            Calendar x = (Calendar) now.clone();
            x.set(Calendar.HOUR_OF_DAY, t[0]); x.set(Calendar.MINUTE, t[1]); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0);
            if (!x.after(now)) x.add(Calendar.DAY_OF_YEAR, 1);
            best = Math.min(best, x.getTimeInMillis());
        }
        return best;
    }

    static void schedule(Context c) {
        long t = next(c);
        if (t == Long.MAX_VALUE) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 7301, new Intent(c, Alarm.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try { am.setWindow(AlarmManager.RTC_WAKEUP, t, 5 * 60 * 1000L, pi); } catch (Exception ignored) {}
    }

    private static final String CH = "digest";

    /** "Your digest: 7 waiting — Amazon (3), eBay (2)…" */
    static void postDigest(Context c) {
        Map<String, List<Held>> m = byApp(c);
        if (m.isEmpty()) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(new NotificationChannel(CH, "Notification digest", NotificationManager.IMPORTANCE_DEFAULT));
        }
        int total = 0;
        StringBuilder who = new StringBuilder();
        for (Map.Entry<String, List<Held>> e : m.entrySet()) {
            total += e.getValue().size();
            if (who.length() < 120) {
                if (who.length() > 0) who.append(", ");
                who.append(HomeStore.label(c, e.getKey())).append(" (").append(e.getValue().size()).append(")");
            }
        }
        PendingIntent open = PendingIntent.getActivity(c, 7302, new Intent(c, DigestActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Your digest: " + total + " waiting")
                .setContentText(who.toString())
                .setStyle(new Notification.BigTextStyle().bigText(who.toString()))
                .setContentIntent(open)
                .setAutoCancel(true);
        try { nm.notify(7303, b.build()); } catch (Exception ignored) {}
    }

    /** Fires at each digest time. */
    public static class Alarm extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (on(c)) postDigest(c);
            schedule(c);
        }
    }

    /** Re-arms the digest after a restart. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { schedule(c); }
    }

    // ---- the listener ----

    public static class Listener extends NotificationListenerService {

        @Override public void onListenerConnected() { schedule(this); }

        @Override
        public void onNotificationPosted(StatusBarNotification sbn) {
            try {
                if (!on(this)) return;
                Notification n = sbn.getNotification();
                String pkg = sbn.getPackageName();
                if (through(this).contains(pkg)) return;
                if (sbn.isOngoing() || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) return;
                String cat = n.category;
                if (cat != null && Arrays.asList(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_REMINDER,
                        Notification.CATEGORY_EVENT, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_TRANSPORT,
                        Notification.CATEGORY_SYSTEM, Notification.CATEGORY_SERVICE, Notification.CATEGORY_PROGRESS,
                        Notification.CATEGORY_MESSAGE, "missed_call").contains(cat)) return;
                if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) { cancelNotification(sbn.getKey()); return; }
                CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence text = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                if (text == null) text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                if (title == null && text == null) { cancelNotification(sbn.getKey()); return; }
                Held h = new Held();
                h.key = sbn.getKey(); h.pkg = pkg; h.at = sbn.getPostTime();
                h.title = title == null ? "" : title.toString();
                h.text = text == null ? "" : text.toString();
                if (h.text.length() > 400) h.text = h.text.substring(0, 400) + "…";
                hold(this, h);
                if (n.contentIntent != null) TAPS.put(h.key, n.contentIntent);
                cancelNotification(sbn.getKey());
            } catch (Exception ignored) {}
        }
    }
}
