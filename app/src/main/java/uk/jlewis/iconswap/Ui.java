package uk.jlewis.iconswap;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Small helpers so the screens share one calm look. */
final class Ui {
    static final int INK = Color.parseColor("#1D1B3A");
    static final int MUTE = Color.parseColor("#5D5B7C");
    static final int CARD = Color.WHITE;
    static final int LINE = Color.parseColor("#D4D5E8");
    static final int ACCENT = Color.parseColor("#FF6B4A");

    private Ui() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static EditText input(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setMinHeight(dp(c, 48));
        int p = dp(c, 12);
        e.setPadding(p, 0, p, 0);
        e.setBackground(box(c, CARD, LINE, 12));
        return e;
    }

    static Button button(Context c, String text, boolean primary) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(primary ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        b.setTextColor(primary ? Color.WHITE : INK);
        b.setBackground(box(c, primary ? ACCENT : CARD, primary ? 0 : LINE, 14));
        b.setMinHeight(dp(c, 48));
        b.setStateListAnimator(null);
        int p = dp(c, 14);
        b.setPadding(p, 0, p, 0);
        return b;
    }

    static void setChosen(Context c, Button b, boolean on) {
        b.setTextColor(on ? Color.WHITE : INK);
        b.setBackground(box(c, on ? INK : CARD, on ? 0 : LINE, 999));
    }

    static TextView label(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(MUTE);
        t.setPadding(0, dp(c, 16), 0, dp(c, 6));
        t.setGravity(Gravity.START);
        return t;
    }
}
