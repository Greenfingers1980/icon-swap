package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The "Smart things" card on the Electric screen. It holds other apps' own widgets (Tapo's on/off buttons, say),
 * so the switching is done by that app with its own sign-in. No password or device detail comes near this app.
 */
final class SmartThings extends LinearLayout {
    static final int REQ_BIND = 61, REQ_SETUP = 62;
    private static final int HOST = 7501;
    private static final int CREAM = Color.rgb(255, 246, 225);

    /** Smart-home apps, offered first: Tapo, Tuya Smart, Smart Life, Kasa, Google Home. */
    private static final List<String> SMART = Arrays.asList("com.tplink.iot", "com.tuya.smart", "com.tuya.smartlife",
            "com.tplink.kasa_android", "com.google.android.apps.chromecast.app");

    /** One widget on the card. Kept as "id:height:half". */
    private static final class Item {
        int id, height;
        boolean half;
    }

    private final Activity act;
    private final AppWidgetHost host;

    SmartThings(Activity a, AppWidgetHost host) {
        super(a);
        act = a;
        this.host = host;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(14), dp(18), dp(16));
        setBackground(Ui.box(a, Color.argb(185, 16, 13, 20), Color.argb(150, 212, 175, 95), 18));
        draw();
    }

    static AppWidgetHost newHost(Context c) { return new AppWidgetHost(c.getApplicationContext(), HOST); }

    // ------------------------------------------------------------------ what's on the card

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("smart_things", Context.MODE_PRIVATE); }

    private static List<Item> items(Context c) {
        List<Item> out = new ArrayList<>();
        for (String s : p(c).getString("widgets", "").split(";")) {
            String[] b = s.split(":");
            if (b.length != 3) continue;
            try {
                Item i = new Item();
                i.id = Integer.parseInt(b[0]);
                i.height = Integer.parseInt(b[1]);
                i.half = b[2].equals("1");
                out.add(i);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private static void save(Context c, List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Item i : items) sb.append(i.id).append(':').append(i.height).append(':').append(i.half ? 1 : 0).append(';');
        p(c).edit().putString("widgets", sb.toString()).apply();
    }

    // ------------------------------------------------------------------ drawing

    private void draw() {
        removeAllViews();
        addView(tv("Smart things", 15, Deco.GOLD_LIGHT));
        List<Item> items = items(act);
        if (items.isEmpty()) {
            TextView t = tv("Turn your plugs and lights on and off from here, using Tapo's own buttons.", 16, CREAM);
            t.setPadding(0, dp(4), 0, 0);
            addView(t);
        }
        AppWidgetManager mgr = AppWidgetManager.getInstance(act);
        int inner = getResources().getDisplayMetrics().widthPixels - dp(72);   // the screen, less its margins and this card's
        LinearLayout row = null;
        for (Item i : items) {
            View v = widget(mgr, i, i.half ? (inner - dp(10)) / 2 : inner);
            boolean second = i.half && row != null;
            if (!second) {
                row = new LinearLayout(act);
                LayoutParams rl = new LayoutParams(-1, -2);
                rl.setMargins(0, dp(10), 0, 0);
                addView(row, rl);
            }
            LayoutParams lp = new LayoutParams(i.half ? (inner - dp(10)) / 2 : -1, dp(i.height));
            if (second) lp.setMargins(dp(10), 0, 0, 0);
            row.addView(v, lp);
            if (second || !i.half) row = null;
        }
        LinearLayout buttons = new LinearLayout(act);
        LayoutParams bl = new LayoutParams(-1, -2);
        bl.setMargins(0, dp(12), 0, 0);
        buttons.addView(button("Add", v -> choose(false)), new LayoutParams(0, -2, 1f));
        if (!items.isEmpty()) {
            LayoutParams r = new LayoutParams(0, -2, 1f);
            r.setMargins(dp(10), 0, 0, 0);
            buttons.addView(button("Change", v -> change()), r);
        }
        addView(buttons, bl);
    }

    private View widget(AppWidgetManager mgr, Item i, int widthPx) {
        AppWidgetProviderInfo info = mgr.getAppWidgetInfo(i.id);
        if (info != null) {
            try {
                AppWidgetHostView v = host.createView(act, i.id, info);
                v.setPadding(0, 0, 0, 0);
                int w = Math.round(widthPx / getResources().getDisplayMetrics().density);
                Bundle o = new Bundle();
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, i.height);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, i.height);
                o.putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN);
                mgr.updateAppWidgetOptions(i.id, o);
                return v;
            } catch (Exception ignored) {}
        }
        // the other app is updating, or has been taken off the phone: say so rather than losing the button
        TextView t = tv("This button isn't answering. If it stays like this, tap Change, remove it and add it again.", 15, CREAM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        return t;
    }

    // ------------------------------------------------------------------ adding one

    private void choose(boolean every) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(act);
        List<AppWidgetProviderInfo> found = new ArrayList<>();
        List<AppWidgetProviderInfo> all = mgr.getInstalledProviders();
        for (String pkg : SMART) for (AppWidgetProviderInfo i : all) if (i.provider.getPackageName().equals(pkg)) found.add(i);
        if (every) {
            for (AppWidgetProviderInfo i : all)
                if (!SMART.contains(i.provider.getPackageName()) && !i.provider.getPackageName().equals(act.getPackageName())) found.add(i);
        }
        List<String> names = new ArrayList<>();
        for (AppWidgetProviderInfo i : found) names.add(appName(i.provider.getPackageName()) + ": " + i.loadLabel(act.getPackageManager()));
        if (!every) names.add(found.isEmpty() ? "Tapo not found. Show every app's buttons" : "Show every app's buttons");
        new AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Which button?")
                .setItems(names.toArray(new String[0]), (d, w) -> { if (w < found.size()) start(act, host, found.get(w)); else choose(true); })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String appName(String pkg) {
        try {
            android.content.pm.PackageManager pm = act.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) { return pkg; }
    }

    private void start(Activity a, AppWidgetHost host, AppWidgetProviderInfo info) {
        int id = host.allocateAppWidgetId();
        p(a).edit().putInt("pending", id).apply();
        try {
            if (AppWidgetManager.getInstance(a).bindAppWidgetIdIfAllowed(id, info.getProfile(), info.provider, null)) {
                setUp(a, host, id);
                return;
            }
            // the first time, Android asks whether this home screen may hold widgets
            a.startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile()), REQ_BIND);
        } catch (Exception e) {
            drop(a, host, id);
            Toast.makeText(a, "That button couldn't be added.", Toast.LENGTH_LONG).show();
        }
    }

    /** The other app's own "which plug?" screen, if it has one. */
    private static void setUp(Activity a, AppWidgetHost host, int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(a).getAppWidgetInfo(id);
        if (info == null) { drop(a, host, id); return; }
        if (info.configure != null) {
            Bundle o = null;
            if (Build.VERSION.SDK_INT >= 34)   // Android 14 and up won't open the other app's screen without this
                o = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
            try { host.startAppWidgetConfigureActivityForResult(a, id, 0, REQ_SETUP, o); return; }
            catch (Exception ignored) {}   // it wouldn't open: add it as it comes
        }
        keep(a, id, info);
    }

    private static void keep(Activity a, int id, AppWidgetProviderInfo info) {
        float den = a.getResources().getDisplayMetrics().density;
        int inner = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 72);
        Item i = new Item();
        i.id = id;
        i.height = Math.max(100, Math.min(260, Math.round(info.minHeight / den)));
        i.half = info.minWidth <= (inner - Ui.dp(a, 10)) / 2;
        List<Item> items = items(a);
        items.add(i);
        save(a, items);
        p(a).edit().remove("pending").apply();
    }

    private static void drop(Context c, AppWidgetHost host, int id) {
        host.deleteAppWidgetId(id);
        p(c).edit().remove("pending").apply();
    }

    /** Hand-back from HomeActivity. Returns true if the answer was for this card (the screen then redraws). */
    static boolean result(Activity a, AppWidgetHost host, int req, int res) {
        if (req != REQ_BIND && req != REQ_SETUP) return false;
        int id = p(a).getInt("pending", -1);
        if (id < 0) return true;
        if (res != Activity.RESULT_OK) { drop(a, host, id); return true; }
        if (req == REQ_BIND) { setUp(a, host, id); return true; }
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(a).getAppWidgetInfo(id);
        if (info == null) drop(a, host, id); else keep(a, id, info);
        return true;
    }

    // ------------------------------------------------------------------ changing one

    private void change() {
        List<Item> items = items(act);
        if (items.size() == 1) { change(0); return; }
        AppWidgetManager mgr = AppWidgetManager.getInstance(act);
        String[] names = new String[items.size()];
        for (int k = 0; k < names.length; k++) {
            AppWidgetProviderInfo i = mgr.getAppWidgetInfo(items.get(k).id);
            names[k] = (k + 1) + ". " + (i == null ? "Not answering" : appName(i.provider.getPackageName()) + ": " + i.loadLabel(act.getPackageManager()));
        }
        new AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Change which one? (in order, from the top)")
                .setItems(names, (d, w) -> change(w))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void change(int k) {
        List<Item> items = items(act);
        if (k >= items.size()) return;
        Item i = items.get(k);
        new AlertDialog.Builder(act, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Button " + (k + 1))
                .setItems(new String[]{"Taller", "Shorter", i.half ? "Full width" : "Half width", "Remove"}, (d, w) -> {
                    if (w == 0) i.height = Math.min(400, i.height + 40);
                    if (w == 1) i.height = Math.max(60, i.height - 40);
                    if (w == 2) i.half = !i.half;
                    if (w == 3) { items.remove(i); host.deleteAppWidgetId(i.id); }
                    save(act, items);
                    draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ pieces

    private int dp(int v) { return Ui.dp(act, v); }

    private TextView tv(String text, float sp, int colour) {
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextSize(sp);
        Typeface tf = Deco.text(act);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }

    private TextView button(String text, OnClickListener l) {
        TextView t = tv(text, 16, CREAM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(8), dp(12), dp(8), dp(12));
        t.setBackground(Ui.box(act, Color.argb(70, 212, 175, 95), Deco.GOLD, 14));
        t.setOnClickListener(l);
        return t;
    }
}
