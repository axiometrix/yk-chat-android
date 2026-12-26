package org.telegram.utils.text;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/**
 * Turns Uzbek text from the Latin alphabet into the Cyrillic one and back. Has no Android in it, so that it can be
 * tried out on a computer.
 */
public final class UzbekScript {

    public static final int NONE = 0;
    public static final int LATIN = 1;
    public static final int CYRILLIC = 2;

    public static final class Result {
        public final String text;
        private final int[] offsets;

        private Result(String text, int[] offsets) {
            this.text = text;
            this.offsets = offsets;
        }

        /** Where a place in the source text has moved to. */
        public int map(int offset) {
            return offsets[Math.max(0, Math.min(offset, offsets.length - 1))];
        }
    }

    // The letters of the official alphabet: oʻ and gʻ have a turned comma, the sign after a vowel is an apostrophe.
    private static final char TURNED = '\u02BB';
    private static final char APOSTROPHE = '\u02BC';
    private static final String APOSTROPHES = "'`\u2018\u2019\u02BB\u02BC\u2032\u00B4\u02B9";

    private static final String CYRILLIC_VOWELS = "аеёиоуэюяўы";
    private static final String LATIN_VOWELS = "aeiou";

    /** Words that the rules get wrong, Latin to Cyrillic. Endings may follow the ones with an asterisk. */
    private static final HashMap<String, String> EXACT_TO_CYRILLIC = new HashMap<>();
    private static final HashMap<String, String> STEM_TO_CYRILLIC = new HashMap<>();
    private static int longestStem;

    private static void word(String latin, String cyrillic) {
        if (latin.endsWith("*")) {
            latin = latin.substring(0, latin.length() - 1);
            STEM_TO_CYRILLIC.put(latin, cyrillic);
            longestStem = Math.max(longestStem, latin.length());
        } else {
            EXACT_TO_CYRILLIC.put(latin, cyrillic);
        }
    }

    static {
        word("yanvar", "январь");
        word("fevral", "февраль");
        word("aprel", "апрель");
        word("iyun", "июнь");
        word("iyul", "июль");
        word("sentabr", "сентябрь");
        word("oktabr", "октябрь");
        word("noyabr", "ноябрь");
        word("dekabr", "декабрь");
        word("sentabr*", "сентябр");
        word("oktabr*", "октябр");
        word("obyekt*", "объект");
        word("subyekt*", "субъект");
        word("obyektiv*", "объектив");
        word("kompyuter*", "компьютер");
        word("intervyu*", "интервью");
        word("premyer*", "премьер");
        word("kuryer*", "курьер");
        word("budjet*", "бюджет");
        word("syomka*", "съёмка");
        word("syezd*", "съезд");
        word("dosye*", "досье");
        word("atelye*", "ателье");
        word("pyesa*", "пьеса");
        word("albom*", "альбом");
        word("film*", "фильм");
        word("rubl*", "рубль");
        word("rol", "роль");
        word("parol", "пароль");
        word("model", "модель");
        word("sirk*", "цирк");
        word("sement*", "цемент");
        word("sex", "цех");
        word("sexi", "цехи");
        word("konsert*", "концерт");
        word("konsepsiya*", "концепция");
        word("litsenziya*", "лицензия");
        word("pensiya*", "пенсия");
        word("google", "Гугл");
        word("online", "онлайн");
        word("onlayn*", "онлайн");
        word("offline", "офлайн");
    }

