package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.utils.settings.YkSettings;

import java.util.ArrayList;
import java.util.Locale;

/**
 * YK Chat: keeps the ordinary messages that their senders have deleted. Only what is already on the device can stay; it
 * keeps its row in the database and its files, and gets a mark next to its time. The server soon stops giving the files
 * of a deleted message, so they are loaded as soon as the message comes. Whatever was sent to disappear by itself
 * (view-once and timed media, chats with auto-delete, secret chats) is deleted as usual.
 */
public final class YkDeletedMessages {

    private static final long MB = 1024 * 1024L;
    /** Of a mass deletion only the newest messages get their files loaded. */
    private static final int MAX_LOADS_ON_DELETE = 30;
    /** Older messages come with the history of a chat. */
    private static final int NEW_MESSAGE_AGE = 15 * 60;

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
        int loads = 0;
        SQLiteCursor cursor = null;
        try {
            cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(String.format(Locale.US,
                "SELECT uid, mid, data, ttl FROM messages_v2 WHERE mid IN(%s) AND mid > 0%s AND %s ORDER BY mid DESC",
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
                    if (YkSettings.keepDeletedMedia.get() && loads < MAX_LOADS_ON_DELETE) {
                        // the last chance: what the server has given for this message works for a while longer
                        message.dialog_id = did;
                        if (loadMedia(account, message, getSizeLimit(true), FileLoader.PRIORITY_HIGH)) {
                            loads++;
                        }
                    }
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

    /** A message has just come: its files are loaded while the server still has them. Runs in the storage queue. */
    static void onMessageStored(int account, TLRPC.Message message) {
        if (!YkSettings.keepDeleted.get() || !YkSettings.keepDeletedMedia.get() || message.out || message.post || message.id <= 0 || !canKeep(message)
            || message.date < ConnectionsManager.getInstance(account).getCurrentTime() - NEW_MESSAGE_AGE) {
            return;
        }
        final long dialogId = MessageObject.getDialogId(message);
        if (DialogObject.isEncryptedDialog(dialogId) || dialogId == UserConfig.getInstance(account).getClientUserId()) {
            return;
        }
        if (dialogId > 0) {
            final TLGen_User user = MessagesController.getInstance(account).getUser(dialogId);
            if (user != null && user.bot) {
                return;
            }
        }
        loadMedia(account, message, getSizeLimit(dialogId > 0), FileLoader.PRIORITY_LOW);
    }

    private static long getSizeLimit(boolean privateChat) {
        final int network = ApplicationLoader.getAutodownloadNetworkType();
        if (network == StatsController.TYPE_WIFI) {
            return privateChat ? 50 * MB : 10 * MB;
        }
        if (network == StatsController.TYPE_ROAMING) {
            return 0;
        }
        return privateChat ? 15 * MB : 3 * MB;
    }

    private static boolean loadMedia(int account, TLRPC.Message message, long sizeLimit, int priority) {
        final TLRPC.Document document = message.media instanceof TLRPC.TL_messageMediaDocument ? message.media.document : null;
        final TLRPC.Photo photo = message.media instanceof TLRPC.TL_messageMediaPhoto ? message.media.photo : null;
        final FileLoader loader = FileLoader.getInstance(account);
        if (document instanceof TLRPC.TL_document) {
            if (document.size > sizeLimit || MessageObject.isStickerDocument(document) || MessageObject.isAnimatedStickerDocument(document, true) || MessageObject.isVideoSticker(document)) {
                return false;
            }
            loader.loadFile(document, new MessageObject(account, message, false, false), priority, 0);
            return true;
        }
        if (photo instanceof TLRPC.TL_photo) {
            // the chat shows one size and the viewer opens another
            final TLRPC.PhotoSize chatSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize());
            final TLRPC.PhotoSize viewerSize = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
            final MessageObject messageObject = new MessageObject(account, message, false, false);
            boolean loading = false;
            for (TLRPC.PhotoSize size : viewerSize == chatSize ? new TLRPC.PhotoSize[]{chatSize} : new TLRPC.PhotoSize[]{chatSize, viewerSize}) {
                if (size != null && size.location != null && size.size <= sizeLimit) {
                    loader.loadFile(ImageLocation.getForPhoto(size, photo), messageObject, null, priority, 0);
                    loading = true;
                }
            }
            return loading;
        }
        return false;
    }

    /** Whether this is a file of the message, by the name the loader gives it. */
    public static boolean isFileOf(MessageObject message, String fileName) {
        final TLRPC.MessageMedia media = MessageObject.getMedia(message);
        if (media == null || TextUtils.isEmpty(fileName)) {
            return false;
        }
        if (media.document != null && fileName.equals(FileLoader.getAttachFileName(media.document))) {
            return true;
        }
        if (media.photo != null) {
            for (TLRPC.PhotoSize size : media.photo.sizes) {
                if (fileName.equals(FileLoader.getAttachFileName(size))) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean canKeep(TLRPC.Message message) {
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
