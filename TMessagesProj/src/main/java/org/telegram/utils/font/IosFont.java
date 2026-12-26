package org.telegram.utils.font;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;

import androidx.annotation.Nullable;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.utils.settings.YkSettings;

/**
 * YK Chat: the look of the iOS system font. Apple licenses San Francisco for its own platforms only, so this is Inter
 * (SIL Open Font License, res/raw/yk_inter_license.txt), with Roboto's line metrics, which the layouts are made for.
 * The setting is read once per launch: paints and views keep the typeface they were created with.
 */
public final class IosFont {

    private static volatile Boolean enabled;
    private static volatile Typeface regular;

    private IosFont() {
    }

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
    }

    private static boolean isEnabled() {
        Boolean value = enabled;
        if (value == null) {
            if (ApplicationLoader.applicationContext == null) {
                return false;
            }
            try {
                value = isSupported() && YkSettings.iosFont.get();
            } catch (Throwable e) {
                // the widget engine's isolated process has no settings
                value = false;
            }
            enabled = value;
        }
        return value;
    }

    /** Null where the system's own font stays. */
    @Nullable
    public static Typeface regular() {
        if (!isEnabled()) {
            return null;
        }
        if (regular == null) {
            regular = load(R.font.yk_ios_regular);
        }
        return regular;
    }

    /** The replacement of one of the app's Roboto assets, or null. */
    @Nullable
    public static Typeface replace(String assetPath) {
        if (!isEnabled()) {
            return null;
        }
        switch (assetPath) {
            case "fonts/rmedium.ttf":
                return load(R.font.yk_ios_semibold);
            case "fonts/rextrabold.ttf":
                return load(R.font.yk_ios_extrabold);
            case "fonts/ritalic.ttf":
                return load(R.font.yk_ios_italic);
            case "fonts/rmediumitalic.ttf":
                return load(R.font.yk_ios_semibold_italic);
            default:
                return null;
        }
    }

    /** Makes it the font of the text views created with this context that do not set one. Call after setTheme(). */
    public static void apply(Context context) {
        if (regular() != null) {
            context.getTheme().applyStyle(R.style.YkIosFont, true);
        }
    }

    @Nullable
    private static Typeface load(int font) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return null;
        }
        try {
            return ApplicationLoader.applicationContext.getResources().getFont(font);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }
}
