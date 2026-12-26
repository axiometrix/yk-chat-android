package org.telegram.utils.glass;

import android.graphics.RenderEffect;
import android.os.Build;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.utils.RenderNodeEffects;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.utils.settings.YkSettings;

/**
 * YK Chat: how clear the liquid glass is. The usual one is a bright tint over a blur; a clear one shows what is under it
 * almost sharp, and its rim refracts. Read once: the sources and the drawables of all the screens have to agree on it.
 */
public final class ClearGlass {

    /** 0 for the usual glass, 1 for no tint at all. */
    public static final float CLARITY = Math.max(0, Math.min(100, YkSettings.glassClarity.get())) / 100f;

    private ClearGlass() {
    }

    public static boolean isEnabled() {
        return CLARITY > 0;
    }

    public static int tint(int color) {
        return Theme.multAlpha(color, 1f - CLARITY);
    }

    /** The blur of the usual glass in dp, less for a clear one. */
    public static float blur(float usual) {
        return usual + (1.5f - usual) * CLARITY;
    }

    /** The fades under the headers stay soft, or the scrolled texts would mix with the titles: the blur that is missing there, in px. */
    public static float missingBlur(float usual, int downsample) {
        final float left = blur(usual);
        return isEnabled() && left < usual ? AndroidUtilities.dpf2((float) Math.sqrt(usual * usual - left * left)) / downsample : 0;
    }

    /** A weaker blur needs a finer source. */
    public static int downsample(int usual) {
        return CLARITY >= 0.5f ? 2 : usual;
    }

    /** The usual glass makes up for its tint with saturated colors, through a clear one they would be off. */
    @RequiresApi(api = Build.VERSION_CODES.S)
    public static RenderEffect saturation() {
        return isEnabled() ? RenderNodeEffects.createSaturationXRenderEffect(1.2f + 1.8f * (1f - CLARITY) * (1f - CLARITY)) : RenderNodeEffects.getSaturationX3RenderEffect();
    }
}
