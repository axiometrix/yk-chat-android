package org.telegram.ui;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;
import android.view.View;

import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.R;
import org.telegram.messenger.YkChannel;
import org.telegram.messenger.YkLock;
import org.telegram.messenger.YkStats;
import org.telegram.messenger.YkUpdater;
import org.telegram.messenger.YkYear;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.AppIconsSelectorCell;
import org.telegram.ui.Cells.YkThemesCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.YkPinSheet;
import org.telegram.ui.Components.YkUpdateSheet;
import org.telegram.utils.font.IosFont;
import org.telegram.utils.glass.YkGel;
import org.telegram.utils.settings.BooleanSetting;
import org.telegram.utils.settings.IntSetting;
import org.telegram.utils.settings.YkSettings;

import java.util.ArrayList;

/** The options YK Chat adds on top of the client it is based on. */
public class YkModSettingsActivity extends UniversalFragment {

    private static final int STICKER_SIZE_STEP = 10;
    private static final int GLASS_STEP = 5;

    /** Apart from the ids of the checks, which are places in SETTINGS. */
    private static final int ID_GLASS = 1000;
    private static final int ID_STICKER_SIZE = 1001;
    private static final int ID_UPDATE = 1002;
    private static final int ID_LOCK_FOLDER = 1003;
    private static final int ID_LOCK_PIN = 1004;
    private static final int ID_YEAR = 1005;
    private static final int ID_CHANNEL = 1006;
    private static final int ID_SHARE = 1007;

    private static final BooleanSetting[] SETTINGS = {
        YkSettings.timeWithSeconds,
        YkSettings.exactNumbers,
        YkSettings.editedIcon,
        YkSettings.hideShareButton,
        YkSettings.hideKeyboardOnScroll,
        YkSettings.messageDetails,
        YkSettings.repeatMessage,
        YkSettings.confirmSticker,
        YkSettings.confirmGif,
        YkSettings.hideStories,
        YkSettings.hidePhone,
        YkSettings.showProfileId,
        YkSettings.fastDownload,
        YkSettings.ghostRead,
        YkSettings.ghostOnline,
        YkSettings.ghostTyping,
        YkSettings.keepDeleted,
        YkSettings.keepDeletedMedia,
        YkSettings.ownStar,
        YkSettings.editHistory,
        YkSettings.iosFont,
        YkSettings.otherScript,
        YkSettings.priceInSom,
        YkSettings.lockFingerprint,
        YkSettings.statistics,
        YkSettings.iosLook,
        YkSettings.glassDrops,
        YkSettings.videoReactions,
    };

