package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Privacy check: which apps can see your location, microphone, camera, contacts and messages, in plain words. */
public class PrivacyActivity extends Activity {

    private static final int BG = SpareMinutesActivity.BG, CARD = SpareMinutesActivity.CARD, CREAM = SpareMinutesActivity.CREAM,
            SOFT = SpareMinutesActivity.SOFT, LINE = SpareMinutesActivity.LINE;

    /** Plain-words heading → the permissions behind it. */
    private static final Map<String, String[]> KINDS = new LinkedHashMap<>();
    static {
        KINDS.put("Can see where you are", new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION", "android.permission.ACCESS_BACKGROUND_LOCATION"});
        KINDS.put("Can use your microphone", new String[]{"android.permission.RECORD_AUDIO"});
        KINDS.put("Can use your camera", new String[]{"android.permission.CAMERA"});
        KINDS.put("Can read your contacts", new String[]{"android.permission.READ_CONTACTS"});
        KINDS.put("Can read your texts", new String[]{"android.permission.READ_SMS", "android.permission.RECEIVE_SMS"});
        KINDS.put("Can see your call history", new String[]{"android.permission.READ_CALL_LOG"});
        KINDS.put("Can read your calendar", new String[]{"android.permission.READ_CALENDAR"});
        KINDS.put("Can see nearby devices", new String[]{"android.permission.BLUETOOTH_SCAN", "android.permission.NEARBY_WIFI_DEVICES"});
        KINDS.put("Can read your body sensors", new String[]{"android.permission.BODY_SENSORS", "android.permission.ACTIVITY_RECOGNITION"});
    }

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

    private LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(top), 0, 0);
        return lp;
    }

    private TextView link(String s, View.OnClickListener l) {
        TextView t = tv(s, 15, Deco.text(this), CREAM);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        t.setMinHeight(dp(48));
        t.setBackground(Ui.box(this, Color.argb(36, 212, 175, 95), Color.argb(110, 212, 175, 95), 12));
        t.setOnClickListener(l);
        return t;
    }

    private void open(Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }

    private void render() {
        col.removeAllViews();
        TextView k = tv("PRIVACY CHECK", 13, Deco.slender(this), Deco.GOLD);
        k.setLetterSpacing(0.2f);
        col.addView(k);
        col.addView(tv("Who can see what", 30, Deco.display(this), CREAM), gap(6));
        col.addView(tv("Tap an app to open its settings, then Permissions, and switch off anything it doesn't need. "
                + "Nothing here is changed for you.", 15, Deco.text(this), SOFT), gap(8));

        Map<String, List<String>> found = scan();
        for (Map.Entry<String, String[]> kind : KINDS.entrySet()) {
            List<String> apps = found.get(kind.getKey());
            if (apps == null || apps.isEmpty()) continue;
            col.addView(section(kind.getKey(), apps), gap(18));
        }

        col.addView(tv("Google and Android", 22, Typeface.create(Typeface.SERIF, Typeface.BOLD), CREAM), gap(30));
        col.addView(tv("Switches you set once, for less tracking.", 14, Deco.text(this), SOFT), gap(4));
        col.addView(link("Google account: Data & privacy (activity, Timeline, YouTube history)",
                v -> open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/data-and-privacy")))), gap(10));
        col.addView(link("Personalised ads: turn off",
                v -> open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://myadcenter.google.com/")))), gap(8));
        col.addView(link("Advertising ID: delete it (Privacy → Ads)", v -> {
            Intent ads = new Intent("com.google.android.gms.settings.ADS_PRIVACY");
            if (ads.resolveActivity(getPackageManager()) != null) open(ads); else open(new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        }), gap(8));
        col.addView(link("Permission manager (every permission, every app)", v -> {
            Intent pm = new Intent("android.intent.action.MANAGE_PERMISSIONS");
            if (pm.resolveActivity(getPackageManager()) != null) open(pm); else open(new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        }), gap(8));
        col.addView(link("Default browser (set Firefox here)", v -> open(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))), gap(8));
    }

    /** heading → app packages holding one of its permissions (granted). */
    private Map<String, List<String>> scan() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        TreeMap<String, String> apps = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            apps.put(HomeStore.label(this, pkg) + "\u0000" + pkg, pkg);
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (String pkg : apps.values()) {
            PackageInfo pi;
            try { pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS); } catch (Exception e) { continue; }
            if (pi.requestedPermissions == null) continue;
            for (Map.Entry<String, String[]> kind : KINDS.entrySet()) {
                boolean has = false;
                for (int i = 0; i < pi.requestedPermissions.length && !has; i++) {
                    if ((pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) == 0) continue;
                    for (String want : kind.getValue()) if (want.equals(pi.requestedPermissions[i])) { has = true; break; }
                }
                if (has) out.computeIfAbsent(kind.getKey(), x -> new ArrayList<>()).add(pkg);
            }
        }
        return out;
    }

    private View section(String heading, List<String> apps) {
        LinearLayout s = new LinearLayout(this);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setPadding(dp(16), dp(14), dp(16), dp(14));
        s.setBackground(Ui.box(this, CARD, LINE, 16));
        s.addView(tv(heading + "  ·  " + apps.size(), 17, Typeface.create(Typeface.SERIF, Typeface.BOLD), CREAM));
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        for (String pkg : apps) {
            LinearLayout a = new LinearLayout(this);
            a.setOrientation(LinearLayout.VERTICAL);
            a.setGravity(Gravity.CENTER_HORIZONTAL);
            a.setPadding(dp(4), dp(10), dp(4), 0);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(HomeStore.icon(this, pkg));
            a.addView(iv, new LinearLayout.LayoutParams(dp(46), dp(46)));
            TextView n = tv(HomeStore.label(this, pkg), 12, Deco.text(this), SOFT);
            n.setGravity(Gravity.CENTER);
            n.setMaxLines(2);
            a.addView(n, new LinearLayout.LayoutParams(dp(72), -2));
            a.setOnClickListener(v -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))));
            row.addView(a);
        }
        h.addView(row);
        s.addView(h);
        return s;
    }
}
