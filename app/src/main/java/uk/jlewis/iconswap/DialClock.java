package uk.jlewis.iconswap;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Calendar;

/**
 * A gold-on-enamel watch dial: engine-turned centre, Roman chapter ring with a
 * watchmaker's IIII, Breguet hands, a date window at 3 and a live moon phase at 6.
 */
public class DialClock extends View {

    private static final String[] NUMERALS = {"XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
    private static final double SYNODIC = 29.530588853;
    private static final long NEW_MOON_2000 = 947182440000L; // 6 Jan 2000 18:14 UTC

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private boolean ticking;
    /** 8 beats a second, like a 28,800 vph automatic: the seconds hand sweeps. */
    /** 8 beats a second (a sweep) on a capable device; once a second on a low-memory tablet, to keep it responsive. */
    private final long BEAT_MS;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            if (ticking) postDelayed(this, BEAT_MS - (System.currentTimeMillis() % BEAT_MS));
        }
    };

    public DialClock(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        BEAT_MS = Lite.on(c) ? 1000 : 125;
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); start(); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); stop(); }
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); if (v == VISIBLE) start(); else stop(); }

    private void start() { if (!ticking) { ticking = true; post(tick); } }
    private void stop() { ticking = false; removeCallbacks(tick); }

    @Override
    protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
        if (MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED) size = MeasureSpec.getSize(w);
        setMeasuredDimension(size, size);
    }

    /** 0 = new moon, 0.5 = full moon. */
    static double moonPhase(long ms) {
        double days = (ms - NEW_MOON_2000) / 86400000.0;
        double age = ((days % SYNODIC) + SYNODIC) % SYNODIC;
        return age / SYNODIC;
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float R = Math.min(cx, cy) - 4;
        if (R <= 0) return;
        Calendar now = Calendar.getInstance();

        // shadow under the watch
        p.reset(); p.setAntiAlias(true);
        p.setColor(Color.argb(90, 0, 0, 0));
        c.drawCircle(cx, cy + R * 0.03f, R, p);

        // bezel
        p.setShader(Deco.goldShader(cx - R, cy - R, cx + R, cy + R));
        c.drawCircle(cx, cy, R, p);
        p.setShader(null);
        p.setColor(Deco.GOLD_DARK);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(R * 0.012f);
        c.drawCircle(cx, cy, R * 0.93f, p);
        p.setStyle(Paint.Style.FILL);

        // enamel dial
        float D = R * 0.92f;
        p.setShader(new RadialGradient(cx, cy - D * 0.3f, D * 1.2f, Color.parseColor("#2A2531"), Color.parseColor("#0C0B0F"), Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, D, p);
        p.setShader(null);

        // engine-turned centre
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(0.7f, R * 0.004f));
        p.setColor(Deco.GOLD);
        p.setAlpha(26);
        for (float r = D * 0.05f; r < D * 0.62f; r += D * 0.022f) c.drawCircle(cx, cy, r, p);
        p.setAlpha(255);

        // chapter ring
        p.setColor(Deco.GOLD);
        p.setStrokeWidth(Math.max(1f, R * 0.008f));
        c.drawCircle(cx, cy, D * 0.97f, p);
        c.drawCircle(cx, cy, D * 0.88f, p);
        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60 - Math.PI / 2;
            boolean five = i % 5 == 0;
            float r1 = five ? D * 0.88f : D * 0.92f;
            p.setStrokeWidth(five ? R * 0.016f : R * 0.007f);
            c.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                    cx + (float) Math.cos(a) * D * 0.97f, cy + (float) Math.sin(a) * D * 0.97f, p);
        }
        p.setStyle(Paint.Style.FILL);

        // Roman numerals
        p.setTypeface(Deco.slender(getContext()));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(R * 0.16f);
        p.setShader(Deco.goldShader(cx - R, cy - R, cx + R, cy + R));
        Paint.FontMetrics fm = p.getFontMetrics();
        float mid = -(fm.ascent + fm.descent) / 2f;
        for (int i = 0; i < 12; i++) {
            if (i == 3 || i == 6) continue; // date window and moon take these
            double a = Math.PI * 2 * i / 12 - Math.PI / 2;
            float r = D * 0.73f;
            c.drawText(NUMERALS[i], cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r + mid, p);
        }
        p.setShader(null);

        drawDate(c, cx + D * 0.62f, cy, R, now.get(Calendar.DAY_OF_MONTH));
        drawMoon(c, cx, cy + D * 0.46f, D * 0.22f, moonPhase(System.currentTimeMillis()));

        // maker's line
        p.setTypeface(Deco.display(getContext()));
        p.setTextSize(R * 0.075f);
        p.setColor(Deco.GOLD);
        p.setLetterSpacing(0.12f);
        c.drawText("J LEWIS", cx, cy - D * 0.33f, p);
        p.setLetterSpacing(0f);

        // hands
        float h = now.get(Calendar.HOUR) + now.get(Calendar.MINUTE) / 60f;
        float m = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f;
        float s = now.get(Calendar.SECOND) + (now.get(Calendar.MILLISECOND) / BEAT_MS) * (BEAT_MS / 1000f);
        breguet(c, cx, cy, h / 12f * 360f, D * 0.52f, R * 0.038f, R);
        breguet(c, cx, cy, m / 60f * 360f, D * 0.80f, R * 0.028f, R);

        // seconds hand
        c.save();
        c.rotate(s * 6f, cx, cy);
        p.setColor(Color.argb(80, 0, 0, 0));
        p.setStrokeWidth(Math.max(1f, R * 0.008f));
        c.drawLine(cx + R * 0.01f, cy + D * 0.2f + R * 0.02f, cx + R * 0.01f, cy - D * 0.86f + R * 0.02f, p);
        p.setColor(Deco.GOLD_LIGHT);
        c.drawLine(cx, cy + D * 0.2f, cx, cy - D * 0.86f, p);
        c.drawCircle(cx, cy + D * 0.16f, R * 0.025f, p);
        c.restore();

        // centre cap
        p.setShader(Deco.goldShader(cx - R * 0.05f, cy - R * 0.05f, cx + R * 0.05f, cy + R * 0.05f));
        c.drawCircle(cx, cy, R * 0.045f, p);
        p.setShader(null);
        p.setColor(Color.parseColor("#0C0B0F"));
        c.drawCircle(cx, cy, R * 0.014f, p);
    }

    /** A Breguet hand: slim tapered blade with the hollow "moon" near the tip. */
    private void breguet(Canvas c, float cx, float cy, float deg, float len, float w, float R) {
        for (int pass = 0; pass < 2; pass++) {
            c.save();
            if (pass == 0) c.translate(R * 0.012f, R * 0.02f);
            c.rotate(deg, cx, cy);
            float pomme = cy - len * 0.74f, pr = w * 1.9f;
            path.reset();
            path.moveTo(cx - w * 0.5f, cy + len * 0.12f);
            path.lineTo(cx - w * 0.45f, pomme + pr);
            path.lineTo(cx + w * 0.45f, pomme + pr);
            path.lineTo(cx + w * 0.5f, cy + len * 0.12f);
            path.close();
            path.moveTo(cx - w * 0.35f, pomme - pr);
            path.lineTo(cx, cy - len);
            path.lineTo(cx + w * 0.35f, pomme - pr);
            path.close();
            if (pass == 0) { p.setShader(null); p.setColor(Color.argb(90, 0, 0, 0)); }
            else p.setShader(Deco.goldShader(cx - R, cy - R, cx + R, cy + R));
            p.setStyle(Paint.Style.FILL);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.55f);
            c.drawCircle(cx, pomme, pr, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            c.restore();
        }
    }

    private void drawDate(Canvas c, float x, float y, float R, int day) {
        float bw = R * 0.15f, bh = R * 0.12f;
        RectF r = new RectF(x - bw / 2, y - bh / 2, x + bw / 2, y + bh / 2);
        p.setShader(null);
        p.setColor(Color.parseColor("#F1E6C8"));
        c.drawRoundRect(r, R * 0.015f, R * 0.015f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(R * 0.012f);
        p.setColor(Deco.GOLD);
        c.drawRoundRect(r, R * 0.015f, R * 0.015f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.parseColor("#1A1720"));
        p.setTypeface(Deco.text(getContext()));
        p.setTextSize(bh * 0.72f);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(String.valueOf(day), x, y - (fm.ascent + fm.descent) / 2f, p);
    }

    /** Moon-phase aperture: night sky with stars and the moon lit as it is tonight. */
    private void drawMoon(Canvas c, float x, float y, float r, double phase) {
        int save = c.save();
        path.reset();
        path.addCircle(x, y, r, Path.Direction.CW);
        c.clipPath(path);
        p.setShader(new RadialGradient(x, y - r * 0.4f, r * 1.4f, Color.parseColor("#22386E"), Deco.NIGHT, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        p.setColor(Deco.GOLD_LIGHT);
        float[][] stars = {{-0.72f, -0.3f}, {-0.5f, 0.45f}, {0.62f, -0.42f}, {0.7f, 0.35f}, {-0.2f, -0.7f}, {0.28f, 0.72f}, {0.1f, -0.82f}};
        for (float[] st : stars) star(c, x + st[0] * r, y + st[1] * r, r * 0.07f);

        float mr = r * 0.5f;
        p.setColor(Color.argb(60, 240, 223, 168));
        c.drawCircle(x, y, mr, p); // earthshine on the dark part

        double k = Math.cos(2 * Math.PI * phase);
        float rx = (float) Math.abs(k) * mr;
        c.save();
        if (phase > 0.5) c.scale(-1f, 1f, x, y); // waning: lit on the left
        path.reset();
        path.moveTo(x, y - mr);
        path.arcTo(new RectF(x - mr, y - mr, x + mr, y + mr), -90, 180);
        RectF term = new RectF(x - rx, y - mr, x + rx, y + mr);
        path.arcTo(term, 90, k > 0 ? -180 : 180);
        path.close();
        p.setShader(new RadialGradient(x - mr * 0.3f, y - mr * 0.3f, mr * 1.5f, Color.parseColor("#FFF4D2"), Color.parseColor("#D9BE7A"), Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        c.restore();

        c.restoreToCount(save);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.08f);
        p.setShader(Deco.goldShader(x - r, y - r, x + r, y + r));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    private void star(Canvas c, float x, float y, float s) {
        path.reset();
        path.moveTo(x, y - s);
        path.lineTo(x + s * 0.28f, y - s * 0.28f);
        path.lineTo(x + s, y);
        path.lineTo(x + s * 0.28f, y + s * 0.28f);
        path.lineTo(x, y + s);
        path.lineTo(x - s * 0.28f, y + s * 0.28f);
        path.lineTo(x - s, y);
        path.lineTo(x - s * 0.28f, y - s * 0.28f);
        path.close();
        c.drawPath(path, p);
    }
}
