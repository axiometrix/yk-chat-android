package org.telegram.messenger;

import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.SQLite.SQLiteException;
import org.telegram.SQLite.SQLitePreparedStatement;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.utils.settings.YkSettings;

import java.util.ArrayList;
import java.util.Locale;

/**
 * YK Chat: the earlier texts of edited messages, as this device has seen them. They lie next to the messages in the
 * database: they go away with the message, with the cache and at logging out.
 */
public final class YkEditHistory {

    public static final class Version {
        public final int date;
        public final String text;

        private Version(int date, String text) {
            this.date = date;
            this.text = text;
        }
    }

    public interface Callback {
        /** In the UI thread, the oldest first. */
        void onLoaded(ArrayList<Version> versions);
    }

    private YkEditHistory() {
    }

    /** Saves the texts that the edited messages are about to replace. Must be posted before the messages are stored. */
    static void save(int account, long dialogId, ArrayList<TLRPC.Message> edited) {
        if (!YkSettings.editHistory.get() || DialogObject.isEncryptedDialog(dialogId)) {
            return;
        }
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            try {
                final SQLiteDatabase database = storage.getDatabase();
                createTable(database);
                for (TLRPC.Message message : edited) {
                    final TLRPC.Message old = load(database, dialogId, message.id);
                    if (old == null || TextUtils.isEmpty(old.message) || old.message.equals(message.message) || !YkDeletedMessages.canKeep(old)) {
                        continue;
                    }
                    final SQLitePreparedStatement state = database.executeFast("REPLACE INTO yk_edits VALUES(?, ?, ?, ?)");
                    try {
                        state.requery();
                        state.bindLong(1, dialogId);
                        state.bindInteger(2, message.id);
                        state.bindInteger(3, old.edit_date != 0 ? old.edit_date : old.date);
                        state.bindString(4, old.message);
                        state.step();
                    } finally {
                        state.dispose();
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    public static void load(int account, long dialogId, ArrayList<Integer> ids, Callback callback) {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            final ArrayList<Version> versions = new ArrayList<>();
            SQLiteCursor cursor = null;
            try {
                final SQLiteDatabase database = storage.getDatabase();
                createTable(database);
                cursor = database.queryFinalized(String.format(Locale.US,
                    "SELECT date, text FROM yk_edits WHERE uid = %d AND mid IN(%s) ORDER BY date ASC", dialogId, TextUtils.join(",", ids)));
                while (cursor.next()) {
                    versions.add(new Version(cursor.intValue(0), cursor.stringValue(1)));
                }
            } catch (Exception e) {
                FileLog.e(e);
            } finally {
                if (cursor != null) {
                    cursor.dispose();
                }
            }
            AndroidUtilities.runOnUIThread(() -> callback.onLoaded(versions));
        });
    }

    /** Together with the deleted messages. Runs in the storage queue. */
    static void forget(SQLiteDatabase database, long dialogId, ArrayList<Integer> ids) {
        try {
            createTable(database);
            database.executeFast(String.format(Locale.US, "DELETE FROM yk_edits WHERE uid = %d AND mid IN(%s)", dialogId, TextUtils.join(",", ids))).stepThis().dispose();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** After whole histories were deleted: the texts whose messages are gone. Runs in the storage queue. */
    static void forgetOrphans(SQLiteDatabase database) {
        try {
            createTable(database);
            database.executeFast("DELETE FROM yk_edits WHERE NOT EXISTS (SELECT 1 FROM messages_v2 m WHERE m.mid = yk_edits.mid AND m.uid = yk_edits.uid)").stepThis().dispose();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static TLRPC.Message load(SQLiteDatabase database, long dialogId, int id) throws SQLiteException {
        final SQLiteCursor cursor = database.queryFinalized(String.format(Locale.US, "SELECT data FROM messages_v2 WHERE uid = %d AND mid = %d", dialogId, id));
        try {
            if (cursor.next()) {
                final NativeByteBuffer data = cursor.byteBufferValue(0);
                if (data != null) {
                    final TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    data.reuse();
                    return message;
                }
            }
            return null;
        } finally {
            cursor.dispose();
        }
    }

    private static void createTable(SQLiteDatabase database) throws SQLiteException {
        database.executeFast("CREATE TABLE IF NOT EXISTS yk_edits(uid INTEGER, mid INTEGER, date INTEGER, text TEXT, PRIMARY KEY(uid, mid, date))").stepThis().dispose();
    }
}
