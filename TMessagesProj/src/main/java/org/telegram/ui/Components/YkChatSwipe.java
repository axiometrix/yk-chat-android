package org.telegram.ui.Components;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.utils.font.AppTextPaint;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell;

import java.util.ArrayList;

/**
 * YK Chat: the coloured round buttons behind a chat of the list, as in Telegram for iOS. They come out as the chat is
 * pulled aside; pulled far enough, the outermost one stretches and runs on release.
 * The first button of a side is the one next to the chat, the last one is the outermost.
 */
public class YkChatSwipe implements RecyclerView.OnItemTouchListener {

    public static class Button {
        public final int id;
        final int color;
        final Drawable icon;
        final String title;

        public Button(int id, int color, Drawable icon, String title) {
            this.id = id;
            this.color = color;
            this.icon = icon.mutate();
            this.icon.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            this.title = title;
        }
    }

    public interface Host {
        /** Whether a pull that started at this x, in this direction, is for the buttons of this chat. */
        boolean canSwipe(DialogCell cell, float x, boolean toLeft);

        ArrayList<Button> buttons(DialogCell cell, boolean right);

        /** @return true when the chat leaves the list and should be pulled out of it, {@link #onGone} follows then. */
        boolean onButton(DialogCell cell, int id);

        void onGone(DialogCell cell, int id);
    }

    private static final int SIZE = 50;
    private static final int STEP = 60;
    private static final int INSET = 10;
    private static final int EXPAND_AT = 100;

    private final RecyclerListView list;
    private final Theme.ResourcesProvider resourcesProvider;
    private final Host host;
    private final int slop;

    private DialogCell cell;
    private long dialogId;
    private boolean right;
    private ArrayList<Button> buttons = new ArrayList<>();
    private float width;

    private float downX, downY, startOffset;
    private DialogCell downCell;
    private boolean dragging, closedByTouch, maybe;
    private int pressed = -1;
    private VelocityTracker tracker;

