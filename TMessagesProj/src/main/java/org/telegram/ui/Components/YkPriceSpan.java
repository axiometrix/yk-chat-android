package org.telegram.ui.Components;

import android.os.Build;
import android.text.Spannable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.utils.code.highlight.CodeHighlighting;
import org.telegram.utils.settings.YkSettings;
import org.telegram.utils.text.PriceFinder;

/** A sum of money in a message. It keeps the color of the text and is only underlined: it is not a link. */
public class YkPriceSpan extends ClickableSpan {

    private static final int MAX_PRICES = 60;

    public final PriceFinder.Price price;
    public final String text;

    private YkPriceSpan(PriceFinder.Price price, String text) {
        this.price = price;
        this.text = text;
    }

    /** Marks the prices that are not a part of a link or of code. Safe to call again for the same text. */
    public static void addTo(CharSequence text) {
        if (!(text instanceof Spannable) || !YkSettings.priceInSom.get()) {
            return;
        }
        final Spannable spannable = (Spannable) text;
        for (PriceFinder.Price price : PriceFinder.find(text, MAX_PRICES)) {
            if (spannable.getSpans(price.start, price.end, ClickableSpan.class).length > 0
                || spannable.getSpans(price.start, price.end, URLSpanMono.class).length > 0
                || spannable.getSpans(price.start, price.end, CodeHighlighting.Span.class).length > 0) {
                continue;
            }
            spannable.setSpan(new YkPriceSpan(price, text.subSequence(price.start, price.end).toString()), price.start, price.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    @Override
    public void updateDrawState(@NonNull TextPaint paint) {
        if (Build.VERSION.SDK_INT >= 29) {
            final int color = paint.getColor();
            paint.underlineColor = (color & 0x00ffffff) | ((color >>> 24) * 2 / 5 << 24);
            paint.underlineThickness = AndroidUtilities.dpf2(1.33f);
        } else {
            paint.setUnderlineText(true);
        }
    }

    /** Where there is no menu for it, such as under a photo that is open. */
    @Override
    public void onClick(@NonNull View widget) {
        YkPriceMenu.showToast(widget.getContext(), this);
    }
}
