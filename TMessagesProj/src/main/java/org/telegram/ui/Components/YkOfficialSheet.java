package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.YkChannel;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/** YK Chat: a new version of Telegram itself is out, and the app's own update with it comes later. */
public class YkOfficialSheet extends BottomSheet {

    public YkOfficialSheet(Activity activity, BaseFragment fragment, String version) {
        super(activity, false, fragment.getResourceProvider());
        fixNavigationBarKey(Theme.key_dialogBackground);

        final LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);

        final ImageView imageView = new ImageView(activity);
        imageView.setImageBitmap(LauncherIconController.draw(LauncherIconController.getIcon(), dp(84), dp(42)));
        layout.addView(imageView, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        final TextView titleView = createText(20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setText(formatString(R.string.YkOfficialTitle, version));
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 14, 24, 0));

        final TextView textView = createText(15);
        textView.setLineSpacing(dp(2), 1);
        textView.setText(getString(R.string.YkOfficialText));
        layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 10, 32, 0));

        final ButtonWithCounterView okButton = new ButtonWithCounterView(activity, resourcesProvider);
        okButton.setRound();
        okButton.setText(getString(R.string.YkOfficialOk), false);
        okButton.setOnClickListener(v -> dismiss());
        layout.addView(okButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 22, 16, 0));

        final ButtonWithCounterView channelButton = new ButtonWithCounterView(activity, false, resourcesProvider);
        channelButton.setRound();
        channelButton.setText(getString(R.string.YkChannelRow), false);
        channelButton.setOnClickListener(v -> {
            dismiss();
            fragment.getMessagesController().openByUserName(YkChannel.USERNAME, fragment, 1);
        });
        layout.addView(channelButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 4, 16, 8));

        setCustomView(layout);
    }

    private TextView createText(int size) {
        final TextView result = new TextView(getContext());
        result.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        result.setGravity(Gravity.CENTER_HORIZONTAL);
        ThemeBind.textColor(result, Theme.key_dialogTextBlack, resourcesProvider);
        return result;
    }
}
