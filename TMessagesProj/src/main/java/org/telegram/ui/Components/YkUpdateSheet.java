package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.LeadingMarginSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.YkUpdater;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/** YK Chat: offers a newer build of the app, shows how much of it is here and then opens the phone's installer. */
public class YkUpdateSheet extends BottomSheet implements NotificationCenter.NotificationCenterDelegate {

    private final Activity activity;
    private final YkUpdater.Release release;
    private final TextView hintView;
    private final MainButton mainButton;
    private final ButtonWithCounterView secondButton;
    private YkUpdater.State state;

    /** Only while there is a release to offer. */
    public YkUpdateSheet(Activity activity, Theme.ResourcesProvider resourcesProvider) {
        super(activity, false, resourcesProvider);
        this.activity = activity;
        release = YkUpdater.getRelease();
        fixNavigationBarKey(Theme.key_dialogBackground);

        final LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);

        final ImageView iconView = new ImageView(activity);
        iconView.setImageBitmap(LauncherIconController.draw(LauncherIconController.getIcon(), dp(84), dp(20)));
        content.addView(iconView, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL, 0, 22, 0, 0));

        final TextView titleView = createText(20, Theme.key_dialogTextBlack);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);
        titleView.setText(getString(R.string.YkUpdateTitle));
        content.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 14, 24, 0));

        final TextView versionView = createText(14, Theme.key_dialogTextGray3);
        versionView.setGravity(Gravity.CENTER_HORIZONTAL);
        versionView.setText(formatString(R.string.YkUpdateVersion, release.version, release.build, AndroidUtilities.formatFileSize(release.size)));
        content.addView(versionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 5, 24, 0));

        if (!TextUtils.isEmpty(release.notes)) {
            final TextView notesView = createText(15, Theme.key_dialogTextBlack);
            notesView.setLineSpacing(dp(2), 1);
            notesView.setText(createList(release.notes));
            content.addView(notesView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 18, 24, 0));
        }

        final LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        final ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.addView(content);
        // a long list scrolls, the buttons stay where they are
        layout.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        hintView = createText(13, Theme.key_dialogTextGray3);
        hintView.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.addView(hintView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 16, 24, 0));

        mainButton = new MainButton(activity, resourcesProvider);
        mainButton.setRound();
        mainButton.setOnClickListener(v -> onMainButton());
        layout.addView(mainButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 12, 16, 0));

        secondButton = new ButtonWithCounterView(activity, false, resourcesProvider);
        secondButton.setRound();
        secondButton.setOnClickListener(v -> {
            if (YkUpdater.getState() == YkUpdater.State.DOWNLOADING) {
                YkUpdater.cancel();
            } else {
                dismiss();
            }
        });
        layout.addView(secondButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 4, 16, 8));

        setCustomView(layout);
        update(false);
    }

    private TextView createText(int size, int colorKey) {
        final TextView result = new TextView(getContext());
        result.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        ThemeBind.textColor(result, colorKey, resourcesProvider);
        return result;
    }

    private void onMainButton() {
        switch (YkUpdater.getState()) {
            case AVAILABLE:
                YkUpdater.download();
                break;
            case READY:
                YkUpdater.install(activity);
                break;
        }
    }

    private void update(boolean animated) {
        final YkUpdater.State before = state;
        state = YkUpdater.getState();
        switch (state) {
            case AVAILABLE:
                mainButton.setText(getString(YkUpdater.hasFailed() ? R.string.YkUpdateRetry : R.string.YkUpdateDownload), animated);
                hintView.setText(getString(YkUpdater.hasFailed() ? R.string.YkUpdateFailed : R.string.YkUpdateHint));
                break;
            case DOWNLOADING:
                mainButton.setText(formatString(R.string.YkUpdateDownloading, (int) (YkUpdater.getProgress() * 100)), animated);
                hintView.setText(getString(R.string.YkUpdateHintDownloading));
                break;
            case READY:
                mainButton.setText(getString(R.string.YkUpdateInstall), animated);
                hintView.setText(getString(R.string.YkUpdateHint));
                break;
        }
        if (before != state) {
            secondButton.setText(getString(state == YkUpdater.State.DOWNLOADING ? R.string.Cancel : R.string.YkUpdateLater), animated);
        }
        mainButton.invalidate();
        if (before == YkUpdater.State.DOWNLOADING && state == YkUpdater.State.READY) {
            YkUpdater.install(activity);
        }
    }

    @Override
    public void show() {
        super.show();
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.appUpdateAvailable);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.appUpdateLoading);
    }

    @Override
    public void dismissInternal() {
        super.dismissInternal();
        if (YkUpdater.getState() != YkUpdater.State.DOWNLOADING) {
            stopListening();
        }
    }

    private void stopListening() {
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.appUpdateAvailable);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.appUpdateLoading);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (isDismissed()) {
            // the download went on without the sheet
            if (YkUpdater.getState() != YkUpdater.State.DOWNLOADING) {
                stopListening();
            }
            if (YkUpdater.getState() == YkUpdater.State.READY && LaunchActivity.isResumed) {
                BulletinFactory.global().createSimpleBulletin(R.raw.done, getString(R.string.YkUpdateReady), getString(R.string.YkUpdateInstall), () -> YkUpdater.install(activity)).show();
            }
            return;
        }
        if (YkUpdater.getRelease() != release) {
            // an even newer one has come out
            dismiss();
            return;
        }
        update(true);
    }

    /** One item for each line. */
    private CharSequence createList(String lines) {
        final SpannableStringBuilder result = new SpannableStringBuilder();
        for (String line : lines.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (result.length() > 0) {
                result.append('\n');
            }
            final int start = result.length();
            result.append(line);
            result.setSpan(new DotSpan(), start, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }

    private final class DotSpan implements LeadingMarginSpan {

        @Override
        public int getLeadingMargin(boolean first) {
            return dp(16);
        }

        @Override
        public void drawLeadingMargin(Canvas canvas, Paint paint, int x, int dir, int top, int baseline, int bottom, CharSequence text, int start, int end, boolean first, Layout layout) {
            if (((Spanned) text).getSpanStart(this) == start) {
                final int color = paint.getColor();
                paint.setColor(getThemedColor(Theme.key_featuredStickers_addButton));
                canvas.drawCircle(x + dir * dpf2(4), baseline + paint.ascent() * .36f, dpf2(2.5f), paint);
                paint.setColor(color);
            }
        }
    }

    /** Fills up while the file is being downloaded. */
    private final class MainButton extends ButtonWithCounterView {

        private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final AnimatedFloat progress = new AnimatedFloat(this, 0, 300, CubicBezierInterpolator.EASE_OUT);
        private final AnimatedFloat empty = new AnimatedFloat(this, 0, 220, CubicBezierInterpolator.EASE_OUT);

        MainButton(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context, resourcesProvider);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final boolean loading = state == YkUpdater.State.DOWNLOADING;
            final float alpha = empty.set(loading ? 1 : 0);
            final float part = progress.set(loading ? YkUpdater.getProgress() : state == YkUpdater.State.READY ? 1 : 0);
            if (alpha > 0) {
                emptyPaint.setColor(Theme.multAlpha(getThemedColor(Theme.key_dialogBackground), .4f * alpha));
                canvas.save();
                canvas.clipRect(getWidth() * part, 0, getWidth(), getHeight());
                canvas.drawRoundRect(0, 0, getWidth(), getHeight(), dp(24), dp(24), emptyPaint);
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }
}
