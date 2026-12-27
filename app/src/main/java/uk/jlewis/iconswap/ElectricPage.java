package uk.jlewis.iconswap;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * The screen after the clock: the house's electric, from the files the Home Watch tablet copies to Google Drive.
 * Up to an hour behind. Shows the house now, always-on, today, the last 7 days, and an average while you're away,
 * with the Smart things buttons in between.
 */
final class ElectricPage extends LinearLayout {
    private static final int CREAM = Color.rgb(255, 246, 225);
    private static final int SOFT = Color.argb(200, 243, 221, 164);
    private static final int RED = Color.rgb(255, 138, 120);
    private static final int STALE_MIN = 120;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK);
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.UK);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK);

    private final Context ctx;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (hasWindowFocus()) { draw(); reload(false); }
            postDelayed(this, 60_000);
        }
    };

    private final View smart;   // built once, so the minute-by-minute redraw doesn't disturb the buttons

    ElectricPage(Context c, View smartThings) {
        super(c);
        ctx = c;
        smart = smartThings;
        setOrientation(VERTICAL);
        setPadding(dp(18), dp(20), dp(18), dp(28));
        draw();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); reload(false); postDelayed(tick, 60_000); }
    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

    private int dp(int v) { return Ui.dp(ctx, v); }

    private void reload(boolean now) {
        if (!Electric.connected(ctx) || !(now || Electric.due(ctx))) return;
        Context app = ctx.getApplicationContext();
        new Thread(() -> { if (Electric.load(app)) post(this::draw); }).start();
    }

    // ------------------------------------------------------------------ the screen

    private void draw() {
        removeAllViews();
        TextView title = tv("Electric", 32, Deco.display(ctx), Deco.GOLD);
        title.setGravity(Gravity.CENTER);
        shade(title);
        addView(title, new LayoutParams(-1, -2));

        ElectricData.Status s = Electric.status(ctx);
        if (!Electric.connected(ctx) || s == null || s.at == null) { drawConnect(); add(smart); return; }

        long mins = Math.max(0, Duration.between(s.at, LocalDateTime.now()).toMinutes());
        boolean stale = mins > STALE_MIN;
        TextView when = tv(stale ? "\u26a0  Last data " + ElectricData.ago(mins) : "Updated " + ElectricData.ago(mins),
                15, Deco.text(ctx), stale ? RED : Deco.GOLD_LIGHT);
        when.setGravity(Gravity.CENTER);
        when.setPadding(0, dp(2), 0, dp(4));
        shade(when);
        addView(when, new LayoutParams(-1, -2));

        if (stale || Electric.failed(ctx)) drawTrouble(stale);
        drawNow(s, stale);
        add(smart);
        TreeMap<LocalDate, ElectricData.Day> days = ElectricData.days(Electric.daysText(ctx));
        drawWeek(days, s.at.toLocalDate());
        drawAway(days, s.at.toLocalDate());

        TextView hint = tv("From Home Watch through your Google Drive, once an hour. The last day or two can change when Octopus sends its final figures.",
                13, Deco.text(ctx), SOFT);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(14), 0, 0);
        shade(hint);
        addView(hint, new LayoutParams(-1, -2));
    }

    private void drawConnect() {
        LinearLayout c = card(false);
        c.addView(tv("Connect to Home Watch", 20, Deco.text(ctx), CREAM));
        TextView how = tv("You only do this once.\n\n1. Tap Connect.\n2. Tap the \u2630 menu, then Drive, then the HomeWatch folder.\n"
                + "3. Press and hold status.txt, then tap days.csv so both are ticked.\n4. Tap Select or Open.", 16, Deco.text(ctx), CREAM);
        how.setPadding(0, dp(8), 0, dp(14));
        how.setLineSpacing(0, 1.15f);
        c.addView(how);
        c.addView(button("Connect", v -> pick()));
        add(c);
    }

    private void drawTrouble(boolean stale) {
        LinearLayout c = card(true);
        c.addView(tv(stale ? "Home Watch may have stopped, or the house is offline. These are the last figures it sent."
                : "Couldn't read Drive just now. These are the last figures I have.", 16, Deco.text(ctx), CREAM));
        LinearLayout row = new LinearLayout(ctx);
        row.setPadding(0, dp(12), 0, 0);
        row.addView(button("Try again", v -> reload(true)), new LayoutParams(0, -2, 1f));
        LayoutParams r = new LayoutParams(0, -2, 1f);
        r.setMargins(dp(10), 0, 0, 0);
        row.addView(button("Connect again", v -> pick()), r);
        c.addView(row);
        add(c);
    }

    private void drawNow(ElectricData.Status s, boolean stale) {
        LinearLayout c = card(false);
        c.setOnClickListener(v -> reload(true));
        c.addView(label(stale ? "House at " + s.at.format(TIME) + ", " + s.at.format(DAY) : "House now"));
        c.addView(tv(w(s.houseW), 48, Deco.slender(ctx), CREAM));

        LinearLayout row = new LinearLayout(ctx);
        row.setPadding(0, dp(10), 0, 0);
        row.addView(small("Always on", w(s.alwaysW), Double.isNaN(s.alwaysBeforeW) ? "" : "a month ago " + w(s.alwaysBeforeW)),
                new LayoutParams(0, -2, 1f));
        row.addView(small(stale ? "That day" : "Today", money(s.costToday), Double.isNaN(s.kwhToday) ? "" : kwh(s.kwhToday) + " kWh, standing charge included"),
                new LayoutParams(0, -2, 1f));
        c.addView(row);
        add(c);
    }

    private void drawWeek(TreeMap<LocalDate, ElectricData.Day> days, LocalDate today) {
        List<ElectricData.Day> week = ElectricData.lastWeek(days, today);
        double k = 0, g = 0;
        int n = 0;
        for (ElectricData.Day d : week) if (d != null) { k += d.kwh; if (!Double.isNaN(d.gbp)) g += d.gbp; n++; }
        if (n == 0) return;
        LinearLayout c = card(false);
        c.addView(label("Last 7 days, kWh a day"));
        LayoutParams lp = new LayoutParams(-1, dp(150));
        lp.setMargins(0, dp(8), 0, dp(8));
        c.addView(new Bars(ctx, week, today), lp);
        c.addView(tv(String.format(Locale.UK, "%.1f kWh, \u00a3%.2f electric", k, g) + (n < 7 ? " (" + n + " days)" : ""), 16, Deco.text(ctx), CREAM));
        add(c);
    }

    private void drawAway(TreeMap<LocalDate, ElectricData.Day> days, LocalDate today) {
        LocalDate from = Electric.date(ctx, "away_from"), to = Electric.date(ctx, "away_to");
        LinearLayout c = card(false);
        c.addView(label("House on its own"));

        if (from == null) {
            TextView t = tv("Going away? Set the day you leave, and this works out what the house uses with nobody in.", 16, Deco.text(ctx), CREAM);
            t.setPadding(0, dp(4), 0, 0);
            c.addView(t);
            quiet(c, ElectricData.quietest(days, today));
            LayoutParams bl = new LayoutParams(-1, -2);
            bl.setMargins(0, dp(10), 0, 0);
            c.addView(button("Set the day I leave", v -> askLeave()), bl);
            add(c);
            return;
        }

        LocalDate end = to != null && to.isBefore(today) ? to : today;
        ElectricData.Average a = ElectricData.between(days, from, end);
        if (a == null) {
            c.addView(tv("Away from " + from.format(DAY), 20, Deco.text(ctx), CREAM));
            TextView t = tv("The first whole day is " + from.plusDays(1).format(DAY) + ". Its average shows here the day after.", 16, Deco.text(ctx), CREAM);
            t.setPadding(0, dp(4), 0, 0);
            c.addView(t);
        } else {
            c.addView(tv(w(a.watts), 48, Deco.slender(ctx), CREAM));
            c.addView(tv("average over " + a.days + (a.days == 1 ? " whole day" : " whole days") + ", "
                    + span(a), 16, Deco.text(ctx), CREAM));
        }
        quiet(c, saved());
        LinearLayout row = new LinearLayout(ctx);
        row.setPadding(0, dp(12), 0, 0);
        if (to == null) row.addView(button("I'm back", v -> askBack(from)), new LayoutParams(0, -2, 1f));
        LayoutParams r = new LayoutParams(0, -2, 1f);
        if (to == null) r.setMargins(dp(10), 0, 0, 0);
        row.addView(button(to == null ? "Change dates" : "Going away again", v -> askLeave()), r);
        c.addView(row);
        add(c);
    }

    /** "Quietest 5 days before: 110 W" to hold the away average against. */
    private void quiet(LinearLayout c, ElectricData.Average q) {
        if (q == null) return;
        TextView t = tv("Quietest " + q.days + " days before this: " + w(q.watts) + " (" + span(q) + ")",
                15, Deco.text(ctx), Deco.GOLD_LIGHT);
        t.setPadding(0, dp(8), 0, dp(4));
        c.addView(t);
    }

    /** Home Watch's file only goes back about four months, so the comparison is kept from the day you set. */
    private ElectricData.Average saved() {
        SharedPreferences p = Electric.p(ctx);
        LocalDate f = Electric.date(ctx, "quiet_from"), t = Electric.date(ctx, "quiet_to");
        if (f == null || t == null) return null;
        ElectricData.Average q = new ElectricData.Average();
        q.watts = p.getFloat("quiet_w", 0f);
        q.days = ElectricData.SPELL;
        q.from = f;
        q.to = t;
        return q;
    }

    // ------------------------------------------------------------------ asking

    private void pick() { ctx.startActivity(new Intent(ctx, ElectricPickActivity.class)); }

    private void askLeave() {
        LocalDate old = Electric.date(ctx, "away_from"), t = old != null && Electric.date(ctx, "away_to") == null ? old : LocalDate.now();
        DatePickerDialog d = new DatePickerDialog(ctx, android.R.style.Theme_Material_Dialog_Alert, (v, y, m, day) -> {
            LocalDate leave = LocalDate.of(y, m + 1, day);
            SharedPreferences.Editor e = Electric.p(ctx).edit().putString("away_from", leave.toString())
                    .remove("away_to").remove("quiet_from").remove("quiet_to").remove("quiet_w");
            ElectricData.Average q = ElectricData.quietest(ElectricData.days(Electric.daysText(ctx)), leave);
            if (q != null) e.putString("quiet_from", q.from.toString()).putString("quiet_to", q.to.toString()).putFloat("quiet_w", (float) q.watts);
            e.apply();
            draw();
        }, t.getYear(), t.getMonthValue() - 1, t.getDayOfMonth());
        d.setTitle("Which day do you leave?");
        d.show();
    }

    private void askBack(LocalDate from) {
        new AlertDialog.Builder(ctx, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Back home?")
                .setMessage("This stops the count today and keeps the average on this screen.")
                .setPositiveButton("I'm back", (d, w) -> {
                    LocalDate now = LocalDate.now();
                    Electric.p(ctx).edit().putString("away_to", (now.isBefore(from) ? from : now).toString()).apply();
                    draw();
                })
                .setNegativeButton("Not yet", null)
                .show();
    }

    // ------------------------------------------------------------------ pieces

    private static String w(double watts) { return Double.isNaN(watts) ? "\u2013" : String.format(Locale.UK, "%,d W", (long) Math.rint(watts)); }
    /** "20 to 24 Sep", "29 Dec to 3 Jan" or just "29 Dec". */
    private static String span(ElectricData.Average a) {
        if (a.from.equals(a.to)) return a.from.format(SHORT);
        return (a.from.getMonth() == a.to.getMonth() ? String.valueOf(a.from.getDayOfMonth()) : a.from.format(SHORT)) + " to " + a.to.format(SHORT);
    }
    private static String money(double gbp) { return Double.isNaN(gbp) ? "\u2013" : String.format(Locale.UK, "\u00a3%.2f", gbp); }
    private static String kwh(double k) { return String.format(Locale.UK, "%.1f", k); }

    private TextView tv(String text, float sp, Typeface tf, int colour) {
        TextView t = new TextView(ctx);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(colour);
        return t;
    }

    private void shade(TextView t) { t.setShadowLayer(6f, 0f, 1.5f, Color.argb(170, 0, 0, 0)); }
    private TextView label(String s) { return tv(s, 15, Deco.text(ctx), Deco.GOLD_LIGHT); }

    private View small(String name, String value, String under) {
        LinearLayout b = new LinearLayout(ctx);
        b.setOrientation(VERTICAL);
        b.setPadding(0, 0, dp(8), 0);
        b.addView(label(name));
        b.addView(tv(value, 28, Deco.slender(ctx), CREAM));
        if (!under.isEmpty()) b.addView(tv(under, 13, Deco.text(ctx), SOFT));
        return b;
    }

    private LinearLayout card(boolean alert) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(16));
        c.setBackground(Ui.box(ctx, alert ? Color.argb(210, 52, 14, 12) : Color.argb(185, 16, 13, 20),
                alert ? RED : Color.argb(150, 212, 175, 95), 18));
        return c;
    }

    private void add(View c) {
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.setMargins(0, dp(10), 0, 0);
        addView(c, lp);
    }

    private TextView button(String text, OnClickListener l) {
        TextView t = tv(text, 16, Deco.text(ctx), CREAM);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        t.setPadding(dp(8), dp(12), dp(8), dp(12));
        t.setBackground(Ui.box(ctx, Color.argb(70, 212, 175, 95), Deco.GOLD, 14));
        t.setOnClickListener(l);
        return t;
    }

    /** Seven plain columns from zero, each with its kWh on top and its day underneath. */
    private static final class Bars extends View {
        private final List<ElectricData.Day> week;
        private final LocalDate today;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint();
        private final float sp;
        private double max = 0;

        Bars(Context c, List<ElectricData.Day> week, LocalDate today) {
            super(c);
            this.week = week;
            this.today = today;
            sp = c.getResources().getDisplayMetrics().scaledDensity;
            fill.setColor(Deco.GOLD);
            text.setTypeface(Deco.text(c));
            text.setTextAlign(Paint.Align.CENTER);
            line.setColor(Color.argb(110, 243, 221, 164));
            StringBuilder say = new StringBuilder("Electric over the last 7 days. ");
            for (int i = 0; i < week.size(); i++) {
                ElectricData.Day d = week.get(i);
                if (d != null) max = Math.max(max, d.kwh);
                say.append(today.minusDays(7 - i).format(DAY)).append(": ").append(d == null ? "no reading" : kwh(d.kwh) + " kilowatt hours").append(". ");
            }
            setContentDescription(say);
        }

        @Override protected void onDraw(Canvas cv) {
            float slot = getWidth() / 7f, top = 22 * sp, base = getHeight() - 24 * sp;
            float bw = Math.min(Ui.dp(getContext(), 24), slot * 0.6f), r = Ui.dp(getContext(), 4);
            for (int i = 0; i < week.size(); i++) {
                ElectricData.Day d = week.get(i);
                float cx = slot * (i + 0.5f), y = base;
                if (d != null && max > 0) {
                    y = base - (float) (d.kwh / max) * (base - top);
                    float rr = Math.min(r, base - y);
                    Path p = new Path();
                    p.addRoundRect(cx - bw / 2, y, cx + bw / 2, base, new float[]{rr, rr, rr, rr, 0, 0, 0, 0}, Path.Direction.CW);
                    cv.drawPath(p, fill);
                }
                text.setColor(CREAM);
                text.setTextSize(14 * sp);
                cv.drawText(d == null ? "\u2013" : kwh(d.kwh), cx, y - 6 * sp, text);
                text.setColor(SOFT);
                text.setTextSize(13 * sp);
                cv.drawText(today.minusDays(7 - i).format(DateTimeFormatter.ofPattern("EEE", Locale.UK)), cx, getHeight() - 6 * sp, text);
            }
            cv.drawRect(0, base, getWidth(), base + Math.max(1, Ui.dp(getContext(), 1)), line);
        }
    }
}
