package uk.jlewis.iconswap;

import android.app.Activity;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Android sends this when an app asks to put a shortcut on the home screen,
 * e.g. Chrome's "Install and create shortcut" / "Add to Home screen".
 * We save it to J Lewis Home and say yes; nothing is shown on screen.
 */
public class PinShortcutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            LauncherApps la = getSystemService(LauncherApps.class);
            LauncherApps.PinItemRequest request = la.getPinItemRequest(getIntent());
            if (request != null && request.isValid()
                    && request.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                ShortcutInfo info = request.getShortcutInfo();
                if (info != null) {
                    String item = HomeStore.shortcutItem(info.getPackage(), info.getId());
                    CharSequence name = info.getShortLabel() != null ? info.getShortLabel() : info.getLongLabel();
                    Bitmap icon = null;
                    try {
                        icon = toBitmap(la.getShortcutIconDrawable(info, getResources().getDisplayMetrics().densityDpi));
                    } catch (Exception ignored) {}
                    HomeStore.rememberShortcut(this, item, name == null ? null : name.toString(), icon, info.getPackage());
                    HomeStore.add(this, "home", item);
                    if (request.accept()) {
                        Toast.makeText(this, "Added to J Lewis Home", Toast.LENGTH_SHORT).show();
                    } else {
                        HomeStore.remove(this, "home", item);
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't add that shortcut.", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private static Bitmap toBitmap(Drawable d) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) return ((BitmapDrawable) d).getBitmap();
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        if (w <= 1 || h <= 1) { w = 192; h = 192; }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(cv);
        return b;
    }
}
