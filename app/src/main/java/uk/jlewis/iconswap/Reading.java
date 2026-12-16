package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Spare Minutes: a library of serious long reads on garden design, horticulture and horology,
 * plus trade news from the publishers' own feeds. Articles are read inside the app (ReaderActivity).
 */
final class Reading {

    static final class Article {
        String id, t, title, src, by = "", url, sum = "", date = "", img = "";
        int yr, min;
        boolean news;
        long at;   // news: publish time, for sorting

        JSONObject json() {
            try {
                return new JSONObject().put("id", id).put("t", t).put("title", title).put("src", src).put("by", by)
                        .put("url", url).put("sum", sum).put("date", date).put("img", img).put("yr", yr).put("min", min)
                        .put("news", news).put("at", at);
            } catch (Exception e) { return new JSONObject(); }
        }

        static Article from(JSONObject j) {
            Article a = new Article();
            a.id = j.optString("id"); a.t = j.optString("t", "g"); a.title = j.optString("title"); a.src = j.optString("src");
            a.by = j.optString("by"); a.url = j.optString("url"); a.sum = j.optString("sum"); a.date = j.optString("date");
            a.img = j.optString("img"); a.yr = j.optInt("yr"); a.min = j.optInt("min"); a.news = j.optBoolean("news");
            a.at = j.optLong("at");
            return a;
        }
    }

    private static Article a(String id, String t, String title, String src, String by, int yr, int min, String url, String sum) {
        Article x = new Article();
        x.id = id; x.t = t; x.title = title; x.src = src; x.by = by; x.yr = yr; x.min = min; x.url = url; x.sum = sum;
        return x;
    }

