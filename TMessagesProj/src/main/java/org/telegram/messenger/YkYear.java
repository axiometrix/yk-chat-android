package org.telegram.messenger;

import org.telegram.tlgen.*;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * YK Chat: how much the user has written with whom in a year. Counts the private chats with people; bots, groups, secret and
 * hidden ({@link YkLock}) chats stay out. Asks the server only for positions of messages in their chats: a chat of any length
 * takes a few requests. The numbers are exact or, when the server does not tell one, absent.
 */
public final class YkYear {

    /** The newest messages of a chat that are looked at one by one: for most chats that is the whole year. */
    private static final int PAGE = 100;
    private static final int DIALOGS_PAGE = 100;
    private static final int MAX_CHATS = 500;
    private static final int THREADS = 3;
    public static final int TOP = 5;

    public static final class Friend {
        public final long userId;
        public final String name;
        public final int messages;

        Friend(long userId, String name, int messages) {
            this.userId = userId;
            this.name = name;
            this.messages = messages;
        }
    }

    /** -1 for what the server has not told. */
    public static final class Summary {
        public final int year;
        /** In seconds: when it was counted. */
        public final int date;
        public final int messages, sent, voices, rounds, photos;
        public final int people;
        /** Whom the user has written with most, the first is the closest. */
        public final ArrayList<Friend> friends = new ArrayList<>();
        /** Messages with the first friend by month; null if not known. */
        @Nullable
        public final int[] months;

        private Summary(int year, int date, int messages, int sent, int voices, int rounds, int photos, int people, @Nullable int[] months) {
            this.year = year;
            this.date = date;
            this.messages = messages;
            this.sent = sent;
            this.voices = voices;
            this.rounds = rounds;
            this.photos = photos;
            this.people = people;
            this.months = months;
        }

        /** Whole days of the year up to the counting. */
        public int getDays() {
            return Math.max(1, (int) Math.ceil((Math.min(date, getStart(year + 1)) - getStart(year)) / 86400d));
        }

        public int getBestMonth() {
            int best = 0;
            for (int i = 1; months != null && i < months.length; i++) {
                if (months[i] > months[best]) {
                    best = i;
                }
            }
            return best;
        }

        private JSONObject toJson() throws JSONException {
            final JSONArray people = new JSONArray();
            for (Friend friend : friends) {
                people.put(new JSONObject().put("id", friend.userId).put("name", friend.name).put("messages", friend.messages));
            }
            final JSONObject result = new JSONObject().put("year", year).put("date", date).put("messages", messages).put("sent", sent)
                .put("voices", voices).put("rounds", rounds).put("photos", photos).put("people", this.people).put("friends", people);
            if (months != null) {
                final JSONArray array = new JSONArray();
                for (int count : months) {
                    array.put(count);
                }
                result.put("months", array);
            }
            return result;
        }

        private static Summary fromJson(JSONObject json) throws JSONException {
            final JSONArray array = json.optJSONArray("months");
            final int[] months = array == null ? null : new int[12];
            for (int i = 0; months != null && i < months.length; i++) {
                months[i] = array.getInt(i);
            }
            final Summary result = new Summary(json.getInt("year"), json.getInt("date"), json.getInt("messages"), json.getInt("sent"),
                json.getInt("voices"), json.getInt("rounds"), json.getInt("photos"), json.getInt("people"), months);
            final JSONArray people = json.getJSONArray("friends");
            for (int i = 0; i < people.length(); i++) {
                final JSONObject friend = people.getJSONObject(i);
                result.friends.add(new Friend(friend.getLong("id"), friend.getString("name"), friend.getInt("messages")));
            }
            return result;
        }
    }

    public interface Listener {
        /** On the UI thread; total is 0 while the chats are being listed. */
        void onProgress(int done, int total);

        /** On the UI thread; null if it has not worked out. */
        void onDone(@Nullable Summary summary);
    }

    private static final YkYear[] running = new YkYear[UserConfig.MAX_ACCOUNT_COUNT];

    private final int account;
    private final long selfId;
    private final int year, start, end;
    private final AtomicInteger done = new AtomicInteger();
    private volatile boolean failed;
    private int shownDone, shownTotal;
    @Nullable
    private Listener listener;

