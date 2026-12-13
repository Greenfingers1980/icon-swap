package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;


import java.time.LocalDate;

/**
 * Study lessons on demand. Each button opens Claude with a ready-typed request to start that subject's
 * own scheduled lesson task now, so the lesson is exactly the one he already gets, with its trackers
 * and course files, just when he chooses rather than at a set time.
 */
final class Lessons {

    static final class Subject {
        final String id, name, task, routine, focus;
        final double perWeek;   // planned lessons a week
        Subject(String id, String name, String task, String routine, double perWeek, String focus) {
            this.id = id; this.name = name; this.task = task; this.routine = routine; this.perWeek = perWeek; this.focus = focus;
        }
    }

    /** routine = which Claude task (and so which link and token) the button starts. */
    static final Subject[] SUBJECTS = {
            new Subject("bible", "Personal Bible study", "Personal Bible study", "bible", 7, null),
            new Subject("ministry", "Ministry drill", "Evening ministry conversation drill", "ministry", 7, null),
            new Subject("bhi", "BHI", "BHI morning study", "bhi", 7, null),
            new Subject("rhs", "RHS Level 2", "RHS Level 2 daily lesson", "rhs", 7, null),
            new Subject("maths", "Maths", "Morning skills session (English, maths, thinking, handwriting)", "skills", 3.5,
                    "Today teach MATHS ONLY: skip English, critical thinking and handwriting."),
            new Subject("english", "English", "Morning skills session (English, maths, thinking, handwriting)", "skills", 3.5,
                    "Today teach ENGLISH ONLY: skip maths, critical thinking and handwriting."),
            new Subject("roleplay", "Conversation role-play", "Daily business conversation role-play", "roleplay", 7, null),
            new Subject("business", "Business lesson", "Business lesson", "business", 2, null),
    };

    /** Each subject's Claude scheduled task, by routine. */
    static String taskId(Subject s) {
        switch (s.routine) {
            case "bible": return "trig_01SRs46MMuTJhgEyuaxNZZzL";
            case "ministry": return "trig_01AdW9SdQJwwyG3LkWpQAi2b";
            case "bhi": return "trig_01MwnuxBb2hibbYNTrZjAdhk";
            case "rhs": return "trig_01RyaKPNZYRxPwaotP2usf7Y";
            case "skills": return "trig_01XokeeK1DcTkGwWhtLVHLvf";
            case "roleplay": return "trig_018w5zjh9LHMjfyBQ2KVoZJm";
            case "business": return "trig_019r5wvMinbXnZxDci2GUx66";
            default: return "";
        }
    }

    /**
     * The message the button puts into Claude: asks Claude to start the lesson task now and pass the
     * "where you are" note into it. The lesson then arrives exactly as the scheduled one does.
     */
    static String message(Context c, Subject s) {
        return "Please start my " + s.name + " lesson now. Run my scheduled task \u201c" + s.task + "\u201d (" + taskId(s)
                + ") straight away with fire_trigger, passing the note below as its text. Then just tell me in one line that it\u2019s on its way.\n\n"
                + "Note for the lesson: " + note(c, s);
    }

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("lessons", Context.MODE_PRIVATE); }

    // ---- pace ----

    private static long today() { return LocalDate.now().toEpochDay(); }

    /** Days a lesson was started: this device's own record plus the shared calendar (phone and tablet). */
    static java.util.Set<Long> days(Context c, Subject s) {
        java.util.Set<Long> d = new java.util.HashSet<>();
        for (String x : p(c).getStringSet("days_" + s.id, new java.util.HashSet<>())) {
            try { d.add(Long.parseLong(x)); } catch (Exception ignored) {}
        }
        long oldLast = p(c).getLong("last_" + s.id, -1), oldFirst = p(c).getLong("first_" + s.id, -1);   // from 5.2–5.5
        if (oldLast >= 0) d.add(oldLast);
        if (oldFirst >= 0) d.add(oldFirst);
        d.addAll(StudySync.lessonDays(s.id));
        return d;
    }

    static long lastDay(Context c, Subject s) {
        long m = -1;
        for (long d : days(c, s)) m = Math.max(m, d);
        return m;
    }

    /** Lessons started on different days. */
    static int done(Context c, Subject s) { return days(c, s).size(); }

    static void markStarted(Context c, Subject s) {
        java.util.Set<String> d = new java.util.HashSet<>(p(c).getStringSet("days_" + s.id, new java.util.HashSet<>()));
        d.add(String.valueOf(today()));
        p(c).edit().putStringSet("days_" + s.id, d).apply();
        final Context app = c.getApplicationContext();
        new Thread(() -> { StudySync.recordLesson(app, s.id, s.name); StudySync.nudge(app); }).start();
    }

    /** Positive = lessons behind the planned pace, negative = ahead, since the first lesson from a button. */
    static int behind(Context c, Subject s) {
        java.util.Set<Long> d = days(c, s);
        if (d.isEmpty()) return 0;
        long first = Long.MAX_VALUE;
        for (long x : d) first = Math.min(first, x);
        long span = today() - first + 1;
        int expected = (int) Math.ceil(span * s.perWeek / 7.0);
        return expected - d.size();
    }

    /** One short line for the button, e.g. "Last: 2 days ago · 1 behind". */
    static String status(Context c, Subject s) {
        long last = lastDay(c, s);
        String when;
        if (last < 0) when = "Not started from here yet";
        else {
            long d = today() - last;
            when = d == 0 ? "Done today" : d == 1 ? "Last: yesterday" : "Last: " + d + " days ago";
        }
        int b = behind(c, s);
        String pace = last < 0 ? "" : b > 0 ? " · " + b + " behind" : b < 0 ? " · " + (-b) + " ahead" : " · on track";
        return when + pace;
    }

    private static String plan(Subject s) {
        if (s.perWeek >= 7) return "daily";
        if (s.perWeek >= 3) return "every other day";
        return (int) s.perWeek + " a week";
    }

    /** The note sent with the lesson, so Claude opens with where he is and how to catch up. */
    static String note(Context c, Subject s) {
        long last = lastDay(c, s);
        String lastText = last < 0 ? "this is the first one started from the launcher"
                : (today() - last) == 0 ? "earlier today" : (today() - last) + " days ago (" + LocalDate.ofEpochDay(last) + ")";
        StringBuilder b = new StringBuilder();
        b.append("Matthew is starting this ").append(s.name).append(" lesson himself, from a button on his phone's home screen, ")
                .append("instead of it arriving automatically at a set time. ");
        if (s.focus != null) b.append(s.focus).append(" ");
        b.append("His last ").append(s.name).append(" lesson from the button: ").append(lastText).append(". Planned pace: ")
                .append(plan(s)).append(". ");
        b.append("Before the lesson, start with a short section headed \"Where you are\": using the dates and scores in his tracker ")
                .append("or progress doc for this course, say plainly how many lessons he is behind or ahead of his planned pace ")
                .append("(and against any target date, such as the BHI exam in May 2027), then give a simple, kind plan to get back ")
                .append("on track: at most one extra short session a day, no guilt. Then give today's lesson as normal. ")
                .append("Today's date: ").append(LocalDate.now()).append(".");
        return b.toString();
    }

}
