package org.telegram.messenger;

import android.os.SystemClock;

import androidx.annotation.Nullable;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

/** YK Chat's news channel: an account that is not in it is asked to join from time to time, and only the user's own tap joins. */
public final class YkChannel {

    public static final String USERNAME = "YKchat_uz";

    private static final long ASK_INTERVAL = 60 * 60 * 1000L;
    private static final long ERROR_INTERVAL = 10 * 60 * 1000L;
    /** Who has joined may leave later. */
    private static final long JOINED_INTERVAL = 24 * 60 * 60 * 1000L;

    /** The answer may never come, e.g. after a logout. */
    private static final long LOADING_TIMEOUT = 60 * 1000L;
    /** Not "yk_channel_next_ask": older versions kept one time for all accounts there. */
    private static final String KEY_NEXT_ASK = "yk_channel_ask_time";

    private static final long[] loadingSince = new long[UserConfig.MAX_ACCOUNT_COUNT];

    private YkChannel() {
    }

    public static boolean isTimeToAsk(int account) {
        final long now = System.currentTimeMillis();
        final long next = MessagesController.getMainSettings(account).getLong(KEY_NEXT_ASK, 0);
        // the clock of the phone may have been set back
        return !isLoading(account) && (now >= next || next - now > JOINED_INTERVAL);
    }

    public static void setAsked(int account) {
        setNextAsk(account, ASK_INTERVAL);
    }

    public static void setJoined(int account) {
        setNextAsk(account, JOINED_INTERVAL);
    }

    /** The next account to log in here is asked anew. */
    public static void clear(int account) {
        MessagesController.getMainSettings(account).edit().remove(KEY_NEXT_ASK).apply();
        loadingSince[account] = 0;
    }

    private static void setNextAsk(int account, long interval) {
        MessagesController.getMainSettings(account).edit().putLong(KEY_NEXT_ASK, System.currentTimeMillis() + interval).apply();
    }

    private static boolean isLoading(int account) {
        return loadingSince[account] != 0 && SystemClock.elapsedRealtime() - loadingSince[account] < LOADING_TIMEOUT;
    }

    /** The callback gets the channel only if the user is not in it. */
    public static void loadIfNotJoined(int account, Utilities.Callback<TLRPC.Chat> done) {
        if (isLoading(account)) {
            return;
        }
        loadingSince[account] = SystemClock.elapsedRealtime();
        final TLRPC.TL_contacts_resolveUsername request = new TLRPC.TL_contacts_resolveUsername();
        request.username = USERNAME;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            loadingSince[account] = 0;
            final TLRPC.Chat chat = getChat(account, response instanceof TLRPC.TL_contacts_resolvedPeer ? (TLRPC.TL_contacts_resolvedPeer) response : null);
            if (chat == null) {
                // no such channel now or no connection: it is not looked for at every return to the app
                if (error != null) {
                    setNextAsk(account, ERROR_INTERVAL);
                }
            } else if (ChatObject.isInChat(chat)) {
                setJoined(account);
            } else if (!ChatObject.isKickedFromChat(chat)) {
                done.run(chat);
            }
        }), ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    @Nullable
    private static TLRPC.Chat getChat(int account, @Nullable TLRPC.TL_contacts_resolvedPeer resolved) {
        if (resolved == null || !(resolved.peer instanceof TLRPC.TL_peerChannel)) {
            return null;
        }
        final MessagesController controller = MessagesController.getInstance(account);
        controller.putUsers(resolved.users, false);
        controller.putChats(resolved.chats, false);
        MessagesStorage.getInstance(account).putUsersAndChats(resolved.users, resolved.chats, false, true);
        return controller.getChat(resolved.peer.channel_id);
    }
}
