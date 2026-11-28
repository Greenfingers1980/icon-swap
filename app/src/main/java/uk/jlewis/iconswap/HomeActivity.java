package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** J Lewis Home: your wallpaper, your apps, your icons. No ads, no tracking. */
public class HomeActivity extends Activity {

    private static final int EDIT = 11;
    private static final int COLS = 4;

    private FrameLayout root;
    private LinearLayout grid, dock, drawer;
    private EditText search;
    private DrawerAdapter drawerAdapter;
    private final List<String> allPkgs = new ArrayList<>();
    private final List<String> shownPkgs = new ArrayList<>();
    private GestureDetector swipe;

    private final BroadcastReceiver pkgChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadAllApps(); refresh(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        root = new FrameLayout(this);
        root.addView(buildHome());
        root.addView(buildDrawer());
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top = ins.getSystemWindowInsetTop(), bottom = ins.getSystemWindowInsetBottom();
            root.getChildAt(0).setPadding(0, top, 0, bottom);
            drawer.setPadding(dp(16), top + dp(12), dp(16), bottom);
            return ins.consumeSystemWindowInsets();
        });
        setContentView(root);

        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onFling(MotionEvent a, MotionEvent z, float vx, float vy) {
                if (a == null) return false;
                if (vy < -600 && Math.abs(vy) > Math.abs(vx)) { openDrawer(); return true; }
                return false;
            }
        });

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgChanged, f);

        loadAllApps();
    }

    @Override protected void onDestroy() { super.onDestroy(); try { unregisterReceiver(pkgChanged); } catch (Exception ignored) {} }

    @Override protected void onResume() { super.onResume(); refresh(); }

    /** Pressing Home while already home closes the app list. */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); closeDrawer(); }

    @Override public void onBackPressed() { closeDrawer(); }

    // ------------------------------------------------------------------ home

    private View buildHome() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(24), dp(28), dp(24), dp(16));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextSize(56);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        shadow(clock);
        top.addView(clock);
        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE d MMMM");
        date.setFormat12Hour("EEEE d MMMM");
        date.setTextSize(17);
        shadow(date);
        top.addView(date);
        col.addView(top);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(8), 0, dp(8), dp(8));
        sv.addView(grid);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView handle = new TextView(this);
        handle.setText("︿  All apps");
        handle.setGravity(Gravity.CENTER);
        handle.setTextSize(14);
        handle.setMinHeight(dp(40));
        shadow(handle);
        handle.setOnClickListener(v -> openDrawer());
        handle.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return false; });
        col.addView(handle, new LinearLayout.LayoutParams(-1, -2));

        dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(84));
        dlp.setMargins(dp(12), 0, dp(12), dp(10));
        dock.setBackground(Ui.box(this, Color.argb(70, 255, 255, 255), 0, 28));
        dock.setOnTouchListener((v, e) -> swipe.onTouchEvent(e));
        col.addView(dock, dlp);

        sv.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return false; });
        return col;
    }

    private void refresh() {
        List<String> home = HomeStore.home(this), dk = HomeStore.dock(this);
        grid.removeAllViews();
        List<String> shown = new ArrayList<>();
        for (String p : home) if (HomeStore.installed(this, p)) shown.add(p);
        boolean hintDismissed = getSharedPreferences("home", MODE_PRIVATE).getBoolean("hint_off", false);
        if (shown.isEmpty() && dk.isEmpty() && !hintDismissed) {
            TextView hint = new TextView(this);
            hint.setText("Swipe up or tap All apps, then press and hold an app to put it here or in the bottom row.\n\n(Tap to hide this.)");
            hint.setOnClickListener(v -> {
                getSharedPreferences("home", MODE_PRIVATE).edit().putBoolean("hint_off", true).apply();
                refresh();
            });
            hint.setTextSize(16);
            hint.setPadding(dp(16), dp(24), dp(16), 0);
            shadow(hint);
            grid.addView(hint);
        }
        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(this);
                row.setWeightSum(COLS);
                grid.addView(row, new LinearLayout.LayoutParams(-1, dp(104)));
            }
            row.addView(cell(shown.get(i), "home", true), new LinearLayout.LayoutParams(0, -1, 1f));
        }

        dock.removeAllViews();
        int n = 0;
        for (String p : dk) {
            if (!HomeStore.installed(this, p)) continue;
            dock.addView(cell(p, "dock", false), new LinearLayout.LayoutParams(0, -1, 1f));
            n++;
        }
        dock.setWeightSum(Math.max(n, 4));
        if (drawerAdapter != null) drawerAdapter.notifyDataSetChanged();
    }

    private View cell(String pkg, String where, boolean withLabel) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(HomeStore.icon(this, pkg));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int s = dp(58);
        c.addView(iv, new LinearLayout.LayoutParams(s, s));
        String label = HomeStore.label(this, pkg);
        c.setContentDescription(label);
        if (withLabel) {
            TextView t = new TextView(this);
            t.setText(label);
            t.setTextSize(12.5f);
            t.setSingleLine(true);
            t.setPadding(dp(4), dp(5), dp(4), 0);
            t.setGravity(Gravity.CENTER);
            shadow(t);
            c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        c.setOnClickListener(v -> open(pkg));
        c.setOnLongClickListener(v -> { menu(v, pkg, where); return true; });
        return c;
    }

    private void open(String pkg) {
        if (!HomeStore.launch(this, pkg)) Toast.makeText(this, "That app can't be opened.", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ menu

    private void menu(View anchor, String pkg, String where) {
        PopupMenu m = new PopupMenu(this, anchor);
        boolean inHome = HomeStore.home(this).contains(pkg), inDock = HomeStore.dock(this).contains(pkg);
        m.getMenu().add(0, 1, 0, "Change icon");
        if (HomeStore.hasCustomIcon(this, pkg)) m.getMenu().add(0, 2, 0, "Go back to original icon");
        m.getMenu().add(0, 3, 0, "Rename");
        if (where.equals("drawer")) {
            if (!inHome) m.getMenu().add(0, 4, 0, "Add to home screen");
            if (!inDock) m.getMenu().add(0, 5, 0, "Add to bottom row");
        } else {
            m.getMenu().add(0, 6, 0, where.equals("dock") ? "Move left" : "Move earlier");
            m.getMenu().add(0, 7, 0, where.equals("dock") ? "Move right" : "Move later");
            if (where.equals("home") && !inDock) m.getMenu().add(0, 5, 0, "Move to bottom row");
            if (where.equals("dock") && !inHome) m.getMenu().add(0, 4, 0, "Move to home screen");
            m.getMenu().add(0, 8, 0, "Remove from here");
        }
        m.getMenu().add(0, 9, 0, "App info");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    Intent e = new Intent(this, EditorActivity.class)
                            .putExtra("pkg", pkg).putExtra("label", HomeStore.label(this, pkg)).putExtra("forLauncher", true);
                    startActivityForResult(e, EDIT);
                    break;
                case 2: HomeStore.resetIcon(this, pkg); break;
                case 3: rename(pkg); break;
                case 4:
                    HomeStore.add(this, "home", pkg);
                    if (where.equals("dock")) HomeStore.remove(this, "dock", pkg);
                    break;
                case 5:
                    if (!HomeStore.add(this, "dock", pkg)) {
                        Toast.makeText(this, "The bottom row is full (5 apps). Remove one first.", Toast.LENGTH_LONG).show();
                        return true;
                    }
                    if (where.equals("home")) HomeStore.remove(this, "home", pkg);
                    break;
                case 6: HomeStore.move(this, where, pkg, -1); break;
                case 7: HomeStore.move(this, where, pkg, 1); break;
                case 8: HomeStore.remove(this, where, pkg); break;
                case 9:
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
                    break;
            }
            refresh();
            return true;
        });
        m.show();
    }

    private void rename(String pkg) {
        EditText in = Ui.input(this, "Name");
        in.setText(HomeStore.label(this, pkg));
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in);
        new AlertDialog.Builder(this)
                .setTitle("Rename")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> { HomeStore.setLabel(this, pkg, in.getText().toString()); refresh(); })
                .setNeutralButton("Original name", (d, w) -> { HomeStore.setLabel(this, pkg, null); refresh(); })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == EDIT) refresh();
    }

    // ------------------------------------------------------------------ app list

    private View buildDrawer() {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(Color.argb(225, 21, 20, 43));
        drawer.setVisibility(View.GONE);
        drawer.setClickable(true);

        search = new EditText(this);
        search.setHint("Search apps");
        search.setHintTextColor(Color.argb(160, 255, 255, 255));
        search.setTextColor(Color.WHITE);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setMinHeight(dp(48));
        search.setPadding(dp(16), 0, dp(16), 0);
        search.setBackground(Ui.box(this, Color.argb(40, 255, 255, 255), 0, 24));
        drawer.addView(search, new LinearLayout.LayoutParams(-1, dp(48)));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        GridView gv = new GridView(this);
        gv.setNumColumns(COLS);
        gv.setVerticalSpacing(dp(10));
        gv.setPadding(0, dp(14), 0, dp(14));
        gv.setClipToPadding(false);
        gv.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        drawerAdapter = new DrawerAdapter();
        gv.setAdapter(drawerAdapter);
        drawer.addView(gv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return drawer;
    }

    private void loadAllApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<ResolveInfo> res = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            List<String> pk = new ArrayList<>();
            for (ResolveInfo r : res) if (!pk.contains(r.activityInfo.packageName)) pk.add(r.activityInfo.packageName);
            runOnUiThread(() -> {
                allPkgs.clear();
                allPkgs.addAll(pk);
                Collections.sort(allPkgs, (x, y) -> HomeStore.label(this, x).compareToIgnoreCase(HomeStore.label(this, y)));
                filter(search.getText().toString());
            });
        }).start();
    }

    private void filter(String q) {
        String s = q.trim().toLowerCase(Locale.ROOT);
        shownPkgs.clear();
        for (String p : allPkgs) if (s.isEmpty() || HomeStore.label(this, p).toLowerCase(Locale.ROOT).contains(s)) shownPkgs.add(p);
        drawerAdapter.notifyDataSetChanged();
    }

    private void openDrawer() {
        if (drawer.getVisibility() == View.VISIBLE) return;
        drawer.setAlpha(0f);
        drawer.setTranslationY(dp(40));
        drawer.setVisibility(View.VISIBLE);
        drawer.animate().alpha(1f).translationY(0).setDuration(180).start();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        search.setText("");
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        drawer.setVisibility(View.GONE);
    }

    class DrawerAdapter extends BaseAdapter {
        public int getCount() { return shownPkgs.size(); }
        public Object getItem(int i) { return shownPkgs.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View v, ViewGroup parent) {
            String pkg = shownPkgs.get(i);
            View c = cell(pkg, "drawer", true);
            c.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(100)));
            c.setOnClickListener(x -> { closeDrawer(); open(pkg); });
            return c;
        }
    }

    // ------------------------------------------------------------------ helpers

    private int dp(int v) { return Ui.dp(this, v); }

    private static void shadow(TextView t) {
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(6f, 0f, 1.5f, Color.argb(170, 0, 0, 0));
    }
}