    static final Article[] LIB = {
            // Garden design and horticulture
            a("g1", "g", "The 9 golden garden design rules experts use", "Gardens Illustrated", "Molly Blair", 2026, 9, "https://www.gardensillustrated.com/garden-design/golden-garden-design-rules", "Members of the Society of Garden Designers on tying a garden to the house, matching plants to site, balancing hard and soft landscaping and designing for every season."),
            a("g2", "g", "The Modern Mixed Method: why designers are rethinking the border", "Gardens Illustrated", "Jodie Jones", 2026, 7, "https://www.gardensillustrated.com/features/changing-border-planting", "Thomas Rainer, Fergus Garrett, Noel Kingsbury and Sarah Price on building a woody framework, then layering repeated perennials, bulbs and annuals through it."),
            a("g3", "g", "Six ideas garden designers use: genius loci, prospect-refuge and more", "Gardens Illustrated", "Veronica Peerless", 2025, 5, "https://www.gardensillustrated.com/garden-design/design-tricks", "The theory behind spaces that feel right: the golden ratio, prospect and refuge, holding the space, the enclosed garden and Voronoi patterns."),
            a("g4", "g", "Principles of garden design", "Penn State Extension", "Susan Marquesen", 2025, 7, "https://extension.psu.edu/principles-of-garden-design", "A clear grounding in scale, balance, unity, rhythm, line, focal points, texture and colour, and how to apply each to a new or existing garden."),
            a("g5", "g", "The matrix planting approach to garden design", "Horticulture", "Erica Browne Grivas", 2023, 8, "https://www.hortmag.com/gardens/matrix-planting-garden-design", "How Oudolf, Vogt and Rainer build low-input plantings that cover the ground: plant selection, grass-to-flower ratios and how long establishment takes."),
            a("g6", "g", "There are no mulch circles in the forest", "ASLA, The Dirt", "Jared Green with Thomas Rainer", 2016, 4, "https://www.asla.org/news-insights/dirt/thomas-rainer-there-are-no-mulch-circles-in-the-forest", "The argument for layered, self-sustaining plant communities in place of mulch and rigid blocks, from the co-author of Planting in a Post-Wild World."),
            a("g7", "g", "The interface of nature and culture, with Noel Kingsbury", "Pacific Horticulture", "Interview by Sarah Beck", 2024, 16, "https://pacifichorticulture.org/articles/the-interface-of-nature-and-culture-with-garden-futurist-noel-kingsbury", "A long conversation on planting density, succession, plant structure, what native really means and why woody plants matter."),
            a("g8", "g", "Why it's time to reassess the perennial and grass border", "Country Life", "Noel Kingsbury", 2021, 3, "https://www.countrylife.co.uk/gardens/gardening-tips/noel-kingsbury-why-its-time-to-reassess-one-of-the-great-triumphs-of-the-20th-century-english-garden-234997", "One of the movement's founders argues naturalistic planting has become a cliché and makes the case for shrubs and the mixed border."),
            a("g9", "g", "How to spot a Capability Brown landscape", "National Trust", "National Trust", 0, 4, "https://www.nationaltrust.org.uk/discover/history/gardens-landscapes/how-to-spot-a-capability-brown-landscape", "Reading the English landscape garden: serpentine lakes, ha-has, clumps, belts and sweeping drives, and where to see each."),
            a("g10", "g", "Soil types explained", "RHS", "RHS Advice", 0, 5, "https://www.rhs.org.uk/soil-composts-mulches/soil-types", "Clay, sand, silt, loam, peat and chalk: how particle size defines each, how to identify yours and how to improve it."),
            a("g11", "g", "Life under your feet: feeding plants and the planet", "RHS Science", "Dr Marc Redmile-Gordon", 2023, 4, "https://www.rhs.org.uk/science/articles/life-under-your-feet", "The RHS soil scientist on how microbes build soil structure, and why cover, compost and less digging matter."),
            a("g12", "g", "Basic principles of pruning woody plants", "University of Georgia Extension", "Bob Westerfield", 2026, 9, "https://fieldreport.caes.uga.edu/publications/B949/basic-principles-of-pruning-woody-plants/", "How plants respond to heading and thinning cuts, how apical dominance shapes regrowth, and when and where to cut."),
            a("g13", "g", "Can British gardens survive climate chaos?", "University of Cambridge", "Jacqueline Garget", 2025, 6, "https://www.cam.ac.uk/stories/can-british-gardens-survive-climate-chaos", "Cambridge Botanic Garden's climate modelling, drought trials, water management and tree monitoring, and what they mean for plant choice."),
            a("g14", "g", "Right plant, right place: gardening for a changing climate", "Cambridge University Botanic Garden", "Sally Pettit", 2026, 5, "https://www.botanic.cam.ac.uk/right-plant-right-place-gardening-for-a-changing-climate/", "Using a plant's natural origin to judge where it will thrive, and how a botanic garden is adapting its collections."),
            // Horology
            a("h1", "h", "Mechanical Watch", "Bartosz Ciechanowski", "Bartosz Ciechanowski", 2022, 33, "https://ciechanow.ski/mechanical-watch/", "The best explanation of a movement on the web, with interactive models: mainspring, gear train, escapement, balance, keyless works and automatic winding."),
            a("h2", "h", "Watchmaker's Bench: the escapement", "Worn & Wound", "Ashton Tracy", 2018, 5, "https://wornandwound.com/watchmakers-bench-what-makes-it-tick-part-2-the-escapement/", "A working watchmaker on how the Swiss lever escapement releases power in steps, and how a watch is regulated."),
            a("h3", "h", "A complete guide to the regulating organ", "Monochrome", "Xavier Markl", 2016, 10, "https://monochrome-watches.com/technical-perspective-guide-regulating-organ/", "Balance wheel and hairspring in depth: materials, hairspring and balance designs, rate adjustment, the tourbillon and newer oscillators."),
            a("h4", "h", "Everything about the springs inside a mechanical watch", "Monochrome", "Erik Slaven", 2026, 9, "https://monochrome-watches.com/abcs-of-time-everything-about-the-springs-inside-a-mechanical-watch/", "Mainspring, hairspring, click, jumper and setting springs, and shock protection: what each does and how they work together."),
            a("h5", "h", "All you want to know about finishing in haute horlogerie", "Monochrome", "Xavier Markl", 2016, 9, "https://monochrome-watches.com/a-technical-perspective-all-you-want-to-know-about-finishing-in-haute-horlogerie", "Anglage, black polishing, Geneva stripes, perlage, engraving and blued screws, and how to tell real hand finishing."),
            a("h6", "h", "Daniels' co-axial escapement, an evolution of the Fasoldt chronometer", "SJX Watches", "David Ichim", 2023, 15, "https://watchesbysjx.com/2023/02/george-daniels-co-axial-fasoldt-chronometer-escapement.html", "Traces the co-axial back through Breguet's natural escapement and Fasoldt's 1865 patent, and explains why it needs little lubrication."),
            a("h7", "h", "Modern escapement developments, part I", "SJX Watches", "David Ichim", 2026, 14, "https://watchesbysjx.com/2026/11/insight-modern-escapement-developments-part-i.html", "How the natural, detent and Robin escapements have been reworked for the wrist by independents and industry alike."),
            a("h8", "h", "Why the co-axial escapement revolutionised mechanical watchmaking", "Worn & Wound", "Andrew Canter", 2024, 6, "https://wornandwound.com/the-greatest-horological-inventions-of-all-time-why-george-daniels-co-axial-escapement-revolutionised-mechanical-watchmaking/", "A shorter account of Daniels' invention, Omega's industrialisation of it and what lower friction buys you."),
            a("h9", "h", "The man who made time his own: George Daniels", "Revolution", "Wei Koh", 2026, 35, "https://revolutionwatch.com/the-man-who-made-time-his-own-george-daniels-and-the-birth-of-independent-watchmaking/", "A full life of Daniels: making complete watches by hand, the double-wheel and co-axial escapements, and the birth of independent watchmaking."),
            a("h10", "h", "Watch men: how the Swiss survived quartz", "Works in Progress", "Aled Maclean-Jones", 2025, 26, "https://worksinprogress.co/issue/watch-men/", "The economics of the quartz crisis and the recovery: Japanese quartz, Hayek, Biver, Swatch and the turn to luxury."),
            a("h11", "h", "Longitude found: the story of Harrison's timekeepers", "Royal Museums Greenwich", "Royal Museums Greenwich", 0, 6, "https://www.rmg.co.uk/stories/time/harrisons-clocks-longitude-problem", "How John Harrison's H1 to H4 solved longitude at sea, and his long fight with the Board of Longitude."),
            a("h12", "h", "A comprehensive guide to chronometer certifications", "Monochrome", "Erik Slaven", 2026, 24, "https://monochrome-watches.com/abcs-of-time-comprehensive-guide-to-chronometer-certifications-and-in-house-quality-seals/", "From observatory trials to COSC, the Geneva Seal, METAS and ISO 3159, and the in-house standards of Patek, Rolex, Omega and Grand Seiko."),
            a("h13", "h", "History of chronometers: enter COSC", "Worn & Wound", "Sean Lorentzen", 2016, 3, "https://wornandwound.com/history-chronometers-pt-3-enter-cosc/", "Why the Swiss founded COSC in 1973 as quartz arrived, and the criticism it has drawn since."),
    };

