package uk.jlewis.iconswap;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A subject's course text (for RHS: the "RHS Level 2 Course Text" doc), read inside Lewis George.
 * A copy is built into the app; sharing a newer Markdown export of the doc replaces it.
 * Headings become the contents list, so you can jump straight to a chapter or section.
 */
final class CourseText {
    private CourseText() {}

    static final class Heading {
        final int level, index;
        final String text;
        Heading(int level, int index, String text) { this.level = level; this.index = index; this.text = text; }
    }

    private static File file(Context c, String id) {
        File d = new File(c.getFilesDir(), "coursetext");
        d.mkdirs();
        return new File(d, id + ".md");
    }

    static boolean has(Context c, String id) { return load(c, id) != null; }

    static String load(Context c, String id) {
        File f = file(c, id);
        try {
            java.io.InputStream in = f.exists() ? new java.io.FileInputStream(f) : c.getAssets().open("coursetext/" + id + ".md");
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            return sb.toString();
        } catch (Exception e) { return null; }
    }

    /** If this text is a course text export ("# RHS Level 2 Course Text" …), saves it and returns the subject id. */
    static String importText(Context c, String text) {
        String first = "";
        for (String l : text.split("\n")) { if (l.trim().startsWith("# ")) { first = l.trim().substring(2).toLowerCase(Locale.UK); break; } }
        if (!first.contains("course text")) return null;
        String id = null;
        for (String k : Cards.IDS) {
            String name = Cards.shortName(k).toLowerCase(Locale.UK);
            if (first.contains(name)) { id = k; break; }
        }
        if (id == null) return null;
        try (FileOutputStream o = new FileOutputStream(file(c, id))) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
            return id;
        } catch (Exception e) { return null; }
    }

    static List<Heading> headings(String md) {
        List<Heading> out = new ArrayList<>();
        int n = 0;
        for (String l : md.split("\n")) {
            Matcher m = Pattern.compile("^(#{1,3})\\s+(.+)$").matcher(l.trim());
            if (m.find()) out.add(new Heading(m.group(1).length(), n++, m.group(2).replace("*", "").trim()));
        }
        return out;
    }

    // ------------------------------------------------------------------ Markdown to a page

    static String html(String md, float zoom) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><style>")
                .append("body{background:#141117;color:#F3EBDD;font:").append(Math.round(17 * zoom)).append("px/1.6 Georgia,serif;margin:0;padding:18px 20px 80px}")
                .append("h1{color:#D4AF5F;font-size:1.6em;margin:1.6em 0 .4em;line-height:1.2}")
                .append("h2{color:#D4AF5F;font-size:1.3em;margin:1.6em 0 .3em;line-height:1.25;border-top:1px solid #3a3240;padding-top:.8em}")
                .append("h3{color:#F3DDA4;font-size:1.08em;margin:1.3em 0 .2em}")
                .append("p{margin:.5em 0}ul,ol{padding-left:1.3em;margin:.5em 0}li{margin:.25em 0}")
                .append("em{color:#F3DDA4}strong{color:#fff}a{color:#D4AF5F}")
                .append("table{border-collapse:collapse;width:100%;margin:.8em 0;font-size:.9em}td,th{border:1px solid #3a3240;padding:6px 8px;vertical-align:top;text-align:left}th{background:#1E1A22;color:#D4AF5F}")
                .append("blockquote{border-left:3px solid #D4AF5F;margin:.8em 0;padding:.2em 0 .2em 14px;color:#cfc6b8}")
                .append("figure{margin:1em 0;text-align:center}img{max-width:100%;border-radius:10px}figcaption{color:#A79F95;font-size:.82em;margin-top:.3em}")
                .append("figure.photo img{border:1px solid #3a3240}figure.photo a{color:#8f8576;font-size:.9em;text-decoration:none}")
                .append(".wrap{overflow-x:auto}")
                .append("</style></head><body>");
        String[] lines = md.replace("\r", "").split("\n");
        int heading = 0;
        String list = null;            // "ul" or "ol" while inside a list
        boolean inLi = false;
        StringBuilder para = new StringBuilder();
        List<String[]> table = null;
        for (int i = 0; i <= lines.length; i++) {
            String raw = i < lines.length ? lines[i] : "";
            String l = raw.trim();
            boolean isTable = l.startsWith("|") && l.endsWith("|");
            if (table != null && !isTable) { b.append(tableHtml(table)); table = null; }
            boolean isLi = l.matches("^[-*]\\s+.*") || l.matches("^\\d+\\.\\s+.*");
            boolean contLi = list != null && !l.isEmpty() && raw.startsWith("   ") && !isLi;
            if (list != null && !isLi && !contLi) { b.append(inLi ? "</li>" : "").append("</").append(list).append(">"); list = null; inLi = false; }
            if (l.isEmpty() || l.startsWith("#") || isTable || isLi || l.startsWith("![") || l.startsWith("!photo[") || l.startsWith(">")) {
                if (para.length() > 0) { b.append("<p>").append(inline(para.toString())).append("</p>"); para.setLength(0); }
            }
            if (i == lines.length || l.isEmpty()) continue;
            Matcher h = Pattern.compile("^(#{1,3})\\s+(.+)$").matcher(l);
            if (h.find()) {
                int lv = h.group(1).length();
                b.append("<h").append(lv).append(" id='h").append(heading++).append("'>").append(inline(h.group(2))).append("</h").append(lv).append(">");
                continue;
            }
            Matcher ph = Pattern.compile("^!photo\\[(.+?)\\|(.+?)\\|(.+?)\\]$").matcher(l);
            if (ph.find()) {
                // a real photograph from Wikimedia Commons, loaded when online, with its credit and licence link
                String file = ph.group(3).trim();
                String enc;
                try { enc = java.net.URLEncoder.encode(file.replace(' ', '_'), "UTF-8").replace("+", "%20"); } catch (Exception e) { enc = file; }
                b.append("<figure class=photo><img loading=lazy src='https://commons.wikimedia.org/wiki/Special:FilePath/").append(enc)
                        .append("?width=900' alt='").append(esc(ph.group(1).trim())).append("' onerror=\"this.parentNode.style.display='none'\">")
                        .append("<figcaption>").append(inline(ph.group(1).trim()))
                        .append("<br><a href='https://commons.wikimedia.org/wiki/File:").append(enc).append("'>Photo: ")
                        .append(esc(ph.group(2).trim())).append(" \u00b7 Wikimedia Commons (tap for licence)</a></figcaption></figure>");
                continue;
            }
            Matcher img = Pattern.compile("^!\\[([^\\]]*)\\]\\(([^)]+)\\)").matcher(l);
            if (img.find()) {
                b.append("<figure><img src='").append(esc(img.group(2))).append("' alt='").append(esc(img.group(1))).append("'>")
                        .append("<figcaption>").append(esc(img.group(1))).append("</figcaption></figure>");
                continue;
            }
            if (isTable) {
                if (l.matches("^\\|[\\s:|-]+\\|$")) continue;   // the --- line under the header
                if (table == null) table = new ArrayList<>();
                String[] cells = l.substring(1, l.length() - 1).split("\\|", -1);
                table.add(cells);
                continue;
            }
            if (l.startsWith(">")) { b.append("<blockquote>").append(inline(l.substring(1).trim())).append("</blockquote>"); continue; }
            if (isLi) {
                String kind = l.matches("^\\d+\\.\\s+.*") ? "ol" : "ul";
                if (list == null) { list = kind; b.append("<").append(kind).append(">"); }
                if (inLi) b.append("</li>");
                b.append("<li>").append(inline(l.replaceFirst("^([-*]|\\d+\\.)\\s+", "")));
                inLi = true;
                continue;
            }
            if (contLi) { b.append("<br>").append(inline(l)); continue; }
            if (para.length() > 0) para.append(' ');
            para.append(l);
        }
        if (list != null) b.append(inLi ? "</li>" : "").append("</").append(list).append(">");
        b.append("</body></html>");
        return b.toString();
    }

    private static String tableHtml(List<String[]> rows) {
        StringBuilder t = new StringBuilder("<div class=wrap><table>");
        for (int r = 0; r < rows.size(); r++) {
            t.append("<tr>");
            for (String c : rows.get(r)) t.append(r == 0 ? "<th>" : "<td>").append(inline(c.trim())).append(r == 0 ? "</th>" : "</td>");
            t.append("</tr>");
        }
        return t.append("</table></div>").toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"", "&quot;");
    }

    static String inline(String s) {
        String t = esc(s);
        t = t.replaceAll("\\*\\*(.+?)\\*\\*", "<strong>$1</strong>");
        t = t.replaceAll("(?<![*\\w])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![*\\w])", "<em>$1</em>");
        t = t.replaceAll("\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)", "<a href='$2'>$1</a>");
        return t;
    }
}
