package uk.jlewis.iconswap;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Reads an article inside the app. A hidden browser loads the publisher's page; Mozilla's Readability
 * (the engine behind Firefox Reader View) lifts out the article's text and pictures; we show them in a
 * calm dark-and-gold layout. If a page can't be read that way, "Original" shows the page itself, still in the app.
 */
public class ReaderActivity extends Activity {

    private static final int BG = SpareMinutesActivity.BG, CREAM = SpareMinutesActivity.CREAM, SOFT = SpareMinutesActivity.SOFT;
    private static final String DONE = "jlewis://done";

    private WebView fetcher, page;
    private TextView status, sub, modeBtn;
    private View loading, progress;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean extracted, original;
    private String url, readerHtml;
    private Reading.Article article;
    private int bible = -1;   // a Bible chapter being read, or -1

    private int dp(int v) { return Ui.dp(this, v); }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        url = getIntent().getStringExtra("url");
        bible = getIntent().getIntExtra("bible", -1);
        try { article = Reading.Article.from(new JSONObject(getIntent().getStringExtra("article"))); }
        catch (Exception e) {
            article = new Reading.Article();
            article.id = "n" + Integer.toHexString(String.valueOf(url).hashCode());
            article.url = url; article.title = ""; article.src = Uri.parse(String.valueOf(url)).getHost(); article.t = "g"; article.news = true;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // top bar: back · source · A− A+ · Original/Reader
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(4), dp(8), dp(4));
        TextView back = barBtn("‹");
        back.setTextSize(30);
        back.setOnClickListener(v -> finish());
        bar.addView(back);
        TextView src = new TextView(this);
        src.setText(bible >= 0 ? Bible.name(bible).toUpperCase(Locale.UK) : article.src == null ? "" : article.src.toUpperCase(Locale.UK));
        src.setTextSize(12);
        src.setLetterSpacing(0.14f);
        src.setTypeface(Deco.text(this));
        src.setTextColor(Deco.GOLD);
        src.setSingleLine(true);
        src.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(src, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView smaller = barBtn("A−");
        smaller.setOnClickListener(v -> zoom(-10));
        bar.addView(smaller);
        TextView bigger = barBtn("A+");
        bigger.setOnClickListener(v -> zoom(10));
        bar.addView(bigger);
        modeBtn = barBtn("Original");
        modeBtn.setTextSize(14);
        modeBtn.setOnClickListener(v -> toggleMode());
        bar.addView(modeBtn);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        progress = new View(this);
        progress.setBackgroundColor(Deco.GOLD);
        FrameLayout track = new FrameLayout(this);
        track.setBackgroundColor(Color.parseColor("#2E2833"));
        track.addView(progress, new FrameLayout.LayoutParams(0, dp(2)));
        root.addView(track, new LinearLayout.LayoutParams(-1, dp(2)));

        FrameLayout body = new FrameLayout(this);
        fetcher = new WebView(this);
        setUpFetcher();
        body.addView(fetcher, new FrameLayout.LayoutParams(-1, -1));
        fetcher.setVisibility(View.INVISIBLE);

        page = new WebView(this);
        page.setBackgroundColor(BG);
        setUpPage();
        body.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout load = new LinearLayout(this);
        load.setOrientation(LinearLayout.VERTICAL);
        load.setGravity(Gravity.CENTER);
        load.setBackgroundColor(BG);
        load.setPadding(dp(32), 0, dp(32), 0);
        status = new TextView(this);
        status.setText(bible >= 0 ? "Opening " + Bible.name(bible) + "…" : "Fetching the article…");
        status.setTextSize(20);
        status.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD));
        status.setTextColor(CREAM);
        status.setGravity(Gravity.CENTER);
        load.addView(status);
        sub = new TextView(this);
        sub.setText(article.title == null ? "" : article.title);
        sub.setTextSize(15);
        sub.setTextColor(SOFT);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(10), 0, 0);
        load.addView(sub);
        loading = load;
        body.addView(load, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (bible >= 0) {
            // always-visible tick button, so it works on the full page too
            TextView tick = new TextView(this);
            boolean was = Bible.isDone(this, bible);
            tick.setText(was ? "✓ " + Bible.name(bible) + " is ticked" : "Finished ✓  Tick " + Bible.name(bible));
            tick.setTextSize(16);
            tick.setTypeface(Deco.text(this));
            tick.setGravity(Gravity.CENTER);
            tick.setTextColor(was ? Deco.GOLD_LIGHT : Color.parseColor("#141117"));
            tick.setBackground(Ui.box(this, was ? Color.parseColor("#1E1A22") : Deco.GOLD, Deco.GOLD, 14));
            tick.setOnClickListener(v -> markRead());
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, dp(50));
            tl.setMargins(dp(14), dp(8), dp(14), dp(10));
            root.addView(tick, tl);
        }
        setContentView(root);

        if (url == null || !url.startsWith("http")) { finish(); return; }
        fetcher.loadUrl(url);
        ui.postDelayed(() -> { if (!extracted) extract(); }, 14000);        // slow page: try with what's there
        ui.postDelayed(() -> { if (!extracted) showOriginal(true); }, 30000); // still nothing: show the page itself
    }

    private TextView barBtn(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(17);
        t.setTypeface(Deco.text(this));
        t.setTextColor(CREAM);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(44));
        t.setMinHeight(dp(44));
        t.setPadding(dp(8), 0, dp(8), 0);
        return t;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setUpFetcher() {
        WebSettings s = fetcher.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadsImagesAutomatically(false);   // the reader loads the pictures it keeps
        s.setBlockNetworkImage(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(false);
        fetcher.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String u) {
                if (!extracted) ui.postDelayed(() -> { if (!extracted) extract(); }, 1800);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !r.isForMainFrame() || !r.getUrl().toString().startsWith("http");
            }
        });
    }

    private void setUpPage() {
        WebSettings s = page.getSettings();
        s.setJavaScriptEnabled(false);
        s.setLoadsImagesAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setTextZoom(Reading.textZoom(this));
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith(DONE)) { markRead(); return true; }
                if (original) return !u.startsWith("http");             // browsing the original page: stay in it
                if (u.startsWith("http")) {                             // a link in the article: read it here too
                    startActivity(new Intent(ReaderActivity.this, ReaderActivity.class).putExtra("url", u));
                }
                return true;
            }
        });
        page.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            float total = page.getContentHeight() * getResources().getDisplayMetrics().density * page.getSettings().getTextZoom() / 100f - page.getHeight();
            float f = total <= 0 ? 0 : Math.min(1f, y / total);
            ViewGroup.LayoutParams lp = progress.getLayoutParams();
            lp.width = Math.round(((View) progress.getParent()).getWidth() * f);
            progress.setLayoutParams(lp);
        });
    }

    private String readabilityJs() {
        try (InputStream in = getAssets().open("reader/Readability.js")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) { return ""; }
    }

    private static final String EXTRACT =
            ";(function(){try{" +
            "document.querySelectorAll('img').forEach(function(i){" +
            " var d=i.getAttribute('data-src')||i.getAttribute('data-lazy-src')||i.getAttribute('data-original')||i.getAttribute('data-orig-file');" +
            " if(d)i.setAttribute('src',d);" +
            " var ss=i.getAttribute('data-srcset')||i.getAttribute('data-lazy-srcset');if(ss)i.setAttribute('srcset',ss);" +
            " var s=i.getAttribute('src')||'';" +
            " if((!s||s.indexOf('data:')==0)&&i.getAttribute('srcset')){var p=i.getAttribute('srcset').split(',');var last=p[p.length-1].trim().split(' ')[0];if(last)i.setAttribute('src',last);}" +
            "});" +
            "var og=(document.querySelector('meta[property=\"og:image\"]')||{}).content||'';" +
            "var a=new Readability(document.cloneNode(true),{charThreshold:250}).parse();" +
            "if(!a||!a.content)return null;" +
            "var t=document.createElement('div');t.innerHTML=a.content;" +
            "t.querySelectorAll('source').forEach(function(s){s.remove()});" +
            "t.querySelectorAll('img').forEach(function(i){" +
            " var s=i.getAttribute('src')||'';" +
            " if((!s||s.indexOf('data:')==0)&&i.getAttribute('srcset')){var p=i.getAttribute('srcset').split(',');s=p[p.length-1].trim().split(' ')[0];}" +
            " try{if(s)i.setAttribute('src',new URL(s,location.href).href)}catch(e){}" +
            " ['srcset','sizes','loading','width','height','style'].forEach(function(k){i.removeAttribute(k)});" +
            " if(!i.getAttribute('src')||i.getAttribute('src').indexOf('data:')==0)i.remove();" +
            "});" +
            "t.querySelectorAll('a').forEach(function(x){try{x.setAttribute('href',new URL(x.getAttribute('href'),location.href).href)}catch(e){}});" +
            "t.querySelectorAll('iframe,video,object,embed,form,button,input').forEach(function(x){x.remove()});" +
            "var w=(a.textContent||'').trim().split(/\\s+/).length;" +
            "return JSON.stringify({t:a.title||'',b:a.byline||'',s:a.siteName||'',c:t.innerHTML,w:w,og:og,hasImg:!!t.querySelector('img')});" +
            "}catch(e){return null}})()";

    private void extract() {
        if (extracted || fetcher == null) return;
        String js = readabilityJs() + EXTRACT;
        fetcher.evaluateJavascript(js, value -> {
            if (extracted) return;
            try {
                Object o = new JSONTokener(value).nextValue();
                if (!(o instanceof String)) return;   // not ready or not readable yet; the timers try again
                JSONObject r = new JSONObject((String) o);
                String content = r.optString("c");
                int words = r.optInt("w");
                if (content.isEmpty() || words < (bible >= 0 ? 15 : 120)) return;
                extracted = true;
                showReader(r, words);
            } catch (Exception ignored) {}
        });
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private void showReader(JSONObject r, int words) {
        int mins = Math.max(1, Math.round(words / 230f));
        Reading.setMeasured(this, article.id, mins);
        String title = r.optString("t");
        if (title.isEmpty()) title = article.title == null ? "" : article.title;
        if (article.title == null || article.title.isEmpty()) article.title = title;
        String site = r.optString("s");
        if (site.isEmpty()) site = article.src == null ? "" : article.src;
        String by = r.optString("b");
        String hero = !r.optBoolean("hasImg") && r.optString("og").startsWith("http")
                ? "<img class=hero src=\"" + esc(r.optString("og")) + "\">" : "";
        boolean read = Reading.isRead(this, article.id);
        readerHtml = "<!DOCTYPE html><html><head><meta charset=utf-8>"
                + "<meta name=viewport content=\"width=device-width,initial-scale=1\"><style>"
                + "html{background:#141117}"
                + "body{background:#141117;color:#EDE4D6;font:18px/1.72 Georgia,'Noto Serif',serif;margin:0;padding:26px 22px 70px;word-wrap:break-word;max-width:720px;margin:0 auto}"
                + ".k{font:600 12px/1.4 sans-serif;letter-spacing:.16em;text-transform:uppercase;color:#D4AF5F}"
                + "h1{font:700 1.75em/1.18 Georgia,'Noto Serif',serif;color:#F7EFE2;margin:.35em 0 .35em}"
                + ".by{font:14px/1.5 sans-serif;color:#A79F95;margin-bottom:1.6em;padding-bottom:1.2em;border-bottom:1px solid #2E2833}"
                + "img,figure,picture,svg{max-width:100%!important;height:auto!important;border-radius:12px;display:block;margin:1.2em auto}"
                + "figure{margin:1.4em 0}figure img{margin:0 auto .5em}"
                + "figcaption,.wp-caption-text{font:13px/1.5 sans-serif;color:#A79F95;margin-top:.4em}"
                + "a{color:#F3DDA4;text-decoration-color:rgba(243,221,164,.4)}"
                + "h2,h3,h4{font-family:Georgia,'Noto Serif',serif;color:#F7EFE2;line-height:1.25;margin:1.6em 0 .5em}"
                + "blockquote{border-left:3px solid #D4AF5F;margin:1.3em 0;padding:.1em 0 .1em 1em;color:#D9CFC0;font-style:italic}"
                + "pre,code{white-space:pre-wrap;font-size:.88em;background:#1E1A22;border-radius:6px;padding:.1em .3em}"
                + "table{max-width:100%;display:block;overflow-x:auto;border-collapse:collapse;font-size:.85em}td,th{border:1px solid #2E2833;padding:6px}"
                + "hr{border:0;border-top:1px solid #2E2833;margin:2em 0}ul,ol{padding-left:1.3em}li{margin:.3em 0}"
                + ".end{margin:3em 0 1.2em;text-align:center}"
                + ".end a{display:inline-block;padding:15px 30px;border:1.5px solid #D4AF5F;border-radius:999px;color:#141117;background:#D4AF5F;text-decoration:none;font:600 16px sans-serif}"
                + ".src{font:13px/1.6 sans-serif;color:#8A8278;text-align:center}"
                + "</style></head><body>"
                + "<div class=k>" + esc(site) + " &middot; " + mins + " min read</div>"
                + "<h1>" + esc(title) + "</h1>"
                + (by.isEmpty() ? "<div class=by></div>" : "<div class=by>" + esc(by) + "</div>")
                + hero + r.optString("c")
                + "<div class=end><a href=\"" + DONE + "\">" + (bible >= 0 ? (Bible.isDone(this, bible) ? "Done ✓ Back" : "Finished ✓ Tick this chapter")
                        : read ? "Done ✓ Back to Spare Minutes" : "Finished ✓ Mark as read") + "</a></div>"
                + "<div class=src>From " + esc(site) + (bible >= 0 ? " · New World Translation (study edition)." : ". Shown in Spare Minutes · the full page is under “Original”.") + "</div>"
                + "</body></html>";
        original = false;
        page.getSettings().setJavaScriptEnabled(false);
        page.loadDataWithBaseURL(url, readerHtml, "text/html", "utf-8", null);
        modeBtn.setText("Original");
        loading.setVisibility(View.GONE);
        destroyFetcher();
    }

    /** The publisher's own page, inside the app. */
    @SuppressLint("SetJavaScriptEnabled")
    private void showOriginal(boolean because) {
        original = true;
        if (because) extracted = true;
        page.getSettings().setJavaScriptEnabled(true);
        page.getSettings().setDomStorageEnabled(true);
        page.loadUrl(url);
        modeBtn.setText(readerHtml != null ? "Reader" : "");
        loading.setVisibility(View.GONE);
        destroyFetcher();
    }

    private void toggleMode() {
        if (original) {
            if (readerHtml == null) return;
            original = false;
            page.getSettings().setJavaScriptEnabled(false);
            page.loadDataWithBaseURL(url, readerHtml, "text/html", "utf-8", null);
            modeBtn.setText("Original");
        } else {
            showOriginal(false);
        }
    }

    private void zoom(int by) {
        int z = Math.max(80, Math.min(180, Reading.textZoom(this) + by));
        Reading.setTextZoom(this, z);
        page.getSettings().setTextZoom(z);
    }

    private void markRead() {
        if (bible >= 0) {
            if (!Bible.isDone(this, bible)) {
                Bible.set(this, bible, true);
                android.widget.Toast.makeText(this, Bible.name(bible) + " ticked.", android.widget.Toast.LENGTH_SHORT).show();
            }
            finish();
            return;
        }
        Reading.setRead(this, article, true);
        android.widget.Toast.makeText(this, "Marked as read.", android.widget.Toast.LENGTH_SHORT).show();
        finish();
    }

    private void destroyFetcher() {
        if (fetcher == null) return;
        WebView f = fetcher;
        fetcher = null;
        ui.post(() -> {
            ((ViewGroup) f.getParent()).removeView(f);
            f.stopLoading();
            f.destroy();
        });
    }

    @Override
    public void onBackPressed() {
        if (original && page.canGoBack()) { page.goBack(); return; }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        destroyFetcher();
        if (page != null) page.destroy();
        super.onDestroy();
    }
}
