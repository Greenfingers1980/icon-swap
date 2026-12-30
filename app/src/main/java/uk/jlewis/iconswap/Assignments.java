package uk.jlewis.iconswap;

import android.content.Context;
import android.database.Cursor;
import android.provider.CalendarContract;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Meeting assignments for the headline on the Meetings screen, read from the phone's calendar.
 * No app can look inside NW Publisher, but its "Add to Calendar" button puts an assignment in the
 * calendar. Counted as an assignment: a one-off event in the calendar named "Kingdom", or an event
 * in any calendar with [jlewis:assignment] in its description. Repeating events (the weekly meeting,
 * Watchtower prep, letter writing) are never counted.
 */
final class Assignments {

    static final String NW_PUBLISHER = "com.jwscheduler.jws";
    static final String CALENDAR = "Kingdom";
    static final String TAG = "[jlewis:assignment]";
    private static final long DAY = 24 * 3600 * 1000L;
    /** One-off Kingdom events that everyone attends, so not an assignment. */
    private static final Pattern NOT_MINE = Pattern.compile("(?i)\\b(assembly|convention|letter writing|prep)\\b|^\\W*memorial\\W*$");

    private static volatile List<Item> items = new ArrayList<>();
    private static volatile boolean loaded;

    private Assignments() {}

    static final class Item {
        final long id, start, end;
        final String title, note;
        final boolean allDay;

        Item(long id, String title, String note, long start, long end, boolean allDay) {
            this.id = id; this.title = title; this.note = note; this.start = start; this.end = end; this.allDay = allDay;
        }

        /** All-day events are stored at midnight UTC, whatever the time zone. */
        LocalDate date() {
            return Instant.ofEpochMilli(start).atZone(allDay ? ZoneOffset.UTC : ZoneId.systemDefault()).toLocalDate();
        }

        boolean over(long now) {
            if (allDay) return date().isBefore(LocalDate.now());
            return Math.max(end, start) < now;
        }

        /** "Thursday 7 January, 7:25pm" */
        String when() {
            String d = date().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK));
            if (allDay) return d;
            return d + ", " + Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("h:mma", Locale.UK)).toLowerCase(Locale.UK);
        }

        /** "Today", "Tomorrow", "In 8 days" */
        String soon() {
            long n = daysLeft();
            return n <= 0 ? "Today" : n == 1 ? "Tomorrow" : "In " + n + " days";
        }

        long daysLeft() { return ChronoUnit.DAYS.between(LocalDate.now(), date()); }

        @Override public boolean equals(Object o) {
            if (!(o instanceof Item)) return false;
            Item i = (Item) o;
            return id == i.id && start == i.start && end == i.end && allDay == i.allDay && title.equals(i.title) && note.equals(i.note);
        }
        @Override public int hashCode() { return Long.hashCode(id * 31 + start); }
    }

    /** False until the calendar has been read once, so the screen doesn't say "none" too early. */
    static boolean loaded() { return loaded; }

    /** What's still to come, soonest first. */
    static List<Item> upcoming() {
        long now = System.currentTimeMillis();
        List<Item> out = new ArrayList<>();
        for (Item i : items) if (!i.over(now)) out.add(i);
        return out;
    }

    static boolean counts(boolean inKingdom, String title, String description, boolean repeats) {
        if (description != null && description.contains(TAG)) return true;
        return inKingdom && !repeats && title != null && !title.trim().isEmpty() && !NOT_MINE.matcher(title).find();
    }

    /** The event's notes as one short plain line. */
    static String note(String description) {
        if (description == null) return "";
        String s = Meetings.clean(description.replace(TAG, " ").replaceAll("(?i)<br\\s*/?>|\\r?\\n", " \u00b7 "));
        s = s.replaceAll("(\\s*\u00b7\\s*)+", " \u00b7 ").replaceAll("^[\\s\u00b7]+|[\\s\u00b7]+$", "");
        return s.length() > 160 ? s.substring(0, 157).trim() + "\u2026" : s;
    }

    /** Reads the next six months. Returns true if anything changed. Run off the main thread. */
    static boolean refresh(Context c) {
        if (!StudySync.allowed(c)) return false;
        Set<Long> kingdom = new HashSet<>();
        List<Item> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();   // the same calendar can be on the phone under two accounts
        long now = System.currentTimeMillis();
        try {
            try (Cursor q = c.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI,
                    new String[]{CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}, null, null, null)) {
                while (q != null && q.moveToNext())
                    if (q.getString(1) != null && CALENDAR.equalsIgnoreCase(q.getString(1).trim())) kingdom.add(q.getLong(0));
            }
            try (Cursor q = c.getContentResolver().query(CalendarContract.Events.CONTENT_URI,
                    new String[]{CalendarContract.Events._ID, CalendarContract.Events.CALENDAR_ID, CalendarContract.Events.TITLE,
                            CalendarContract.Events.DESCRIPTION, CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND,
                            CalendarContract.Events.ALL_DAY, CalendarContract.Events.RRULE, CalendarContract.Events.ORIGINAL_SYNC_ID,
                            CalendarContract.Events.ORIGINAL_ID, CalendarContract.Events.STATUS},
                    CalendarContract.Events.DELETED + "=0 AND " + CalendarContract.Events.DTSTART + ">? AND "
                            + CalendarContract.Events.DTSTART + "<?",
                    new String[]{String.valueOf(now - 2 * DAY), String.valueOf(now + 183 * DAY)}, null)) {
                while (q != null && q.moveToNext()) {
                    if (!q.isNull(10) && q.getInt(10) == CalendarContract.Events.STATUS_CANCELED) continue;
                    // A changed single week of a repeating event has no rule of its own, but points to the original.
                    boolean repeats = has(q, 7) || has(q, 8) || has(q, 9);
                    String title = q.getString(2);
                    if (!counts(kingdom.contains(q.getLong(1)), title, q.getString(3), repeats)) continue;
                    title = title == null || title.trim().isEmpty() ? "Assignment" : title.trim();
                    long start = q.getLong(4);
                    if (!seen.add(title + "@" + start)) continue;
                    found.add(new Item(q.getLong(0), title, note(q.getString(3)), start, q.isNull(5) ? start : q.getLong(5), q.getInt(6) == 1));
                }
            }
        } catch (Exception e) {
            return false;
        }
        found.sort(Comparator.comparingLong(i -> i.start));
        boolean changed = !loaded || !found.equals(items);
        items = found;
        loaded = true;
        return changed;
    }

    private static boolean has(Cursor q, int col) { return !q.isNull(col) && !q.getString(col).isEmpty(); }
}
