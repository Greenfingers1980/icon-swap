package uk.jlewis.iconswap;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen 5: the plant quiz.
 *   Describe it: you see the botanical name and say what you know, then check the card.
 *   Spell it: you see the common name and a clue, and type the botanical name.
 *   Name it: you see the description and recall the names.
 */
final class PlantPage extends LinearLayout {
    private static final int CREAM = Color.rgb(255, 246, 225);
    private static final int SOFT = Color.argb(200, 243, 221, 164);
    private static final int AMBER = Color.rgb(240, 180, 90);
    private static final int GREEN = Color.rgb(150, 205, 140);

    private final Context ctx;
    private Plants.Plant cur;
    private boolean shown;
    private String spellResult;      // null until checked
    private String typed = "";
    private int right, done;          // this sitting

    PlantPage(Context c) {
        super(c);
        ctx = c;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(20), dp(18), dp(24));
        next();
    }

    private int dp(int v) { return Ui.dp(ctx, v); }

    private void next() {
        cur = Plants.pick(ctx, Plants.mode(ctx), cur == null ? null : cur.key());
        shown = false;
        spellResult = null;
        typed = "";
        draw();
    }

    // ------------------------------------------------------------------ drawing

    private void draw() {
        removeAllViews();
        String mode = Plants.mode(ctx);
        List<Plants.Plant> deck = Plants.deck(ctx);

        TextView title = tv("Plants", 32, Deco.display(ctx), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        shade(title);
        addView(title, new LayoutParams(-1, -2));
        lastCount = deck.size();
        String from = "charter".equals(Plants.deckChoice(ctx)) ? " from your charter" : "";
        TextView sub = tv(deck.size() + (deck.size() == 1 ? " plant" : " plants") + from + " \u00b7 " + Plants.known(ctx, mode, deck) + " known",
                14, Deco.text(ctx), SOFT);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(2), 0, dp(12));
        shade(sub);
        addView(sub, new LayoutParams(-1, -2));

        // mode chips
        LinearLayout chips = new LinearLayout(ctx);
        chips.setOrientation(HORIZONTAL);
        chips.setGravity(Gravity.CENTER);
        chips.addView(chip("Describe it", Plants.DESCRIBE, mode), chipLp());
        chips.addView(chip("Spell it", Plants.SPELL, mode), chipLp());
        chips.addView(chip("Name it", Plants.NAME, mode), chipLp());
        addView(chips, new LayoutParams(-1, -2));

        LinearLayout card = card();
        LayoutParams clp = new LayoutParams(-1, -2);
        clp.setMargins(0, dp(14), 0, 0);
        addView(card, clp);

        if (cur == null) {
            if (!Plants.canReadCalendar(ctx)) {
                card.addView(tv("Your plants come from the \u201cPlant names to learn\u201d table in your Education Charter, through your Google Calendar. Allow calendar access so this screen can read them.",
                        16, Deco.text(ctx), CREAM));
                card.addView(bigButton("Allow calendar access", v -> {
                    if (ctx instanceof android.app.Activity)
                        ((android.app.Activity) ctx).requestPermissions(new String[]{android.Manifest.permission.READ_CALENDAR}, 7311);
                }), btnLp());
            } else {
                card.addView(tv("No plants yet. They appear here once your RHS lessons add them to the \u201cPlant names to learn\u201d table in your Education Charter. Tap \u201cCheck for new plants\u201d below.",
                        16, Deco.text(ctx), CREAM));
            }
        } else if (Plants.SPELL.equals(mode)) {
            drawSpell(card);
        } else if (Plants.NAME.equals(mode)) {
            drawName(card);
        } else {
            drawDescribe(card);
        }

        if (done > 0) {
            TextView score = tv(right + " right out of " + done + " this time", 13, Deco.text(ctx), SOFT);
            score.setGravity(Gravity.CENTER);
            score.setPadding(0, dp(10), 0, 0);
            shade(score);
            addView(score, new LayoutParams(-1, -2));
        }

        // tools
        LinearLayout tools = new LinearLayout(ctx);
        tools.setOrientation(HORIZONTAL);
        tools.setGravity(Gravity.CENTER);
        tools.addView(smallButton("Check for new plants", v -> checkNow()), chipLp());
        tools.addView(smallButton(deckLabel(), v -> chooseDeck()), chipLp());
        LayoutParams tlp = new LayoutParams(-1, -2);
        tlp.setMargins(0, dp(16), 0, 0);
        addView(tools, tlp);
    }

    private void drawDescribe(LinearLayout card) {
        card.addView(tv("What do you know about\u2026", 14, Deco.text(ctx), SOFT));
        card.addView(botanical(cur.bot, 27), new LayoutParams(-1, -2));
        if (!shown) {
            TextView hint = tv("Say it out loud: common name, family, what kind of plant, what it looks like, how you grow it.",
                    14, Deco.text(ctx), SOFT);
            hint.setPadding(0, dp(10), 0, 0);
            card.addView(hint);
            card.addView(bigButton("Show the card", v -> { shown = true; draw(); }), btnLp());
        } else {
            details(card, true, true);
            markRow(card);
        }
    }

    private void drawName(LinearLayout card) {
        card.addView(tv("Which plant is this?", 14, Deco.text(ctx), SOFT));
        String clue = cur.features.isEmpty() ? cur.care : cur.features;
        TextView t = tv(clue, 18, Deco.text(ctx), CREAM);
        t.setPadding(0, dp(6), 0, 0);
        card.addView(t);
        String meta = join(cur.type, cur.family.isEmpty() ? "" : "family " + cur.family);
        if (!meta.isEmpty()) {
            TextView m = tv(meta, 14, Deco.text(ctx), SOFT);
            m.setPadding(0, dp(6), 0, 0);
            card.addView(m);
        }
        if (!shown) {
            card.addView(bigButton("Show the names", v -> { shown = true; draw(); }), btnLp());
        } else {
            View b = botanical(cur.bot, 26);
            b.setPadding(0, dp(14), 0, 0);
            card.addView(b, new LayoutParams(-1, -2));
            if (!cur.common.isEmpty()) card.addView(tv(cur.common, 18, Deco.text(ctx), Deco.GOLD_LIGHT));
            markRow(card);
        }
    }

    private void drawSpell(LinearLayout card) {
        card.addView(tv("Spell the botanical name for", 14, Deco.text(ctx), SOFT));
        TextView common = tv(cur.common.isEmpty() ? "(no common name)" : cur.common, 24, Deco.text(ctx), CREAM);
        common.setPadding(0, dp(4), 0, 0);
        card.addView(common);
        String meta = join(cur.type, cur.family.isEmpty() ? "" : "family " + cur.family);
        if (!meta.isEmpty()) card.addView(tv(meta, 14, Deco.text(ctx), SOFT));
        if (spellResult == null && cur.bot.indexOf('\u00d7') >= 0) {
            TextView hx = tv("This one is a hybrid: type an ordinary x for the \u00d7 sign.", 13, Deco.text(ctx), SOFT);
            hx.setPadding(0, dp(6), 0, 0);
            card.addView(hx);
        }

        if (spellResult == null) {
            EditText in = new EditText(ctx);
            in.setHint("Genus species");
            in.setText(typed);
            in.setTextSize(20);
            in.setTypeface(Typeface.create(Deco.text(ctx), Typeface.ITALIC));
            in.setTextColor(CREAM);
            in.setHintTextColor(Color.argb(110, 243, 221, 164));
            // wraps onto a second line instead of sliding the start off the screen
            in.setSingleLine(false);
            in.setMaxLines(3);
            in.setHorizontallyScrolling(false);
            // no suggestions or autocorrect, so it really tests your spelling
            in.setImeOptions(EditorInfo.IME_ACTION_DONE);
            in.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            in.setBackground(Ui.box(ctx, Color.argb(120, 0, 0, 0), Color.argb(150, 212, 175, 95), 12));
            in.setPadding(dp(14), dp(10), dp(14), dp(10));
            in.setOnEditorActionListener((v, id, e) -> {
                if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { check(in); return true; }
                return false;
            });
            LayoutParams ilp = new LayoutParams(-1, -2);
            ilp.setMargins(0, dp(14), 0, 0);
            card.addView(in, ilp);
            card.addView(bigButton("Check my spelling", v -> check(in)), btnLp());
            TextView skip = tv("I don\u2019t know \u2013 show me", 14, Deco.text(ctx), SOFT);
            skip.setGravity(Gravity.CENTER);
            skip.setPadding(0, dp(12), 0, dp(2));
            skip.setOnClickListener(v -> { typed = ""; spellResult = "skip"; mark(false); draw(); });
            card.addView(skip, new LayoutParams(-1, -2));
        } else {
            boolean ok = "right".equals(spellResult);
            TextView verdict = tv(ok ? "Spot on." : "skip".equals(spellResult) ? "Here it is:"
                            : "Not quite. Letters you added are crossed out; letters you missed are underlined.",
                    16, Deco.text(ctx), ok ? GREEN : AMBER);
            verdict.setPadding(0, dp(12), 0, dp(2));
            card.addView(verdict);
            if (!ok && !typed.isEmpty()) {
                SpannableStringBuilder ys = new SpannableStringBuilder("You wrote: ");
                int start = ys.length();
                ys.append(typed);
                boolean[] extra = Plants.extraLetters(typed, cur.bot);
                for (int k = 0; k < extra.length; k++) {
                    if (!extra[k]) continue;
                    ys.setSpan(new ForegroundColorSpan(AMBER), start + k, start + k + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    ys.setSpan(new android.text.style.StrikethroughSpan(), start + k, start + k + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                TextView you = tv("", 16, Deco.text(ctx), SOFT);
                you.setText(ys);
                card.addView(you);
                TextView correctLabel = tv("Correct:", 13, Deco.text(ctx), SOFT);
                correctLabel.setPadding(0, dp(8), 0, 0);
                card.addView(correctLabel);
            }
            card.addView(marked(cur.bot, ok || typed.isEmpty() ? null : typed), new LayoutParams(-1, -2));
            details(card, false, false);
            card.addView(bigButton("Next plant", v -> next()), btnLp());
        }
    }

    private void check(EditText in) {
        typed = in.getText().toString().trim();
        if (typed.isEmpty()) return;
        boolean ok = Plants.spelledRight(typed, cur.bot);
        spellResult = ok ? "right" : "wrong";
        hideKeyboard(in);
        mark(ok);
        draw();
    }

    /** The rest of the plant's card. */
    private void details(LinearLayout card, boolean withCommon, boolean full) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setPadding(0, dp(12), 0, 0);
        if (withCommon && !cur.common.isEmpty()) box.addView(line("Common name", cur.common));
        if (!cur.family.isEmpty()) box.addView(line("Family", cur.family));
        if (!cur.type.isEmpty()) box.addView(line("Type", cur.type));
        if (full || cur.features.length() < 140) { if (!cur.features.isEmpty()) box.addView(line("Looks", cur.features)); }
        if (full && !cur.care.isEmpty()) box.addView(line("Growing", cur.care));
        if (box.getChildCount() > 0) {
            View rule = new View(ctx);
            rule.setBackgroundColor(Color.argb(90, 212, 175, 95));
            card.addView(rule, new LayoutParams(-1, Math.max(1, dp(1))));
            card.addView(box);
        }
    }

    private TextView line(String label, String value) {
        SpannableStringBuilder s = new SpannableStringBuilder();
        s.append(label).append("  ");
        s.setSpan(new ForegroundColorSpan(Deco.GOLD), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.append(value);
        TextView t = tv("", 16, Deco.text(ctx), CREAM);
        t.setText(s);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private void markRow(LinearLayout card) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.addView(bigButtonColoured("Missed it", Color.argb(200, 150, 60, 50), v -> { mark(false); next(); }),
                new LayoutParams(0, dp(52), 1f));
        View gap = new View(ctx);
        row.addView(gap, new LayoutParams(dp(10), 1));
        row.addView(bigButtonColoured("Got it", Color.argb(220, 70, 120, 70), v -> { mark(true); next(); }),
                new LayoutParams(0, dp(52), 1f));
        card.addView(row, btnLp());
    }

    private void mark(boolean ok) {
        Plants.mark(ctx, Plants.mode(ctx), cur, ok);
        done++;
        if (ok) right++;
    }

    // ------------------------------------------------------------------ adding and choosing plants

    private void addFromClipboard() {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        String text = "";
        if (cm != null && cm.hasPrimaryClip()) {
            ClipData cd = cm.getPrimaryClip();
            if (cd != null && cd.getItemCount() > 0) {
                CharSequence cs = cd.getItemAt(0).coerceToText(ctx);
                if (cs != null) text = cs.toString();
            }
        }
        List<Plants.Plant> found = Plants.parse(text);
        if (found.isEmpty()) {
            new AlertDialog.Builder(ctx)
                    .setTitle("Add plants from a lesson")
                    .setMessage("In your RHS lesson in Claude, press and hold the message with the plant names, tap Copy, then come back and tap \u201cAdd from a lesson\u201d again.\n\n"
                            + "Or share the message straight to Lewis George: Share \u2192 \u201cAdd to plant quiz\u201d.\n\n"
                            + "You can also type one in yourself.")
                    .setPositiveButton("Type one in", (d, w) -> typeOne())
                    .setNegativeButton("OK", null)
                    .show();
            return;
        }
        confirmAdd(found);
    }

    private void confirmAdd(List<Plants.Plant> found) {
        StringBuilder sb = new StringBuilder();
        for (Plants.Plant p : found) sb.append("\u2022 ").append(p.bot).append(p.common.isEmpty() ? "" : " (" + p.common + ")").append('\n');
        new AlertDialog.Builder(ctx)
                .setTitle("Add " + found.size() + (found.size() == 1 ? " plant?" : " plants?"))
                .setMessage(sb.toString().trim())
                .setPositiveButton("Add", (d, w) -> {
                    int n = Plants.addMine(ctx, found);
                    Toast.makeText(ctx, n == 0 ? "Already in your plants" : "Added " + n + (n == 1 ? " plant" : " plants"), Toast.LENGTH_SHORT).show();
                    if (cur == null) next(); else draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void typeOne() {
        LinearLayout f = new LinearLayout(ctx);
        f.setOrientation(VERTICAL);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        EditText bot = Ui.input(ctx, "Botanical name, e.g. Acer palmatum");
        EditText common = Ui.input(ctx, "Common name");
        EditText fam = Ui.input(ctx, "Family (if you know it)");
        EditText notes = Ui.input(ctx, "What it looks like / notes");
        f.addView(bot); f.addView(common); f.addView(fam); f.addView(notes);
        new AlertDialog.Builder(ctx)
                .setTitle("Add a plant")
                .setView(f)
                .setPositiveButton("Add", (d, w) -> {
                    Plants.Plant p = new Plants.Plant();
                    p.bot = bot.getText().toString().trim();
                    p.common = common.getText().toString().trim();
                    p.family = fam.getText().toString().trim();
                    p.features = notes.getText().toString().trim();
                    if (p.bot.isEmpty()) return;
                    List<Plants.Plant> l = new ArrayList<>();
                    l.add(p);
                    Plants.addMine(ctx, l);
                    Toast.makeText(ctx, "Added " + p.bot, Toast.LENGTH_SHORT).show();
                    if (cur == null) next(); else draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void myPlants() {
        List<Plants.Plant> mine = Plants.mine(ctx);
        if (mine.isEmpty()) {
            new AlertDialog.Builder(ctx)
                    .setTitle("My plants")
                    .setMessage("No plants from your lessons yet. Copy the plant names from an RHS lesson and tap \u201cAdd from a lesson\u201d.")
                    .setPositiveButton("Type one in", (d, w) -> typeOne())
                    .setNegativeButton("OK", null)
                    .show();
            return;
        }
        String[] names = new String[mine.size()];
        for (int i = 0; i < mine.size(); i++) {
            Plants.Plant p = mine.get(i);
            names[i] = p.bot + (p.common.isEmpty() ? "" : " \u2013 " + p.common)
                    + (Plants.box(ctx, Plants.mode(ctx), p) >= 3 ? "  \u2713" : "");
        }
        new AlertDialog.Builder(ctx)
                .setTitle("My plants (tap one to remove it)")
                .setItems(names, (d, w) -> {
                    Plants.Plant p = mine.get(w);
                    new AlertDialog.Builder(ctx)
                            .setMessage("Remove " + p.bot + " from your plants?")
                            .setPositiveButton("Remove", (d2, w2) -> { Plants.removeMine(ctx, p.key()); if (cur != null && cur.key().equals(p.key())) next(); else draw(); })
                            .setNegativeButton("Keep", null)
                            .show();
                })
                .setPositiveButton("Type one in", (d, w) -> typeOne())
                .setNegativeButton("Close", null)
                .show();
    }

    private String deckLabel() {
        switch (Plants.deckChoice(ctx)) {
            case "both": return "Charter + starter set";
            case "starter": return "Starter set only";
            default: return "Charter plants only";
        }
    }

    private int lastCount = -1;

    /** Ask Google to sync, then look again a few seconds later. */
    private void checkNow() {
        StudySync.nudge(ctx);
        Plants.forgetCharterCache();
        Toast.makeText(ctx, "Checking your charter for new plants\u2026", Toast.LENGTH_SHORT).show();
        int before = Plants.charterNow(ctx).size();
        postDelayed(() -> {
            Plants.forgetCharterCache();
            int after = Plants.charterNow(ctx).size();
            Toast.makeText(ctx, after > before ? (after - before) + " new plant" + (after - before == 1 ? "" : "s") + " added"
                    : after + " plants, all up to date", Toast.LENGTH_SHORT).show();
            if (cur == null) next(); else draw();
        }, 6000);
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) return;
        Plants.forgetCharterCache();
        int n = Plants.deck(ctx).size();
        if (n != lastCount) { if (cur == null) next(); else draw(); }
    }

    private void chooseDeck() {
        String[] opts = {"Charter plants only (from my RHS lessons)", "Charter plants and the starter set", "Starter set only"};
        String[] vals = {"charter", "both", "starter"};
        new AlertDialog.Builder(ctx)
                .setTitle("Which plants to quiz")
                .setItems(opts, (d, w) -> { Plants.setDeckChoice(ctx, vals[w]); cur = null; next(); })
                .show();
    }

    // ------------------------------------------------------------------ small pieces

    private View chip(String label, String value, String mode) {
        boolean on = value.equals(mode);
        TextView t = tv(label, 15, Deco.text(ctx), on ? Color.rgb(28, 22, 14) : CREAM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(9), dp(8), dp(9));
        t.setBackground(Ui.box(ctx, on ? Deco.GOLD : Color.argb(150, 16, 13, 20), Color.argb(170, 212, 175, 95), 99));
        t.setOnClickListener(v -> { Plants.setMode(ctx, value); cur = null; next(); });
        return t;
    }

    private LayoutParams chipLp() {
        LayoutParams l = new LayoutParams(0, -2, 1f);
        l.setMargins(dp(3), 0, dp(3), 0);
        return l;
    }

    private View smallButton(String label, OnClickListener l) {
        TextView t = tv(label, 13, Deco.text(ctx), Deco.GOLD_LIGHT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(9), dp(6), dp(9));
        t.setBackground(Ui.box(ctx, Color.argb(120, 16, 13, 20), Color.argb(110, 212, 175, 95), 12));
        t.setOnClickListener(l);
        return t;
    }

    private View bigButton(String label, OnClickListener l) {
        return bigButtonColoured(label, Color.argb(230, 212, 175, 95), l);
    }

    private View bigButtonColoured(String label, int fill, OnClickListener l) {
        TextView t = tv(label, 17, Deco.text(ctx), fill == Color.argb(230, 212, 175, 95) ? Color.rgb(28, 22, 14) : CREAM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(52));
        t.setBackground(Ui.box(ctx, fill, 0, 14));
        t.setOnClickListener(l);
        return t;
    }

    private LayoutParams btnLp() {
        LayoutParams l = new LayoutParams(-1, -2);
        l.setMargins(0, dp(16), 0, 0);
        return l;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(18));
        c.setBackground(Ui.box(ctx, Color.argb(190, 16, 13, 20), Color.argb(150, 212, 175, 95), 18));
        return c;
    }

    /** A botanical name set properly: genus and species in italics, the cultivar plain in quotes. */
    private TextView botanical(String name, int sp) {
        TextView t = tv("", sp, Deco.text(ctx), Deco.GOLD_LIGHT);
        t.setText(styled(name));
        t.setPadding(0, dp(4), 0, 0);
        return t;
    }

    private CharSequence styled(String name) {
        SpannableStringBuilder s = new SpannableStringBuilder(name);
        int q = name.indexOf('\'');
        if (q < 0) q = name.indexOf('\u2018');
        int end = q < 0 ? name.length() : q;
        if (end > 0) s.setSpan(new StyleSpan(Typeface.ITALIC), 0, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** The correct name, with the letters the attempt got wrong underlined in amber. */
    private TextView marked(String correct, String attempt) {
        SpannableStringBuilder s = new SpannableStringBuilder(styled(correct));
        if (attempt != null) {
            boolean[] wrong = Plants.wrongLetters(attempt, correct);
            for (int i = 0; i < wrong.length; i++) {
                if (!wrong[i]) continue;
                s.setSpan(new ForegroundColorSpan(AMBER), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                s.setSpan(new UnderlineSpan(), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        TextView t = tv("", 26, Deco.text(ctx), Deco.GOLD_LIGHT);
        t.setText(s);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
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

    private static String join(String a, String b) {
        if (a == null || a.isEmpty()) return b == null ? "" : b;
        if (b == null || b.isEmpty()) return a;
        return a + " \u00b7 " + b;
    }

    private void hideKeyboard(View v) {
        InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }
}
