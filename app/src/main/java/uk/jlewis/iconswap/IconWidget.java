package uk.jlewis.iconswap;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Your custom icon, placed on the home screen as a tiny widget.
 * Widgets are drawn by this app, so the phone adds no badge and doesn't shrink the picture.
 */
public class IconWidget extends AppWidgetProvider {

    static final String ACTION_PINNED = "uk.jlewis.iconswap.PINNED";
    private static final String PREFS = "widgets";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static File file(Context c, String key) { return new File(c.getFilesDir(), key + ".png"); }

    /** Saves the icon waiting to be placed, before asking the home screen to add it. */
    static boolean savePending(Context c, Bitmap icon, String pkg, String label, boolean showLabel) {
        try (FileOutputStream out = new FileOutputStream(file(c, "pending"))) {
            icon.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            return false;
        }
        prefs(c).edit()
                .putString("pending_pkg", pkg)
                .putString("pending_label", label)
                .putBoolean("pending_show", showLabel)
                .apply();
        return true;
    }

    /** Gives the waiting icon to a newly placed widget. */
    private static boolean claimPending(Context c, int id) {
        SharedPreferences p = prefs(c);
        String pkg = p.getString("pending_pkg", null);
        File pending = file(c, "pending");
        if (pkg == null || !pending.exists()) return false;
        if (!pending.renameTo(file(c, "w" + id))) return false;
        p.edit()
                .putString("w" + id + "_pkg", pkg)
                .putString("w" + id + "_label", p.getString("pending_label", ""))
                .putBoolean("w" + id + "_show", p.getBoolean("pending_show", true))
                .remove("pending_pkg").remove("pending_label").remove("pending_show")
                .apply();
        return true;
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        if (ACTION_PINNED.equals(intent.getAction())) {
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                if (prefs(c).getString("w" + id + "_pkg", null) == null) claimPending(c, id);
                draw(c, AppWidgetManager.getInstance(c), id);
            }
            return;
        }
        super.onReceive(c, intent);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            if (prefs(c).getString("w" + id + "_pkg", null) == null) claimPending(c, id);
            draw(c, m, id);
        }
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = prefs(c).edit();
        for (int id : ids) {
            //noinspection ResultOfMethodCallIgnored
            file(c, "w" + id).delete();
            e.remove("w" + id + "_pkg").remove("w" + id + "_label").remove("w" + id + "_show");
        }
        e.apply();
    }

    static void draw(Context c, AppWidgetManager m, int id) {
        SharedPreferences p = prefs(c);
        String pkg = p.getString("w" + id + "_pkg", null);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_icon);
        if (pkg == null) {
            v.setTextViewText(R.id.label, "Set up in Lewis George");
            v.setViewVisibility(R.id.label, View.VISIBLE);
            m.updateAppWidget(id, v);
            return;
        }
        Bitmap bmp = BitmapFactory.decodeFile(file(c, "w" + id).getAbsolutePath());
        if (bmp != null) v.setImageViewBitmap(R.id.icon, bmp);
        String label = p.getString("w" + id + "_label", "");
        v.setTextViewText(R.id.label, label);
        v.setViewVisibility(R.id.label, p.getBoolean("w" + id + "_show", true) && !label.isEmpty() ? View.VISIBLE : View.GONE);

        Intent open = new Intent(c, OpenAppActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse("iconswap://widget/" + id))
                .putExtra("pkg", pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.root, pi);
        m.updateAppWidget(id, v);
    }

    /** Asks the home screen to place a new icon widget. */
    static boolean requestPin(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null || !m.isRequestPinAppWidgetSupported()) return false;
        Intent cb = new Intent(c, IconWidget.class).setAction(ACTION_PINNED);
        PendingIntent pi = PendingIntent.getBroadcast(c, (int) (System.currentTimeMillis() & 0xffff), cb,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        return m.requestPinAppWidget(new ComponentName(c, IconWidget.class), null, pi);
    }
}
