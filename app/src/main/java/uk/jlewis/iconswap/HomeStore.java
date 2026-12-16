package uk.jlewis.iconswap;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Process;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Remembers what's on your home screen and dock, your own icons and names. */
final class HomeStore {
    static final int DOCK_MAX = 5;
    static final String BHI = "@bhi";
    static final String CLEAN = "@clean";
    static final String TIDY = "@tidy";
    static final String TIMERS = "@timers";
    static final String NOTEBOOK = "@notebook";
    static final String FINDER = "@finder";
    static final String READING = "@reading";

    static boolean special(String pkg) { return pkg.startsWith("@"); }

    private HomeStore() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    // ---- home screen spaces: position i holds an app or "" for a gap ----
    static List<String> slots(Context c) { return slots(c, 0); }

    private static String cellsKey(int page) { return page == 0 ? "cells" : "cells_" + page; }

    static List<String> slots(Context c, int page) {
        if (page > 0) {
            String s = p(c).getString(cellsKey(page), "");
            List<String> out = new ArrayList<>();
            if (!s.isEmpty()) out.addAll(Arrays.asList(s.split(",", -1)));
            return out;
        }
        String s = p(c).getString("cells", null);
        List<String> out = new ArrayList<>();
        if (s == null) { // first run of the grid: lay the old list out in order
            out.addAll(rawList(c, "home"));
            saveSlots(c, out);
            return out;
        }
        if (!s.isEmpty()) out.addAll(Arrays.asList(s.split(",", -1)));
        return out;
    }

    static void saveSlots(Context c, List<String> slots) { saveSlots(c, 0, slots); }

    static void saveSlots(Context c, int page, List<String> slots) {
        int end = slots.size();
        while (end > 0 && slots.get(end - 1).isEmpty()) end--;
        p(c).edit().putString(cellsKey(page), String.join(",", slots.subList(0, end))).apply();
    }

    // ---- pages ----
    static int pages(Context c) { return Math.max(1, p(c).getInt("pages", 1)); }
    static void setPages(Context c, int n) { p(c).edit().putInt("pages", Math.max(1, n)).apply(); }
    static int cap(Context c, int page) { return p(c).getInt("cap_" + page, page == 0 ? 12 : 20); }
    static void setCap(Context c, int page, int cap) { p(c).edit().putInt("cap_" + page, cap).apply(); }

    /** Removes page `page`, shifting later pages down. */
    static void deletePage(Context c, int page) {
        int n = pages(c);
        if (n <= 1 || page <= 0 || page >= n) return;
        for (int i = page; i < n - 1; i++) saveSlots(c, i, slots(c, i + 1));
        p(c).edit().remove(cellsKey(n - 1)).apply();
        setPages(c, n - 1);
    }

    // ---- folders: a home space can hold "folder:<id>" ----
    static boolean isFolder(String slot) { return slot != null && slot.startsWith("folder:"); }
    static String folderId(String slot) { return slot.substring(7); }

    static List<String> folderApps(Context c, String id) {
        String s = p(c).getString("folder_" + id, "");
        List<String> out = new ArrayList<>();
        if (!s.isEmpty()) for (String x : s.split(",")) if (installed(c, x)) out.add(x);
        return out;
    }

    static void saveFolder(Context c, String id, List<String> apps) {
        p(c).edit().putString("folder_" + id, String.join(",", apps)).apply();
    }

    static String folderName(Context c, String id) { return p(c).getString("foldername_" + id, "Folder"); }
    static void setFolderName(Context c, String id, String name) {
        p(c).edit().putString("foldername_" + id, name == null || name.trim().isEmpty() ? "Folder" : name.trim()).apply();
    }

    static String newFolder(Context c, List<String> apps) {
        String id = Long.toString(System.currentTimeMillis(), 36);
        saveFolder(c, id, apps);
        return "folder:" + id;
    }

    static void deleteFolder(Context c, String id) {
        p(c).edit().remove("folder_" + id).remove("foldername_" + id).apply();
    }

    /** Where an app or folder sits on the home pages: {page, index}, or null. */
    static int[] find(Context c, String item) {
        for (int pg = 0; pg < pages(c); pg++) {
            int i = slots(c, pg).indexOf(item);
            if (i >= 0) return new int[]{pg, i};
        }
        return null;
    }

