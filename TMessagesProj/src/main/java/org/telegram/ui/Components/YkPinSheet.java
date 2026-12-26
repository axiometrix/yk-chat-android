package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.YkLock;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.utils.settings.YkSettings;

/** YK Chat: asks for the PIN of the hidden chats ({@link YkLock}) or lets the user think one up. */
public class YkPinSheet extends BottomSheet {

    private static final int KEY_SIZE = 68;
    /** The lock closes before this frame of its animation and opens after it. */
    private static final int LOCKED_FRAME = 37;

    private final Activity activity;
    /** What the user does here: enters the PIN, or thinks one up and repeats it. */
    private final boolean creates;
    private final Runnable done;
    private final RLottieImageView iconView;
    private final TextView titleView;
    private final TextView textView;
    private final DotsView dotsView;
    private final View fingerprintKey;
    private final Runnable pauseTicker = this::updatePause;
    private String entered = "";
    /** While creating: the PIN to be repeated. */
    private String first;
    private boolean busy;
    private BiometricPrompt fingerprintPrompt;

    /** Runs done after the right PIN or fingerprint; dismissed runs in any case, after it. */
    public static void unlock(Activity activity, Theme.ResourcesProvider resourcesProvider, Runnable done, Runnable dismissed) {
        show(new YkPinSheet(activity, false, resourcesProvider, done), dismissed);
    }

    public static void create(Activity activity, Theme.ResourcesProvider resourcesProvider, Runnable done) {
        show(new YkPinSheet(activity, true, resourcesProvider, done), null);
    }

    private static void show(YkPinSheet sheet, Runnable dismissed) {
        sheet.setOnDismissListener(dialog -> {
            AndroidUtilities.cancelRunOnUIThread(sheet.pauseTicker);
            if (dismissed != null) {
                dismissed.run();
            }
        });
        sheet.show();
        sheet.askFingerprint();
    }

    public static boolean canUseFingerprint(Context context) {
        return BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS;
    }

    private YkPinSheet(Activity activity, boolean creates, Theme.ResourcesProvider resourcesProvider, Runnable done) {
        super(activity, true, resourcesProvider);
        this.activity = activity;
        this.creates = creates;
        this.done = done;
        fixNavigationBarKey(Theme.key_dialogBackground);

        final LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);

