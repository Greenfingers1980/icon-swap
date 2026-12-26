package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Reads a subject's course text inside Lewis George, with a Contents button to jump to any
 * chapter or section. Remembers where you stopped.
 */
public class CourseTextActivity extends Activity {
    private WebView web;
    private String id;
    private List<CourseText.Heading> heads;
    private float zoom = 1f;
    private int pendingJump = -1;
    private boolean restored;

    private int dp(int v) { return Ui.dp(this, v); }
    private SharedPreferences sp() { return getSharedPreferences("coursetext", MODE_PRIVATE); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#141117"));
        getWindow().setNavigationBarColor(Color.parseColor("#141117"));
        id = getIntent().getStringExtra("subject");
        if (id == null) id = "rhs";
        pendingJump = getIntent().getIntExtra("heading", -1);
        String md = CourseText.load(this, id);
        if (md == null) { finish(); return; }
        heads = CourseText.headings(md);
        zoom = sp().getFloat("zoom", 1f);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#141117"));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        bar.addView(barButton("\u2039 Back", v -> finish()));
        TextView title = new TextView(this);
        title.setText(Cards.shortName(id) + " course text");
        title.setTextColor(Deco.GOLD);
        title.setTextSize(16);
        title.setTypeface(Deco.text(this));
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(barButton("A\u2212", v -> setZoom(zoom - 0.1f)));
        bar.addView(barButton("A+", v -> setZoom(zoom + 0.1f)));
        bar.addView(barButton("Contents", v -> contents()));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#141117"));
        web.getSettings().setJavaScriptEnabled(true);   // only to jump to headings in our own page
        web.getSettings().setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) {}
                return true;
            }
            @Override public void onPageFinished(WebView v, String u) {
                if (restored) return;
                restored = true;
                if (pendingJump >= 0) { int j = pendingJump; v.postDelayed(() -> scrollTo(j), 120); }
                else {
                    int y = sp().getInt("y:" + id, 0);
                    if (y > 0) v.postDelayed(() -> v.scrollTo(0, y), 150);
                }
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        web.loadDataWithBaseURL("file:///android_asset/coursetext/", CourseText.html(md, zoom), "text/html", "utf-8", null);
    }

    private TextView barButton(String label, android.view.View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Deco.GOLD_LIGHT);
        t.setTextSize(15);
        t.setTypeface(Deco.text(this));
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setOnClickListener(l);
        return t;
    }

    private void scrollTo(int heading) {
        web.evaluateJavascript("var e=document.getElementById('h" + heading + "');if(e){e.scrollIntoView();window.scrollBy(0,-8);}", null);
    }

    private void contents() {
        String[] items = new String[heads.size()];
        for (int i = 0; i < heads.size(); i++) {
            CourseText.Heading h = heads.get(i);
            items[i] = (h.level == 1 ? "" : h.level == 2 ? "   " : "         ") + h.text;
        }
        new AlertDialog.Builder(this)
                .setTitle("Contents")
                .setItems(items, (d, w) -> scrollTo(heads.get(w).index))
                .show();
    }

    private void setZoom(float z) {
        zoom = Math.max(0.8f, Math.min(1.6f, z));
        sp().edit().putFloat("zoom", zoom).apply();
        int y = web.getScrollY();
        String md = CourseText.load(this, id);
        web.loadDataWithBaseURL("file:///android_asset/coursetext/", CourseText.html(md, zoom), "text/html", "utf-8", null);
        web.postDelayed(() -> web.scrollTo(0, y), 300);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) sp().edit().putInt("y:" + id, web.getScrollY()).apply();
    }
}
