package uk.jlewis.iconswap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checking a typed answer against a card.
 *   Numbers (7 × 8 → 56, 342 × 11 → 3,762) and short answers (a name, a scripture) are marked for you.
 *   Longer answers show which key words you used, and you judge whether you got the point.
 */
final class Answer {
    private Answer() {}

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "the", "and", "that", "this", "with", "from", "they", "them", "their", "there", "then", "than", "when", "what",
            "which", "where", "while", "your", "you", "have", "has", "had", "been", "being", "were", "will", "would", "should",
            "could", "into", "onto", "over", "under", "also", "only", "just", "each", "every", "some", "more", "most", "much",
            "many", "such", "very", "both", "same", "other", "about", "after", "before", "because", "does", "done", "make",
            "makes", "made", "used", "uses", "using", "like", "gives", "give", "given", "goes", "come", "comes", "work", "works",
            "e.g", "for", "are", "not", "can", "its", "it's", "one", "two", "all", "any", "but", "how", "why", "who", "out",
            "example", "means", "mean", "called", "shown", "show"));

    /** Short words that still matter (colours, sun and soil, short plant names). */
    private static final Set<String> SHORT_OK = new HashSet<>(Arrays.asList(
            "red", "tan", "sun", "dry", "wet", "oak", "yew", "ash", "fig", "pea", "bee", "ivy", "pot", "lip", "cut"));

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\d][\\p{L}\\d'\u2019-]*");
    private static final Pattern NUM = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");

    static String plain(String s) {
        return s == null ? "" : s.replaceAll("\\*\\*[^*\n]{1,30}:\\*\\*", "").replace("**", "").replace("*", "").replace("`", "")
                .replaceAll("(?m)^\\s*[-\u2022]\\s+", "").replace('\u00d7', 'x');
    }

    /** The answer's important words: 4 letters or more, not everyday words, each once (up to 15). */
    static List<String> keyWords(String answer) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = WORD.matcher(plain(answer).toLowerCase(Locale.UK));
        while (m.find() && out.size() < 15) {
            String w = m.group().replaceAll("['\u2019]s$", "");
            boolean number = w.matches("[\\d,.]+");
            if ((number ? w.replace(",", "").length() >= 2 : w.length() >= 4 || SHORT_OK.contains(w)) && !STOP.contains(w)) out.add(w);
        }
        return new ArrayList<>(out);
    }

    /** Which key words appear in the typed answer (allowing plurals and small endings: "hybrids", "trimming"). */
    static List<String> used(List<String> keys, String typed) {
        List<String> out = new ArrayList<>();
        Set<String> mine = new HashSet<>();
        Matcher m = WORD.matcher(plain(typed).toLowerCase(Locale.UK));
        while (m.find()) mine.add(m.group().replaceAll("['\u2019]s$", "").replace(",", ""));
        for (String k : keys) {
            String kk = k.replace(",", "");
            for (String w : mine) {
                if (w.equals(kk) || (kk.length() >= 5 && w.length() >= 4 && (w.startsWith(kk.substring(0, Math.min(kk.length(), 6)))
                        || kk.startsWith(w) && w.length() >= kk.length() - 3))) { out.add(k); break; }
            }
        }
        return out;
    }

    /**
     * Marks an answer when it can be sure: true = right, false = wrong, null = let him judge.
     *   A numeric answer (it starts with a number) is right when the first number typed matches.
     *   A short answer (up to five words before any full stop or bracket) is right when it's all there.
     */
    static Boolean autoMark(String typed, String answer) {
        String a = plain(answer).trim();
        String t = plain(typed).trim();
        String first = a.split("\\s*[(\\n]|\\.\\s|\\.$", 2)[0].trim();
        Matcher an = NUM.matcher(first);
        if (first.matches("^\\d[\\d,]*(?:\\.\\d+)?\\s*$") && an.find()) {
            Matcher tn = NUM.matcher(t);
            if (!tn.find()) return false;
            return tn.group().replace(",", "").equals(an.group().replace(",", ""));
        }
        String[] words = first.split("\\s+");
        // only when the whole answer is short (anything after it is just an explanation in brackets)
        String rest = a.substring(Math.min(a.length(), a.indexOf(first) + first.length())).replaceFirst("^[.\\s]+", "");
        boolean wholeIsShort = rest.isEmpty() || rest.startsWith("(");
        if (wholeIsShort && words.length <= 5 && first.length() >= 2) {
            String nf = norm(first), nt = norm(t);
            if (nt.equals(nf) || (nt.contains(nf) && nf.length() >= 4) || nt.replace(" ", "").equals(nf.replace(" ", ""))) return true;
            if (nf.length() >= 8 && Plants.distance(nt, nf) <= 1) return true;   // one slip in a long name
            // a number inside a short answer must match (BS 8888, Ecclesiastes 4:12)
            if (an.find(0)) {
                Matcher tn = NUM.matcher(t);
                boolean has = false;
                while (tn.find()) if (tn.group().replace(",", "").equals(an.group().replace(",", ""))) has = true;
                if (!has && NUM.matcher(t).find()) return null;
            }
        }
        return null;
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.UK).replace('\u00d7', 'x').replaceAll("[^\\p{L}\\d]+", " ").trim();
    }

    /** Colours the key words he used in the answer text. */
    static CharSequence highlight(CharSequence text, List<String> used, int colour) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder(text);
        String low = text.toString().toLowerCase(Locale.UK).replace('\u00d7', 'x');
        for (String w : used) {
            Matcher m = Pattern.compile("(?<![\\p{L}\\d])" + Pattern.quote(w) + "(?![\\p{L}\\d])").matcher(low);
            while (m.find()) {
                b.setSpan(new android.text.style.ForegroundColorSpan(colour), m.start(), m.end(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                b.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), m.start(), m.end(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return b;
    }
}