    /** The folder an app is in, or null. */
    static String folderOf(Context c, String pkg) {
        for (int pg = 0; pg < pages(c); pg++)
            for (String sl : slots(c, pg))
                if (isFolder(sl) && folderApps(c, folderId(sl)).contains(pkg)) return folderId(sl);
        return null;
    }

    static int firstEmpty(List<String> slots) {
        int i = slots.indexOf("");
        return i >= 0 ? i : slots.size();
    }

    static void put(List<String> slots, int i, String pkg) {
        while (slots.size() <= i) slots.add("");
        slots.set(i, pkg);
    }

    static List<String> list(Context c, String key) {
        if (key.equals("home")) {
            List<String> out = new ArrayList<>();
            for (int pg = 0; pg < pages(c); pg++)
                for (String x : slots(c, pg)) {
                    if (x.isEmpty()) continue;
                    if (isFolder(x)) out.addAll(folderApps(c, folderId(x)));
                    else out.add(x);
                }
            return out;
        }
        return rawList(c, key);
    }

    private static List<String> rawList(Context c, String key) {
        String s = p(c).getString(key, "");
        List<String> out = new ArrayList<>();
        if (!s.isEmpty()) out.addAll(Arrays.asList(s.split(",")));
        return out;
    }

    static void save(Context c, String key, List<String> pkgs) {
        if (key.equals("home")) { saveSlots(c, new ArrayList<>(pkgs)); return; }
        p(c).edit().putString(key, String.join(",", pkgs)).apply();
    }

    static List<String> home(Context c) { return list(c, "home"); }
    static List<String> dock(Context c) { return list(c, "dock"); }

    static boolean add(Context c, String key, String pkg) {
        if (key.equals("home")) {
            if (find(c, pkg) != null || folderOf(c, pkg) != null) return true;
            int n = pages(c);
            for (int pg = 0; pg < n; pg++) {
                List<String> sl = slots(c, pg);
                int i = firstEmpty(sl);
                if (i < cap(c, pg)) { put(sl, i, pkg); saveSlots(c, pg, sl); return true; }
            }
            List<String> sl = new ArrayList<>();
            sl.add(pkg);
            saveSlots(c, n, sl);
            setPages(c, n + 1);
            return true;
        }
        List<String> l = list(c, key);
        if (l.contains(pkg)) return true;
        if (key.equals("dock") && l.size() >= DOCK_MAX) return false;
        l.add(pkg);
        save(c, key, l);
        return true;
    }

    static void remove(Context c, String key, String pkg) {
        if (key.equals("home")) {
            int[] at = find(c, pkg);
            if (at != null) {
                List<String> sl = slots(c, at[0]);
                sl.set(at[1], "");
                saveSlots(c, at[0], sl);
                if (isFolder(pkg)) deleteFolder(c, folderId(pkg));
                return;
            }
            String f = folderOf(c, pkg);
            if (f != null) removeFromFolder(c, f, pkg);
            return;
        }
        List<String> l = list(c, key);
        l.remove(pkg);
        save(c, key, l);
    }

    static void move(Context c, String key, String pkg, int dir) {
        if (key.equals("home")) {
            List<String> sl = slots(c);
            int i = sl.indexOf(pkg), j = i + dir;
            if (i < 0 || j < 0) return;
            put(sl, j, sl.size() > j ? sl.get(j) : "");
            sl.set(i, sl.get(j));
            sl.set(j, pkg);
            saveSlots(c, sl);
            return;
        }
        List<String> l = list(c, key);
        int i = l.indexOf(pkg), j = i + dir;
        if (i < 0 || j < 0 || j >= l.size()) return;
        l.set(i, l.get(j));
        l.set(j, pkg);
        save(c, key, l);
    }

    /** Takes an app out of a folder; a folder left with one app becomes that app. */
    static void removeFromFolder(Context c, String id, String pkg) {
        List<String> apps = folderApps(c, id);
        apps.remove(pkg);
        int[] at = find(c, "folder:" + id);
        if (apps.size() <= 1 && at != null) {
            List<String> sl = slots(c, at[0]);
            sl.set(at[1], apps.isEmpty() ? "" : apps.get(0));
            saveSlots(c, at[0], sl);
            deleteFolder(c, id);
        } else {
            saveFolder(c, id, apps);
        }
    }

