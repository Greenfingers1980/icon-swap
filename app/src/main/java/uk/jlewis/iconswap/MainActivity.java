package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Screen 1: pick the app you want a new icon for. */
public class MainActivity extends Activity {

    static class AppItem {
        String label;
        String pkg;
        Drawable icon;
    }

    private final List<AppItem> all = new ArrayList<>();
    private final List<AppItem> shown = new ArrayList<>();
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = Ui.dp(this, 16);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);

        // Lewis George: the watercolour Cockapoo logo, on its own paper card
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo_lewis_george);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Lewis George");
        logo.setBackground(Ui.box(this, 0xFFFDFDFC, 0x33D4AF5F, 18));
        logo.setClipToOutline(true);
        int lp = Ui.dp(this, 10);
        logo.setPadding(lp, lp, lp, lp);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 190));
        llp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(logo, llp);

        TextView sub = new TextView(this);
        sub.setText("Pick an app, then give it your own icon.");
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        sub.setTextSize(16);
        sub.setTextColor(Ui.MUTE);
        sub.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 12));
        root.addView(sub);

        EditText search = Ui.input(this, "Search apps");
        root.addView(search);

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 24));
        list.setClipToPadding(false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            AppItem a = shown.get(pos);
            Intent i = new Intent(this, EditorActivity.class);
            i.putExtra("pkg", a.pkg);
            i.putExtra("label", a.label);
            startActivity(i);
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        loadApps();
    }

    private void loadApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> res = pm.queryIntentActivities(q, 0);
            List<AppItem> out = new ArrayList<>();
            for (ResolveInfo r : res) {
                if (r.activityInfo.packageName.equals(getPackageName())) continue;
                AppItem a = new AppItem();
                a.pkg = r.activityInfo.packageName;
                a.label = String.valueOf(r.loadLabel(pm));
                a.icon = r.loadIcon(pm);
                boolean dup = false;
                for (AppItem o : out) if (o.pkg.equals(a.pkg)) { dup = true; break; }
                if (!dup) out.add(a);
            }
            Collections.sort(out, (x, y) -> x.label.compareToIgnoreCase(y.label));
            runOnUiThread(() -> {
                all.clear();
                all.addAll(out);
                filter("");
            });
        }).start();
    }

    private void filter(String q) {
        String s = q.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (AppItem a : all) if (s.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(s)) shown.add(a);
        adapter.notifyDataSetChanged();
    }

    class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View v, ViewGroup parent) {
            LinearLayout row;
            if (v instanceof LinearLayout) {
                row = (LinearLayout) v;
            } else {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int p = Ui.dp(MainActivity.this, 10);
                row.setPadding(p, p, p, p);
                row.setMinimumHeight(Ui.dp(MainActivity.this, 64));
                ImageView iv = new ImageView(MainActivity.this);
                int s = Ui.dp(MainActivity.this, 44);
                row.addView(iv, new LinearLayout.LayoutParams(s, s));
                TextView tv = new TextView(MainActivity.this);
                tv.setTextSize(17);
                tv.setTextColor(Ui.INK);
                tv.setPadding(Ui.dp(MainActivity.this, 14), 0, 0, 0);
                row.addView(tv);
            }
            AppItem a = shown.get(i);
            ((ImageView) row.getChildAt(0)).setImageDrawable(a.icon);
            ((TextView) row.getChildAt(1)).setText(a.label);
            return row;
        }
    }
}
