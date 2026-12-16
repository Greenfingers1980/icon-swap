package uk.jlewis.iconswap;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;

/** The black-and-gold Art Deco look: fonts, colours, the dock, and gold icons. */
final class Deco {
    static final int GOLD = Color.parseColor("#D4AF5F");
    static final int GOLD_LIGHT = Color.parseColor("#F3DDA4");
    static final int GOLD_DARK = Color.parseColor("#94722E");
    static final int ENAMEL = Color.parseColor("#141117");
    static final int NIGHT = Color.parseColor("#13224A");

    private static Typeface limelight, poiret, josefin;

    private Deco() {}

    /** Bold Art Deco display face (titles, BHI). */
    static Typeface display(Context c) {
        if (limelight == null) limelight = load(c, "fonts/limelight.ttf", null);
        return limelight;
    }

    /** Slender 1920s face (clock numerals, date). */
    static Typeface slender(Context c) {
        if (poiret == null) poiret = load(c, "fonts/poiret_one.ttf", null);
        return poiret;
    }

    /** Readable period sans (app names, buttons). */
    static Typeface text(Context c) {
        if (josefin == null) josefin = load(c, "fonts/josefin_sans.ttf", "'wght' 600");
        return josefin;
    }

    private static Typeface load(Context c, String path, String variation) {
        try {
            Typeface.Builder b = new Typeface.Builder(c.getAssets(), path);
            if (variation != null) b.setFontVariationSettings(variation);
            Typeface t = b.build();
            return t != null ? t : Typeface.DEFAULT;
        } catch (Exception e) {
            return Typeface.DEFAULT;
        }
    }

    static Shader goldShader(float x0, float y0, float x1, float y1) {
        return new LinearGradient(x0, y0, x1, y1,
                new int[]{GOLD_LIGHT, GOLD, GOLD_DARK, GOLD},
                new float[]{0f, 0.38f, 0.75f, 1f}, Shader.TileMode.CLAMP);
    }

    /** Gold-trimmed dark glass for the bottom row. */
    static Drawable dock(Context c) {
        GradientDrawable glass = new GradientDrawable();
        glass.setColor(Color.argb(185, 16, 13, 20));
        glass.setCornerRadius(Ui.dp(c, 30));
        glass.setStroke(Math.max(2, Ui.dp(c, 2)), GOLD);
        GradientDrawable inner = new GradientDrawable();
        inner.setColor(Color.TRANSPARENT);
        inner.setCornerRadius(Ui.dp(c, 25));
        inner.setStroke(Math.max(1, Ui.dp(c, 1)), Color.argb(130, 212, 175, 95));
        LayerDrawable ld = new LayerDrawable(new Drawable[]{glass, inner});
        int in = Ui.dp(c, 5);
        ld.setLayerInset(1, in, in, in, in);
        return ld;
    }

    // ------------------------------------------------------------ gold icons