    // ---- names ----
    static String label(Context c, String pkg) {
        String custom = p(c).getString("label_" + pkg, null);
        if (custom != null) return custom;
        if (isFolder(pkg)) return folderName(c, folderId(pkg));
        if (isShortcut(pkg)) return p(c).getString("sclabel_" + pkg, "Website");
        if (BHI.equals(pkg)) return "BHI study";
        if (CLEAN.equals(pkg)) return "Clean Sweep";
        if (TIDY.equals(pkg)) return "App Tidy";
        if (TIMERS.equals(pkg)) return "App Timers";
        if (NOTEBOOK.equals(pkg)) return "Notebook";
        if (FINDER.equals(pkg)) return "Quality Finder";
        if (READING.equals(pkg)) return "Spare Minutes";
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    static void setLabel(Context c, String pkg, String label) {
        if (label == null || label.trim().isEmpty()) p(c).edit().remove("label_" + pkg).apply();
        else p(c).edit().putString("label_" + pkg, label.trim()).apply();
    }

    // ---- icons ----
    static File iconFile(Context c, String pkg) { return new File(c.getFilesDir(), "icon_" + pkg + ".png"); }

    static boolean hasCustomIcon(Context c, String pkg) { return iconFile(c, pkg).exists(); }

    static Drawable icon(Context c, String pkg) {
        File f = iconFile(c, pkg);
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) return new BitmapDrawable(c.getResources(), b);
        }
        return originalIcon(c, pkg);
    }

    /** The app's own icon, ignoring any icon you've set. */
    static Drawable originalIcon(Context c, String pkg) {
        if (isShortcut(pkg)) return shortcutIcon(c, pkg);
        if (BHI.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.bhiIcon(c, 288));
        if (CLEAN.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.cleanIcon(c, 288));
        if (TIDY.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.tidyIcon(c, 288));
        if (TIMERS.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.timersIcon(c, 288));
        if (NOTEBOOK.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.notebookIcon(c, 288));
        if (FINDER.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.finderIcon(c, 288));
        if (READING.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.readingIcon(c, 288));
        try { return c.getPackageManager().getApplicationIcon(pkg); }
        catch (Exception e) { return c.getPackageManager().getDefaultActivityIcon(); }
    }

    // ---- gold restyle: icons made by the one-tap restyle, so they can be undone ----
    static java.util.Set<String> goldSet(Context c) {
        return new java.util.HashSet<>(p(c).getStringSet("gold", new java.util.HashSet<>()));
    }

    static void setGold(Context c, java.util.Set<String> s) { p(c).edit().putStringSet("gold", s).apply(); }

    /** An icon you chose yourself: never touched by the restyle. */
    static void markOwn(Context c, String pkg) {
        java.util.Set<String> s = goldSet(c);
        if (s.remove(pkg)) setGold(c, s);
        QuietIcons.forget(c, pkg);
    }

    static boolean saveIcon(Context c, String pkg, Bitmap b) {
        try (FileOutputStream out = new FileOutputStream(iconFile(c, pkg))) {
            return b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            return false;
        }
    }

    static void resetIcon(Context c, String pkg) {
        markOwn(c, pkg);
        //noinspection ResultOfMethodCallIgnored
        iconFile(c, pkg).delete();
    }

    static boolean installed(Context c, String pkg) {
        if (special(pkg)) return true;
        if (isFolder(pkg)) return true;
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    static boolean launch(Context c, String pkg) {
        if (isShortcut(pkg)) return launchShortcut(c, pkg);
        if (BHI.equals(pkg)) {
            c.startActivity(new Intent(c, BhiActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (CLEAN.equals(pkg)) {
            c.startActivity(new Intent(c, CleanActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (TIDY.equals(pkg)) {
            c.startActivity(new Intent(c, TidyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (TIMERS.equals(pkg)) {
            c.startActivity(new Intent(c, TimersActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (NOTEBOOK.equals(pkg)) {
            c.startActivity(new Intent(c, NotebookActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (FINDER.equals(pkg)) {
            c.startActivity(new Intent(c, FinderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        if (READING.equals(pkg)) {
            c.startActivity(new Intent(c, SpareMinutesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        c.startActivity(i);
        return true;
    }

    // ---- website shortcuts: "Install and create shortcut" in Chrome, or any app's "Add to home screen" ----
    // Stored on the home screen as "@sc:" + the app's package and the shortcut's id, wrapped up safely
    // (the id could contain commas, which the home-screen lists use as separators).
    static final String SC = "@sc:";

    static boolean isShortcut(String item) { return item != null && item.startsWith(SC); }

    static String shortcutItem(String pkg, String id) {
        byte[] raw = (pkg + "\n" + id).getBytes(StandardCharsets.UTF_8);
        return SC + Base64.encodeToString(raw, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    /** {package, id}, or null if the item is damaged. */
    static String[] shortcutParts(String item) {
        try {
            String s = new String(Base64.decode(item.substring(SC.length()), Base64.URL_SAFE), StandardCharsets.UTF_8);
            int n = s.indexOf('\n');
            return n < 0 ? null : new String[]{s.substring(0, n), s.substring(n + 1)};
        } catch (Exception e) {
            return null;
        }
    }

    private static File shortcutIconFile(Context c, String item) {
        return new File(c.getFilesDir(), "scicon_" + item.substring(SC.length()) + ".png");
    }

    /** Called when a shortcut is accepted: keep its name and picture so it always draws. */
    static void rememberShortcut(Context c, String item, String label, Bitmap icon, String pkg) {
        SharedPreferences.Editor e = p(c).edit();
        e.putString("sclabel_" + item, label == null || label.trim().isEmpty() ? "Website" : label.trim());
        Set<String> pkgs = new HashSet<>(p(c).getStringSet("sc_pkgs", new HashSet<>()));
        pkgs.add(pkg);
        e.putStringSet("sc_pkgs", pkgs).apply();
        if (icon != null) {
            try (FileOutputStream out = new FileOutputStream(shortcutIconFile(c, item))) {
                icon.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (Exception ignored) {}
        }
    }

    private static Drawable shortcutIcon(Context c, String item) {
        File f = shortcutIconFile(c, item);
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) return new BitmapDrawable(c.getResources(), b);
        }
        ShortcutInfo info = shortcutInfo(c, item);
        if (info != null) {
            try {
                Drawable d = c.getSystemService(LauncherApps.class)
                        .getShortcutIconDrawable(info, c.getResources().getDisplayMetrics().densityDpi);
                if (d != null) return d;
            } catch (Exception ignored) {}
        }
        return c.getPackageManager().getDefaultActivityIcon();
    }

    private static ShortcutInfo shortcutInfo(Context c, String item) {
        String[] pi = shortcutParts(item);
        if (pi == null) return null;
        try {
            LauncherApps la = c.getSystemService(LauncherApps.class);
            if (!la.hasShortcutHostPermission()) return null;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery()
                    .setPackage(pi[0])
                    .setShortcutIds(Collections.singletonList(pi[1]))
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            List<ShortcutInfo> r = la.getShortcuts(q, Process.myUserHandle());
            return r == null || r.isEmpty() ? null : r.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean launchShortcut(Context c, String item) {
        String[] pi = shortcutParts(item);
        if (pi == null) return false;
        try {
            c.getSystemService(LauncherApps.class).startShortcut(pi[0], pi[1], null, null, Process.myUserHandle());
            return true;
        } catch (Exception e) { // not the default home app, or the website's shortcut was taken away
            return false;
        }
    }

    /**
     * Tells Android which shortcuts are still on the home screen, dock or in a folder.
     * Any that were removed get let go, so Chrome and other apps know they're gone.
     */
    static void tidyShortcuts(Context c) {
        try {
            LauncherApps la = c.getSystemService(LauncherApps.class);
            if (!la.hasShortcutHostPermission()) return;
            Map<String, List<String>> keep = new HashMap<>();
            List<String> all = new ArrayList<>(list(c, "home"));
            all.addAll(dock(c));
            for (String item : all) {
                if (!isShortcut(item)) continue;
                String[] pi = shortcutParts(item);
                if (pi == null) continue;
                List<String> ids = keep.get(pi[0]);
                if (ids == null) keep.put(pi[0], ids = new ArrayList<>());
                if (!ids.contains(pi[1])) ids.add(pi[1]);
            }
            Set<String> pkgs = new HashSet<>(p(c).getStringSet("sc_pkgs", new HashSet<>()));
            Set<String> still = new HashSet<>();
            for (String pkg : pkgs) {
                List<String> ids = keep.containsKey(pkg) ? keep.get(pkg) : new ArrayList<>();
                la.pinShortcuts(pkg, ids, Process.myUserHandle());
                if (!ids.isEmpty()) still.add(pkg);
            }
            if (!still.equals(pkgs)) p(c).edit().putStringSet("sc_pkgs", still).apply();
        } catch (Exception ignored) {}
    }
}
