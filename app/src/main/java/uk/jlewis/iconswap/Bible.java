package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;

/**
 * Bible reading tracker: one tick per chapter, all 1,189 chapters, like the
 * "Track your Bible reading" pages on jw.org. Ticks are kept on this device.
 */
final class Bible {
    private Bible() {}

    static final String[] BOOKS = {
            "Genesis", "Exodus", "Leviticus", "Numbers", "Deuteronomy", "Joshua", "Judges", "Ruth",
            "1 Samuel", "2 Samuel", "1 Kings", "2 Kings", "1 Chronicles", "2 Chronicles", "Ezra", "Nehemiah",
            "Esther", "Job", "Psalms", "Proverbs", "Ecclesiastes", "Song of Solomon", "Isaiah", "Jeremiah",
            "Lamentations", "Ezekiel", "Daniel", "Hosea", "Joel", "Amos", "Obadiah", "Jonah", "Micah", "Nahum",
            "Habakkuk", "Zephaniah", "Haggai", "Zechariah", "Malachi",
            "Matthew", "Mark", "Luke", "John", "Acts", "Romans", "1 Corinthians", "2 Corinthians", "Galatians",
            "Ephesians", "Philippians", "Colossians", "1 Thessalonians", "2 Thessalonians", "1 Timothy",
            "2 Timothy", "Titus", "Philemon", "Hebrews", "James", "1 Peter", "2 Peter", "1 John", "2 John",
            "3 John", "Jude", "Revelation"};

    static final int[] CHAPTERS = {
            50, 40, 27, 36, 34, 24, 21, 4, 31, 24, 22, 25, 29, 36, 10, 13, 10, 42, 150, 31, 12, 8, 66, 52,
            5, 48, 12, 14, 3, 9, 1, 4, 7, 3, 3, 3, 2, 14, 4,
            28, 16, 24, 21, 28, 16, 16, 13, 6, 6, 4, 4, 5, 3, 6, 4, 3, 1, 13, 5, 5, 3, 5, 1, 1, 1, 22};

    static final int TOTAL;
    private static final int[] START = new int[66];
    static {
        int t = 0;
        for (int b = 0; b < 66; b++) { START[b] = t; t += CHAPTERS[b]; }
        TOTAL = t;   // 1,189
    }

    /** Bumped on every change, so open screens know to redraw. */
    static int changes;

    static int index(int book, int chapter) { return START[book] + chapter - 1; }
    static int bookOf(int idx) { int b = 0; while (b < 65 && START[b + 1] <= idx) b++; return b; }
    static int chapterOf(int idx) { return idx - START[bookOf(idx)] + 1; }
    static String name(int idx) { return BOOKS[bookOf(idx)] + " " + chapterOf(idx); }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("bible", Context.MODE_PRIVATE); }

    private static char[] ticks(Context c) {
        SharedPreferences p = sp(c);
        String s = p.getString("done", null);
        if (s == null || s.length() != TOTAL) {
            char[] a = new char[TOTAL];
            Arrays.fill(a, '0');
            if (!p.getBoolean("seeded", false)) {
                // Matthew started at Psalms and has read up to the end of 1 Thessalonians
                int from = index(18, 1), to = index(51, CHAPTERS[51]);
                for (int i = from; i <= to; i++) a[i] = '1';
            }
            p.edit().putString("done", new String(a)).putBoolean("seeded", true).apply();
            return a;
        }
        return s.toCharArray();
    }

    static boolean isDone(Context c, int idx) { return ticks(c)[idx] == '1'; }

    static void set(Context c, int idx, boolean on) {
        char[] a = ticks(c);
        a[idx] = on ? '1' : '0';
        sp(c).edit().putString("done", new String(a)).putLong("last", idx).apply();
        changes++;
    }

    static int doneCount(Context c) { int n = 0; for (char ch : ticks(c)) if (ch == '1') n++; return n; }

    static int doneInBook(Context c, int book) {
        char[] a = ticks(c);
        int n = 0;
        for (int i = START[book]; i < START[book] + CHAPTERS[book]; i++) if (a[i] == '1') n++;
        return n;
    }

    /** The next chapter to read: the first unticked one after the furthest ticked chapter (wrapping round). */
    static int next(Context c) {
        char[] a = ticks(c);
        int last = -1;
        for (int i = TOTAL - 1; i >= 0; i--) if (a[i] == '1') { last = i; break; }
        for (int k = 1; k <= TOTAL; k++) {
            int i = (last + k) % TOTAL;
            if (a[i] == '0') return i;
        }
        return -1;   // everything read
    }

    static void clearAll(Context c) {
        char[] a = new char[TOTAL];
        Arrays.fill(a, '0');
        sp(c).edit().putString("done", new String(a)).putBoolean("seeded", true).apply();
        changes++;
    }

    /** The chapter in the New World Translation study edition on wol.jw.org. */
    static String url(int idx) {
        return "https://wol.jw.org/en/wol/b/r1/lp-e/nwtsty/" + (bookOf(idx) + 1) + "/" + chapterOf(idx);
    }

    /** A jw.org finder link, which JW Library opens at that chapter. */
    static String jwLibraryUrl(int idx) {
        return String.format(java.util.Locale.UK, "https://www.jw.org/finder?wtlocale=E&pub=nwtsty&bible=%02d%03d001",
                bookOf(idx) + 1, chapterOf(idx));
    }
}
