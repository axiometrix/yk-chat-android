package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.tgnet.TLRPC;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * YK Chat: chats that only the owner of the phone can open. They leave the chat list, the search and the forward lists
 * for a hidden folder behind a PIN or a fingerprint, and their notifications tell neither the name nor the text.
 * The list of them stays on this device.
 */
public final class YkLock {

    /** The hidden folder among the folders of {@link MessagesController#getDialogs}; the server knows nothing of it. */
    public static final int FOLDER = 100;
    public static final int PIN_LENGTH = 4;

    /** How long the folder stays open after the user has left the app, to pick a file elsewhere for example. */
    private static final long OPEN_WITHOUT_APP = 30_000;
    private static final int FREE_ATTEMPTS = 5;
    private static final long FIRST_PAUSE = 30_000, LONGEST_PAUSE = 60 * 60_000;
    private static final int HASH_ITERATIONS = 20_000;

    /** By account. The sets are never changed, only replaced: any thread may read them. */
    @SuppressWarnings("unchecked")
    private static final Set<Long>[] locked = new Set[UserConfig.MAX_ACCOUNT_COUNT];
    /** The search reads it on another thread. */
    private static volatile boolean open;
    private static long leftAt;

    private YkLock() {
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("yk_lock", Activity.MODE_PRIVATE);
    }

    private static String getKey(int account) {
        return "chats_" + UserConfig.getInstance(account).getClientUserId();
    }

    private static Set<Long> get(int account) {
        Set<Long> result = locked[account];
        if (result == null) {
            if (UserConfig.getInstance(account).getClientUserId() == 0) {
                return Collections.emptySet();
            }
            result = new HashSet<>();
            for (String id : preferences().getString(getKey(account), "").split(",")) {
                if (!id.isEmpty()) {
                    result.add(Utilities.parseLong(id));
                }
            }
            locked[account] = result;
        }
        return result;
    }

    public static boolean isLocked(int account, long dialogId) {
        return dialogId != 0 && get(account).contains(dialogId);
    }

    public static boolean hasLocked(int account) {
        return !get(account).isEmpty();
    }

    public static Set<Long> getLocked(int account) {
        return Collections.unmodifiableSet(get(account));
    }

    /** The search finds hidden chats only while their folder is open. */
    public static boolean isHiddenFromSearch(int account, Object chat) {
        if (open) {
            return false;
        }
        if (chat instanceof TLGen_User) {
            return isLocked(account, ((TLGen_User) chat).id);
        } else if (chat instanceof TLGen_Chat) {
            return isLocked(account, -((TLGen_Chat) chat).id);
        } else if (chat instanceof TLRPC.EncryptedChat) {
            return isLocked(account, DialogObject.makeEncryptedDialogId(((TLRPC.EncryptedChat) chat).id));
        }
        return false;
    }

