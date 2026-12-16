package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The notification digest: everything Calm notifications held back, grouped by app. */
public class DigestActivity extends Activity {

    private static final int BG = SpareMinutesActivity.BG, CARD = SpareMinutesActivity.CARD, CREAM = SpareMinutesActivity.CREAM,
            SOFT = SpareMinutesActivity.SOFT, LINE = SpareMinutesActivity.LINE;
    private LinearLayout col;

    private int dp(int v) { return Ui.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(22), dp(20), dp(40));
        sv.addView(col);
        setContentView(sv);
    }

    @Override protected void onResume() { super.onResume(); render(); }

    private TextView tv(String s, float sp, Typeface tf, int colour) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTypeface(tf); t.setTextColor(colour);
        return t;
    }

    private TextView button(String s, boolean primary, View.OnClickListener l) {
        TextView t = tv(s, 15, Deco.text(this), primary ? BG : CREAM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        t.setMinHeight(dp(44));
        t.setBackground(Ui.box(this, primary ? Deco.GOLD : Color.argb(36, 212, 175, 95), primary ? Deco.GOLD : Color.argb(110, 212, 175, 95), 12));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(top), 0, 0);
        return lp;
    }

    private void render() {
        col.removeAllViews();
        TextView k = tv("CALM NOTIFICATIONS", 13, Deco.slender(this), Deco.GOLD);
        k.setLetterSpacing(0.2f);
        col.addView(k);
        col.addView(tv("Your digest", 30, Deco.display(this), CREAM), gap(6));

        boolean access = Calm.access(this);
        if (!access) {
            col.addView(tv("Calm notifications hold back the noise (shops, news, apps nagging) and give it to you here at set times. "
                    + "Calls, messages, alarms, calendar, banks and security codes, Claude lessons and Home Watch alerts always come straight through.\n\n"
                    + "To do this, Lewis George needs notification access. On the next screen, find Lewis George and switch it on.",
                    15, Deco.text(this), SOFT), gap(10));
            col.addView(button("Turn on notification access", true, v -> {
                try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }), gap(16));
            return;
        }

        boolean on = Calm.on(this);
        long next = Calm.next(this);
        String when = next == Long.MAX_VALUE ? "" : new SimpleDateFormat("HH:mm", Locale.UK).format(new Date(next));
        col.addView(tv(on ? "On · next digest at " + when + " · times: " + Calm.times(this) : "Off · everything comes straight through",
                14, Deco.text(this), SOFT), gap(6));
        LinearLayout row = new LinearLayout(this);
        row.addView(button(on ? "Turn off" : "Turn on", false, v -> { Calm.setOn(this, !on); render(); }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(8), 0, 0, 0);
        row.addView(button("Digest times", false, v -> editTimes()), lp);
        col.addView(row, gap(12));

        Map<String, List<Calm.Held>> m = Calm.byApp(this);
        if (m.isEmpty()) {
            col.addView(tv("Nothing waiting. Enjoy the quiet.", 18, Typeface.create(Typeface.SERIF, Typeface.ITALIC), CREAM), gap(30));
            return;
        }
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int total = 0;
        for (List<Calm.Held> l : m.values()) total += l.size();
        top.addView(tv(total + " waiting", 22, Typeface.create(Typeface.SERIF, Typeface.BOLD), CREAM), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(button("Clear all", true, v -> { Calm.clear(this, null); render(); }));
        col.addView(top, gap(26));

        for (Map.Entry<String, List<Calm.Held>> e : m.entrySet()) col.addView(appGroup(e.getKey(), e.getValue()), gap(14));
    }

    private View appGroup(String pkg, List<Calm.Held> items) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setPadding(dp(16), dp(14), dp(16), dp(10));
        g.setBackground(Ui.box(this, CARD, LINE, 16));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(HomeStore.icon(this, pkg));
        head.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView name = tv(HomeStore.label(this, pkg) + "  ·  " + items.size(), 17, Deco.text(this), CREAM);
        name.setPadding(dp(12), 0, 0, 0);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView more = tv("⋮", 22, Deco.text(this), SOFT);
        more.setPadding(dp(12), 0, dp(4), 0);
        more.setOnClickListener(v -> new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(HomeStore.label(this, pkg))
                .setItems(new String[]{"Clear these", "Always let this app through", "Open the app"}, (d, w) -> {
                    if (w == 0) Calm.clear(this, pkg);
                    else if (w == 1) { Calm.letThrough(this, pkg); Toast.makeText(this, "Its notifications will come straight through now.", Toast.LENGTH_SHORT).show(); }
                    else HomeStore.launch(this, pkg);
                    render();
                }).show());
        head.addView(more);
        g.addView(head);
        int shown = 0;
        for (Calm.Held h : items) {
            if (shown++ == 6) { g.addView(tv("+ " + (items.size() - 6) + " more", 13, Deco.text(this), SOFT), gap(8)); break; }
            LinearLayout it = new LinearLayout(this);
            it.setOrientation(LinearLayout.VERTICAL);
            it.setPadding(0, dp(10), 0, dp(4));
            if (!h.title.isEmpty()) it.addView(tv(h.title, 15.5f, Typeface.create(Typeface.SERIF, Typeface.BOLD), CREAM));
            if (!h.text.isEmpty()) {
                TextView x = tv(h.text, 14, Deco.text(this), Color.argb(225, 243, 235, 221));
                x.setMaxLines(3);
                x.setEllipsize(android.text.TextUtils.TruncateAt.END);
                it.addView(x);
            }
            it.addView(tv(DateUtils.getRelativeTimeSpanString(h.at).toString(), 12, Deco.text(this), SOFT));
            it.setOnClickListener(v -> openItem(h));
            g.addView(it);
        }
        return g;
    }

    private void openItem(Calm.Held h) {
        PendingIntent pi = Calm.TAPS.get(h.key);
        boolean ok = false;
        if (pi != null) { try { pi.send(); ok = true; } catch (Exception ignored) {} }
        if (!ok) ok = HomeStore.launch(this, h.pkg);
        Calm.remove(this, h.key);
        if (!ok) Toast.makeText(this, "Couldn't open that one.", Toast.LENGTH_SHORT).show();
    }

    private void editTimes() {
        EditText e = new EditText(this);
        e.setText(Calm.times(this));
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        box.addView(e, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Digest times")
                .setMessage("When should held notifications be delivered? For example: 12:30, 18:00, 20:30")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    if (!Calm.setTimes(this, e.getText().toString())) Toast.makeText(this, "Those times couldn't be read.", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
