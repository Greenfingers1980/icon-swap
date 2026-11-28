package uk.jlewis.iconswap;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Remembers what's on your home screen and dock, your own icons and names. */
final class HomeStore {
    static final int DOCK_MAX = 5;
    static final String BHI = "@bhi";
    static final String CLEAN = "@clean";
    static final String TIDY = "@tidy";

    static boolean special(String pkg) { return pkg.startsWith("@"); }

    private HomeStore() {}

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    // ---- home screen spaces: position i holds an app or "" for a gap ----
    static List<String> slots(Context c) {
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

    static void saveSlots(Context c, List<String> slots) {
        int end = slots.size();
        while (end > 0 && slots.get(end - 1).isEmpty()) end--;
        p(c).edit().putString("cells", String.join(",", slots.subList(0, end))).apply();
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
            for (String x : slots(c)) if (!x.isEmpty()) out.add(x);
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
            List<String> sl = slots(c);
            if (sl.contains(pkg)) return true;
            put(sl, firstEmpty(sl), pkg);
            saveSlots(c, sl);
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
            List<String> sl = slots(c);
            int i = sl.indexOf(pkg);
            if (i >= 0) { sl.set(i, ""); saveSlots(c, sl); }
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

    // ---- names ----
    static String label(Context c, String pkg) {
        String custom = p(c).getString("label_" + pkg, null);
        if (custom != null) return custom;
        if (BHI.equals(pkg)) return "BHI study";
        if (CLEAN.equals(pkg)) return "Clean Sweep";
        if (TIDY.equals(pkg)) return "App Tidy";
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
        if (BHI.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.bhiIcon(c, 288));
        if (CLEAN.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.cleanIcon(c, 288));
        if (TIDY.equals(pkg)) return new BitmapDrawable(c.getResources(), Deco.tidyIcon(c, 288));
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
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    static boolean launch(Context c, String pkg) {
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
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        c.startActivity(i);
        return true;
    }
}
