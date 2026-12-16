package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Spare Minutes: pick how long you've got; read something worth it, inside the app. */
public class SpareMinutesActivity extends Activity {

    static final int BG = Color.parseColor("#141117"), CARD = Color.parseColor("#1E1A22"), LINE = Color.parseColor("#2E2833");
    static final int CREAM = Color.parseColor("#F3EBDD"), SOFT = Color.parseColor("#A79F95");
    static final int SAGE = Color.parseColor("#9CC7A4"), STEEL = Color.parseColor("#A9BCE0");

    private static final int[] MINS = {5, 10, 20, 40, 0};
    private static final String[][] TOPICS = {{"all", "Both"}, {"g", "Gardens"}, {"h", "Watches"}};

    private LinearLayout col, list;
    private String tab = "learn";
    private String pickId;
    private boolean fetching;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);
    private static final LruCache<String, Bitmap> thumbs = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(22), dp(20), dp(40));
        sv.addView(col);
        setContentView(sv);
        if (Reading.news(this).isEmpty() || System.currentTimeMillis() - Reading.newsAt(this) > 6 * 3600 * 1000L) fetchNews(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    // ---------------------------------------------------------------- building blocks

    private TextView tv(String s, float sp, Typeface tf, int colour) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }

    private Typeface serif(boolean bold) { return Typeface.create(Typeface.SERIF, bold ? Typeface.BOLD : Typeface.NORMAL); }

    private TextView chip(String s, boolean on, View.OnClickListener l) {
        TextView t = tv(s, 15, Deco.text(this), on ? BG : CREAM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        t.setMinHeight(dp(44));
        t.setBackground(Ui.box(this, on ? Deco.GOLD_LIGHT : Color.TRANSPARENT, on ? Deco.GOLD_LIGHT : Color.argb(120, 212, 175, 95), 22));
        t.setOnClickListener(l);
        return t;
    }

    private View chipRow(View... chips) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        for (View c : chips) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(0, 0, dp(8), 0);
            r.addView(c, lp);
        }
        h.addView(r);
        return h;
    }

    private LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(top), 0, 0);
        return lp;
    }

    private TextView small(String s, int colour) {
        TextView t = tv(s, 14, Deco.text(this), colour);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setMinHeight(dp(40));
        t.setBackground(Ui.box(this, Color.argb(36, 212, 175, 95), Color.argb(90, 212, 175, 95), 12));
        return t;
    }

    // ---------------------------------------------------------------- screen

    private void render() {
        col.removeAllViews();
        TextView kicker = tv("SPARE MINUTES", 13, Deco.slender(this), Deco.GOLD);
        kicker.setLetterSpacing(0.2f);
        col.addView(kicker);
        TextView h = tv("How many minutes have you got?", 30, Deco.display(this), CREAM);
        h.setPadding(0, dp(6), 0, dp(6));
        col.addView(h);
        col.addView(tv("Serious reading on garden design, horticulture and watchmaking, from sources that teach rather than decorate.",
                15, Deco.text(this), SOFT));

        int m = Reading.minutes(this);
        View[] mc = new View[MINS.length];
        for (int i = 0; i < MINS.length; i++) {
            int v = MINS[i];
            mc[i] = chip(v == 0 ? "Any length" : v + " min", m == v, x -> { Reading.setMinutes(this, v); pickId = null; render(); });
        }
        col.addView(chipRow(mc), gap(18));
        String t = Reading.topic(this);
        View[] tc = new View[TOPICS.length];
        for (int i = 0; i < TOPICS.length; i++) {
            String v = TOPICS[i][0];
            tc[i] = chip(TOPICS[i][1], t.equals(v), x -> { Reading.setTopic(this, v); pickId = null; render(); });
        }
        col.addView(chipRow(tc), gap(10));

        TextView go = tv("Give me one to read", 17, Deco.text(this), BG);
        go.setGravity(Gravity.CENTER);
        go.setMinHeight(dp(54));
        go.setBackground(Ui.box(this, Deco.GOLD, Deco.GOLD, 16));
        go.setOnClickListener(x -> { tab = "learn"; Reading.Article a = Reading.pick(this, pickId); pickId = a == null ? "none" : a.id; render(); });
        col.addView(go, gap(18));

        if (pickId != null) col.addView(pickCard(), gap(18));

        // tabs
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.addView(tabButton("learn", "Learn"), new LinearLayout.LayoutParams(0, -2, 1f));
        tabs.addView(tabButton("news", "Industry news"), new LinearLayout.LayoutParams(0, -2, 1.4f));
        tabs.addView(tabButton("read", "Read"), new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(tabs, gap(26));
        View rule = new View(this);
        rule.setBackgroundColor(LINE);
        col.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list, new LinearLayout.LayoutParams(-1, -2));
        if (tab.equals("learn")) renderLearn();
        else if (tab.equals("news")) renderNews();
        else renderRead();
    }

    private View tabButton(String id, String label) {
        boolean on = tab.equals(id);
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = tv(label, 16, Deco.text(this), on ? CREAM : SOFT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(10));
        b.addView(t, new LinearLayout.LayoutParams(-1, -2));
        View u = new View(this);
        u.setBackgroundColor(on ? Deco.GOLD : Color.TRANSPARENT);
        b.addView(u, new LinearLayout.LayoutParams(dp(44), dp(3)));
        b.setOnClickListener(v -> { tab = id; render(); });
        return b;
    }

    private View pickCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(Ui.box(this, CARD, Deco.GOLD, 18));
        Reading.Article a = "none".equals(pickId) ? null : Reading.byId(this, pickId);
        if (a == null) {
            c.addView(tv("You've read everything that fits. Try a longer slot.", 16, Deco.text(this), CREAM));
            return c;
        }
        int m = Reading.minutes(this);
        c.addView(tv(("FOR YOUR " + (m == 0 ? "TIME" : m + " MINUTES") + "  ·  ABOUT " + a.min + " MIN  ·  " + a.src).toUpperCase(Locale.UK),
                12, Deco.text(this), Deco.GOLD));
        TextView title = tv(a.title, 23, serif(true), CREAM);
        title.setPadding(0, dp(8), 0, dp(6));
        c.addView(title);
        c.addView(tv(a.sum, 15, Deco.text(this), SOFT));
        LinearLayout acts = new LinearLayout(this);
        acts.setPadding(0, dp(14), 0, 0);
        TextView read = tv("Read it now", 16, Deco.text(this), BG);
        read.setGravity(Gravity.CENTER);
        read.setPadding(dp(20), dp(10), dp(20), dp(10));
        read.setBackground(Ui.box(this, Deco.GOLD, Deco.GOLD, 12));
        read.setOnClickListener(v -> open(a));
        acts.addView(read);
        TextView another = small("Another", CREAM);
        another.setOnClickListener(v -> { Reading.Article n = Reading.pick(this, pickId); pickId = n == null ? "none" : n.id; render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(10), 0, 0, 0);
        acts.addView(another, lp);
        c.addView(acts);
        c.setOnClickListener(v -> open(a));
        return c;
    }

    private void heading(String s) {
        TextView h = tv(s, 22, serif(true), CREAM);
        h.setPadding(0, dp(18), 0, dp(4));
        list.addView(h);
    }

    private void empty(String s) {
        TextView e = tv(s, 15, Deco.text(this), SOFT);
        e.setPadding(0, dp(14), 0, dp(14));
        list.addView(e);
    }

    private void renderLearn() {
        int m = Reading.minutes(this);
        heading(m == 0 ? "Library" : "Fits in " + m + " minutes");
        List<Reading.Article> l = Reading.library(this);
        if (l.isEmpty()) empty("Nothing unread fits that time. Try a longer slot.");
        for (Reading.Article a : l) list.addView(articleCard(a));
        TextView note = tv("Reading times are about 230 words a minute. Articles open here, in a clean reader with their pictures.",
                13, Deco.text(this), SOFT);
        note.setPadding(0, dp(16), 0, 0);
        list.addView(note);
    }

    private void renderRead() {
        heading("Already read");
        List<Reading.Article> l = Reading.readList(this);
        if (l.isEmpty()) empty("Articles you mark as read collect here.");
        for (Reading.Article a : l) list.addView(a.news ? newsCard(a) : articleCard(a));
    }

    private void renderNews() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = tv("This week in the trades", 22, serif(true), CREAM);
        bar.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView refresh = small(fetching ? "Fetching…" : "Refresh", CREAM);
        refresh.setOnClickListener(v -> fetchNews(true));
        bar.addView(refresh);
        bar.setPadding(0, dp(18), 0, dp(4));
        list.addView(bar);
        long at = Reading.newsAt(this);
        String t = Reading.topic(this);
        TextView status = tv(at == 0 ? (fetching ? "Gathering the latest from the trade press…" : "Tap Refresh to gather the latest news.")
                : "From Pro Landscaper, Gardeners' World, Monochrome, Worn & Wound, Fratello and WatchPro · updated "
                + new SimpleDateFormat("EEE d MMM, HH:mm", Locale.UK).format(new Date(at)), 13, Deco.text(this), SOFT);
        list.addView(status);
        int n = 0;
        for (Reading.Article a : Reading.news(this)) {
            if (!"all".equals(t) && !t.equals(a.t)) continue;
            list.addView(newsCard(a));
            n++;
        }
        if (at != 0 && n == 0) empty("No news for this topic right now.");
    }

    private View meta(Reading.Article a) {
        String line = Reading.topicName(a.t) + "  ·  " + a.src
                + (a.by != null && !a.by.isEmpty() && !a.by.equals(a.src) ? "  ·  " + a.by : "")
                + (a.yr > 0 ? "  ·  " + a.yr : "") + (a.date != null && !a.date.isEmpty() ? "  ·  " + a.date : "");
        android.text.SpannableString sp = new android.text.SpannableString(line);
        int end = Reading.topicName(a.t).length();
        sp.setSpan(new android.text.style.ForegroundColorSpan("h".equals(a.t) ? STEEL : SAGE), 0, end, 0);
        sp.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, end, 0);
        TextView t = tv("", 13, Deco.text(this), SOFT);
        t.setText(sp);
        return t;
    }

    private View articleCard(Reading.Article a) {
        boolean done = Reading.isRead(this, a.id);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setPadding(0, dp(16), 0, dp(16));
        LinearLayout time = new LinearLayout(this);
        time.setOrientation(LinearLayout.VERTICAL);
        TextView n = tv(String.valueOf(a.min), 30, Deco.display(this), Deco.GOLD);
        time.addView(n);
        time.addView(tv("min", 12, Deco.text(this), SOFT));
        c.addView(time, new LinearLayout.LayoutParams(dp(60), -2));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView title = tv(a.title, 19, serif(true), CREAM);
        title.setPadding(0, 0, 0, dp(4));
        body.addView(title);
        body.addView(meta(a));
        TextView sum = tv(a.sum, 14.5f, Deco.text(this), Color.argb(225, 243, 235, 221));
        sum.setPadding(0, dp(6), 0, dp(10));
        body.addView(sum);
        LinearLayout acts = new LinearLayout(this);
        TextView read = small("Read", CREAM);
        read.setOnClickListener(v -> open(a));
        acts.addView(read);
        TextView mark = small(done ? "Mark unread" : "Mark as read", SOFT);
        mark.setOnClickListener(v -> { Reading.setRead(this, a, !done); if (a.id.equals(pickId)) pickId = null; render(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(8), 0, 0, 0);
        acts.addView(mark, lp);
        body.addView(acts);
        c.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));
        c.setOnClickListener(v -> open(a));
        if (done) c.setAlpha(0.6f);
        return withRule(c);
    }

    private View newsCard(Reading.Article a) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(0, dp(16), 0, dp(16));
        if (!a.img.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.box(this, CARD, CARD, 14));
            iv.setClipToOutline(true);
            c.addView(iv, new LinearLayout.LayoutParams(-1, dp(190)));
            loadThumb(a.img, iv);
            View sp = new View(this);
            c.addView(sp, new LinearLayout.LayoutParams(1, dp(12)));
        }
        c.addView(meta(a));
        TextView title = tv(a.title, 19, serif(true), CREAM);
        title.setPadding(0, dp(4), 0, dp(4));
        c.addView(title);
        if (!a.sum.isEmpty()) c.addView(tv(a.sum, 14.5f, Deco.text(this), Color.argb(225, 243, 235, 221)));
        int mins = Reading.measured(this, a.id);
        LinearLayout acts = new LinearLayout(this);
        acts.setPadding(0, dp(10), 0, 0);
        TextView read = small(mins > 0 ? "Read · " + mins + " min" : "Read", CREAM);
        read.setOnClickListener(v -> open(a));
        acts.addView(read);
        c.addView(acts);
        c.setOnClickListener(v -> open(a));
        if (Reading.isRead(this, a.id) && !tab.equals("read")) c.setAlpha(0.6f);
        return withRule(c);
    }

    private View withRule(View v) {
        LinearLayout w = new LinearLayout(this);
        w.setOrientation(LinearLayout.VERTICAL);
        View r = new View(this);
        r.setBackgroundColor(LINE);
        w.addView(r, new LinearLayout.LayoutParams(-1, dp(1)));
        w.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return w;
    }

    // ---------------------------------------------------------------- actions

    private void open(Reading.Article a) {
        Intent i = new Intent(this, ReaderActivity.class)
                .putExtra("url", a.url).putExtra("id", a.id).putExtra("title", a.title)
                .putExtra("src", a.src).putExtra("min", a.min).putExtra("news", a.news)
                .putExtra("article", a.json().toString());
        startActivity(i);
    }

    private void fetchNews(boolean show) {
        if (fetching) return;
        fetching = true;
        if (show) render();
        pool.execute(() -> {
            int n = Reading.fetchNews(this);
            ui.post(() -> {
                fetching = false;
                if (n == 0 && show) android.widget.Toast.makeText(this, "Couldn't reach the news feeds. Check you're online.", android.widget.Toast.LENGTH_LONG).show();
                if (!isFinishing()) render();
            });
        });
    }

    private void loadThumb(String url, ImageView iv) {
        Bitmap hit = thumbs.get(url);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        iv.setTag(url);
        int want = getResources().getDisplayMetrics().widthPixels;
        pool.execute(() -> {
            Bitmap b = null;
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(10000);
                h.setReadTimeout(15000);
                h.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) J Lewis Home");
                byte[] data;
                try (InputStream in = h.getInputStream()) {
                    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    data = out.toByteArray();
                }
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                int s = 1;
                while (o.outWidth / (s * 2) >= want) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            } catch (Exception ignored) {}
            Bitmap done = b;
            if (done != null) thumbs.put(url, done);
            ui.post(() -> { if (done != null && url.equals(iv.getTag())) iv.setImageBitmap(done); });
        });
    }
}
