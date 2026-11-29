package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Covers a timed app when its allowance has run out. */
public class TimesUpActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Deco.ENAMEL);
        getWindow().setNavigationBarColor(Deco.ENAMEL);
        String pkg = getIntent().getStringExtra("pkg");
        String name = pkg == null ? "this app" : HomeStore.label(this, pkg);
        boolean shared = TimerStore.shared(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(Deco.ENAMEL);
        col.setPadding(dp(28), dp(40), dp(28), dp(40));

        DialClock clock = new DialClock(this);
        col.addView(clock, new LinearLayout.LayoutParams(dp(170), dp(170)));

        TextView t = new TextView(this);
        t.setText("Time's up");
        t.setTextSize(40);
        t.setTypeface(Deco.display(this));
        t.setTextColor(Deco.GOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(22), 0, dp(6));
        col.addView(t);

        TextView m = new TextView(this);
        m.setText(shared
                ? "You've used today's shopping time.\n" + name + " and the other timed apps are closed until tomorrow."
                : "You've used today's time on " + name + ".\nIt opens again tomorrow.");
        m.setTextSize(17);
        m.setTypeface(Deco.text(this));
        m.setTextColor(Deco.GOLD_LIGHT);
        m.setGravity(Gravity.CENTER);
        m.setLineSpacing(0, 1.2f);
        col.addView(m);

        Button home = button("Back to home", true);
        home.setOnClickListener(v -> goHome());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(56));
        lp.topMargin = dp(30);
        col.addView(home, lp);

        if (!TimerStore.extraUsed(this)) {
            Button more = button("Just 5 more minutes (once a day)", false);
            more.setOnClickListener(v -> {
                TimerStore.grantExtra(this);
                finish();
                if (pkg != null) HomeStore.launch(this, pkg);
            });
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, dp(52));
            lp2.topMargin = dp(10);
            col.addView(more, lp2);
        }
        setContentView(col);
    }

    @Override public void onBackPressed() { goHome(); }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(Deco.text(this));
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(28));
        if (primary) {
            g.setColors(new int[]{Deco.GOLD_LIGHT, Deco.GOLD, Deco.GOLD_DARK});
            g.setOrientation(GradientDrawable.Orientation.TL_BR);
            b.setTextColor(Deco.ENAMEL);
        } else {
            g.setColor(Color.TRANSPARENT);
            g.setStroke(dp(1), Deco.GOLD);
            b.setTextColor(Deco.GOLD_LIGHT);
        }
        b.setBackground(g);
        return b;
    }
}
