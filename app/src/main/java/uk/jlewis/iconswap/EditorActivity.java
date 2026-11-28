package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.content.ContentValues;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;

/** Screen 2: choose your picture, see the new icon, add it to the home screen. */
public class EditorActivity extends Activity {

    private static final int PICK = 7;
    private static final int S = 432; // icon size in pixels

    private static final String[] MODES = {"Replace", "Overlay", "Badge"};
    private static final String[] SHAPES = {"Rounded", "Circle", "Square", "As is"};
    private static final int[] COLOURS = {
            Color.parseColor("#4B4A8C"), Color.parseColor("#1D1B3A"), Color.parseColor("#FF6B4A"),
            Color.parseColor("#2E7D6B"), Color.parseColor("#C9A227"), Color.WHITE, Color.BLACK, Color.TRANSPARENT};

    private String pkg, appLabel;
    private boolean forLauncher;
    private Bitmap original, picture;
    private int mode = 0, shape = 0, colour = COLOURS[0];
    private int zoom = 100, opacity = 100;

    private ImageView preview;
    private EditText name;
    private CheckBox showName;
    private TextView modeHelp;
    private LinearLayout opacityRow;
    private Button[] modeBtns, shapeBtns;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        pkg = getIntent().getStringExtra("pkg");
        appLabel = getIntent().getStringExtra("label");
        forLauncher = getIntent().getBooleanExtra("forLauncher", false);
        if (pkg == null) { finish(); return; }
        original = drawableToBitmap(loadIcon(pkg));

