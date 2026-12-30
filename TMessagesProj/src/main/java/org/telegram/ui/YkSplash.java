package org.telegram.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.window.SplashScreenView;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;

import java.time.Duration;
import java.time.Instant;

/**
 * YK Chat: the logo of the start screen unfolds from its diamond (yk_splash, played by the system). When the app is
 * ready the logo folds back into the diamond (yk_splash_close) and the start screen fades away.
 */
public final class YkSplash {

    /** When the logo in yk_splash is complete, and how long yk_splash_close takes. */
    private static final int OPEN_MS = 1000;
    private static final int CLOSE_MS = 420;
    private static final int FADE_MS = 160;

    private YkSplash() {
    }

    public static void attach(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        try {
            activity.getSplashScreen().setOnExitAnimationListener(view -> close(activity, view));
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static void close(Activity activity, SplashScreenView splash) {
        try {
            final View icon = splash.getIconView();
            final Instant start = splash.getIconAnimationStart();
            if (icon == null || icon.getWidth() == 0 || start == null || !SharedConfig.animationsEnabled()) {
                splash.remove();
                return;
            }
            // the logo is not cut off half open
            final long wait = OPEN_MS - Duration.between(start, Instant.now()).toMillis();
            splash.postDelayed(() -> fold(activity, splash, icon), Math.max(0, Math.min(OPEN_MS, wait)));
        } catch (Throwable e) {
            FileLog.e(e);
            splash.remove();
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private static void fold(Activity activity, SplashScreenView splash, View icon) {
        try {
            if (activity.isDestroyed() || !splash.isAttachedToWindow()) {
                splash.remove();
                return;
            }
            final Drawable logo = activity.getDrawable(R.drawable.yk_splash_close);
            final ImageView view = new ImageView(activity);
            view.setImageDrawable(logo);
            final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(icon.getWidth(), icon.getHeight());
            splash.addView(view, params);
            final int[] iconPlace = new int[2], splashPlace = new int[2];
            icon.getLocationInWindow(iconPlace);
            splash.getLocationInWindow(splashPlace);
            view.setTranslationX(iconPlace[0] - splashPlace[0]);
            view.setTranslationY(iconPlace[1] - splashPlace[1]);
            // the system's picture goes when ours, which looks the same, has been drawn
            view.postOnAnimation(() -> view.postOnAnimation(() -> {
                icon.setVisibility(View.INVISIBLE);
                ((Animatable) logo).start();
                splash.animate().alpha(0f).setStartDelay(CLOSE_MS - FADE_MS / 2).setDuration(FADE_MS).setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        splash.remove();
                    }
                });
            }));
        } catch (Throwable e) {
            FileLog.e(e);
            splash.remove();
        }
    }
}
