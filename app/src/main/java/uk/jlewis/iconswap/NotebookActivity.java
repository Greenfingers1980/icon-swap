package uk.jlewis.iconswap;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Notebook: speak and your words are written onto a fine notebook page in a
 * copperplate hand, as you talk. Pages are kept on the phone.
 */
public class NotebookActivity extends Activity {

    private static final String[] FONTS = {"fonts/pinyon_script.ttf", "fonts/petit_formal.ttf", "fonts/homemade_apple.ttf"};
    private static final String[] FONT_NAMES = {"Copperplate (Pinyon Script)", "Formal script (easier to read)", "Everyday handwriting"};
    private static final int[] INKS = {Color.parseColor("#1B2541"), Color.parseColor("#15161A"), Color.parseColor("#5B3A21"), Color.parseColor("#1F3D2E")};
    private static final String[] INK_NAMES = {"Blue-black", "Jet black", "Sepia", "Racing green"};

    private NotebookPage page;
    private TextView timer;
    private Button rec;
    private boolean recording;
    private String noteId;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean saving;

    private SharedPreferences p() { return getSharedPreferences("notebook", MODE_PRIVATE); }
    private File dir() { File d = new File(getFilesDir(), "notes"); d.mkdirs(); return d; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int leather = Color.parseColor("#2B1D17");
        getWindow().setStatusBarColor(leather);
        getWindow().setNavigationBarColor(leather);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(leather);

        // leather cover strip with gold tooling
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(8), dp(10));
        TextView title = new TextView(this);
        title.setText("Notebook");
        title.setTextSize(26);
        title.setTypeface(Deco.display(this));
        title.setTextColor(Deco.GOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(barButton("Pages", v -> pages()));
        bar.addView(barButton("Pen", v -> pen()));
        bar.addView(barButton("Share", v -> share()));
        col.addView(bar);

        FrameLayout pageFrame = new FrameLayout(this);
        pageFrame.setPadding(dp(10), 0, dp(10), 0);
        page = new NotebookPage(this);
        pageFrame.addView(page, new FrameLayout.LayoutParams(-1, -1));
        col.addView(pageFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        // bottom: the record button
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(dp(16), dp(10), dp(16), dp(14));
        timer = new TextView(this);
        timer.setTextSize(18);
        timer.setTypeface(Deco.slender(this));
        timer.setTextColor(Deco.GOLD_LIGHT);
        timer.setGravity(Gravity.CENTER);
        foot.addView(timer, new LinearLayout.LayoutParams(0, -2, 1f));
        rec = new Button(this);
        rec.setAllCaps(false);
        rec.setTypeface(Deco.text(this));
        rec.setTextSize(17);
        rec.setStateListAnimator(null);
        rec.setOnClickListener(v -> { if (recording) stop(); else start(); });
        foot.addView(rec, new LinearLayout.LayoutParams(dp(190), dp(58)));
        View spacer = new View(this);
        foot.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        col.addView(foot);
        setContentView(col);

        applyPen();
        page.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            public void onTextChanged(CharSequence s, int a, int c, int d) {}
            public void afterTextChanged(Editable s) { if (!recording && !ignoreEdits) scheduleSave(); }
        });

