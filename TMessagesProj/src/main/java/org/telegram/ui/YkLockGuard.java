package org.telegram.ui;

import android.app.Activity;
import android.os.Bundle;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.YkLock;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.INavigationLayout;
import org.telegram.ui.Components.MediaActivity;
import org.telegram.ui.Components.YkPinSheet;

import java.util.ArrayList;

/** YK Chat: lets nobody to a page of a hidden chat ({@link YkLock}) without the PIN, wherever the page is opened from. */
public final class YkLockGuard {

    private static boolean asking;

    private YkLockGuard() {
    }

    /** True if the page has to wait: the action goes on by itself once the user has entered the PIN. */
    public static boolean stop(BaseFragment page, Runnable open) {
        if (YkLock.isOpen() || !isHidden(page)) {
            return false;
        }
        ask(open);
        return true;
    }

    public static boolean isHidden(BaseFragment page) {
        final Bundle args = page == null ? null : page.getArguments();
        if (args == null) {
            return false;
        }
        if (page instanceof DialogsActivity) {
            return args.getInt("folderId") == YkLock.FOLDER;
        }
        if (!(page instanceof ChatActivity || page instanceof ProfileActivity || page instanceof TopicsFragment || page instanceof MediaActivity)) {
            return false;
        }
        final int account = page.getCurrentAccount();
        return YkLock.isLocked(account, args.getLong("user_id"))
            || YkLock.isLocked(account, -args.getLong("chat_id"))
            || YkLock.isLocked(account, args.getLong("dialog_id"))
            || args.getInt("enc_id") != 0 && YkLock.isLocked(account, DialogObject.makeEncryptedDialogId(args.getInt("enc_id")));
    }

    private static void ask(Runnable open) {
        if (asking) {
            return;
        }
        asking = true;
        // a notification opens its chat before the app has a window to ask in
        AndroidUtilities.runOnUIThread(() -> {
            final Activity activity = LaunchActivity.instance;
            try {
                if (activity == null || activity.isFinishing()) {
                    asking = false;
                    return;
                }
                YkPinSheet.unlock(activity, null, () -> {
                    YkLock.open();
                    open.run();
                    closeIfUnused();
                }, () -> asking = false);
            } catch (Exception e) {
                asking = false;
                FileLog.e(e);
            }
        }, LaunchActivity.isResumed ? 0 : 400);
    }

    /** The folder closes as soon as no page of it is left. */
    public static void onPageDestroyed(BaseFragment page) {
        if (YkLock.isOpen() && isHidden(page)) {
            closeIfUnused();
        }
    }

    private static void closeIfUnused() {
        AndroidUtilities.runOnUIThread(() -> {
            if (!hasHiddenPages()) {
                YkLock.close();
            }
        }, 500);
    }

    private static boolean hasHiddenPages() {
        for (INavigationLayout layout : getLayouts()) {
            for (BaseFragment page : layout.getFragmentStack()) {
                if (isHidden(page)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** After the app has been left for a while. */
    public static void removeHiddenPages() {
        for (INavigationLayout layout : getLayouts()) {
            boolean removed = false;
            for (BaseFragment page : new ArrayList<>(layout.getFragmentStack())) {
                if (isHidden(page) && layout.getFragmentStack().size() > 1) {
                    layout.removeFragmentFromStack(page, true);
                    removed = true;
                }
            }
            if (removed) {
                if (PhotoViewer.hasInstance() && PhotoViewer.getInstance().isVisible()) {
                    PhotoViewer.getInstance().closePhoto(false, false);
                }
                layout.rebuildFragments(INavigationLayout.REBUILD_FLAG_REBUILD_LAST);
            }
        }
    }

    private static ArrayList<INavigationLayout> getLayouts() {
        final ArrayList<INavigationLayout> result = new ArrayList<>();
        if (LaunchActivity.instance != null) {
            for (INavigationLayout layout : new INavigationLayout[]{LaunchActivity.instance.getActionBarLayout(), LaunchActivity.instance.getLayersActionBarLayout(), LaunchActivity.instance.getRightActionBarLayout()}) {
                if (layout != null && !result.contains(layout)) {
                    result.add(layout);
                }
            }
        }
        return result;
    }
}
