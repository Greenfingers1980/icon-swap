package uk.jlewis.iconswap;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Keeps study in step between Matthew's phone and tablet through his Google Calendar, which both
 * devices already sync. Starting a lesson adds a small "Study: BHI" entry; ticking a meeting as
 * prepared adds an all-day "Prepared: …" entry. Each device reads those entries back.
 * Entries are marked in their description, e.g. [jlewis:lesson:bhi], so only ours are read.
 */
final class StudySync {

    private static final String TAG = "[jlewis:";
    private static volatile Map<String, Set<Long>> lessonDays = new HashMap<>();
    private static volatile Set<String> prepared = new HashSet<>();

    private StudySync() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("sync", Context.MODE_PRIVATE); }

    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    static String account(Context c) { return p(c).getString("account", ""); }
    static void setAccount(Context c, String account) { p(c).edit().putString("account", account).remove("cal").apply(); }

    /** {account name} of each Google account that has a calendar on this device. */
    static List<String> googleAccounts(Context c) {
        List<String> out = new ArrayList<>();
        if (!allowed(c)) return out;
        try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                new String[]{CalendarContract.Calendars.ACCOUNT_NAME},
                CalendarContract.Calendars.ACCOUNT_TYPE + "=?", new String[]{"com.google"}, null)) {
            while (q != null && q.moveToNext()) {
                String a = q.getString(0);
                if (a != null && !out.contains(a)) out.add(a);
            }
        } catch (Exception ignored) {}
        return out;
    }

    /** The chosen account's main calendar, or -1. Picks the only Google account by itself. */
    static long calendar(Context c) {
        if (!allowed(c)) return -1;
        String acc = account(c);
        if (acc.isEmpty()) {
            List<String> accs = googleAccounts(c);
            if (accs.size() != 1) return -1;
            acc = accs.get(0);
            setAccount(c, acc);
        }
        long cached = p(c).getLong("cal", -1);
        if (cached >= 0) return cached;
        try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                new String[]{CalendarContract.Calendars._ID, CalendarContract.Calendars.OWNER_ACCOUNT},
                CalendarContract.Calendars.ACCOUNT_NAME + "=? AND " + CalendarContract.Calendars.ACCOUNT_TYPE + "=?",
                new String[]{acc, "com.google"}, null)) {
            long any = -1;
            while (q != null && q.moveToNext()) {
                long id = q.getLong(0);
                if (any < 0) any = id;
                if (acc.equalsIgnoreCase(q.getString(1))) { any = id; break; }   // the account's own (main) calendar
            }
            if (any >= 0) p(c).edit().putLong("cal", any).apply();
            return any;
        } catch (Exception e) { return -1; }
    }

    static boolean ready(Context c) { return calendar(c) >= 0; }

    // ---- writing ----

    /** "Study: BHI" for 30 minutes from now. Run off the main thread. */
    static void recordLesson(Context c, String subjectId, String name) {
        long cal = calendar(c);
        if (cal < 0) return;
        long now = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put(CalendarContract.Events.CALENDAR_ID, cal);
        v.put(CalendarContract.Events.TITLE, "Study: " + name);
        v.put(CalendarContract.Events.DESCRIPTION, "Started from Lewis George. " + TAG + "lesson:" + subjectId + "]");
        v.put(CalendarContract.Events.DTSTART, now);
        v.put(CalendarContract.Events.DTEND, now + 30 * 60 * 1000L);
        v.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
        v.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE);
        v.put(CalendarContract.Events.HAS_ALARM, 0);
        try { c.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v); } catch (Exception ignored) {}
        Set<Long> s = new HashSet<>(lessonDays.getOrDefault(subjectId, new HashSet<>()));
        s.add(LocalDate.now().toEpochDay());
        Map<String, Set<Long>> m = new HashMap<>(lessonDays);
        m.put(subjectId, s);
        lessonDays = m;
    }

    /** An all-day "Prepared: …" entry on the meeting's date (or removes it). Run off the main thread. */
    static void setPrepared(Context c, String key, String label, LocalDate date, boolean on) {
        long cal = calendar(c);
        if (cal < 0) return;
        ContentResolver r = c.getContentResolver();
        String tag = TAG + "prep:" + key + "]";
        try {
            r.delete(CalendarContract.Events.CONTENT_URI,
                    CalendarContract.Events.CALENDAR_ID + "=? AND " + CalendarContract.Events.DESCRIPTION + " LIKE ?",
                    new String[]{String.valueOf(cal), "%" + tag + "%"});
        } catch (Exception ignored) {}
        Set<String> next = new HashSet<>(prepared);
        if (on) {
            long start = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, cal);
            v.put(CalendarContract.Events.TITLE, "Prepared: " + label);
            v.put(CalendarContract.Events.DESCRIPTION, "Ticked in Lewis George. " + tag);
            v.put(CalendarContract.Events.DTSTART, start);
            v.put(CalendarContract.Events.DTEND, start + 24 * 3600 * 1000L);
            v.put(CalendarContract.Events.ALL_DAY, 1);
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
            v.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE);
            v.put(CalendarContract.Events.HAS_ALARM, 0);
            try { r.insert(CalendarContract.Events.CONTENT_URI, v); } catch (Exception ignored) {}
            next.add(key);
        } else {
            next.remove(key);
        }
        prepared = next;
    }

    // ---- reading ----

    static Set<Long> lessonDays(String subjectId) { return lessonDays.getOrDefault(subjectId, new HashSet<>()); }
    static boolean isPrepared(String key) { return prepared.contains(key); }

    /** Reads our entries from the last 180 days. Returns true if anything changed. Run off the main thread. */
    static boolean refresh(Context c) {
        long cal = calendar(c);
        if (cal < 0) return false;
        Map<String, Set<Long>> days = new HashMap<>();
        Set<String> prep = new HashSet<>();
        long since = System.currentTimeMillis() - 180L * 24 * 3600 * 1000;
        ZoneId zone = ZoneId.systemDefault();
        try (Cursor q = c.getContentResolver().query(CalendarContract.Events.CONTENT_URI,
                new String[]{CalendarContract.Events.DESCRIPTION, CalendarContract.Events.DTSTART},
                CalendarContract.Events.CALENDAR_ID + "=? AND " + CalendarContract.Events.DELETED + "=0 AND "
                        + CalendarContract.Events.DTSTART + ">? AND " + CalendarContract.Events.DESCRIPTION + " LIKE ?",
                new String[]{String.valueOf(cal), String.valueOf(since), "%" + TAG + "%"}, null)) {
            while (q != null && q.moveToNext()) {
                String d = q.getString(0);
                int a = d.indexOf(TAG), b = d.indexOf(']', a);
                if (a < 0 || b < 0) continue;
                String[] parts = d.substring(a + TAG.length(), b).split(":", 2);
                if (parts.length < 2) continue;
                if (parts[0].equals("lesson")) {
                    long day = java.time.Instant.ofEpochMilli(q.getLong(1)).atZone(zone).toLocalDate().toEpochDay();
                    days.computeIfAbsent(parts[1], k -> new HashSet<>()).add(day);
                } else if (parts[0].equals("prep")) {
                    prep.add(parts[1]);
                }
            }
        } catch (Exception e) {
            return false;
        }
        boolean changed = !days.equals(lessonDays) || !prep.equals(prepared);
        lessonDays = days;
        prepared = prep;
        return changed;
    }

    /** Asks Google to sync the calendar now, so the other device sees it sooner. */
    static void nudge(Context c) {
        String acc = account(c);
        if (acc.isEmpty()) return;
        try {
            android.os.Bundle b = new android.os.Bundle();
            b.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
            b.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
            ContentResolver.requestSync(new android.accounts.Account(acc, "com.google"), CalendarContract.AUTHORITY, b);
        } catch (Exception ignored) {}
    }

}
