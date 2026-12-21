package uk.jlewis.iconswap;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.provider.CalendarContract;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Subject card files ("things to remember") for the study screens.
 *
 * Each subject has one Markdown file: a "# title", "key: value" header lines, an intro,
 * then "## sections" holding "### question" cards with answer lines, optional "tags:"
 * and "weak: yes|no". The newest file wins, by its "updated:" date, from:
 *   1. the copy built into the app, 2. a file shared or picked on this device,
 *   3. a calendar entry tagged [jlewis:cards:<id>] (or [jlewis:cards:<id>:2] … for long files).
 *
 * Test results (which cards are weak) are kept per card and copied to an all-day calendar
 * entry per subject, tagged [jlewis:cardstate:<id>], so phone and tablet stay in step.
 */
final class Cards {
    private Cards() {}

    static final String[] IDS = {"rhs", "bhi", "english", "maths", "business", "technical-drawing", "handwriting", "spiritual"};

    static String shortName(String id) {
        switch (id) {
            case "rhs": return "RHS";
            case "bhi": return "BHI";
            case "english": return "English";
            case "maths": return "Maths";
            case "business": return "Business";
            case "technical-drawing": return "Technical drawing";
            case "handwriting": return "Handwriting";
            case "spiritual": return "Spiritual";
            default: return id;
        }
    }

    // ------------------------------------------------------------------ the model

    static final class Card {
        String section = "", q = "", a = "", tags = "";
        boolean fileWeak;
        String key(String subject) { return subject + ":" + Plants.norm(q.replace("*", "")); }
    }

    static final class Section {
        String name = "";
        final List<Card> cards = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
    }

    static final class Deck {
        String id = "", title = "", updated = "", where = "", weakPoints = "", about = "";
        final List<Section> sections = new ArrayList<>();
        List<Card> all() {
            List<Card> l = new ArrayList<>();
            for (Section s : sections) l.addAll(s.cards);
            return l;
        }
    }

    // ------------------------------------------------------------------ reading a file

