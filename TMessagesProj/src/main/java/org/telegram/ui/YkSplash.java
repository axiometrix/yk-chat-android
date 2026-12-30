package org.telegram.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;

/**
 * YK Chat: the logo of the start screen unfolds from its diamond (yk_splash, played by the system). When the app is
 * ready the same logo lies on top of it, folds back into the diamond (yk_splash_close) and fades away.
 */
public final class YkSplash {

    /** From the start of the process until the logo in yk_splash is complete, with the time the system needs. */
    private static final int OPEN_MS = 1150;
    /** Ours is on the screen before it moves. */
    private static final int HANDOVER_MS = 50;
    private static final int WAIT_MS = 1000;
    private static final int CLOSE_MS = 420;
    private static final int FADE_MS = 160;
    /** The system shows the middle two thirds of the picture, in 192dp. */
    private static final int SIZE_DP = 288;

    private static boolean shown;

    private YkSplash() {
    }

    /** After the activity has got its content. */
    public static void attach(Activity activity, Bundle savedInstanceState) {
        final boolean first = !shown;
        shown = true;
        // before Android 12 there is no start screen with a logo; it comes only when the app is opened from its icon
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !first || savedInstanceState != null) {
            return;
        }
        final Intent intent = activity.getIntent();
        final long opened = Process.getStartUptimeMillis();
        if (intent == null || !Intent.ACTION_MAIN.equals(intent.getAction()) || !intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                || SystemClock.uptimeMillis() - opened > 10_000 || !SharedConfig.animationsEnabled()) {
            return;
        }
        try {
            final Drawable logo = activity.getDrawable(R.drawable.yk_splash_close);
            if (!(logo instanceof Animatable)) {
                return;
            }
            final ViewGroup window = (ViewGroup) activity.getWindow().getDecorView();
            final FrameLayout cover = new FrameLayout(activity);
            cover.setBackgroundColor(Color.BLACK);
            final ImageView view = new ImageView(activity);
            view.setImageDrawable(logo);
            final int size = AndroidUtilities.dp(SIZE_DP);
            cover.addView(view, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            window.addView(cover, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            final boolean[] folding = new boolean[1];
            final Runnable fold = () -> {
                if (folding[0]) {
                    return;
                }
                folding[0] = true;
                ((Animatable) logo).start();
                cover.animate().alpha(0f).setStartDelay(CLOSE_MS - FADE_MS / 2).setDuration(FADE_MS)
                        .withEndAction(() -> window.removeView(cover));
            };
            // the system would fade its logo out first, so its screen is taken away at once: ours looks the same below it
            activity.getSplashScreen().setOnExitAnimationListener(splash -> {
                activity.getSplashScreen().clearOnExitAnimationListener();
                splash.remove();
                cover.postDelayed(fold, HANDOVER_MS);
            });

            // the system's start screen stays until our first frame: not before its logo is complete
            cover.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (SystemClock.uptimeMillis() - opened < OPEN_MS) {
                        return false;
                    }
                    cover.getViewTreeObserver().removeOnPreDrawListener(this);
                    // a start without the system's screen
                    cover.postDelayed(fold, WAIT_MS);
                    return true;
                }
            });
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
