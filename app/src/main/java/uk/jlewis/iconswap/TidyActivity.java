package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** App Tidy: see which apps you never use, and remove them. */
public class TidyActivity extends Activity {

    private static final long DAY = 86400000L;

    /** Other password managers — move their passwords into 1Password, then remove them. */
    private static final Set<String> PASSWORD_APPS = new HashSet<>(Arrays.asList(
            "com.lastpass.lpandroid", "com.x8bit.bitwarden", "com.dashlane", "com.callpod.android_apps.keeper",
            "com.nordpass.android.app.password.manager", "io.enpass.app", "com.siber.roboform",
            "com.avast.android.passwordmanager", "com.mcafee.android.truekey", "com.zoho.vault",
            "com.kaspersky.passwordmanager", "com.nortonlifelock.passwordmanager", "proton.android.pass",
            "com.microsoft.authenticator.passwords"));
    private static final Set<String> ONE_PASSWORD = new HashSet<>(Arrays.asList(
            "com.onepassword.android", "com.agilebits.onepassword"));

    static final class App {
        String pkg, label;
        long lastUsed = -1, bytes = -1;
        int category;
        boolean system;
    }

    private LinearLayout list;
    private TextView status;
    private final List<App> apps = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Deco.ENAMEL);
        getWindow().setNavigationBarColor(Deco.ENAMEL);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Deco.ENAMEL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(32), dp(20), dp(36));
        sv.addView(col);
        setContentView(sv);

        col.addView(text("App Tidy", 34, Deco.display(this), Deco.GOLD, Gravity.CENTER));
        col.addView(text("Fewer apps, less clutter", 18, Deco.slender(this), Deco.GOLD_LIGHT, Gravity.CENTER));
        View rule = new View(this);
        rule.setBackgroundColor(Deco.GOLD);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(140), dp(1));
        rlp.gravity = Gravity.CENTER_HORIZONTAL;
        rlp.topMargin = dp(16); rlp.bottomMargin = dp(14);
        col.addView(rule, rlp);
        status = text("", 15, Deco.text(this), Deco.GOLD_LIGHT, Gravity.START);
        col.addView(status);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
    }

    @Override protected void onResume() { super.onResume(); load(); }

    private boolean hasUsageAccess() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void load() {
        status.setText("Looking at your apps…");
        list.removeAllViews();
        boolean usage = hasUsageAccess();
        new Thread(() -> {
            List<App> found = collect(usage);
            runOnUiThread(() -> show(found, usage));
        }).start();
    }

    private List<App> collect(boolean usage) {
        PackageManager pm = getPackageManager();
        Map<String, Long> last = new HashMap<>();
        if (usage) {
            UsageStatsManager um = getSystemService(UsageStatsManager.class);
            long now = System.currentTimeMillis();
            List<UsageStats> stats = um.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, now - 365 * DAY, now);
            if (stats != null) for (UsageStats s : stats) {
                long t = s.getLastTimeVisible();
                if (t <= 0) t = s.getLastTimeUsed();
                Long prev = last.get(s.getPackageName());
                if (prev == null || t > prev) last.put(s.getPackageName(), t);
            }
        }
        StorageStatsManager ssm = getSystemService(StorageStatsManager.class);
        UserHandle me = Process.myUserHandle();

        List<App> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (!seen.add(pkg) || pkg.equals(getPackageName())) continue;
            ApplicationInfo ai = r.activityInfo.applicationInfo;
            App a = new App();
            a.pkg = pkg;
            a.label = HomeStore.label(this, pkg);
            a.category = ai.category;
            a.system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            Long t = last.get(pkg);
            if (usage) a.lastUsed = t == null ? 0 : t;
            if (usage) {
                try {
                    StorageStats st = ssm.queryStatsForPackage(android.os.storage.StorageManager.UUID_DEFAULT, pkg, me);
                    a.bytes = st.getAppBytes() + st.getDataBytes();
                } catch (Exception ignored) {}
            }
            out.add(a);
        }
        // least used first
        out.sort((x, y) -> Long.compare(x.lastUsed, y.lastUsed));
        return out;
    }

    private void show(List<App> found, boolean usage) {
        apps.clear();
        apps.addAll(found);
        list.removeAllViews();
        status.setText(found.size() + " apps on this phone.");

        if (!usage) {
            list.addView(note("To see when you last used each app and how much space it takes, App Tidy needs \"Usage access\". It stays on your phone."));
            Button allow = gold("Allow usage access", true);
            allow.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
            list.addView(allow, full(54));
        }

        passwordCard();
        duplicatesCard();

        long now = System.currentTimeMillis();
        List<App> never = new ArrayList<>(), rare = new ArrayList<>(), regular = new ArrayList<>();
        for (App a : apps) {
            if (!usage) regular.add(a);
            else if (a.lastUsed <= 0) never.add(a);
            else if (now - a.lastUsed > 60 * DAY) rare.add(a);
            else regular.add(a);
        }
        if (usage) {
            section("Not opened in the last year", "Good candidates to remove.", never);
            section("Not opened for 2 months or more", null, rare);
            section("Used recently", null, regular);
        } else {
            section("All your apps", null, regular);
        }
    }

    private void passwordCard() {
        List<App> pw = new ArrayList<>();
        boolean has1p = false;
        for (App a : apps) {
            if (ONE_PASSWORD.contains(a.pkg)) has1p = true;
            else if (PASSWORD_APPS.contains(a.pkg)) pw.add(a);
        }
        if (pw.isEmpty() && has1p) return;
        list.addView(heading("Passwords: just 1Password"));
        if (!has1p) list.addView(note("1Password isn't installed yet. Get it from the Play Store first."));
        if (pw.isEmpty()) {
            list.addView(note("No other password apps found."));
        } else {
            list.addView(note("These also hold passwords. Before removing one, export its passwords and import them into 1Password (1Password's own Import feature walks you through it). Then remove it here."));
            for (App a : pw) list.addView(row(a));
        }
        list.addView(note("Also worth doing: in Settings → Passwords & accounts (or Autofill service), set 1Password as the autofill app, so the phone stops offering to save passwords to Google too."));
    }

    private void duplicatesCard() {
        Map<Integer, List<App>> byCat = new HashMap<>();
        for (App a : apps) if (a.category >= 0) byCat.computeIfAbsent(a.category, k -> new ArrayList<>()).add(a);
        boolean any = false;
        for (Map.Entry<Integer, List<App>> e : byCat.entrySet()) {
            if (e.getValue().size() < 3) continue;
            String name = catName(e.getKey());
            if (name == null) continue;
            if (!any) { list.addView(heading("Doing the same job")); list.addView(note("Several apps for one thing — keep your favourite.")); any = true; }
            StringBuilder sb = new StringBuilder();
            for (App a : e.getValue()) { if (sb.length() > 0) sb.append(", "); sb.append(a.label); }
            list.addView(note("• " + e.getValue().size() + " " + name + ": " + sb));
        }
    }

    private static String catName(int c) {
        switch (c) {
            case ApplicationInfo.CATEGORY_GAME: return "games";
            case ApplicationInfo.CATEGORY_AUDIO: return "music & audio apps";
            case ApplicationInfo.CATEGORY_VIDEO: return "video apps";
            case ApplicationInfo.CATEGORY_IMAGE: return "photo apps";
            case ApplicationInfo.CATEGORY_SOCIAL: return "social & chat apps";
            case ApplicationInfo.CATEGORY_NEWS: return "news apps";
            case ApplicationInfo.CATEGORY_MAPS: return "map apps";
            case ApplicationInfo.CATEGORY_PRODUCTIVITY: return "productivity apps";
            default: return null;
        }
    }

    private void section(String title, String sub, List<App> items) {
        if (items.isEmpty()) return;
        list.addView(heading(title + "  (" + items.size() + ")"));
        if (sub != null) list.addView(note(sub));
        for (App a : items) list.addView(row(a));
    }

    private View row(App a) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(8), 0, dp(8));
        r.setMinimumHeight(dp(64));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(HomeStore.icon(this, a.pkg));
        r.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setPadding(dp(12), 0, dp(8), 0);
        mid.addView(text(a.label, 16, Deco.text(this), Deco.GOLD_LIGHT, Gravity.START));
        String info = when(a.lastUsed) + (a.bytes > 0 ? "  ·  " + human(a.bytes) : "");
        if (a.system) info += (info.isEmpty() ? "" : "  ·  ") + "came with the phone";
        if (!info.isEmpty()) mid.addView(text(info, 13, Deco.text(this), Color.argb(170, 243, 221, 164), Gravity.START));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));

        Button rm = gold(a.system ? "Turn off" : "Remove", false);
        rm.setTextSize(14);
        rm.setOnClickListener(v -> remove(a));
        r.addView(rm, new LinearLayout.LayoutParams(-2, dp(44)));
        return r;
    }

    /** Removing uses Android's own confirm screen. Built-in apps can only be turned off. */
    private void remove(App a) {
        if (a.system) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
        } else {
            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)));
        }
    }

    private String when(long t) {
        if (t < 0) return "";
        if (t == 0) return "Not opened in a year";
        long d = (System.currentTimeMillis() - t) / DAY;
        if (d < 1) return "Used today";
        if (d < 2) return "Used yesterday";
        if (d < 60) return "Used " + d + " days ago";
        return "Used " + (d / 30) + " months ago";
    }

    // ---- look ----
    private int dp(int v) { return Ui.dp(this, v); }

    private static String human(long b) {
        if (b < 1024 * 1024) return String.format(Locale.UK, "%.0f KB", b / 1024.0);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.UK, "%.0f MB", b / 1048576.0);
        return String.format(Locale.UK, "%.1f GB", b / 1073741824.0);
    }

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

    private Button gold(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(Deco.text(this));
        b.setStateListAnimator(null);
        b.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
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
        lp.topMargin = dp(8);
        return lp;
    }
}
