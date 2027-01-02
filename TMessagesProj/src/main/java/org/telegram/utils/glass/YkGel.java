package org.telegram.utils.glass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.utils.settings.YkSettings;

import java.util.WeakHashMap;

/**
 * YK Chat: pieces of glass that move as drops. A view opens out of the place that was touched and goes back into it, or
 * its parts come out of one drop; the content at the rim of a drop is bent as by a lens (yk_gel.agsl). Only a layer
 * effect over the view: the view itself has its final place and size from the first frame, so taps and layout don't wait.
 */
public final class YkGel {

    /** The pieces one view may have. */
    public static final int MAX = 4;

    private static final float GROW_TIME = .62f;
    private static final float SHRINK_TIME = .2f;
    /** The distances of the effect were chosen on a screen of this density. */
    private static final float DENSITY = 2.6f;

    private static final WeakHashMap<View, Motion> motions = new WeakHashMap<>();

    private static float touchX, touchY;
    private static long touchTime;

    private YkGel() {
    }

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    public static boolean isEnabled() {
        return isSupported() && YkSettings.glassDrops.get() && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) && ValueAnimator.areAnimatorsEnabled();
    }

    /** The last touch of the main window: where a menu or a window comes from. */
    public static void onTouch(MotionEvent event) {
        final int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            touchX = event.getRawX();
            touchY = event.getRawY();
            touchTime = SystemClock.uptimeMillis();
        }
    }

    /** One piece: its place in the view, and the point it comes out of. */
    public static final class Piece {
        public final RectF shape = new RectF();
        public float radius;
        public float fromX, fromY;
        /** The smaller half of the drop it starts as, 0 for the usual one. */
        public float fromSize;
        /** Or the whole shape it starts as, in place of the point. */
        public final RectF from = new RectF();
    }

    public interface Pieces {
        /** Asked for before every frame, the view may change its size on the way. Returns how many there are. */
        int get(Piece[] pieces);
    }

    /** How a motion differs from that of a menu. */
    public static final class Style {
        /** Times slower. */
        public float pace = 1;
        /** The view is larger than its pieces, and the rest of it stays. */
        public boolean keep;
        /** A piece of glass over or beside the view that the drops come out of, in the view's coordinates. */
        public final RectF magnet = new RectF();
    }

    public interface ShapeOf {
        /** The radius. */
        float get(RectF shape);
    }

    /** The piece that fills a view, out of the touched place (or the corner that is nearer to the middle of the screen). */
    public static Pieces fromTouch(View view, ShapeOf shapeOf) {
        final boolean touched = SystemClock.uptimeMillis() - touchTime < 2500;
        final float touchX = YkGel.touchX, touchY = YkGel.touchY;
        final int[] location = new int[2];
        return pieces -> {
            final Piece piece = pieces[0];
            piece.radius = shapeOf.get(piece.shape);
            piece.fromSize = 0;
            view.getLocationOnScreen(location);
            final float inset = Math.min(piece.shape.width(), piece.shape.height()) * .225f;
            final float x, y;
            if (touched) {
                x = touchX - location[0];
                y = touchY - location[1];
            } else {
                x = location[0] + view.getWidth() / 2f > AndroidUtilities.displaySize.x / 2f ? piece.shape.right : piece.shape.left;
                y = piece.shape.top;
            }
            piece.fromX = clamp(x, piece.shape.left + inset, piece.shape.right - inset);
            piece.fromY = clamp(y, piece.shape.top + inset, piece.shape.bottom - inset);
            return 1;
        };
    }

    /** False where there are no drops: the caller plays its usual animation. */
    public static boolean grow(View view, Pieces pieces) {
        return play(view, pieces, false, null, new Style());
    }

    public static boolean grow(View view, Pieces pieces, Style style) {
        return play(view, pieces, false, null, style);
    }

    public static boolean shrink(View view, Pieces pieces, @Nullable Runnable end) {
        return play(view, pieces, true, end, new Style());
    }

    public static boolean isMoving(View view) {
        return motions.containsKey(view);
    }

    public static void stop(View view) {
        final Motion motion = motions.remove(view);
        if (motion != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motion.stop();
        }
    }

    private static boolean play(View view, Pieces pieces, boolean out, @Nullable Runnable end, Style style) {
        if (view == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isEnabled()) {
            return false;
        }
        stop(view);
        final Motion motion = new Motion(view, pieces, out, end, style);
        motions.put(view, motion);
        motion.start();
        return true;
    }

    private static float clamp(float value, float min, float max) {
        return min > max ? (min + max) / 2f : Math.max(min, Math.min(max, value));
    }

    /** A spring let go at 0 towards 1. */
    private static float spring(float t, float damping, float period) {
        if (t <= 0) {
            return 0;
        }
        final double w = 2 * Math.PI / period, k = Math.sqrt(1 - damping * damping);
        return (float) (1 - Math.exp(-damping * w * t) * (Math.cos(w * k * t) + damping / k * Math.sin(w * k * t)));
    }

    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private static final class Motion {

        private final View view;
        private final Pieces source;
        private final boolean out;
        private final Runnable end;
        private final Style style;
        private final RuntimeShader shader = new RuntimeShader(AndroidUtilities.readRes(R.raw.yk_gel));
        private final ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        private final Piece[] pieces = new Piece[MAX];
        private final float[] now = new float[MAX * 4], home = new float[MAX * 4], corner = new float[MAX * 2];
        private boolean stopped;

        Motion(@NonNull View view, Pieces source, boolean out, Runnable end, Style style) {
            this.style = style;
            this.view = view;
            this.source = source;
            this.out = out;
            this.end = end;
            for (int i = 0; i < MAX; i++) {
                pieces[i] = new Piece();
            }
            final float time = out ? SHRINK_TIME : GROW_TIME;
            animator.setInterpolator(null);
            animator.setDuration((long) (time * 1000 * style.pace));
            animator.addUpdateListener(a -> apply(a.getAnimatedFraction() * time));
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (stopped) {
                        return;
                    }
                    motions.remove(view);
                    // closed, the view stays a drop until its window has gone
                    if (!out) {
                        view.setRenderEffect(null);
                    }
                    if (end != null) {
                        end.run();
                    }
                }
            });
        }

        void start() {
            apply(0);
            animator.start();
        }

        void stop() {
            stopped = true;
            animator.cancel();
            view.setRenderEffect(null);
        }

        private void apply(float t) {
            final int width = view.getWidth(), height = view.getHeight();
            if (stopped || width <= 0 || height <= 0) {
                return;
            }
            final int count = Math.min(MAX, source.get(pieces));
            if (count <= 0) {
                view.setRenderEffect(null);
                return;
            }
            final float px = AndroidUtilities.density / DENSITY;
            final float across, along, q;
            if (out) {
                final float f = Math.min(1, t / SHRINK_TIME);
                across = along = 1 - f * f;
                q = 1 - f;
            } else {
                across = spring(t, .62f, .34f);
                along = spring(t - .02f, .62f, .38f);
                q = Math.min(1, t / .34f);
            }
            final float moving = 1 - q * q * (3 - 2 * q);
            for (int i = 0; i < MAX; i++) {
                final Piece piece = pieces[Math.min(i, count - 1)];
                final RectF shape = piece.shape;
                final float halfWidth = shape.width() / 2f, halfHeight = shape.height() / 2f;
                final float small = Math.min(halfWidth, halfHeight);
                final float start = piece.fromSize > 0 ? piece.fromSize : small * .45f;
                final boolean shaped = !piece.from.isEmpty();
                final float fromX = shaped ? piece.from.centerX() : piece.fromX, fromY = shaped ? piece.from.centerY() : piece.fromY;
                final float fromWidth = shaped ? piece.from.width() / 2f : start, fromHeight = shaped ? piece.from.height() / 2f : start;
                final float cx = fromX + (shape.centerX() - fromX) * across;
                final float cy = fromY + (shape.centerY() - fromY) * along;
                final float hw = Math.max(2, fromWidth + (halfWidth - fromWidth) * across);
                final float hh = Math.max(2, fromHeight + (halfHeight - fromHeight) * along);
                // the layer ends at the view's edges
                final float left = Math.max(0, cx - hw), right = Math.min(width, cx + hw);
                final float top = Math.max(0, cy - hh), bottom = Math.min(height, cy + hh);
                now[i * 4] = (left + right) / 2f;
                now[i * 4 + 1] = (top + bottom) / 2f;
                now[i * 4 + 2] = Math.max(2, (right - left) / 2f);
                now[i * 4 + 3] = Math.max(2, (bottom - top) / 2f);
                home[i * 4] = shape.centerX();
                home[i * 4 + 1] = shape.centerY();
                home[i * 4 + 2] = Math.max(2, halfWidth);
                home[i * 4 + 3] = Math.max(2, halfHeight);
                final float most = Math.min(now[i * 4 + 2], now[i * 4 + 3]);
                corner[i * 2] = most + (Math.min(piece.radius, most) - most) * q * q;
                corner[i * 2 + 1] = Math.min(piece.radius, small);
            }
            final float reach = 40 * px;
            float areaLeft = width, areaTop = height, areaRight = 0, areaBottom = 0;
            for (int i = 0; i < count; i++) {
                areaLeft = Math.min(areaLeft, Math.min(now[i * 4] - now[i * 4 + 2], home[i * 4] - home[i * 4 + 2]));
                areaTop = Math.min(areaTop, Math.min(now[i * 4 + 1] - now[i * 4 + 3], home[i * 4 + 1] - home[i * 4 + 3]));
                areaRight = Math.max(areaRight, Math.max(now[i * 4] + now[i * 4 + 2], home[i * 4] + home[i * 4 + 2]));
                areaBottom = Math.max(areaBottom, Math.max(now[i * 4 + 1] + now[i * 4 + 3], home[i * 4 + 1] + home[i * 4 + 3]));
            }
            final RectF magnet = style.magnet;
            shader.setFloatUniform("area", areaLeft - reach, areaTop - reach, areaRight + reach, areaBottom + reach);
            shader.setFloatUniform("keep", style.keep ? 1 : 0);
            shader.setFloatUniform("magnet", magnet.centerX(), magnet.centerY(), magnet.width() / 2f, magnet.height() / 2f);
            shader.setFloatUniform("count", count);
            shader.setFloatUniform("now", now);
            shader.setFloatUniform("home", home);
            shader.setFloatUniform("corner", corner);
            shader.setFloatUniform("join", (count > 1 ? 60 : 40) * px * moving);
            shader.setFloatUniform("rim", (30 + 60 * moving) * px);
            shader.setFloatUniform("bend", .62f * moving);
            shader.setFloatUniform("light", out ? 1 : 1 - clamp((t - .4f) / (GROW_TIME - .4f), 0, 1));
            shader.setFloatUniform("calm", q * q * q);
            final RenderEffect drops = RenderEffect.createRuntimeShaderEffect(shader, "img");
            final float blur = (out ? 10 * (1 - q) : 14 * Math.max(0, 1 - t / .13f)) * px;
            view.setRenderEffect(blur < .5f ? drops : RenderEffect.createChainEffect(drops, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.DECAL)));
        }
    }
}
