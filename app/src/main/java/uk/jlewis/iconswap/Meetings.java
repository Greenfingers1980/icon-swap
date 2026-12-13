package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The next meetings and what to prepare for each, from the week's page on wol.jw.org
 * (the Watchtower Online Library). Only titles and headings are kept, with links to read the material.
 */
final class Meetings {

    static final String MIDWEEK = "midweek", WEEKEND = "weekend";
    private static final String BASE = "https://wol.jw.org";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("meetings", Context.MODE_PRIVATE); }

    // ---- times (editable: "Thu 19:25", "Sun 10:00") ----

    static String timeText(Context c, String kind) {
        return p(c).getString("time_" + kind, MIDWEEK.equals(kind) ? "Thu 19:25" : "Sun 10:00");
    }

    static boolean setTimeText(Context c, String kind, String text) {
        if (parse(text) == null) return false;
        p(c).edit().putString("time_" + kind, text.trim()).apply();
        return true;
    }

    /** {day, hour, minute} from "Thu 19:25" / "Thursday 7:25pm"; null if it can't be read. */
    static int[] parse(String t) {
        Matcher m = Pattern.compile("(?i)\\s*(mon|tue|wed|thu|fri|sat|sun)[a-z]*\\s+(\\d{1,2})[:.](\\d{2})\\s*(am|pm)?\\s*").matcher(t);
        if (!m.matches()) return null;
        String[] days = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};
        int day = 0;
        for (int i = 0; i < 7; i++) if (days[i].equals(m.group(1).toLowerCase(Locale.UK))) day = i + 1;
        int h = Integer.parseInt(m.group(2)), min = Integer.parseInt(m.group(3));
        String ap = m.group(4);
        if (ap != null) { ap = ap.toLowerCase(Locale.UK); if (ap.equals("pm") && h < 12) h += 12; if (ap.equals("am") && h == 12) h = 0; }
        if (h > 23 || min > 59) return null;
        return new int[]{day, h, min};
    }

    /** The next time this meeting starts (it counts as "next" until 2 hours after it begins). */
    static LocalDateTime next(Context c, String kind) {
        int[] t = parse(timeText(c, kind));
        if (t == null) t = MIDWEEK.equals(kind) ? new int[]{4, 19, 25} : new int[]{7, 10, 0};
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime at = LocalDate.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.of(t[0]))).atTime(LocalTime.of(t[1], t[2]));
        if (now.isAfter(at.plusHours(2))) at = at.plusWeeks(1);
        return at;
    }

    /** "4 days 6 hours", "5 hours 12 min", "Now". */
    static String countdown(LocalDateTime at) {
        Duration d = Duration.between(LocalDateTime.now(), at);
        if (d.isNegative()) return "Meeting time now";
        long days = d.toDays(), hours = d.toHours() % 24, mins = d.toMinutes() % 60;
        if (days > 0) return days + (days == 1 ? " day " : " days ") + hours + (hours == 1 ? " hour" : " hours");
        if (hours > 0) return hours + (hours == 1 ? " hour " : " hours ") + mins + " min";
        return mins + " min";
    }

    // ---- prepared ticks (one per meeting date) ----

    private static String key(String kind, LocalDateTime at) { return "prep_" + kind + "_" + at.toLocalDate(); }
    /** Ticked on this device, or on the other one (through the shared calendar). */
    static boolean prepared(Context c, String kind, LocalDateTime at) {
        String k = key(kind, at);
        if (p(c).contains(k)) return p(c).getBoolean(k, false);
        return StudySync.isPrepared(kind + "_" + at.toLocalDate());
    }

    static void setPrepared(Context c, String kind, LocalDateTime at, boolean on) {
        p(c).edit().putBoolean(key(kind, at), on).apply();
        final Context app = c.getApplicationContext();
        String label = (MIDWEEK.equals(kind) ? "midweek meeting" : "Watchtower study") + " " + at.toLocalDate();
        new Thread(() -> { StudySync.setPrepared(app, kind + "_" + at.toLocalDate(), label, at.toLocalDate(), on); StudySync.nudge(app); }).start();
    }

    // ---- the week's material ----

    static final class Week {
        String workbookTitle = "", workbookUrl = "", articleTitle = "", articleUrl = "";
        final List<String[]> outline = new ArrayList<>();   // {level, text} from the workbook page
    }

    private static String weekKey(LocalDate d) {
        return d.get(IsoFields.WEEK_BASED_YEAR) + "/" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
    }

    /** What's saved for the week holding this date, or null if not fetched yet. */
    static Week cached(Context c, LocalDate d) {
        String s = p(c).getString("week_" + weekKey(d), null);
        if (s == null) return null;
        try {
            JSONObject j = new JSONObject(s);
            Week w = new Week();
            w.workbookTitle = j.optString("wt"); w.workbookUrl = j.optString("wu");
            w.articleTitle = j.optString("at"); w.articleUrl = j.optString("au");
            JSONArray o = j.optJSONArray("o");
            if (o != null) for (int i = 0; i < o.length(); i++) {
                JSONArray r = o.getJSONArray(i);
                w.outline.add(new String[]{r.getString(0), r.getString(1)});
            }
            return w;
        } catch (Exception e) { return null; }
    }

    static boolean stale(Context c, LocalDate d) {
        long at = p(c).getLong("fetched_" + weekKey(d), 0);
        Week w = cached(c, d);
        boolean thin = w == null || w.outline.isEmpty() || w.articleTitle.isEmpty();
        return thin ? System.currentTimeMillis() - at > 15 * 60 * 1000L : System.currentTimeMillis() - at > 24 * 3600 * 1000L;
    }

    /** Fetches and saves the week's titles and headings. Run off the main thread. */
    static Week fetch(Context c, LocalDate d) throws Exception {
        String k = weekKey(d);
        p(c).edit().putLong("fetched_" + k, System.currentTimeMillis()).apply();
        String html = get(BASE + "/en/wol/meetings/r1/lp-e/" + k);
        Week w = new Week();
        String[] wb = linkAfter(html, "Life and Ministry");
        if (wb != null) { w.workbookUrl = wb[0]; w.workbookTitle = wb[1]; }
        String[] ar = linkAfter(html, "Watchtower Study");
        if (ar != null) {
            w.articleUrl = ar[0];
            String t = ar[1];
            int cut = t.indexOf("The Watchtower");
            w.articleTitle = (cut > 0 ? t.substring(0, cut) : t).trim();
        }
        if (!w.workbookUrl.isEmpty()) {
            String page = get(w.workbookUrl);
            Matcher m = Pattern.compile("(?is)<h([123])[^>]*>(.*?)</h\\1>").matcher(page);
            while (m.find()) {
                String text = clean(m.group(2));
                if (!text.isEmpty()) w.outline.add(new String[]{m.group(1), text});
            }
        }
        JSONObject j = new JSONObject().put("wt", w.workbookTitle).put("wu", w.workbookUrl)
                .put("at", w.articleTitle).put("au", w.articleUrl);
        JSONArray o = new JSONArray();
        for (String[] r : w.outline) o.put(new JSONArray().put(r[0]).put(r[1]));
        j.put("o", o);
        p(c).edit().putString("week_" + k, j.toString()).apply();
        return w;
    }

    /** The first publication link after a heading: {absolute url, link text}. */
    private static String[] linkAfter(String html, String heading) {
        int at = html.indexOf(heading);
        if (at < 0) return null;
        Matcher m = Pattern.compile("(?is)<a[^>]+href=\"([^\"]*/wol/d/[^\"]+)\"[^>]*>(.*?)</a>").matcher(html);
        if (!m.find(at)) return null;
        String href = m.group(1);
        if (href.startsWith("/")) href = BASE + href;
        return new String[]{href, clean(m.group(2))};
    }

    static String clean(String s) {
        s = s.replaceAll("(?is)<[^>]+>", " ")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#39;", "'").replace("&rsquo;", "’")
                .replace("&lsquo;", "‘").replace("&quot;", "\"").replace("&ldquo;", "“").replace("&rdquo;", "”")
                .replace("&mdash;", "—").replace("&ndash;", "–");
        s = s.replaceAll("&#(\\d+);", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) J Lewis Home");
        h.setRequestProperty("Accept-Language", "en-GB,en");
        if (h.getResponseCode() >= 400) throw new Exception("HTTP " + h.getResponseCode());
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
