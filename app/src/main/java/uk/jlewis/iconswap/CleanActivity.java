package uk.jlewis.iconswap;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Clean Sweep: finds what "deleted" stuff is still hanging about and removes it for good.
 * - the phone's Recently deleted (gallery / files bins)
 * - hidden trash, thumbnail and lost-file folders
 * - shortcuts to the online bins (Google Photos, Drive, Gmail)
 */
public class CleanActivity extends Activity {

    private static final int DELETE_REQ = 31;
    private static final Set<String> JUNK_DIRS = new HashSet<>(Arrays.asList(
            ".trash", ".thumbnails", ".recycle", ".recyclebin", "lost.dir", ".globaltrash", ".trashed"));

    private LinearLayout col, results;
    private TextView status;
    private final List<Uri> trashed = new ArrayList<>();
    private long trashedBytes;
    private final List<File> junk = new ArrayList<>();
    private final List<CheckBox> junkBoxes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Deco.ENAMEL);
        getWindow().setNavigationBarColor(Deco.ENAMEL);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Deco.ENAMEL);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(32), dp(22), dp(36));
        sv.addView(col);
        setContentView(sv);

        col.addView(text("Clean Sweep", 34, Deco.display(this), Deco.GOLD, Gravity.CENTER));
        col.addView(text("Make deleted mean gone for good", 18, Deco.slender(this), Deco.GOLD_LIGHT, Gravity.CENTER));
        View rule = new View(this);
        rule.setBackgroundColor(Deco.GOLD);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(140), dp(1));
        rlp.gravity = Gravity.CENTER_HORIZONTAL;
        rlp.topMargin = dp(16); rlp.bottomMargin = dp(18);
        col.addView(rule, rlp);

        status = text("", 15, Deco.text(this), Deco.GOLD_LIGHT, Gravity.START);
        col.addView(status);
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        col.addView(results);

        // online bins
        col.addView(heading("Online bins"));
        col.addView(note("Deleting on the phone doesn't always empty these. Open each and choose Empty bin."));
        col.addView(linkButton("Google Photos bin", "https://photos.google.com/trash"), full(50));
        col.addView(linkButton("Google Drive bin", "https://drive.google.com/drive/trash"), full(50));
        col.addView(linkButton("Gmail bin", "https://mail.google.com/mail/u/0/#trash"), full(50));
        col.addView(note("WhatsApp keeps its own copies: in WhatsApp, Settings → Storage and data → Manage storage."));

        col.addView(heading("Good to know"));
        col.addView(note("Your phone's storage is encrypted. Once something is emptied from the bins, what's left on the chip can't be read back, so there's no need for 'wipe free space' apps. Selling or passing the phone on? Do a factory reset as well: that throws away the encryption key, so nothing can come back."));
    }

    @Override protected void onResume() { super.onResume(); scan(); }

    private boolean canSeeEverything() {
        return Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager();
    }

    private void scan() {
        results.removeAllViews();
        if (!canSeeEverything()) {
            status.setText("To look through your storage, Clean Sweep needs \"All files access\". It only looks for leftover bins and thumbnails, and nothing leaves your phone.");
            Button allow = gold("Allow access", true);
            allow.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                }
            });
            results.addView(allow, full(56));
            return;
        }
        status.setText("Looking…");
        new Thread(() -> {
            findTrashed();
            findJunk();
            runOnUiThread(this::show);
        }).start();
    }

    /** Items sitting in the phone's "Recently deleted" (Android 11+). */
    private void findTrashed() {
        trashed.clear();
        trashedBytes = 0;
        if (Build.VERSION.SDK_INT < 30) return;
        Uri[] collections = {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)};
        for (Uri col : collections) {
            Bundle q = new Bundle();
            q.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY);
            try (Cursor c = getContentResolver().query(col, new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE}, q, null)) {
                if (c == null) continue;
                while (c.moveToNext()) {
                    Uri u = ContentUris.withAppendedId(col, c.getLong(0));
                    if (!trashed.contains(u)) { trashed.add(u); trashedBytes += c.getLong(1); }
                }
            } catch (Exception ignored) {}
        }
    }

    /** Hidden bins, thumbnail caches and lost-file folders. */
    private void findJunk() {
        junk.clear();
        File rootDir = Environment.getExternalStorageDirectory();
        walk(rootDir, 0);
        File samsung = new File(rootDir, "Android/.Trash");
        if (samsung.isDirectory() && !junk.contains(samsung) && size(samsung) > 0) junk.add(samsung);
    }

    private void walk(File dir, int depth) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (!k.isDirectory()) continue;
            String n = k.getName().toLowerCase(Locale.ROOT);
            if (depth == 0 && n.equals("android")) continue; // app data: handled by the apps themselves
            boolean isJunk = JUNK_DIRS.contains(n) || n.startsWith(".trash-");
            if (isJunk) { if (size(k) > 0) junk.add(k); continue; }
            if (depth < 4) walk(k, depth + 1);
        }
    }

    private static long size(File f) {
        if (f.isFile()) return f.length();
        long t = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) t += size(k);
        return t;
    }

    private void show() {
        results.removeAllViews();
        junkBoxes.clear();
        boolean anything = false;

        results.addView(heading("Recently deleted on this phone"));
        if (Build.VERSION.SDK_INT < 30) {
            results.addView(note("Your Android version keeps these inside each gallery app — empty their bins directly."));
        } else if (trashed.isEmpty()) {
            results.addView(note("Empty — nothing waiting in the phone's bins."));
        } else {
            anything = true;
            results.addView(note(trashed.size() + " item" + (trashed.size() == 1 ? "" : "s") + " waiting to be deleted (" + human(trashedBytes) + "). They can still be restored until emptied."));
            Button empty = gold("Empty them for good", true);
            empty.setOnClickListener(v -> emptyTrashed());
            results.addView(empty, full(54));
        }

        results.addView(heading("Hidden leftovers"));
        if (junk.isEmpty()) {
            results.addView(note("None found — no hidden bins or leftover thumbnails."));
        } else {
            anything = true;
            String rootPath = Environment.getExternalStorageDirectory().getAbsolutePath();
            for (File f : junk) {
                CheckBox cb = new CheckBox(this);
                cb.setChecked(true);
                cb.setText(f.getAbsolutePath().replace(rootPath, "Phone") + "  ·  " + human(size(f)) + "\n" + explain(f.getName()));
                cb.setTextColor(Deco.GOLD_LIGHT);
                cb.setTypeface(Deco.text(this));
                cb.setTextSize(14);
                cb.setMinHeight(dp(52));
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Deco.GOLD));
                cb.setPadding(dp(6), dp(6), 0, dp(6));
                results.addView(cb);
                junkBoxes.add(cb);
            }
            Button del = gold("Delete ticked folders for good", true);
            del.setOnClickListener(v -> confirmJunk());
            results.addView(del, full(54));
        }
        status.setText(anything ? "Here's what's still on your phone:" : "All clean. Nothing deleted is hanging about on this phone.");
    }

    private String explain(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("thumb")) return "Small preview copies of pictures — safe to clear, they rebuild if needed.";
        if (n.equals("lost.dir")) return "Bits of files rescued after a crash or card error.";
        return "A hidden recycle bin left by an app.";
    }

    private void emptyTrashed() {
        if (Build.VERSION.SDK_INT < 30 || trashed.isEmpty()) return;
        try {
            PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), trashed);
            startIntentSenderForResult(pi.getIntentSender(), DELETE_REQ, null, 0, 0, 0);
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't empty them here — open your Gallery's bin and choose Empty.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == DELETE_REQ) {
            Toast.makeText(this, res == RESULT_OK ? "Emptied for good." : "Nothing was deleted.", Toast.LENGTH_SHORT).show();
            scan();
        }
    }

    private void confirmJunk() {
        List<File> chosen = new ArrayList<>();
        for (int i = 0; i < junkBoxes.size(); i++) if (junkBoxes.get(i).isChecked()) chosen.add(junk.get(i));
        if (chosen.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete for good?")
                .setMessage("This permanently deletes " + chosen.size() + " folder" + (chosen.size() == 1 ? "" : "s") + ". It can't be undone.")
                .setPositiveButton("Delete", (d, w) -> new Thread(() -> {
                    int ok = 0;
                    for (File f : chosen) if (wipe(f)) ok++;
                    final int n = ok;
                    runOnUiThread(() -> {
                        Toast.makeText(this, n + " of " + chosen.size() + " cleared.", Toast.LENGTH_SHORT).show();
                        scan();
                    });
                }).start())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static boolean wipe(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) wipe(k);
        return f.delete() || !f.exists();
    }

    // ---- look ----
    private int dp(int v) { return Ui.dp(this, v); }

    private static String human(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.UK, "%.0f KB", b / 1024.0);
        if (b < 1024L * 1024 * 1024) return String.format(Locale.UK, "%.1f MB", b / 1048576.0);
        return String.format(Locale.UK, "%.2f GB", b / 1073741824.0);
    }

    private TextView text(String s, float size, Typeface tf, int color, int gravity) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setGravity(gravity);
        return t;
    }

    private TextView heading(String s) {
        TextView t = text(s, 22, Deco.display(this), Deco.GOLD, Gravity.START);
        t.setPadding(0, dp(26), 0, dp(6));
        return t;
    }

    private TextView note(String s) {
        TextView t = text(s, 15, Deco.text(this), Color.argb(200, 243, 221, 164), Gravity.START);
        t.setPadding(0, dp(2), 0, dp(8));
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private Button gold(String s, boolean primary) {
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

    private Button linkButton(String label, String url) {
        Button b = gold(label, false);
        b.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (Exception e) { Toast.makeText(this, "Couldn't open that.", Toast.LENGTH_SHORT).show(); }
        });
        return b;
    }

    private LinearLayout.LayoutParams full(int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(h));
        lp.topMargin = dp(8);
        return lp;
    }
}
