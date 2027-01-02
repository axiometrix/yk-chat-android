package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.utils.font.AppTextPaint;

/** YK Chat: the switch of Telegram for iOS between two or three views of a page, in the place of its title. */
public class YkSegments extends View {

    private static final int HEIGHT = 40;

    private final Theme.ResourcesProvider resourcesProvider;
    private final String[] titles;
    private final Utilities.Callback<Integer> onSelect;
    private final TextPaint textPaint = new AppTextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final AnimatedFloat position = new AnimatedFloat(this, 0, 380, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat grabbed = new AnimatedFloat(this, 0, 260, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final int slop;
    private BlurredBackgroundDrawable glass;
    private int selected;
    private boolean down, dragging;
    private float downX, dragAt;

    public YkSegments(Context context, Theme.ResourcesProvider resourcesProvider, String[] titles, Utilities.Callback<Integer> onSelect) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.titles = titles;
        this.onSelect = onSelect;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        textPaint.setTextSize(AndroidUtilities.dp(14));
        textPaint.setTypeface(AndroidUtilities.bold());
        setContentDescription(TextUtils.join(", ", titles));
    }

    /** The glass must be made for this view and have a padding of 6dp. */
    public void setGlass(BlurredBackgroundDrawable drawable) {
        glass = drawable.setRadius(AndroidUtilities.dp(HEIGHT / 2f)).setPadding(AndroidUtilities.dp(6));
        invalidate();
    }

    public int getSelected() {
        return selected;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float widest = 0;
        for (String title : titles) {
            widest = Math.max(widest, textPaint.measureText(title));
        }
        final int wanted = (int) Math.ceil((widest + AndroidUtilities.dp(28)) * titles.length) + AndroidUtilities.dp(6 + 12);
        setMeasuredDimension(Math.min(wanted, MeasureSpec.getSize(widthMeasureSpec)), AndroidUtilities.dp(HEIGHT + 12));
    }

    private float segment() {
        return (getMeasuredWidth() - AndroidUtilities.dp(6 + 12)) / (float) titles.length;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float out = AndroidUtilities.dp(6), in = AndroidUtilities.dp(3);
        final boolean dark = Theme.isCurrentThemeDark();
        if (glass != null) {
            glass.setBounds(0, 0, getMeasuredWidth(), getMeasuredHeight());
            glass.draw(canvas);
        }
        final float segment = segment();
        final float at = dragging ? position.set(dragAt, true) : position.set(selected);
        final float grow = AndroidUtilities.dp(2) * grabbed.set(down);
        rect.set(out + in + at * segment - grow, out + in - grow, out + in + (at + 1) * segment + grow, getMeasuredHeight() - out - in + grow);
        paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultTitle, resourcesProvider), dark ? 0.18f : 0.10f));
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);

        final float baseline = getMeasuredHeight() / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
        for (int i = 0; i < titles.length; ++i) {
            final float on = Math.max(0, 1f - Math.abs(at - i));
            textPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultTitle, resourcesProvider), 0.65f + 0.35f * on));
            final CharSequence title = TextUtils.ellipsize(titles[i], textPaint, segment - AndroidUtilities.dp(8), TextUtils.TruncateAt.END);
            canvas.drawText(title, 0, title.length(), out + in + (i + 0.5f) * segment - textPaint.measureText(title, 0, title.length()) / 2f, baseline, textPaint);
        }
    }

    public void select(int index) {
        if (index == selected) {
            invalidate();
            return;
        }
        selected = index;
        invalidate();
        try {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        } catch (Exception ignore) {}
        onSelect.run(index);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        final int action = event.getActionMasked();
        final float in = AndroidUtilities.dp(6 + 3);
        if (action == MotionEvent.ACTION_DOWN) {
            down = true;
            dragging = false;
            downX = event.getX();
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!dragging && Math.abs(event.getX() - downX) > slop) {
                dragging = true;
            }
            if (dragging) {
                dragAt = Utilities.clamp((event.getX() - in) / segment() - 0.5f, titles.length - 1, 0);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            final boolean was = dragging;
            down = dragging = false;
            if (action == MotionEvent.ACTION_UP) {
                select(was ? Math.round(dragAt) : Utilities.clamp((int) ((event.getX() - in) / segment()), titles.length - 1, 0));
            }
        }
        invalidate();
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(titles[selected]);
        info.setClickable(true);
    }

    @Override
    public boolean performClick() {
        select((selected + 1) % titles.length);
        return super.performClick();
    }
}
