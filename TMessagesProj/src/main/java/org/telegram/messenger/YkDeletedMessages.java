package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.utils.settings.YkSettings;

import java.util.ArrayList;
import java.util.Locale;

/**
 * YK Chat: keeps the ordinary messages that their senders have deleted. Only what is already on the device can stay; it
 * keeps its row in the database and its files, and gets a mark next to its time. Whatever was sent to disappear by itself
 * (view-once and timed media, chats with auto-delete, secret chats) is deleted as usual.
 */
public final class YkDeletedMessages {

    private static final SharedPreferences[] marks = new SharedPreferences[UserConfig.MAX_ACCOUNT_COUNT];
    private static final long[] marksUserId = new long[UserConfig.MAX_ACCOUNT_COUNT];

    private YkDeletedMessages() {
    }

    public static boolean isKept(MessageObject message) {
        return message != null && message.messageOwner != null && !message.scheduled && message.getId() > 0
            && marks(message.currentAccount).contains(key(message.getDialogId(), message.getId()));
    }

    /**
     * Takes the messages to keep out of the list of the deleted ones. Runs in the storage queue.
     *
     * @param dialogId 0 for the messages of users and basic groups: their ids are unique in the account
     */
    static void keep(int account, long dialogId, ArrayList<Integer> ids) {
        if (YkSettings.keepDeleted.get()) {
            keep(account, dialogId, ids, false);
        }
    }

    /** The same for the messages the user deletes only for the others: they stay whatever the setting is, own ones too. */
    static void keepOwnCopy(int account, long dialogId, ArrayList<Integer> ids) {
        keep(account, dialogId, ids, true);
    }

    private static void keep(int account, long dialogId, ArrayList<Integer> ids, boolean withOutgoing) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        final SharedPreferences.Editor editor = marks(account).edit();
        final ArrayList<Integer> kept = new ArrayList<>();
        SQLiteCursor cursor = null;
        try {
            cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(String.format(Locale.US,
                "SELECT uid, mid, data, ttl FROM messages_v2 WHERE mid IN(%s) AND mid > 0%s AND %s",
                TextUtils.join(",", ids), withOutgoing ? "" : " AND out = 0", dialogId != 0 ? "uid = " + dialogId : "is_channel = 0"));
            while (cursor.next()) {
                final long did = cursor.longValue(0);
                final int id = cursor.intValue(1);
                if (did == selfId || DialogObject.isEncryptedDialog(did) || cursor.intValue(3) != 0) {
                    continue;
                }
                final NativeByteBuffer data = cursor.byteBufferValue(2);
                if (data == null) {
                    continue;
                }
                final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                data.reuse();
                if (canKeep(message)) {
                    editor.putBoolean(key(did, id), true);
                    kept.add(id);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
        if (kept.isEmpty()) {
            return;
        }
        editor.apply();
        ids.removeAll(kept);
        AndroidUtilities.runOnUIThread(() ->
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.ykDeletedMessagesKept, dialogId, kept));
    }

    private static boolean canKeep(TLRPC.Message message) {
        return message != null
            && !(message instanceof TLRPC.TL_messageService)
            && !(message instanceof TLRPC.TL_messageEmpty)
            && message.ttl == 0
            && message.ttl_period == 0
            && (message.media == null || message.media.ttl_seconds == 0);
    }

    private static String key(long dialogId, int id) {
        return dialogId + "_" + id;
    }

    private static synchronized SharedPreferences marks(int account) {
        final long userId = UserConfig.getInstance(account).getClientUserId();
        if (marks[account] == null || marksUserId[account] != userId) {
            marks[account] = ApplicationLoader.applicationContext.getSharedPreferences("yk_deleted_" + userId, Activity.MODE_PRIVATE);
            marksUserId[account] = userId;
        }
        return marks[account];
    }
}