    private static final HashSet<String> LATIN_WORDS = new HashSet<>(Arrays.asList(
        "va", "bu", "bilan", "uchun", "ham", "emas", "bor", "yoq", "kerak", "nima", "men", "sen", "biz", "siz", "ular", "endi",
        "yaxshi", "rahmat", "salom", "assalomu", "alaykum", "aka", "opa", "uka", "kecha", "bugun", "ertaga", "man", "san",
        "bormi", "ekan", "deb", "bir", "ikki", "uch", "keldi", "ketdi", "qani", "qalay", "qanday", "qayerda", "nega", "shu",
        "shunday", "mana", "lekin", "agar", "keyin", "hozir", "hali", "juda", "katta", "kichik", "yangi", "faqat", "mumkin",
        "hamma", "barcha", "har", "esa", "edi", "bolsa", "boladi", "qildi", "qilish", "bering", "oling", "ayting", "uyda", "xop", "ha",
        "kun", "yil", "oy", "soat", "odam", "ish", "pul", "narxi", "sotiladi", "tel"
    ));
    private static final HashSet<String> CYRILLIC_WORDS = new HashSet<>(Arrays.asList(
        "ва", "бу", "билан", "учун", "ҳам", "хам", "эмас", "бор", "йуқ", "йўқ", "йук", "керак", "нима", "мен", "сен", "биз", "сиз", "улар", "энди",
        "яхши", "рахмат", "раҳмат", "салом", "ассалому", "алайкум", "ака", "опа", "ука", "кеча", "бугун", "эртага", "ман", "сан",
        "борми", "экан", "деб", "бир", "икки", "уч", "келди", "кетди", "қани", "кани", "қалай", "қандай", "кандай", "нега", "шу",
        "шундай", "мана", "лекин", "агар", "кейин", "ҳозир", "хозир", "ҳали", "жуда", "катта", "кичик", "янги", "фақат", "факат", "мумкин",
        "хамма", "барча", "эса", "эди", "бўлса", "булса", "бўлади", "булади", "килди", "килиш", "беринг", "олинг", "айтинг", "уйда", "хоп",
        "кун", "йил", "ой", "соат", "одам", "иш", "пул", "нархи", "сотилади"
    ));
    private static final HashSet<String> RUSSIAN_WORDS = new HashSet<>(Arrays.asList(
        "и", "в", "не", "на", "я", "что", "это", "как", "да", "нет", "привет", "спасибо", "по", "с", "он", "она", "а", "то", "все", "у", "так",
        "за", "но", "ты", "вы", "мы", "к", "из", "от", "для", "или", "если", "уже", "только", "когда", "где", "есть", "был", "была", "будет",
        "можно", "надо", "сейчас", "сегодня", "завтра", "вчера", "очень", "хорошо", "здравствуйте", "пожалуйста", "меня", "тебя", "его", "ее", "их",
        "мне", "тебе", "при", "до", "о", "об", "со", "же", "бы", "ли", "под", "после", "перед", "чтобы", "этот", "эта", "эти"
    ));

    private UzbekScript() {
    }

    /** The alphabet most letters are in. The places set in keep do not count; it may be null. */
    public static int detect(CharSequence text, boolean[] keep) {
        int latin = 0, cyrillic = 0;
        for (int i = 0, length = text.length(); i < length; i++) {
            if (keep != null && keep[i]) {
                continue;
            }
            final char c = text.charAt(i);
            if (isLatin(c)) {
                latin++;
            } else if (isCyrillic(c)) {
                cyrillic++;
            }
        }
        if (latin + cyrillic < 2) {
            return NONE;
        }
        return cyrillic >= latin ? CYRILLIC : LATIN;
    }

