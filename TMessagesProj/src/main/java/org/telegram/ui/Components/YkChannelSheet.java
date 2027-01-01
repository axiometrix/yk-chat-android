package org.telegram.ui.Components;

import org.telegram.tlgen.*;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.YkChannel;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.LauncherIconController;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/** YK Chat: asks to join the app's channel; nothing happens without a tap. */
public class YkChannelSheet extends BottomSheet {

    private final BaseFragment fragment;
    private final TLGen_Chat channel;
    private final ButtonWithCounterView joinButton;

    public YkChannelSheet(Activity activity, BaseFragment fragment, TLGen_Chat channel) {
        super(activity, false, fragment.getResourceProvider());
        this.fragment = fragment;
        this.channel = channel;
        fixNavigationBarKey(Theme.key_dialogBackground);

        final LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);

        final BackupImageView imageView = new BackupImageView(activity);
        imageView.setRoundRadius(dp(42));
        if (channel.photo == null || channel.photo instanceof TLRPC.TL_chatPhotoEmpty) {
            imageView.setImageBitmap(LauncherIconController.draw(LauncherIconController.getIcon(), dp(84), dp(42)));
        } else {
            imageView.setForUserOrChat(channel, new AvatarDrawable(channel));
        }
        layout.addView(imageView, LayoutHelper.createLinear(84, 84, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        final TextView titleView = createText(20, Theme.key_dialogTextBlack);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setText(getString(R.string.YkChannelTitle));
        layout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 14, 24, 0));

        final TextView nameView = createText(14, Theme.key_dialogTextLink);
        nameView.setText("@" + YkChannel.USERNAME);
        nameView.setPadding(dp(12), dp(6), dp(12), dp(6));
        nameView.setOnClickListener(v -> {
            dismiss();
            fragment.getMessagesController().openByUserName(YkChannel.USERNAME, fragment, 1);
        });
        layout.addView(nameView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 0, 24, 0));

        final TextView textView = createText(15, Theme.key_dialogTextBlack);
        textView.setLineSpacing(dp(2), 1);
        textView.setText(getString(R.string.YkChannelText));
        layout.addView(textView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 8, 32, 0));

        joinButton = new ButtonWithCounterView(activity, resourcesProvider);
        joinButton.setRound();
        joinButton.setText(getString(R.string.YkChannelJoin), false);
        joinButton.setOnClickListener(v -> join());
        layout.addView(joinButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 22, 16, 0));

        final ButtonWithCounterView laterButton = new ButtonWithCounterView(activity, false, resourcesProvider);
        laterButton.setRound();
        laterButton.setText(getString(R.string.YkUpdateLater), false);
        laterButton.setOnClickListener(v -> dismiss());
        layout.addView(laterButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 4, 16, 8));

        setCustomView(layout);
    }

    private TextView createText(int size, int colorKey) {
        final TextView result = new TextView(getContext());
        result.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        result.setGravity(Gravity.CENTER_HORIZONTAL);
        ThemeBind.textColor(result, colorKey, resourcesProvider);
        return result;
    }

    private void join() {
        if (joinButton.isLoading()) {
            return;
        }
        joinButton.setLoading(true);
        final int account = fragment.getCurrentAccount();
        MessagesController.getInstance(account).addUserToChat(channel.id, UserConfig.getInstance(account).getCurrentUser(), 0, null, fragment, true, () -> {
            YkChannel.setJoined(account);
            dismiss();
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.contact_check, getString(R.string.YkChannelJoined)).show();
        }, error -> {
            joinButton.setLoading(false);
            return error != null;
        });
    }
}
