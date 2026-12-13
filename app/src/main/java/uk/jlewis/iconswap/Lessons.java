package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * Study lessons on demand. Each subject starts one of Matthew's Claude lesson tasks through that
 * task's own API link (set up once at claude.ai/code/routines), so the lesson is exactly the one he
 * already gets, with its trackers and course files, just when he chooses rather than at a set time.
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
            new Subject("bible", "Personal Bible study", "Personal Bible study (not set up yet)", "bible", 7, null),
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

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("lessons", Context.MODE_PRIVATE); }

    // ---- the link and token for each Claude task ----

    static boolean isSetUp(Context c, Subject s) {
        return !p(c).getString("url_" + s.routine, "").isEmpty() && !p(c).getString("token_" + s.routine, "").isEmpty();
    }

    static String url(Context c, Subject s) { return p(c).getString("url_" + s.routine, ""); }

    static void setUp(Context c, Subject s, String url, String token) {
        p(c).edit().putString("url_" + s.routine, url.trim()).putString("token_" + s.routine, token.trim()).apply();
    }

    static void forget(Context c, Subject s) {
        p(c).edit().remove("url_" + s.routine).remove("token_" + s.routine).apply();
    }

    // ---- pace ----

    private static long today() { return LocalDate.now().toEpochDay(); }

    static long lastDay(Context c, Subject s) { return p(c).getLong("last_" + s.id, -1); }

    /** Lessons started on different days since the first one from the launcher. */
    static int done(Context c, Subject s) { return p(c).getInt("done_" + s.id, 0); }

    static void markStarted(Context c, Subject s) {
        SharedPreferences sp = p(c);
        long t = today();
        SharedPreferences.Editor e = sp.edit();
        if (sp.getLong("first_" + s.id, -1) < 0) e.putLong("first_" + s.id, t);
        if (sp.getLong("last_" + s.id, -1) != t) e.putInt("done_" + s.id, sp.getInt("done_" + s.id, 0) + 1);
        e.putLong("last_" + s.id, t).apply();
    }

    /** Positive = lessons behind the planned pace, negative = ahead, since the first launcher lesson. */
    static int behind(Context c, Subject s) {
        long first = p(c).getLong("first_" + s.id, -1);
        if (first < 0) return 0;
        long days = today() - first + 1;
        int expected = (int) Math.ceil(days * s.perWeek / 7.0);
        return expected - done(c, s);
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

    /** Starts the lesson. Returns the Claude session link to open. Throws with a plain-English reason. */
    static String fire(Context c, Subject s) throws Exception {
        String url = p(c).getString("url_" + s.routine, ""), token = p(c).getString("token_" + s.routine, "");
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setDoOutput(true);
        h.setRequestProperty("Authorization", "Bearer " + token);
        h.setRequestProperty("anthropic-version", "2023-06-01");
        h.setRequestProperty("anthropic-beta", "experimental-cc-routine-2026-04-01");
        h.setRequestProperty("Content-Type", "application/json");
        byte[] body = new JSONObject().put("text", note(c, s)).toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream o = h.getOutputStream()) { o.write(body); }
        int code = h.getResponseCode();
        String text = read(code >= 400 ? h.getErrorStream() : h.getInputStream());
        if (code == 401 || code == 403) throw new Exception("Claude didn't accept the token. Make a new one for \"" + s.task + "\" and paste it in again.");
        if (code == 404) throw new Exception("Claude couldn't find that lesson task. Check the link for \"" + s.task + "\".");
        if (code == 429) throw new Exception("Too many lessons started today for this task. Try again later.");
        if (code >= 400) throw new Exception("Claude said no (" + code + "). Try again in a minute.");
        JSONObject j = new JSONObject(text);
        String session = j.optString("claude_code_session_url", "");
        return session.isEmpty() ? "https://claude.ai/code" : session;
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
