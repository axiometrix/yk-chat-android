package org.telegram.ui.Cells;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.YkThemes;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.MotionBackgroundDrawable;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ScaleStateListAnimator;
import org.telegram.utils.font.AppTextPaint;

/** YK Chat: a row of cards with a small chat in each. A tap on one gives the app that look ({@link YkThemes}). */
public class YkThemesCell extends RecyclerListView {

    private static final int CARD_WIDTH = 100;
    private static final int CARD_HEIGHT = 160;
    private static final int TITLE_HEIGHT = 30;
    /** Around a card, for the ring of the chosen one. */
    private static final int RING = 2;
    /** The patterns are drawn for a whole screen: in a card their lines would be too thin to see. */
    private static final float PATTERN_ZOOM = 1.9f;

    private static final YkThemes.Look[] LOOKS = YkThemes.Look.values();

    /** By position. They live as long as the row does. */
    private final Bitmap[] pictures = new Bitmap[LOOKS.length + 1];

    public YkThemesCell(Context context, Runnable onChanged) {
        super(context);
        setPadding(0, dp(12), 0, dp(6));
        setFocusable(false);
        setItemAnimator(null);
        setLayoutAnimation(null);
        setSelectorDrawableColor(Color.TRANSPARENT);
        // a card that was out of sight during a change has to be bound again
        setItemViewCacheSize(0);

        setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false));
        setAdapter(new SelectionAdapter() {
            @Override
            public boolean isEnabled(ViewHolder holder) {
                return true;
            }

            @NonNull
            @Override
            public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new Holder(new CardView(parent.getContext()));
            }

            @Override
            public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
                ((CardView) holder.itemView).bind(position);
            }

            @Override
            public int getItemCount() {
                return pictures.length;
            }
        });
        addItemDecoration(new ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull State state) {
                final int position = parent.getChildAdapterPosition(view);
                outRect.left = dp(position == 0 ? 16 : 10);
                outRect.right = position == pictures.length - 1 ? dp(16) : 0;
            }
        });
        setOnItemClickListener((view, position) -> {
            YkThemes.show(getLook(position), view);
            for (int i = 0; i < getChildCount(); i++) {
                ((CardView) getChildAt(i)).updateChosen(true);
            }
            // shows that there is one more next to it
            final int margin = dp(40);
            if (view.getLeft() < margin) {
                smoothScrollBy(view.getLeft() - margin, 0);
            } else if (view.getRight() > getWidth() - margin) {
                smoothScrollBy(view.getRight() - getWidth() + margin, 0);
            }
            onChanged.run();
        });
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        final int height = getPaddingTop() + dp(CARD_HEIGHT + 2 * RING) + dp(TITLE_HEIGHT) + getPaddingBottom();
        super.onMeasure(MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthSpec), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    /** The first card is the look the user had before. */
    @Nullable
    private static YkThemes.Look getLook(int position) {
        return position == 0 ? null : LOOKS[position - 1];
    }

    private final class CardView extends View implements Theme.Colorable {

        private final Paint picturePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint placeholderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AppTextPaint titlePaint = new AppTextPaint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat chosenFactor = new AnimatedFloat(this, 0, 280, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final AnimatedFloat pictureAlpha = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.DEFAULT);
        private final Matrix matrix = new Matrix();
        private final RectF rect = new RectF();

        private int position = -1;
        private Bitmap picture;
        private BitmapShader shader;
        private String title = "";
        private boolean chosen;

        CardView(Context context) {
            super(context);
            linePaint.setStyle(Paint.Style.STROKE);
            titlePaint.setTextSize(dp(13));
            titlePaint.setTextAlign(Paint.Align.CENTER);
            ScaleStateListAnimator.apply(this, .04f, 1.5f);
        }

        void bind(int position) {
            if (this.position == position) {
                updateChosen(false);
                return;
            }
            this.position = position;
            final YkThemes.Look look = getLook(position);
            title = getString(look == null ? R.string.YkIconDefault : look.icon.title);
            setContentDescription(title);
            updateChosen(false);

            final YkThemes.Picture description = look == null ? YkThemes.getOwnPicture() : YkThemes.getPicture(look);
            placeholderPaint.setColor(description.intensity < 0 ? Color.BLACK : description.background[0]);
            setPicture(pictures[position], false);
            if (picture == null) {
                final Context context = getContext().getApplicationContext();
                Utilities.globalQueue.postRunnable(() -> {
                    final Bitmap drawn = drawPicture(context, description, dp(CARD_WIDTH), dp(CARD_HEIGHT));
                    AndroidUtilities.runOnUIThread(() -> {
                        pictures[position] = drawn;
                        if (this.position == position) {
                            setPicture(drawn, true);
                        }
                    });
                });
            }
        }

        private void setPicture(@Nullable Bitmap value, boolean animated) {
            picture = value;
            shader = value == null ? null : new BitmapShader(value, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            picturePaint.setShader(shader);
            pictureAlpha.set(value != null && !animated ? 1 : 0, true);
            invalidate();
        }

        void updateChosen(boolean animated) {
            chosen = YkThemes.getCurrent() == getLook(position);
            if (!animated) {
                chosenFactor.set(chosen ? 1 : 0, true);
            }
            invalidate();
        }

        @Override
        public void updateColors() {
            updateChosen(true);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(dp(CARD_WIDTH + 2 * RING), dp(CARD_HEIGHT + 2 * RING) + dp(TITLE_HEIGHT));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float factor = chosenFactor.set(chosen ? 1 : 0);
            final int accent = Theme.getColor(Theme.key_featuredStickers_addButton);
            final float ring = dpf2(RING);

            if (factor > 0) {
                rect.set(ring / 2f, ring / 2f, getWidth() - ring / 2f, dp(CARD_HEIGHT + 2 * RING) - ring / 2f);
                linePaint.setStrokeWidth(ring);
                linePaint.setColor(accent);
                linePaint.setAlpha((int) (0xFF * factor));
                canvas.drawRoundRect(rect, dp(19), dp(19), linePaint);
            }

            final float inset = ring + dpf2(2.33f) * factor;
            final float radius = dpf2(18) - dpf2(2.33f) * factor;
            rect.set(inset, inset, getWidth() - inset, dp(CARD_HEIGHT + 2 * RING) - inset);
            final float alpha = picture == null ? 0 : pictureAlpha.set(1);
            if (alpha < 1) {
                canvas.drawRoundRect(rect, radius, radius, placeholderPaint);
            }
            if (picture != null) {
                matrix.setScale(rect.width() / picture.getWidth(), rect.height() / picture.getHeight());
                matrix.postTranslate(rect.left, rect.top);
                shader.setLocalMatrix(matrix);
                picturePaint.setAlpha((int) (0xFF * alpha));
                canvas.drawRoundRect(rect, radius, radius, picturePaint);
            }
            // a light picture would run into a light page
            linePaint.setStrokeWidth(1);
            linePaint.setColor(0x14000000);
            canvas.drawRoundRect(rect, radius, radius, linePaint);

            titlePaint.setColor(ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), accent, factor));
            canvas.drawText(title, getWidth() / 2f, dp(CARD_HEIGHT + 2 * RING) + dp(20), titlePaint);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.RadioButton");
            info.setCheckable(true);
            info.setChecked(chosen);
        }
    }

    /** Not for the UI thread. The sizes are in hundredths of the width. */
    @Nullable
    private static Bitmap drawPicture(Context context, YkThemes.Picture picture, int width, int height) {
        try {
            final Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(result);
            final float unit = width / 100f;

            final int[] colors = picture.background;
            final MotionBackgroundDrawable background = new MotionBackgroundDrawable(colors[0], colors[1], colors[2], colors[3], true);
            final int patternWidth = (int) (width * PATTERN_ZOOM);
            final Bitmap pattern = SvgHelper.getBitmap(picture.pattern, patternWidth, 2 * patternWidth, Color.WHITE, 1f, SvgHelper.ScaleMode.ByWidth);
            if (pattern != null) {
                final int x = Math.max(0, (pattern.getWidth() - width) / 2), y = Math.max(0, (pattern.getHeight() - height) / 2);
                final int w = Math.min(width, pattern.getWidth()), h = Math.min(height, pattern.getHeight());
                background.setPatternBitmap(picture.intensity, Bitmap.createBitmap(pattern, x, y, w, h));
                background.setPatternColorFilter(background.getPatternColor());
            }
            background.setBounds(0, 0, width, height);
            background.draw(canvas);

            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            final Path path = new Path();
            final RectF rect = new RectF();

            rect.set(8 * unit, 14 * unit, 64 * unit, 46 * unit);
            paint.setColor(picture.inBubble);
            drawBubble(canvas, path, rect, unit, false, paint);
            paint.setColor(getLineColor(picture.inBubble));
            drawLine(canvas, rect, 9, 10, 38, unit, paint);
            drawLine(canvas, rect, 9, 19, 24, unit, paint);

            rect.set(40 * unit, 52 * unit, 92 * unit, 75 * unit);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, picture.outBubble[0], picture.outBubble[1], Shader.TileMode.CLAMP));
            paint.setColor(Color.BLACK);
            drawBubble(canvas, path, rect, unit, true, paint);
            paint.setShader(null);
            paint.setColor(getLineColor(ColorUtils.blendARGB(picture.outBubble[0], picture.outBubble[1], .5f)));
            drawLine(canvas, rect, 9, 9.5f, 33, unit, paint);

            final int size = (int) (46 * unit);
            final Bitmap icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            final Canvas iconCanvas = new Canvas(icon);
            // an adaptive icon is larger than what a launcher shows of it
            final int extra = (int) (size * .275f);
            for (int layer : new int[]{picture.icon.background, picture.icon.foreground}) {
                final Drawable drawable = ContextCompat.getDrawable(context, layer);
                if (drawable != null) {
                    drawable.setBounds(-extra, -extra, size + extra, size + extra);
                    drawable.draw(iconCanvas);
                }
            }
            final float left = (width - size) / 2f, top = height - size - 15 * unit;
            rect.set(left, top, left + size, top + size);
            final BitmapShader iconShader = new BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            final Matrix iconMatrix = new Matrix();
            iconMatrix.setTranslate(left, top);
            iconShader.setLocalMatrix(iconMatrix);
            paint.setColor(Color.BLACK);
            paint.setShader(iconShader);
            paint.setShadowLayer(7 * unit, 0, 2 * unit, 0x50000000);
            canvas.drawRoundRect(rect, 13 * unit, 13 * unit, paint);
            return result;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static void drawBubble(Canvas canvas, Path path, RectF rect, float unit, boolean out, Paint paint) {
        final float round = 11 * unit, tail = 3 * unit;
        final float right = out ? tail : round, left = out ? round : tail;
        path.rewind();
        path.addRoundRect(rect, new float[]{round, round, round, round, right, right, left, left}, Path.Direction.CW);
        canvas.drawPath(path, paint);
    }

    /** Stands for a line of text. */
    private static void drawLine(Canvas canvas, RectF bubble, float x, float y, float width, float unit, Paint paint) {
        final float left = bubble.left + x * unit, top = bubble.top + y * unit;
        canvas.drawRoundRect(left, top, left + width * unit, top + 4 * unit, 2 * unit, 2 * unit, paint);
    }

    private static int getLineColor(int bubble) {
        return AndroidUtilities.computePerceivedBrightness(bubble) > .705f ? 0x4D000000 : 0x99FFFFFF;
    }
}
