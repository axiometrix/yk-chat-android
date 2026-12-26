package org.telegram.utils.font;

import android.graphics.Typeface;
import android.text.TextPaint;

/** A paint that starts with the app's regular font rather than the system's: use it wherever text is drawn by hand. */
public class AppTextPaint extends TextPaint {

    public AppTextPaint() {
        this(0);
    }

    public AppTextPaint(int flags) {
        super(flags);
        final Typeface typeface = IosFont.regular();
        if (typeface != null) {
            setTypeface(typeface);
        }
    }
}