        noteId = p().getString("current", null);
        if (noteId == null || !new File(dir(), noteId + ".txt").exists()) newPage();
        else load(noteId);
        showRecButton();
    }

    /** Leaving the screen doesn't stop the writing — the background service carries on. */
    @Override protected void onPause() { super.onPause(); TranscribeService.listener = null; if (!recording) save(); }

    // ------------------------------------------------------------------ pages

    private void newPage() {
        save();
        noteId = String.valueOf(System.currentTimeMillis());
        p().edit().putString("current", noteId).apply();
        page.setText("");
        page.setHeading(heading(Long.parseLong(noteId)));
        save();
    }

    private static String heading(long t) { return new SimpleDateFormat("EEEE d MMMM yyyy", Locale.UK).format(new Date(t)); }

    private void load(String id) {
        if (id == null) { newPage(); return; }
        try {
            String s = new String(Files.readAllBytes(new File(dir(), id + ".txt").toPath()), StandardCharsets.UTF_8);
            noteId = id;
            p().edit().putString("current", id).apply();
            page.setText(s);
            page.setHeading(heading(Long.parseLong(id)));
            page.setSelection(page.length());
        } catch (Exception e) {
            newPage();
        }
    }

    private void scheduleSave() {
        if (saving) return;
        saving = true;
        h.postDelayed(() -> { saving = false; save(); }, 800);
    }

    private void save() {
        if (noteId == null || page == null || TranscribeService.running) return;
        String text = committedText();
        try (FileOutputStream out = new FileOutputStream(new File(dir(), noteId + ".txt"))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private String committedText() {
        if (TranscribeService.running && noteId != null && noteId.equals(TranscribeService.noteId)) return TranscribeService.committed;
        return page.getText().toString();
    }

    private void pages() {
        if (TranscribeService.running) { Toast.makeText(this, "Stop writing first.", Toast.LENGTH_SHORT).show(); return; }
        File[] files = dir().listFiles((d, n) -> n.endsWith(".txt"));
        List<File> list = new ArrayList<>(files == null ? new ArrayList<>() : Arrays.asList(files));
        list.sort((a, b) -> b.getName().compareTo(a.getName()));
        List<String> names = new ArrayList<>();
        names.add("+  Start a fresh page");
        for (File f : list) {
            String id = f.getName().replace(".txt", "");
            String first = "";
            try { first = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim(); } catch (Exception ignored) {}
            if (first.length() > 40) first = first.substring(0, 40) + "…";
            names.add(heading(Long.parseLong(id)) + (first.isEmpty() ? "  (blank)" : "\n" + first));
        }
        new AlertDialog.Builder(this)
                .setTitle("Your pages")
                .setItems(names.toArray(new String[0]), (d, w) -> {
                    if (w == 0) newPage();
                    else load(list.get(w - 1).getName().replace(".txt", ""));
                })
                .setNeutralButton("Tear out this page", (d, w) -> confirmDelete())
                .show();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Tear out this page?")
                .setMessage("This page will be deleted for good.")
                .setPositiveButton("Tear it out", (d, w) -> {
                    //noinspection ResultOfMethodCallIgnored
                    new File(dir(), noteId + ".txt").delete();
                    noteId = null;
                    newPage();
                })
                .setNegativeButton("Keep it", null)
                .show();
    }

    // ------------------------------------------------------------------ pen

    private void applyPen() {
        int f = p().getInt("font", 0), ink = p().getInt("ink", 0);
        Typeface tf;
        try { tf = new Typeface.Builder(getAssets(), FONTS[f]).build(); } catch (Exception e) { tf = Typeface.SERIF; }
        page.setInk(tf, INKS[ink]);
        page.setTextSize(f == 0 ? 28 : f == 1 ? 22 : 21);
    }

    private void pen() {
        new AlertDialog.Builder(this)
                .setTitle("Handwriting")
                .setItems(FONT_NAMES, (d, w) -> {
                    p().edit().putInt("font", w).apply();
                    applyPen();
                    new AlertDialog.Builder(this)
                            .setTitle("Ink")
                            .setItems(INK_NAMES, (d2, w2) -> { p().edit().putInt("ink", w2).apply(); applyPen(); })
                            .show();
                })
                .show();
    }

    // ------------------------------------------------------------------ listening (done by TranscribeService)

    private final TranscribeService.Listener onText = (committed, partial) -> render(committed, partial);

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            List<String> ask = new ArrayList<>();
            ask.add(Manifest.permission.RECORD_AUDIO);
            if (Build.VERSION.SDK_INT >= 33) ask.add(Manifest.permission.POST_NOTIFICATIONS);
            requestPermissions(ask.toArray(new String[0]), 5);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition isn't available on this phone. Install or update the Google app.", Toast.LENGTH_LONG).show();
            return;
        }
        save();
        Intent i = new Intent(this, TranscribeService.class).setAction(TranscribeService.START).putExtra("note", noteId);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        recording = true;
        page.setFocusable(false);
        tickTimer();
        showRecButton();
    }

    private void stop() {
        startService(new Intent(this, TranscribeService.class).setAction(TranscribeService.STOP));
        recording = false;
        page.setFocusable(true);
        page.setFocusableInTouchMode(true);
        timer.setText("");
        showRecButton();
    }

    /** The page as the listener sees it: settled words, then the ones still being worked out in pale ink. */
    private void render(String committed, String partial) {
        boolean live = TranscribeService.running && noteId != null && noteId.equals(TranscribeService.noteId);
        if (recording && !live) { // stopped from the notification
            recording = false;
            page.setFocusable(true);
            page.setFocusableInTouchMode(true);
            timer.setText("");
            showRecButton();
        }
        if (!live && !recording) { load(noteId); return; }
        SpannableStringBuilder sb = new SpannableStringBuilder(committed);
        if (partial != null && !partial.isEmpty()) {
            String lead = committed.isEmpty() || committed.endsWith(" ") || committed.endsWith("\n") ? "" : " ";
            int st = sb.length();
            sb.append(lead).append(partial);
            int ink = page.getCurrentTextColor();
            sb.setSpan(new ForegroundColorSpan(Color.argb(110, Color.red(ink), Color.green(ink), Color.blue(ink))),
                    st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ignoreEdits = true;
        page.setText(sb);
        ignoreEdits = false;
        page.post(() -> page.setSelection(page.length()));
    }

    private boolean ignoreEdits;

    @Override
    protected void onResume() {
        super.onResume();
        TranscribeService.listener = onText;
        recording = TranscribeService.running;
        if (recording && TranscribeService.noteId != null) {
            if (!TranscribeService.noteId.equals(noteId)) {
                noteId = TranscribeService.noteId;
                page.setHeading(heading(Long.parseLong(noteId)));
            }
            page.setFocusable(false);
            render(TranscribeService.committed, TranscribeService.partial);
            tickTimer();
        }
        showRecButton();
    }

    private void tickTimer() {
        if (!recording || !TranscribeService.running) return;
        long s = (System.currentTimeMillis() - TranscribeService.startedAt) / 1000;
        timer.setText(String.format(Locale.UK, "%d:%02d", s / 60, s % 60));
        h.postDelayed(this::tickTimer, 500);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != 5) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start();
        else Toast.makeText(this, "The notebook needs the microphone to write down what's said.", Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ export

    /** The page as Markdown: a title, when it was recorded, then the words in paragraphs. */
    private String markdown() {
        String text = committedText().trim();
        String date = heading(Long.parseLong(noteId));
        String sessions = p().getString("sessions_" + noteId, "");
        StringBuilder md = new StringBuilder();
        md.append("# Notebook — ").append(date).append("\n\n");
        md.append("*Live transcript made on my phone").append(sessions.isEmpty() ? "" : ", recorded " + sessions)
          .append(". Words may be misheard — not yet checked.*\n\n");
        for (String para : text.split("\\n+")) {
            String t = para.trim();
            if (!t.isEmpty()) md.append(t).append("\n\n");
        }
        return md.toString().trim() + "\n";
    }

    private File writeMd() throws Exception {
        String name = "Notebook " + new SimpleDateFormat("yyyy-MM-dd HHmm", Locale.UK).format(new Date(Long.parseLong(noteId))) + ".md";
        File f = new File(ShareFiles.dir(this), name);
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(markdown().getBytes(StandardCharsets.UTF_8)); }
        return f;
    }

    private void share() {
        String text = committedText().trim();
        if (text.isEmpty()) { Toast.makeText(this, "This page is blank.", Toast.LENGTH_SHORT).show(); return; }
        String[] opts = {"Send .md to Claude to check", "Share .md file…", "Save .md to Downloads", "Copy the words"};
        new AlertDialog.Builder(this)
                .setTitle("Export this page")
                .setItems(opts, (d, w) -> {
                    try {
                        switch (w) {
                            case 0: sendTo("com.anthropic.claude"); break;
                            case 1: sendTo(null); break;
                            case 2: saveToDownloads(); break;
                            case 3:
                                ClipboardManager cm = getSystemService(ClipboardManager.class);
                                cm.setPrimaryClip(ClipData.newPlainText("Notebook", text));
                                Toast.makeText(this, "Copied.", Toast.LENGTH_SHORT).show();
                                break;
                        }
                    } catch (Exception e) {
                        Toast.makeText(this, "Couldn't export: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private static final String CHECK_ASK = "Please check this transcript of a recording for misheard words, wrong names or "
            + "technical terms (it's often about watchmaking and horology), punctuation and paragraph breaks. "
            + "Give me a corrected version as Markdown, and list anything you changed or weren't sure about.";

    private void sendTo(String pkg) throws Exception {
        File f = writeMd();
        Uri u = ShareFiles.uriFor(f);
        Intent i = new Intent(Intent.ACTION_SEND)
                .setType("text/markdown")
                .putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_SUBJECT, f.getName().replace(".md", ""))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(f.getName(), u));
        if (pkg != null) {
            i.putExtra(Intent.EXTRA_TEXT, CHECK_ASK);
            i.setPackage(pkg);
            try { startActivity(i); return; }
            catch (Exception e) {
                Toast.makeText(this, "The Claude app isn't installed — choose where to send it.", Toast.LENGTH_LONG).show();
                i.setPackage(null);
            }
        }
        startActivity(Intent.createChooser(i, "Send this page"));
    }

    private void saveToDownloads() throws Exception {
        if (Build.VERSION.SDK_INT < 29) { sendTo(null); return; }
        File f = writeMd();
        android.content.ContentValues cv = new android.content.ContentValues();
        cv.put(MediaStore.Downloads.DISPLAY_NAME, f.getName());
        cv.put(MediaStore.Downloads.MIME_TYPE, "text/markdown");
        cv.put(MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Notebook");
        Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
        if (u == null) throw new Exception("no space");
        try (java.io.OutputStream out = getContentResolver().openOutputStream(u)) {
            out.write(Files.readAllBytes(f.toPath()));
        }
        Toast.makeText(this, "Saved to Downloads › Notebook › " + f.getName(), Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ look

    private void showRecButton() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(29));
        if (recording) {
            g.setColor(Color.parseColor("#7A1F1F"));
            g.setStroke(dp(2), Deco.GOLD);
            rec.setText("■  Stop");
            rec.setTextColor(Deco.GOLD_LIGHT);
        } else {
            g.setColors(new int[]{Deco.GOLD_LIGHT, Deco.GOLD, Deco.GOLD_DARK});
            g.setOrientation(GradientDrawable.Orientation.TL_BR);
            rec.setText("●  Start writing");
            rec.setTextColor(Deco.ENAMEL);
        }
        rec.setBackground(g);
    }

    private Button barButton(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Deco.text(this));
        b.setTextColor(Deco.GOLD_LIGHT);
        b.setBackground(null);
        b.setMinWidth(dp(56));
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) { return Ui.dp(this, v); }
}
