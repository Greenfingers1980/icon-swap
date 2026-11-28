package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Your BHI study page: where you're up to, and one tap into the lessons. */
public class BhiActivity extends Activity {

    private static final int PICK_FILE = 21;
    private TextView lessonTv, sessionTv, lastTv, whereTv;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("bhi", MODE_PRIVATE); }
    static int lesson(Context c) { return prefs(c).getInt("lesson", 2); }
    static int session(Context c) { return prefs(c).getInt("session", 1); }

    /** "today", "yesterday", "5 days ago" or null if never. */
    static String lastStudied(Context c) {
        long t = prefs(c).getLong("last", 0);
        if (t == 0) return null;
        long days = (startOfDay(System.currentTimeMillis()) - startOfDay(t)) / 86400000L;
        if (days <= 0) return "today";
        if (days == 1) return "yesterday";
        return days + " days ago";
    }

    private static long startOfDay(long ms) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Deco.ENAMEL);
        getWindow().setNavigationBarColor(Deco.ENAMEL);
        int pad = dp(22);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Deco.ENAMEL);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(pad, dp(36), pad, dp(36));
        sv.addView(col);

        TextView title = text("BHI Study", 34, Deco.display(this), Deco.GOLD);
        col.addView(title);
        col.addView(text("Technician grade", 18, Deco.slender(this), Deco.GOLD_LIGHT));
        col.addView(rule(), new LinearLayout.LayoutParams(dp(140), dp(1)) {{ topMargin = dp(18); bottomMargin = dp(24); }});

        col.addView(text("You're on", 16, Deco.text(this), Color.argb(170, 243, 221, 164)));
        lessonTv = text("", 54, Deco.display(this), Deco.GOLD);
        col.addView(lessonTv);
        sessionTv = text("", 30, Deco.slender(this), Deco.GOLD_LIGHT);
        col.addView(sessionTv);
        lastTv = text("", 16, Deco.text(this), Color.argb(170, 243, 221, 164));
        lastTv.setPadding(0, dp(10), 0, dp(26));
        col.addView(lastTv);

        Button open = button("Open my lessons", true);
        open.setOnClickListener(v -> openLessons());
        col.addView(open, full(56));

        Button next = button("Finished this session", false);
        next.setOnClickListener(v -> {
            prefs(this).edit().putInt("session", session(this) + 1).putLong("last", System.currentTimeMillis()).apply();
            update();
            Toast.makeText(this, "Well done — on to session " + session(this) + ".", Toast.LENGTH_SHORT).show();
        });
        col.addView(next, full(52));

        Button nextLesson = button("Start the next lesson", false);
        nextLesson.setOnClickListener(v -> {
            prefs(this).edit().putInt("lesson", lesson(this) + 1).putInt("session", 1).putLong("last", System.currentTimeMillis()).apply();
            update();
        });
        col.addView(nextLesson, full(52));

        Button back = button("Go back one session", false);
        back.setOnClickListener(v -> {
            int s = session(this), l = lesson(this);
            if (s > 1) prefs(this).edit().putInt("session", s - 1).apply();
            else if (l > 1) prefs(this).edit().putInt("lesson", l - 1).putInt("session", 1).apply();
            update();
        });
        col.addView(back, full(52));

        whereTv = text("", 14, Deco.text(this), Color.argb(150, 243, 221, 164));
        whereTv.setPadding(0, dp(26), 0, dp(6));
        col.addView(whereTv);
        Button where = button("Set where my lessons are", false);
        where.setOnClickListener(v -> chooseWhere());
        col.addView(where, full(48));

        setContentView(sv);
        update();
    }

    private void update() {
        lessonTv.setText("Lesson " + lesson(this));
        sessionTv.setText("Session " + session(this));
        String last = lastStudied(this);
        lastTv.setText(last == null ? "Ready when you are" : "Last studied " + last);
        String link = prefs(this).getString("link", null);
        whereTv.setText(link == null ? "Lessons location not set yet" : "Lessons: " + describe(link));
    }

    private String describe(String link) {
        if (link.startsWith("app:")) return "Claude app";
        if (link.startsWith("content:")) return "a file on this phone";
        return link.replaceFirst("^https?://", "");
    }

    private void openLessons() {
        String link = prefs(this).getString("link", null);
        if (link == null) { chooseWhere(); return; }
        prefs(this).edit().putLong("last", System.currentTimeMillis()).apply();
        try {
            if (link.startsWith("app:")) {
                if (!HomeStore.launch(this, link.substring(4))) throw new Exception();
            } else {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
                if (link.startsWith("content:")) i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't open that — set where your lessons are again.", Toast.LENGTH_LONG).show();
        }
        update();
    }

    private void chooseWhere() {
        String[] opts = {"A website or online course", "A file on this phone (PDF etc.)", "My BHI chat in the Claude app"};
        new AlertDialog.Builder(this)
                .setTitle("Where are your lessons?")
                .setItems(opts, (d, which) -> {
                    if (which == 0) askLink();
                    else if (which == 1) {
                        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.addCategory(Intent.CATEGORY_OPENABLE);
                        i.setType("*/*");
                        startActivityForResult(i, PICK_FILE);
                    } else {
                        prefs(this).edit().putString("link", "app:com.anthropic.claude").apply();
                        update();
                    }
                })
                .show();
    }

    private void askLink() {
        EditText in = Ui.input(this, "https://…");
        String cur = prefs(this).getString("link", "");
        if (cur.startsWith("http")) in.setText(cur);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in);
        new AlertDialog.Builder(this)
                .setTitle("Paste the lessons web address")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String u = in.getText().toString().trim();
                    if (!u.isEmpty() && !u.startsWith("http")) u = "https://" + u;
                    if (!u.isEmpty()) prefs(this).edit().putString("link", u).apply();
                    update();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_FILE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            prefs(this).edit().putString("link", u.toString()).apply();
            update();
        }
    }

    // ---- look ----
    private int dp(int v) { return Ui.dp(this, v); }

    private TextView text(String s, float size, android.graphics.Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private android.view.View rule() {
        android.view.View v = new android.view.View(this);
        v.setBackgroundColor(Deco.GOLD);
        return v;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTypeface(Deco.text(this));
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(28));
        if (primary) {
            g.setColors(new int[]{Deco.GOLD_LIGHT, Deco.GOLD, Deco.GOLD_DARK});
            g.setOrientation(GradientDrawable.Orientation.TL_BR);
            b.setTextColor(Deco.ENAMEL);
        } else {
            g.setColor(Color.TRANSPARENT);
            g.setStroke(dp(1), Deco.GOLD);
            b.setTextColor(Deco.GOLD_LIGHT);
        }
        b.setBackground(g);
        return b;
    }

    private LinearLayout.LayoutParams full(int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(h));
        lp.topMargin = dp(10);
        return lp;
    }
}
