package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Invisible: opens Android's own file picker once, so you can choose Home Watch's status.txt and days.csv
 * in Google Drive. Android then lets the Electric screen read just those two files, with no Google sign-in here.
 */
public class ElectricPickActivity extends Activity {
    private static final int PICK = 52;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;   // coming back from the picker
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/*", "application/csv", "application/octet-stream"})
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(pick, PICK);
        } catch (Exception e) {
            Toast.makeText(this, "This phone has no file picker to open.", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null) { finish(); return; }
        List<Uri> uris = new ArrayList<>();
        ClipData cd = data.getClipData();
        if (cd != null) for (int k = 0; k < cd.getItemCount(); k++) uris.add(cd.getItemAt(k).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        for (Uri u : uris) {
            try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (Exception ignored) {}   // still readable for now; the screen asks again if it stops
        }
        Toast.makeText(this, "Reading the files\u2026", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String said = Electric.connect(getApplicationContext(), uris);
            runOnUiThread(() -> { Toast.makeText(this, said, Toast.LENGTH_LONG).show(); finish(); });
        }).start();
    }
}
