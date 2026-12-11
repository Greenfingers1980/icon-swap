package uk.jlewis.iconswap;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Quiet Quality icons: the icon pack built into the app (assets/qq_icons).
 * Each app is matched by its package name first, then by its name.
 * Any icon it replaces is kept, so "Remove" puts things back as they were.
 */
final class QuietIcons {

    private static final String DIR = "qq_icons";
    private static Map<String, String> index;

    private QuietIcons() {}

    private static SharedPreferences hp(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean isOn(Context c) { return hp(c).getBoolean("qq_on", true); }

    private static Set<String> applied(Context c) {
        return new HashSet<>(hp(c).getStringSet("qq_set", new HashSet<>()));
    }

    private static synchronized Map<String, String> index(Context c) {
        if (index != null) return index;
        Map<String, String> m = new HashMap<>();
        try (InputStream in = c.getAssets().open(DIR + "/index.txt");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                int t = line.indexOf('\t');
                if (t > 0) m.put(line.substring(0, t), line.substring(t + 1));
            }
        } catch (Exception ignored) {}
        index = m;
        return m;
    }

    /** The pack's picture for this item, or null if there isn't one. */
    private static String fileFor(Context c, String item) {
        Map<String, String> m = index(c);
        if (!HomeStore.special(item)) {
            String f = m.get("pkg:" + item);
            if (f != null) return f;
        }
        String f = m.get("label:" + HomeStore.label(c, item).trim().toLowerCase());
        if (f != null) return f;
        if (!HomeStore.special(item)) {   // the app's real name, if you've renamed it
            try {
                PackageManager pm = c.getPackageManager();
                String real = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(item, 0)));
                f = m.get("label:" + real.trim().toLowerCase());
            } catch (Exception ignored) {}
        }
        return f;
    }

    private static File backup(Context c, String item) { return new File(c.getFilesDir(), "qqbak_" + item + ".png"); }

    /** Everything that can show an icon: all apps plus anything on the home pages, bottom row and folders. */
    static Collection<String> everything(Context c, List<String> apps) {
        Set<String> all = new LinkedHashSet<>(apps);
        for (int p = 0; p < HomeStore.pages(c); p++) addAll(c, all, HomeStore.slots(c, p));
        addAll(c, all, HomeStore.home(c));
        addAll(c, all, HomeStore.dock(c));
        return all;
    }

    private static void addAll(Context c, Set<String> all, List<String> items) {
        for (String s : items) {
            if (s == null || s.isEmpty()) continue;
            if (HomeStore.isFolder(s)) all.addAll(HomeStore.folderApps(c, HomeStore.folderId(s)));
            else all.add(s);
        }
    }

    /**
     * Puts the pack's icon on every matching item. onlyNew = leave items it has already done
     * (used for the automatic pass). Returns how many icons were set. Run off the main thread.
     */
    static int apply(Context c, Collection<String> items, boolean onlyNew) {
        Set<String> done = applied(c);
        Set<String> skip = onlyNew ? new HashSet<>(hp(c).getStringSet("qq_skip", new HashSet<>())) : new HashSet<>();
        Set<String> gold = HomeStore.goldSet(c);
        int n = 0;
        for (String item : items) {
            if (HomeStore.isFolder(item)) continue;
            if (onlyNew && (done.contains(item) || skip.contains(item))) continue;
            String file = fileFor(c, item);
            if (file == null) continue;
            try (InputStream in = c.getAssets().open(DIR + "/" + file)) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b == null) continue;
                File cur = HomeStore.iconFile(c, item);
                // Keep an icon you made yourself (not a gold one) so Remove can bring it back.
                if (!done.contains(item) && cur.exists() && !gold.contains(item)) {
                    try { Files.copy(cur.toPath(), backup(c, item).toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    catch (Exception ignored) {}
                }
                if (HomeStore.saveIcon(c, item, b)) { done.add(item); gold.remove(item); n++; }
                b.recycle();
            } catch (Exception ignored) {}
        }
        SharedPreferences.Editor e = hp(c).edit().putStringSet("qq_set", done).putBoolean("qq_on", true);
        if (!onlyNew) e.remove("qq_skip");   // asked for all: includes ones you'd changed back
        e.apply();
        HomeStore.setGold(c, gold);
        return n;
    }

    /** First run after the update, and for newly installed apps: fill in any not done yet. */
    static int autoApply(Context c, Collection<String> items) {
        if (!isOn(c)) return 0;
        return apply(c, items, true);
    }

    /** Takes the pack's icons off, bringing back any icon of your own that they replaced. */
    static int remove(Context c) {
        Set<String> done = applied(c);
        for (String item : done) {
            File cur = HomeStore.iconFile(c, item), bak = backup(c, item);
            //noinspection ResultOfMethodCallIgnored
            cur.delete();
            if (bak.exists()) {
                //noinspection ResultOfMethodCallIgnored
                bak.renameTo(cur);
            }
        }
        hp(c).edit().putStringSet("qq_set", new HashSet<>()).putBoolean("qq_on", false).apply();
        return done.size();
    }

    /** You chose your own icon (or the original) for this item: leave it alone from now on. */
    static void forget(Context c, String item) {
        Set<String> done = applied(c);
        Set<String> skip = new HashSet<>(hp(c).getStringSet("qq_skip", new HashSet<>()));
        done.remove(item);
        skip.add(item);
        hp(c).edit().putStringSet("qq_set", done).putStringSet("qq_skip", skip).apply();
        //noinspection ResultOfMethodCallIgnored
        backup(c, item).delete();
    }
}
