package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.NoCopySpan;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.CharacterStyle;
import android.text.style.ReplacementSpan;
import android.text.style.SuggestionSpan;

import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.TextStyleSpan;
import org.telegram.utils.code.highlight.CodeHighlighting;
import org.telegram.utils.text.UzbekScript;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;

/**
 * YK Chat: Uzbek messages shown in the other alphabet. Only this device shows them so: the message itself does not
 * change. A whole chat can be shown in one alphabet too.
 */
public final class YkScripts {

    private static final ConcurrentHashMap<String, Integer> dialogs = new ConcurrentHashMap<>();
    private static volatile boolean loaded;

    private YkScripts() {
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("yk_scripts", Activity.MODE_PRIVATE);
    }

    private static void load() {
        if (loaded) {
            return;
        }
        synchronized (YkScripts.class) {
            if (loaded) {
                return;
            }
            for (String key : preferences().getAll().keySet()) {
                dialogs.put(key, preferences().getInt(key, UzbekScript.NONE));
            }
            loaded = true;
        }
    }

    private static String key(int account, long dialogId) {
        return account + "_" + dialogId;
    }

    /** The alphabet the whole chat is shown in, NONE for as it is written. */
    public static int getForDialog(int account, long dialogId) {
        load();
        if (dialogs.isEmpty()) {
            return UzbekScript.NONE;
        }
        final Integer script = dialogs.get(key(account, dialogId));
        return script == null ? UzbekScript.NONE : script;
    }

    public static void setForDialog(int account, long dialogId, int script) {
        load();
        final String key = key(account, dialogId);
        if (script == UzbekScript.NONE) {
            dialogs.remove(key);
            preferences().edit().remove(key).apply();
        } else {
            dialogs.put(key, script);
            preferences().edit().putInt(key, script).apply();
        }
    }

    /** At logging out. */
    public static void clear(int account) {
        load();
        final SharedPreferences.Editor editor = preferences().edit();
        for (String key : new ArrayList<>(dialogs.keySet())) {
            if (key.startsWith(account + "_")) {
                dialogs.remove(key);
                editor.remove(key);
            }
        }
        editor.apply();
    }

    /** The alphabet this text can be turned into, NONE if there is nothing to turn. */
    static int targetOf(String text, ArrayList<TLRPC.MessageEntity> entities) {
        if (TextUtils.isEmpty(text)) {
            return UzbekScript.NONE;
        }
        return otherThan(UzbekScript.detect(text, keptPlaces(text, entities)));
    }

    /** For a whole chat: null if the text is in this alphabet already or does not look like Uzbek. */
    static TLRPC.TL_textWithEntities convertIfUzbek(String text, ArrayList<TLRPC.MessageEntity> entities, int to) {
        if (targetOf(text, entities) != to || !UzbekScript.looksUzbek(text, to == UzbekScript.LATIN ? UzbekScript.CYRILLIC : UzbekScript.LATIN)) {
            return null;
        }
        return convert(text, entities, to);
    }

    static TLRPC.TL_textWithEntities convert(String text, ArrayList<TLRPC.MessageEntity> entities, int to) {
        final UzbekScript.Result converted = UzbekScript.convert(text, to, keptPlaces(text, entities));
        final TLRPC.TL_textWithEntities result = new TLRPC.TL_textWithEntities();
        result.text = converted.text;
        if (entities != null) {
            for (int i = 0; i < entities.size(); i++) {
                final TLRPC.MessageEntity entity = copy(entities.get(i));
                if (entity == null) {
                    continue;
                }
                final int start = converted.map(entity.offset);
                final int end = converted.map(entity.offset + entity.length);
                if (end > start) {
                    entity.offset = start;
                    entity.length = end - start;
                    result.entities.add(entity);
                }
            }
        }
        return result;
    }

    private static TLRPC.MessageEntity copy(TLRPC.MessageEntity entity) {
        SerializedData out = null;
        SerializedData in = null;
        try {
            out = new SerializedData(entity.getObjectSize());
            entity.serializeToStream(out);
            in = new SerializedData(out.toByteArray());
            return TLRPC.MessageEntity.TLdeserialize(in, in.readInt32(false), false);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        } finally {
            if (out != null) {
                out.cleanup();
            }
            if (in != null) {
                in.cleanup();
            }
        }
    }

    /** The alphabet that text which is being written can be turned into, NONE if there is nothing to turn. */
    public static int targetOf(CharSequence text) {
        return TextUtils.isEmpty(text) ? UzbekScript.NONE : otherThan(UzbekScript.detect(text, keptPlaces(text.toString(), spansOf(text, 0, text.length()))));
    }

