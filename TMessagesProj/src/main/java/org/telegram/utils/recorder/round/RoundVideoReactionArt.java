package org.telegram.utils.recorder.round;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import androidx.annotation.NonNull;
import androidx.core.graphics.PathParser;

/** YK Chat: the pictures of {@link RoundVideoReactionScene}, drawn once into a grid of {@link #COLUMNS} x {@link #ROWS} cells. */
final class RoundVideoReactionArt {

    static final int COLUMNS = 3;
    static final int ROWS = 3;
    private static final int CELL = 256;
    /** Kept clear around a picture, so that its neighbour does not shine through. */
    private static final float EDGE = 6;

    private static final String HEART = "M128,232 C60,178 20,138 20,86 C20,50 47,24 80,24 C100,24 118,34 128,51 C138,34 156,24 176,24 C209,24 236,50 236,86 C236,138 196,178 128,232 Z";
    private static final String THUMB = "M78,112 L112,112 L134,62 C138,48 142,36 142,24 C142,12 152,8 160,12 C178,22 180,48 174,74 L168,98 L216,98 C232,98 242,110 239,124 L222,196 C218,212 206,222 190,222 L128,222 C116,222 108,220 98,214 L78,204 Z "
        + "M20,110 L54,110 C60,110 64,114 64,120 L64,212 C64,218 60,222 54,222 L20,222 C14,222 10,218 10,212 L10,120 C10,114 14,110 20,110 Z";

    private RoundVideoReactionArt() {
    }

    @NonNull
    static Bitmap create() {
        final Bitmap bitmap = Bitmap.createBitmap(CELL * COLUMNS, CELL * ROWS, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        for (int cell = 0; cell < COLUMNS * ROWS; cell++) {
            canvas.save();
            canvas.translate(cell % COLUMNS * CELL, cell / COLUMNS * CELL);
            canvas.clipRect(0, 0, CELL, CELL);
            drawCell(canvas, cell);
            canvas.restore();
        }
        return bitmap;
    }

    private static void drawCell(Canvas canvas, int cell) {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        switch (cell) {
            case RoundVideoReactionScene.CELL_HEART: {
                final Path heart = PathParser.createPathFromPathData(HEART);
                paint.setShader(new RadialGradient(92, 78, 190, new int[]{0xFFFF7A86, 0xFFFF2D46, 0xFFC9082A}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
                canvas.drawPath(heart, paint);
                canvas.save();
                canvas.clipPath(heart);
                paint.setShader(null);
                paint.setMaskFilter(new BlurMaskFilter(9, BlurMaskFilter.Blur.NORMAL));
                paint.setColor(0x99FFFFFF);
                canvas.rotate(-38, 74, 72);
                canvas.drawOval(new RectF(42, 54, 106, 86), paint);
                canvas.restore();
                break;
            }
            case RoundVideoReactionScene.CELL_BALLOON: {
                // the picture is stretched to 1.6 of its width: a cell holds the balloon and its string
                final Path balloon = new Path();
                balloon.addOval(new RectF(16, EDGE, 240, 158), Path.Direction.CW);
                balloon.moveTo(128, 150);
                balloon.lineTo(108, 170);
                balloon.lineTo(148, 170);
                balloon.close();
                paint.setShader(new RadialGradient(92, 56, 175, new int[]{0xFFFFFFFF, 0xFFE8E8E8, 0xFF9A9A9A}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
                canvas.drawPath(balloon, paint);
                break;
            }
            case RoundVideoReactionScene.CELL_BALLOON_SHINE: {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4);
                paint.setColor(0x88FFFFFF);
                final Path string = new Path();
                string.moveTo(128, 170);
                string.cubicTo(150, 195, 106, 220, 130, 250);
                canvas.drawPath(string, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setMaskFilter(new BlurMaskFilter(7, BlurMaskFilter.Blur.NORMAL));
                paint.setColor(0xCCFFFFFF);
                canvas.rotate(-24, 78, 46);
                canvas.drawOval(new RectF(52, 32, 104, 58), paint);
                break;
            }
            case RoundVideoReactionScene.CELL_THUMB: {
                final Path thumb = PathParser.createPathFromPathData(THUMB);
                final Matrix fit = new Matrix();
                fit.setScale(0.9f, 0.9f, CELL / 2f, CELL / 2f);
                thumb.transform(fit);
                paint.setShader(new LinearGradient(0, 16, 0, 240, 0xFFFFFFFF, 0xFFDDE6F2, Shader.TileMode.CLAMP));
                canvas.drawPath(thumb, paint);
                break;
            }
            case RoundVideoReactionScene.CELL_BUBBLE: {
                final float c = CELL / 2f;
                paint.setShader(new RadialGradient(c * 0.75f, c * 0.55f, c * 1.5f, new int[]{0xFFFFFFFF, 0xFFDCDCDC, 0xFF8A8A8A}, new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
                canvas.drawCircle(c, c, c - EDGE, paint);
                break;
            }
            case RoundVideoReactionScene.CELL_GLOW: {
                final float c = CELL / 2f;
                paint.setShader(new RadialGradient(c, c, c - EDGE, new int[]{0xFFFFFFFF, 0xB0FFFFFF, 0x38FFFFFF, 0x00FFFFFF}, new float[]{0, 0.22f, 0.55f, 1}, Shader.TileMode.CLAMP));
                canvas.drawCircle(c, c, c - EDGE, paint);
                break;
            }
            case RoundVideoReactionScene.CELL_BAR:
                // the same along its whole length, soft across it
                paint.setShader(new LinearGradient(0, EDGE, 0, CELL - EDGE, new int[]{0x00FFFFFF, 0x59FFFFFF, 0xFFFFFFFF, 0x59FFFFFF, 0x00FFFFFF}, new float[]{0, 0.28f, 0.5f, 0.72f, 1}, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, CELL, CELL, paint);
                break;
            case RoundVideoReactionScene.CELL_CLOUD: {
                final Path cloud = new Path();
                cloud.addRoundRect(new RectF(14, 122, 242, 196), 37, 37, Path.Direction.CW);
                cloud.addCircle(92, 118, 46, Path.Direction.CW);
                cloud.addCircle(152, 104, 58, Path.Direction.CW);
                cloud.addCircle(196, 140, 36, Path.Direction.CW);
                paint.setShader(new LinearGradient(0, 46, 0, 198, 0xFFFFFFFF, 0xFFA9B4C4, Shader.TileMode.CLAMP));
                paint.setMaskFilter(new BlurMaskFilter(6, BlurMaskFilter.Blur.NORMAL));
                canvas.drawPath(cloud, paint);
                break;
            }
            case RoundVideoReactionScene.CELL_PAPER:
                paint.setColor(0xFFFFFFFF);
                canvas.drawRect(0, 0, CELL, CELL, paint);
                break;
        }
    }
}
