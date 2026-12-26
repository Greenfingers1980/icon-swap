package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Adds or replaces subject card files: share one or several .md files to "Add to my study cards",
 * open one with Lewis George, or pick them from the subject screen. The "subject:" line in each
 * file decides which screen it belongs to.
 */
public class CardImportActivity extends Activity {
    private static final int PICK = 41;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        if (i != null && i.getBooleanExtra("pick", false)) {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/*", "application/octet-stream"});
            try { startActivityForResult(pick, PICK); return; } catch (Exception e) { finish(); return; }
        }
        handle(i);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK && res == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            if (data.getClipData() != null) {
                ClipData cd = data.getClipData();
                for (int k = 0; k < cd.getItemCount(); k++) uris.add(cd.getItemAt(k).getUri());
            } else if (data.getData() != null) uris.add(data.getData());
            importAll(uris, null);
        } else {
            finish();
        }
    }

    private void handle(Intent i) {
        if (i == null) { finish(); return; }
        List<Uri> uris = new ArrayList<>();
        String text = null;
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
            else { CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT); text = t == null ? null : t.toString(); }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            ArrayList<Uri> list = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        } else if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            uris.add(i.getData());
        }
        importAll(uris, text);
    }

    private void importAll(List<Uri> uris, String text) {
        List<String> done = new ArrayList<>();
        int skipped = 0;
        if (text != null) {
            String id = Cards.importText(this, text);
            String ct = id == null ? CourseText.importText(this, text) : null;
            if (id != null) done.add(Cards.shortName(id));
            else if (ct != null) done.add(Cards.shortName(ct) + " course text");
            else skipped++;
        }
        for (Uri u : uris) {
            try (InputStream in = getContentResolver().openInputStream(u)) {
                StringBuilder sb = new StringBuilder();
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
                String id = Cards.importText(this, sb.toString());
                String ct = id == null ? CourseText.importText(this, sb.toString()) : null;
                if (id != null) done.add(Cards.shortName(id));
                else if (ct != null) done.add(Cards.shortName(ct) + " course text");
                else skipped++;
            } catch (Exception e) { skipped++; }
        }
        String msg;
        if (done.isEmpty()) msg = "That isn\u2019t a study card file. It needs a \u201csubject:\u201d line, such as \u201csubject: rhs\u201d.";
        else msg = "Updated: " + String.join(", ", done) + (skipped > 0 ? " (" + skipped + " file" + (skipped == 1 ? "" : "s") + " not recognised)" : "");
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        Cards.forget();
        finish();
    }
}