    /** For the UI thread. */
    public static void setLocked(int account, Collection<Long> dialogIds, boolean value) {
        final Set<Long> result = new HashSet<>(get(account));
        if (value) {
            result.addAll(dialogIds);
        } else {
            result.removeAll(dialogIds);
        }
        locked[account] = result;
        preferences().edit().putString(getKey(account), TextUtils.join(",", result)).apply();

        final AccountInstance instance = AccountInstance.getInstance(account);
        instance.getMessagesController().sortDialogs(null);
        instance.getNotificationCenter().postNotificationName(NotificationCenter.dialogsNeedReload);
        instance.getNotificationCenter().postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_READ_DIALOG_MESSAGE);
        instance.getNotificationsController().showNotifications();
        instance.getMediaDataController().buildShortcuts();
        if (value) {
            for (long dialogId : dialogIds) {
                instance.getMediaDataController().uninstallShortcut(dialogId, MediaDataController.SHORTCUT_TYPE_USER_OR_CHAT);
            }
        }
    }

    /** How many of the hidden chats {@link MessagesStorage#getMainUnreadCount} counts. */
    static int getUnreadCount(int account) {
        return getUnreadCount(account, null);
    }

    /** How many of the hidden chats the counter of the folder counts. */
    public static int getUnreadCount(int account, MessagesController.DialogFilter filter) {
        final MessagesController controller = MessagesController.getInstance(account);
        final boolean countsMuted = filter != null || NotificationsController.getInstance(account).showBadgeMuted;
        int result = 0;
        for (long dialogId : get(account)) {
            final TLGen_Dialog dialog = controller.dialogs_dict.get(dialogId);
            if (dialog != null && (controller.getDialogUnreadCount(dialog) > 0 || dialog.unread_mark || dialog.unread_mentions_count > 0)
                && (filter != null ? filter.includesDialog(AccountInstance.getInstance(account), dialogId, dialog) : dialog.folder_id == 0)
                && (countsMuted || dialog.unread_mentions_count > 0 || !controller.isDialogMuted(dialogId, 0))) {
                result++;
            }
        }
        return result;
    }

    /** The account leaves this device. */
    static void clear(int account) {
        final SharedPreferences.Editor editor = preferences().edit().remove(getKey(account));
        locked[account] = null;
        boolean needed = false;
        for (String key : preferences().getAll().keySet()) {
            needed |= key.startsWith("chats_") && !key.equals(getKey(account)) && !TextUtils.isEmpty(preferences().getString(key, ""));
        }
        if (!needed) {
            editor.remove("pin").remove("salt").remove("mistakes").remove("wait_till");
        }
        editor.apply();
    }

    // --- the key

    public static boolean hasPin() {
        return preferences().contains("pin");
    }

    public static void setPin(String pin) {
        final byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        preferences().edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin", Base64.encodeToString(getHash(pin, salt), Base64.NO_WRAP))
            .remove("mistakes").remove("wait_till")
            .apply();
    }

    /** Takes a moment on purpose: not for the UI thread. */
    public static boolean checkPin(String pin) {
        final SharedPreferences preferences = preferences();
        if (getPause() > 0) {
            return false;
        }
        final byte[] salt = Base64.decode(preferences.getString("salt", ""), Base64.NO_WRAP);
        final byte[] hash = Base64.decode(preferences.getString("pin", ""), Base64.NO_WRAP);
        if (hash.length > 0 && MessageDigest.isEqual(hash, getHash(pin, salt))) {
            preferences.edit().remove("mistakes").remove("wait_till").commit();
            return true;
        }
        final int mistakes = preferences.getInt("mistakes", 0) + 1;
        final SharedPreferences.Editor editor = preferences.edit().putInt("mistakes", mistakes);
        if (mistakes >= FREE_ATTEMPTS) {
            final long pause = Math.min(LONGEST_PAUSE, FIRST_PAUSE << Math.min(10, mistakes - FREE_ATTEMPTS));
            editor.putLong("wait_till", System.currentTimeMillis() + pause);
        }
        editor.commit();
        return false;
    }

    /** How many milliseconds are left till the next try. */
    public static long getPause() {
        // whoever turns the clock back has to wait too, but not forever
        return Math.min(LONGEST_PAUSE, Math.max(0, preferences().getLong("wait_till", 0) - System.currentTimeMillis()));
    }

    private static byte[] getHash(String pin, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(new PBEKeySpec(pin.toCharArray(), salt, HASH_ITERATIONS, 256)).getEncoded();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // --- open or closed, for the UI thread

    public static boolean isOpen() {
        return open;
    }

    public static void open() {
        open = true;
    }

    public static void close() {
        open = false;
    }

    public static void onAppLeft() {
        leftAt = SystemClock.elapsedRealtime();
    }

    /** True if the folder was open and is not any more. */
    public static boolean onAppReturned() {
        final boolean closes = open && leftAt != 0 && SystemClock.elapsedRealtime() - leftAt > OPEN_WITHOUT_APP;
        if (closes) {
            open = false;
        }
        leftAt = 0;
        return closes;
    }
}
