package uk.jlewis.iconswap;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ADHD home: six anchor apps on the first page. Each SLOT has its own colour and its own
 * shape, so every anchor differs from the others by an obvious single feature (easy "pop-out"
 * search) and never moves. Changing the app in a slot keeps the slot's colour and shape.
 */
final class Anchors {

    static final int COUNT = 6;

    /** Slot shapes, in order: circle, square, triangle, hexagon, diamond, shield. */
    static final String[] SHAPES = {"circle", "square", "triangle", "hexagon", "diamond", "shield"};
    /** Slot colours: chosen to differ in hue AND brightness, not leaning on blue versus yellow. */
    static final int[] COLOURS = {
            Color.rgb(214, 69, 65),    // red
            Color.rgb(47, 163, 107),   // green
            Color.rgb(138, 92, 214),   // purple
            Color.rgb(232, 131, 42),   // orange
            Color.rgb(31, 165, 168),   // teal
            Color.rgb(217, 87, 138)};  // rose
    static final String[] COLOUR_NAMES = {"red", "green", "purple", "orange", "teal", "rose"};

    private static final String[] DEFAULT_ANCHORS = {
            "com.google.android.calendar",      // red circle
            "com.spotify.music",                // green square
            "com.google.android.apps.bard",     // purple triangle (Gemini)
            "com.anthropic.claude",             // orange hexagon
            "com.google.android.apps.maps",     // teal diamond
            "org.jw.jwlibrary.mobile"};         // rose shield
    private static final String[] DEFAULT_DOCK = {
            "com.google.android.dialer", "com.whatsapp", "com.google.android.gm", "com.google.android.apps.walletnfcrel"};

    private Anchors() {}

    private static SharedPreferences hp(Context c) { return c.getSharedPreferences("home", Context.MODE_PRIVATE); }

    static boolean isOn(Context c) { return hp(c).getBoolean("anchors_on", true); }

    static void setOn(Context c, boolean on) {
        hp(c).edit().putBoolean("anchors_on", on).apply();
        // Anchors replace the first page's grid: no room for other apps there (they move on a page).
        HomeStore.setCap(c, 0, on ? 0 : 12);
    }

    /** The six slots ("" = empty). */
    static List<String> list(Context c) {
        String s = hp(c).getString("anchors", "");
        List<String> out = new ArrayList<>(Arrays.asList(s.split(",", -1)));
        while (out.size() < COUNT) out.add("");
        return new ArrayList<>(out.subList(0, COUNT));
    }

    static void save(Context c, List<String> l) { hp(c).edit().putString("anchors", String.join(",", l)).apply(); }

    static void set(Context c, int slot, String pkg) {
        List<String> l = list(c);
        for (int i = 0; i < COUNT; i++) if (l.get(i).equals(pkg)) l.set(i, ""); // one place per app
        l.set(slot, pkg);
        save(c, l);
    }

    static void clear(Context c, int slot) { List<String> l = list(c); l.set(slot, ""); save(c, l); }

    private static boolean launchable(Context c, String pkg) {
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    /** First time: Matthew's six daily apps as anchors, and phone / WhatsApp / email / wallet in the bottom row. */
    static void seed(Context c) {
        SharedPreferences hp = hp(c);
        if (hp.getBoolean("anchors_seeded", false)) return;
        List<String> a = new ArrayList<>();
        for (String p : DEFAULT_ANCHORS) a.add(launchable(c, p) ? p : "");
        save(c, a);

        List<String> dock = new ArrayList<>();
        for (String p : DEFAULT_DOCK) {
            String use = p;
            if (p.equals("com.google.android.dialer") && !launchable(c, p)) use = defaultDialer(c);
            if (use != null && launchable(c, use) && !dock.contains(use)) dock.add(use);
        }
        hp.edit()
                .putString("dock_before_anchors", hp.getString("dock", ""))
                .putBoolean("anchors_seeded", true)
                .apply();
        if (!dock.isEmpty()) HomeStore.save(c, "dock", dock);
        setOn(c, true);
    }

    private static String defaultDialer(Context c) {
        try {
            ResolveInfo r = c.getPackageManager().resolveActivity(new Intent(Intent.ACTION_DIAL), 0);
            return r == null ? null : r.activityInfo.packageName;
        } catch (Exception e) { return null; }
    }

    // ---- drawing ----

    /** The slot's shape as a path, filling a box of size s with a small margin. */
    static Path shape(int slot, float s) {
        Path p = new Path();
        float m = s * 0.06f, l = m, t = m, r = s - m, b = s - m, cx = s / 2f, cy = s / 2f, w = r - l;
        switch (SHAPES[slot % COUNT]) {
            case "circle": p.addCircle(cx, cy, w / 2f, Path.Direction.CW); break;
            case "square": p.addRoundRect(new RectF(l + w * 0.04f, t + w * 0.04f, r - w * 0.04f, b - w * 0.04f), w * 0.12f, w * 0.12f, Path.Direction.CW); break;
            case "triangle":
                p.moveTo(cx, t); p.lineTo(r, b - w * 0.04f); p.lineTo(l, b - w * 0.04f); p.close(); break;
            case "hexagon":
                for (int i = 0; i < 6; i++) {
                    double a = Math.toRadians(60 * i);
                    float x = cx + (float) (Math.cos(a) * w / 2f), y = cy + (float) (Math.sin(a) * w / 2f);
                    if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
                }
                p.close(); break;
            case "diamond":
                p.moveTo(cx, t); p.lineTo(r, cy); p.lineTo(cx, b); p.lineTo(l, cy); p.close(); break;
            default: // shield
                p.moveTo(l + w * 0.06f, t + w * 0.04f);
                p.lineTo(r - w * 0.06f, t + w * 0.04f);
                p.lineTo(r - w * 0.06f, cy);
                p.quadTo(r - w * 0.06f, b - w * 0.16f, cx, b);
                p.quadTo(l + w * 0.06f, b - w * 0.16f, l + w * 0.06f, cy);
                p.close();
        }
        return p;
    }

    /** Where the glyph sits inside each shape (centre y as a fraction, size as a fraction). */
    private static float[] glyphBox(int slot) {
        switch (SHAPES[slot % COUNT]) {
            case "triangle": return new float[]{0.64f, 0.40f};
            case "diamond": return new float[]{0.50f, 0.46f};
            case "shield": return new float[]{0.45f, 0.52f};
            default: return new float[]{0.50f, 0.58f};
        }
    }

    /** An anchor icon: the slot's coloured shape with the app's line-art glyph in cream on top. */
    static Bitmap icon(Context c, String pkg, int slot, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Path path = shape(slot, size);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // soft shadow so it lifts off any wallpaper
        p.setColor(Color.argb(90, 0, 0, 0));
        cv.save(); cv.translate(0, size * 0.025f); cv.drawPath(path, p); cv.restore();

        p.setColor(COLOURS[slot % COUNT]);
        cv.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size * 0.03f);
        p.setColor(Color.argb(200, 255, 246, 225));
        cv.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);