    /**
     * Whether text in this alphabet is likely to be Uzbek and not Russian, English or another language. Meant for
     * whole chats that are turned over without asking about every message, so when in doubt it says no.
     */
    public static boolean looksUzbek(CharSequence text, int script) {
        int uzbek = 0, other = 0;
        final int length = text.length();
        int i = 0;
        while (i < length) {
            if (!Character.isLetter(text.charAt(i))) {
                i++;
                continue;
            }
            int end = i;
            while (end < length && (Character.isLetter(text.charAt(end)) || isApostrophe(text.charAt(end)) && end + 1 < length && Character.isLetter(text.charAt(end + 1)))) {
                end++;
            }
            final String word = text.subSequence(i, end).toString().toLowerCase(Locale.ROOT);
            i = end;
            if (script == CYRILLIC) {
                if (indexOfAny(word, "әөүұңіһӣӯҷїєґћђљњџ") >= 0) {
                    return false;
                }
                if (indexOfAny(word, "ўқғҳ") >= 0) {
                    uzbek += 2;
                } else if (CYRILLIC_WORDS.contains(word)) {
                    uzbek++;
                } else if (indexOfAny(word, "ыщ") >= 0 || RUSSIAN_WORDS.contains(word)) {
                    other++;
                } else if (word.length() > 5 && (word.endsWith("лар") || word.endsWith("нинг") || word.endsWith("ган") || word.endsWith("ларни") || word.endsWith("лари") || word.endsWith("ади") || word.endsWith("миз") || word.endsWith("сиз"))) {
                    uzbek++;
                }
            } else {
                if (!isPlainLatin(word)) {
                    return false;
                }
                final String plain = withoutApostrophes(word);
                if (plain.length() != word.length() && (word.indexOf('o') >= 0 || word.indexOf('g') >= 0) && hasUzbekLetter(word)) {
                    uzbek += 2;
                } else if (LATIN_WORDS.contains(plain)) {
                    uzbek++;
                } else if (word.indexOf('w') >= 0 || hasBareC(word)) {
                    other++;
                } else if (word.length() > 5 && (word.endsWith("lar") || word.endsWith("ning") && word.length() > 7 || word.endsWith("gan") || word.endsWith("larni") || word.endsWith("lari") || word.endsWith("adi") || word.endsWith("miz") || word.endsWith("siz"))) {
                    uzbek++;
                }
            }
        }
        return uzbek > 0 && uzbek > other;
    }

    /** Leaves the places set in keep as they are; it may be null. */
    public static Result convert(String text, int to, boolean[] keep) {
        final int length = text.length();
        final int[] offsets = new int[length + 1];
        final StringBuilder out = new StringBuilder(length + length / 8 + 8);
        int i = 0;
        while (i < length) {
            if (!isWordLetter(text.charAt(i), to)) {
                offsets[i] = out.length();
                out.append(text.charAt(i));
                i++;
                continue;
            }
            int end = i;
            boolean kept = false;
            while (end < length) {
                final char c = text.charAt(end);
                if (!isWordLetter(c, to) && !(to == CYRILLIC && isApostrophe(c) && belongsToWord(text, i, end))) {
                    break;
                }
                kept |= keep != null && keep[end];
                end++;
            }
            if (kept || to == CYRILLIC && !isUzbekWord(text, i, end)) {
                for (; i < end; i++) {
                    offsets[i] = out.length();
                    out.append(text.charAt(i));
                }
            } else if (to == CYRILLIC) {
                toCyrillic(text, i, end, out, offsets);
            } else {
                toLatin(text, i, end, out, offsets);
            }
            i = end;
        }
        offsets[length] = out.length();
        return new Result(out.toString(), offsets);
    }

    private static boolean isWordLetter(char c, int to) {
        return to == CYRILLIC ? isLatin(c) : isCyrillic(c);
    }

    /** An apostrophe inside of a word, or one that ends it as a part of oʻ or gʻ. */
    private static boolean belongsToWord(String text, int start, int index) {
        if (index == start) {
            return false;
        }
        final char before = Character.toLowerCase(text.charAt(index - 1));
        if (before == 'o' || before == 'g') {
            return true;
        }
        return isLatin(text.charAt(index - 1)) && index + 1 < text.length() && isLatin(text.charAt(index + 1));
    }

