package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.DragEvent;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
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
    /** With the ADHD home on: 0 = clock only, 1 = Electric, 2 = six anchors, 3 = Meetings, 4 = Lessons (all subjects), then the app pages. */
    private static final int ANCHORS_PAGE = 2, LESSONS_PAGE = 4;
    private static final int EXTRA_PAGES = 4;   // Electric, anchors, Meetings, Lessons
    private LessonsPage lessons;    // kept between refreshes, so his place (and a half-typed answer) isn't lost
    private View lessonsView;

    private FrameLayout root;
    private Pager pager;
    private LinearLayout dots, dock, drawer;
    private TextView handle;
    private LinearLayout.LayoutParams handleLp;
    private TextView removeBar;
    private FrameLayout folderOverlay;
    private EditText search;
    private DrawerAdapter drawerAdapter;
    private final List<String> allPkgs = new ArrayList<>();
    private final List<String> shownPkgs = new ArrayList<>();
    private final List<GridArea> grids = new ArrayList<>();
    private GestureDetector swipe;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** What's being dragged and where from. from = home / dock / drawer / folder. */
    private static final class DragInfo {
        final String item, from;
        final View source;
        int page = -1, idx = -1;
        String folder;
        boolean moved, dropped;
        DragInfo(String item, String from, View source) { this.item = item; this.from = from; this.source = source; }
    }
    private DragInfo dragging;
    private android.appwidget.AppWidgetHost widgets;   // other apps' on/off buttons on the Electric screen
    private float overlayDragX = Float.NaN, overlayDragY;

    private final BroadcastReceiver pkgChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadAllApps(); refresh(); }
    };

    private SharedPreferences hp() { return getSharedPreferences("home", MODE_PRIVATE); }

    /** +1: finger right = next page (as asked). -1: the usual way round. */
    private int dir() { return hp().getBoolean("swipe_usual", false) ? -1 : 1; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        swipe = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent z, float vx, float vy) {
                if (a == null) return false;
                if (blockDrawerSwipe) return false;   // a long page that can still scroll: swiping up just scrolls
                if (vy < -700 && Math.abs(vy) > Math.abs(vx) * 1.5f && z.getY() < a.getY() - dp(60)) { openDrawer(); return true; }
                return false;
            }
        });

        widgets = SmartThings.newHost(this);

        root = new FrameLayout(this);
        root.addView(buildHome());
        root.addView(buildDrawer());
        root.addView(buildFolderOverlay());
        root.addView(buildRemoveBar());
        root.setOnDragListener(this::onRootDrag);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int top = ins.getSystemWindowInsetTop(), bottom = ins.getSystemWindowInsetBottom();
            root.getChildAt(0).setPadding(0, top, 0, bottom);
            drawer.setPadding(dp(16), top + dp(12), dp(16), bottom);
            folderOverlay.setPadding(0, top, 0, bottom);
            removeBar.setPadding(dp(16), top, dp(16), 0);
            removeBar.getLayoutParams().height = top + dp(72);
            return ins.consumeSystemWindowInsets();
        });
        setContentView(root);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(pkgChanged, f);

        Anchors.seed(this);   // ADHD home: six anchors + talk-and-pay bottom row, first time only

        if (!hp().getBoolean("bhi_added", false)) {
            HomeStore.add(this, "home", HomeStore.BHI);
            hp().edit().putBoolean("bhi_added", true).apply();
        }
        loadAllApps();
    }

    @Override protected void onDestroy() { super.onDestroy(); try { unregisterReceiver(pkgChanged); } catch (Exception ignored) {} }

    @Override protected void onStart() { super.onStart(); try { widgets.startListening(); } catch (Exception ignored) {} }
    @Override protected void onStop() { super.onStop(); try { widgets.stopListening(); } catch (Exception ignored) {} }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        GuardService.sync(this);
        DailyWallpaper.check(this);
        syncInBackground();
        if (Calm.access(this)) Calm.schedule(this);
        handler.removeCallbacks(midnight);
        handler.postDelayed(midnight, DailyWallpaper.msToMidnight());
    }

    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(midnight); }

    /** If the home screen is showing at midnight, change the wallpaper there and then. */
    private final Runnable midnight = new Runnable() {
        @Override public void run() {
            DailyWallpaper.check(HomeActivity.this);
            handler.postDelayed(this, DailyWallpaper.msToMidnight());
        }
    };

    /** Pressing Home while already home closes overlays, then goes to the first page. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (drawer.getVisibility() == View.VISIBLE || folderOverlay.getVisibility() == View.VISIBLE) { closeDrawer(); closeFolder(); }
        else { if (lessons != null) lessons.reset(); pager.go(0, true); }
    }

    @Override public void onBackPressed() {
        boolean over = drawer.getVisibility() == View.VISIBLE || folderOverlay.getVisibility() == View.VISIBLE;
        closeDrawer();
        closeFolder();
        if (!over && lessons != null && Anchors.isOn(this) && pager.current == LESSONS_PAGE) lessons.back();
    }

    // ------------------------------------------------------------------ layout

    private View buildHome() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        pager = new Pager(this);
        col.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1f));

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        col.addView(dots, new LinearLayout.LayoutParams(-1, dp(14)));

        handle = new TextView(this);
        handle.setText("︿  All apps");
        handle.setGravity(Gravity.CENTER);
        handle.setTextSize(15);
        handle.setTypeface(Deco.text(this));
        handle.setMinHeight(dp(36));
        shadow(handle);
        handle.setOnClickListener(v -> openDrawer());
        handle.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return false; });
        handleLp = new LinearLayout.LayoutParams(-1, -2);
        col.addView(handle, handleLp);

        dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(84));
        dlp.setMargins(dp(12), 0, dp(12), dp(10));
        dock.setBackground(Deco.dock(this));
        dock.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return true; });
        dock.setOnDragListener((v, e) -> onDockAreaDrag(e));
        col.addView(dock, dlp);
        return col;
    }

    /** Clock, date and BHI line: the top of the first page. */
    private View buildTop() { return buildTop(false); }

    /** clean = the uncluttered home: a bigger dial and the date, nothing else. */
    private View buildTop(boolean clean) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(dp(24), dp(14), dp(24), dp(4));
        top.setOnLongClickListener(v -> { settings(); return true; });
        View thread = threadBar();
        if (thread != null) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.setMargins(0, 0, 0, dp(10));
            top.addView(thread, tl);
        }
        boolean dial = !"digital".equals(hp().getString("clock", "dial"));
        View clock;
        if (dial) {
            DialClock d = new DialClock(this);
            int size = clean ? Math.min(dp(320), Math.round(getResources().getDisplayMetrics().widthPixels * 0.78f))
                    : Math.min(dp(220), Math.round(getResources().getDisplayMetrics().widthPixels * 0.56f));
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
        date.setTextSize(21);
        date.setTypeface(Deco.slender(this));
        date.setGravity(Gravity.CENTER);
        date.setPadding(0, dp(dial ? 8 : 0), 0, 0);
        shadow(date);
        top.addView(date);

        if (!clean && hp().getBoolean("bhi_line", true)) {
            String last = BhiActivity.lastStudied(this);
            TextView g = new TextView(this);
            g.setText("BHI  ·  Lesson " + BhiActivity.lesson(this) + "  ·  Session " + BhiActivity.session(this)
                    + (last == null ? "" : "  ·  studied " + last));
            g.setTextSize(14);
            g.setTypeface(Deco.text(this));
            g.setGravity(Gravity.CENTER);
            g.setMinHeight(dp(36));
            g.setPadding(dp(14), dp(4), dp(14), dp(4));
            shadow(g);
            g.setTextColor(Deco.GOLD_LIGHT);
            g.setOnClickListener(v -> HomeStore.launch(this, HomeStore.BHI));
            top.addView(g, new LinearLayout.LayoutParams(-2, -2));
        }
        return top;
    }

    private void refresh() {
        if (dragging != null) return;
        new Thread(() -> HomeStore.tidyShortcuts(getApplicationContext())).start();
        int pages = HomeStore.pages(this);
        // drop empty pages at the end (never the first)
        while (pages > 1 && isEmpty(pages - 1)) { HomeStore.deletePage(this, pages - 1); pages--; }
        settleOverflow();
        pages = HomeStore.pages(this);

        grids.clear();
        List<View> pageViews = new ArrayList<>();
        for (int pg = 0; pg <= pages; pg++) { // one spare blank page at the end, for dragging onto
            GridArea g = new GridArea(this, pg);
            grids.add(g);
            if (pg == 0) {
                LinearLayout first = new LinearLayout(this);
                first.setOrientation(LinearLayout.VERTICAL);
                if (Anchors.isOn(this)) {
                    // page 1: the clock and date, nothing else
                    LinearLayout home = new LinearLayout(this);
                    home.setOrientation(LinearLayout.VERTICAL);
                    home.setGravity(Gravity.CENTER);
                    home.setOnLongClickListener(v -> { settings(); return true; });
                    home.addView(buildTop(true), new LinearLayout.LayoutParams(-1, -2));
                    pageViews.add(home);
                    pageViews.add(pageScroll(new ElectricPage(this, new SmartThings(this, widgets))));   // the house's electric, from Home Watch
                    // then the six anchors (the "I want to…" bar sits under them)
                    LinearLayout apps = new LinearLayout(this);
                    apps.setOrientation(LinearLayout.VERTICAL);
                    apps.setGravity(Gravity.CENTER);
                    apps.addView(buildAnchors(), new LinearLayout.LayoutParams(-1, -2));
                    android.widget.ScrollView fs = new android.widget.ScrollView(this);
                    fs.setFillViewport(true);
                    fs.setVerticalScrollBarEnabled(false);
                    fs.addView(apps);
                    pageViews.add(fs);
                    pageViews.add(buildMeetingsPage());   // the next meetings
                    if (lessons == null) {                // every subject behind one set of buttons
                        lessons = new LessonsPage(this, new LessonsPage.Opener() {
                            @Override public void lesson(String subjectId) { openMyLesson(subjectId); }
                            @Override public void start(String lessonId) {
                                for (Lessons.Subject s : Lessons.SUBJECTS) if (s.id.equals(lessonId)) startLesson(s);
                            }
                        });
                        lessonsView = pageScroll(lessons);
                    } else {
                        lessons.freshen();
                    }
                    pageViews.add(lessonsView);
                    continue;   // no grid on the first page: just the six anchors
                }
                first.addView(buildTop());
                first.addView(g, new LinearLayout.LayoutParams(-1, 0, 1f));
                pageViews.add(first);
            } else {
                pageViews.add(g);
            }
            fillGrid(g);
        }
        pager.setPages(pageViews, pages + (Anchors.isOn(this) ? EXTRA_PAGES : 0));
        drawDots();

        styleHandle();

        dock.removeAllViews();
        int n = 0;
        for (String p : HomeStore.dock(this)) {
            if (!HomeStore.installed(this, p)) continue;
            View c = cell(p, "dock", false);
            final String pk = p;
            c.setOnDragListener((v, e) -> onDockCellDrag(v, e, pk));
            dock.addView(c, new LinearLayout.LayoutParams(0, -1, 1f));
            n++;
        }
        dock.setWeightSum(Math.max(n, 4));
        if (drawerAdapter != null) drawerAdapter.notifyDataSetChanged();
    }

    private boolean isEmpty(int page) {
        for (String s : HomeStore.slots(this, page)) if (!s.isEmpty()) return false;
        return true;
    }

    /** If a page holds more than fits (e.g. the clock got bigger), move the extras onwards. */
    private void settleOverflow() {
        for (int pg = 0; pg < HomeStore.pages(this); pg++) {
            int cap = HomeStore.cap(this, pg);
            List<String> sl = HomeStore.slots(this, pg);
            if (sl.size() <= cap) continue;
            List<String> extra = new ArrayList<>();
            for (int i = cap; i < sl.size(); i++) if (!sl.get(i).isEmpty()) extra.add(sl.get(i));
            HomeStore.saveSlots(this, pg, new ArrayList<>(sl.subList(0, cap)));
            int next = pg + 1;
            if (!extra.isEmpty() && next >= HomeStore.pages(this)) HomeStore.setPages(this, next + 1);
            if (!extra.isEmpty()) {
                List<String> nx = HomeStore.slots(this, next);
                for (String x : extra) HomeStore.put(nx, HomeStore.firstEmpty(nx), x);
                HomeStore.saveSlots(this, next, nx);
            }
        }
    }

    private void fillGrid(GridArea g) {
        g.removeAllViews();
        List<String> sl = HomeStore.slots(this, g.page);
        boolean cleaned = false;
        for (int i = 0; i < sl.size(); i++) {
            String item = sl.get(i);
            if (item.isEmpty()) continue;
            if (HomeStore.isFolder(item) && HomeStore.folderApps(this, HomeStore.folderId(item)).isEmpty()) { sl.set(i, ""); cleaned = true; continue; }
            if (!HomeStore.installed(this, item)) { sl.set(i, ""); cleaned = true; continue; }
            View c = cell(item, "home", true);
            c.setTag(i);
            final int idx = i;
            c.setOnLongClickListener(v -> { startDrag(c, (ImageView) ((ViewGroup) c).getChildAt(0), item, "home", g.page, idx, null); return true; });
            g.addView(c);
        }
        if (cleaned) HomeStore.saveSlots(this, g.page, sl);
    }

    /** Called when a page's grid knows how many spaces it has. */
    void onCapacity(int page, int cap) {
        if (HomeStore.cap(this, page) != cap) {
            HomeStore.setCap(this, page, cap);
            handler.post(this::refresh);
        }
    }

    /** Which bits show below the pages: nothing on the clean home, the "I want to…" bar with the anchors. */
    private void pageChrome() {
        if (handle == null || dock == null || pager == null) return;
        boolean on = Anchors.isOn(this);
        int cur = pager.current;
        int vis = on && cur == 0 ? View.INVISIBLE : View.VISIBLE;
        dock.setVisibility(vis);
        handle.setVisibility(vis);
        dots.setVisibility(vis);
        boolean want = on && cur == ANCHORS_PAGE;
        if (want != handleIsWant) styleHandle(want);
    }

    private boolean handleIsWant;

    private void drawDots() {
        pageChrome();
        dots.removeAllViews();
        int n = pager.realPages;
        if (n <= 1) return;
        int cur = Math.min(pager.current, n - 1);
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            boolean on = i == cur;
            d.setBackground(Ui.box(this, on ? Deco.GOLD : Color.argb(140, 255, 255, 255), 0, 99));
            int sz = dp(on ? 8 : 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
            lp.setMargins(dp(5), 0, dp(5), 0);
            dots.addView(d, lp);
        }
        // order the dots so the next page's dot sits on the side it comes from
        if (dir() > 0) {
            List<View> vs = new ArrayList<>();
            for (int i = 0; i < dots.getChildCount(); i++) vs.add(dots.getChildAt(i));
            dots.removeAllViews();
            for (int i = vs.size() - 1; i >= 0; i--) dots.addView(vs.get(i));
        }
    }

    /** With the ADHD home on, the strip above the bottom row is the "I want to…" bar (always on screen). */
    private void styleHandle() { styleHandle(Anchors.isOn(this) && pager != null && pager.current == ANCHORS_PAGE); }

    private void styleHandle(boolean want) {
        if (handle == null) return;
        handleIsWant = want;
        if (want) {
            handle.setText("I want to\u2026");
            handle.setTextSize(19f);
            handle.setTextColor(Color.rgb(255, 246, 225));
            handle.setMinHeight(dp(54));
            handle.setBackground(Ui.box(this, Color.argb(170, 16, 13, 20), Deco.GOLD, 27));
            handle.setContentDescription("I want to. Choose a job, such as pay or message. Swipe up for all apps.");
            handle.setOnClickListener(v -> openWant());
            handleLp.setMargins(dp(28), dp(6), dp(28), dp(8));
        } else {
            handle.setText("\ufe3f  All apps");
            handle.setTextSize(15f);
            handle.setMinHeight(dp(36));
            handle.setBackground(null);
            handle.setContentDescription("All apps");
            handle.setOnClickListener(v -> openDrawer());
            handleLp.setMargins(0, 0, 0, 0);
        }
        handle.setLayoutParams(handleLp);
    }

    /** During focus: only the study apps, and when it ends. */
    private View buildFocusPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(10));
        TextView k = new TextView(this);
        k.setText("FOCUS");
        k.setTextSize(14);
        k.setLetterSpacing(0.3f);
        k.setTypeface(Deco.slender(this));
        k.setTextColor(Deco.GOLD);
        k.setGravity(Gravity.CENTER);
        shadow(k);
        box.addView(k);
        TextView t = new TextView(this);
        t.setText(Focus.label(this));
        t.setTextSize(30);
        t.setTypeface(Deco.display(this));
        t.setTextColor(Color.rgb(255, 246, 225));
        t.setGravity(Gravity.CENTER);
        shadow(t);
        box.addView(t);
        long until = System.currentTimeMillis() + Focus.minutesLeft(this) * 60_000L;
        TextView u = new TextView(this);
        u.setText("until " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.UK).format(new java.util.Date(until))
                + "  \u00b7  calls and messages still come through");
        u.setTextSize(14);
        u.setTypeface(Deco.text(this));
        u.setTextColor(Deco.GOLD_LIGHT);
        u.setGravity(Gravity.CENTER);
        u.setPadding(0, dp(4), 0, dp(18));
        shadow(u);
        box.addView(u);
        String[] study = {"com.anthropic.claude", "org.jw.jwlibrary.mobile", "com.google.android.apps.docs.editors.docs",
                "com.google.android.calendar", "com.google.android.keep", HomeStore.READING, "org.readera", HomeStore.NOTEBOOK};
        LinearLayout row = null;
        int n = 0;
        for (String pkg : study) {
            if (!HomeStore.installed(this, pkg)) continue;
            if (n % 4 == 0) {
                row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER);
                row.setWeightSum(4);
                box.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(0, dp(8), 0, dp(8));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(HomeStore.icon(this, pkg));
            c.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(56)));
            TextView l = new TextView(this);
            l.setText(HomeStore.label(this, pkg));
            l.setTextSize(13);
            l.setTypeface(Deco.text(this));
            l.setSingleLine(true);
            l.setGravity(Gravity.CENTER);
            l.setPadding(dp(2), dp(4), dp(2), 0);
            shadow(l);
            c.addView(l, new LinearLayout.LayoutParams(-1, -2));
            final String p = pkg;
            c.setOnClickListener(v -> launchNow(p));
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        TextView end = new TextView(this);
        end.setText("End focus");
        end.setTextSize(16);
        end.setTypeface(Deco.text(this));
        end.setTextColor(Color.rgb(255, 246, 225));
        end.setGravity(Gravity.CENTER);
        end.setPadding(dp(22), dp(12), dp(22), dp(12));
        end.setBackground(Ui.box(this, Color.argb(150, 16, 13, 20), Deco.GOLD, 22));
        end.setOnClickListener(v -> { Focus.end(this); refresh(); });
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-2, -2);
        el.setMargins(0, dp(22), 0, 0);
        box.addView(end, el);
        return box;
    }

    private void focusMenu() {
        boolean active = Focus.active(this), auto = Focus.auto(this);
        java.util.List<String> items = new java.util.ArrayList<>();
        items.add("Focus for 25 minutes");
        items.add("Focus for 45 minutes");
        items.add("Focus for 60 minutes");
        if (active) items.add("End focus now");
        items.add(auto ? "Start focus with each lesson: on (turn off)" : "Start focus with each lesson: off (turn on)");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Focus mode")
                .setItems(items.toArray(new String[0]), (d, w) -> {
                    String it = items.get(w);
                    if (it.startsWith("Focus for")) {
                        int m = Integer.parseInt(it.replaceAll("\\D", ""));
                        Focus.setLength(this, m);
                        Focus.start(this, "study", m);
                    } else if (it.startsWith("End")) Focus.end(this);
                    else Focus.setAuto(this, !auto);
                    refresh();
                })
                .show();
    }

    // ------------------------------------------------------------------ anchors (ADHD home)

    /** Six anchors in two rows of three, widely spaced. Each slot keeps its own colour and shape. */
    private View buildAnchors() {
        if (Focus.active(this)) return buildFocusPanel();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        box.setOnLongClickListener(v -> { settings(); return true; });
        box.setOnTouchListener((v, e) -> { swipe.onTouchEvent(e); return false; });
        List<String> a = Anchors.list(this);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            row.setWeightSum(3);
            for (int k = 0; k < 3; k++) {
                int slot = r * 3 + k;
                row.addView(anchorCell(slot, a.get(slot)), new LinearLayout.LayoutParams(0, -2, 1f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(r == 0 ? 0 : 22), 0, 0);
            box.addView(row, lp);
        }
        return box;
    }

    // ------------------------------------------------------------------ screen 2: study lessons

    private static final int CREAM = Color.rgb(255, 246, 225);

    private TextView tv(String text, float sp, android.graphics.Typeface tf, int colour) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(14));
        c.setBackground(Ui.box(this, Color.argb(185, 16, 13, 20), Color.argb(150, 212, 175, 95), 18));
        return c;
    }

    private boolean blockDrawerSwipe;

    /** Whether this view, or a scrolling view inside it, can still scroll that way (1 = further down). */
    private static boolean canScroll(View v, int dir) {
        if (v.canScrollVertically(dir)) return true;
        if (v instanceof android.view.ViewGroup && !(v instanceof android.widget.ScrollView)) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && (c instanceof android.widget.ScrollView || c instanceof android.view.ViewGroup) && canScroll(c, dir)) return true;
            }
        }
        return false;
    }

    private View pageScroll(LinearLayout col) {
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);
        col.setOnLongClickListener(v -> { settings(); return true; });
        return sv;
    }

    private void openLink(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { Toast.makeText(this, "Couldn't open that link.", Toast.LENGTH_SHORT).show(); }
    }

    /** Opens the My lessons page. A subject's own button also counts as that subject's lesson for today, as Start does. */
    private void openMyLesson(String subjectId) {
        MyLessons.open(this, subjectId, () -> {
            for (Lessons.Subject s : Lessons.SUBJECTS) {
                if (!s.id.equals(subjectId)) continue;
                setUpSync(false);
                if (Focus.auto(this)) Focus.start(this, s.name, Focus.length(this));
                if (Lessons.lastDay(this, s) != java.time.LocalDate.now().toEpochDay()) Lessons.markStarted(this, s);   // once a day is enough
                refresh();
            }
        });
    }

    /** Opens Claude with the request typed in; he taps send and Claude starts the lesson task. */
    private void startLesson(Lessons.Subject s) {
        setUpSync(false);
        if (Focus.auto(this)) Focus.start(this, s.name, Focus.length(this));
        String msg = Lessons.message(this, s);
        Lessons.markStarted(this, s);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, msg).setPackage("com.anthropic.claude")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(send);
            Toast.makeText(this, "Tap send in Claude to start your " + s.name + " lesson.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            // Claude didn't take a shared message: copy it, open Claude, and say to paste.
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("lesson", msg));
            if (!HomeStore.launch(this, "com.anthropic.claude")) openLink("https://claude.ai/new");
            Toast.makeText(this, "Request copied. In Claude, start a new chat, paste and send.", Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    // ------------------------------------------------------------------ study sync (Google Calendar)

    private static final int REQ_CALENDAR = 41;
    private boolean syncAsked;

    private void syncInBackground() {
        if (!StudySync.allowed(this)) return;
        new Thread(() -> {
            boolean assignments = Assignments.refresh(this);
            if (StudySync.refresh(this) | assignments) runOnUiThread(this::refresh);
        }).start();
    }

    /** Asks for calendar access, then which Google account, once. explicit = from the settings menu. */
    private void setUpSync(boolean explicit) {
        if (!explicit && (syncAsked || hp().getBoolean("sync_declined", false))) { if (StudySync.allowed(this) && !StudySync.ready(this)) chooseSyncAccount(); return; }
        syncAsked = true;
        if (!StudySync.allowed(this)) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Keep study in step")
                    .setMessage("To share your lesson pace and meeting ticks between your phone and tablet, Lewis George "
                            + "adds small entries to your Google Calendar (\u201cStudy: BHI\u201d, \u201cPrepared: \u2026\u201d). "
                            + "Both devices read them back.\n\nAllow calendar access on the next screen.")
                    .setPositiveButton("Continue", (d, w) -> requestPermissions(new String[]{
                            android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR}, REQ_CALENDAR))
                    .setNegativeButton("Not now", (d, w) -> hp().edit().putBoolean("sync_declined", true).apply())
                    .show();
            return;
        }
        if (explicit || !StudySync.ready(this)) chooseSyncAccount();
    }

    private void chooseSyncAccount() {
        List<String> accs = StudySync.googleAccounts(this);
        if (accs.isEmpty()) {
            Toast.makeText(this, "No Google account calendar found on this device.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = accs.toArray(new String[0]);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Which Google account? Pick the same one on your phone and tablet.")
                .setItems(names, (d, w) -> {
                    StudySync.setAccount(this, names[w]);
                    hp().edit().remove("sync_declined").apply();
                    Toast.makeText(this, "Study sync is on: " + names[w], Toast.LENGTH_SHORT).show();
                    syncInBackground();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_CALENDAR) return;
        if (StudySync.allowed(this)) {
            hp().edit().remove("sync_declined").apply();
            if (!StudySync.ready(this)) chooseSyncAccount();
            else { Toast.makeText(this, "Study sync is on: " + StudySync.account(this), Toast.LENGTH_SHORT).show(); syncInBackground(); }
        } else {
            hp().edit().putBoolean("sync_declined", true).apply();
        }
    }

    // ------------------------------------------------------------------ screen 3: the next meetings

    private static final class LocalDateTimeHolder {
        final String kind, label; final java.time.LocalDateTime at;
        LocalDateTimeHolder(String kind, String label, java.time.LocalDateTime at) { this.kind = kind; this.label = label; this.at = at; }
    }

    private LocalDateTimeHolder nextMeeting() {
        java.time.LocalDateTime mid = Meetings.next(this, Meetings.MIDWEEK), wk = Meetings.next(this, Meetings.WEEKEND);
        return mid.isBefore(wk) ? new LocalDateTimeHolder(Meetings.MIDWEEK, "Midweek meeting", mid)
                : new LocalDateTimeHolder(Meetings.WEEKEND, "Watchtower study", wk);
    }

    private final java.util.Set<String> fetching = new java.util.HashSet<>();

    private View buildMeetingsPage() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(18), dp(20), dp(18), dp(24));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        outer.addView(col, new LinearLayout.LayoutParams(-1, -2));
        outer.addView(new BibleView(this), new LinearLayout.LayoutParams(-1, -2));   // Bible reading, under the meetings
        fillMeetings(col);
        Runnable tick = new Runnable() {
            @Override public void run() { fillMeetings(col); handler.postDelayed(this, 60_000); }
        };
        col.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { handler.postDelayed(tick, 60_000); }
            @Override public void onViewDetachedFromWindow(View v) { handler.removeCallbacks(tick); }
        });
        return pageScroll(outer);
    }

    private void fillMeetings(LinearLayout col) {
        col.removeAllViews();
        TextView title = tv("Meetings", 32, Deco.display(this), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        shadow(title);
        title.setOnLongClickListener(v -> { meetingTimes(); return true; });
        col.addView(title, new LinearLayout.LayoutParams(-1, -2));
        View headline = assignmentHeadline();
        if (headline != null) col.addView(headline, lp(0));
        LocalDateTimeHolder first = nextMeeting();
        String otherKind = first.kind.equals(Meetings.MIDWEEK) ? Meetings.WEEKEND : Meetings.MIDWEEK;
        LocalDateTimeHolder second = new LocalDateTimeHolder(otherKind,
                otherKind.equals(Meetings.MIDWEEK) ? "Midweek meeting" : "Watchtower study", Meetings.next(this, otherKind));
        col.addView(meetingCard(first, true, col), lp(0));
        col.addView(meetingCard(second, false, col), lp(14));
        TextView hint = tv("Material from wol.jw.org \u00b7 press and hold \u201cMeetings\u201d to change the times", 12,
                Deco.text(this), Color.argb(170, 243, 221, 164));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(14), 0, 0);
        shadow(hint);
        col.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    }

    /** The next assignment in large letters above the meetings, then the ones after it. Null while the calendar is being read. */
    private View assignmentHeadline() {
        boolean allowed = StudySync.allowed(this);
        if (allowed && !Assignments.loaded()) return null;
        List<Assignments.Item> list = allowed ? Assignments.upcoming() : new java.util.ArrayList<>();
        LinearLayout c = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(14), 0, 0);
        if (list.isEmpty()) {
            c.addView(tv("YOUR ASSIGNMENTS", 13, Deco.text(this), Deco.GOLD_LIGHT));
            c.addView(tv(allowed ? "None in your calendar yet. In NW Publisher, open an assignment, tap Add to Calendar and save it to \u201c"
                            + Assignments.CALENDAR + "\u201d."
                    : "Allow calendar access to see your assignments here.", 15, Deco.text(this), CREAM));
            if (!allowed) row.addView(chip("Allow", v -> setUpSync(true)), new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            Assignments.Item a = list.get(0);
            int amber = Color.rgb(240, 170, 80);
            boolean near = a.daysLeft() <= 7;
            c.setBackground(Ui.box(this, Color.argb(215, 30, 18, 10), near ? amber : Deco.GOLD, 18));
            c.addView(tv("YOUR NEXT ASSIGNMENT", 13, Deco.text(this), Deco.GOLD_LIGHT));
            TextView what = tv(a.title, 28, Deco.display(this), Deco.GOLD);
            what.setPadding(0, dp(6), 0, dp(4));
            c.addView(what);
            c.addView(tv(a.when(), 17, Deco.text(this), CREAM));
            c.addView(tv(a.soon(), 17, Deco.text(this), near ? amber : Deco.GOLD_LIGHT));
            if (!a.note.isEmpty()) {
                TextView n = tv(a.note, 15, Deco.text(this), CREAM);
                n.setPadding(0, dp(6), 0, 0);
                c.addView(n);
            }
            for (int i = 1; i < list.size() && i <= 3; i++) {
                Assignments.Item b = list.get(i);
                if (i == 1) {
                    TextView then = tv("AFTER THAT", 12, Deco.text(this), Deco.GOLD_LIGHT);
                    then.setPadding(0, dp(12), 0, 0);
                    c.addView(then);
                }
                c.addView(tv(b.title + " \u00b7 " + b.when(), 15, Deco.text(this), CREAM));
            }
            row.addView(chip("Open in calendar", v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(
                            android.provider.CalendarContract.Events.CONTENT_URI, a.id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) { Toast.makeText(this, "No calendar app could open it.", Toast.LENGTH_SHORT).show(); }
            }), new LinearLayout.LayoutParams(0, -2, 1f));
        }
        row.addView(chip("NW Publisher", v -> {
            if (!HomeStore.launch(this, Assignments.NW_PUBLISHER)) Toast.makeText(this, "NW Publisher isn't installed.", Toast.LENGTH_SHORT).show();
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(row);
        return c;
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.setMargins(0, dp(top == 0 ? 14 : top), 0, 0);
        return l;
    }

    private View meetingCard(LocalDateTimeHolder m, boolean big, LinearLayout col) {
        boolean midweek = m.kind.equals(Meetings.MIDWEEK);
        boolean done = Meetings.prepared(this, m.kind, m.at);
        long hoursLeft = java.time.Duration.between(java.time.LocalDateTime.now(), m.at).toHours();
        int alert = done ? Color.rgb(140, 200, 150) : hoursLeft < 24 ? Color.rgb(240, 170, 80) : Deco.GOLD_LIGHT;

        LinearLayout c = card();
        if (!done && hoursLeft < 24) c.setBackground(Ui.box(this, Color.argb(200, 30, 18, 10), Color.rgb(240, 170, 80), 18));
        c.addView(tv(midweek ? "OUR CHRISTIAN LIFE AND MINISTRY" : "WATCHTOWER STUDY", 13, Deco.text(this), Deco.GOLD_LIGHT));
        String when = m.at.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM, h:mma", java.util.Locale.UK))
                .replace("AM", "am").replace("PM", "pm");
        c.addView(tv(when, big ? 17 : 15, Deco.text(this), CREAM));
        TextView count = tv(Meetings.countdown(m.at), big ? 40 : 26, Deco.slender(this), CREAM);
        count.setPadding(0, dp(4), 0, dp(2));
        c.addView(count);
        String flag = done ? "Prepared \u2713"
                : (hoursLeft < 24 ? "Study it today \u2014 " : "Study it by ") + m.at.format(java.time.format.DateTimeFormatter.ofPattern("EEEE h:mma", java.util.Locale.UK)).replace("AM", "am").replace("PM", "pm");
        c.addView(tv(flag, 16, Deco.text(this), alert));

        Meetings.Week w = Meetings.cached(this, m.at.toLocalDate());
        if (w == null || Meetings.stale(this, m.at.toLocalDate())) loadWeek(m.at.toLocalDate(), col);
        View rule = new View(this);
        rule.setBackgroundColor(Color.argb(90, 212, 175, 95));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, dp(1));
        rl.setMargins(0, dp(12), 0, dp(10));
        c.addView(rule, rl);
        String link = "";
        if (w == null) {
            c.addView(tv("Fetching this week's material\u2026", 15, Deco.text(this), Deco.GOLD_LIGHT));
        } else if (midweek) {
            link = w.workbookUrl;
            int shown = 0;
            for (String[] row : w.outline) {
                boolean h1 = row[0].equals("1"), h2 = row[0].equals("2");
                if (!big && !h1 && !h2) continue;         // smaller card: week, reading and sections only
                if (shown++ > 18) break;
                TextView t = tv(row[1], h1 ? 18 : h2 ? 15 : 15, Deco.text(this), h1 || h2 ? Deco.GOLD : CREAM);
                t.setPadding(h1 || h2 ? 0 : dp(10), dp(h2 ? 8 : 2), 0, 0);
                c.addView(t);
            }
            if (w.outline.isEmpty()) c.addView(tv(w.workbookTitle.isEmpty() ? "Couldn't read this week's workbook." : w.workbookTitle, 15, Deco.text(this), CREAM));
        } else {
            link = w.articleUrl;
            c.addView(tv(w.articleTitle.isEmpty() ? "Couldn't read this week's article." : w.articleTitle, big ? 24 : 19, Deco.display(this), CREAM));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(14), 0, 0);
        final String url = link;
        row.addView(chip("Read it", v -> { if (!url.isEmpty()) openLink(url); }), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(chip("JW Library", v -> {
            if (!HomeStore.launch(this, "org.jw.jwlibrary.mobile")) Toast.makeText(this, "JW Library isn't installed.", Toast.LENGTH_SHORT).show();
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(chip(done ? "Undo" : "Prepared", v -> { setUpSync(false); Meetings.setPrepared(this, m.kind, m.at, !done); fillMeetings(col); }),
                new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(row);
        return c;
    }

    private TextView chip(String text, View.OnClickListener l) {
        TextView t = tv(text, 15, Deco.text(this), CREAM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(12), dp(6), dp(12));
        t.setBackground(Ui.box(this, Color.argb(60, 212, 175, 95), Color.argb(160, 212, 175, 95), 14));
        t.setOnClickListener(l);
        return t;
    }

    private void loadWeek(java.time.LocalDate d, LinearLayout col) {
        String k = d.toString();
        if (!fetching.add(k)) return;
        new Thread(() -> {
            try { Meetings.fetch(this, d); } catch (Exception ignored) {}
            runOnUiThread(() -> { fetching.remove(k); if (Meetings.cached(this, d) != null) fillMeetings(col); });
        }).start();
    }

    private void meetingTimes() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        TextView how = new TextView(this);
        how.setText("Day and time, like \u201cThu 19:25\u201d or \u201cSunday 10:00am\u201d.");
        box.addView(how);
        EditText mid = new EditText(this);
        mid.setText(Meetings.timeText(this, Meetings.MIDWEEK));
        mid.setHint("Midweek meeting");
        box.addView(mid);
        EditText wk = new EditText(this);
        wk.setText(Meetings.timeText(this, Meetings.WEEKEND));
        wk.setHint("Weekend meeting");
        box.addView(wk);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Meeting times")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    boolean ok = Meetings.setTimeText(this, Meetings.MIDWEEK, mid.getText().toString())
                            & Meetings.setTimeText(this, Meetings.WEEKEND, wk.getText().toString());
                    if (!ok) Toast.makeText(this, "One of those times couldn't be read. Try \u201cThu 19:25\u201d.", Toast.LENGTH_LONG).show();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ "I want to…" and the intention thread

    /** "You were going to: …" — shown when you come back home with something unfinished. */
    private View threadBar() {
        String[] held = Want.held(this);
        if (held == null) return null;
        String text = held[0], pkg = held[1];
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(6), dp(6), dp(6));
        bar.setBackground(Ui.box(this, Color.argb(190, 16, 13, 20), Deco.GOLD, 16));
        TextView t = new TextView(this);
        t.setText("You were going to: " + text);
        t.setTextSize(15f);
        t.setTypeface(Deco.text(this));
        t.setTextColor(Deco.GOLD_LIGHT);
        t.setMaxLines(2);
        t.setPadding(0, dp(8), dp(8), dp(8));
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        bar.setOnClickListener(v -> { if (!pkg.isEmpty()) open(pkg); });
        TextView ok = new TextView(this);
        ok.setText("Done");
        ok.setTextSize(15f);
        ok.setTypeface(Deco.text(this));
        ok.setTextColor(Color.rgb(255, 246, 225));
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(dp(16), dp(10), dp(16), dp(10));
        ok.setBackground(Ui.box(this, Color.argb(60, 212, 175, 95), 0, 14));
        ok.setContentDescription("Done, clear this");
        ok.setOnClickListener(v -> { Want.done(this); refresh(); });
        bar.addView(ok, new LinearLayout.LayoutParams(-2, -2));
        bar.setContentDescription("You were going to: " + text + ". Tap to go back to it.");
        return bar;
    }

    private AlertDialog wantDialog;

    /** The jobs, big and few. Typing searches jobs, names and anchor colours ("the green one"). */
    private void openWant() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), 0);
        EditText q = new EditText(this);
        q.setHint("Or type it: pay the bill, music, the green one");
        q.setSingleLine(true);
        q.setTextSize(17f);
        root.addView(q, new LinearLayout.LayoutParams(-1, -2));
        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sc.addView(list);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(420));
        root.addView(sc, sl);
        showJobs(list);
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            @Override public void onTextChanged(CharSequence a, int b, int c, int d) {}
            @Override public void afterTextChanged(Editable e) {
                String text = e.toString().trim();
                if (text.isEmpty()) showJobs(list);
                else showApps(list, null, Want.search(HomeActivity.this, text, allPkgs), capFirst(text));
            }
        });
        wantDialog = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("I want to\u2026")
                .setView(root)
                .setNegativeButton("Close", null)
                .show();
    }

    private static String capFirst(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private void showJobs(LinearLayout list) {
        list.removeAllViews();
        for (Want.Job j : Want.jobs(this)) {
            TextView b = new TextView(this);
            b.setText(j.name);
            b.setTextSize(20f);
            b.setTypeface(Deco.text(this));
            b.setTextColor(Color.rgb(255, 246, 225));
            b.setGravity(Gravity.CENTER_VERTICAL);
            b.setPadding(dp(18), 0, dp(18), 0);
            b.setMinHeight(dp(58));
            b.setBackground(Ui.box(this, Color.argb(40, 212, 175, 95), Color.argb(120, 212, 175, 95), 14));
            b.setOnClickListener(v -> showApps(list, j, Want.apps(this, j), null));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(10), 0, 0);
            list.addView(b, lp);
        }
        TextView all = new TextView(this);
        all.setText("All apps, A to Z");
        all.setTextSize(17f);
        all.setTypeface(Deco.text(this));
        all.setTextColor(Deco.GOLD_LIGHT);
        all.setGravity(Gravity.CENTER);
        all.setPadding(0, dp(18), 0, dp(10));
        all.setOnClickListener(v -> { if (wantDialog != null) wantDialog.dismiss(); openDrawer(); });
        list.addView(all);
    }

    /** The few apps for a job (or a search). Picking one holds the intention, then opens the app. */
    private void showApps(LinearLayout list, Want.Job job, List<String> apps, String typed) {
        list.removeAllViews();
        if (job != null) {
            TextView back = new TextView(this);
            back.setText("\u2039  " + job.name);
            back.setTextSize(17f);
            back.setTypeface(Deco.text(this));
            back.setTextColor(Deco.GOLD_LIGHT);
            back.setPadding(dp(4), dp(14), dp(4), dp(6));
            back.setOnClickListener(v -> showJobs(list));
            list.addView(back);
        }
        if (apps.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("Nothing found. Try another word, or close and look in All apps.");
            none.setTextSize(16f);
            none.setPadding(dp(4), dp(16), dp(4), dp(16));
            list.addView(none);
            return;
        }
        List<String> anchors = Anchors.list(this);
        for (String pkg : apps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setMinimumHeight(dp(64));
            ImageView iv = new ImageView(this);
            int slot = Anchors.isOn(this) && !refinedAnchors() ? anchors.indexOf(pkg) : -1;
            if (slot >= 0) iv.setImageBitmap(Anchors.icon(this, pkg, slot, dp(48) * 2));
            else iv.setImageDrawable(HomeStore.icon(this, pkg));
            row.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView t = new TextView(this);
            String label = HomeStore.label(this, pkg);
            t.setText(label);
            t.setTextSize(19f);
            t.setTypeface(Deco.text(this));
            t.setTextColor(Color.rgb(255, 246, 225));
            t.setPadding(dp(16), 0, 0, 0);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> {
                String what = typed != null ? typed : job != null ? job.name + " \u00b7 " + label : label;
                Want.hold(this, what, pkg);
                if (wantDialog != null) wantDialog.dismiss();
                open(pkg);
            });
            list.addView(row);
        }
    }

    private View anchorCell(int slot, String pkg) {
        boolean has = !pkg.isEmpty() && HomeStore.installed(this, pkg);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, dp(6), 0, dp(6));
        ImageView iv = new ImageView(this);
        boolean refined = refinedAnchors();
        int s;
        if (refined) {
            // as large as the column allows, up to 112dp, with room for the soft shadow
            int col = getResources().getDisplayMetrics().widthPixels / 3;
            s = Math.min(dp(112), col - dp(14));
            iv.setImageBitmap(has ? refinedIcon(pkg, s) : refinedEmpty(s));
        } else {
            s = dp(80);
            iv.setImageBitmap(has ? Anchors.icon(this, pkg, slot, s * 2) : Anchors.empty(slot, s * 2));
        }
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        c.addView(iv, new LinearLayout.LayoutParams(s, s));
        TextView t = new TextView(this);
        String label = has ? HomeStore.label(this, pkg) : "Add";
        t.setText(label);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        if (refined) {
            // quiet, spaced lettering in cream, like a maker's mark
            t.setTextSize(13f);
            t.setTypeface(Deco.slender(this));
            t.setLetterSpacing(0.08f);
            t.setTextColor(Color.argb(235, 243, 235, 221));
            t.setPadding(dp(4), dp(2), dp(4), 0);
            t.setShadowLayer(dp(3), 0, dp(1), Color.argb(170, 0, 0, 0));
        } else {
            t.setTextSize(15f);
            t.setTypeface(Deco.text(this));
            t.setPadding(dp(4), dp(6), dp(4), 0);
            shadow(t);
        }
        if (!has) t.setAlpha(0.7f);
        c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        c.setContentDescription(has ? label + ", " + Anchors.COLOUR_NAMES[slot] + " " + Anchors.SHAPES[slot] : "Empty " + Anchors.SHAPES[slot] + ", add an app");
        c.setOnClickListener(v -> { if (has) open(pkg); else pickAnchor(slot); });
        c.setOnLongClickListener(v -> { anchorMenu(v, slot, has ? pkg : null); return true; });
        return c;
    }

    private void anchorMenu(View anchor, int slot, String pkg) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, pkg == null ? "Choose an app for this " + Anchors.SHAPES[slot] : "Swap for another app");
        if (pkg != null) {
            m.getMenu().add(0, 2, 0, "Take off home");
            m.getMenu().add(0, 3, 0, "App info");
        }
        m.getMenu().add(0, 4, 0, "Home settings");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: pickAnchor(slot); break;
                case 2: Anchors.clear(this, slot); refresh(); break;
                case 3:
                    try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }
                    catch (Exception ignored) {}
                    break;
                case 4: settings(); break;
            }
            return true;
        });
        m.show();
    }

    /** Pick any app for an anchor slot (A to Z). */
    private void pickAnchor(int slot) {
        List<String> apps = new ArrayList<>();
        for (String p : allPkgs) if (!HomeStore.special(p) || HomeStore.BHI.equals(p)) apps.add(p);
        String[] names = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) names[i] = HomeStore.label(this, apps.get(i));
        new AlertDialog.Builder(this)
                .setTitle("Which app for the " + Anchors.COLOUR_NAMES[slot] + " " + Anchors.SHAPES[slot] + "?")
                .setItems(names, (d, w) -> { Anchors.set(this, slot, apps.get(w)); refresh(); })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ cells

    private View cell(String item, String where, boolean withLabel) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(HomeStore.isFolder(item) ? folderIcon(HomeStore.folderId(item)) : HomeStore.icon(this, item));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int s = dp(56);
        c.addView(iv, new LinearLayout.LayoutParams(s, s));
        String label = HomeStore.label(this, item);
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
        c.setOnClickListener(v -> {
            if (HomeStore.isFolder(item)) openFolder(HomeStore.folderId(item));
            else open(item);
        });
        c.setOnLongClickListener(v -> { startDrag(c, iv, item, where, -1, -1, null); return true; });
        return c;
    }

    /** A folder: dark glass disc, gold ring, up to four little icons. */
    private Drawable folderIcon(String id) {
        int s = dp(56) * 2;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(200, 16, 13, 20));
        float r = s / 2f - 2;
        cv.drawCircle(s / 2f, s / 2f, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.035f);
        p.setShader(Deco.goldShader(0, 0, s, s));
        cv.drawCircle(s / 2f, s / 2f, r - s * 0.02f, p);
        List<String> apps = HomeStore.folderApps(this, id);
        float t = s * 0.27f, gap = s * 0.05f, x0 = s / 2f - t - gap / 2f;
        for (int i = 0; i < Math.min(4, apps.size()); i++) {
            Drawable d = HomeStore.icon(this, apps.get(i));
            int x = Math.round(x0 + (i % 2) * (t + gap)), y = Math.round(x0 + (i / 2) * (t + gap));
            d.setBounds(x, y, Math.round(x + t), Math.round(y + t));
            d.draw(cv);
        }
        return new BitmapDrawable(getResources(), b);
    }

    private void open(String pkg) {
        if (Focus.active(this) && !Focus.allowed(pkg)) {
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("You're focusing on " + Focus.label(this))
                    .setMessage(Focus.minutesLeft(this) + " minutes to go. Open " + HomeStore.label(this, pkg) + " anyway?")
                    .setPositiveButton("Stay focused", null)
                    .setNegativeButton("Open anyway", (d, w) -> launchNow(pkg))
                    .show();
            return;
        }
        launchNow(pkg);
    }

    private void launchNow(String pkg) {
        if (!HomeStore.launch(this, pkg)) Toast.makeText(this, "That app can't be opened.", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ folders

    private String openFolderId;
    private LinearLayout folderCard;

    private View buildFolderOverlay() {
        folderOverlay = new FrameLayout(this);
        folderOverlay.setBackgroundColor(Color.argb(150, 0, 0, 0));
        folderOverlay.setVisibility(View.GONE);
        folderOverlay.setOnClickListener(v -> closeFolder());
        folderOverlay.setOnDragListener((v, e) -> {
            if (dragging == null || folderOverlay.getVisibility() != View.VISIBLE) return false;
            if (e.getAction() == DragEvent.ACTION_DRAG_STARTED) return true;
            if (e.getAction() == DragEvent.ACTION_DRAG_LOCATION) {
                if (Float.isNaN(overlayDragX)) { overlayDragX = e.getX(); overlayDragY = e.getY(); }
                else if (Math.hypot(e.getX() - overlayDragX, e.getY() - overlayDragY) > dp(28)) {
                    dragging.moved = true;
                    closeFolder();
                }
            }
            return true;
        });
        folderCard = new LinearLayout(this);
        folderCard.setOrientation(LinearLayout.VERTICAL);
        folderCard.setPadding(dp(18), dp(16), dp(18), dp(18));
        folderCard.setBackground(Deco.dock(this));
        folderCard.setClickable(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        lp.setMargins(dp(22), 0, dp(22), 0);
        folderOverlay.addView(folderCard, lp);
        return folderOverlay;
    }

    private void openFolder(String id) {
        openFolderId = id;
        folderCard.removeAllViews();
        TextView name = new TextView(this);
        name.setText(HomeStore.folderName(this, id));
        name.setTextSize(22);
        name.setTypeface(Deco.display(this));
        name.setTextColor(Deco.GOLD);
        name.setGravity(Gravity.CENTER);
        name.setMinHeight(dp(44));
        name.setOnClickListener(v -> renameFolder(id));
        folderCard.addView(name);
        TextView hint = new TextView(this);
        hint.setText("Tap the name to rename. Drag an app out to take it out.");
        hint.setTextSize(12.5f);
        hint.setTypeface(Deco.text(this));
        hint.setTextColor(Color.argb(170, 243, 221, 164));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, dp(10));
        folderCard.addView(hint);

        List<String> apps = HomeStore.folderApps(this, id);
        LinearLayout row = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(this);
                row.setWeightSum(COLS);
                folderCard.addView(row, new LinearLayout.LayoutParams(-1, dp(100)));
            }
            String pkg = apps.get(i);
            View c = cell(pkg, "folder", true);
            c.setOnClickListener(v -> { closeFolder(); open(pkg); });
            c.setOnLongClickListener(v -> {
                startDrag(c, (ImageView) ((ViewGroup) c).getChildAt(0), pkg, "folder", -1, -1, id);
                return true;
            });
            row.addView(c, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        folderOverlay.setAlpha(0f);
        folderOverlay.setVisibility(View.VISIBLE);
        folderOverlay.animate().alpha(1f).setDuration(150).start();
    }

    private void closeFolder() {
        if (folderOverlay.getVisibility() != View.VISIBLE) return;
        folderOverlay.setVisibility(View.GONE);
        openFolderId = null;
    }

    private void renameFolder(String id) {
        EditText in = Ui.input(this, "Folder name");
        in.setText(HomeStore.folderName(this, id));
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in);
        new AlertDialog.Builder(this)
                .setTitle("Name this folder")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    HomeStore.setFolderName(this, id, in.getText().toString());
                    refresh();
                    if (openFolderId != null) openFolder(id);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ the pager

    /** Holds the home pages side by side; swipe to move between them. */
    final class Pager extends FrameLayout {
        final List<View> pages = new ArrayList<>();
        int current, realPages = 1;
        private float downX, downY, offset;
        private boolean dragging2;
        private VelocityTracker vt;
        private final int slop;

        Pager(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        void setPages(List<View> views, int real) {
            removeAllViews();
            pages.clear();
            pages.addAll(views);
            realPages = real;
            for (View v : views) addView(v, new LayoutParams(-1, -1));
            current = Math.min(current, real - 1);
            offset = 0;
            position(false);
        }

        /** Highest page reachable: the spare blank page only while dragging an app. */
        int maxPage() { return dragging != null ? pages.size() - 1 : realPages - 1; }

        void go(int page, boolean animate) {
            current = Math.max(0, Math.min(page, maxPage()));
            offset = 0;
            position(animate);
            drawDots();
        }

        private void position(boolean animate) {
            float w = getWidth();
            for (int i = 0; i < pages.size(); i++) {
                // dir +1 (finger right = next): the next page waits on the LEFT
                float x = -dir() * (i - current) * w + offset;
                View v = pages.get(i);
                if (animate) v.animate().translationX(x).setDuration(220).start();
                else { v.animate().cancel(); v.setTranslationX(x); }
            }
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); position(false); }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                // On a page that scrolls (Meetings, Bible reading, subjects), swipe up for all apps only
                // works once you're at the bottom, and only from the lower part of the screen.
                View page = current >= 0 && current < pages.size() ? pages.get(current) : null;
                boolean scrolls = page != null && (canScroll(page, 1) || canScroll(page, -1));
                blockDrawerSwipe = scrolls && (canScroll(page, 1) || e.getY() < getHeight() * 0.6f);
            }
            swipe.onTouchEvent(e);
            return super.dispatchTouchEvent(e);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX(); downY = e.getY(); dragging2 = false;
                    if (vt != null) vt.recycle();
                    vt = VelocityTracker.obtain();
                    vt.addMovement(e);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getX() - downX, dy = e.getY() - downY;
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) { dragging2 = true; downX = e.getX(); return true; }
                    return false;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: return true;
                case MotionEvent.ACTION_MOVE:
                    if (!dragging2) return true;
                    offset = e.getX() - downX;
                    // resist at the ends
                    int target = current + dir() * (offset > 0 ? 1 : -1);
                    if (target < 0 || target > maxPage()) offset *= 0.3f;
                    position(false);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    vt.computeCurrentVelocity(1000);
                    float v = vt.getXVelocity();
                    int next = current;
                    if (Math.abs(offset) > getWidth() / 4f || Math.abs(v) > 900) {
                        float sign = Math.abs(offset) > dp(10) ? Math.signum(offset) : Math.signum(v);
                        next = current + (sign > 0 ? dir() : -dir());
                    }
                    dragging2 = false;
                    go(next, true);
                    return true;
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ the grid

    /**
     * One page's grid. The spaces stretch to fill the page right down to the
     * bottom row; while you drag, every space shows its outline and the one
     * under your finger lights up.
     */
    final class GridArea extends ViewGroup {
        final int page;
        int rows = 1, hover = -1;
        boolean outlines;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Runnable edgeFlip;
        private int edgeSide;

        GridArea(Context c, int page) {
            super(c);
            this.page = page;
            setWillNotDraw(false);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(1));
            line.setColor(Color.argb(110, 243, 221, 164));
            line.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(5), dp(4)}, 0));
            fill.setColor(Color.argb(70, 212, 175, 95));
            setPadding(dp(6), dp(4), dp(6), dp(4));
            setOnLongClickListener(v -> { settings(); return true; });
            setOnDragListener(this::onDrag);
        }

        int cap() { return rows * COLS; }
        float cellW() { return (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) COLS; }
        float cellH() { return (getHeight() - getPaddingTop() - getPaddingBottom()) / (float) rows; }

        int indexAt(float x, float y) {
            int col = (int) ((x - getPaddingLeft()) / cellW()), row = (int) ((y - getPaddingTop()) / cellH());
            col = Math.max(0, Math.min(COLS - 1, col));
            row = Math.max(0, Math.min(rows - 1, row));
            return row * COLS + col;
        }

        RectF cellRect(int i) {
            float l = getPaddingLeft() + (i % COLS) * cellW(), t = getPaddingTop() + (i / COLS) * cellH();
            return new RectF(l, t, l + cellW(), t + cellH());
        }

        @Override
        protected void onMeasure(int w, int h) {
            int W = MeasureSpec.getSize(w), H = MeasureSpec.getSize(h);
            setMeasuredDimension(W, H);
            int usable = H - getPaddingTop() - getPaddingBottom();
            rows = Math.max(1, usable / dp(92));
            int cw = (int) ((W - getPaddingLeft() - getPaddingRight()) / (float) COLS), ch = usable / rows;
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY));
            if (H > 0) onCapacity(page, cap());
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View c = getChildAt(i);
                int idx = (Integer) c.getTag();
                if (idx >= cap()) { c.layout(0, 0, 0, 0); continue; }
                RectF rc = cellRect(idx);
                c.layout(Math.round(rc.left), Math.round(rc.top), Math.round(rc.left) + c.getMeasuredWidth(), Math.round(rc.top) + c.getMeasuredHeight());
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            if (!outlines) return;
            float in = dp(5), rad = dp(16);
            for (int i = 0; i < cap(); i++) {
                RectF r = cellRect(i);
                r.inset(in, in);
                if (i == hover) c.drawRoundRect(r, rad, rad, fill);
                c.drawRoundRect(r, rad, rad, line);
            }
        }

        private void cancelEdge() { if (edgeFlip != null) handler.removeCallbacks(edgeFlip); edgeFlip = null; edgeSide = 0; }

        private boolean onDrag(View v, DragEvent e) {
            if (dragging == null) return false;
            switch (e.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    outlines = true; invalidate();
                    return true;
                case DragEvent.ACTION_DRAG_LOCATION: {
                    int i = indexAt(e.getX(), e.getY());
                    if (i != hover) { hover = i; invalidate(); }
                    if (!(dragging.from.equals("home") && dragging.page == page && dragging.idx == i)) dragging.moved = true;
                    // hold near an edge to move to the page on that side
                    int side = e.getX() < dp(28) ? -1 : e.getX() > getWidth() - dp(28) ? 1 : 0;
                    if (side != edgeSide) {
                        cancelEdge();
                        if (side != 0) {
                            edgeSide = side;
                            edgeFlip = () -> {
                                // the page on the left is "next" when dir() = +1
                                int target = pager.current + (side < 0 ? dir() : -dir());
                                if (target >= 0 && target <= pager.maxPage()) { pager.go(target, true); dragging.moved = true; }
                                edgeFlip = null; edgeSide = 0;
                            };
                            handler.postDelayed(edgeFlip, 550);
                        }
                    }
                    return true;
                }
                case DragEvent.ACTION_DRAG_EXITED:
                    hover = -1; invalidate(); cancelEdge();
                    return true;
                case DragEvent.ACTION_DROP: {
                    cancelEdge();
                    int i = indexAt(e.getX(), e.getY());
                    hover = -1;
                    if (dragging.from.equals("home") && dragging.page == page && dragging.idx == i) return true; // let go where it started
                    dragging.dropped = true;
                    dropOnHome(page, i);
                    return true;
                }
                case DragEvent.ACTION_DRAG_ENDED:
                    cancelEdge();
                    outlines = false; hover = -1; invalidate();
                    return true;
            }
            return true;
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
                case DragEvent.ACTION_DRAG_STARTED: return true;
                case DragEvent.ACTION_DRAG_ENTERED:
                    dragging.moved = true;
                    removeBar.setBackgroundColor(Color.argb(230, 150, 40, 30));
                    return true;
                case DragEvent.ACTION_DRAG_EXITED:
                    removeBar.setBackgroundColor(Color.argb(200, 16, 13, 20));
                    return true;
                case DragEvent.ACTION_DROP:
                    dragging.dropped = true;
                    takeOut(dragging);
                    if (HomeStore.isFolder(dragging.item) && dragging.from.equals("home"))
                        HomeStore.deleteFolder(this, HomeStore.folderId(dragging.item));
                    return true;
            }
            return true;
        });
        return removeBar;
    }

    private void startDrag(View cellView, ImageView icon, String item, String from, int page, int idx, String folder) {
        DragInfo d = new DragInfo(item, from, cellView);
        d.page = page; d.idx = idx; d.folder = folder;
        dragging = d;
        overlayDragX = Float.NaN;
        cellView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        android.content.ClipData data = android.content.ClipData.newPlainText("app", item);
        boolean ok = cellView.startDragAndDrop(data, new View.DragShadowBuilder(icon), null, 0);
        if (!ok) { dragging = null; menu(cellView, item, from); return; }
        if (!from.equals("drawer")) {
            removeBar.setBackgroundColor(Color.argb(200, 16, 13, 20));
            removeBar.setVisibility(View.VISIBLE);
            if (!from.equals("folder")) cellView.setAlpha(0.3f);
        }
    }

    /** The root sees every drag end: tidy up, or show the menu after a press-and-hold. */
    private boolean onRootDrag(View v, DragEvent e) {
        if (dragging == null) return false;
        if (e.getAction() == DragEvent.ACTION_DRAG_ENDED) {
            DragInfo d = dragging;
            dragging = null;
            removeBar.setVisibility(View.GONE);
            d.source.setAlpha(1f);
            if (!d.dropped && !d.moved && d.source.isAttachedToWindow()) {
                v.post(() -> menu(d.source, d.item, d.from));
            } else {
                v.post(this::refresh);
            }
        }
        return true;
    }

    /** Takes the dragged thing out of wherever it came from (without deleting a folder it lands in). */
    private void takeOut(DragInfo d) {
        switch (d.from) {
            case "home": {
                List<String> sl = HomeStore.slots(this, d.page);
                if (d.idx < sl.size() && sl.get(d.idx).equals(d.item)) { sl.set(d.idx, ""); HomeStore.saveSlots(this, d.page, sl); }
                break;
            }
            case "dock": HomeStore.remove(this, "dock", d.item); break;
            case "folder": HomeStore.removeFromFolder(this, d.folder, d.item); break;
        }
    }

    /** Something was dropped on space `idx` of home page `page`. */
    private void dropOnHome(int page, int idx) {
        DragInfo d = dragging;
        if (page >= HomeStore.pages(this)) HomeStore.setPages(this, page + 1); // landed on the spare page
        List<String> sl = HomeStore.slots(this, page);
        String occupant = idx < sl.size() ? sl.get(idx) : "";
        if (occupant.equals(d.item)) return;

        if (occupant.isEmpty()) {
            takeOutForMove(d);
            sl = HomeStore.slots(this, page);
            HomeStore.put(sl, idx, d.item);
            HomeStore.saveSlots(this, page, sl);
            return;
        }
        boolean draggedIsFolder = HomeStore.isFolder(d.item);
        if (HomeStore.isFolder(occupant) && !draggedIsFolder) { // into an existing folder
            String id = HomeStore.folderId(occupant);
            if (id.equals(d.folder)) return;
            takeOutForMove(d);
            List<String> apps = HomeStore.folderApps(this, id);
            if (!apps.contains(d.item)) apps.add(d.item);
            HomeStore.saveFolder(this, id, apps);
            return;
        }
        if (!draggedIsFolder) { // app on app: make a folder
            takeOutForMove(d);
            sl = HomeStore.slots(this, page);
            List<String> apps = new ArrayList<>();
            apps.add(occupant);
            apps.add(d.item);
            HomeStore.put(sl, idx, HomeStore.newFolder(this, apps));
            HomeStore.saveSlots(this, page, sl);
            Toast.makeText(this, "Folder made — tap it, then tap its name to rename.", Toast.LENGTH_SHORT).show();
            return;
        }
        // a folder dropped on an app: swap them
        if (d.from.equals("home")) {
            List<String> src = HomeStore.slots(this, d.page);
            src.set(d.idx, occupant);
            HomeStore.saveSlots(this, d.page, src);
            sl = HomeStore.slots(this, page);
            HomeStore.put(sl, idx, d.item);
            HomeStore.saveSlots(this, page, sl);
        }
    }

    /** Remove from the old place before putting it somewhere new. */
    private void takeOutForMove(DragInfo d) {
        if (d.from.equals("drawer")) {
            // already on the home screen somewhere? move that one instead of adding a copy
            int[] at = HomeStore.find(this, d.item);
            if (at != null) {
                List<String> sl = HomeStore.slots(this, at[0]);
                sl.set(at[1], "");
                HomeStore.saveSlots(this, at[0], sl);
            }
            String f = HomeStore.folderOf(this, d.item);
            if (f != null) HomeStore.removeFromFolder(this, f, d.item);
            HomeStore.remove(this, "dock", d.item);
            return;
        }
        takeOut(d);
    }

    private boolean onDockCellDrag(View v, DragEvent e, String targetPkg) {
        if (dragging == null) return false;
        boolean self = targetPkg.equals(dragging.item) && dragging.from.equals("dock");
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED: return true;
            case DragEvent.ACTION_DRAG_ENTERED:
                if (!self) { dragging.moved = true; v.setBackground(Ui.box(this, Color.argb(60, 212, 175, 95), Deco.GOLD, 18)); }
                return true;
            case DragEvent.ACTION_DRAG_EXITED:
            case DragEvent.ACTION_DRAG_ENDED:
                v.setBackground(null);
                return true;
            case DragEvent.ACTION_DROP:
                v.setBackground(null);
                if (self) return true;
                dragging.dropped = true;
                dropOnDock(targetPkg);
                return true;
        }
        return true;
    }

    private boolean onDockAreaDrag(DragEvent e) {
        if (dragging == null) return false;
        switch (e.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED: return true;
            case DragEvent.ACTION_DRAG_ENTERED:
                if (!dragging.from.equals("dock")) dragging.moved = true;
                return true;
            case DragEvent.ACTION_DROP:
                dragging.dropped = true;
                dropOnDock(null);
                return true;
        }
        return true;
    }

    /** Bottom row: insert at targetPkg's place, or swap with it when the row is full. */
    private void dropOnDock(String targetPkg) {
        DragInfo d = dragging;
        if (HomeStore.isFolder(d.item)) {
            Toast.makeText(this, "Folders live on the home screen, not the bottom row.", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> dk = HomeStore.dock(this);
        if (d.from.equals("dock")) {
            int a = dk.indexOf(d.item), b = targetPkg == null ? dk.size() - 1 : dk.indexOf(targetPkg);
            if (a < 0 || b < 0) return;
            dk.remove(a);
            dk.add(b, d.item);
            HomeStore.save(this, "dock", dk);
            return;
        }
        dk.remove(d.item);
        if (dk.size() >= HomeStore.DOCK_MAX) {
            if (targetPkg == null) {
                Toast.makeText(this, "The bottom row is full — drop it onto an app there to swap.", Toast.LENGTH_LONG).show();
                return;
            }
            int ti = dk.indexOf(targetPkg);
            if (ti < 0) return;
            takeOutForMove(d);
            dk = HomeStore.dock(this);
            dk.remove(d.item);
            ti = dk.indexOf(targetPkg);
            dk.set(ti, d.item);
            HomeStore.save(this, "dock", dk);
            // the app it replaced goes where the dragged one came from (or the first free space)
            if (d.from.equals("home") && d.page >= 0) {
                List<String> sl = HomeStore.slots(this, d.page);
                HomeStore.put(sl, d.idx, targetPkg);
                HomeStore.saveSlots(this, d.page, sl);
            } else {
                HomeStore.add(this, "home", targetPkg);
            }
            return;
        }
        takeOutForMove(d);
        dk = HomeStore.dock(this);
        int at = targetPkg == null ? dk.size() : Math.max(0, dk.indexOf(targetPkg));
        dk.add(Math.min(at, dk.size()), d.item);
        HomeStore.save(this, "dock", dk);
    }

    // ------------------------------------------------------------------ menu

    private void menu(View anchor, String pkg, String where) {
        if (HomeStore.isFolder(pkg)) { folderMenu(anchor, HomeStore.folderId(pkg)); return; }
        PopupMenu m = new PopupMenu(this, anchor);
        boolean inHome = HomeStore.home(this).contains(pkg), inDock = HomeStore.dock(this).contains(pkg);
        m.getMenu().add(0, 1, 0, "Change icon");
        if (HomeStore.hasCustomIcon(this, pkg)) m.getMenu().add(0, 2, 0, "Go back to original icon");
        m.getMenu().add(0, 3, 0, "Rename");
        if (where.equals("drawer")) {
            if (!inHome) m.getMenu().add(0, 4, 0, "Add to home screen");
            if (!inDock) m.getMenu().add(0, 5, 0, "Add to bottom row");
        } else if (where.equals("folder")) {
            m.getMenu().add(0, 10, 0, "Take out of folder");
        } else {
            if (where.equals("dock")) {
                m.getMenu().add(0, 6, 0, "Move left");
                m.getMenu().add(0, 7, 0, "Move right");
            }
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
                case 10: {
                    String f = HomeStore.folderOf(this, pkg);
                    if (f != null) { HomeStore.removeFromFolder(this, f, pkg); HomeStore.add(this, "home", pkg); }
                    closeFolder();
                    break;
                }
                case 9:
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
                    break;
            }
            refresh();
            return true;
        });
        m.show();
    }

    private void folderMenu(View anchor, String id) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Open");
        m.getMenu().add(0, 2, 0, "Rename folder");
        m.getMenu().add(0, 3, 0, "Empty folder onto the home screen");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: openFolder(id); break;
                case 2: renameFolder(id); break;
                case 3: {
                    List<String> apps = HomeStore.folderApps(this, id);
                    HomeStore.remove(this, "home", "folder:" + id);
                    for (String a : apps) HomeStore.add(this, "home", a);
                    refresh();
                    break;
                }
            }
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
        if (req == EDIT || SmartThings.result(this, widgets, req, res)) refresh();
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
                if (Float.isNaN(overlayDragX)) { overlayDragX = e.getX(); overlayDragY = e.getY(); }
                else if (Math.hypot(e.getX() - overlayDragX, e.getY() - overlayDragY) > dp(28)) {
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
            pk.add(HomeStore.TIMERS);
            pk.add(HomeStore.NOTEBOOK);
            pk.add(HomeStore.FINDER);
            pk.add(HomeStore.READING);
            // Quiet Quality icons: first time, and for any app installed since.
            final int qq = QuietIcons.autoApply(this, QuietIcons.everything(this, pk));
            runOnUiThread(() -> {
                if (qq > 0) refresh();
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

    // ------------------------------------------------------------------ settings

    private void settings() {
        SharedPreferences hp = hp();
        boolean usual = hp.getBoolean("swipe_usual", false);
        boolean dial = !"digital".equals(hp.getString("clock", "dial"));
        boolean bhiLine = hp.getBoolean("bhi_line", true);
        boolean daily = DailyWallpaper.isOn(this);
        boolean anchorsOn = Anchors.isOn(this);
        String[] items = {
                anchorsOn ? "ADHD home (six anchors): on (turn off)" : "ADHD home (six anchors): off (turn on)",
                "Gold restyle all apps",
                "Remove the gold restyle",
                dial ? "Clock: switch to plain digital" : "Clock: switch to the moon-phase watch dial",
                bhiLine ? "Hide the BHI line under the clock" : "Show the BHI line under the clock",
                "Put the BHI icon back on the home screen",
                "Use Quiet Quality icons on all apps",
                "Remove Quiet Quality icons",
                "Change wallpaper",
                daily ? "Daily wallpaper: on (turn off)" : "Daily wallpaper: off (turn on)",
                "Next wallpaper now",
                "Clean Sweep (empty deleted stuff for good)",
                "App Tidy (fewer apps)",
                usual ? "Swipe: finger right for the next page" : "Swipe: finger left for the next page (the usual way)",
                "How to add a home page",
                "App Timers (daily limits for shopping apps)",
                StudySync.ready(this) ? "Study sync (phone and tablet): " + StudySync.account(this) : "Study sync (phone and tablet): set up",
                "Calm notifications (digest)",
                "Focus mode",
                "Privacy check",
                refinedAnchors() ? "Six apps: refined icons (switch to coloured shapes)" : "Six apps: coloured shapes (switch to refined icons)",
                hp.getBoolean("anchors_glass", true) ? "Six apps: see-through glass on (turn off)" : "Six apps: see-through glass off (turn on)",
                "Bible reading: clear all ticks",
                MyLessons.inClaudeApp(this) ? "My lessons: opens in the Claude app (switch to over the home screen)" : "My lessons: opens over the home screen (switch to the Claude app)"};
        new AlertDialog.Builder(this)
                .setCustomTitle(logoTitle())
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            Anchors.setOn(this, !anchorsOn);
                            if (anchorsOn) hp.edit().remove("cap_0").apply();   // let the grid measure itself again
                            refresh();
                            break;
                        case 1: goldRestyle(); break;
                        case 2: removeGold(); break;
                        case 3: hp.edit().putString("clock", dial ? "digital" : "dial").apply(); refresh(); break;
                        case 4: hp.edit().putBoolean("bhi_line", !bhiLine).apply(); refresh(); break;
                        case 5: HomeStore.add(this, "home", HomeStore.BHI); refresh(); break;
                        case 6: quietIcons(true); break;
                        case 7: quietIcons(false); break;
                        case 8:
                            DailyWallpaper.setOn(this, false);
                            try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), "Choose wallpaper")); }
                            catch (Exception ignored) {}
                            break;
                        case 9:
                            DailyWallpaper.setOn(this, !daily);
                            Toast.makeText(this, daily
                                    ? "Daily wallpaper off. Your current picture stays."
                                    : "Daily wallpaper on: a new picture each day.", Toast.LENGTH_SHORT).show();
                            break;
                        case 10:
                            DailyWallpaper.next(this);
                            Toast.makeText(this, DailyWallpaper.todayName(this), Toast.LENGTH_SHORT).show();
                            break;
                        case 11: HomeStore.launch(this, HomeStore.CLEAN); break;
                        case 12: HomeStore.launch(this, HomeStore.TIDY); break;
                        case 13: hp.edit().putBoolean("swipe_usual", !usual).apply(); refresh(); break;
                        case 14:
                            new AlertDialog.Builder(this)
                                    .setTitle("Adding a home page")
                                    .setMessage("Press and hold an app, drag it to the edge of the screen and hold it there for a moment. A new blank page slides in — drop the app on it.\n\nA page disappears by itself once it's empty.")
                                    .setPositiveButton("OK", null)
                                    .show();
                            break;
                        case 15: HomeStore.launch(this, HomeStore.TIMERS); break;
                        case 16: setUpSync(true); break;
                        case 17: startActivity(new Intent(this, DigestActivity.class)); break;
                        case 18: focusMenu(); break;
                        case 19: startActivity(new Intent(this, PrivacyActivity.class)); break;
                        case 20: hp.edit().putBoolean("anchors_refined", !refinedAnchors()).apply(); refresh(); break;
                        case 21: hp.edit().putBoolean("anchors_glass", !hp.getBoolean("anchors_glass", true)).apply(); refresh(); break;
                        case 22:
                            new AlertDialog.Builder(this)
                                    .setTitle("Start your Bible reading again?")
                                    .setMessage("This removes all " + Bible.doneCount(this) + " ticks, so every chapter shows as unread. It can't be undone.")
                                    .setPositiveButton("Clear all ticks", (d2, w2) -> { Bible.clearAll(this); refresh(); })
                                    .setNegativeButton("Keep them", null)
                                    .show();
                            break;
                        case 23: MyLessons.setInClaudeApp(this, !MyLessons.inClaudeApp(this)); break;
                    }
                })
                .show();
    }

    /** Quiet Quality icon pack: put on every matching app, or take off again. */
    private void quietIcons(boolean on) {
        Toast.makeText(this, on ? "Putting on the Quiet Quality icons…" : "Taking off the Quiet Quality icons…", Toast.LENGTH_SHORT).show();
        List<String> apps = new ArrayList<>(allPkgs);
        new Thread(() -> {
            int n = on ? QuietIcons.apply(this, QuietIcons.everything(this, apps), false) : QuietIcons.remove(this);
            runOnUiThread(() -> {
                refresh();
                Toast.makeText(this, on ? n + " apps now have Quiet Quality icons."
                        : "Quiet Quality icons removed from " + n + " apps.", Toast.LENGTH_LONG).show();
            });
        }).start();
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
    /** The Lewis George logo as the header of the home settings list. */
    private View logoTitle() {
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageResource(R.drawable.logo_lewis_george);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        iv.setBackgroundColor(0xFFFDFDFC);
        int p = Ui.dp(this, 8);
        iv.setPadding(p, p, p, p);
        iv.setContentDescription("Lewis George");
        iv.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1, Ui.dp(this, 150)));
        return iv;
    }
    // ------------------------------------------------------------------ refined anchors

    private boolean refinedAnchors() { return hp().getBoolean("anchors_refined", true); }

    /** The app's own (Quiet Quality or chosen) icon, rounded, with a soft shadow and a fine gold edge. */
    private android.graphics.Bitmap refinedIcon(String pkg, int size) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        float pad = size * 0.07f;                       // room for the shadow
        android.graphics.RectF r = new android.graphics.RectF(pad, pad * 0.6f, size - pad, size - pad * 1.4f);
        float rad = r.width() * 0.23f;

        boolean glass = hp().getBoolean("anchors_glass", true);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW);

        android.graphics.Paint sh = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        sh.setColor(Color.argb(150, 0, 0, 0));
        sh.setMaskFilter(new android.graphics.BlurMaskFilter(pad * 0.9f, android.graphics.BlurMaskFilter.Blur.NORMAL));
        android.graphics.RectF sr = new android.graphics.RectF(r);
        sr.offset(0, pad * 0.45f);
        int s0 = cv.save();
        if (glass) cv.clipOutPath(clip);          // shadow only around the edge, so the glass stays clear
        cv.drawRoundRect(sr, rad, rad, sh);
        cv.restoreToCount(s0);

        int save = cv.save();
        cv.clipPath(clip);
        android.graphics.Paint bg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        bg.setColor(glass ? Color.argb(46, 20, 16, 22) : Color.rgb(28, 24, 30));
        cv.drawRect(r, bg);
        Drawable d = HomeStore.icon(this, pkg);
        if (d != null) {
            int w = Math.max(1, (int) r.width()), h = Math.max(1, (int) r.height());
            android.graphics.Bitmap ib = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, w, h);
            d.draw(new android.graphics.Canvas(ib));
            if (glass) frost(ib);
            cv.drawBitmap(ib, r.left, r.top, null);
        }
        // gentle top light, like a polished surface
        android.graphics.Paint gl = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        gl.setShader(new android.graphics.LinearGradient(0, r.top, 0, r.top + r.height() * 0.5f,
                Color.argb(34, 255, 255, 255), Color.argb(0, 255, 255, 255), android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(r, gl);
        cv.restoreToCount(save);

        android.graphics.Paint edge = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(android.graphics.Paint.Style.STROKE);
        edge.setStrokeWidth(Math.max(1f, dp(1)));
        edge.setColor(Color.argb(120, 212, 175, 95));
        android.graphics.RectF er = new android.graphics.RectF(r);
        er.inset(edge.getStrokeWidth() / 2, edge.getStrokeWidth() / 2);
        cv.drawRoundRect(er, rad, rad, edge);
        return out;
    }

    /**
     * Frosted glass: the icon's plain background colour becomes see-through (about 40%),
     * while lettering and emblems, which differ from it, stay fully solid and sharp.
     */
    private static void frost(android.graphics.Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        // the background is whatever colour fills the corners (sampled just inside them)
        int m = Math.max(1, Math.min(w, h) / 8);
        int[] samples = {px[m * w + m], px[m * w + (w - 1 - m)], px[(h - 1 - m) * w + m], px[(h - 1 - m) * w + (w - 1 - m)],
                px[(h / 2) * w + m], px[(h / 2) * w + (w - 1 - m)]};
        int[] rs = new int[6], gs = new int[6], bs = new int[6];
        for (int i = 0; i < 6; i++) { rs[i] = Color.red(samples[i]); gs[i] = Color.green(samples[i]); bs[i] = Color.blue(samples[i]); }
        java.util.Arrays.sort(rs); java.util.Arrays.sort(gs); java.util.Arrays.sort(bs);
        int br = (rs[2] + rs[3]) / 2, bgc = (gs[2] + gs[3]) / 2, bb = (bs[2] + bs[3]) / 2;
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int a = c >>> 24;
            if (a == 0) continue;
            int dr = Color.red(c) - br, dg = Color.green(c) - bgc, db = Color.blue(c) - bb;
            double dist = Math.sqrt(dr * dr + dg * dg + db * db);
            double t = Math.max(0, Math.min(1, (dist - 16) / 48.0));   // 0 = background, 1 = detail
            double keep = 0.40 + 0.60 * t;
            int na = (int) Math.round(a * keep);
            px[i] = (na << 24) | (c & 0x00FFFFFF);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    /** An empty place: a faint gold outline with a small plus. */
    private android.graphics.Bitmap refinedEmpty(int size) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        float pad = size * 0.07f;
        android.graphics.RectF r = new android.graphics.RectF(pad, pad * 0.6f, size - pad, size - pad * 1.4f);
        float rad = r.width() * 0.23f;
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.argb(90, 16, 13, 20));
        cv.drawRoundRect(r, rad, rad, p);
        p.setStyle(android.graphics.Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        p.setColor(Color.argb(140, 212, 175, 95));
        p.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(5), dp(4)}, 0));
        cv.drawRoundRect(r, rad, rad, p);
        p.setPathEffect(null);
        p.setStrokeWidth(dp(1) * 1.5f);
        float cx = r.centerX(), cy = r.centerY(), a = r.width() * 0.12f;
        cv.drawLine(cx - a, cy, cx + a, cy, p);
        cv.drawLine(cx, cy - a, cx, cy + a, p);
        return out;
    }
}
