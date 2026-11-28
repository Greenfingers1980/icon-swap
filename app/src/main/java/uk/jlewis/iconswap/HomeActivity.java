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
    private ScrollView gridScroll;
    private boolean waitingForLayout;
    private LinearLayout top;
    private TextView removeBar;

    /** What's being dragged and where from. */
    private static final class DragInfo {
        final String pkg, from;
        final View source;
        boolean moved, dropped;
        DragInfo(String pkg, String from, View source) { this.pkg = pkg; this.from = from; this.source = source; }
    }
    private DragInfo dragging;
    private float drawerDragX = Float.NaN, drawerDragY;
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
        root.addView(buildRemoveBar());
        root.setOnDragListener(this::onRootDrag);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top = ins.getSystemWindowInsetTop(), bottom = ins.getSystemWindowInsetBottom();
            root.getChildAt(0).setPadding(0, top, 0, bottom);
            drawer.setPadding(dp(16), top + dp(12), dp(16), bottom);
            removeBar.setPadding(dp(16), top, dp(16), 0);
            removeBar.getLayoutParams().height = top + dp(72);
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

        android.content.SharedPreferences hp = getSharedPreferences("home", MODE_PRIVATE);
        if (!hp.getBoolean("bhi_added", false)) {
            HomeStore.add(this, "home", HomeStore.BHI);
            hp.edit().putBoolean("bhi_added", true).apply();
        }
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

        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(dp(24), dp(18), dp(24), dp(10));
        top.setOnLongClickListener(v -> { settings(); return true; });
        col.addView(top);

        ScrollView sv = new ScrollView(this);
        gridScroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        sv.setFillViewport(true);
        grid = new LinearLayout(this);
        grid.setOnLongClickListener(v -> { settings(); return true; });
        grid.setOnDragListener((v, e) -> onAreaDrag(e, "home"));
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(8), 0, dp(8), dp(8));
        sv.addView(grid);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView handle = new TextView(this);
        handle.setText("︿  All apps");
        handle.setGravity(Gravity.CENTER);
        handle.setTextSize(15);
        handle.setTypeface(Deco.text(this));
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
        dock.setBackground(Deco.dock(this));
        dock.setOnTouchListener((v, e) -> swipe.onTouchEvent(e));
        dock.setOnDragListener((v, e) -> onAreaDrag(e, "dock"));
        col.addView(dock, dlp);

        sv.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return false; });
        return col;
    }

    private void buildTop() {
        top.removeAllViews();
        boolean dial = !"digital".equals(getSharedPreferences("home", MODE_PRIVATE).getString("clock", "dial"));
        View clock;
        if (dial) {
            DialClock d = new DialClock(this);
            int size = Math.min(dp(230), Math.round(getResources().getDisplayMetrics().widthPixels * 0.6f));
            top.addView(d, new LinearLayout.LayoutParams(size, size));
            clock = d;
        } else {
            TextClock t = new TextClock(this);
            t.setFormat24Hour("HH:mm");
            t.setFormat12Hour("h:mm");
            t.setTextSize(78);
            t.setTypeface(Deco.slender(this));
            t.setGravity(Gravity.CENTER);
            shadow(t);
            top.addView(t);
            clock = t;
        }
        clock.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception ignored) {}
        });
        clock.setOnLongClickListener(v -> { settings(); return true; });

        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE d MMMM");
        date.setFormat12Hour("EEEE d MMMM");
        date.setTextSize(22);
        date.setTypeface(Deco.slender(this));
        date.setGravity(Gravity.CENTER);
        date.setPadding(0, dp(dial ? 10 : 0), 0, 0);
        shadow(date);
        top.addView(date);

        if (getSharedPreferences("home", MODE_PRIVATE).getBoolean("bhi_line", true)) {
            String last = BhiActivity.lastStudied(this);
            TextView g = new TextView(this);
            g.setText("BHI  ·  Lesson " + BhiActivity.lesson(this) + "  ·  Session " + BhiActivity.session(this)
                    + (last == null ? "" : "  ·  studied " + last));
            g.setTextSize(14);
            g.setTypeface(Deco.text(this));
            g.setGravity(Gravity.CENTER);
            g.setMinHeight(dp(40));
            g.setPadding(dp(14), dp(6), dp(14), dp(6));
            shadow(g);
            g.setTextColor(Deco.GOLD_LIGHT);
            g.setOnClickListener(v -> HomeStore.launch(this, HomeStore.BHI));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(4);
            top.addView(g, lp);
        }
    }

    private void refresh() {
        buildTop();
        List<String> home = HomeStore.home(this), dk = HomeStore.dock(this);
        grid.removeAllViews();
        List<String> slots = HomeStore.slots(this);
        boolean cleaned = false;
        for (int i = 0; i < slots.size(); i++)
            if (!slots.get(i).isEmpty() && !HomeStore.installed(this, slots.get(i))) { slots.set(i, ""); cleaned = true; }
        if (cleaned) HomeStore.saveSlots(this, slots);
        List<String> shown = new ArrayList<>();
        for (String p : slots) if (!p.isEmpty() && HomeStore.installed(this, p)) shown.add(p);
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
        // enough rows to fill the screen, plus any already used further down
        int cellH = dp(104);
        int viewH = gridScroll.getHeight();
        if (viewH == 0 && !waitingForLayout) {
            waitingForLayout = true;
            gridScroll.post(() -> { waitingForLayout = false; refresh(); });
        }
        int fitRows = Math.max(1, (viewH - grid.getPaddingBottom()) / cellH);
        int usedRows = (slots.size() + COLS - 1) / COLS;
        int rows = Math.max(fitRows, usedRows);
        if (rows == usedRows && !slots.isEmpty() && HomeStore.firstEmpty(slots) >= slots.size()) rows++; // always a free row
        LinearLayout row = null;
        for (int i = 0; i < rows * COLS; i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(this);
                row.setWeightSum(COLS);
                grid.addView(row, new LinearLayout.LayoutParams(-1, cellH));
            }
            String p = i < slots.size() ? slots.get(i) : "";
            View v = !p.isEmpty() && HomeStore.installed(this, p) ? cell(p, "home", true, i) : emptySpace(i);
            row.addView(v, new LinearLayout.LayoutParams(0, -1, 1f));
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

    private View cell(String pkg, String where, boolean withLabel) { return cell(pkg, where, withLabel, -1); }

    /** An empty space on the home screen that an app can be dropped into. */
    private View emptySpace(int idx) {
        View v = new View(this);
        v.setOnLongClickListener(x -> { settings(); return true; });
        v.setOnDragListener((x, e) -> onCellDrag(x, e, null, "home", idx));
        return v;
    }

    private View cell(String pkg, String where, boolean withLabel, int idx) {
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
            t.setTextSize(13f);
            t.setTypeface(Deco.text(this));
            t.setSingleLine(true);
            t.setPadding(dp(4), dp(5), dp(4), 0);
            t.setGravity(Gravity.CENTER);
            shadow(t);
            c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        c.setOnClickListener(v -> open(pkg));
        c.setOnLongClickListener(v -> { startDrag(c, iv, pkg, where); return true; });
        if (!where.equals("drawer")) c.setOnDragListener((v, e) -> onCellDrag(v, e, pkg, where, idx));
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
        if (!HomeStore.special(pkg)) m.getMenu().add(0, 9, 0, "App info");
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
        drawer.setOnDragListener((v, e) -> {
            if (dragging == null || drawer.getVisibility() != View.VISIBLE) return false;
            if (e.getAction() == android.view.DragEvent.ACTION_DRAG_STARTED) return true;
            if (e.getAction() == android.view.DragEvent.ACTION_DRAG_LOCATION) {
                if (Float.isNaN(drawerDragX)) { drawerDragX = e.getX(); drawerDragY = e.getY(); }
                else if (Math.hypot(e.getX() - drawerDragX, e.getY() - drawerDragY) > dp(28)) {
                    dragging.moved = true;
                    closeDrawer();
                }
            }
            return true;
        });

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
            pk.add(HomeStore.BHI);
            pk.add(HomeStore.CLEAN);
            pk.add(HomeStore.TIDY);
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

    // ------------------------------------------------------------------ drag and drop

    private View buildRemoveBar() {
        removeBar = new TextView(this);
        removeBar.setText("✕   Drop here to remove");
        removeBar.setTextSize(17);
        removeBar.setTypeface(Deco.text(this));
        removeBar.setTextColor(Deco.GOLD_LIGHT);
        removeBar.setGravity(Gravity.CENTER);
        removeBar.setBackgroundColor(Color.argb(200, 16, 13, 20));
        removeBar.setVisibility(View.GONE);
        removeBar.setLayoutParams(new FrameLayout.LayoutParams(-1, dp(72), Gravity.TOP));
        removeBar.setOnDragListener((v, e) -> {
            if (dragging == null) return false;
            switch (e.getAction()) {
                case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
                case android.view.DragEvent.ACTION_DRAG_ENTERED:
                    dragging.moved = true;
                    removeBar.setBackgroundColor(Color.argb(230, 150, 40, 30));
                    return true;
                case android.view.DragEvent.ACTION_DRAG_EXITED:
                    removeBar.setBackgroundColor(Color.argb(200, 16, 13, 20));
                    return true;
                case android.view.DragEvent.ACTION_DROP:
                    dragging.dropped = true;
                    HomeStore.remove(this, dragging.from, dragging.pkg);
                    return true;
            }
            return true;
        });
        return removeBar;
    }

    private void startDrag(View cellView, ImageView icon, String pkg, String where) {
        dragging = new DragInfo(pkg, where, cellView);
        drawerDragX = Float.NaN;
        cellView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        android.content.ClipData data = android.content.ClipData.newPlainText("app", pkg);
        boolean ok = cellView.startDragAndDrop(data, new View.DragShadowBuilder(icon), null, 0);
        if (!ok) { dragging = null; menu(cellView, pkg, where); return; }
        if (!where.equals("drawer")) {
            removeBar.setBackgroundColor(Color.argb(200, 16, 13, 20));
            removeBar.setVisibility(View.VISIBLE);
            cellView.setAlpha(0.3f);
        }
    }

    /** The root sees every drag end, so it tidies up and shows the menu for a press-and-hold. */
    private boolean onRootDrag(View v, android.view.DragEvent e) {
        if (dragging == null) return false;
        if (e.getAction() == android.view.DragEvent.ACTION_DRAG_ENDED) {
            DragInfo d = dragging;
            dragging = null;
            removeBar.setVisibility(View.GONE);
            d.source.setAlpha(1f);
            if (!d.dropped && !d.moved && d.source.isAttachedToWindow()) {
                v.post(() -> menu(d.source, d.pkg, d.from));
            } else {
                v.post(this::refresh);
            }
        }
        return true;
    }

    private boolean onCellDrag(View v, android.view.DragEvent e, String targetPkg, String targetWhere, int idx) {
        if (dragging == null) return false;
        boolean self = targetPkg != null && targetPkg.equals(dragging.pkg) && targetWhere.equals(dragging.from);
        switch (e.getAction()) {
            case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
            case android.view.DragEvent.ACTION_DRAG_ENTERED:
                if (!self) {
                    dragging.moved = true;
                    v.setBackground(Ui.box(this, Color.argb(60, 212, 175, 95), Deco.GOLD, 18));
                }
                return true;
            case android.view.DragEvent.ACTION_DRAG_EXITED:
            case android.view.DragEvent.ACTION_DRAG_ENDED:
                v.setBackground(null);
                return true;
            case android.view.DragEvent.ACTION_DROP:
                v.setBackground(null);
                if (self) return true; // let go where it started: show the menu
                dragging.dropped = true;
                place(dragging.pkg, dragging.from, targetWhere, targetPkg, idx);
                return true;
        }
        return true;
    }

    /** Dropping on an empty part of the home screen or bottom row adds it at the end. */
    private boolean onAreaDrag(android.view.DragEvent e, String where) {
        if (dragging == null) return false;
        switch (e.getAction()) {
            case android.view.DragEvent.ACTION_DRAG_STARTED: return true;
            case android.view.DragEvent.ACTION_DRAG_ENTERED:
                if (!where.equals(dragging.from)) dragging.moved = true;
                return true;
            case android.view.DragEvent.ACTION_DROP:
                if (where.equals(dragging.from)) {
                    if (where.equals("dock")) { // dropped in a gap of the bottom row: move to the end
                        List<String> l = HomeStore.list(this, where);
                        if (l.remove(dragging.pkg)) { l.add(dragging.pkg); HomeStore.save(this, where, l); }
                        dragging.dropped = dragging.moved = true;
                    }
                    return true;
                }
                dragging.dropped = true;
                place(dragging.pkg, dragging.from, where, null, where.equals("home") ? HomeStore.firstEmpty(HomeStore.slots(this)) : -1);
                return true;
        }
        return true;
    }

    /** Puts pkg where it was dropped: a home space (idx) or the bottom row (at targetPkg, or the end). */
    private void place(String pkg, String from, String to, String targetPkg, int idx) {
        List<String> slots = HomeStore.slots(this);
        List<String> dk = HomeStore.dock(this);

        if (to.equals("home")) {
            if (idx < 0) idx = HomeStore.firstEmpty(slots);
            String occupant = idx < slots.size() ? slots.get(idx) : "";
            if (occupant.equals(pkg)) return;
            int old = slots.indexOf(pkg);
            if (from.equals("home")) {
                HomeStore.put(slots, idx, pkg);
                if (old >= 0) slots.set(old, occupant); // swap (or leave a gap)
            } else {
                if (old >= 0) slots.set(old, "");
                HomeStore.put(slots, idx, pkg);
                if (!occupant.isEmpty()) {
                    int di = dk.indexOf(pkg);
                    if (from.equals("dock") && di >= 0) dk.set(di, occupant); // swap with the bottom row
                    else HomeStore.put(slots, HomeStore.firstEmpty(slots), occupant);
                } else if (from.equals("dock")) {
                    dk.remove(pkg);
                }
            }
            HomeStore.saveSlots(this, slots);
            HomeStore.save(this, "dock", dk);
            return;
        }

        // to the bottom row
        if (from.equals("dock")) {
            int a = dk.indexOf(pkg), b = targetPkg == null ? dk.size() - 1 : dk.indexOf(targetPkg);
            if (a < 0 || b < 0) return;
            dk.remove(a);
            dk.add(b, pkg);
            HomeStore.save(this, "dock", dk);
            return;
        }
        dk.remove(pkg);
        int homeAt = slots.indexOf(pkg);
        if (dk.size() >= HomeStore.DOCK_MAX) {
            if (targetPkg == null) {
                Toast.makeText(this, "The bottom row is full — drop it onto an app there to swap.", Toast.LENGTH_LONG).show();
                return;
            }
            int ti = dk.indexOf(targetPkg);
            if (ti < 0) return;
            dk.set(ti, pkg);
            if (homeAt >= 0) slots.set(homeAt, targetPkg);           // swap places
            else HomeStore.put(slots, HomeStore.firstEmpty(slots), targetPkg);
        } else {
            int at = targetPkg == null ? dk.size() : Math.max(0, dk.indexOf(targetPkg));
            dk.add(Math.min(at, dk.size()), pkg);
            if (homeAt >= 0) slots.set(homeAt, "");
        }
        HomeStore.saveSlots(this, slots);
        HomeStore.save(this, "dock", dk);
    }

    // ------------------------------------------------------------------ settings

    private void settings() {
        android.content.SharedPreferences hp = getSharedPreferences("home", MODE_PRIVATE);
        boolean dial = !"digital".equals(hp.getString("clock", "dial"));
        boolean bhiLine = hp.getBoolean("bhi_line", true);
        String[] items = {
                "Gold restyle all apps",
                "Remove the gold restyle",
                dial ? "Clock: switch to plain digital" : "Clock: switch to the moon-phase watch dial",
                bhiLine ? "Hide the BHI line under the clock" : "Show the BHI line under the clock",
                "Put the BHI icon back on the home screen",
                "Change wallpaper",
                "Clean Sweep (empty deleted stuff for good)",
                "App Tidy (fewer apps)"};
        new AlertDialog.Builder(this)
                .setTitle("J Lewis Home")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: goldRestyle(); break;
                        case 1: removeGold(); break;
                        case 2: hp.edit().putString("clock", dial ? "digital" : "dial").apply(); refresh(); break;
                        case 3: hp.edit().putBoolean("bhi_line", !bhiLine).apply(); refresh(); break;
                        case 4: HomeStore.add(this, "home", HomeStore.BHI); refresh(); break;
                        case 5:
                            try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Choose wallpaper")); }
                            catch (Exception ignored) {}
                            break;
                        case 6: HomeStore.launch(this, HomeStore.CLEAN); break;
                        case 7: HomeStore.launch(this, HomeStore.TIDY); break;
                    }
                })
                .show();
    }

    /** Makes a black-and-gold icon for every app, keeping any icon you chose yourself. */
    private void goldRestyle() {
        Toast.makeText(this, "Gilding your apps…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            java.util.Set<String> gold = HomeStore.goldSet(this);
            int done = 0;
            List<String> pkgs = new ArrayList<>(allPkgs);
            for (String pkg : pkgs) {
                if (HomeStore.special(pkg)) continue;
                if (HomeStore.hasCustomIcon(this, pkg) && !gold.contains(pkg)) continue; // yours — leave it
                try {
                    android.graphics.Bitmap b = Deco.goldIcon(HomeStore.originalIcon(this, pkg), 288);
                    if (HomeStore.saveIcon(this, pkg, b)) { gold.add(pkg); done++; }
                } catch (Exception ignored) {}
            }
            HomeStore.setGold(this, gold);
            final int n = done;
            runOnUiThread(() -> {
                refresh();
                Toast.makeText(this, n + " apps restyled in gold. Your own icons were kept.", Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void removeGold() {
        java.util.Set<String> gold = HomeStore.goldSet(this);
        for (String pkg : gold) {
            //noinspection ResultOfMethodCallIgnored
            HomeStore.iconFile(this, pkg).delete();
        }
        HomeStore.setGold(this, new java.util.HashSet<>());
        refresh();
        Toast.makeText(this, "Gold restyle removed. Your own icons were kept.", Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ helpers

    private int dp(int v) { return Ui.dp(this, v); }

    private static void shadow(TextView t) {
        t.setTextColor(Color.WHITE);
        t.setShadowLayer(6f, 0f, 1.5f, Color.argb(170, 0, 0, 0));
    }
}
