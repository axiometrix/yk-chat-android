package org.telegram.ui.Components;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SvgHelper;
import org.telegram.messenger.YkYear;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.LauncherIconController.LauncherIcon;
import org.telegram.utils.font.IosFont;

import java.util.ArrayList;
import java.util.Calendar;

/** YK Chat: the picture with the user's year in it, of the size of a story. The one on the screen is the one that is shared. */
public final class YkYearCard {

    public static final int WIDTH = 1080, HEIGHT = 1920;
    private static final float MARGIN = 76, RIGHT = WIDTH - MARGIN;
    /** Between the name of the app and the last line. */
    private static final float TOP = 196, BOTTOM = 1772;
    private static final float YEAR_HEIGHT = 278, FRIENDS_TITLE = 64, FRIEND_HEIGHT = 89;
    private static final int WHITE = 0xFFFFFFFF;

    public enum Style {
        YK(LauncherIcon.DEFAULT, R.raw.default_pattern, 0xFF4A1FB8, 0xFF9A2FB0, 0xFFE0508E, 0xFFFFD166, 0xFFFF9EC4, .10f),
        SAMARKAND(LauncherIcon.SAMARKAND, R.raw.yk_pattern_samarkand, 0xFF0A4A86, 0xFF0D7FA3, 0xFF14A79B, 0xFFFFD98A, 0xFF9FF0E4, .16f),
        NEON(LauncherIcon.NEON, R.raw.yk_pattern_neon, 0xFF0A0618, 0xFF26104F, 0xFF4A0F55, 0xFFFF4FC3, 0xFF2BE0FF, .16f),
        NIGHT(LauncherIcon.NIGHT, R.raw.yk_pattern_night, 0xFF0B0D2A, 0xFF1D1858, 0xFF3B2A86, 0xFFFFE08A, 0xFFB3A6FF, .22f),
        GOLD(LauncherIcon.GOLD, R.raw.yk_pattern_gold, 0xFF14100A, 0xFF2B2010, 0xFF4A3414, 0xFFF1CF7A, 0xFFD9A441, .20f);

        public final LauncherIcon icon;
        private final int pattern;
        public final int top, middle, bottom;
        public final int accent, second;
        private final float patternAlpha;

        Style(LauncherIcon icon, int pattern, int top, int middle, int bottom, int accent, int second, float patternAlpha) {
            this.icon = icon;
            this.pattern = pattern;
            this.top = top;
            this.middle = middle;
            this.bottom = bottom;
            this.accent = accent;
            this.second = second;
            this.patternAlpha = patternAlpha;
        }
    }

    private final Canvas canvas;
    private final Style style;
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();

    private YkYearCard(Bitmap bitmap, Style style) {
        canvas = new Canvas(bitmap);
        this.style = style;
    }

    /** Not for the UI thread. Avatars are square and in the order of the friends. */
    public static Bitmap draw(Style style, YkYear.Summary summary, Bitmap[] avatars, String owner, boolean hideNames) {
        final Bitmap result = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        final YkYearCard card = new YkYearCard(result, style);
        card.drawBackground();
        card.drawContent(summary, avatars, owner, hideNames);
        return result;
    }

    /** What is seen while the chats are being counted. */
    public static Bitmap drawEmpty(Style style, int year) {
        final Bitmap result = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        final YkYearCard card = new YkYearCard(result, style);
        card.drawBackground();
        card.drawYear(year, 560, true);
        return result;
    }

    // --- parts

