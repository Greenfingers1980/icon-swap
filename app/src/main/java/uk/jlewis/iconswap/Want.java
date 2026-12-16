package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * "I want to…": start from the job, not the app name. Each job lists the few apps that do it.
 * Also the intention thread: what you set out to do, held for you while you do it.
 */
final class Want {

    static final class Job {
        final String name;          // shown on the button
        final String[] words;       // words that find it when typed or said
        final String[] apps;        // packages, in order of likely use
        Job(String name, String[] words, String... apps) { this.name = name; this.words = words; this.apps = apps; }
    }

    private static String[] w(String... s) { return s; }

    static final Job[] JOBS = {
            new Job("Message", w("message", "text", "chat", "email", "mail", "write to", "reply"),
                    "com.whatsapp", "com.google.android.gm", "com.google.android.apps.messaging", "us.zoom.videomeetings"),
            new Job("Call", w("call", "phone", "ring", "contact", "video"),
                    "com.google.android.dialer", "com.samsung.android.dialer", "com.whatsapp", "com.google.android.contacts", "us.zoom.videomeetings"),
            new Job("Pay", w("pay", "bank", "money", "bill", "card", "balance", "tax", "energy", "transfer"),
                    "com.google.android.apps.walletnfcrel", "com.marksandspencer.msbank", "com.tescobank.mobile", "com.natwest.mettle",
                    "com.paypal.android.p2pmobile", "energy.octopus.android", "uk.gov.hmrc.pt"),
            new Job("Study", w("study", "learn", "bhi", "lesson", "notes", "revise", "horology"),
                    HomeStore.BHI, HomeStore.NOTEBOOK, "com.google.android.apps.labs.language.tailwind", "com.google.android.keep", "org.readera"),
            new Job("Ask", w("ask", "ai", "claude", "gemini", "help", "question", "think"),
                    "com.anthropic.claude", "com.google.android.apps.bard"),
            new Job("Read", w("read", "book", "bible", "library", "jw", "pdf", "document", "article", "spare minutes", "news"),
                    HomeStore.READING, "org.jw.jwlibrary.mobile", "org.readera", "com.google.android.apps.docs", "com.microsoft.office.word"),
            new Job("Listen and watch", w("listen", "music", "watch", "tv", "film", "podcast", "radio", "song"),
                    "com.spotify.music", "com.google.android.apps.youtube.music", "bbc.iplayer.android", "com.amazon.avod.thirdpartyclient",
                    "com.channel5.my5", "com.google.android.videos", "com.google.android.youtube"),
            new Job("Go somewhere", w("go", "map", "drive", "directions", "travel", "taxi", "weather", "where"),
                    "com.google.android.apps.maps", "com.ubercab", "uk.gov.metoffice.weather.android", "com.google.android.apps.weather"),
            new Job("Plan and remember", w("plan", "calendar", "remember", "remind", "list", "alarm", "timer", "diary", "appointment"),
                    "com.google.android.calendar", "com.google.android.keep", "com.google.android.deskclock", HomeStore.TIMERS),
            new Job("Buy", w("buy", "shop", "order", "groceries", "amazon", "parcel", "sell"),
                    "com.amazon.mShop.android.shopping", "com.tesco.grocery.view", "com.ebay.mobile", "fr.vinted",
                    "com.alibaba.aliexpresshd", "com.einnovation.temu", "com.zzkko"),
            new Job("Take a photo or make", w("photo", "picture", "camera", "make", "design", "record", "scan", "draw"),
                    "com.google.android.GoogleCamera", "com.google.android.apps.photos", "com.canva.editor", "com.google.android.apps.recorder",
                    "com.google.android.apps.docs.editors.docs"),
            new Job("House and devices", w("home", "house", "plug", "power", "light", "printer", "wifi", "network", "device"),
                    "com.tplink.iot", "com.tplink.kasa_android", "com.tuya.smart", "com.tuya.smartlife", "com.tplink.aginet",
                    "com.overlook.android.fing", "com.hp.printercontrol", "io.heckel.ntfy"),
            new Job("Find a file", w("file", "find", "download", "drive", "folder", "onedrive"),
                    "com.google.android.apps.nbu.files", "com.google.android.apps.docs", "com.microsoft.skydrive", HomeStore.FINDER),
    };

    /** The job's apps that are on this phone. */
    static List<String> apps(Context c, Job j) {
        List<String> out = new ArrayList<>();
        for (String p : j.apps) if (HomeStore.installed(c, p) && !out.contains(p)) out.add(p);
        return out;
    }

    static List<Job> jobs(Context c) {
        List<Job> out = new ArrayList<>();
        for (Job j : JOBS) if (!apps(c, j).isEmpty()) out.add(j);
        return out;
    }

    /** Typed or spoken words → apps: by job words, by app name, and by anchor colour or shape ("the green one"). */
    static List<String> search(Context c, String text, List<String> allApps) {
        String q = text.toLowerCase(Locale.UK).trim();
        Set<String> out = new LinkedHashSet<>();
        if (q.isEmpty()) return new ArrayList<>();
        List<String> anchors = Anchors.list(c);
        for (int i = 0; i < Anchors.COUNT; i++) {
            if (anchors.get(i).isEmpty()) continue;
            if (q.contains(Anchors.COLOUR_NAMES[i]) || q.contains(Anchors.SHAPES[i])) out.add(anchors.get(i));
        }
        for (Job j : JOBS) {
            for (String word : j.words) {
                if (q.contains(word) || (q.length() >= 3 && word.startsWith(q))) { out.addAll(apps(c, j)); break; }
            }
        }
        for (String p : allApps) {
            String label = HomeStore.label(c, p).toLowerCase(Locale.UK);
            for (String token : q.split("\\s+")) {
                if (token.length() >= 2 && label.contains(token)) { out.add(p); break; }
            }
        }
        List<String> res = new ArrayList<>();
        for (String p : out) if (HomeStore.installed(c, p)) res.add(p);
        return res;
    }

    // ---- the intention thread ----

    static final long KEEP_MS = 45 * 60 * 1000L;   // a held intention fades after 45 minutes

    private static SharedPreferences hp(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static void hold(Context c, String text, String pkg) {
        hp(c).edit().putString("intent_text", text).putString("intent_pkg", pkg)
                .putLong("intent_at", System.currentTimeMillis()).apply();
    }

    /** {text, pkg}, or null when there's nothing held (or it has faded, or it was only just set). */
    static String[] held(Context c) {
        SharedPreferences hp = hp(c);
        String t = hp.getString("intent_text", null);
        if (t == null) return null;
        long age = System.currentTimeMillis() - hp.getLong("intent_at", 0);
        if (age > KEEP_MS) { done(c); return null; }
        if (age < 1500) return null;   // you're on your way: show it when you come back
        return new String[]{t, hp.getString("intent_pkg", "")};
    }

    static void done(Context c) { hp(c).edit().remove("intent_text").remove("intent_pkg").remove("intent_at").apply(); }
}
