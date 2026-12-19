package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The plant quiz: a starter set of garden plants plus the plants from your RHS lessons.
 * Each plant has its own score in each quiz mode. A plant counts as known after
 * three right in a row; anything missed comes back first.
 */
final class Plants {
    private Plants() {}

    static final String DESCRIBE = "describe", SPELL = "spell", NAME = "name";

    static final class Plant {
        String bot = "", common = "", family = "", type = "", features = "", care = "";
        boolean mine;
        String key() { return norm(bot); }
    }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("plants", Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ the plants

    private static List<Plant> starterCache;

    static List<Plant> starter(Context c) {
        if (starterCache != null) return starterCache;
        List<Plant> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("plants/starter.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] f = line.split("\\|", -1);
                if (f.length < 2) continue;
                Plant p = new Plant();
                p.bot = f[0].trim();
                p.common = f[1].trim();
                if (f.length > 2) p.family = f[2].trim();
                if (f.length > 3) p.type = f[3].trim();
                if (f.length > 4) p.features = f[4].trim();
                if (f.length > 5) p.care = f[5].trim();
                out.add(p);
            }
        } catch (Exception ignored) {}
        starterCache = out;
        return out;
    }

    static List<Plant> mine(Context c) {
        List<Plant> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("mine", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Plant p = new Plant();
                p.bot = o.optString("bot");
                p.common = o.optString("common");
                p.family = o.optString("family");
                p.type = o.optString("type");
                p.features = o.optString("features");
                p.care = o.optString("care");
                p.mine = true;
                if (!p.bot.isEmpty()) out.add(p);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void saveMine(Context c, List<Plant> l) {
        JSONArray a = new JSONArray();
        try {
            for (Plant p : l) {
                JSONObject o = new JSONObject();
                o.put("bot", p.bot); o.put("common", p.common); o.put("family", p.family);
                o.put("type", p.type); o.put("features", p.features); o.put("care", p.care);
                a.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString("mine", a.toString()).apply();
    }

    /** Adds plants (or fills in missing details for ones already there). Returns how many are new. */
    static int addMine(Context c, List<Plant> add) {
        List<Plant> l = mine(c);
        int added = 0;
        for (Plant p : add) {
            Plant same = null;
            for (Plant q : l) if (q.key().equals(p.key())) { same = q; break; }
            if (same == null) { p.mine = true; l.add(p); added++; }
            else {
                if (same.common.isEmpty()) same.common = p.common;
                if (same.family.isEmpty()) same.family = p.family;
                if (same.type.isEmpty()) same.type = p.type;
                if (same.features.isEmpty()) same.features = p.features;
                if (same.care.isEmpty()) same.care = p.care;
            }
        }
        saveMine(c, l);
        return added;
    }

    static void removeMine(Context c, String key) {
        List<Plant> l = mine(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).key().equals(key)) l.remove(i);
        saveMine(c, l);
    }

    // ------------------------------------------------------------------ the charter's plant list (via Google Calendar)

    static final String TAG = "[jlewis:plants]";

    static boolean canReadCalendar(Context c) {
        return c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Reads the mirror of the Education Charter's "Plant names to learn" table, kept in
     * all-day calendar entries tagged [jlewis:plants], one line per plant:
     *   PLANT | botanical | common | family | habit | care | lesson
     * The last good copy is kept, so the quiz still works offline.
     */
    static List<Plant> charter(Context c) {
        List<Plant> out = new ArrayList<>();
        boolean read = false;
        if (canReadCalendar(c)) {
            android.database.Cursor cur = null;
            try {
                cur = c.getContentResolver().query(android.provider.CalendarContract.Events.CONTENT_URI,
                        new String[]{android.provider.CalendarContract.Events.TITLE, android.provider.CalendarContract.Events.DESCRIPTION},
                        android.provider.CalendarContract.Events.DESCRIPTION + " LIKE ? AND " + android.provider.CalendarContract.Events.DELETED + "=0",
                        new String[]{"%" + TAG + "%"}, android.provider.CalendarContract.Events.TITLE + " ASC");
                if (cur != null) {
                    read = true;
                    Set<String> seen = new HashSet<>();
                    while (cur.moveToNext()) {
                        String d = cur.getString(1);
                        if (d == null) continue;
                        d = d.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"");
                        for (String line : d.split("\n")) {
                            line = line.trim();
                            if (!line.toUpperCase(Locale.UK).startsWith("PLANT") || !line.contains("|")) continue;
                            String[] f = line.split("\\|", -1);
                            if (f.length < 3 || f[1].trim().isEmpty()) continue;
                            Plant p = new Plant();
                            p.bot = f[1].trim();
                            p.common = f[2].trim();
                            if (f.length > 3) p.family = f[3].trim();
                            if (f.length > 4) p.type = f[4].trim();
                            if (f.length > 5) p.care = f[5].trim();
                            if (f.length > 6 && !f[6].trim().isEmpty()) p.features = "";
                            if (seen.add(p.key())) out.add(p);
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (cur != null) cur.close();
            }
        }
        if (read && !out.isEmpty()) {
            saveList(c, "charter", out);
            sp(c).edit().putLong("charter_at", System.currentTimeMillis()).apply();
            return out;
        }
        return loadList(c, "charter");
    }

    static long charterCheckedAt(Context c) { return sp(c).getLong("charter_at", 0); }

    private static void saveList(Context c, String key, List<Plant> l) {
        JSONArray a = new JSONArray();
        try {
            for (Plant p : l) {
                JSONObject o = new JSONObject();
                o.put("bot", p.bot); o.put("common", p.common); o.put("family", p.family);
                o.put("type", p.type); o.put("features", p.features); o.put("care", p.care);
                a.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString(key, a.toString()).apply();
    }

    private static List<Plant> loadList(Context c, String key) {
        List<Plant> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Plant p = new Plant();
                p.bot = o.optString("bot"); p.common = o.optString("common"); p.family = o.optString("family");
                p.type = o.optString("type"); p.features = o.optString("features"); p.care = o.optString("care");
                if (!p.bot.isEmpty()) out.add(p);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static List<Plant> charterCache;
    private static long charterCacheAt;

    /** The charter list, re-read from the calendar at most once a minute. */
    static List<Plant> charterNow(Context c) {
        long now = System.currentTimeMillis();
        if (charterCache == null || now - charterCacheAt > 60_000) {
            // ask Google to refresh the calendar a few times a day, so new plants arrive by themselves
            if (now - sp(c).getLong("nudged", 0) > 6 * 3_600_000L) {
                StudySync.nudge(c);
                sp(c).edit().putLong("nudged", now).apply();
            }
            charterCache = charter(c);
            charterCacheAt = now;
        }
        return charterCache;
    }

    static void forgetCharterCache() { charterCache = null; }

    /** Which plants the quiz uses: "charter" (default: only your RHS lesson plants), "both" (charter plus starter set) or "starter". */
    static String deckChoice(Context c) {
        String d = sp(c).getString("deck2", "charter");
        return d;
    }
    static void setDeckChoice(Context c, String v) { sp(c).edit().putString("deck2", v).apply(); }

    static List<Plant> deck(Context c) {
        String d = deckChoice(c);
        List<Plant> out = new ArrayList<>();
        if (!"starter".equals(d)) out.addAll(charterNow(c));
        if (!"charter".equals(d)) {
            Set<String> have = new HashSet<>();
            for (Plant p : out) have.add(p.key());
            for (Plant p : mine(c)) if (have.add(p.key())) out.add(p);
            for (Plant p : starter(c)) if (have.add(p.key())) out.add(p);
        }
        return out;
    }

    static String mode(Context c) { return sp(c).getString("mode", DESCRIBE); }
    static void setMode(Context c, String m) { sp(c).edit().putString("mode", m).apply(); }

    // ------------------------------------------------------------------ scores

    static int box(Context c, String mode, Plant p) { return sp(c).getInt("b:" + mode + ":" + p.key(), 0); }

    static void mark(Context c, String mode, Plant p, boolean right) {
        int b = box(c, mode, p);
        sp(c).edit()
                .putInt("b:" + mode + ":" + p.key(), right ? Math.min(3, b + 1) : 0)
                .putLong("t:" + mode + ":" + p.key(), System.currentTimeMillis())
                .apply();
    }

    static int known(Context c, String mode, List<Plant> deck) {
        int n = 0;
        for (Plant p : deck) if (box(c, mode, p) >= 3) n++;
        return n;
    }

    private static final Random RNG = new Random();

    /** Missed and new plants first, then the ones seen longest ago; never the same one twice running. */
    static Plant pick(Context c, String mode, String avoidKey) {
        List<Plant> d = deck(c);
        if (d.isEmpty()) return null;
        Plant best = null;
        double bestScore = Double.MAX_VALUE;
        long now = System.currentTimeMillis();
        for (Plant p : d) {
            if (d.size() > 1 && p.key().equals(avoidKey)) continue;
            int b = box(c, mode, p);
            long t = sp(c).getLong("t:" + mode + ":" + p.key(), 0);
            double hoursAgo = t == 0 ? 9000 : (now - t) / 3_600_000.0;
            double s = b * 10_000 - Math.min(hoursAgo, 9000) + RNG.nextDouble() * 3000 * (b + 1);
            if (s < bestScore) { bestScore = s; best = p; }
        }
        return best;
    }

    // ------------------------------------------------------------------ spelling

    /** For comparing names: lower case, no quote marks, "x" for hybrids, single spaces. */
    static String norm(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.UK)
                .replaceAll("[\u2018\u2019'\"\u201c\u201d]", "")
                .replace('\u00d7', 'x')
                .replaceAll("[^a-z0-9 .-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return t;
    }

    static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    /** Which letters of the correct name were missing or wrong in the attempt (case and quotes ignored). */
    /** Spelling counts as right if the letters match; spaces around the hybrid sign don't matter. */
    static boolean spelledRight(String attempt, String correct) {
        String a = norm(attempt), b = norm(correct);
        return a.equals(b) || a.replace(" ", "").equals(b.replace(" ", ""));
    }

    /** A plain x and the hybrid sign × are the same letter here, as are straight and curly quotes. */
    private static String same(String s) {
        return s.toLowerCase(Locale.UK).replace('\u00d7', 'x').replace('\u2018', '\'').replace('\u2019', '\'');
    }

    /** Letters in the attempt that aren't in the correct name (extra or wrong letters), for crossing out. */
    static boolean[] extraLetters(String attempt, String correct) {
        String a = same(attempt), b = same(correct).replace(" ", "");
        int n = a.length(), m = b.length();
        int[][] L = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                L[i][j] = a.charAt(i) == b.charAt(j) ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1]);
        boolean[] extra = new boolean[n];
        Arrays.fill(extra, true);
        int i = 0, j = 0;
        while (i < n) {
            if (a.charAt(i) == ' ') { extra[i] = false; i++; continue; }
            if (j < m && a.charAt(i) == b.charAt(j)) { extra[i] = false; i++; j++; }
            else if (j < m && L[i][j + 1] > L[i + 1][j]) j++;
            else i++;
        }
        return extra;
    }

    static boolean[] wrongLetters(String attempt, String correct) {
        String a = same(attempt).replace(" ", ""), b = same(correct);
        int n = a.length(), m = b.length();
        int[][] L = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                L[i][j] = a.charAt(i) == b.charAt(j) ? L[i + 1][j + 1] + 1 : Math.max(L[i + 1][j], L[i][j + 1]);
        boolean[] wrong = new boolean[m];
        Arrays.fill(wrong, true);
        int i = 0, j = 0;
        while (i < n && j < m) {
            if (b.charAt(j) == ' ') { wrong[j] = false; j++; continue; }
            if (a.charAt(i) == b.charAt(j)) { wrong[j] = false; i++; j++; }
            else if (L[i + 1][j] >= L[i][j + 1]) i++;
            else j++;
        }
        for (int k = 0; k < m; k++) {
            char ch = b.charAt(k);
            if (ch == ' ' || ch == '\'' || ch == '\u2018' || ch == '\u2019') wrong[k] = false;
        }
        return wrong;
    }

    // ------------------------------------------------------------------ reading plants from a lesson

    private static final Set<String> NOT_GENUS = new HashSet<>(Arrays.asList(
            "the", "this", "that", "these", "deciduous", "evergreen", "family", "habit", "care", "common", "full",
            "plant", "plants", "type", "grows", "use", "uses", "it", "its", "a", "an", "in", "on", "for", "with",
            "key", "features", "botanical", "latin", "name", "names", "site", "soil", "notes", "water", "hardy",
            "tender", "half", "good", "great", "best", "new", "revision", "revise", "today", "lesson", "answer",
            "answers", "question", "drawing", "quiz", "warm", "learn", "identify", "describe", "explain", "outline"));

    private static final Pattern BOT = Pattern.compile(
            "^([A-Z][a-z]{2,}(?:\\s+(?:\u00d7|x)\\s*[a-z]+|\\s+[a-z][a-z-]{2,})?"
                    + "(?:\\s+(?:subsp\\.|var\\.|f\\.)\\s+[a-z-]+)?"
                    + "(?:\\s+['\u2018\u2019][^'\u2018\u2019]{2,40}['\u2018\u2019])?)");

    private static final Pattern LABEL = Pattern.compile(
            "^(botanical name|scientific name|latin name|botanical|common name|common|family|type|habit|plant type|"
                    + "key features|features|identification|id|looks|appearance|care|growing|cultivation|site|soil|"
                    + "uses|use|notes|why it matters)\\s*[:\u2013\u2014-]\\s*(.+)$", Pattern.CASE_INSENSITIVE);

    /**
     * Reads plants out of copied lesson text. Understands:
     *   PLANT | botanical | common | family | type | features | care
     *   "Botanical name: …" / "Common name: …" / "Family: …" lines
     *   "Hydrangea macrophylla (bigleaf hydrangea) – Hydrangeaceae, deciduous shrub…"
     */
    static List<Plant> parse(String raw) {
        List<Plant> out = new ArrayList<>();
        if (raw == null) return out;
        String text = raw.replace("**", "").replace("__", "").replace("*", "").replace("\r", "");
        Plant cur = null;
        for (String line0 : text.split("\n")) {
            String line = line0.trim().replaceFirst("^(?:[-\u2022\u25aa\u25cf>#]+|\\d{1,2}[.)])\\s*", "").trim();
            if (line.isEmpty()) continue;

            if (line.toUpperCase(Locale.UK).startsWith("PLANT") && line.contains("|")) {
                String[] f = line.split("\\|", -1);
                if (f.length >= 3 && !f[1].trim().isEmpty()) {
                    Plant p = new Plant();
                    p.bot = f[1].trim(); p.common = f[2].trim();
                    if (f.length > 3) p.family = f[3].trim();
                    if (f.length > 4) p.type = f[4].trim();
                    if (f.length > 5) p.features = f[5].trim();
                    if (f.length > 6) p.care = f[6].trim();
                    out.add(p);
                    cur = null;
                }
                continue;
            }

            Matcher lm = LABEL.matcher(line);
            if (lm.find()) {
                String k = lm.group(1).toLowerCase(Locale.UK), v = lm.group(2).trim();
                if (k.startsWith("botanical") || k.startsWith("scientific") || k.startsWith("latin")) {
                    cur = new Plant();
                    cur.bot = v.replaceAll("\\s*\\(.*$", "").trim();
                    Matcher par = Pattern.compile("\\(([^)]+)\\)").matcher(v);
                    if (par.find()) cur.common = par.group(1).trim();
                    out.add(cur);
                } else if (cur != null) {
                    if (k.startsWith("common")) cur.common = v;
                    else if (k.equals("family")) cur.family = v;
                    else if (k.contains("type") || k.equals("habit")) cur.type = v;
                    else if (k.startsWith("care") || k.startsWith("grow") || k.startsWith("cultivation") || k.equals("site") || k.equals("soil"))
                        cur.care = join(cur.care, v);
                    else cur.features = join(cur.features, v);
                }
                continue;
            }

            Matcher m = BOT.matcher(line);
            if (m.find()) {
                String bot = m.group(1).trim();
                String genus = bot.split("\\s+")[0].toLowerCase(Locale.UK);
                String rest = line.substring(m.end()).trim();
                boolean hasEpithetOrCultivar = bot.contains(" ");
                boolean looksLikePlantLine = rest.startsWith("(") || rest.matches("^[\u2013\u2014:-].*") || rest.isEmpty();
                if (!NOT_GENUS.contains(genus) && hasEpithetOrCultivar && looksLikePlantLine) {
                    cur = new Plant();
                    cur.bot = bot;
                    if (rest.startsWith("(")) {
                        int close = rest.indexOf(')');
                        if (close > 0) { cur.common = rest.substring(1, close).trim(); rest = rest.substring(close + 1).trim(); }
                    }
                    rest = rest.replaceFirst("^[\u2013\u2014:,.-]+\\s*", "");
                    if (cur.common.isEmpty() && !rest.isEmpty()) {
                        String[] bits = rest.split("\\s*[\u2013\u2014]\\s*|\\s+-\\s+|[.;]\\s+", 2);
                        if (bits[0].length() <= 40 && !bits[0].toLowerCase(Locale.UK).endsWith("aceae")) {
                            cur.common = bits[0].trim();
                            rest = bits.length > 1 ? bits[1] : "";
                        }
                    }
                    Matcher fam = Pattern.compile("\\b([A-Z][a-z]+aceae)\\b").matcher(rest);
                    if (fam.find()) {
                        cur.family = fam.group(1);
                        rest = (rest.substring(0, fam.start()) + rest.substring(fam.end())).replaceAll("^[\\s,.;\u2013\u2014-]+", "").trim();
                    }
                    if (!rest.isEmpty()) cur.features = rest;
                    out.add(cur);
                }
            }
        }
        // drop duplicates within the paste
        List<Plant> uniq = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Plant p : out) if (!p.bot.isEmpty() && seen.add(p.key())) uniq.add(p);
        return uniq;
    }

    private static String join(String a, String b) { return a.isEmpty() ? b : a + " " + b; }
}