    static Deck parse(String text) {
        Deck d = new Deck();
        if (text == null) return d;
        String[] lines = text.replace("\r", "").split("\n");
        boolean inHeader = true;
        StringBuilder about = new StringBuilder();
        Section sec = null;
        Card card = null;
        for (String raw : lines) {
            String line = raw.trim();
            if (inHeader) {
                if (line.startsWith("# ") && d.title.isEmpty()) { d.title = line.substring(2).trim(); continue; }
                if (line.equals("---")) { inHeader = false; continue; }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String k = line.substring(0, colon).trim().toLowerCase(Locale.UK), v = line.substring(colon + 1).trim();
                    if (k.equals("subject")) { d.id = v.toLowerCase(Locale.UK); continue; }
                    if (k.equals("updated")) { d.updated = v; continue; }
                    if (k.equals("where i am")) { d.where = v; continue; }
                    if (k.equals("weak points")) { d.weakPoints = v; continue; }
                }
                if (line.isEmpty()) { if (about.length() > 0 && !about.toString().endsWith("\n\n")) about.append("\n\n"); }
                else { if (about.length() > 0 && !about.toString().endsWith("\n")) about.append(' '); about.append(line); }
                continue;
            }
            if (line.equals("---")) { card = null; continue; }
            if (line.startsWith("### ")) {
                if (sec == null) { sec = new Section(); d.sections.add(sec); }
                card = new Card();
                card.section = sec.name;
                card.q = line.substring(4).trim();
                sec.cards.add(card);
                continue;
            }
            if (line.startsWith("## ")) {
                sec = new Section();
                sec.name = line.substring(3).trim();
                d.sections.add(sec);
                card = null;
                continue;
            }
            if (card != null) {
                String low = line.toLowerCase(Locale.UK);
                if (low.startsWith("tags:")) { card.tags = line.substring(5).trim(); continue; }
                if (low.startsWith("weak:")) { card.fileWeak = low.substring(5).trim().startsWith("y"); continue; }
                if (line.isEmpty()) { if (!card.a.isEmpty() && !card.a.endsWith("\n")) card.a += "\n"; continue; }
                card.a = card.a.isEmpty() || card.a.endsWith("\n") ? card.a + line : card.a + "\n" + line;
                continue;
            }
            if (!line.isEmpty()) {
                if (sec == null) { sec = new Section(); d.sections.add(sec); }
                sec.notes.add(line);
            }
        }
        d.about = about.toString().trim();
        for (Section s : d.sections) for (Card c : s.cards) c.a = c.a.trim();
        return d;
    }

    // ------------------------------------------------------------------ which copy of the file to use

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("cards", Context.MODE_PRIVATE); }
    private static File dir(Context c) { File f = new File(c.getFilesDir(), "cards"); f.mkdirs(); return f; }

    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
        }
        return sb.toString();
    }

    private static String bundled(Context c, String id) {
        try { return readAll(c.getAssets().open("cards/" + id + ".md")); } catch (Exception e) { return null; }
    }

    private static String imported(Context c, String id) {
        File f = new File(dir(c), id + ".md");
        if (!f.exists()) return null;
        try { return readAll(new java.io.FileInputStream(f)); } catch (Exception e) { return null; }
    }

    /** Saves a card file shared or picked on this device. Returns the subject id, or null if it isn't a card file. */
    static String importText(Context c, String text) {
        Deck d = parse(text);
        String id = d.id;
        boolean known = false;
        for (String k : IDS) if (k.equals(id)) known = true;
        if (!known) return null;
        try (FileOutputStream o = new FileOutputStream(new File(dir(c), id + ".md"))) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
        decks.remove(id);
        changes++;
        return id;
    }

    /** Calendar copies of card files, by subject id (parts joined in order). */
    private static Map<String, String> calendarFiles = new HashMap<>();
    private static long calendarReadAt;

    private static void readCalendarFiles(Context c) {
        long now = System.currentTimeMillis();
        if (now - calendarReadAt < 60_000) return;
        calendarReadAt = now;
        if (!Plants.canReadCalendar(c)) return;
        Map<String, TreeMap<Integer, String>> parts = new HashMap<>();
        try (Cursor q = c.getContentResolver().query(CalendarContract.Events.CONTENT_URI,
                new String[]{CalendarContract.Events.DESCRIPTION},
                CalendarContract.Events.DESCRIPTION + " LIKE ? AND " + CalendarContract.Events.DELETED + "=0",
                new String[]{"%[jlewis:cards:%"}, null)) {
            while (q != null && q.moveToNext()) {
                String d = clean(q.getString(0));
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[jlewis:cards:([a-z-]+)(?::(\\d+))?\\]").matcher(d);
                if (!m.find()) continue;
                String id = m.group(1);
                int part = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
                String body = d.substring(m.end()).replaceFirst("^\\s*\\n", "");
                parts.computeIfAbsent(id, k -> new TreeMap<>()).put(part, body);
            }
        } catch (Exception ignored) {}
        Map<String, String> out = new HashMap<>();
        for (Map.Entry<String, TreeMap<Integer, String>> e : parts.entrySet()) {
            StringBuilder sb = new StringBuilder();
            for (String b : e.getValue().values()) sb.append(b).append('\n');
            out.put(e.getKey(), sb.toString());
        }
        if (!out.equals(calendarFiles)) { calendarFiles = out; decks.clear(); changes++; }
    }

    private static String clean(String d) {
        if (d == null) return "";
        return d.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]+>", "")
                .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">");
    }

    private static final Map<String, Deck> decks = new HashMap<>();
    static int changes;

    /** The newest copy of a subject's cards (by its "updated:" date; on a tie, this device's import wins). */
    static Deck deck(Context c, String id) {
        readCalendarFiles(c);
        Deck cached = decks.get(id);
        if (cached != null) return cached;
        Deck best = null;
        for (String text : new String[]{bundled(c, id), calendarFiles.get(id), imported(c, id)}) {
            if (text == null) continue;
            Deck d = parse(text);
            if (d.id.isEmpty()) d.id = id;
            if (!d.id.equals(id)) continue;
            if (best == null || d.updated.compareTo(best.updated) >= 0) best = d;
        }
        if (best == null) { best = new Deck(); best.id = id; best.title = shortName(id); }
        if (id.equals("rhs")) addCharterPlants(c, best);
        decks.put(id, best);
        return best;
    }

    static void forget() { decks.clear(); calendarReadAt = 0; }

    /** RHS: every plant from the Education Charter's plant table becomes a card too (merged by botanical name). */
    private static void addCharterPlants(Context c, Deck d) {
        List<Plants.Plant> plants = Plants.charterNow(c);
        if (plants.isEmpty()) return;
        Section target = null;
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Section s : d.sections) {
            if (s.name.toLowerCase(Locale.UK).contains("plant")) target = target == null ? s : target;
            for (Card cd : s.cards) have.add(Plants.norm(cd.q.replace("*", "")));
        }
        if (target == null) { target = new Section(); target.name = "Plants to learn"; d.sections.add(target); }
        for (Plants.Plant p : plants) {
            if (!have.add(Plants.norm(p.bot))) continue;
            Card cd = new Card();
            cd.section = target.name;
            cd.q = p.bot;
            StringBuilder a = new StringBuilder();
            if (!p.common.isEmpty()) a.append("- **Common name:** ").append(p.common).append('\n');
            if (!p.family.isEmpty()) a.append("- **Family:** ").append(p.family).append('\n');
            if (!p.type.isEmpty()) a.append("- **Habit:** ").append(p.type).append('\n');
            if (!p.care.isEmpty()) a.append("- **Care point:** ").append(p.care);
            cd.a = a.toString().trim();
            cd.tags = "plant";
            target.cards.add(cd);
        }
    }

    // ------------------------------------------------------------------ test results

    static final class State { int box; boolean missed; long t; }

    private static final Map<String, Map<String, State>> states = new HashMap<>();

    private static Map<String, State> states(Context c, String subject) {
        Map<String, State> m = states.get(subject);
        if (m != null) return m;
        m = new LinkedHashMap<>();
        String raw = sp(c).getString("state:" + subject, "");
        for (String line : raw.split("\n")) decodeInto(m, line);
        states.put(subject, m);
        return m;
    }

    private static void decodeInto(Map<String, State> m, String line) {
        String[] f = line.split("\\|");
        if (f.length < 4) return;
        try {
            State s = new State();
            s.box = Integer.parseInt(f[1]);
            s.missed = "1".equals(f[2]);
            s.t = Long.parseLong(f[3]);
            State old = m.get(f[0]);
            if (old == null || s.t > old.t) m.put(f[0], s);
        } catch (Exception ignored) {}
    }

    private static String encode(Map<String, State> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, State> e : m.entrySet())
            sb.append(e.getKey().replace("|", "/").replace("\n", " ")).append('|').append(e.getValue().box).append('|')
                    .append(e.getValue().missed ? "1" : "0").append('|').append(e.getValue().t).append('\n');
        return sb.toString();
    }

    private static void save(Context c, String subject) {
        sp(c).edit().putString("state:" + subject, encode(states(c, subject))).apply();
    }

    static State state(Context c, String subject, Card card) {
        State s = states(c, subject).get(card.key(subject));
        return s == null ? new State() : s;
    }

    /** Weak: marked weak in the file or missed in a test, until right three times in a row. */
    static boolean isWeak(Context c, String subject, Card card) {
        State s = states(c, subject).get(card.key(subject));
        if (s == null) return card.fileWeak;
        return s.box < 3 && (s.missed || card.fileWeak);
    }

    static void mark(Context c, String subject, Card card, boolean right) {
        State s = states(c, subject).get(card.key(subject));
        if (s == null) s = new State();
        if (right) { s.box = Math.min(3, s.box + 1); if (s.box >= 3) s.missed = false; }
        else { s.box = 0; s.missed = true; }
        s.t = System.currentTimeMillis();
        states(c, subject).put(card.key(subject), s);
        save(c, subject);
        pushLater(c, subject);
    }

    /** A plain number kept with the test results (used for the next Palmer lesson). */
    static int number(Context c, String subject, String name, int def) {
        State s = states(c, subject).get("_" + name);
        return s == null ? def : s.box;
    }

    static void setNumber(Context c, String subject, String name, int value) {
        State s = new State();
        s.box = value;
        s.t = System.currentTimeMillis();
        states(c, subject).put("_" + name, s);
        save(c, subject);
        pushLater(c, subject);
    }

    /** Weak and missed cards first, then cards not seen for longest (unseen first). */
    static List<Card> order(Context c, String subject, List<Card> cards) {
        List<Card> l = new ArrayList<>(cards);
        java.util.Collections.shuffle(l);
        l.sort((x, y) -> {
            boolean wx = isWeak(c, subject, x), wy = isWeak(c, subject, y);
            if (wx != wy) return wx ? -1 : 1;
            State sx = state(c, subject, x), sy = state(c, subject, y);
            if (sx.box != sy.box) return Integer.compare(sx.box, sy.box);
            return Long.compare(sx.t, sy.t);
        });
        return l;
    }

    // ------------------------------------------------------------------ keeping phone and tablet in step

    private static final android.os.Handler H = new android.os.Handler(android.os.Looper.getMainLooper());
    private static final Map<String, Runnable> pending = new HashMap<>();

    private static void pushLater(Context c, String subject) {
        Context app = c.getApplicationContext();
        Runnable old = pending.remove(subject);
        if (old != null) H.removeCallbacks(old);
        Runnable r = () -> {
            pending.remove(subject);
            String body = encode(states(app, subject));
            new Thread(() -> writeState(app, subject, body)).start();
        };
        pending.put(subject, r);
        H.postDelayed(r, 4000);
    }

    private static void writeState(Context c, String subject, String body) {
        long cal = StudySync.calendar(c);
        if (cal < 0) return;
        String tag = "[jlewis:cardstate:" + subject + "]";
        ContentResolver r = c.getContentResolver();
        try {
            r.delete(CalendarContract.Events.CONTENT_URI,
                    CalendarContract.Events.CALENDAR_ID + "=? AND " + CalendarContract.Events.DESCRIPTION + " LIKE ?",
                    new String[]{String.valueOf(cal), "%" + tag + "%"});
            long start = java.time.LocalDate.of(2026, 12, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, cal);
            v.put(CalendarContract.Events.TITLE, "Lewis George progress: " + shortName(subject));
            v.put(CalendarContract.Events.DESCRIPTION, tag + "\nTest results from Lewis George, kept in step between phone and tablet. Please don't edit.\n" + body);
            v.put(CalendarContract.Events.DTSTART, start);
            v.put(CalendarContract.Events.DTEND, start + 24 * 3600 * 1000L);
            v.put(CalendarContract.Events.ALL_DAY, 1);
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
            v.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE);
            v.put(CalendarContract.Events.HAS_ALARM, 0);
            r.insert(CalendarContract.Events.CONTENT_URI, v);
            StudySync.nudge(c);
        } catch (Exception ignored) {}
    }

    private static long pulledAt;

    /** Brings in results saved on the other device (newest result per card wins). Call off the main thread. */
    static boolean pull(Context c) {
        long now = System.currentTimeMillis();
        if (now - pulledAt < 60_000 || !Plants.canReadCalendar(c)) return false;
        pulledAt = now;
        boolean changed = false;
        try (Cursor q = c.getContentResolver().query(CalendarContract.Events.CONTENT_URI,
                new String[]{CalendarContract.Events.DESCRIPTION},
                CalendarContract.Events.DESCRIPTION + " LIKE ? AND " + CalendarContract.Events.DELETED + "=0",
                new String[]{"%[jlewis:cardstate:%"}, null)) {
            while (q != null && q.moveToNext()) {
                String d = clean(q.getString(0));
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[jlewis:cardstate:([a-z-]+)\\]").matcher(d);
                if (!m.find()) continue;
                String subject = m.group(1);
                synchronized (Cards.class) {
                    Map<String, State> mine = states(c, subject);
                    String before = encode(mine);
                    for (String line : d.split("\n")) decodeInto(mine, line.trim());
                    if (!before.equals(encode(mine))) { save(c, subject); changed = true; }
                }
            }
        } catch (Exception ignored) {}
        if (changed) changes++;
        return changed;
    }
}