    private boolean expanded;
    private float expandProgress;
    private ValueAnimator expandAnimator, moveAnimator;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new AppTextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public YkChatSwipe(RecyclerListView list, Theme.ResourcesProvider resourcesProvider, Host host) {
        this.list = list;
        this.resourcesProvider = resourcesProvider;
        this.host = host;
        slop = ViewConfiguration.get(list.getContext()).getScaledTouchSlop();
        textPaint.setTextSize(AndroidUtilities.dp(11));
        list.addOnItemTouchListener(this);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    close(true);
                }
            }
        });
        list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@NonNull View view) {
            }

            @Override
            public void onChildViewDetachedFromWindow(@NonNull View view) {
                if (view == cell) {
                    release();
                }
            }
        });
    }

    public boolean isOpen() {
        return cell != null;
    }

    /** The touch that has just ended only put the buttons away: it must not open the chat under it too. */
    public boolean tookTap() {
        final boolean was = closedByTouch;
        closedByTouch = false;
        return was;
    }

    public void close(boolean animated) {
        if (cell == null) {
            return;
        }
        if (animated) {
            moveTo(0, 0, this::release);
        } else {
            release();
        }
    }

    private void release() {
        final DialogCell was = cell;
        if (was == null) {
            return;
        }
        if (moveAnimator != null) {
            moveAnimator.removeAllListeners();
            moveAnimator.cancel();
            moveAnimator = null;
        }
        if (expandAnimator != null) {
            expandAnimator.cancel();
            expandAnimator = null;
        }
        cell = null;
        buttons = new ArrayList<>();
        pressed = -1;
        expanded = false;
        expandProgress = 0;
        was.setTranslationX(0);
        was.ykSwipe = null;
        was.invalidate();
    }

    private void moveTo(float target, long delay, Runnable after) {
        if (moveAnimator != null) {
            moveAnimator.removeAllListeners();
            moveAnimator.cancel();
        }
        final DialogCell moved = cell;
        if (moved == null) {
            return;
        }
        final ValueAnimator animator = moveAnimator = ValueAnimator.ofFloat(moved.getTranslationX(), target);
        animator.setDuration(320);
        animator.setStartDelay(delay);
        animator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        animator.addUpdateListener(a -> {
            if (cell == moved) {
                moved.setTranslationX((float) a.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (moveAnimator == animator) {
                    moveAnimator = null;
                }
                if (after != null && cell == moved) {
                    after.run();
                }
            }
        });
        animator.start();
    }

    private void setExpanded(boolean value, boolean haptic) {
        if (expanded == value) {
            return;
        }
        expanded = value;
        if (haptic && cell != null) {
            try {
                cell.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            } catch (Exception ignore) {}
        }
        if (expandAnimator != null) {
            expandAnimator.cancel();
        }
        expandAnimator = ValueAnimator.ofFloat(expandProgress, value ? 1 : 0);
        expandAnimator.setDuration(220);
        expandAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        expandAnimator.addUpdateListener(a -> {
            expandProgress = (float) a.getAnimatedValue();
            if (cell != null) {
                cell.invalidate();
            }
        });
        expandAnimator.start();
    }

    private boolean isInside(DialogCell view, float y) {
        final float top = view.getTop() + view.getTranslationY();
        return y >= top && y < top + view.getMeasuredHeight();
    }

    /** From the outer edge of the chat, 0 for the outermost. */
    private int buttonAt(float x) {
        if (cell == null || buttons.isEmpty()) {
            return -1;
        }
        final float offset = Math.abs(cell.getTranslationX());
        final float fromEdge = right ? cell.getMeasuredWidth() - x : x;
        if (fromEdge > offset) {
            return -1;
        }
        return Utilities.clamp((int) ((fromEdge - AndroidUtilities.dp(INSET / 2f)) / AndroidUtilities.dp(STEP)), buttons.size() - 1, 0);
    }

    private boolean start(DialogCell view, boolean toRightSide) {
        final ArrayList<Button> list = host.buttons(view, toRightSide);
        if (list == null || list.isEmpty()) {
            return false;
        }
        if (cell != view) {
            close(false);
        }
        cell = view;
        dialogId = view.getDialogId();
        right = toRightSide;
        buttons = list;
        width = AndroidUtilities.dp(2 * INSET + SIZE + STEP * (list.size() - 1));
        view.ykSwipe = this;
        return true;
    }

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        final int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragging = false;
            closedByTouch = false;
            maybe = false;
            pressed = -1;
            downX = e.getX();
            downY = e.getY();
            downCell = null;
            if (cell != null) {
                if (cell.getDialogId() != dialogId) {
                    release();
                } else if (isInside(cell, downY)) {
                    if (moveAnimator != null) {
                        moveAnimator.removeAllListeners();
                        moveAnimator.cancel();
                        moveAnimator = null;
                    }
                    downCell = cell;
                    startOffset = cell.getTranslationX();
                    pressed = buttonAt(downX);
                    cell.invalidate();
                    track(e, true);
                    list.cancelClickRunnables(true);
                    list.hideSelector(false);
                    list.requestDisallowInterceptTouchEvent(true);
                    return true;
                } else {
                    closedByTouch = true;
                    close(true);
                    return false;
                }
            }
            final View under = list.findChildViewUnder(downX, downY);
            if (under instanceof DialogCell && list.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                downCell = (DialogCell) under;
                startOffset = 0;
                maybe = true;
                track(e, true);
            }
        } else if (action == MotionEvent.ACTION_MOVE && maybe) {
            track(e, false);
            final float dx = e.getX() - downX, dy = e.getY() - downY;
            if (Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx) || e.getPointerCount() > 1) {
                maybe = false;
            } else if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                maybe = false;
                if (downCell.getParent() == list && host.canSwipe(downCell, downX, dx < 0) && start(downCell, dx < 0)) {
                    dragging = true;
                    downX += dx > 0 ? slop : -slop;
                    list.cancelClickRunnables(true);
                    list.hideSelector(false);
                    list.getParent().requestDisallowInterceptTouchEvent(true);
                    drag(e);
                    return true;
                }
            }
        } else if (action != MotionEvent.ACTION_MOVE) {
            maybe = false;
        }
        return false;
    }

    private void track(MotionEvent e, boolean fresh) {
        if (tracker == null) {
            tracker = VelocityTracker.obtain();
        } else if (fresh) {
            tracker.clear();
        }
        tracker.addMovement(e);
    }

    private void drag(MotionEvent e) {
        float offset = startOffset + e.getX() - downX;
        offset = right ? Math.min(0, offset) : Math.max(0, offset);
        cell.setTranslationX(offset);
        setExpanded(Math.abs(offset) - width > AndroidUtilities.dp(EXPAND_AT), true);
        cell.invalidate();
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
        if (cell == null) {
            return;
        }
        track(e, false);
        final int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            if (!dragging) {
                final float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    pressed = -1;
                    downX += dx > 0 ? slop : -slop;
                } else if (Math.abs(dy) > slop * 2) {
                    pressed = -1;
                    close(true);
                    return;
                }
            }
            if (dragging) {
                drag(e);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!dragging) {
                final int tapped = action == MotionEvent.ACTION_UP && pressed >= 0 && isInside(cell, e.getY()) && buttonAt(e.getX()) == pressed ? pressed : -1;
                pressed = -1;
                if (tapped >= 0) {
                    run(tapped);
                } else {
                    close(true);
                }
                return;
            }
            dragging = false;
            final float offset = Math.abs(cell.getTranslationX());
            if (action == MotionEvent.ACTION_UP && expanded) {
                run(0);
                return;
            }
            tracker.computeCurrentVelocity(1000);
            final float velocity = (right ? -1 : 1) * tracker.getXVelocity();
            final boolean open = Math.abs(velocity) > AndroidUtilities.dp(100) ? velocity > 0 : offset > width / 2;
            setExpanded(false, false);
            if (open && offset > 0) {
                moveTo(right ? -width : width, 0, null);
            } else {
                close(true);
            }
        }
    }

    private void run(int fromEdge) {
        final DialogCell view = cell;
        final int id = buttons.get(buttons.size() - 1 - fromEdge).id;
        if (host.onButton(view, id)) {
            moveTo(right ? -view.getMeasuredWidth() : view.getMeasuredWidth(), 0, () -> host.onGone(view, id));
        } else {
            setExpanded(false, false);
            close(true);
        }
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        if (disallowIntercept) {
            maybe = false;
        }
    }

    /** Called by the chat's row, under its own content. */
    public void draw(Canvas canvas, DialogCell view) {
        final float offset = Math.abs(view.getTranslationX());
        if (view != cell || offset <= 0) {
            return;
        }
        if (view.getDialogId() != dialogId) {
            view.post(this::release);
            return;
        }
        final int w = view.getMeasuredWidth(), h = view.getMeasuredHeight();
        final float size = AndroidUtilities.dp(SIZE), step = AndroidUtilities.dp(STEP), inset = AndroidUtilities.dp(INSET);
        final float over = Math.max(0, offset - width);
        final float textHeight = AndroidUtilities.dp(4 + 13);
        final float top = Math.max(AndroidUtilities.dp(2), (h - size - textHeight) / 2f);
        // pulled out of the list: the buttons stay behind and fade
        final float leaving = 1f - Utilities.clamp((offset - w * 0.8f) / (w * 0.2f), 1, 0);
        textPaint.setColor(Theme.getColor(Theme.key_chats_date, resourcesProvider));
        textPaint.setTypeface(AndroidUtilities.regular());

        canvas.save();
        if (right) {
            canvas.clipRect(w - offset, 0, w, h);
        } else {
            canvas.clipRect(0, 0, offset, h);
        }
        for (int i = buttons.size() - 1; i >= 0; --i) {
            final Button button = buttons.get(buttons.size() - 1 - i);
            final boolean outermost = i == 0;
            final float revealed = Utilities.clamp((offset - step * i) / (inset * 2 + size), 1, 0);
            if (revealed <= 0) {
                continue;
            }
            final float eased = 1f - (float) Math.pow(1f - revealed, 2.7f);
            final float scale = 0.3f + 0.7f * eased;
            float alpha = eased * leaving;
            if (!outermost) {
                alpha *= 1f - 0.3f * Math.min(1, over / AndroidUtilities.dp(EXPAND_AT));
            }
            // measured from the outer edge
            final float from = inset + step * i + (outermost ? 0 : over);
            final float to = from + size + (outermost ? over : 0);
            rect.set(right ? w - to : from, top, right ? w - from : to, top + size);
            float iconX = rect.centerX();
            if (outermost && expandProgress > 0) {
                iconX = AndroidUtilities.lerp(iconX, right ? rect.left + size / 2 : rect.right - size / 2, expandProgress);
            }

            canvas.save();
            canvas.scale(scale, scale, rect.centerX(), h / 2f);
            final int color = pressed == i ? Theme.blendOver(button.color, 0x1A000000) : button.color;
            paint.setColor(color);
            paint.setAlpha((int) (255 * alpha));
            canvas.drawRoundRect(rect, size / 2, size / 2, paint);

            final int icon = AndroidUtilities.dp(26);
            button.icon.setBounds((int) (iconX - icon / 2f), (int) (rect.centerY() - icon / 2f), (int) (iconX + icon / 2f), (int) (rect.centerY() + icon / 2f));
            button.icon.setAlpha((int) (255 * alpha));
            button.icon.draw(canvas);

            final float titleAlpha = alpha * (outermost ? 1f - expandProgress : 1f);
            if (titleAlpha > 0) {
                final CharSequence title = TextUtils.ellipsize(button.title, textPaint, step - AndroidUtilities.dp(2), TextUtils.TruncateAt.END);
                final int textAlpha = textPaint.getAlpha();
                textPaint.setAlpha((int) (textAlpha * titleAlpha));
                canvas.drawText(title, 0, title.length(), iconX - textPaint.measureText(title, 0, title.length()) / 2f, rect.bottom + AndroidUtilities.dp(4 + 10), textPaint);
                textPaint.setAlpha(textAlpha);
            }
            canvas.restore();
        }
        canvas.restore();
    }
}
