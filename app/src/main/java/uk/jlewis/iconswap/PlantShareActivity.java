package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/** Share text (for example an RHS lesson from Claude) to "Add to plant quiz". Nothing is shown but a short note. */
public class PlantShareActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        CharSequence text = i == null ? null : i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        List<Plants.Plant> found = Plants.parse(text == null ? "" : text.toString());
        if (found.isEmpty()) {
            Toast.makeText(this, "No plant names found in that. Look for lines like \u201cAcer palmatum (Japanese maple)\u201d.", Toast.LENGTH_LONG).show();
        } else {
            int n = Plants.addMine(this, found);
            StringBuilder names = new StringBuilder();
            for (int k = 0; k < Math.min(3, found.size()); k++) names.append(k == 0 ? "" : ", ").append(found.get(k).bot);
            if (found.size() > 3) names.append("\u2026");
            Toast.makeText(this, (n == 0 ? "Already in your plant quiz: " : "Added " + n + " to your plant quiz: ") + names, Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
