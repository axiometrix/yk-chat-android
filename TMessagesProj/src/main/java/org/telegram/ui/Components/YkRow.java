package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.utils.settings.YkSettings;

/** YK Chat: what the rows of the settings have in common when they look as in Telegram for iOS. */
public final class YkRow {

    /** Read once: the rows made before and after a change would not fit together. */
    public static final boolean IOS = YkSettings.iosLook.get();

    /** The background of a menu without glass, with the corners of the iOS look. */
    public static int popup(int resId) {
        if (IOS) {
            if (resId == R.drawable.popup_fixed_alert) {
                return R.drawable.yk_popup_round;
            } else if (resId == R.drawable.popup_fixed_alert2) {
                return R.drawable.yk_popup_round2;
            } else if (resId == R.drawable.popup_fixed_alert3) {
                return R.drawable.yk_popup_round3;
            } else if (resId == R.drawable.popup_fixed_alert4) {
                return R.drawable.yk_popup_round4;
            }
        }
        return resId;
    }

    /** The room the arrow takes at the end of a row, in dp. */
    public static final int ARROW = 15;
    /** The lines between rows end before the edge of their card, in dp. */
    public static final int DIVIDER_END = 16;
    public static final float SECTION_RADIUS = 24;
    /** The corners of the menus of glass. */
    public static final int MENU_RADIUS = IOS ? 22 : 12;

    /** The background of the sheets from the bottom. */
    public static final int SHEET = IOS ? org.telegram.messenger.R.drawable.yk_sheet_round : org.telegram.messenger.R.drawable.sheet_shadow_round;

    public static final int RED = 0xFFFF453A;
    public static final int PINK = 0xFFFF2D55;
    public static final int GREEN = 0xFF34C759;
    public static final int BLUE = 0xFF0A84FF;
    public static final int LIGHT_BLUE = 0xFF32ADE6;
    public static final int TEAL = 0xFF00C7BE;
    public static final int ORANGE = 0xFFFF9F0A;
    public static final int PURPLE = 0xFFAF52DE;
    public static final int GRAY = 0xFF8E8E93;
    public static final int VIOLET = 0xFF5E5CE6;

    private static Paint arrowPaint;

    private YkRow() {
    }

    public static int valueColorKey(int usual) {
        return IOS ? Theme.key_windowBackgroundWhiteGrayText : usual;
    }

    public static void drawArrow(Canvas canvas, View view, Theme.ResourcesProvider resourcesProvider) {
        if (arrowPaint == null) {
            arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            arrowPaint.setStyle(Paint.Style.STROKE);
            arrowPaint.setStrokeCap(Paint.Cap.ROUND);
            arrowPaint.setStrokeJoin(Paint.Join.ROUND);
        }
        arrowPaint.setStrokeWidth(AndroidUtilities.dpf2(1.8f));
        arrowPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider), view.isEnabled() ? 0.6f : 0.3f));
        final boolean rtl = LocaleController.isRTL;
        final float middle = view.getMeasuredHeight() / 2f;
        final float tip = rtl ? AndroidUtilities.dp(17) : view.getMeasuredWidth() - AndroidUtilities.dp(17);
        final float back = AndroidUtilities.dpf2(4.5f);
        final float from = tip + (rtl ? back : -back);
        canvas.drawLine(from, middle - back, tip, middle, arrowPaint);
        canvas.drawLine(tip, middle, from, middle + back, arrowPaint);
    }

    /** The end of a line between rows, from the edge. */
    public static int dividerEnd() {
        return IOS ? AndroidUtilities.dp(DIVIDER_END) : 0;
    }
}
