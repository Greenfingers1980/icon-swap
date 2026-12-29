package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * "My lessons": the page where Claude teaches, sets questions with answer boxes and marks them.
 *
 * It opens over Lewis George in the browser's own slim panel (a "custom tab"), not in a WebView: Google
 * doesn't allow its sign-in inside a WebView, and this way the app never sees a password. It uses the
 * Claude plan he is signed in to, so there is no API key. Home settings can switch it to the Claude app.
 */
final class MyLessons {
    private MyLessons() {}

    static final String URL = "https://claude.ai/artifact/WX7PzzEZ3qoDyR13UAM3ba";
    private static final String CLAUDE = "com.anthropic.claude";
    private static final String TABS_SERVICE = "android.support.customtabs.action.CustomTabsService";

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("mylessons", Context.MODE_PRIVATE); }

    static boolean inClaudeApp(Context c) { return p(c).getBoolean("claude_app", false); }
    static void setInClaudeApp(Context c, boolean on) { p(c).edit().putBoolean("claude_app", on).apply(); }

    /** The page's own name for a subject's tab, or null if the subject isn't taught there. */
    static String tab(String subjectId) {
        switch (subjectId) {
            case "rhs": case "bhi": case "english": case "maths": case "business": return subjectId;
            case "technical-drawing": return "drawing";
            default: return null;
        }
    }

    static Uri link(String subjectId) {
        String tab = subjectId == null ? null : tab(subjectId);
        return Uri.parse(tab == null ? URL : URL + "#" + tab);
    }

    /** Opens the page (subjectId null = its first screen). The first time, says that it will ask him to sign in. */
    static void open(Activity a, String subjectId, Runnable opened) {
        if (inClaudeApp(a) || p(a).getBoolean("told", false)) { go(a, subjectId, opened); return; }
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("The first time only")
                .setMessage("Your lessons open on top of Lewis George. If the page asks, sign in to Claude with your usual account. "
                        + "It should remember you after that.\n\nIf it offers to open the Claude app, choose to stay on the page.")
                .setPositiveButton("Open my lessons", (d, w) -> {
                    p(a).edit().putBoolean("told", true).apply();
                    go(a, subjectId, opened);
                })
                .setNegativeButton("Not now", null)
                .show();
    }

    private static void go(Activity a, String subjectId, Runnable opened) {
        Uri u = link(subjectId);
        String browser = inClaudeApp(a) ? null : browser(a);
        boolean ok = inClaudeApp(a) ? start(a, new Intent(Intent.ACTION_VIEW, u).setPackage(CLAUDE))
                : browser != null && start(a, panel(u, browser));
        if (!ok) ok = start(a, new Intent(Intent.ACTION_VIEW, u));
        if (!ok) { Toast.makeText(a, "Couldn\u2019t open your lessons page.", Toast.LENGTH_LONG).show(); return; }
        if (opened != null) opened.run();
    }

    private static boolean start(Activity a, Intent i) {
        try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (Exception e) { return false; }
    }

    /** The browser's slim panel, dark to match. Naming the browser stops Android sending the link to the Claude app. */
    static Intent panel(Uri u, String browser) {
        Bundle session = new Bundle();
        session.putBinder("android.support.customtabs.extra.SESSION", null);   // this is what asks for the panel
        return new Intent(Intent.ACTION_VIEW, u).setPackage(browser).putExtras(session)
                .putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", Deco.ENAMEL)
                .putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
                .putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", 2);
    }

    /** His default browser if it has the panel, otherwise another one that does. */
    static String browser(Context c) {
        PackageManager pm = c.getPackageManager();
        List<String> can = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentServices(new Intent(TABS_SERVICE), 0))
            if (r.serviceInfo != null) can.add(r.serviceInfo.packageName);
        ResolveInfo def = pm.resolveActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_DEFAULT_ONLY);
        if (def != null && def.activityInfo != null && can.contains(def.activityInfo.packageName)) return def.activityInfo.packageName;
        for (String b : new String[]{"org.mozilla.firefox", "com.android.chrome"}) if (can.contains(b)) return b;
        return can.isEmpty() ? null : can.get(0);
    }
}
