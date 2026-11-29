package uk.jlewis.iconswap;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.Gravity;
import android.widget.EditText;

import java.util.Random;

/**
 * A page from a fine notebook: ivory paper with a little grain, faint ruled
 * lines that the writing sits on, a red margin rule, a gilt edge and a ribbon.
 */
public class NotebookPage extends EditText {

    static final int PAPER = Color.parseColor("#F5EEDC");
    private final Paint rule = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint margin = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grain = new Paint();
    private final Paint gilt = new Paint();
    private final Paint ribbon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint();
    private final Rect r = new Rect();
    private final float marginX;
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String heading = "";

    void setHeading(String h) { heading = h == null ? "" : h; invalidate(); }

    void setInk(android.graphics.Typeface tf, int ink) {
        setTypeface(tf);
        setTextColor(ink);
        head.setTypeface(tf);
        head.setColor(ink);
    }

    public NotebookPage(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        marginX = 52 * d;
        setBackground(null);
        setGravity(Gravity.TOP | Gravity.START);
        setPadding(Math.round(marginX + 10 * d), Math.round(64 * d), Math.round(26 * d), Math.round(48 * d));
        setTextSize(27);
        setLineSpacing(10 * d, 1f);
        setIncludeFontPadding(false);

        rule.setColor(Color.argb(95, 112, 140, 168));
        rule.setStrokeWidth(Math.max(1f, d * 0.8f));
        margin.setColor(Color.argb(120, 196, 72, 72));
        margin.setStrokeWidth(Math.max(1f, d * 0.8f));
        ribbon.setColor(Color.parseColor("#6E1F2A"));

        // paper grain: a soft speckle tile
        Bitmap tile = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888);
        Random rnd = new Random(7);
        for (int y = 0; y < 160; y++)
            for (int x = 0; x < 160; x++) {
                int a = rnd.nextInt(100) < 22 ? rnd.nextInt(14) : 0;
                tile.setPixel(x, y, Color.argb(a, 120, 100, 70));
            }
        grain.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float d = getResources().getDisplayMetrics().density;
        gilt.setShader(new LinearGradient(w - 5 * d, 0, w, 0,
                new int[]{Color.argb(0, 212, 175, 95), Deco.GOLD, Deco.GOLD_DARK}, null, Shader.TileMode.CLAMP));
        shade.setShader(new RadialGradient(w / 2f, h * 0.35f, Math.max(w, h) * 0.85f,
                Color.TRANSPARENT, Color.argb(40, 120, 90, 40), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        int sy = getScrollY(), w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;

        // paper
        c.drawColor(PAPER);
        c.save();
        c.translate(0, sy);
        c.drawRect(0, 0, w, h, grain);
        c.drawRect(0, 0, w, h, shade);
        c.restore();

        // ruled lines: on each line of writing, then on down the page
        int lh = getLineHeight();
        float last = 0;
        int n = getLineCount();
        for (int i = 0; i < n; i++) {
            int base = getLineBounds(i, r);
            float y = base + d * 4;
            c.drawLine(d * 10, y, w - d * 10, y, rule);
            last = y;
        }
        if (n == 0) last = getPaddingTop() + lh * 0.75f;
        for (float y = last + lh; y < sy + h; y += lh) c.drawLine(d * 10, y, w - d * 10, y, rule);
        // the date, written at the head of the page, with its own rule
        c.drawLine(d * 10, getPaddingTop() - d * 14, w - d * 10, getPaddingTop() - d * 14, rule);
        head.setTextSize(getTextSize() * 0.8f);
        c.drawText(heading, marginX + d * 10, getPaddingTop() - d * 20, head);

        // margin: two fine red rules
        float bottom = Math.max(sy + h, getLayout() != null ? getLayout().getHeight() + getPaddingTop() + getPaddingBottom() : h);
        c.drawLine(marginX, 0, marginX, bottom, margin);
        c.drawLine(marginX + d * 3, 0, marginX + d * 3, bottom, margin);

        super.onDraw(c);

        // gilt edge and ribbon stay put while the page scrolls
        c.save();
        c.translate(0, sy);
        c.drawRect(w - 5 * d, 0, w, h, gilt);
        float rx = w - 46 * d, rw = 14 * d, rh = 96 * d;
        Path p = new Path();
        p.moveTo(rx, 0);
        p.lineTo(rx + rw, 0);
        p.lineTo(rx + rw, rh);
        p.lineTo(rx + rw / 2f, rh - 7 * d);
        p.lineTo(rx, rh);
        p.close();
        c.drawPath(p, ribbon);
        c.restore();
    }
}
