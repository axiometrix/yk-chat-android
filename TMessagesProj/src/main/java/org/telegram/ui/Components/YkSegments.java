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
    /** Where each segment starts, and the end of the last one. */
    private final float[] edges;
    private int selected;
    private boolean down, dragging;
    private float downX, dragAt;

    public YkSegments(Context context, Theme.ResourcesProvider resourcesProvider, String[] titles, Utilities.Callback<Integer> onSelect) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.titles = titles;
        edges = new float[titles.length + 1];
        this.onSelect = onSelect;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        textPaint.setTextSize(AndroidUtilities.dp(14));
        textPaint.setTypeface(AndroidUtilities.bold());
        setContentDescription(TextUtils.join(", ", titles));
    }

    /** The glass must be made for this view and have a padding of 6dp. */
    public void setGlass(BlurredBackgroundDrawable drawable) {
        setBackground(drawable.setRadius(AndroidUtilities.dp(HEIGHT / 2f)).setPadding(AndroidUtilities.dp(6)));
    }

    public int getSelected() {
        return selected;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final float inset = AndroidUtilities.dp(6 + 3);
        float texts = 0;
        for (String title : titles) {
            texts += textPaint.measureText(title);
        }
        final int wanted = (int) Math.ceil(texts + 2 * inset + AndroidUtilities.dp(32) * titles.length);
        final int width = Math.min(wanted, MeasureSpec.getSize(widthMeasureSpec));
        final float side = (width - 2 * inset - texts) / titles.length;
        edges[0] = inset;
        for (int i = 0; i < titles.length; ++i) {
            edges[i + 1] = side >= AndroidUtilities.dp(12) ? edges[i] + textPaint.measureText(titles[i]) + side : inset + (width - 2 * inset) * (i + 1) / titles.length;
        }
        setMeasuredDimension(width, AndroidUtilities.dp(HEIGHT + 12));
    }

    private float edge(float at) {
        final int i = Utilities.clamp((int) at, titles.length - 1, 0);
        return AndroidUtilities.lerp(edges[i], edges[i + 1], at - i);
    }

    private int segmentAt(float x) {
        for (int i = 1; i < titles.length; ++i) {
            if (x < edges[i]) {
                return i - 1;
            }
        }
        return titles.length - 1;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float out = AndroidUtilities.dp(6), in = AndroidUtilities.dp(3);
        final boolean dark = Theme.isCurrentThemeDark();
        final float at = dragging ? position.set(dragAt, true) : position.set(selected);
        final float grow = AndroidUtilities.dp(2) * grabbed.set(down);
        rect.set(edge(at) - grow, out + in - grow, edge(at + 1) + grow, getMeasuredHeight() - out - in + grow);
        paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultTitle, resourcesProvider), dark ? 0.18f : 0.10f));
        canvas.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, paint);

        final float baseline = getMeasuredHeight() / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
        for (int i = 0; i < titles.length; ++i) {
            final float on = Math.max(0, 1f - Math.abs(at - i));
            textPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultTitle, resourcesProvider), 0.65f + 0.35f * on));
            final CharSequence title = TextUtils.ellipsize(titles[i], textPaint, edges[i + 1] - edges[i] - AndroidUtilities.dp(8), TextUtils.TruncateAt.END);
            canvas.drawText(title, 0, title.length(), (edges[i] + edges[i + 1]) / 2f - textPaint.measureText(title, 0, title.length()) / 2f, baseline, textPaint);
        }
    }

    /** The position, whole numbers at the middles of the segments. */
    private float positionAt(float x) {
        for (int i = 0; i < titles.length - 1; ++i) {
            final float from = (edges[i] + edges[i + 1]) / 2f, to = (edges[i + 1] + edges[i + 2]) / 2f;
            if (x < to) {
                return i + Math.max(0, (x - from) / (to - from));
            }
        }
        return titles.length - 1;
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
                dragAt = positionAt(event.getX());
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            final boolean was = dragging;
            down = dragging = false;
            if (action == MotionEvent.ACTION_UP) {
                select(was ? Math.round(dragAt) : segmentAt(event.getX()));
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