    /** Names such as iPhone, A54, WhatsApp or XX stay in the Latin alphabet. */
    private static boolean isUzbekWord(String text, int start, int end) {
        if (start > 0 && Character.isDigit(text.charAt(start - 1)) && Character.isUpperCase(text.charAt(start))) {
            return false;
        }
        if (end < text.length() && Character.isDigit(text.charAt(end))) {
            return false;
        }
        boolean allUpper = true;
        for (int i = start; i < end; i++) {
            final char c = text.charAt(i);
            if (isApostrophe(c)) {
                continue;
            }
            final char lower = Character.toLowerCase(c);
            if (lower == 'w' || lower == 'c' && !(i + 1 < end && Character.toLowerCase(text.charAt(i + 1)) == 'h')) {
                return false;
            }
            if (Character.isUpperCase(c)) {
                if (i > start && Character.isLowerCase(text.charAt(i - 1))) {
                    return false;
                }
            } else {
                allUpper = false;
            }
        }
        return !allUpper || !isRoman(text, start, end);
    }

    private static boolean isRoman(String text, int start, int end) {
        return end - start < 16 && text.substring(start, end).matches("M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})");
    }

    // region Latin to Cyrillic

    private static void toCyrillic(String text, int start, int end, StringBuilder out, int[] offsets) {
        int i = start;
        final int known = knownWord(text, start, end, out, offsets);
        if (known > 0) {
            i += known;
        }
        while (i < end) {
            final char c = text.charAt(i);
            final char lower = Character.toLowerCase(c);
            final char next = i + 1 < end ? Character.toLowerCase(text.charAt(i + 1)) : 0;
            final char afterNext = i + 2 < end ? Character.toLowerCase(text.charAt(i + 2)) : 0;
            final boolean upper = Character.isUpperCase(c);
            final char before = i > start ? Character.toLowerCase(text.charAt(i - 1)) : 0;

            if (isApostrophe(c)) {
                // s'h is two sounds, the apostrophe is not written in the Cyrillic alphabet
                offsets[i] = out.length();
                if (!(before == 's' && next == 'h')) {
                    out.append(isUpperAround(text, start, end, i) ? 'Ъ' : 'ъ');
                }
                i++;
                continue;
            }
            char letter = 0;
            int used = 1;
            String two = null;
            if ((lower == 'o' || lower == 'g') && next != 0 && isApostrophe(next)) {
                letter = lower == 'o' ? 'ў' : 'ғ';
                used = 2;
            } else if (lower == 's' && next == 'h') {
                letter = 'ш';
                used = 2;
            } else if (lower == 'c' && next == 'h') {
                letter = 'ч';
                used = 2;
            } else if (lower == 'y' && next == 'o' && !(afterNext != 0 && isApostrophe(afterNext))) {
                letter = 'ё';
                used = 2;
            } else if (lower == 'y' && next == 'u') {
                letter = 'ю';
                used = 2;
            } else if (lower == 'y' && next == 'a') {
                letter = 'я';
                used = 2;
            } else if (lower == 'y' && next == 'e') {
                letter = 'е';
                used = 2;
            } else if (lower == 't' && next == 's' && isLoanTs(text, i, end)) {
                letter = 'ц';
                used = 2;
            } else if (lower == 's' && isLoanS(text, start, i, end)) {
                letter = 'ц';
            } else if (lower == 'e') {
                letter = before == 0 || LATIN_VOWELS.indexOf(before) >= 0 ? 'э' : 'е';
            } else {
                letter = singleToCyrillic(lower);
            }
            for (int a = 0; a < used; a++) {
                offsets[i + a] = a == 0 ? out.length() : out.length() + 1;
            }
            out.append(upper ? Character.toUpperCase(letter) : letter);
            i += used;
        }
    }

    private static char singleToCyrillic(char c) {
        switch (c) {
            case 'a': return 'а';
            case 'b': return 'б';
            case 'd': return 'д';
            case 'f': return 'ф';
            case 'g': return 'г';
            case 'h': return 'ҳ';
            case 'i': return 'и';
            case 'j': return 'ж';
            case 'k': return 'к';
            case 'l': return 'л';
            case 'm': return 'м';
            case 'n': return 'н';
            case 'o': return 'о';
            case 'p': return 'п';
            case 'q': return 'қ';
            case 'r': return 'р';
            case 's': return 'с';
            case 't': return 'т';
            case 'u': return 'у';
            case 'v': return 'в';
            case 'x': return 'х';
            case 'y': return 'й';
            case 'z': return 'з';
            default: return c;
        }
    }

