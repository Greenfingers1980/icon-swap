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
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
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
    private SpeechRecognizer sr;
    private boolean recording;
    private long startedAt;
    private int partialStart = -1;
    private String noteId;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int savedMusicVol = -1;
    private boolean saving;
    private long lastWritten;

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
            public void afterTextChanged(Editable s) { if (!recording) scheduleSave(); }
        });

        noteId = p().getString("current", null);
        if (noteId == null || !new File(dir(), noteId + ".txt").exists()) newPage();
        else load(noteId);
        showRecButton();
    }

    @Override protected void onPause() { super.onPause(); if (recording) stop(); save(); }
    @Override protected void onDestroy() { super.onDestroy(); if (sr != null) sr.destroy(); restoreSound(); }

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
        if (noteId == null || page == null) return;
        String text = committedText();
        try (FileOutputStream out = new FileOutputStream(new File(dir(), noteId + ".txt"))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private String committedText() {
        String all = page.getText().toString();
        return partialStart >= 0 && partialStart <= all.length() ? all.substring(0, partialStart) : all;
    }

    private void pages() {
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

    private void share() {
        String text = committedText().trim();
        if (text.isEmpty()) { Toast.makeText(this, "This page is blank.", Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this)
                .setItems(new String[]{"Share…", "Copy the words"}, (d, w) -> {
                    if (w == 0) {
                        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, "Notebook — " + heading(Long.parseLong(noteId)))
                                .putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(i, "Share this page"));
                    } else {
                        ClipboardManager cm = getSystemService(ClipboardManager.class);
                        cm.setPrimaryClip(ClipData.newPlainText("Notebook", text));
                        Toast.makeText(this, "Copied.", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    // ------------------------------------------------------------------ listening

    private void start() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 5);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition isn't available on this phone. Install or update the Google app.", Toast.LENGTH_LONG).show();
            return;
        }
        if (sr == null) {
            boolean onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
            sr = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(this) : SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(listener);
        }
        recording = true;
        lastWritten = 0;
        startedAt = System.currentTimeMillis();
        page.setFocusable(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        muteBeeps();
        // start writing on a fresh line if the page already has words
        String t = page.getText().toString();
        if (!t.isEmpty() && !t.endsWith("\n")) page.append("\n");
        listen();
        tickTimer();
        showRecButton();
    }

    private void stop() {
        recording = false;
        if (sr != null) { try { sr.stopListening(); sr.cancel(); } catch (Exception ignored) {} }
        clearPartial();
        page.setFocusable(true);
        page.setFocusableInTouchMode(true);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        h.postDelayed(this::restoreSound, 400);
        timer.setText("");
        save();
        showRecButton();
    }

    private void listen() {
        if (!recording) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-GB");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000);
        if (Build.VERSION.SDK_INT >= 33) i.putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY);
        try { sr.startListening(i); } catch (Exception e) { h.postDelayed(this::listen, 500); }
    }

    private final RecognitionListener listener = new RecognitionListener() {
        public void onReadyForSpeech(Bundle b) {}
        public void onBeginningOfSpeech() {}
        public void onRmsChanged(float v) {}
        public void onBufferReceived(byte[] b) {}
        public void onEndOfSpeech() {}
        public void onEvent(int t, Bundle b) {}

        public void onPartialResults(Bundle b) {
            List<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (r != null && !r.isEmpty() && !r.get(0).isEmpty()) showPartial(r.get(0));
        }

        public void onResults(Bundle b) {
            List<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            clearPartial();
            if (r != null && !r.isEmpty()) write(r.get(0));
            listen(); // carry straight on
        }

        public void onError(int e) {
            clearPartial();
            if (!recording) return;
            if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { stop(); return; }
            h.postDelayed(NotebookActivity.this::listen, e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 600 : 150);
        }
    };

    /** Words still being worked out, in paler ink at the end of the page. */
    private void showPartial(String s) {
        Editable e = page.getText();
        if (partialStart < 0) partialStart = e.length();
        String lead = needsSpace(e.subSequence(0, partialStart).toString()) ? " " : "";
        SpannableStringBuilder sp = new SpannableStringBuilder(lead + s);
        int ink = page.getCurrentTextColor();
        sp.setSpan(new ForegroundColorSpan(Color.argb(110, Color.red(ink), Color.green(ink), Color.blue(ink))), 0, sp.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        e.replace(partialStart, e.length(), sp);
        scrollToEnd();
    }

    private void clearPartial() {
        if (partialStart >= 0) {
            Editable e = page.getText();
            if (partialStart <= e.length()) e.delete(partialStart, e.length());
            partialStart = -1;
        }
    }

    /** A finished phrase, written in full ink and tidied into a sentence. */
    private void write(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        Editable e = page.getText();
        long now = System.currentTimeMillis();
        // a long pause starts a new paragraph
        if (lastWritten > 0 && now - lastWritten > 8000 && !e.toString().endsWith("\n")) {
            String t = e.toString().trim();
            if (!t.isEmpty() && !t.matches("(?s).*[.!?]$")) e.append(".");
            e.append("\n");
        }
        lastWritten = now;
        String before = e.toString();
        boolean newSentence = before.trim().isEmpty() || before.trim().matches("(?s).*[.!?]$") || before.endsWith("\n");
        if (newSentence) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        e.append((needsSpace(before) ? " " : "") + s);
        save();
        scrollToEnd();
    }

    private static boolean needsSpace(String before) { return !before.isEmpty() && !before.endsWith(" ") && !before.endsWith("\n"); }

    private void scrollToEnd() { page.post(() -> page.setSelection(page.length())); }

    private void tickTimer() {
        if (!recording) return;
        long s = (System.currentTimeMillis() - startedAt) / 1000;
        timer.setText(String.format(Locale.UK, "%d:%02d", s / 60, s % 60));
        h.postDelayed(this::tickTimer, 500);
    }

    /** Some phones beep each time listening restarts; hush that while writing. */
    private void muteBeeps() {
        AudioManager am = getSystemService(AudioManager.class);
        try {
            savedMusicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
        } catch (Exception ignored) {}
    }

    private void restoreSound() {
        if (savedMusicVol < 0) return;
        AudioManager am = getSystemService(AudioManager.class);
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0);
        } catch (Exception ignored) {}
        savedMusicVol = -1;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 5 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) start();
        else if (code == 5) Toast.makeText(this, "The notebook needs the microphone to write down what's said.", Toast.LENGTH_LONG).show();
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