        int pad = Ui.dp(this, 16);
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, Ui.dp(this, 32));
        scroll.addView(col);

        TextView title = new TextView(this);
        title.setText("New icon for " + appLabel);
        title.setTextSize(24);
        title.setTextColor(Ui.INK);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(title);

        // Big live preview
        LinearLayout stage = new LinearLayout(this);
        stage.setGravity(Gravity.CENTER);
        stage.setPadding(0, Ui.dp(this, 20), 0, Ui.dp(this, 12));
        stage.setBackground(Ui.box(this, Ui.CARD, Ui.LINE, 24));
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(-1, -2);
        stageLp.topMargin = Ui.dp(this, 14);
        preview = new ImageView(this);
        int ps = Ui.dp(this, 150);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.addView(preview, new LinearLayout.LayoutParams(ps, ps));
        Button pick = Ui.button(this, "Choose your picture", true);
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(-2, -2);
        pickLp.topMargin = Ui.dp(this, 14);
        stage.addView(pick, pickLp);
        col.addView(stage, stageLp);
        pick.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Choose a picture"), PICK);
        });

        col.addView(Ui.label(this, "Name under the icon"));
        name = Ui.input(this, appLabel);
        name.setText(appLabel);
        col.addView(name);
        showName = new CheckBox(this);
        showName.setText("Show the name under the icon");
        showName.setTextSize(15);
        showName.setTextColor(Ui.INK);
        showName.setChecked(true);
        showName.setMinHeight(Ui.dp(this, 48));
        col.addView(showName);

        col.addView(Ui.label(this, "Style"));
        modeBtns = chips(col, MODES, i -> { mode = i; refreshChips(); redraw(); });
        modeHelp = new TextView(this);
        modeHelp.setTextSize(14);
        modeHelp.setTextColor(Ui.MUTE);
        modeHelp.setPadding(0, Ui.dp(this, 6), 0, 0);
        col.addView(modeHelp);

        col.addView(Ui.label(this, "Shape"));
        shapeBtns = chips(col, SHAPES, i -> { shape = i; refreshChips(); redraw(); });

        col.addView(Ui.label(this, "Picture size"));
        col.addView(slider(40, 200, zoom, v -> { zoom = v; redraw(); }));

        opacityRow = new LinearLayout(this);
        opacityRow.setOrientation(LinearLayout.VERTICAL);
        opacityRow.addView(Ui.label(this, "How see-through your picture is"));
        opacityRow.addView(slider(15, 100, opacity, v -> { opacity = v; redraw(); }));
        col.addView(opacityRow);

        col.addView(Ui.label(this, "Background colour"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout sw = new LinearLayout(this);
        for (int c : COLOURS) {
            Button dot = new Button(this);
            int d = Ui.dp(this, 44);
            dot.setBackground(c == Color.TRANSPARENT ? Ui.box(this, Color.WHITE, Ui.MUTE, 999) : Ui.box(this, c, Ui.LINE, 999));
            if (c == Color.TRANSPARENT) { dot.setText("none"); dot.setAllCaps(false); dot.setTextSize(11); dot.setTextColor(Ui.MUTE); dot.setPadding(0, 0, 0, 0); }
            dot.setStateListAnimator(null);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
            lp.rightMargin = Ui.dp(this, 10);
            dot.setOnClickListener(v -> { colour = c; redraw(); });
            sw.addView(dot, lp);
        }
        hs.addView(sw);
        col.addView(hs);

        Button add = Ui.button(this, "Add to home screen", true);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 54));
        addLp.topMargin = Ui.dp(this, 26);
        if (forLauncher) add.setText("Use this icon");
        add.setOnClickListener(v -> { if (forLauncher) useInLauncher(); else addWidget(); });
        col.addView(add, addLp);

        Button asShortcut = Ui.button(this, "Add as a shortcut instead", false);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        scLp.topMargin = Ui.dp(this, 10);
        asShortcut.setOnClickListener(v -> addShortcut());
        if (!forLauncher) col.addView(asShortcut, scLp);

        Button savePic = Ui.button(this, "Save picture to gallery", false);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        spLp.topMargin = Ui.dp(this, 10);
        savePic.setOnClickListener(v -> savePicture());
        col.addView(savePic, spLp);

        TextView note = new TextView(this);
        note.setText("Add to home screen places your picture full size with no badge. Long-press it to stretch it bigger, or long-press the old icon and choose Remove so only yours shows. (Widgets can't go in the bottom dock row.)\n\nShortcuts can go in the dock, but some phones put a small Icon Swap badge on them.\n\nFor the dock with no badge: save the picture, then in a launcher like Lawnchair long-press the app → Edit → tap the icon → choose the picture from your gallery.");
        note.setTextSize(14);
        note.setTextColor(Ui.MUTE);
        note.setPadding(0, Ui.dp(this, 12), 0, 0);
        if (forLauncher) note.setText("Your icon shows full size in J Lewis Home, on the home screen, in the bottom row and in All apps.");
        col.addView(note);

        setContentView(scroll);
        refreshChips();
        redraw();
    }

    interface IntCb { void on(int v); }

    private Button[] chips(LinearLayout parent, String[] names, IntCb cb) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        Button[] out = new Button[names.length];
        for (int i = 0; i < names.length; i++) {
            Button c = Ui.button(this, names[i], false);
            final int idx = i;
            c.setOnClickListener(v -> cb.on(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 44));
            lp.rightMargin = Ui.dp(this, 8);
            row.addView(c, lp);
            out[i] = c;
        }
        hs.addView(row);
        parent.addView(hs);
        return out;
    }

    private SeekBar slider(int min, int max, int start, IntCb cb) {
        SeekBar s = new SeekBar(this);
        s.setMin(min);
        s.setMax(max);
        s.setProgress(start);
        s.setMinimumHeight(Ui.dp(this, 44));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean u) { cb.on(p); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        return s;
    }

    private void refreshChips() {
        for (int i = 0; i < modeBtns.length; i++) Ui.setChosen(this, modeBtns[i], i == mode);
        for (int i = 0; i < shapeBtns.length; i++) Ui.setChosen(this, shapeBtns[i], i == shape);
        String[] help = {
                "Your picture takes over the whole icon.",
                "Your picture sits on top of the app's own icon — slide to let the original show through.",
                "Your picture is the icon, with the app's own icon tucked small in the corner."};
        modeHelp.setText(help[mode]);
        opacityRow.setVisibility(mode == 1 ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Bitmap bmp = decode(data.getData());
        if (bmp == null) { Toast.makeText(this, "That picture couldn't be opened — try a PNG or JPG.", Toast.LENGTH_LONG).show(); return; }
        picture = bmp;
        redraw();
    }

    private Bitmap decode(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= S && o.outHeight / (sample * 2) >= S) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            try (InputStream in = getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o2); }
        } catch (Exception e) {
            return null;
        }
    }

    /** Builds the finished icon. */
    private Bitmap render() { return render(false); }

    /** adaptive = full-bleed art for the phone to cut to its own icon shape. */
    private Bitmap render(boolean adaptive) {
        Bitmap out = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        int save = c.save();
        Path clip = adaptive ? null : shapePath();
        if (clip != null) c.clipPath(clip);

        if (mode == 1) {
            // Overlay: app's own icon underneath, filling the shape
            c.drawBitmap(original, null, new RectF(0, 0, S, S), p);
            if (picture != null) { p.setAlpha(Math.round(opacity * 2.55f)); drawPicture(c, p); p.setAlpha(255); }
        } else {
            if (colour != Color.TRANSPARENT) c.drawColor(colour);
            if (picture != null) drawPicture(c, p);
            else c.drawBitmap(original, null, inset(adaptive ? 0.25f : 0.18f), p);
        }
        c.restoreToCount(save);

        if (mode == 2) {
            float bs = S * (adaptive ? 0.26f : 0.36f), m = S * (adaptive ? 0.19f : 0.04f);
            RectF r = new RectF(S - bs - m, S - bs - m, S - m, S - m);
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring.setColor(Color.WHITE);
            c.drawCircle(r.centerX(), r.centerY(), bs / 2f + S * 0.015f, ring);
            c.drawBitmap(original, null, r, p);
        }
        return out;
    }

    private void drawPicture(Canvas c, Paint p) {
        float r = Math.max((float) S / picture.getWidth(), (float) S / picture.getHeight()) * zoom / 100f;
        float w = picture.getWidth() * r, h = picture.getHeight() * r;
        c.drawBitmap(picture, null, new RectF((S - w) / 2f, (S - h) / 2f, (S + w) / 2f, (S + h) / 2f), p);
    }

    private RectF inset(float f) { return new RectF(S * f, S * f, S * (1 - f), S * (1 - f)); }

    private Path shapePath() {
        Path path = new Path();
        switch (shape) {
            case 0: path.addRoundRect(new RectF(0, 0, S, S), S * 0.23f, S * 0.23f, Path.Direction.CW); return path;
            case 1: path.addCircle(S / 2f, S / 2f, S / 2f, Path.Direction.CW); return path;
            case 2: path.addRect(new RectF(0, 0, S, S), Path.Direction.CW); return path;
            default: return null;
        }
    }

    private void redraw() { preview.setImageBitmap(render()); }

    private void addShortcut() {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "Your home screen doesn't accept new shortcuts. Try a different launcher, e.g. Lawnchair.", Toast.LENGTH_LONG).show();
            return;
        }
        String label = name.getText().toString().trim();
        if (label.isEmpty()) label = appLabel;
        Intent open = new Intent(this, OpenAppActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("pkg", pkg);
        ShortcutInfo info = new ShortcutInfo.Builder(this, "swap_" + pkg + "_" + System.currentTimeMillis())
                .setShortLabel(label.length() > 25 ? label.substring(0, 25) : label)
                .setLongLabel(label)
                .setIcon(Icon.createWithAdaptiveBitmap(render(true)))
                .setIntent(open)
                .build();
        try {
            sm.requestPinShortcut(info, null);
            Toast.makeText(this, "Confirm on the next screen to place it.", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't add the shortcut: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void addWidget() {
        String label = name.getText().toString().trim();
        if (label.isEmpty()) label = appLabel;
        Bitmap icon = Bitmap.createScaledBitmap(render(), 288, 288, true);
        if (!IconWidget.savePending(this, icon, pkg, label, showName.isChecked())) {
            Toast.makeText(this, "Couldn't save the icon — try again.", Toast.LENGTH_LONG).show();
            return;
        }
        boolean ok = false;
        try { ok = IconWidget.requestPin(this); } catch (Exception ignored) {}
        if (ok) {
            Toast.makeText(this, "Confirm on the next screen to place it.", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Your home screen won't let apps add it directly. Long-press an empty space → Widgets → Icon Swap, and drag it on — your icon will appear.", Toast.LENGTH_LONG).show();
        }
    }

    private void useInLauncher() {
        if (HomeStore.saveIcon(this, pkg, render())) {
            String label = name.getText().toString().trim();
            if (!label.isEmpty() && !label.equals(appLabel)) HomeStore.setLabel(this, pkg, label);
            setResult(RESULT_OK);
            finish();
        } else {
            Toast.makeText(this, "Couldn't save the icon — try again.", Toast.LENGTH_LONG).show();
        }
    }

    private void savePicture() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, "Saving needs Android 10 or newer.", Toast.LENGTH_LONG).show();
            return;
        }
        String label = name.getText().toString().trim();
        if (label.isEmpty()) label = appLabel;
        String fileName = label.replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (fileName.isEmpty()) fileName = "icon";
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, fileName + " icon " + System.currentTimeMillis() + ".png");
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Icon Swap");
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri == null) { Toast.makeText(this, "Couldn't save the picture.", Toast.LENGTH_LONG).show(); return; }
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            render().compress(Bitmap.CompressFormat.PNG, 100, out);
            Toast.makeText(this, "Saved to Pictures › Icon Swap", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't save the picture.", Toast.LENGTH_LONG).show();
        }
    }

    private Drawable loadIcon(String p) {
        try { return getPackageManager().getApplicationIcon(p); }
        catch (PackageManager.NameNotFoundException e) { return getPackageManager().getDefaultActivityIcon(); }
    }

    private static Bitmap drawableToBitmap(Drawable d) {
        Bitmap b = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, S, S);
        d.draw(c);
        return b;
    }
}