    /** ts is ц in loanwords (militsiya, protsent, abzats), but two letters in aytsa or ketsin. */
    private static boolean isLoanTs(String text, int index, int end) {
        final int after = index + 2;
        if (after >= end) {
            return true;
        }
        final char next = Character.toLowerCase(text.charAt(after));
        if (next == 'e') {
            return true;
        }
        if (next == 'i' && after + 1 < end) {
            final char then = Character.toLowerCase(text.charAt(after + 1));
            if (then == 'y' || then == 'o') {
                return true;
            }
            // meditsina
            return then == 'n' && after + 2 < end && Character.toLowerCase(text.charAt(after + 2)) == 'a' && index > 0 && Character.toLowerCase(text.charAt(index - 1)) == 'i';
        }
        return false;
    }

    /** aksiya, stansiya, opsiya, auksion: the s was a ц there. */
    private static boolean isLoanS(String text, int start, int index, int end) {
        if (index == start || index + 2 >= end || Character.toLowerCase(text.charAt(index + 1)) != 'i') {
            return false;
        }
        final char before = Character.toLowerCase(text.charAt(index - 1));
        if (before != 'k' && before != 'n' && before != 'p') {
            return false;
        }
        final char then = Character.toLowerCase(text.charAt(index + 2));
        return then == 'o' || then == 'y' && index + 3 < end && Character.toLowerCase(text.charAt(index + 3)) == 'a';
    }

    private static int knownWord(String text, int start, int end, StringBuilder out, int[] offsets) {
        final String word = text.substring(start, end).toLowerCase(Locale.ROOT);
        String found = EXACT_TO_CYRILLIC.get(word);
        int used = word.length();
        if (found == null) {
            for (int length = Math.min(longestStem, word.length()); length > 2; length--) {
                final String stem = STEM_TO_CYRILLIC.get(word.substring(0, length));
                if (stem != null) {
                    found = stem;
                    used = length;
                    break;
                }
            }
        }
        if (found == null) {
            return 0;
        }
        final boolean first = Character.isUpperCase(text.charAt(start));
        final boolean all = first && end - start > 1 && Character.isUpperCase(text.charAt(start + 1));
        final int from = out.length();
        if (all) {
            out.append(found.toUpperCase(Locale.ROOT));
        } else if (first) {
            out.append(Character.toUpperCase(found.charAt(0))).append(found, 1, found.length());
        } else {
            out.append(found);
        }
        for (int a = 0; a < used; a++) {
            offsets[start + a] = from + Math.min(a, found.length());
        }
        return used;
    }

    // endregion
    // region Cyrillic to Latin