    /** Black enamel disc, gold rings and sunburst — the base of every gold icon. */
    static void drawMedallion(Canvas cv, int s) {
        float cx = s / 2f, r = s / 2f - 1;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(cx, cx * 0.85f, r, Color.parseColor("#2A2530"), Color.parseColor("#09080B"), Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cx, r, p);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setShader(goldShader(0, 0, s, s));
        float w = s * 0.05f;
        ring.setStrokeWidth(w);
        cv.drawCircle(cx, cx, r - w / 2f, ring);

        // sunburst rays between the outer and inner ring
        Paint ray = new Paint(Paint.ANTI_ALIAS_FLAG);
        ray.setColor(GOLD);
        ray.setAlpha(110);
        ray.setStrokeWidth(Math.max(1f, s * 0.006f));
        float r1 = r * 0.80f, r2 = r - w * 1.2f;
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            cv.drawLine(cx + c * r1, cx + sn * r1, cx + c * r2, cx + sn * r2, ray);
        }
        ring.setStrokeWidth(Math.max(1.5f, s * 0.014f));
        cv.drawCircle(cx, cx, r * 0.78f, ring);
        // four deco studs
        Paint stud = new Paint(Paint.ANTI_ALIAS_FLAG);
        stud.setShader(goldShader(0, 0, s, s));
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 2 * i - Math.PI / 2;
            cv.drawCircle(cx + (float) Math.cos(a) * (r - w / 2f), cx + (float) Math.sin(a) * (r - w / 2f), w * 0.42f, stud);
        }
    }

    /** Turns any app icon into a black-and-gold medallion. */
    static Bitmap goldIcon(Drawable src, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);

        Drawable glyph = null;
        if (src instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) src;
            if (Build.VERSION.SDK_INT >= 33 && a.getMonochrome() != null) glyph = a.getMonochrome();
            else if (a.getForeground() != null) glyph = a.getForeground();
        }

        Bitmap mask = null;
        if (glyph != null) {
            // an adaptive layer is 108 units with the logo in the middle; scale so the logo fills ~45%
            int layer = Math.round(s * 0.88f);
            int off = (s - layer) / 2;
            mask = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas mc = new Canvas(mask);
            glyph.setBounds(off, off, off + layer, off + layer);
            glyph.draw(mc);
            if (coverage(mask, s) > 0.55f) mask = null; // full-bleed artwork, not a logo
        }

        if (mask != null) {
            Bitmap gold = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas gc = new Canvas(gold);
            gc.drawBitmap(mask, 0, 0, null);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setShader(goldShader(s * 0.25f, s * 0.2f, s * 0.75f, s * 0.8f));
            fill.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            gc.drawRect(0, 0, s, s, fill);
            Paint shadow = new Paint(Paint.FILTER_BITMAP_FLAG);
            shadow.setAlpha(140);
            shadow.setColorFilter(new android.graphics.PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN));
            cv.drawBitmap(mask, 0, s * 0.012f, shadow);
            cv.drawBitmap(gold, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            // gild the whole icon in a round window
            float cx = s / 2f, rr = s * 0.30f;
            int save = cv.save();
            Path clip = new Path();
            clip.addCircle(cx, cx, rr, Path.Direction.CW);
            cv.clipPath(clip);
            Bitmap ic = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas ic2 = new Canvas(ic);
            src.setBounds(new Rect(Math.round(cx - rr), Math.round(cx - rr), Math.round(cx + rr), Math.round(cx + rr)));
            src.draw(ic2);
            ColorMatrix gray = new ColorMatrix();
            gray.setSaturation(0f);
            ColorMatrix tint = new ColorMatrix(new float[]{
                    1.05f, 0, 0, 0, 20,
                    0, 0.85f, 0, 0, 8,
                    0, 0, 0.45f, 0, 0,
                    0, 0, 0, 1, 0});
            gray.postConcat(tint);
            Paint gp = new Paint(Paint.FILTER_BITMAP_FLAG);
            gp.setColorFilter(new ColorMatrixColorFilter(gray));
            cv.drawBitmap(ic, 0, 0, gp);
            cv.restoreToCount(save);
        }
        return out;
    }

    private static float coverage(Bitmap b, int s) {
        int step = Math.max(1, s / 48), hit = 0, n = 0;
        int lo = Math.round(s * 0.22f), hi = Math.round(s * 0.78f);
        for (int y = lo; y < hi; y += step)
            for (int x = lo; x < hi; x += step) {
                n++;
                if (Color.alpha(b.getPixel(x, y)) > 200) hit++;
            }
        return n == 0 ? 0 : (float) hit / n;
    }

    /** The Finder icon: a gold swing tag on its string. */
    static Bitmap finderIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.3f, s * 0.3f, s * 0.7f, s * 0.7f));
        Path tag = new Path();
        tag.moveTo(s * 0.33f, s * 0.47f);
        tag.lineTo(s * 0.43f, s * 0.37f);
        tag.lineTo(s * 0.67f, s * 0.37f);
        tag.lineTo(s * 0.67f, s * 0.65f);
        tag.lineTo(s * 0.43f, s * 0.65f);
        tag.lineTo(s * 0.33f, s * 0.55f);
        tag.close();
        cv.drawPath(tag, g);
        Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        hole.setColor(Color.parseColor("#141117"));
        cv.drawCircle(s * 0.41f, s * 0.51f, s * 0.025f, hole);
        hole.setStrokeWidth(Math.max(1.5f, s * 0.014f));
        cv.drawLine(s * 0.48f, s * 0.46f, s * 0.62f, s * 0.46f, hole);
        cv.drawLine(s * 0.48f, s * 0.52f, s * 0.62f, s * 0.52f, hole);
        cv.drawLine(s * 0.48f, s * 0.58f, s * 0.57f, s * 0.58f, hole);
        return out;
    }

    /** The Spare Minutes icon: a gold open book. */
    static Bitmap readingIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.25f, s * 0.30f, s * 0.75f, s * 0.70f));
        float cx = s / 2f, top = s * 0.36f, bot = s * 0.66f, w = s * 0.22f;
        Path left = new Path();
        left.moveTo(cx, top + s * 0.03f);
        left.cubicTo(cx - w * 0.45f, top - s * 0.02f, cx - w * 0.85f, top - s * 0.01f, cx - w, top + s * 0.01f);
        left.lineTo(cx - w, bot - s * 0.02f);
        left.cubicTo(cx - w * 0.85f, bot - s * 0.04f, cx - w * 0.45f, bot - s * 0.05f, cx, bot);
        left.close();
        Path right = new Path();
        right.moveTo(cx, top + s * 0.03f);
        right.cubicTo(cx + w * 0.45f, top - s * 0.02f, cx + w * 0.85f, top - s * 0.01f, cx + w, top + s * 0.01f);
        right.lineTo(cx + w, bot - s * 0.02f);
        right.cubicTo(cx + w * 0.85f, bot - s * 0.04f, cx + w * 0.45f, bot - s * 0.05f, cx, bot);
        right.close();
        cv.drawPath(left, g);
        cv.drawPath(right, g);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(Color.parseColor("#141117"));
        line.setStrokeWidth(Math.max(1.5f, s * 0.010f));
        line.setStyle(Paint.Style.STROKE);
        cv.drawLine(cx, top + s * 0.03f, cx, bot, line);                 // spine
        for (int i = 0; i < 4; i++) {                                     // lines of text
            float y = top + s * (0.07f + i * 0.05f);
            cv.drawLine(cx - w * 0.78f, y, cx - w * 0.18f, y + s * 0.006f, line);
            cv.drawLine(cx + w * 0.18f, y + s * 0.006f, cx + w * 0.78f, y, line);
        }
        return out;
    }

    /** The Notebook icon: a gold fountain-pen nib. */
    static Bitmap notebookIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.35f, s * 0.28f, s * 0.65f, s * 0.72f));
        float cx = s / 2f;
        Path nib = new Path();
        nib.moveTo(cx, s * 0.70f);                       // tip
        nib.cubicTo(cx - s * 0.05f, s * 0.58f, cx - s * 0.12f, s * 0.48f, cx - s * 0.11f, s * 0.36f);
        nib.lineTo(cx - s * 0.07f, s * 0.30f);
        nib.lineTo(cx + s * 0.07f, s * 0.30f);
        nib.lineTo(cx + s * 0.11f, s * 0.36f);
        nib.cubicTo(cx + s * 0.12f, s * 0.48f, cx + s * 0.05f, s * 0.58f, cx, s * 0.70f);
        nib.close();
        cv.drawPath(nib, g);
        Paint cut = new Paint(Paint.ANTI_ALIAS_FLAG);
        cut.setColor(Color.parseColor("#141117"));
        cut.setStrokeWidth(Math.max(1.5f, s * 0.012f));
        cv.drawLine(cx, s * 0.48f, cx, s * 0.69f, cut);       // slit
        cv.drawCircle(cx, s * 0.47f, s * 0.022f, cut);         // breather hole
        return out;
    }

    /** The App Timers icon: a gold hourglass. */
    static Bitmap timersIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.35f, s * 0.3f, s * 0.65f, s * 0.7f));
        float cx = s / 2f, top = s * 0.33f, bot = s * 0.67f, w = s * 0.13f, neck = s * 0.018f;
        cv.drawRect(cx - w * 1.25f, top - s * 0.025f, cx + w * 1.25f, top, g);
        cv.drawRect(cx - w * 1.25f, bot, cx + w * 1.25f, bot + s * 0.025f, g);
        Paint o = new Paint(Paint.ANTI_ALIAS_FLAG);
        o.setStyle(Paint.Style.STROKE);
        o.setStrokeWidth(s * 0.018f);
        o.setShader(goldShader(s * 0.35f, s * 0.3f, s * 0.65f, s * 0.7f));
        Path glass = new Path();
        glass.moveTo(cx - w, top);
        glass.lineTo(cx + w, top);
        glass.lineTo(cx + neck, s / 2f);
        glass.lineTo(cx + w, bot);
        glass.lineTo(cx - w, bot);
        glass.lineTo(cx - neck, s / 2f);
        glass.close();
        cv.drawPath(glass, o);
        Path sand = new Path();
        sand.moveTo(cx - w * 0.75f, bot - s * 0.005f);
        sand.lineTo(cx + w * 0.75f, bot - s * 0.005f);
        sand.lineTo(cx, bot - s * 0.08f);
        sand.close();
        cv.drawPath(sand, g);
        Path topSand = new Path();
        topSand.moveTo(cx - w * 0.55f, top + s * 0.05f);
        topSand.lineTo(cx + w * 0.55f, top + s * 0.05f);
        topSand.lineTo(cx, s / 2f - s * 0.01f);
        topSand.close();
        cv.drawPath(topSand, g);
        return out;
    }

    /** The App Tidy icon: a grid of gold tiles with gaps — fewer apps. */
    static Bitmap tidyIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.3f, s * 0.3f, s * 0.7f, s * 0.7f));
        Paint o = new Paint(Paint.ANTI_ALIAS_FLAG);
        o.setStyle(Paint.Style.STROKE);
        o.setStrokeWidth(Math.max(1f, s * 0.012f));
        o.setColor(GOLD);
        o.setAlpha(120);
        float t = s * 0.13f, gap = s * 0.04f, x0 = s / 2f - t - gap / 2f, y0 = s / 2f - t - gap / 2f;
        boolean[] filled = {true, false, true, true};
        for (int i = 0; i < 4; i++) {
            float x = x0 + (i % 2) * (t + gap), y = y0 + (i / 2) * (t + gap);
            android.graphics.RectF r = new android.graphics.RectF(x, y, x + t, y + t);
            cv.drawRoundRect(r, t * 0.25f, t * 0.25f, filled[i] ? g : o);
        }
        return out;
    }

    /** The Clean Sweep icon: a gold four-point sparkle with two small ones. */
    static Bitmap cleanIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(goldShader(s * 0.3f, s * 0.3f, s * 0.7f, s * 0.7f));
        sparkle(cv, s * 0.47f, s * 0.53f, s * 0.2f, g);
        sparkle(cv, s * 0.64f, s * 0.36f, s * 0.08f, g);
        sparkle(cv, s * 0.65f, s * 0.64f, s * 0.05f, g);
        return out;
    }

    private static void sparkle(Canvas cv, float x, float y, float r, Paint p) {
        Path path = new Path();
        float w = r * 0.22f;
        path.moveTo(x, y - r);
        path.quadTo(x + w * 0.4f, y - w * 0.4f, x + r, y);
        path.quadTo(x + w * 0.4f, y + w * 0.4f, x, y + r);
        path.quadTo(x - w * 0.4f, y + w * 0.4f, x - r, y);
        path.quadTo(x - w * 0.4f, y - w * 0.4f, x, y - r);
        path.close();
        cv.drawPath(path, p);
    }

    /** The BHI study icon: gold "BHI" on an enamel medallion. */
    static Bitmap bhiIcon(Context c, int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        drawMedallion(cv, s);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(display(c));
        t.setTextAlign(Paint.Align.CENTER);
        t.setTextSize(s * 0.22f);
        t.setShader(goldShader(s * 0.25f, s * 0.35f, s * 0.75f, s * 0.6f));
        cv.drawText("BHI", s / 2f, s * 0.53f, t);
        Paint u = new Paint(Paint.ANTI_ALIAS_FLAG);
        u.setTypeface(slender(c));
        u.setTextAlign(Paint.Align.CENTER);
        u.setTextSize(s * 0.085f);
        u.setColor(GOLD);
        u.setLetterSpacing(0.15f);
        cv.drawText("STUDY", s / 2f, s * 0.665f, u);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(GOLD);
        line.setStrokeWidth(Math.max(1f, s * 0.007f));
        cv.drawLine(s * 0.33f, s * 0.585f, s * 0.67f, s * 0.585f, line);
        return out;
    }
}
