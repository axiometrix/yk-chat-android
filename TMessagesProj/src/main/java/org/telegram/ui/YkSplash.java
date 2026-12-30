package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;

import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;

/**
 * YK Chat: lets the logo of the start screen (yk_splash, the system plays it) unfold and fold back once, when the app
 * is opened from its icon and its process is new. The system's screen stays until the first frame of the app, so that
 * frame waits. The rest is left to the system: with a listener for the end of its screen the whole window stayed
 * shifted down when a slow phone did not answer in two seconds.
 */
public final class YkSplash {

    /** From the start of the process until the system shows the first picture of the logo. */
    private static final int BEGIN_MS = 130;

    private static boolean shown;

    private YkSplash() {
    }

    /** After the activity has got its content. */
    public static void attach(Activity activity, Bundle savedInstanceState) {
        final boolean first = !shown;
        shown = true;
        // there is no such start screen before Android 12
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !first || savedInstanceState != null) {
            return;
        }
        final Intent intent = activity.getIntent();
        final long end = Process.getStartUptimeMillis() + BEGIN_MS + activity.getResources().getInteger(R.integer.splash_screen_duration);
        if (intent == null || !Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                || SystemClock.uptimeMillis() >= end || !SharedConfig.animationsEnabled()) {
            return;
        }
        final View window = activity.getWindow().getDecorView();
        window.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (SystemClock.uptimeMillis() < end) {
                    return false;
                }
                window.getViewTreeObserver().removeOnPreDrawListener(this);
                return true;
            }
        });
    }
}