    private static void toLatin(String text, int start, int end, StringBuilder out, int[] offsets) {
        for (int i = start; i < end; i++) {
            offsets[i] = out.length();
            final char c = text.charAt(i);
            final char lower = Character.toLowerCase(c);
            final char before = i > start ? Character.toLowerCase(text.charAt(i - 1)) : 0;
            final char next = i + 1 < end ? Character.toLowerCase(text.charAt(i + 1)) : 0;
            String latin;
            switch (lower) {
                case 'а': latin = "a"; break;
                case 'б': latin = "b"; break;
                case 'в': latin = "v"; break;
                case 'г': latin = "g"; break;
                case 'д': latin = "d"; break;
                case 'е': latin = before == 0 || before == 'ъ' || before == 'ь' || CYRILLIC_VOWELS.indexOf(before) >= 0 ? "ye" : "e"; break;
                case 'ё': latin = "yo"; break;
                case 'ж': latin = "j"; break;
                case 'з': latin = "z"; break;
                case 'и': case 'ы': latin = "i"; break;
                case 'й': latin = "y"; break;
                case 'к': latin = "k"; break;
                case 'л': latin = "l"; break;
                case 'м': latin = "m"; break;
                case 'н': latin = "n"; break;
                case 'о': latin = "o"; break;
                case 'п': latin = "p"; break;
                case 'р': latin = "r"; break;
                case 'с': latin = next == 'ҳ' ? "s" + APOSTROPHE : "s"; break;
                case 'т': latin = "t"; break;
                case 'у': latin = "u"; break;
                case 'ф': latin = "f"; break;
                case 'х': latin = "x"; break;
                case 'ц': latin = before != 0 && CYRILLIC_VOWELS.indexOf(before) >= 0 ? "ts" : "s"; break;
                case 'ч': latin = "ch"; break;
                case 'ш': case 'щ': latin = "sh"; break;
                case 'ъ': latin = next == 'е' || next == 'ё' || next == 'ю' || next == 'я' ? "" : String.valueOf(APOSTROPHE); break;
                case 'ь': latin = ""; break;
                case 'э': latin = "e"; break;
                // бюджет is budjet, сентябрь and октябрь are sentabr and oktabr
                case 'ю': latin = before == 'б' && text.regionMatches(true, i - 1, "бюджет", 0, 6) ? "u" : "yu"; break;
                case 'я': latin = before == 'т' && text.regionMatches(true, i, "ябр", 0, 3) ? "a" : "ya"; break;
                case 'ў': latin = "o" + TURNED; break;
                case 'қ': latin = "q"; break;
                case 'ғ': latin = "g" + TURNED; break;
                case 'ҳ': latin = "h"; break;
                default: latin = String.valueOf(c); break;
            }
            if (Character.isUpperCase(c) && !latin.isEmpty()) {
                if (latin.length() > 1 && !isUpperAround(text, start, end, i)) {
                    out.append(Character.toUpperCase(latin.charAt(0))).append(latin, 1, latin.length());
                } else {
                    out.append(latin.toUpperCase(Locale.ROOT));
                }
            } else {
                out.append(latin);
            }
        }
    }

    // endregion

    /** Whether the word goes on in capital letters: Ш is SH in ШАҲАР, but Sh in Шаҳар. */
    private static boolean isUpperAround(String text, int start, int end, int index) {
        for (int i = index + 1; i < end; i++) {
            if (Character.isLetter(text.charAt(i))) {
                return Character.isUpperCase(text.charAt(i));
            }
        }
        for (int i = index - 1; i >= start; i--) {
            if (Character.isLetter(text.charAt(i))) {
                return Character.isUpperCase(text.charAt(i));
            }
        }
        return false;
    }

    public static boolean isApostrophe(char c) {
        return APOSTROPHES.indexOf(c) >= 0;
    }

    private static boolean isLatin(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
    }

    private static boolean isCyrillic(char c) {
        return c >= '\u0400' && c <= '\u04FF' && Character.isLetter(c);
    }

    private static boolean isPlainLatin(String word) {
        for (int i = 0; i < word.length(); i++) {
            final char c = word.charAt(i);
            if (!isLatin(c) && !isApostrophe(c)) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasUzbekLetter(String word) {
        for (int i = 1; i < word.length(); i++) {
            if (isApostrophe(word.charAt(i)) && (word.charAt(i - 1) == 'o' || word.charAt(i - 1) == 'g')) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBareC(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (word.charAt(i) == 'c' && !(i + 1 < word.length() && word.charAt(i + 1) == 'h')) {
                return true;
            }
        }
        return false;
    }

    private static String withoutApostrophes(String word) {
        StringBuilder plain = null;
        for (int i = 0; i < word.length(); i++) {
            if (isApostrophe(word.charAt(i))) {
                if (plain == null) {
                    plain = new StringBuilder(word.length()).append(word, 0, i);
                }
            } else if (plain != null) {
                plain.append(word.charAt(i));
            }
        }
        return plain == null ? word : plain.toString();
    }

    private static int indexOfAny(String word, String letters) {
        for (int i = 0; i < word.length(); i++) {
            if (letters.indexOf(word.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }
}
