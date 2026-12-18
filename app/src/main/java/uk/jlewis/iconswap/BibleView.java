package uk.jlewis.iconswap;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

/**
 * "Bible reading" on the Meetings screen: every book with a tick box per chapter.
 * Tap a chapter number to read it; tap its box to tick it off.
 */
final class BibleView extends LinearLayout {
    private static final int CREAM = Color.rgb(255, 246, 225);
    private static final int SOFT = Color.argb(200, 243, 221, 164);

    private final Context ctx;
    private final Set<Integer> open = new HashSet<>();
    private int seen = -1;

    BibleView(Context c) {
        super(c);
        ctx = c;
        setOrientation(VERTICAL);
        int nx = Bible.next(c);
        if (nx >= 0) open.add(Bible.bookOf(nx));   // the book you're in starts opened
        draw();
    }

    private int dp(int v) { return Ui.dp(ctx, v); }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && seen != Bible.changes) draw();   // back from reading a chapter
    }

    private void draw() {
        seen = Bible.changes;
        removeAllViews();

        TextView title = tv("Bible reading", 26, Deco.display(ctx), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(26), 0, 0);
        shade(title);
        addView(title, new LayoutParams(-1, -2));
        int done = Bible.doneCount(ctx);
        TextView sub = tv(String.format(java.util.Locale.UK, "%,d of %,d chapters \u00b7 %d%%", done, Bible.TOTAL,
                Math.round(done * 100f / Bible.TOTAL)), 14, Deco.text(ctx), SOFT);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(10));
        shade(sub);
        addView(sub, new LayoutParams(-1, -2));

        int nx = Bible.next(ctx);
        if (nx >= 0) {
            LinearLayout c = card();
            c.addView(tv("Next to read", 13, Deco.text(ctx), SOFT));
            c.addView(tv(Bible.name(nx) + "  \u203a", 22, Deco.text(ctx), CREAM));
            c.setOnClickListener(v -> read(nx));
            c.setOnLongClickListener(v -> { jwLibrary(nx); return true; });
            addView(c, new LayoutParams(-1, -2));
        }

        for (int b = 0; b < Bible.BOOKS.length; b++) {
            if (b == 0 || b == 39) {
                TextView part = tv(b == 0 ? "Hebrew-Aramaic Scriptures" : "Christian Greek Scriptures", 13, Deco.text(ctx), Deco.GOLD);
                part.setLetterSpacing(0.08f);
                part.setPadding(dp(4), dp(18), 0, dp(4));
                shade(part);
                addView(part, new LayoutParams(-1, -2));
            }
            addView(book(b), lp(6));
        }

        TextView hint = tv("Tap a number to read the chapter \u00b7 tap its box to tick it \u00b7 press and hold to open in JW Library",
                12, Deco.text(ctx), Color.argb(170, 243, 221, 164));
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(12), 0, 0);
        shade(hint);
        addView(hint, new LayoutParams(-1, -2));
    }

    private View book(int b) {
        LinearLayout c = card();
        int n = Bible.CHAPTERS[b], d = Bible.doneInBook(ctx, b);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = tv(Bible.BOOKS[b], 18, Deco.text(ctx), d == n ? Deco.GOLD_LIGHT : CREAM);
        head.addView(name, new LayoutParams(0, -2, 1f));
        head.addView(tv(d == n ? "\u2713 " + n : d + " / " + n, 14, Deco.text(ctx), d == n ? Deco.GOLD : SOFT));
        head.addView(tv(open.contains(b) ? "  \u25b4" : "  \u25be", 14, Deco.text(ctx), SOFT));
        c.addView(head);

        // thin progress line
        FrameLayout track = new FrameLayout(ctx);
        track.setBackground(Ui.box(ctx, Color.argb(70, 255, 255, 255), 0, 99));
        View fill = new View(ctx);
        fill.setBackground(Ui.box(ctx, Deco.GOLD, 0, 99));
        track.addView(fill, new FrameLayout.LayoutParams(0, -1));
        LayoutParams tl = new LayoutParams(-1, dp(3));
        tl.setMargins(0, dp(6), 0, 0);
        c.addView(track, tl);
        track.post(() -> {
            FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) fill.getLayoutParams();
            fl.width = Math.round(track.getWidth() * (d / (float) n));
            fill.setLayoutParams(fl);
        });

        head.setPadding(0, dp(4), 0, dp(4));
        head.setOnClickListener(v -> { if (!open.remove(b)) open.add(b); draw(); });

        if (open.contains(b)) {
            int perRow = 5;
            LinearLayout row = null;
            for (int ch = 1; ch <= n; ch++) {
                if ((ch - 1) % perRow == 0) {
                    row = new LinearLayout(ctx);
                    row.setOrientation(HORIZONTAL);
                    LayoutParams rl = new LayoutParams(-1, -2);
                    rl.setMargins(0, dp(10), 0, 0);
                    c.addView(row, rl);
                }
                row.addView(chapter(Bible.index(b, ch), ch), new LayoutParams(0, dp(40), 1f));
            }
            for (int k = n % perRow; k != 0 && k < perRow; k++) row.addView(new View(ctx), new LayoutParams(0, dp(40), 1f));
        }
        return c;
    }

    private View chapter(int idx, int ch) {
        boolean on = Bible.isDone(ctx, idx);
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(HORIZONTAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);

        TextView box = new TextView(ctx);
        box.setGravity(Gravity.CENTER);
        box.setText(on ? "\u2713" : "");
        box.setTextSize(15);
        box.setTypeface(Typeface.DEFAULT_BOLD);
        box.setTextColor(Color.rgb(28, 22, 14));
        box.setBackground(Ui.box(ctx, on ? Deco.GOLD : Color.argb(60, 255, 255, 255), Color.argb(190, 212, 175, 95), 6));
        box.setOnClickListener(v -> {
            Bible.set(ctx, idx, !on);
            draw();
        });
        cell.addView(box, new LayoutParams(dp(26), dp(26)));

        TextView num = tv(String.valueOf(ch), 16, Deco.text(ctx), on ? SOFT : CREAM);
        num.setPadding(dp(7), dp(6), dp(4), dp(6));
        num.setOnClickListener(v -> read(idx));
        num.setOnLongClickListener(v -> { jwLibrary(idx); return true; });
        cell.addView(num, new LayoutParams(0, -2, 1f));
        return cell;
    }

    private void read(int idx) {
        Intent i = new Intent(ctx, ReaderActivity.class);
        i.putExtra("url", Bible.url(idx));
        i.putExtra("bible", idx);
        ctx.startActivity(i);
    }

    private void jwLibrary(int idx) {
        try {
            ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Bible.jwLibraryUrl(idx))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Toast.makeText(ctx, "Opening " + Bible.name(idx) + ". Tick it here when you've read it.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            read(idx);
        }
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        c.setBackground(Ui.box(ctx, Color.argb(185, 16, 13, 20), Color.argb(140, 212, 175, 95), 16));
        return c;
    }

    private LayoutParams lp(int top) {
        LayoutParams l = new LayoutParams(-1, -2);
        l.setMargins(0, dp(top), 0, 0);
        return l;
    }

    private TextView tv(String text, float sp, Typeface tf, int colour) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }

    private static void shade(TextView t) { t.setShadowLayer(6f, 0f, 2f, Color.argb(200, 0, 0, 0)); }
}
