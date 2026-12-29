package uk.jlewis.iconswap;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A study subject's screen, opened from the Lessons screen: where I am, weak points first, one big "Test myself"
 * button, and Read mode underneath. Handwriting adds the next Palmer lesson; Spiritual adds
 * today's paragraphs and has no scores. RHS keeps the plant spelling quiz.
 */
final class SubjectPage extends LinearLayout {
    private static final int CREAM = Color.rgb(255, 246, 225);
    private static final int SOFT = Color.argb(200, 243, 221, 164);
    private static final int AMBER = Color.rgb(240, 180, 90);
    private static final int GREEN = Color.rgb(150, 205, 140);
    private static final int ROUND = 10;
    private static final String PALMER_URL = "https://claude.ai/artifact/6kjpoXcYUh1h26eKiCDm1F";

    private final Context ctx;
    private final String id;
    private final LessonsPage.Opener opener;
    private final Runnable close;
    private String mode = "home";           // home, read, test, done, plants
    private List<Cards.Card> round = new ArrayList<>();
    private int pos, right;
    private boolean shown;
    private String typed = "";
    private String verdict = "";            // "", "right", "wrong" (auto-marked) or "self"
    private final List<String> missed = new ArrayList<>();
    private int seen = -1;

    SubjectPage(Context c, String subjectId, LessonsPage.Opener opener, Runnable close) {
        super(c);
        ctx = c;
        id = subjectId;
        this.opener = opener;
        this.close = close;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(20), dp(18), dp(28));
        draw();
    }

    private int dp(int v) { return Ui.dp(ctx, v); }
    boolean testing() { return "test".equals(mode); }

    /** Figures may have changed (another day, another device). Leaves reading and tests alone. */
    void freshen() { if ("home".equals(mode)) draw(); }

    /** From cards, a test or the plants back to the subject's first view. False if already there. */
    boolean stepBack() {
        if ("home".equals(mode)) return false;
        mode = "home";
        draw();
        return true;
    }

    private boolean spiritual() { return "spiritual".equals(id); }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) return;
        new Thread(() -> {
            boolean got = Cards.pull(ctx);
            post(() -> { if ((got || seen != Cards.changes) && !"test".equals(mode)) { Cards.forget(); draw(); } });
        }).start();
    }

    // ------------------------------------------------------------------ screens

    private void draw() {
        seen = Cards.changes;
        removeAllViews();
        if ("plants".equals(mode)) { drawPlants(); return; }
        Cards.Deck d = Cards.deck(ctx, id);
        List<Cards.Card> all = d.all();

        if ("home".equals(mode)) {
            TextView b = tv("\u2039  All lessons", 16, Deco.text(ctx), Deco.GOLD_LIGHT);
            b.setMinHeight(dp(44));
            b.setGravity(Gravity.CENTER_VERTICAL);
            shade(b);
            b.setOnClickListener(v -> close.run());
            addView(b, new LayoutParams(-2, -2));
        }

        // header
        TextView title = tv(Cards.shortName(id), 32, Deco.display(ctx), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        shade(title);
        addView(title, new LayoutParams(-1, -2));
        if (!d.where.isEmpty()) {
            TextView where = tv(d.where, 14, Deco.text(ctx), CREAM);
            where.setGravity(Gravity.CENTER);
            where.setPadding(dp(6), dp(4), dp(6), 0);
            shade(where);
            addView(where, new LayoutParams(-1, -2));
        }
        int weak = 0;
        if (!spiritual()) for (Cards.Card c : all) if (Cards.isWeak(ctx, id, c)) weak++;
        TextView count = tv(all.isEmpty() ? "No cards yet"
                : all.size() + (all.size() == 1 ? " card" : " cards") + (spiritual() ? "" : ", " + weak + " weak"), 13, Deco.text(ctx), SOFT);
        count.setGravity(Gravity.CENTER);
        count.setPadding(0, dp(4), 0, dp(12));
        shade(count);
        addView(count, new LayoutParams(-1, -2));

        switch (mode) {
            case "read": drawRead(d); break;
            case "test": drawTest(); break;
            case "done": drawDone(); break;
            default: drawHome(d, all); break;
        }
    }

    private void drawHome(Cards.Deck d, List<Cards.Card> all) {
        if (spiritual()) spiritualToday(all);
        if ("handwriting".equals(id)) palmer();

        boolean taught = MyLessons.tab(id) != null;
        if (taught) {
            addView(bigButton("Open my lesson", v -> opener.lesson(id)), lp(0));
            addView(new View(ctx), new LayoutParams(1, dp(14)));
        }

        if (all.isEmpty()) {
            LinearLayout c = card();
            c.addView(tv("No cards yet", 20, Deco.text(ctx), CREAM));
            if (!d.about.isEmpty()) { TextView t = tv(d.about, 14, Deco.text(ctx), SOFT); t.setPadding(0, dp(8), 0, 0); c.addView(t); }
            for (Cards.Section s : d.sections) for (String n : s.notes) { TextView t = tv(n, 13, Deco.text(ctx), SOFT); t.setPadding(0, dp(6), 0, 0); c.addView(t); }
            addView(c, lp(0));
        } else {
            // weak points first
            if (!spiritual()) {
                LinearLayout w = card();
                List<Cards.Card> weak = new ArrayList<>();
                for (Cards.Card c : all) if (Cards.isWeak(ctx, id, c)) weak.add(c);
                w.addView(tv("Weak points", 13, Deco.text(ctx), Deco.GOLD));
                if (weak.isEmpty()) {
                    w.addView(tv("No weak points yet", 17, Deco.text(ctx), CREAM));
                } else {
                    for (int i = 0; i < Math.min(5, weak.size()); i++) {
                        TextView t = tv("", 16, Deco.text(ctx), CREAM);
                        t.setText(md("\u2022 " + weak.get(i).q));
                        t.setPadding(0, dp(3), 0, dp(3));
                        w.addView(t);
                    }
                    if (weak.size() > 5) w.addView(tv("and " + (weak.size() - 5) + " more", 13, Deco.text(ctx), SOFT));
                }
                addView(w, lp(0));
            }
            // one gold button a screen: the lesson, where there is one
            if (taught) {
                TextView t = (TextView) small("Test myself", v -> startTest(all));
                t.setTextSize(18);
                t.setMinHeight(dp(56));
                addView(t, lp(14));
            } else {
                addView(bigButton(spiritual() ? "Go through the cards" : "Test myself", v -> startTest(all)), lp(14));
            }
        }

        // quieter options
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        if (!all.isEmpty()) row.addView(small("Read all cards", v -> { mode = "read"; draw(); }), weight());
        if ("rhs".equals(id)) row.addView(small("Spell plant names", v -> { mode = "plants"; draw(); }), weight());
        if (row.getChildCount() > 0) addView(row, lp(12));

        // the lessons that Claude gives in a chat, not on the My lessons page
        LinearLayout chat = new LinearLayout(ctx);
        if (spiritual()) {
            chat.addView(small("Start Bible study", v -> opener.start("bible")), weight());
            chat.addView(small("Start ministry drill", v -> opener.start("ministry")), weight());
        } else if ("business".equals(id)) {
            chat.addView(small("Start conversation role-play", v -> opener.start("roleplay")), weight());
        }
        if (chat.getChildCount() > 0) addView(chat, lp(8));

        if (CourseText.has(ctx, id)) courseText();

        TextView replace = tv("Replace this subject\u2019s card file", 13, Deco.text(ctx), Color.argb(170, 243, 221, 164));
        replace.setGravity(Gravity.CENTER);
        replace.setPadding(0, dp(16), 0, dp(4));
        shade(replace);
        replace.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, CardImportActivity.class).putExtra("pick", true)));
        addView(replace, new LayoutParams(-1, -2));
    }

    private void drawRead(Cards.Deck d) {
        addView(back(), new LayoutParams(-1, -2));
        if (!d.about.isEmpty()) {
            TextView a = tv("", 14, Deco.text(ctx), SOFT);
            a.setText(md(d.about));
            a.setPadding(dp(4), dp(8), dp(4), 0);
            shade(a);
            addView(a, new LayoutParams(-1, -2));
        }
        for (Cards.Section s : d.sections) {
            if (s.cards.isEmpty() && s.notes.isEmpty()) continue;
            if (!s.name.isEmpty()) {
                TextView h = tv(s.name, 20, Deco.display(ctx), Deco.GOLD);
                h.setPadding(dp(4), dp(20), 0, dp(2));
                shade(h);
                addView(h, new LayoutParams(-1, -2));
            }
            for (String n : s.notes) { TextView t = tv(n, 13, Deco.text(ctx), SOFT); t.setPadding(dp(4), dp(4), 0, 0); shade(t); addView(t); }
            for (Cards.Card c : s.cards) {
                LinearLayout k = card();
                TextView q = tv("", 17, Deco.text(ctx), Deco.GOLD_LIGHT);
                q.setText(md(c.q));
                k.addView(q);
                TextView a = tv("", 16, Deco.text(ctx), CREAM);
                a.setText(md(c.a));
                a.setPadding(0, dp(6), 0, 0);
                k.addView(a);
                if (!spiritual() && Cards.isWeak(ctx, id, c)) k.addView(tv("weak point", 12, Deco.text(ctx), AMBER));
                addView(k, lp(8));
            }
        }
        addView(back(), lp(14));
    }

    private void startTest(List<Cards.Card> all) {
        List<Cards.Card> ordered = spiritual() ? new ArrayList<>(all) : Cards.order(ctx, id, all);
        round = ordered.subList(0, spiritual() ? ordered.size() : Math.min(ROUND, ordered.size()));
        round = new ArrayList<>(round);
        pos = 0; right = 0; shown = false; typed = ""; verdict = "";
        missed.clear();
        mode = "test";
        draw();
    }

    private void drawTest() {
        if (pos >= round.size()) { mode = "done"; drawDone(); return; }
        Cards.Card c = round.get(pos);
        TextView prog = tv("Card " + (pos + 1) + " of " + round.size() + (c.section.isEmpty() ? "" : " \u00b7 " + c.section), 13, Deco.text(ctx), SOFT);
        shade(prog);
        addView(prog, new LayoutParams(-1, -2));
        LinearLayout k = card();
        TextView q = tv("", 23, Deco.text(ctx), Deco.GOLD_LIGHT);
        q.setText(md(c.q));
        k.addView(q);

        if (!shown) {
            EditText in = new EditText(ctx);
            in.setHint("Type your answer");
            in.setText(typed);
            in.setTextSize(18);
            in.setTypeface(Deco.text(ctx));
            in.setTextColor(CREAM);
            in.setHintTextColor(Color.argb(110, 243, 221, 164));
            in.setMinLines(2);
            in.setMaxLines(6);
            in.setGravity(Gravity.TOP | Gravity.START);
            // no suggestions or autocorrect, so spelling and names are really tested
            in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            in.setBackground(Ui.box(ctx, Color.argb(120, 0, 0, 0), Color.argb(150, 212, 175, 95), 12));
            in.setPadding(dp(14), dp(10), dp(14), dp(10));
            LayoutParams il = new LayoutParams(-1, -2);
            il.setMargins(0, dp(14), 0, 0);
            k.addView(in, il);
            if (c.q.indexOf('\u00d7') >= 0 || c.a.indexOf('\u00d7') >= 0) {
                TextView hx = tv("Type an ordinary x for the \u00d7 sign.", 12, Deco.text(ctx), SOFT);
                hx.setPadding(0, dp(6), 0, 0);
                k.addView(hx);
            }
            addView(k, lp(6));
            addView(bigButton("Check my answer", v -> check(in, c)), lp(14));
            TextView skip = tv("I don\u2019t know \u2013 show me", 14, Deco.text(ctx), SOFT);
            skip.setGravity(Gravity.CENTER);
            skip.setPadding(0, dp(12), 0, 0);
            shade(skip);
            skip.setOnClickListener(v -> {
                typed = "";
                shown = true;
                if (spiritual()) verdict = "self";
                else { verdict = "wrong"; Cards.mark(ctx, id, c, false); missed.add(plain(c.q)); }
                draw();
            });
            addView(skip, new LayoutParams(-1, -2));
        } else {
            List<String> keys = Answer.keyWords(c.a);
            List<String> used = Answer.used(keys, typed);
            if (!typed.isEmpty()) {
                TextView yl = tv("You wrote", 12, Deco.text(ctx), SOFT);
                yl.setPadding(0, dp(12), 0, 0);
                k.addView(yl);
                k.addView(tv(typed, 17, Deco.text(ctx), CREAM));
            }
            View rule = new View(ctx);
            rule.setBackgroundColor(Color.argb(90, 212, 175, 95));
            LayoutParams rl = new LayoutParams(-1, Math.max(1, dp(1)));
            rl.setMargins(0, dp(12), 0, dp(8));
            k.addView(rule, rl);
            k.addView(tv("Answer", 12, Deco.text(ctx), SOFT));
            TextView a = tv("", 18, Deco.text(ctx), CREAM);
            a.setText(Answer.highlight(md(c.a), used, GREEN));
            k.addView(a);
            if ("right".equals(verdict)) k.addView(note("Right. Marked as got it.", GREEN));
            else if ("wrong".equals(verdict) && !typed.isEmpty()) k.addView(note("Not quite. Marked as missed.", AMBER));
            else if ("self".equals(verdict) && !typed.isEmpty() && !keys.isEmpty() && !spiritual())
                k.addView(note("You used " + used.size() + " of " + keys.size() + " key words (shown in green). Did you get the point?", SOFT));
            addView(k, lp(6));

            if (spiritual() || !"self".equals(verdict)) {
                addView(bigButton(pos + 1 < round.size() ? "Next card" : "Finish", v -> next()), lp(14));
            } else {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(HORIZONTAL);
                row.addView(colourButton("Missed", Color.argb(200, 150, 60, 50), v -> answer(c, false)), new LayoutParams(0, dp(56), 1f));
                row.addView(new View(ctx), new LayoutParams(dp(10), 1));
                row.addView(colourButton("Got it", Color.argb(220, 70, 120, 70), v -> answer(c, true)), new LayoutParams(0, dp(56), 1f));
                addView(row, lp(14));
            }
        }
        TextView stop = tv("Stop here", 13, Deco.text(ctx), SOFT);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(0, dp(16), 0, 0);
        shade(stop);
        stop.setOnClickListener(v -> {
            int answered = shown && !"self".equals(verdict) ? pos + 1 : pos;
            round = new ArrayList<>(round.subList(0, answered));
            mode = round.isEmpty() ? "home" : "done";
            draw();
        });
        addView(stop, new LayoutParams(-1, -2));
    }

    private TextView note(String text, int colour) {
        TextView t = tv(text, 14, Deco.text(ctx), colour);
        t.setPadding(0, dp(10), 0, 0);
        return t;
    }

    /** Checks a typed answer: exact for numbers and short answers, otherwise shows key words and lets him judge. */
    private void check(EditText in, Cards.Card c) {
        typed = in.getText().toString().trim();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(in.getWindowToken(), 0);
        if (typed.isEmpty()) return;
        shown = true;
        if (spiritual()) { verdict = "self"; draw(); return; }
        Boolean auto = Answer.autoMark(typed, c.a);
        if (auto == null) verdict = "self";
        else {
            verdict = auto ? "right" : "wrong";
            Cards.mark(ctx, id, c, auto);
            if (auto) right++; else missed.add(plain(c.q));
        }
        draw();
    }

    private void next() {
        pos++;
        shown = false;
        typed = "";
        verdict = "";
        draw();
    }

    private void answer(Cards.Card c, boolean ok) {
        Cards.mark(ctx, id, c, ok);
        if (ok) right++; else missed.add(plain(c.q));
        next();
    }

    private void drawDone() {
        LinearLayout k = card();
        if (spiritual()) {
            k.addView(tv("That\u2019s this week\u2019s cards.", 20, Deco.text(ctx), CREAM));
        } else {
            k.addView(tv(right + " of " + round.size(), 34, Deco.display(ctx), right == round.size() ? GREEN : Deco.GOLD_LIGHT));
            if (missed.isEmpty()) {
                k.addView(tv(round.isEmpty() ? "" : "All of them. That\u2019s sticking.", 17, Deco.text(ctx), CREAM));
            } else {
                TextView m = tv("Missed: " + String.join(", ", missed) + ".", 16, Deco.text(ctx), CREAM);
                m.setPadding(0, dp(6), 0, 0);
                k.addView(m);
                TextView n = tv("They\u2019ll come up first next time.", 14, Deco.text(ctx), SOFT);
                n.setPadding(0, dp(6), 0, 0);
                k.addView(n);
            }
        }
        addView(k, lp(6));
        addView(bigButton("Done", v -> { mode = "home"; draw(); }), lp(14));
    }

    private void drawPlants() {
        TextView b = tv("\u2039  Back to RHS", 16, Deco.text(ctx), Deco.GOLD_LIGHT);
        b.setPadding(0, 0, 0, dp(4));
        shade(b);
        b.setOnClickListener(v -> { mode = "home"; draw(); });
        addView(b, new LayoutParams(-1, -2));
        PlantPage p = new PlantPage(ctx);
        p.setPadding(0, dp(6), 0, 0);
        addView(p, new LayoutParams(-1, -2));
    }

    // ------------------------------------------------------------------ extras

    private void spiritualToday(List<Cards.Card> all) {
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        String today = days[LocalDate.now().getDayOfWeek().getValue() - 1];
        Cards.Card plan = null;
        for (Cards.Card c : all)
            for (String t : c.tags.split(","))
                if (t.trim().equalsIgnoreCase(today)) plan = c;
        LinearLayout k = card();
        k.addView(tv("Today\u2019s paragraphs", 13, Deco.text(ctx), Deco.GOLD));
        if (plan != null) {
            TextView q = tv("", 15, Deco.text(ctx), SOFT);
            q.setText(md(plan.q.replace(": which paragraphs?", "")));
            k.addView(q);
            TextView a = tv("", 19, Deco.text(ctx), CREAM);
            a.setText(md(plan.a));
            a.setPadding(0, dp(4), 0, 0);
            k.addView(a);
        } else {
            k.addView(tv("No reading set for today. Catch up on any day you missed, ready for the meeting.", 17, Deco.text(ctx), CREAM));
        }
        addView(k, lp(0));
        addView(bigButton("Open JW Library", v -> {
            Intent i = ctx.getPackageManager().getLaunchIntentForPackage("org.jw.jwlibrary.mobile");
            if (i != null) ctx.startActivity(i);
            else Toast.makeText(ctx, "JW Library isn\u2019t installed on this device.", Toast.LENGTH_SHORT).show();
        }), lp(12));
    }

    private void palmer() {
        int n = Cards.number(ctx, id, "palmer", 1);
        LinearLayout k = card();
        k.addView(tv("Next Palmer lesson", 13, Deco.text(ctx), Deco.GOLD));
        TextView num = tv(n > 78 ? "All 78 done" : "Lesson " + n + " of 78", 24, Deco.text(ctx), CREAM);
        num.setOnClickListener(v -> setPalmer(n));
        k.addView(num);
        k.addView(tv("10 minutes with the Parker 45. Tap the number to change it.", 13, Deco.text(ctx), SOFT));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.addView(colourButton("Repeat", Color.argb(170, 60, 52, 64), v ->
                Toast.makeText(ctx, "Lesson " + n + " again next time. Repeating is normal.", Toast.LENGTH_SHORT).show()), new LayoutParams(0, dp(50), 1f));
        row.addView(new View(ctx), new LayoutParams(dp(10), 1));
        row.addView(colourButton("Done", Color.argb(220, 70, 120, 70), v -> {
            Cards.setNumber(ctx, id, "palmer", n + 1);
            Toast.makeText(ctx, n == 20 || n == 48 || n == 72 ? "Checkpoint lesson: send a photo of your writing with your reply." : "Next time: lesson " + (n + 1) + ".", Toast.LENGTH_LONG).show();
            draw();
        }), new LayoutParams(0, dp(50), 1f));
        LayoutParams rl = new LayoutParams(-1, -2);
        rl.setMargins(0, dp(12), 0, 0);
        k.addView(row, rl);
        addView(k, lp(0));
        addView(small("Open my Palmer Daily Lessons page", v -> {
            try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PALMER_URL))); } catch (Exception ignored) {}
        }), lp(10));
        addView(new View(ctx), new LayoutParams(1, dp(10)));
    }

    private void setPalmer(int current) {
        EditText in = Ui.input(ctx, "Lesson number, 1 to 78");
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(current));
        LinearLayout f = new LinearLayout(ctx);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(in, new LayoutParams(-1, -2));
        new AlertDialog.Builder(ctx)
                .setTitle("Which Palmer lesson are you on?")
                .setView(f)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        int v = Integer.parseInt(in.getText().toString().trim());
                        if (v >= 1 && v <= 79) { Cards.setNumber(ctx, id, "palmer", v); draw(); }
                    } catch (Exception ignored) {}
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** The course text underneath: carry on reading, or jump straight to a chapter. */
    private void courseText() {
        String md = CourseText.load(ctx, id);
        if (md == null) return;
        List<CourseText.Heading> heads = CourseText.headings(md);
        TextView h = tv("Course text", 22, Deco.display(ctx), Deco.GOLD);
        h.setPadding(dp(4), dp(26), 0, dp(6));
        shade(h);
        addView(h, new LayoutParams(-1, -2));
        LinearLayout k = card();
        int y = ctx.getSharedPreferences("coursetext", Context.MODE_PRIVATE).getInt("y:" + id, 0);
        k.addView(chapterRow(y > 0 ? "Carry on where I stopped" : "Start reading", -1, true));
        for (CourseText.Heading hd : heads) {
            if (hd.level == 1 && hd.index == 0) continue;   // the document title
            if (hd.level == 1) {
                TextView u = tv(hd.text, 13, Deco.text(ctx), Deco.GOLD);
                u.setLetterSpacing(0.05f);
                u.setPadding(0, dp(14), 0, dp(2));
                k.addView(u);
            } else if (hd.level == 2) {
                k.addView(chapterRow(hd.text, hd.index, false));
            }
        }
        TextView tip = tv("Inside, tap Contents to jump to any section.", 12, Deco.text(ctx), SOFT);
        tip.setPadding(0, dp(10), 0, 0);
        k.addView(tip);
        addView(k, lp(0));
    }

    private View chapterRow(String text, int heading, boolean main) {
        TextView t = tv(text + "  \u203a", main ? 17 : 16, Deco.text(ctx), main ? Deco.GOLD_LIGHT : CREAM);
        t.setPadding(0, dp(9), 0, dp(9));
        t.setOnClickListener(v -> ctx.startActivity(new Intent(ctx, CourseTextActivity.class)
                .putExtra("subject", id).putExtra("heading", heading)));
        return t;
    }

    // ------------------------------------------------------------------ small pieces

    private View back() {
        TextView b = tv("\u2039  Back", 16, Deco.text(ctx), Deco.GOLD_LIGHT);
        b.setPadding(0, dp(4), 0, dp(4));
        shade(b);
        b.setOnClickListener(v -> { mode = "home"; draw(); });
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(16));
        c.setBackground(Ui.box(ctx, Color.argb(190, 16, 13, 20), Color.argb(150, 212, 175, 95), 18));
        return c;
    }

    private View bigButton(String label, OnClickListener l) {
        TextView t = tv(label, 18, Deco.text(ctx), Color.rgb(28, 22, 14));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(56));
        t.setBackground(Ui.box(ctx, Color.argb(235, 212, 175, 95), 0, 16));
        t.setOnClickListener(l);
        return t;
    }

    private View colourButton(String label, int fill, OnClickListener l) {
        TextView t = tv(label, 17, Deco.text(ctx), CREAM);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.box(ctx, fill, 0, 14));
        t.setOnClickListener(l);
        return t;
    }

    private View small(String label, OnClickListener l) {
        TextView t = tv(label, 13, Deco.text(ctx), Deco.GOLD_LIGHT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(10), dp(6), dp(10));
        t.setBackground(Ui.box(ctx, Color.argb(130, 16, 13, 20), Color.argb(110, 212, 175, 95), 12));
        t.setOnClickListener(l);
        return t;
    }

    private LayoutParams weight() {
        LayoutParams l = new LayoutParams(0, -2, 1f);
        l.setMargins(dp(3), 0, dp(3), 0);
        return l;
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

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");
    private static final Pattern ITAL = Pattern.compile("(?<![*\\w])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![*\\w])");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");

    /** Light Markdown: **bold**, *italic*, `code` (shown plain) and "- " bullets. */
    static CharSequence md(String s) {
        if (s == null) return "";
        String t = s.replaceAll("(?m)^\\s*[-*]\\s+", "\u2022 ");
        SpannableStringBuilder b = new SpannableStringBuilder(t);
        apply(b, CODE, -1);
        apply(b, BOLD, Typeface.BOLD);
        apply(b, ITAL, Typeface.ITALIC);
        return b;
    }

    private static void apply(SpannableStringBuilder b, Pattern p, int style) {
        while (true) {
            Matcher m = p.matcher(b.toString());
            if (!m.find()) return;
            String inner = m.group(1);
            b.replace(m.start(), m.end(), inner);
            if (style >= 0) b.setSpan(new StyleSpan(style), m.start(), m.start() + inner.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static String plain(String s) {
        String p = s.replace("**", "").replace("*", "").replace("`", "");
        return p.length() > 48 ? p.substring(0, 46) + "\u2026" : p;
    }
}