    private void drawBackground() {
        paint.setShader(new LinearGradient(0, 0, WIDTH * .55f, HEIGHT, new int[]{style.top, style.middle, style.bottom}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, HEIGHT, paint);
        drawGlow(WIDTH * .95f, HEIGHT * .10f, 640, style.second, .38f);
        drawGlow(WIDTH * .02f, HEIGHT * .52f, 620, style.accent, .16f);
        drawGlow(WIDTH * .80f, HEIGHT * .98f, 760, style.second, .22f);
        paint.setShader(null);

        final Bitmap pattern = SvgHelper.getBitmap(style.pattern, WIDTH, HEIGHT, WHITE);
        if (pattern != null) {
            paint.setAlpha((int) (0xFF * style.patternAlpha));
            canvas.drawBitmap(pattern, (WIDTH - pattern.getWidth()) / 2f, (HEIGHT - pattern.getHeight()) / 2f, paint);
            paint.setAlpha(0xFF);
            pattern.recycle();
        }
    }

    private void drawGlow(float x, float y, float radius, int color, float alpha) {
        paint.setShader(new RadialGradient(x, y, radius, ColorUtils.setAlphaComponent(color, (int) (0xFF * alpha)), ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, radius, paint);
    }

    private void drawContent(YkYear.Summary summary, Bitmap[] avatars, String owner, boolean hideNames) {
        final boolean hasMonths = summary.months != null && summary.messages > 0;
        final int friends = summary.friends.size();
        final float media = summary.voices >= 0 || summary.rounds >= 0 || summary.photos >= 0 ? 152 : 0;
        final float months = hasMonths ? 236 : 0;
        final float total = summary.sent >= 0 ? 228 : 172;
        // the parts stand apart by what is left of the height
        final float used = YEAR_HEIGHT + total + media + (FRIENDS_TITLE + friends * FRIEND_HEIGHT) + months;
        final int gaps = 2 + (media > 0 ? 1 : 0) + (months > 0 ? 1 : 0);
        final float gap = Math.min(96, (BOTTOM - TOP - used) / gaps);
        float y = TOP + Math.max(0, (BOTTOM - TOP - used - gap * gaps) / 2f);

        drawHeader(owner);
        drawYear(summary.year, y, false);
        y += YEAR_HEIGHT + gap;
        drawTotal(summary, y);
        y += total + gap;
        if (media > 0) {
            drawMedia(summary, y, media);
            y += media + gap;
        }
        drawFriends(summary, avatars, hideNames, y);
        y += FRIENDS_TITLE + friends * FRIEND_HEIGHT + gap;
        if (hasMonths) {
            drawMonths(summary, hideNames, y);
        }
        drawFooter(summary);
    }

    private void drawHeader(String owner) {
        final Bitmap icon = LauncherIconController.draw(style.icon, 84, 20);
        canvas.drawBitmap(icon, MARGIN, 82, paint);
        text(true, 44, WHITE, 1);
        canvas.drawText("YK Chat", MARGIN + 106, 139, text);
        final float left = MARGIN + 106 + text.measureText("YK Chat") + 60;
        text(false, 38, WHITE, .8f);
        drawRight(owner, RIGHT, 138, RIGHT - left);
    }

    private void drawYear(int year, float y, boolean centered) {
        final String number = String.valueOf(year);
        text(true, 58, style.accent, 1);
        final String title = getString(R.string.YkYear);
        canvas.drawText(title, centered ? (WIDTH - text.measureText(title)) / 2f : MARGIN + 6, y + 48, text);
        text(true, 330, WHITE, 1);
        text.setLetterSpacing(-.045f);
        final float width = text.measureText(number);
        // as wide as the card
        text.setTextSize(330 * (RIGHT - MARGIN) / width * (centered ? .9f : .7f));
        final float height = -text.ascent() * .74f;
        final float x = centered ? (WIDTH - text.measureText(number)) / 2f : MARGIN - 6;
        text.setShader(new LinearGradient(0, y + 70, WIDTH, y + 70 + height, new int[]{WHITE, WHITE, style.second}, new float[]{0, .3f, 1}, Shader.TileMode.CLAMP));
        canvas.drawText(number, x, y + 84 + height, text);
        text.setShader(null);
        text.setLetterSpacing(0);
    }

    private void drawTotal(YkYear.Summary summary, float y) {
        text(true, 128, WHITE, 1);
        text.setLetterSpacing(-.02f);
        final String number = format(summary.messages);
        canvas.drawText(number, MARGIN, y + 104, text);
        final float right = MARGIN + text.measureText(number) + 26;
        text.setLetterSpacing(0);
        text(true, 46, style.accent, 1);
        canvas.drawText(getString(R.string.YkYearMessages), right, y + 104, text);
        text(false, 40, WHITE, .86f);
        canvas.drawText(fit(formatString(R.string.YkYearPeople, format(summary.people), format(Math.max(1, Math.round(summary.messages / (float) summary.getDays())))), RIGHT - MARGIN), MARGIN + 4, y + 172, text);
        if (summary.sent >= 0) {
            canvas.drawText(fit(formatString(R.string.YkYearSent, format(summary.sent), format(summary.messages - summary.sent)), RIGHT - MARGIN), MARGIN + 4, y + 228, text);
        }
    }

    private void drawMedia(YkYear.Summary summary, float y, float height) {
        final int[] counts = {summary.voices, summary.rounds, summary.photos};
        final String[] titles = {getString(R.string.YkYearVoices), getString(R.string.YkYearRounds), getString(R.string.YkYearPhotos)};
        int known = 0;
        for (int count : counts) {
            known += count >= 0 ? 1 : 0;
        }
        final float space = 24, width = (RIGHT - MARGIN - space * (known - 1)) / known;
        float x = MARGIN;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] < 0) {
                continue;
            }
            rect.set(x, y, x + width, y + height);
            drawGlass(rect, 40);
            text(true, 60, WHITE, 1);
            canvas.drawText(fit(format(counts[i]), width - 56), x + 30, y + 74, text);
            text(false, 32, WHITE, .8f);
            canvas.drawText(fit(titles[i], width - 56), x + 30, y + 120, text);
            x += width + space;
        }
    }

    private void drawGlass(RectF bounds, float radius) {
        paint.setColor(0x1FFFFFFF);
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom, 0x66FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bounds, radius, radius, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(WHITE);
    }

    private void drawFriends(YkYear.Summary summary, Bitmap[] avatars, boolean hideNames, float y) {
        final ArrayList<YkYear.Friend> friends = summary.friends;
        if (friends.isEmpty()) {
            return;
        }
        text(true, 42, style.accent, 1);
        canvas.drawText(getString(R.string.YkYearFriends), MARGIN, y + 36, text);
        y += FRIENDS_TITLE;
        for (int i = 0; i < friends.size(); i++, y += FRIEND_HEIGHT) {
            final YkYear.Friend friend = friends.get(i);
            drawAvatar(hideNames ? null : avatars[i], i, MARGIN, y + 4, 72);
            text(true, 38, WHITE, 1);
            final String count = format(friend.messages);
            final float countWidth = text.measureText(count);
            drawRight(count, RIGHT, y + 38, RIGHT);
            text(false, 38, WHITE, 1);
            final float left = MARGIN + 98;
            canvas.drawText(fit(hideNames ? formatString(R.string.YkYearFriend, i + 1) : friend.name, RIGHT - countWidth - 30 - left), left, y + 38, text);

            final float length = RIGHT - left;
            rect.set(left, y + 56, RIGHT, y + 66);
            paint.setColor(0x26FFFFFF);
            canvas.drawRoundRect(rect, 5, 5, paint);
            rect.right = left + Math.max(12, length * friend.messages / Math.max(1, friends.get(0).messages));
            paint.setColor(WHITE);
            paint.setShader(new LinearGradient(left, 0, RIGHT, 0, style.accent, style.second, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, 5, 5, paint);
            paint.setShader(null);
        }
    }

    private void drawAvatar(@Nullable Bitmap avatar, int index, float x, float y, float size) {
        final float radius = size / 2f;
        if (avatar != null) {
            final BitmapShader shader = new BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            final Matrix matrix = new Matrix();
            matrix.setScale(size / avatar.getWidth(), size / avatar.getHeight());
            matrix.postTranslate(x, y);
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
            canvas.drawCircle(x + radius, y + radius, radius, paint);
            paint.setShader(null);
            return;
        }
        paint.setColor(0x33FFFFFF);
        canvas.drawCircle(x + radius, y + radius, radius, paint);
        paint.setColor(WHITE);
        text(true, 38, WHITE, 1);
        final String number = String.valueOf(index + 1);
        canvas.drawText(number, x + radius - text.measureText(number) / 2f, y + radius + 14, text);
    }

    private void drawMonths(YkYear.Summary summary, boolean hideNames, float y) {
        final String[] names = getString(R.string.YkYearMonths).split(",");
        final int best = summary.getBestMonth();
        text(false, 36, WHITE, .86f);
        final String friend = hideNames ? formatString(R.string.YkYearFriend, 1) : summary.friends.get(0).name;
        canvas.drawText(fit(formatString(R.string.YkYearBestMonth, fit(friend, 420), names[best]), RIGHT - MARGIN), MARGIN, y + 32, text);
        final float top = y + 62, bottom = y + 196;
        final float step = (RIGHT - MARGIN) / summary.months.length, width = step * .62f;
        for (int i = 0; i < summary.months.length; i++) {
            final float x = MARGIN + step * i + (step - width) / 2f;
            final float height = Math.max(8, (bottom - top) * summary.months[i] / Math.max(1, summary.months[best]));
            rect.set(x, bottom - height, x + width, bottom);
            paint.setColor(i == best ? style.accent : 0x4DFFFFFF);
            final float radius = Math.min(14, height / 2f);
            canvas.drawRoundRect(rect, radius, radius, paint);
            text(i == best, 26, i == best ? style.accent : WHITE, i == best ? 1 : .7f);
            final String letter = names[i].substring(0, 1).toUpperCase();
            canvas.drawText(letter, x + (width - text.measureText(letter)) / 2f, bottom + 36, text);
        }
        paint.setColor(WHITE);
    }

    private void drawFooter(YkYear.Summary summary) {
        final Calendar date = Calendar.getInstance();
        date.setTimeInMillis(summary.date * 1000L);
        final String month = getString(R.string.YkYearMonths).split(",")[date.get(Calendar.MONTH)];
        text(false, 30, WHITE, .66f);
        canvas.drawText(fit(formatString(R.string.YkYearFooter, date.get(Calendar.YEAR), date.get(Calendar.DAY_OF_MONTH), month), RIGHT - MARGIN), MARGIN, 1838, text);
    }

    // --- text

    private void text(boolean bold, float size, int color, float alpha) {
        final Typeface regular = IosFont.regular();
        text.setTypeface(bold ? AndroidUtilities.bold() : regular != null ? regular : Typeface.DEFAULT);
        text.setTextSize(size);
        text.setColor(ColorUtils.setAlphaComponent(color, (int) (0xFF * alpha)));
    }

    private void drawRight(String value, float right, float y, float maxWidth) {
        final String shown = fit(value, maxWidth);
        canvas.drawText(shown, right - text.measureText(shown), y, text);
    }

    private String fit(String value, float maxWidth) {
        return TextUtils.ellipsize(value, text, Math.max(0, maxWidth), TextUtils.TruncateAt.END).toString();
    }

    private static String format(int number) {
        return LocaleController.formatNumber(number, ' ');
    }
}
