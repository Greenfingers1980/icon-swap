package uk.jlewis.iconswap;

import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * Daily wallpaper: one of the pictures in assets/wallpapers each day, in turn.
 * Seven pictures = a different one every day of the week. Changes at midnight
 * (or the next time you go home after midnight). Home screen only; the lock
 * screen is left alone.
 */
final class DailyWallpaper {

    /** Tablets (600dp and wider) use the wide, bookmatched set; phones the tall set. */
    static String dir(Context c) {
        return c.getResources().getConfiguration().smallestScreenWidthDp >= 600 ? "wallpapers_wide" : "wallpapers";
    }
    private static volatile boolean busy;

    private DailyWallpaper() {}

    private static SharedPreferences hp(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean isOn(Context c) { return hp(c).getBoolean("daily_wall", true); }

    static void setOn(Context c, boolean on) {
        hp(c).edit().putBoolean("daily_wall", on).remove("wall_day").apply();
        if (on) check(c);
    }

    /** The pictures, in name order (01_…, 02_…, …). */
    static String[] pictures(Context c) {
        try {
            String[] names = c.getAssets().list(dir(c));
            if (names == null) return new String[0];
            Arrays.sort(names);
            return names;
        } catch (Exception e) { return new String[0]; }
    }

    /** Sets today's picture if it hasn't been set yet today. Cheap to call often. */
    static void check(Context c) {
        if (!isOn(c)) return;
        long today = LocalDate.now().toEpochDay();
        // Same day and same set of pictures: nothing to do. A new set (after an update) changes it straight away.
        if (hp(c).getLong("wall_day", -1) == today && setId(c).equals(hp(c).getString("wall_set", ""))) return;
        apply(c, today);
    }

    /** Skips to the next picture now (it then carries on in order from there). */
    static void next(Context c) {
        SharedPreferences hp = hp(c);
        hp.edit().putInt("wall_offset", hp.getInt("wall_offset", 0) + 1).putBoolean("daily_wall", true).apply();
        apply(c, LocalDate.now().toEpochDay());
    }

    /** Name of today's picture, tidied for showing, e.g. "Rose Engine Guilloche Dial". */
    static String todayName(Context c) {
        String[] p = pictures(c);
        if (p.length == 0) return "";
        String n = p[index(c, LocalDate.now().toEpochDay(), p.length)];
        n = n.replaceFirst("\\.[^.]+$", "").replaceFirst("^\\d+_", "");
        return n.replace('_', ' ');
    }

    /** The names of the pictures in the app, so an update with new pictures is noticed. */
    private static String setId(Context c) { return dir(c) + ":" + String.join("|", pictures(c)); }

    private static int index(Context c, long day, int n) {
        long i = (day + hp(c).getInt("wall_offset", 0)) % n;
        return (int) (i < 0 ? i + n : i);
    }

    private static void apply(Context c, long day) {
        if (busy) return;
        final Context app = c.getApplicationContext();
        String[] p = pictures(app);
        if (p.length == 0) return;
        final String name = p[index(app, day, p.length)];
        busy = true;
        new Thread(() -> {
            try (InputStream in = app.getAssets().open(dir(app) + "/" + name)) {
                // Decode only as big as the screen needs (a 2560-wide picture on a 1280-wide tablet: half size).
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = sample(app, name);
                Bitmap b = BitmapFactory.decodeStream(in, null, o);
                if (b != null) {
                    WallpaperManager.getInstance(app).setBitmap(b, null, true, WallpaperManager.FLAG_SYSTEM);
                    hp(app).edit().putLong("wall_day", day).putString("wall_set", setId(app)).apply();
                    b.recycle();
                }
            } catch (Exception ignored) {
                // Try again next time you go home.
            } finally {
                busy = false;
            }
        }).start();
    }

    private static int sample(Context c, String name) {
        try (InputStream in = c.getAssets().open(dir(c) + "/" + name)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, o);
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int need = Math.max(dm.widthPixels, dm.heightPixels);
            int have = Math.max(o.outWidth, o.outHeight), s = 1;
            while (have / (s * 2) >= need) s *= 2;
            return s;
        } catch (Exception e) { return 1; }
    }

    /** Milliseconds until just after midnight, so a home screen left open changes on time. */
    static long msToMidnight() {
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now();
        java.time.ZonedDateTime mid = now.toLocalDate().plusDays(1).atStartOfDay(now.getZone()).plusSeconds(5);
        return Math.max(1000, java.time.Duration.between(now, mid).toMillis());
    }
}
