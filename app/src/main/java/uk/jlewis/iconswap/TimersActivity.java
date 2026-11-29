package uk.jlewis.iconswap;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** App Timers: a daily allowance for shopping apps, after which they close. */
public class TimersActivity extends Activity {

    private LinearLayout col;

    /** Starts the guard again after the phone restarts. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { GuardService.sync(c); }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Deco.ENAMEL);
        getWindow().setNavigationBarColor(Deco.ENAMEL);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Deco.ENAMEL);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(32), dp(20), dp(36));
        sv.addView(col);
        setContentView(sv);

        if (!TimerStore.p(this).getBoolean("seeded", false)) {
            Set<String> s = new HashSet<>();
            for (String pkg : TimerStore.SHOPPING) if (HomeStore.installed(this, pkg)) s.add(pkg);
            TimerStore.setApps(this, s);
            TimerStore.p(this).edit().putBoolean("seeded", true).apply();
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() { super.onResume(); build(); }

    private boolean usageOk() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    private boolean overlayOk() { return Settings.canDrawOverlays(this); }

    private void build() {
        col.removeAllViews();
        col.addView(text("App Timers", 34, Deco.display(this), Deco.GOLD, Gravity.CENTER));
        col.addView(text("A daily allowance for shopping apps", 18, Deco.slender(this), Deco.GOLD_LIGHT, Gravity.CENTER));
        View rule = new View(this);
        rule.setBackgroundColor(Deco.GOLD);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(140), dp(1));
        rlp.gravity = Gravity.CENTER_HORIZONTAL;
        rlp.topMargin = dp(16); rlp.bottomMargin = dp(10);
        col.addView(rule, rlp);

        // what it needs
        if (!usageOk() || !overlayOk()) {
            col.addView(heading("Two switches first"));
            col.addView(note("So the timers can see which app is open, and close it when time's up. Nothing leaves your phone."));
            if (!usageOk()) {
                Button u = gold("1.  Allow usage access", true);
                u.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
                col.addView(u, full(54));
            }
            if (!overlayOk()) {
                Button o = gold("2.  Allow display over other apps", true);
                o.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
                col.addView(o, full(54));
            }
        }

        boolean on = TimerStore.on(this);
        Button toggle = gold(on ? "Timers are ON — tap to turn off" : "Turn timers on", !on);
        toggle.setOnClickListener(v -> {
            if (!on && (!usageOk() || !overlayOk())) {
                android.widget.Toast.makeText(this, "Switch on both permissions above first.", android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            TimerStore.setOn(this, !on);
            GuardService.sync(this);
            build();
        });
        col.addView(toggle, full(56));

        // shared or each
        col.addView(heading("How the time works"));
        boolean shared = TimerStore.shared(this);
        LinearLayout modes = new LinearLayout(this);
        Button sh = chip("One shared allowance", shared);
        Button ea = chip("Each app its own", !shared);
        sh.setOnClickListener(v -> { TimerStore.setShared(this, true); build(); });
        ea.setOnClickListener(v -> { TimerStore.setShared(this, false); build(); });
        modes.addView(sh, new LinearLayout.LayoutParams(0, dp(48), 1f));
        View gap = new View(this);
        modes.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
        modes.addView(ea, new LinearLayout.LayoutParams(0, dp(48), 1f));
        col.addView(modes);

        if (shared) {
            long usedMin = TimerStore.usedShared(this) / 60000;
            col.addView(note("All the apps below share one pot of time each day. Used today: " + usedMin + " min."));
            col.addView(stepper(TimerStore.sharedMinutes(this), m -> { TimerStore.setSharedMinutes(this, m); build(); }));
        }

        // apps
        col.addView(heading("Timed apps"));
        List<String> list = new ArrayList<>(TimerStore.apps(this));
        list.sort((a, b2) -> HomeStore.label(this, a).compareToIgnoreCase(HomeStore.label(this, b2)));
        if (list.isEmpty()) col.addView(note("None yet — add the apps you want to limit."));
        for (String pkg : list) col.addView(appRow(pkg, shared));
        Button add = gold("+  Add an app", false);
        add.setOnClickListener(v -> pickApp());
        col.addView(add, full(50));

        col.addView(heading("Good to know"));
        col.addView(note("You get a one-minute warning. When time's up the app is covered and you're sent home; it stays closed until midnight. Once a day you can take five more minutes.\n\nPhone, messages, maps, banking and anything you don't add are never touched."));
    }

    interface IntCb { void on(int v); }

    private View stepper(int value, IntCb cb) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER);
        r.setPadding(0, dp(6), 0, dp(6));
        Button minus = chip("−", false), plus = chip("+", false);
        TextView v = text(value + " min a day", 22, Deco.slender(this), Deco.GOLD_LIGHT, Gravity.CENTER);
        minus.setOnClickListener(x -> cb.on(Math.max(5, value - 5)));
        plus.setOnClickListener(x -> cb.on(Math.min(600, value + 5)));
        r.addView(minus, new LinearLayout.LayoutParams(dp(56), dp(48)));
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(plus, new LinearLayout.LayoutParams(dp(56), dp(48)));
        return r;
    }

    private View appRow(String pkg, boolean shared) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(6), 0, dp(6));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(HomeStore.icon(this, pkg));
        r.addView(iv, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(dp(12), 0, dp(8), 0);
        mid.addView(text(HomeStore.label(this, pkg), 16, Deco.text(this), Deco.GOLD_LIGHT, Gravity.START));
        long used = TimerStore.used(this, pkg) / 60000;
        mid.addView(text(used + " min today" + (HomeStore.installed(this, pkg) ? "" : "  ·  not installed"), 13, Deco.text(this), Color.argb(170, 243, 221, 164), Gravity.START));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
        Button x = chip("Remove", false);
        x.setTextSize(13);
        x.setOnClickListener(v -> {
            Set<String> s = TimerStore.apps(this);
            s.remove(pkg);
            TimerStore.setApps(this, s);
            GuardService.sync(this);
            build();
        });
        r.addView(x, new LinearLayout.LayoutParams(-2, dp(42)));
        wrap.addView(r);
        if (!shared) wrap.addView(stepper(TimerStore.minutes(this, pkg), m -> { TimerStore.setMinutes(this, pkg, m); build(); }));
        return wrap;
    }

    private void pickApp() {
        PackageManager pm = getPackageManager();
        List<String> pkgs = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String p = ri.activityInfo.packageName;
            if (!pkgs.contains(p) && !p.equals(getPackageName()) && !TimerStore.apps(this).contains(p)) pkgs.add(p);
        }
        pkgs.sort((a, b) -> HomeStore.label(this, a).compareToIgnoreCase(HomeStore.label(this, b)));
        String[] names = new String[pkgs.size()];
        for (int i = 0; i < names.length; i++) names[i] = HomeStore.label(this, pkgs.get(i));
        new AlertDialog.Builder(this)
                .setTitle("Which app?")
                .setItems(names, (d, w) -> {
                    Set<String> s = TimerStore.apps(this);
                    s.add(pkgs.get(w));
                    TimerStore.setApps(this, s);
                    GuardService.sync(this);
                    build();
                })
                .show();
    }

    // ---- look ----
    private int dp(int v) { return Ui.dp(this, v); }

    private TextView text(String s, float size, Typeface tf, int color, int gravity) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setGravity(gravity);
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 21, Deco.display(this), Deco.GOLD, Gravity.START);
        t.setPadding(0, dp(24), 0, dp(6));
        return t;
    }

    private TextView note(String s) {
        TextView t = text(s, 15, Deco.text(this), Color.argb(200, 243, 221, 164), Gravity.START);
        t.setPadding(0, dp(2), 0, dp(8));
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private Button chip(String s, boolean on) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Deco.text(this));
        b.setStateListAnimator(null);
        b.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
        if (on) { g.setColor(Deco.GOLD); b.setTextColor(Deco.ENAMEL); }
        else { g.setColor(Color.TRANSPARENT); g.setStroke(dp(1), Deco.GOLD); b.setTextColor(Deco.GOLD_LIGHT); }
        b.setBackground(g);
        return b;
    }

    private Button gold(String s, boolean primary) {
        Button b = chip(s, false);
        b.setTextSize(16);
        if (primary) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(28));
            g.setColors(new int[]{Deco.GOLD_LIGHT, Deco.GOLD, Deco.GOLD_DARK});
            g.setOrientation(GradientDrawable.Orientation.TL_BR);
            b.setBackground(g);
            b.setTextColor(Deco.ENAMEL);
        }
        return b;
    }

    private LinearLayout.LayoutParams full(int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(h));
        lp.topMargin = dp(8);
        return lp;
    }
}