    private YkYear(int account) {
        this.account = account;
        selfId = UserConfig.getInstance(account).getClientUserId();
        year = getYear();
        start = getStart(year);
        end = getStart(year + 1);
    }

    /** In January people still look back at the year before. */
    public static int getYear() {
        final Calendar now = Calendar.getInstance();
        return now.get(Calendar.MONTH) == Calendar.JANUARY ? now.get(Calendar.YEAR) - 1 : now.get(Calendar.YEAR);
    }

    /** The days around New Year, when the app itself reminds of the summary. */
    public static boolean isSeason() {
        final Calendar now = Calendar.getInstance();
        return now.get(Calendar.MONTH) == Calendar.DECEMBER && now.get(Calendar.DAY_OF_MONTH) >= 20
            || now.get(Calendar.MONTH) == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 15;
    }

    private static int getStart(int year) {
        return (int) (new GregorianCalendar(year, Calendar.JANUARY, 1).getTimeInMillis() / 1000);
    }

    // --- for the UI thread

    /** What was counted before; hidden chats are taken out of it. */
    @Nullable
    public static Summary getSaved(int account) {
        try {
            final File file = getFile(account);
            if (!file.exists()) {
                return null;
            }
            final Summary result = Summary.fromJson(new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)));
            if (result.year != getYear()) {
                return null;
            }
            for (Friend friend : result.friends) {
                if (YkLock.isLocked(account, friend.userId)) {
                    return null;
                }
            }
            return result;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Goes on when the listener has left: whoever comes back gets the rest. */
    public static void count(int account, Listener listener) {
        YkYear year = running[account];
        if (year == null) {
            year = running[account] = new YkYear(account);
            new Thread(year::run, "yk-year").start();
        }
        year.listener = listener;
        listener.onProgress(year.shownDone, year.shownTotal);
    }

    public static boolean isCounting(int account) {
        return running[account] != null;
    }

    public static void removeListener(int account, Listener listener) {
        if (running[account] != null && running[account].listener == listener) {
            running[account].listener = null;
        }
    }

    /** The account leaves this device. */
    static void clear(int account) {
        if (running[account] != null) {
            running[account].failed = true;
            running[account].listener = null;
            running[account] = null;
        }
        getFile(account).delete();
    }

    private static File getFile(int account) {
        return new File(ApplicationLoader.getFilesDirFixed(), "yk_year_" + UserConfig.getInstance(account).getClientUserId() + ".json");
    }

    // --- counting

    /** What one chat adds. */
    private static final class Counts {
        TLGen_User user;
        int messages, sent, voices, rounds, photos;
        /** All the messages there have ever been in the chat. */
        int length;
        @Nullable
        int[] months;
    }

