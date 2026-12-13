package uk.jlewis.iconswap;

import android.app.ActivityManager;
import android.content.Context;

/** Low-memory devices (such as a 2 GB tablet) get a lighter launcher: a ticking seconds hand instead of a sweep. */
final class Lite {
    private static Boolean on;

    private Lite() {}

    static boolean on(Context c) {
        if (on != null) return on;
        boolean lite = false;
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            lite = am.isLowRamDevice() || mi.totalMem < 3_500_000_000L;
        } catch (Exception ignored) {}
        on = lite;
        return lite;
    }
}
