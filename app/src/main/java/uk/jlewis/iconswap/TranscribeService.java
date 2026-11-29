package uk.jlewis.iconswap;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Listens and writes in the background, so the Notebook keeps going with the
 * screen off or while you use another app. A notification shows it's on.
 */
public class TranscribeService extends Service {

    interface Listener { void onText(String committed, String partial); }

    static final String START = "start", STOP = "stop";
    private static final String CH = "notebook";
    private static final int NOTE_ID = 21;

    // shared with the Notebook screen (same process)
    static volatile boolean running;
    static volatile String noteId;
    static volatile long startedAt;
    static volatile String committed = "", partial = "";
    static Listener listener;

    private final Handler h = new Handler(Looper.getMainLooper());
    private SpeechRecognizer sr;
    private PowerManager.WakeLock wake;
    private long lastWritten;
    private boolean muted;

    static File file(Context c, String id) {
        File d = new File(c.getFilesDir(), "notes");
        d.mkdirs();
        return new File(d, id + ".txt");
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (STOP.equals(action)) { finish(); return START_NOT_STICKY; }
        if (!START.equals(action) || running) return START_NOT_STICKY;

        noteId = intent.getStringExtra("note");
        try { committed = new String(Files.readAllBytes(file(this, noteId).toPath()), StandardCharsets.UTF_8); }
        catch (Exception e) { committed = ""; }
        if (!committed.isEmpty() && !committed.endsWith("\n")) committed += "\n";
        partial = "";
        startedAt = System.currentTimeMillis();
        lastWritten = 0;
        running = true;

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "Notebook", NotificationManager.IMPORTANCE_LOW));
        Notification n = note();
        if (Build.VERSION.SDK_INT >= 30) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(NOTE_ID, n);

        PowerManager pm = getSystemService(PowerManager.class);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JLewis:notebook");
        wake.acquire(4 * 60 * 60 * 1000L);
        muteBeeps();

        boolean onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
        sr = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(this) : SpeechRecognizer.createSpeechRecognizer(this);
        sr.setRecognitionListener(rl);
        listen();
        tell();
        return START_NOT_STICKY;
    }

    private Notification note() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, NotebookActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, TranscribeService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Notebook is writing")
                .setContentText("Tap to see the page")
                .setUsesChronometer(true).setWhen(startedAt).setShowWhen(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Stop", stop).build())
                .setOngoing(true).build();
    }

    private void listen() {
        if (!running) return;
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

    private final RecognitionListener rl = new RecognitionListener() {
        public void onReadyForSpeech(Bundle b) {}
        public void onBeginningOfSpeech() {}
        public void onRmsChanged(float v) {}
        public void onBufferReceived(byte[] b) {}
        public void onEndOfSpeech() {}
        public void onEvent(int t, Bundle b) {}

        public void onPartialResults(Bundle b) {
            List<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (r != null && !r.isEmpty()) { partial = r.get(0); tell(); }
        }

        public void onResults(Bundle b) {
            List<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            partial = "";
            if (r != null && !r.isEmpty()) write(r.get(0));
            tell();
            listen();
        }

        public void onError(int e) {
            partial = "";
            tell();
            if (!running) return;
            if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { finish(); return; }
            h.postDelayed(TranscribeService.this::listen, e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 600 : 150);
        }
    };

    /** A finished phrase: capitalised at a sentence start; a long pause starts a new paragraph. */
    private void write(String s) {
        s = s.trim();
        if (s.isEmpty()) return;
        StringBuilder t = new StringBuilder(committed);
        long now = System.currentTimeMillis();
        if (lastWritten > 0 && now - lastWritten > 8000 && t.length() > 0 && t.charAt(t.length() - 1) != '\n') {
            if (!t.toString().trim().matches("(?s).*[.!?]$")) t.append('.');
            t.append('\n');
        }
        lastWritten = now;
        String before = t.toString();
        boolean newSentence = before.trim().isEmpty() || before.trim().matches("(?s).*[.!?]$") || before.endsWith("\n");
        if (newSentence) s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        if (!before.isEmpty() && !before.endsWith(" ") && !before.endsWith("\n")) t.append(' ');
        t.append(s);
        committed = t.toString();
        save();
    }

    private void save() {
        if (noteId == null) return;
        try (FileOutputStream out = new FileOutputStream(file(this, noteId))) {
            out.write(committed.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private void tell() {
        Listener l = listener;
        if (l != null) { String c = committed, p = partial; h.post(() -> l.onText(c, p)); }
    }

    private void finish() {
        if (running) {
            // remember when this recording happened, for the export
            String when = new SimpleDateFormat("HH:mm", Locale.UK).format(new Date(startedAt)) + "–"
                    + new SimpleDateFormat("HH:mm", Locale.UK).format(new Date());
            android.content.SharedPreferences p = getSharedPreferences("notebook", MODE_PRIVATE);
            String prev = p.getString("sessions_" + noteId, "");
            p.edit().putString("sessions_" + noteId, prev.isEmpty() ? when : prev + ", " + when).apply();
        }
        running = false;
        partial = "";
        if (sr != null) { try { sr.cancel(); sr.destroy(); } catch (Exception ignored) {} sr = null; }
        save();
        tell();
        h.postDelayed(this::unmute, 400);
        if (wake != null && wake.isHeld()) wake.release();
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() { super.onDestroy(); if (running) finish(); unmute(); }

    /** Some phones beep every time listening restarts; hush that while writing. */
    private void muteBeeps() {
        AudioManager am = getSystemService(AudioManager.class);
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            muted = true;
        } catch (Exception ignored) {}
    }

    private void unmute() {
        if (!muted) return;
        AudioManager am = getSystemService(AudioManager.class);
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0);
        } catch (Exception ignored) {}
        muted = false;
    }
}