        float[] gb = glyphBox(slot);
        int g = Math.round(size * gb[1]);
        int gx = (size - g) / 2, gy = Math.round(size * gb[0] - g / 2f);
        Bitmap glyph = glyph(c, pkg, g);
        if (glyph != null) {
            cv.drawBitmap(glyph, gx, gy, null);
        } else {
            // not line-art: show the app's own icon, small, on a cream disc
            p.setColor(Color.rgb(255, 246, 225));
            cv.drawCircle(gx + g / 2f, gy + g / 2f, g * 0.55f, p);
            Drawable d = HomeStore.icon(c, pkg);
            int in = Math.round(g * 0.12f);
            d.setBounds(gx + in, gy + in, gx + g - in, gy + g - in);
            d.draw(cv);
        }
        return out;
    }

    /**
     * Lifts the bright line-art out of a dark Quiet Quality icon as a cream mask.
     * Returns null if the icon isn't light-lines-on-dark (then the caller uses the icon itself).
     */
    static Bitmap glyph(Context c, String pkg, int size) {
        try {
            Drawable d = HomeStore.icon(c, pkg);
            int big = Math.round(size / 0.72f);
            Bitmap src = Bitmap.createBitmap(big, big, Bitmap.Config.ARGB_8888);
            Canvas sc = new Canvas(src);
            d.setBounds(0, 0, big, big);
            d.draw(sc);
            int off = (big - size) / 2;           // keep the inner 72%: drops the icon's own border
            int[] px = new int[size * size];
            src.getPixels(px, 0, size, off, off, size, size);
            int bright = 0, opaque = 0;
            for (int i = 0; i < px.length; i++) {
                int col = px[i], a = Color.alpha(col);
                if (a < 40) { px[i] = 0; continue; }
                opaque++;
                float lum = 0.2126f * Color.red(col) + 0.7152f * Color.green(col) + 0.0722f * Color.blue(col);
                int alpha = Math.max(0, Math.min(255, Math.round((lum - 70f) / 80f * 255f)));
                if (alpha > 128) bright++;
                px[i] = Color.argb(alpha * a / 255, 255, 248, 231);
            }
            src.recycle();
            if (opaque < px.length / 2) return null;          // not a filled square icon
            float frac = bright / (float) opaque;
            if (frac < 0.015f || frac > 0.45f) return null;   // not line-art on a dark ground
            return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
        } catch (Exception e) {
            return null;
        }
    }

    /** A faint dashed outline of the slot's shape, for an empty slot. */
    static Bitmap empty(int slot, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size * 0.035f);
        p.setColor(COLOURS[slot % COUNT]);
        p.setAlpha(170);
        p.setPathEffect(new android.graphics.DashPathEffect(new float[]{size * 0.08f, size * 0.06f}, 0));
        cv.drawPath(shape(slot, size), p);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(200, 255, 246, 225));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.42f);
        float[] gb = glyphBox(slot);
        cv.drawText("+", size / 2f, size * gb[0] + size * 0.15f, p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_OVER));
        return out;
    }
}