    /** Trade news feeds: {name, url, topic}. */
    static final String[][] FEEDS = {
            {"Pro Landscaper", "https://www.prolandscapermagazine.com/feed/", "g"},
            {"Gardeners' World", "https://www.gardenersworld.com/feed/", "g"},
            {"Monochrome", "https://monochrome-watches.com/feed/", "h"},
            {"Worn & Wound", "https://wornandwound.com/feed/", "h"},
            {"Fratello", "https://www.fratellowatches.com/feed/", "h"},
            {"WatchPro", "https://www.watchpro.com/feed/", "h"},
    };
    static final int PER_FEED = 6;

    static final String[] TOPIC_NAMES = {"g", "Gardens", "h", "Watches"};
    static String topicName(String t) { return "h".equals(t) ? "Horology" : "Garden design and horticulture"; }

    // ---- state ----

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("reading", Context.MODE_PRIVATE); }

    static int minutes(Context c) { return p(c).getInt("min", 10); }
    static String topic(Context c) { return p(c).getString("topic", "all"); }
    static void setMinutes(Context c, int m) { p(c).edit().putInt("min", m).apply(); }
    static void setTopic(Context c, String t) { p(c).edit().putString("topic", t).apply(); }

    static boolean isRead(Context c, String id) { return p(c).getStringSet("read", new HashSet<>()).contains(id); }

    /** Marks an article read (or unread). Read news items are kept so they stay in the Read list. */
    static void setRead(Context c, Article a, boolean on) {
        Set<String> s = new HashSet<>(p(c).getStringSet("read", new HashSet<>()));
        if (on) s.add(a.id); else s.remove(a.id);
        SharedPreferences.Editor e = p(c).edit().putStringSet("read", s);
        if (a.news && on) {
            try {
                JSONArray arr = new JSONArray(p(c).getString("readnews", "[]"));
                arr.put(a.json());
                e.putString("readnews", arr.toString());
            } catch (Exception ignored) {}
        }
        e.apply();
    }

    /** Reading time measured when an article was opened (more accurate for news). */
    static int measured(Context c, String id) { return p(c).getInt("mins_" + id, 0); }
    static void setMeasured(Context c, String id, int m) { if (m > 0) p(c).edit().putInt("mins_" + id, m).apply(); }

    static int textZoom(Context c) { return p(c).getInt("zoom", 110); }
    static void setTextZoom(Context c, int z) { p(c).edit().putInt("zoom", z).apply(); }

    static boolean fits(Context c, Article a) {
        String t = topic(c);
        int m = minutes(c);
        return ("all".equals(t) || t.equals(a.t)) && (m == 0 || a.min <= m);
    }

    static List<Article> library(Context c) {
        List<Article> out = new ArrayList<>();
        for (Article a : LIB) if (fits(c, a) && !isRead(c, a.id)) out.add(a);
        final int m = minutes(c);
        Collections.sort(out, (x, y) -> m > 0 ? y.min - x.min : x.min - y.min);
        return out;
    }

    static List<Article> readList(Context c) {
        List<Article> out = new ArrayList<>();
        for (Article a : LIB) if (isRead(c, a.id)) out.add(a);
        try {
            JSONArray arr = new JSONArray(p(c).getString("readnews", "[]"));
            Set<String> seen = new HashSet<>();
            for (int i = arr.length() - 1; i >= 0; i--) {
                Article a = Article.from(arr.getJSONObject(i));
                if (seen.add(a.id) && isRead(c, a.id)) out.add(a);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static Article byId(Context c, String id) {
        for (Article a : LIB) if (a.id.equals(id)) return a;
        for (Article a : news(c)) if (a.id.equals(id)) return a;
        return null;
    }

    /** A good fit for the time: favours articles that use most of it. */
    static Article pick(Context c, String notId) {
        List<Article> pool = library(c);
        pool.removeIf(a -> a.id.equals(notId));
        if (pool.isEmpty()) return null;
        int top = Math.max(3, (int) Math.ceil(pool.size() / 2.0));
        List<Article> best = pool.subList(0, Math.min(top, pool.size()));
        return best.get((int) (Math.random() * best.size()));
    }

    // ---- news ----

    static List<Article> news(Context c) {
        List<Article> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(p(c).getString("news", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(Article.from(arr.getJSONObject(i)));
        } catch (Exception ignored) {}
        return out;
    }

    static long newsAt(Context c) { return p(c).getLong("news_at", 0); }

    /** Fetches every feed, newest first. Feeds that fail are skipped. Run off the main thread. */
    static int fetchNews(Context c) {
        List<Article> all = new ArrayList<>();
        for (String[] f : FEEDS) {
            try { all.addAll(parseFeed(get(f[1]), f[0], f[2])); } catch (Exception ignored) {}
        }
        if (all.isEmpty()) return 0;
        Collections.sort(all, (x, y) -> Long.compare(y.at, x.at));
        JSONArray arr = new JSONArray();
        for (Article a : all) arr.put(a.json());
        p(c).edit().putString("news", arr.toString()).putLong("news_at", System.currentTimeMillis()).apply();
        return all.size();
    }

    private static InputStream get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(12000);
        h.setReadTimeout(15000);
        h.setInstanceFollowRedirects(true);
        h.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) J Lewis Home");
        h.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml");
        if (h.getResponseCode() >= 400) throw new Exception("HTTP " + h.getResponseCode());
        return h.getInputStream();
    }

    private static final Pattern IMG = Pattern.compile("(?i)<img[^>]+?src=[\"']([^\"']+)[\"']");

    private static List<Article> parseFeed(InputStream in, String source, String topic) throws Exception {
        List<Article> out = new ArrayList<>();
        try {
            XmlPullParser x = Xml.newPullParser();
            x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            x.setInput(in, null);
            Article cur = null;
            String desc = "", content = "";
            for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT && out.size() < PER_FEED; ev = x.next()) {
                if (ev == XmlPullParser.START_TAG) {
                    String n = x.getName().toLowerCase(Locale.ROOT);
                    if (n.equals("item") || n.equals("entry")) {
                        cur = new Article(); cur.news = true; cur.t = topic; cur.src = source; desc = ""; content = "";
                    } else if (cur != null) {
                        switch (n) {
                            case "title": cur.title = clean(x.nextText()); break;
                            case "link": {
                                String href = x.getAttributeValue(null, "href");
                                if (href != null) { String rel = x.getAttributeValue(null, "rel"); if (rel == null || rel.equals("alternate")) cur.url = href; }
                                else cur.url = x.nextText().trim();
                                break;
                            }
                            case "pubdate": case "published": case "updated": case "dc:date":
                                if (cur.at == 0) cur.at = parseDate(x.nextText().trim());
                                break;
                            case "description": case "summary": desc = x.nextText(); break;
                            case "content:encoded": case "content": content = x.nextText(); break;
                            case "dc:creator": case "author": if (cur.by.isEmpty()) try { cur.by = clean(x.nextText()); } catch (Exception ignored) {} break;
                            case "media:content": case "media:thumbnail": case "enclosure": {
                                String u = x.getAttributeValue(null, "url");
                                String type = x.getAttributeValue(null, "type");
                                if (u != null && cur.img.isEmpty() && (type == null || type.startsWith("image"))) cur.img = u;
                                break;
                            }
                        }
                    }
                } else if (ev == XmlPullParser.END_TAG && cur != null) {
                    String n = x.getName().toLowerCase(Locale.ROOT);
                    if (n.equals("item") || n.equals("entry")) {
                        if (cur.img.isEmpty()) {
                            Matcher m = IMG.matcher(desc + " " + content);
                            if (m.find()) cur.img = m.group(1).replace("&amp;", "&");
                        }
                        cur.sum = shorten(clean(desc.isEmpty() ? content : desc), 220);
                        if (cur.url != null && cur.url.startsWith("http") && cur.title != null && !cur.title.isEmpty()) {
                            cur.id = "n" + Integer.toHexString(cur.url.hashCode());
                            cur.date = cur.at > 0 ? new SimpleDateFormat("d MMM", Locale.UK).format(new Date(cur.at)) : "";
                            if (!cur.img.startsWith("http")) cur.img = "";
                            out.add(cur);
                        }
                        cur = null;
                    }
                }
            }
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
        return out;
    }

    private static long parseDate(String s) {
        String[] fmts = {"EEE, dd MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String f : fmts) {
            try { return new SimpleDateFormat(f, Locale.ENGLISH).parse(s).getTime(); } catch (Exception ignored) {}
        }
        return 0;
    }

    static String clean(String s) {
        if (s == null) return "";
        s = s.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ").replaceAll("(?s)<[^>]+>", " ")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#39;", "'").replace("&#039;", "'")
                .replace("&quot;", "\"").replace("&#8217;", "’").replace("&#8216;", "‘").replace("&#8220;", "“")
                .replace("&#8221;", "”").replace("&#8211;", "–").replace("&#8212;", "—").replace("&#8230;", "…")
                .replace("&hellip;", "…").replace("&rsquo;", "’").replace("&lsquo;", "‘").replace("&mdash;", "—")
                .replace("&ndash;", "–").replace("&lt;", "<").replace("&gt;", ">");
        s = s.replaceAll("&#\\d+;", " ");
        s = s.replaceAll("(?i)The post .* appeared first on .*$", "");
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String shorten(String s, int n) {
        if (s.length() <= n) return s;
        int cut = s.lastIndexOf(' ', n);
        return s.substring(0, cut > 40 ? cut : n) + "…";
    }
}
