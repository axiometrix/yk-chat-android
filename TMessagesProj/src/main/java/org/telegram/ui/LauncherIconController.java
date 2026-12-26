package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;

public class LauncherIconController {
    public static void tryFixLauncherIconIfNeeded() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return;
            }
        }

        setIcon(LauncherIcon.DEFAULT);
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    /** YK Chat: the one on the home screen now. */
    public static LauncherIcon getIcon() {
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return icon;
            }
        }
        return LauncherIcon.DEFAULT;
    }

    /** YK Chat: a picture of the icon with round corners, as a launcher shows it. */
    public static Bitmap draw(LauncherIcon icon, int size, float radius) {
        final Bitmap layers = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(layers);
        // a launcher shows the middle two thirds of the layers
        final int outside = size / 4;
        for (int layer : new int[]{icon.background, icon.foreground}) {
            final Drawable drawable = ContextCompat.getDrawable(ApplicationLoader.applicationContext, layer);
            if (drawable != null) {
                drawable.setBounds(-outside, -outside, size + outside, size + outside);
                drawable.draw(canvas);
            }
        }
        final Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(result).drawRoundRect(0, 0, size, size, radius, radius, paint);
        return result;
    }

    public static void setIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        for (LauncherIcon i : LauncherIcon.values()) {
            pm.setComponentEnabledSetting(i.getComponentName(ctx), i == icon ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        // YK Chat: the logo in its own colors, all of them free. The keys are the names of the aliases in the manifest: the
        // older ones keep Telegram's names, so that a chosen icon survives an update.
        DEFAULT("DefaultIcon", R.mipmap.icon_background_clip, R.mipmap.icon_foreground, R.string.YkIconDefault),
        BLUE("VintageIcon", R.drawable.yk_icon_blue_bg, R.drawable.yk_icon_blue_fg, R.string.YkIconBlue),
        GREEN("AquaIcon", R.drawable.yk_icon_green_bg, R.drawable.yk_icon_green_fg, R.string.YkIconGreen),
        FIRE("TurboIcon", R.drawable.yk_icon_fire_bg, R.drawable.yk_icon_fire_fg, R.string.YkIconFire),
        GOLD("PremiumIcon", R.drawable.yk_icon_gold_bg, R.drawable.yk_icon_gold_fg, R.string.YkIconGold),
        NIGHT("NoxIcon", R.drawable.yk_icon_night_bg, R.drawable.yk_icon_night_fg, R.string.YkIconNight),
        WHITE("WhiteIcon", R.drawable.yk_icon_white_bg, R.drawable.yk_icon_white_fg, R.string.YkIconWhite),
        NEON("NeonIcon", R.drawable.yk_icon_neon_bg, R.drawable.yk_icon_neon_fg, R.string.YkIconNeon),
        GLASS("GlassIcon", R.drawable.yk_icon_glass_bg, R.drawable.yk_icon_glass_fg, R.string.YkIconGlass),
        SAMARKAND("SamarkandIcon", R.drawable.yk_icon_samarkand_bg, R.drawable.yk_icon_samarkand_fg, R.string.YkIconSamarkand);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