        final FrameLayout iconLayout = new FrameLayout(activity);
        ThemeBind.fillBackground(iconLayout, Theme.createCircleDrawable(dp(72), getThemedColor(Theme.key_featuredStickers_addButton)), ThemeBind.of(Theme.key_featuredStickers_addButton), resourcesProvider);
        iconView = new RLottieImageView(activity);
        iconView.setScaleType(ImageView.ScaleType.CENTER);
        iconView.setAnimation(R.raw.passcode_lock, 58, 58);
        final RLottieDrawable lock = iconView.getAnimatedDrawable();
        lock.setCustomEndFrame(LOCKED_FRAME);
        if (creates) {
            iconView.playAnimation();
        } else {
            lock.setCurrentFrame(LOCKED_FRAME, false);
        }
        iconLayout.addView(iconView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        layout.addView(iconLayout, LayoutHelper.createLinear(72, 72, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        titleView = createText(20, Theme.key_dialogTextBlack);
        titleView.setTypeface(AndroidUtilities.bold());
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 14, 24, 0));

        textView = createText(14, Theme.key_dialogTextGray3);
        textView.setMinLines(2);
        layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 6, 32, 0));

        dotsView = new DotsView(activity);
        layout.addView(dotsView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 32, 0, 6, 0, 8));

        for (int row = 0; row < 3; row++) {
            final LinearLayout keys = createRow();
            for (int column = 1; column <= 3; column++) {
                addKey(keys, createDigit(row * 3 + column));
            }
            layout.addView(keys, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 5));
        }
        final LinearLayout keys = createRow();
        fingerprintKey = createIconKey(R.drawable.fingerprint, R.string.AccDescrFingerprint, v -> askFingerprint());
        fingerprintKey.setVisibility(!creates && YkSettings.lockFingerprint.get() && canUseFingerprint(activity) ? View.VISIBLE : View.INVISIBLE);
        addKey(keys, fingerprintKey);
        addKey(keys, createDigit(0));
        final View deleteKey = createIconKey(R.drawable.msg_clear_input, R.string.Delete, v -> delete());
        addKey(keys, deleteKey);
        layout.addView(keys, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 5, 0, 16));

        setCustomView(layout);
        setOnKeyListener((dialog, code, event) -> onKey(code, event));
        updateText();
        if (!creates) {
            updatePause();
        }
    }

    // --- views

    private TextView createText(int size, int colorKey) {
        final TextView result = new TextView(getContext());
        result.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        result.setGravity(Gravity.CENTER_HORIZONTAL);
        ThemeBind.textColor(result, colorKey, resourcesProvider);
        return result;
    }

    private LinearLayout createRow() {
        final LinearLayout result = new LinearLayout(getContext());
        result.setGravity(Gravity.CENTER_HORIZONTAL);
        // the digits stand like on a phone in every language
        result.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        return result;
    }

    private static void addKey(LinearLayout row, View key) {
        row.addView(key, LayoutHelper.createLinear(KEY_SIZE, KEY_SIZE, 0f, 13, 0, 13, 0));
    }

    private View createDigit(int digit) {
        final TextView result = createText(28, Theme.key_dialogTextBlack);
        result.setGravity(Gravity.CENTER);
        result.setText(String.valueOf(digit));
        final int color = getThemedColor(Theme.key_dialogTextBlack);
        ThemeBind.selectorBackground(result, Theme.createSimpleSelectorCircleDrawable(dp(KEY_SIZE), Theme.multAlpha(color, .06f), Theme.multAlpha(color, .12f)),
            ThemeBind.multAlpha(Theme.key_dialogTextBlack, .06f), ThemeBind.multAlpha(Theme.key_dialogTextBlack, .12f), resourcesProvider);
        // counts as soon as the finger is down: whoever types fast has the next one there before this one is up
        result.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                add(digit);
            }
            v.setPressed(event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getActionMasked() == MotionEvent.ACTION_MOVE);
            return true;
        });
        // for screen readers and keyboards
        result.setOnClickListener(v -> add(digit));
        ScaleStateListAnimator.apply(result);
        return result;
    }

    private View createIconKey(int icon, int description, View.OnClickListener listener) {
        final ImageView result = new ImageView(getContext());
        result.setScaleType(ImageView.ScaleType.CENTER);
        result.setImageResource(icon);
        result.setContentDescription(getString(description));
        ThemeBind.colorFilter(result, Theme.key_dialogTextBlack, resourcesProvider, PorterDuff.Mode.SRC_IN);
        ThemeBind.selectorBackground(result, Theme.createSelectorDrawable(Theme.multAlpha(getThemedColor(Theme.key_dialogTextBlack), .12f), Theme.RIPPLE_MASK_CIRCLE_20DP, dp(KEY_SIZE / 2)),
            null, ThemeBind.multAlpha(Theme.key_dialogTextBlack, .12f), resourcesProvider);
        result.setOnClickListener(listener);
        ScaleStateListAnimator.apply(result);
        return result;
    }

    private void updateText() {
        final int title, text;
        if (!creates) {
            title = R.string.YkLockEnter;
            text = R.string.YkLockEnterInfo;
        } else if (first == null) {
            title = R.string.YkLockCreate;
            text = R.string.YkLockCreateInfo;
        } else {
            title = R.string.YkLockRepeat;
            text = R.string.YkLockRepeatInfo;
        }
        titleView.setText(getString(title));
        setText(getString(text), false);
    }

    private void setText(CharSequence text, boolean error) {
        textView.setText(text);
        ThemeBind.textColor(textView, error ? Theme.key_text_RedRegular : Theme.key_dialogTextGray3, resourcesProvider);
    }

    // --- typing

    private boolean onKey(int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return false;
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            add(code - KeyEvent.KEYCODE_0);
        } else if (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9) {
            add(code - KeyEvent.KEYCODE_NUMPAD_0);
        } else if (code == KeyEvent.KEYCODE_DEL) {
            delete();
        } else {
            return false;
        }
        return true;
    }

    private void add(int digit) {
        if (busy || entered.length() >= YkLock.PIN_LENGTH || !creates && YkLock.getPause() > 0) {
            return;
        }
        dotsView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        if (entered.isEmpty()) {
            updateText();
        }
        setEntered(entered + digit);
        if (entered.length() == YkLock.PIN_LENGTH) {
            busy = true;
            // the last dot is seen before anything else happens
            AndroidUtilities.runOnUIThread(this::onEntered, 160);
        }
    }

    private void delete() {
        if (!busy && !entered.isEmpty()) {
            dotsView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            setEntered(entered.substring(0, entered.length() - 1));
        }
    }

    private void setEntered(String value) {
        entered = value;
        dotsView.setCount(value.length());
    }

    private void onEntered() {
        final String pin = entered;
        if (!creates) {
            Utilities.globalQueue.postRunnable(() -> {
                final boolean right = YkLock.checkPin(pin);
                AndroidUtilities.runOnUIThread(() -> {
                    if (right) {
                        finish();
                    } else {
                        onMistake(getString(R.string.YkLockWrong));
                        updatePause();
                    }
                });
            });
        } else if (first == null) {
            first = pin;
            busy = false;
            setEntered("");
            updateText();
        } else if (TextUtils.equals(first, pin)) {
            Utilities.globalQueue.postRunnable(() -> {
                YkLock.setPin(pin);
                AndroidUtilities.runOnUIThread(this::finish);
            });
        } else {
            first = null;
            updateText();
            onMistake(getString(R.string.YkLockDifferent));
        }
    }

    private void onMistake(CharSequence text) {
        busy = false;
        setEntered("");
        setText(text, true);
        dotsView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        AndroidUtilities.shakeViewSpring(dotsView, 6);
    }

    /** After too many mistakes the keys do nothing for a while, the text counts down. */
    private void updatePause() {
        AndroidUtilities.cancelRunOnUIThread(pauseTicker);
        final int seconds = (int) Math.ceil(YkLock.getPause() / 1000f);
        if (seconds > 0) {
            setText(formatString(R.string.YkLockPause, AndroidUtilities.formatShortDuration(seconds)), true);
            AndroidUtilities.runOnUIThread(pauseTicker, 500);
        } else if (entered.isEmpty() && textView.getTag() != null) {
            updateText();
        }
        textView.setTag(seconds > 0 ? seconds : null);
    }

    private void finish() {
        if (isDismissed()) {
            return;
        }
        busy = true;
        if (fingerprintPrompt != null) {
            fingerprintPrompt.cancelAuthentication();
        }
        dismiss();
        done.run();
    }

    // --- fingerprint

    private void askFingerprint() {
        if (fingerprintKey.getVisibility() != View.VISIBLE || !(activity instanceof FragmentActivity) || busy) {
            return;
        }
        try {
            fingerprintPrompt = new BiometricPrompt((FragmentActivity) activity, ContextCompat.getMainExecutor(activity), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                    finish();
                }
            });
            fingerprintPrompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.YkLockFolder))
                .setNegativeButtonText(getString(R.string.UsePIN))
                .setConfirmationRequired(false)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .build());
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** As many dots as the PIN has digits, the entered ones are filled. */
    private class DotsView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat[] filled = new AnimatedFloat[YkLock.PIN_LENGTH];
        private int count;

        DotsView(Context context) {
            super(context);
            for (int i = 0; i < filled.length; i++) {
                filled[i] = new AnimatedFloat(this, 0, 180, CubicBezierInterpolator.EASE_OUT_QUINT);
            }
        }

        void setCount(int count) {
            this.count = count;
            setContentDescription(formatString(R.string.YkLockEntered, count, filled.length));
            invalidate();
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            final float step = dp(28), radius = dpf2(6.5f);
            float x = getWidth() / 2f - step * (filled.length - 1) / 2f;
            final float y = getHeight() / 2f;
            for (int i = 0; i < filled.length; i++, x += step) {
                final float progress = filled[i].set(i < count);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dpf2(1.5f));
                paint.setColor(Theme.multAlpha(getThemedColor(Theme.key_dialogTextGray3), 1f - progress));
                canvas.drawCircle(x, y, radius, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(getThemedColor(Theme.key_featuredStickers_addButton));
                canvas.drawCircle(x, y, (radius + dpf2(.75f)) * progress, paint);
            }
        }
    }
}