    private AppIconsSelectorCell iconsView;
    private YkThemesCell themesView;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        iconsView = new AppIconsSelectorCell(context, this, currentAccount);
        themesView = new YkThemesCell(context, iconsView::updateSelectedIcon);
        fragmentView = super.createView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.YkMod);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (YkUpdater.isSupported() && YkUpdater.getRelease() != null) {
            items.add(UItem.asButton(ID_UPDATE, R.drawable.msg_download, getString(R.string.YkModUpdateAvailable), YkUpdater.getRelease().version + " (" + YkUpdater.getRelease().build + ")").accent());
            items.add(UItem.asShadow(null));
        }

        items.add(UItem.asButton(ID_YEAR, R.drawable.msg_calendar2, formatString(R.string.YkYearRow, YkYear.getYear())));
        items.add(UItem.asShadow(getString(R.string.YkYearRowInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModThemes)));
        items.add(UItem.asCustom(themesView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(getString(R.string.YkModThemesInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModGhost)));
        items.add(check(YkSettings.ghostRead, R.string.YkModGhostRead));
        items.add(check(YkSettings.ghostOnline, R.string.YkModGhostOnline));
        items.add(check(YkSettings.ghostTyping, R.string.YkModGhostTyping));
        items.add(UItem.asShadow(getString(R.string.YkModGhostInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModDeleted)));
        items.add(check(YkSettings.keepDeleted, R.string.YkModKeepDeleted));
        if (YkSettings.keepDeleted.get()) {
            items.add(check(YkSettings.keepDeletedMedia, R.string.YkModKeepDeletedMedia));
        }
        items.add(UItem.asShadow(getString(YkSettings.keepDeleted.get() && YkSettings.keepDeletedMedia.get() ? R.string.YkModKeepDeletedMediaInfo : R.string.YkModKeepDeletedInfo)));

        items.add(UItem.asHeader(getString(R.string.YkLockFolder)));
        items.add(UItem.asButton(ID_LOCK_FOLDER, R.drawable.msg_secret, getString(R.string.YkLockOpen)));
        if (YkLock.hasPin()) {
            items.add(UItem.asButton(ID_LOCK_PIN, R.drawable.msg_pin_code, getString(R.string.YkLockChangePin)));
            if (YkPinSheet.canUseFingerprint(getContext())) {
                items.add(check(YkSettings.lockFingerprint, R.string.YkLockFingerprint));
            }
        }
        items.add(UItem.asShadow(getString(R.string.YkLockInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModMessages)));
        items.add(check(YkSettings.timeWithSeconds, R.string.YkModTimeWithSeconds));
        items.add(check(YkSettings.priceInSom, R.string.YkModPriceInSom));
        items.add(check(YkSettings.exactNumbers, R.string.YkModExactNumbers));
        items.add(check(YkSettings.editedIcon, R.string.YkModEditedIcon));
        items.add(check(YkSettings.hideShareButton, R.string.YkModHideShareButton));
        items.add(check(YkSettings.hideKeyboardOnScroll, R.string.YkModHideKeyboardOnScroll));
        items.add(UItem.asShadow(getString(R.string.YkModMessagesInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModVideoReactions)));
        items.add(check(YkSettings.videoReactions, R.string.YkModVideoReactionsOn));
        items.add(UItem.asShadow(getString(R.string.YkModVideoReactionsInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModMessageMenu)));
        items.add(check(YkSettings.otherScript, R.string.YkModOtherScript));
        items.add(check(YkSettings.messageDetails, R.string.YkModMessageDetails));
        items.add(check(YkSettings.editHistory, R.string.YkEditHistory));
        items.add(check(YkSettings.repeatMessage, R.string.YkModRepeatMessage));
        items.add(UItem.asShadow(getString(R.string.YkModMessageMenuInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModConfirm)));
        items.add(check(YkSettings.confirmSticker, R.string.YkModConfirmSticker));
        items.add(check(YkSettings.confirmGif, R.string.YkModConfirmGif));
        items.add(UItem.asShadow(getString(R.string.YkModConfirmInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModIcon)));
        items.add(UItem.asCustom(iconsView, LayoutHelper.WRAP_CONTENT));
        items.add(UItem.asShadow(getString(R.string.YkModIconInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModGlass)));
        items.add(slider(ID_GLASS, YkSettings.glassClarity, 0, 100, GLASS_STEP));
        items.add(UItem.asShadow(getString(R.string.YkModGlassInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModIosLook)));
        items.add(check(YkSettings.iosLook, R.string.YkModIosLookRow));
        if (YkGel.isSupported()) {
            items.add(check(YkSettings.glassDrops, R.string.YkModGlassDrops));
        }
        items.add(UItem.asShadow(getString(R.string.YkModIosLookInfo)));

        if (IosFont.isSupported()) {
            items.add(UItem.asHeader(getString(R.string.YkModFont)));
            items.add(check(YkSettings.iosFont, R.string.YkModIosFont));
            items.add(UItem.asShadow(getString(R.string.YkModFontInfo)));
        }

        items.add(UItem.asHeader(getString(R.string.YkModStickerSize)));
        items.add(slider(ID_STICKER_SIZE, YkSettings.stickerSize, YkSettings.STICKER_SIZE_MIN, YkSettings.STICKER_SIZE_MAX, STICKER_SIZE_STEP));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.YkModLook)));
        items.add(check(YkSettings.hideStories, R.string.YkModHideStories));
        items.add(check(YkSettings.hidePhone, R.string.YkModHidePhone));
        items.add(check(YkSettings.ownStar, R.string.YkModOwnStar));
        items.add(check(YkSettings.showProfileId, R.string.YkModShowProfileId));
        items.add(UItem.asShadow(getString(R.string.YkModLookInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModNetwork)));
        items.add(check(YkSettings.fastDownload, R.string.YkModFastDownload));
        items.add(UItem.asShadow(getString(R.string.YkModNetworkInfo)));

        items.add(UItem.asButton(ID_CHANNEL, R.drawable.msg_channel, getString(R.string.YkChannelRow), "@" + YkChannel.USERNAME));
        items.add(UItem.asButton(ID_SHARE, R.drawable.msg_share, getString(R.string.YkShareRow)));
        items.add(UItem.asShadow(getString(R.string.YkChannelRowInfo)));

        items.add(UItem.asHeader(getString(R.string.YkModStatistics)));
        items.add(check(YkSettings.statistics, R.string.YkModStatisticsSend));
        items.add(UItem.asShadow(getString(R.string.YkModStatisticsInfo)));

        if (YkUpdater.isSupported() && YkUpdater.getRelease() == null) {
            items.add(UItem.asHeader(getString(R.string.YkModUpdate)));
            items.add(UItem.asButton(ID_UPDATE, getString(R.string.YkModUpdateCheck), BuildVars.BUILD_VERSION_STRING + " (" + BuildConfig.YK_BUILD + ")"));
            items.add(UItem.asShadow(getString(R.string.YkModUpdateInfo)));
        }
    }

    /** A row's id is its setting's place in SETTINGS, plus one. */
    private static UItem check(BooleanSetting setting, int text) {
        int id = 0;
        for (int i = 0; i < SETTINGS.length; i++) {
            if (SETTINGS[i] == setting) {
                id = i + 1;
                break;
            }
        }
        return UItem.asCheck(id, getString(text)).setChecked(setting.get());
    }

    private static UItem slider(int id, IntSetting setting, int min, int max, int step) {
        final UItem[] item = new UItem[1];
        item[0] = UItem.asIntSlideView(
            0,
            min / step, setting.get() / step, max / step,
            value -> value * step + "%",
            value -> {
                setting.set(value * step);
                if (setting == YkSettings.glassClarity && value > 0 && !LiteMode.isEnabledSetting(LiteMode.FLAG_LIQUID_GLASS)) {
                    // off by default on slower phones, and in the power saving settings: the slider would do nothing
                    LiteMode.setAllFlags(LiteMode.getValue(true) | LiteMode.FLAG_LIQUID_GLASS | LiteMode.FLAG_CHAT_BLUR);
                }
                // the row is bound from the item again when it is scrolled back into view
                item[0].intValue = value;
            }
        );
        item[0].id = id;
        return item[0];
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_UPDATE) {
            openUpdate();
            return;
        }
        if (item.id == ID_YEAR) {
            presentFragment(new YkYearActivity());
            return;
        }
        if (item.id == ID_CHANNEL) {
            getMessagesController().openByUserName(YkChannel.USERNAME, this, 1);
            return;
        }
        if (item.id == ID_SHARE) {
            final String text = getContactsController().getInviteText(0);
            showDialog(ShareAlert.createShareAlert(getParentActivity(), null, text, false, text, false));
            return;
        }
        if (item.id == ID_LOCK_FOLDER) {
            DialogsActivity.openHiddenFolder(this);
            return;
        }
        if (item.id == ID_LOCK_PIN) {
            changePin();
            return;
        }
        if (item.id < 1 || item.id > SETTINGS.length) {
            return;
        }
        SETTINGS[item.id - 1].toggle();
        if (SETTINGS[item.id - 1] == YkSettings.ownStar) {
            getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
            getNotificationCenter().postNotificationName(NotificationCenter.userEmojiStatusUpdated, getUserConfig().getCurrentUser());
        }
        if (SETTINGS[item.id - 1] == YkSettings.iosFont || SETTINGS[item.id - 1] == YkSettings.iosLook) {
            offerRestart();
        }
        if (SETTINGS[item.id - 1] == YkSettings.statistics) {
            YkStats.update();
        }
        listView.adapter.update(true);
    }

    private void changePin() {
        YkPinSheet.unlock(getParentActivity(), getResourceProvider(), () ->
            YkPinSheet.create(getParentActivity(), getResourceProvider(), () ->
                BulletinFactory.of(this).createSimpleBulletin(R.raw.passcode_lock_close, getString(R.string.YkLockPinChanged)).show()), null);
    }

    private void openUpdate() {
        if (YkUpdater.getRelease() != null) {
            showDialog(new YkUpdateSheet(getParentActivity(), getResourceProvider()));
            return;
        }
        YkUpdater.check(loaded -> {
            if (getParentActivity() == null || isFinished) {
                return;
            }
            listView.adapter.update(true);
            if (YkUpdater.getRelease() != null) {
                YkUpdater.setOffered();
                openUpdate();
            } else {
                BulletinFactory.of(this).createSimpleBulletin(loaded ? R.raw.done : R.raw.error, getString(loaded ? R.string.YkUpdateNone : R.string.YkUpdateNoConnection)).show();
            }
        });
    }

    private void offerRestart() {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        showDialog(new AlertDialog.Builder(context, getResourceProvider())
            .setTitle(getString(R.string.YkModFont))
            .setMessage(getString(R.string.YkModFontRestart))
            .setPositiveButton(getString(R.string.YkModRestartNow), (dialog, which) -> {
                final Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
                if (launch == null) {
                    return;
                }
                YkSettings.flush();
                context.startActivity(Intent.makeRestartActivityTask(launch.getComponent()));
                Runtime.getRuntime().exit(0);
            })
            .setNegativeButton(getString(R.string.YkModRestartLater), null)
            .create());
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