    /**
     * Turns a part of the text that is being written. Its styles and emoji stay on the same words. False if there is
     * nothing to turn in it.
     */
    public static boolean turn(Editable text, int start, int end) {
        final String part = TextUtils.substring(text, start, end);
        final boolean[] keep = keptPlaces(part, spansOf(text, start, end));
        final int script = otherThan(UzbekScript.detect(part, keep));
        if (script == UzbekScript.NONE) {
            return false;
        }
        final UzbekScript.Result converted = UzbekScript.convert(part, script, keep);
        final Object[] spans = text.getSpans(start, end, Object.class);
        final int[] starts = new int[spans.length], ends = new int[spans.length], flags = new int[spans.length];
        for (int i = 0; i < spans.length; i++) {
            starts[i] = text.getSpanStart(spans[i]);
            ends[i] = text.getSpanEnd(spans[i]);
            flags[i] = text.getSpanFlags(spans[i]);
        }
        text.replace(start, end, converted.text);
        for (int i = 0; i < spans.length; i++) {
            if (spans[i] instanceof NoCopySpan) {
                continue; // the cursor and the listeners look after themselves
            }
            text.removeSpan(spans[i]);
            if (spans[i] instanceof SuggestionSpan || (flags[i] & Spanned.SPAN_COMPOSING) != 0) {
                continue; // what the keyboard has marked was about the other letters
            }
            final int from = Math.min(text.length(), move(starts[i], start, end, converted));
            final int to = Math.min(text.length(), move(ends[i], start, end, converted));
            if (to > from) {
                text.setSpan(spans[i], from, to, flags[i]);
            }
        }
        return true;
    }

    private static int move(int place, int start, int end, UzbekScript.Result converted) {
        if (place <= start) {
            return place;
        }
        return place >= end ? place + start + converted.text.length() - end : start + converted.map(place - start);
    }

    /** What must stay as it is in the text that is being written: code and emoji. */
    private static ArrayList<TLRPC.MessageEntity> spansOf(CharSequence text, int start, int end) {
        final ArrayList<TLRPC.MessageEntity> kept = new ArrayList<>();
        if (text instanceof Spanned) {
            final Spanned spanned = (Spanned) text;
            for (CharacterStyle span : spanned.getSpans(start, end, CharacterStyle.class)) {
                if (span instanceof ReplacementSpan || span instanceof CodeHighlighting.Span || span instanceof TextStyleSpan && ((TextStyleSpan) span).isMono()) {
                    final TLRPC.MessageEntity code = new TLRPC.TL_messageEntityCode();
                    code.offset = spanned.getSpanStart(span) - start;
                    code.length = spanned.getSpanEnd(span) - spanned.getSpanStart(span);
                    kept.add(code);
                }
            }
        }
        return kept;
    }

    private static int otherThan(int script) {
        switch (script) {
            case UzbekScript.LATIN:
                return UzbekScript.CYRILLIC;
            case UzbekScript.CYRILLIC:
                return UzbekScript.LATIN;
            default:
                return UzbekScript.NONE;
        }
    }

    /** Links, names of accounts, tags, code and emoji stay as they are. */
    private static boolean[] keptPlaces(String text, ArrayList<TLRPC.MessageEntity> entities) {
        final int length = text.length();
        final boolean[] keep = new boolean[length];
        if (entities != null) {
            for (int i = 0; i < entities.size(); i++) {
                final TLRPC.MessageEntity entity = entities.get(i);
                if (entity instanceof TLRPC.TL_messageEntityUrl || entity instanceof TLRPC.TL_messageEntityEmail || entity instanceof TLRPC.TL_messageEntityMention
                    || entity instanceof TLRPC.TL_messageEntityHashtag || entity instanceof TLRPC.TL_messageEntityCashtag || entity instanceof TLRPC.TL_messageEntityBotCommand
                    || entity instanceof TLRPC.TL_messageEntityCode || entity instanceof TLRPC.TL_messageEntityPre || entity instanceof TLRPC.TL_messageEntityCustomEmoji) {
                    for (int a = Math.max(0, entity.offset); a < Math.min(length, entity.offset + entity.length); a++) {
                        keep[a] = true;
                    }
                }
            }
        }
        // a message that is still being sent has no entities for its links yet
        int start = 0;
        for (int i = 0; i <= length; i++) {
            if (i < length && !Character.isWhitespace(text.charAt(i))) {
                continue;
            }
            if (i > start && isLink(text, start, i)) {
                for (int a = start; a < i; a++) {
                    keep[a] = true;
                }
            }
            start = i + 1;
        }
        return keep;
    }

    private static boolean isLink(String text, int start, int end) {
        final char first = text.charAt(start);
        if (first == '@' || first == '#') {
            return end - start > 1;
        }
        final String word = text.substring(start, end);
        return word.contains("://") || word.startsWith("www.") || word.startsWith("t.me/") || word.indexOf('@') > 0;
    }
}
