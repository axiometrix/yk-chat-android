package org.telegram.messenger;

import androidx.annotation.Nullable;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.utils.settings.YkSettings;

/** YK Chat's news channel: who is not in it is asked to join from time to time, and only the user's own tap joins. */
public final class YkChannel {

    public static final String USERNAME = "YKchat_uz";

    private static final long ASK_INTERVAL = 60 * 60 * 1000L;
    /** Who has joined may leave later. */
    private static final long JOINED_INTERVAL = 24 * 60 * 60 * 1000L;

    private static boolean loading;

    private YkChannel() {
    }

    public static boolean isTimeToAsk() {
        final long now = System.currentTimeMillis();
        final long next = YkSettings.channelNextAsk.get();
        // the clock of the phone may have been set back
        return !loading && (now >= next || next - now > JOINED_INTERVAL);
    }

    public static void setAsked() {
        YkSettings.channelNextAsk.set(System.currentTimeMillis() + ASK_INTERVAL);
    }

    public static void setJoined() {
        YkSettings.channelNextAsk.set(System.currentTimeMillis() + JOINED_INTERVAL);
    }

    /** The callback gets the channel only if the user is not in it. */
    public static void loadIfNotJoined(int account, Utilities.Callback<TLRPC.Chat> done) {
        if (loading) {
            return;
        }
        loading = true;
        final TLRPC.TL_contacts_resolveUsername request = new TLRPC.TL_contacts_resolveUsername();
        request.username = USERNAME;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            loading = false;
            final TLRPC.Chat chat = getChat(account, response instanceof TLRPC.TL_contacts_resolvedPeer ? (TLRPC.TL_contacts_resolvedPeer) response : null);
            if (chat == null) {
                // no such channel now or no connection: it is not looked for at every return to the app
                if (error != null) {
                    setAsked();
                }
            } else if (ChatObject.isInChat(chat)) {
                setJoined();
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
