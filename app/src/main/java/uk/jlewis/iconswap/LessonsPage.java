package uk.jlewis.iconswap;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * One screen for every subject: a gold "My lessons" button, then a button per subject, always in the same
 * place with its own colour and picture. Tapping one shows that subject's screen here, in place of the buttons.
 */
final class LessonsPage extends LinearLayout {
    interface Opener {
        /** Opens the My lessons page at a subject, or at its first screen when the id is null. */
        void lesson(String subjectId);
        /** Starts one of the lessons that Claude gives in a chat (see Lessons.SUBJECTS). */
        void start(String lessonId);
    }

    private static final int CREAM = Color.rgb(255, 246, 225);
    private static final int SOFT = Color.argb(215, 243, 221, 164);

    private final Context ctx;
    private final Opener opener;
    private SubjectPage subject;   // null = the buttons are showing
    private int seen = -1;

    LessonsPage(Context c, Opener opener) {
        super(c);
        ctx = c;
        this.opener = opener;
        setOrientation(VERTICAL);
        draw();
    }

    private int dp(int v) { return Ui.dp(ctx, v); }

    /** Brings the figures up to date without losing his place (or an answer he is typing). */
    void freshen() { if (subject == null) draw(); else subject.freshen(); }

    /** One step back: from cards to the subject, from the subject to the buttons. False if already at the buttons. */
    boolean back() {
        if (subject == null) return false;
        if (!subject.stepBack()) close();
        else top();
        return true;
    }

    /** Home was pressed: show the buttons next time, unless he is part way through a test. */
    void reset() { if (subject != null && !subject.testing()) close(); }

    private void close() { subject = null; draw(); top(); }

    private void top() { if (getParent() instanceof ScrollView) ((ScrollView) getParent()).scrollTo(0, 0); }

    void show(String id) {
        subject = new SubjectPage(ctx, id, opener, this::close);
        removeAllViews();
        setPadding(0, 0, 0, 0);
        addView(subject, new LayoutParams(-1, -2));
        top();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has || subject != null) return;   // an open subject looks after itself
        new Thread(() -> {
            boolean got = Cards.pull(ctx);
            post(() -> { if (subject == null && (got || seen != Cards.changes)) { Cards.forget(); draw(); } });
        }).start();
    }

    private void draw() {
        seen = Cards.changes;
        removeAllViews();
        setPadding(dp(18), dp(20), dp(18), dp(20));
        TextView title = tv("Lessons", 32, Deco.display(ctx), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 0, 0, dp(12));
        title.setShadowLayer(6f, 0f, 2f, Color.argb(200, 0, 0, 0));
        addView(title, new LayoutParams(-1, -2));

        LinearLayout main = new LinearLayout(ctx);
        main.setOrientation(VERTICAL);
        main.setGravity(Gravity.CENTER);
        main.setMinimumHeight(dp(72));
        main.setPadding(dp(14), dp(12), dp(14), dp(12));
        main.setBackground(Ui.box(ctx, Color.argb(235, 212, 175, 95), 0, 16));
        TextView a = tv("My lessons", 20, Deco.text(ctx), Color.rgb(28, 22, 14)), b = tv("What\u2019s next and how far I\u2019ve got", 14, Deco.text(ctx), Color.rgb(28, 22, 14));
        a.setGravity(Gravity.CENTER);
        b.setGravity(Gravity.CENTER);
        main.addView(a);
        main.addView(b);
        main.setContentDescription("My lessons. What\u2019s next and how far I\u2019ve got.");
        main.setOnClickListener(v -> opener.lesson(null));
        addView(main, new LayoutParams(-1, -2));

        int cols = ctx.getResources().getConfiguration().screenWidthDp >= 600 ? 4 : 2;
        LinearLayout row = null;
        for (int i = 0; i < Cards.IDS.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                LayoutParams rl = new LayoutParams(-1, -2);
                rl.setMargins(0, dp(12), 0, 0);
                addView(row, rl);
            } else {
                row.addView(new View(ctx), new LayoutParams(dp(12), 1));
            }
            row.addView(tile(Cards.IDS[i]), new LayoutParams(0, dp(104), 1f));
        }
    }

    private View tile(String id) {
        LinearLayout t = new LinearLayout(ctx);
        t.setOrientation(VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        t.setBackground(Ui.box(ctx, Color.argb(190, 16, 13, 20), Color.argb(150, 212, 175, 95), 18));
        ImageView pic = new ImageView(ctx);
        pic.setImageResource(picture(id));
        pic.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable disc = Ui.box(ctx, colour(id), Deco.GOLD, 22);
        pic.setBackground(disc);
        t.addView(pic, new LayoutParams(dp(42), dp(42)));
        TextView name = tv(Cards.shortName(id), 17, Deco.text(ctx), CREAM);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setPadding(0, dp(5), 0, 0);
        t.addView(name);
        String s = status(id);
        TextView st = tv(s, 13, Deco.text(ctx), SOFT);
        st.setGravity(Gravity.CENTER);
        st.setSingleLine(true);
        t.addView(st);
        t.setContentDescription(Cards.shortName(id) + ". " + s);
        t.setOnClickListener(v -> show(id));
        return t;
    }

    private String status(String id) {
        if ("handwriting".equals(id)) {
            int n = Cards.number(ctx, id, "palmer", 1);
            return n > 78 ? "All 78 done" : "Palmer lesson " + n;
        }
        if ("spiritual".equals(id)) return "Today\u2019s paragraphs";
        int weak = 0;
        java.util.List<Cards.Card> all = Cards.deck(ctx, id).all();
        for (Cards.Card c : all) if (Cards.isWeak(ctx, id, c)) weak++;
        return all.isEmpty() ? "No cards yet" : weak == 0 ? "No weak points" : weak + (weak == 1 ? " weak point" : " weak points");
    }

    /** The same colours and pictures as the My lessons page, deepened to sit on the wood. */
    private static int colour(String id) {
        switch (id) {
            case "rhs": return Color.rgb(45, 84, 49);
            case "bhi": return Color.rgb(104, 70, 16);
            case "english": return Color.rgb(29, 69, 112);
            case "maths": return Color.rgb(132, 50, 22);
            case "business": return Color.rgb(84, 53, 108);
            case "technical-drawing": return Color.rgb(18, 82, 88);
            case "handwriting": return Color.rgb(38, 42, 66);
            default: return Color.rgb(98, 32, 48);
        }
    }

    private static int picture(String id) {
        switch (id) {
            case "rhs": return R.drawable.ic_sub_rhs;
            case "bhi": return R.drawable.ic_sub_bhi;
            case "english": return R.drawable.ic_sub_english;
            case "maths": return R.drawable.ic_sub_maths;
            case "business": return R.drawable.ic_sub_business;
            case "technical-drawing": return R.drawable.ic_sub_drawing;
            case "handwriting": return R.drawable.ic_sub_handwriting;
            default: return R.drawable.ic_sub_spiritual;
        }
    }

    private TextView tv(String text, float sp, Typeface tf, int colour) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }
}
