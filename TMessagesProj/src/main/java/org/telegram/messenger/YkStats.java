package org.telegram.messenger;

import android.os.Build;

import com.google.firebase.analytics.FirebaseAnalytics;

import org.telegram.utils.settings.YkSettings;

/**
 * Tells the developer how many phones use the app: Firebase counts the launches by a random number of the installation.
 * No event of the app's own is sent, and the manifest switches off the advertising id, the names of the pages and the rest.
 */
public final class YkStats {

    private YkStats() {
    }

    /** At a launch and when the user changes the switch in YK Mod. */
    public static void update() {
        try {
            final FirebaseAnalytics analytics = FirebaseAnalytics.getInstance(ApplicationLoader.applicationContext);
            analytics.setAnalyticsCollectionEnabled(YkSettings.statistics.get() && !isEmulator());
        } catch (Throwable e) {
            // a phone without Google's services
            FileLog.e(e);
        }
    }

    /** The developer's test phones are not users: 12 of the first 18 "phones" were these. */
    private static boolean isEmulator() {
        return Build.MODEL.startsWith("sdk_") || Build.MODEL.startsWith("Android SDK built for") || "ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE);
    }
}