    private void run() {
        Summary result = null;
        try {
            result = countAll();
            if (result != null) {
                Files.write(getFile(account).toPath(), result.toJson().toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        final Summary summary = result;
        AndroidUtilities.runOnUIThread(() -> {
            if (running[account] == this) {
                running[account] = null;
                if (listener != null) {
                    listener.onDone(summary);
                }
            }
        });
    }

    private void showProgress(int total) {
        AndroidUtilities.runOnUIThread(() -> {
            shownDone = done.get();
            shownTotal = total;
            if (listener != null) {
                listener.onProgress(shownDone, total);
            }
        });
    }

    @Nullable
    private Summary countAll() throws InterruptedException {
        final ArrayList<TLGen_User> users = getUsers();
        if (failed) {
            return null;
        }
        final ArrayList<Counts> all = new ArrayList<>();
        final CountDownLatch latch = new CountDownLatch(users.size());
        final ExecutorService threads = Executors.newFixedThreadPool(THREADS);
        showProgress(users.size());
        for (TLGen_User user : users) {
            threads.execute(() -> {
                try {
                    final Counts counts = failed ? null : countChat(user);
                    if (counts != null && counts.messages > 0) {
                        synchronized (all) {
                            all.add(counts);
                        }
                    }
                } catch (Exception e) {
                    // half of the chats would make a wrong summary
                    failed = true;
                    FileLog.e(e);
                }
                done.incrementAndGet();
                showProgress(users.size());
                latch.countDown();
            });
        }
        latch.await();
        threads.shutdown();
        if (failed) {
            return null;
        }

        Collections.sort(all, (a, b) -> Integer.compare(b.messages, a.messages));
        int messages = 0, sent = 0, voices = 0, rounds = 0, photos = 0;
        for (Counts counts : all) {
            messages += counts.messages;
            sent = add(sent, counts.sent);
            voices = add(voices, counts.voices);
            rounds = add(rounds, counts.rounds);
            photos = add(photos, counts.photos);
        }
        final Summary result = new Summary(year, ConnectionsManager.getInstance(account).getCurrentTime(), messages, sent, voices, rounds, photos, all.size(),
            all.isEmpty() ? null : getMonths(all.get(0)));
        for (int i = 0; i < Math.min(TOP, all.size()); i++) {
            final TLGen_User user = all.get(i).user;
            result.friends.add(new Friend(user.id, UserObject.getUserName(user), all.get(i).messages));
        }
        return result;
    }

    private static int add(int sum, int count) {
        return sum < 0 || count < 0 ? -1 : sum + count;
    }

    /** The people that the user has had a message with since the year began. */
    private ArrayList<TLGen_User> getUsers() throws InterruptedException {
        final LinkedHashMap<Long, TLGen_User> result = new LinkedHashMap<>();
        for (int folder = 0; folder <= 1; folder++) {
            final TLMethod_messages_getDialogs request = new TLMethod_messages_getDialogs();
            request.flags |= 2;
            request.folder_id = folder;
            request.limit = DIALOGS_PAGE;
            request.offset_peer = new TLGen_InputPeer_inputPeerEmpty();
            while (result.size() < MAX_CHATS && !failed) {
                final TLObject response = send(request);
                if (!(response instanceof TLGen_messages_Dialogs)) {
                    failed = true;
                    break;
                }
                final TLGen_messages_Dialogs page = (TLGen_messages_Dialogs) response;
                final Map<Long, TLGen_User> users = new LinkedHashMap<>();
                for (TLGen_User user : page.users) {
                    users.put(user.id, user);
                }
                AndroidUtilities.runOnUIThread(() -> {
                    MessagesController.getInstance(account).putUsers(page.users, false);
                    MessagesController.getInstance(account).putChats(page.chats, false);
                });
                TLRPC.Message last = null;
                for (TLGen_Dialog dialog : page.dialogs) {
                    DialogObject.initDialog(dialog);
                    TLRPC.Message top = null;
                    for (TLRPC.Message message : page.messages) {
                        if (message.id == dialog.top_message && MessageObject.getDialogId(message) == dialog.id) {
                            top = message;
                            break;
                        }
                    }
                    if (top == null) {
                        continue;
                    }
                    // the pinned ones come first, whatever their date is
                    if (last == null || !dialog.pinned) {
                        last = top;
                    }
                    final TLGen_User user = users.get(dialog.id);
                    if (user != null && top.date >= start && isPerson(user)) {
                        result.put(user.id, user);
                    }
                }
                if (last == null || page.dialogs.size() < DIALOGS_PAGE || last.date < start) {
                    break;
                }
                final TLGen_InputPeer peer = getPeer(MessageObject.getDialogId(last), page);
                if (peer == null || last.id == request.offset_id) {
                    break;
                }
                request.flags |= 1;
                request.exclude_pinned = true;
                request.offset_id = last.id;
                request.offset_date = last.date;
                request.offset_peer = peer;
            }
        }
        return new ArrayList<>(result.values());
    }

    private boolean isPerson(TLGen_User user) {
        return user.id != selfId && !user.bot && !user.self && !UserObject.isDeleted(user) && !UserObject.isService(user.id) && !UserObject.isReplyUser(user)
            && !MessagesController.isSupportUser(user) && !YkLock.isLocked(account, user.id);
    }

    private static TLGen_InputPeer getPeer(TLGen_User user) {
        final TLGen_InputPeer_inputPeerUser result = new TLGen_InputPeer_inputPeerUser();
        result.user_id = user.id;
        result.access_hash = user.access_hash;
        return result;
    }

    @Nullable
    private static TLGen_InputPeer getPeer(long dialogId, TLGen_messages_Dialogs page) {
        for (TLGen_User user : page.users) {
            if (user.id == dialogId) {
                return getPeer(user);
            }
        }
        for (TLGen_Chat chat : page.chats) {
            if (chat.id == -dialogId) {
                return MessagesController.getInputPeer(chat);
            }
        }
        return null;
    }

    private Counts countChat(TLGen_User user) throws InterruptedException {
        final Counts result = new Counts();
        result.user = user;
        final TLGen_messages_Messages page = getHistory(user, 0, 0, PAGE);
        result.length = page.count;
        final boolean whole = page instanceof TLGen_messages_Messages_messages || page.messages.size() >= page.count
            || !page.messages.isEmpty() && page.messages.get(page.messages.size() - 1).date < start;
        if (whole) {
            result.months = new int[12];
            final Calendar calendar = Calendar.getInstance();
            for (TLRPC.Message message : page.messages) {
                if (message.date < start || message.date >= end || message instanceof TLRPC.TL_messageEmpty) {
                    continue;
                }
                result.messages++;
                result.sent += message.out ? 1 : 0;
                result.voices += MessageObject.isVoiceMessage(message) ? 1 : 0;
                result.rounds += MessageObject.isRoundVideoMessage(message) ? 1 : 0;
                result.photos += message.media instanceof TLRPC.TL_messageMediaPhoto ? 1 : 0;
                calendar.setTimeInMillis(message.date * 1000L);
                result.months[calendar.get(Calendar.MONTH)]++;
            }
            return result;
        }
        final Edge from = getEdge(user, start, page.count), to = getEdge(user, end, page.count);
        result.messages = Math.max(0, from.newer - to.newer);
        result.voices = countMedia(user, new TLGen_MessagesFilter_inputMessagesFilterVoice(), from, to);
        result.rounds = countMedia(user, new TLGen_MessagesFilter_inputMessagesFilterRoundVideo(), from, to);
        result.photos = countMedia(user, new TLGen_MessagesFilter_inputMessagesFilterPhotos(), from, to);
        result.sent = countSent(user, from, to, result.messages);
        return result;
    }

    /** A moment in a chat. */
    private static final class Edge {
        /** The last message before it, 0 if there is none. */
        int before;
        /** How many messages are after it. */
        int newer;
    }

    private Edge getEdge(TLGen_User user, int date, int length) throws InterruptedException {
        final Edge result = new Edge();
        if (date > ConnectionsManager.getInstance(account).getCurrentTime()) {
            result.before = Integer.MAX_VALUE;
            return result;
        }
        final TLGen_messages_Messages response = getHistory(user, date, 0, 1);
        result.before = response.messages.isEmpty() ? 0 : response.messages.get(0).id;
        result.newer = getPosition(response);
        if (result.newer < 0) {
            result.newer = findPosition(user, date, length);
        }
        return result;
    }

    /** For a server that does not tell the position: looks for the newest message before the date by halves. */
    private int findPosition(TLGen_User user, int date, int length) throws InterruptedException {
        int from = 0, to = length;
        while (from < to) {
            final int middle = (from + to) >>> 1;
            final TLGen_messages_Messages response = getHistory(user, 0, middle, 1);
            if (response.messages.isEmpty() || response.messages.get(0).date < date) {
                to = middle;
            } else {
                from = middle + 1;
            }
        }
        return from;
    }

    /** How many messages are newer than the first one of the response, or in the whole chat if it is empty. */
    private static int getPosition(TLGen_messages_Messages response) {
        if (response instanceof TLGen_messages_Messages_messages) {
            // the server sends this one when it holds everything there is
            return 0;
        }
        if (response.messages.isEmpty()) {
            return response.count;
        }
        return TLObject.hasFlag(response.flags, TLObject.FLAG_2) ? response.offset_id_offset : -1;
    }

    private int countMedia(TLGen_User user, TLGen_MessagesFilter filter, Edge from, Edge to) throws InterruptedException {
        return countFound(user, filter, null, from, to);
    }

    /** Not every chat lets search by the sender: then the answer has messages of both sides in it. */
    private int countSent(TLGen_User user, Edge from, Edge to, int messages) throws InterruptedException {
        final int result = countFound(user, new TLGen_MessagesFilter_inputMessagesFilterEmpty(), new TLGen_InputPeer_inputPeerSelf(), from, to);
        return result >= messages ? -1 : result;
    }

    private int countFound(TLGen_User user, TLGen_MessagesFilter filter, @Nullable TLGen_InputPeer sender, Edge from, Edge to) throws InterruptedException {
        final int newer = findNewer(user, filter, sender, from.before);
        if (newer <= 0 || to.before == Integer.MAX_VALUE) {
            return newer;
        }
        final int after = findNewer(user, filter, sender, to.before);
        return after < 0 ? -1 : Math.max(0, newer - after);
    }

    private int findNewer(TLGen_User user, TLGen_MessagesFilter filter, @Nullable TLGen_InputPeer sender, int before) throws InterruptedException {
        final TLMethod_messages_search request = new TLMethod_messages_search();
        request.peer = getPeer(user);
        request.q = "";
        request.filter = filter;
        request.from_id = sender;
        request.saved_reaction = null;
        request.limit = 1;
        // the newest one that is not newer than the edge: its position is the number of the newer ones
        request.offset_id = before == 0 ? 1 : before + 1;
        TLObject response = send(request);
        if (response instanceof TLGen_messages_Messages_messages && ((TLGen_messages_Messages) response).messages.isEmpty()) {
            // there is one or none, and it is not said which
            request.offset_id = 0;
            response = send(request);
            if (response instanceof TLGen_messages_Messages_messages) {
                return ((TLGen_messages_Messages) response).messages.size();
            }
            return response instanceof TLGen_messages_Messages ? ((TLGen_messages_Messages) response).count : -1;
        }
        if (!(response instanceof TLGen_messages_Messages)) {
            return -1;
        }
        final TLGen_messages_Messages found = (TLGen_messages_Messages) response;
        if (found instanceof TLGen_messages_Messages_messagesSlice && ((TLGen_messages_Messages_messagesSlice) found).inexact || sender != null && !found.messages.isEmpty() && !found.messages.get(0).out) {
            return -1;
        }
        return getPosition(found);
    }

    /** One request for a month: only for the closest friend. */
    private int[] getMonths(Counts counts) throws InterruptedException {
        if (counts.months != null) {
            return counts.months;
        }
        final int now = ConnectionsManager.getInstance(account).getCurrentTime();
        final int[] result = new int[12];
        int newer = counts.messages + getEdge(counts.user, end, counts.length).newer;
        for (int month = 0; month < result.length; month++) {
            final int next = (int) (new GregorianCalendar(year, month + 1, 1).getTimeInMillis() / 1000);
            final int after = next > now ? 0 : getEdge(counts.user, next, counts.length).newer;
            result[month] = Math.max(0, newer - after);
            newer = after;
            if (next > now) {
                break;
            }
        }
        return result;
    }

    private TLGen_messages_Messages getHistory(TLGen_User user, int before, int skipped, int limit) throws InterruptedException {
        final TLMethod_messages_getHistory request = new TLMethod_messages_getHistory();
        request.peer = getPeer(user);
        request.offset_date = before;
        request.add_offset = skipped;
        request.limit = limit;
        final TLObject response = send(request);
        if (!(response instanceof TLGen_messages_Messages)) {
            throw new IllegalStateException("no history");
        }
        return (TLGen_messages_Messages) response;
    }

    /** Waits for the answer; the connection itself waits as long as the server asks to. */
    @Nullable
    private TLObject send(TLMethod<?> request) throws InterruptedException {
        final TLObject[] result = new TLObject[1];
        final CountDownLatch latch = new CountDownLatch(1);
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            result[0] = response;
            latch.countDown();
        });
        latch.await();
        return result[0];
    }
}
