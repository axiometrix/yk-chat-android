package org.telegram.utils.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/**
 * Finds sums of money in a message: 100$, $1,500, 1.5 mln so'm, 200 ming, 50 yevroga. Has no Android in it, so that
 * it can be tried out on a computer.
 */
public final class PriceFinder {

    public static final class Price {
        public final int start;
        public final int end;
        public final double amount;
        /** ISO 4217, such as USD. */
        public final String currency;

        private Price(int start, int end, double amount, String currency) {
            this.start = start;
            this.end = end;
            this.amount = amount;
            this.currency = currency;
        }
    }

    private static final String SYMBOLS = "$€₽£¥₸₺₩₴₼";
    private static final String[] SYMBOL_CODES = {"USD", "EUR", "RUB", "GBP", "CNY", "KZT", "TRY", "KRW", "UAH", "AZN"};

    /** Words that may have an ending: dollarga, доллардан, so'mlik. The longest that fits wins. */
    private static final String[][] STEMS = {
        {"dollar", "USD"}, {"доллар", "USD"}, {"долар", "USD"}, {"dolar", "USD"}, {"бакс", "USD"}, {"baks", "USD"},
        {"yevro", "EUR"}, {"evro", "EUR"}, {"euro", "EUR"}, {"евро", "EUR"},
        {"rubl", "RUB"}, {"рубл", "RUB"},
        {"tenge", "KZT"}, {"тенге", "KZT"}, {"yuan", "CNY"}, {"юан", "CNY"},
        {"dirham", "AED"}, {"дирхам", "AED"}, {"dirxam", "AED"},
        {"so'm", "UZS"}, {"сўм", "UZS"},
    };
    /** Words that would mean something else with other endings. */
    private static final HashMap<String, String> WORDS = new HashMap<>();
    /** The usual Uzbek endings for the short words above. */
    private static final HashSet<String> ENDINGS = new HashSet<>(Arrays.asList(
        "ga", "dan", "lik", "ni", "ning", "da", "lar", "mi", "cha", "gacha", "i", "ga.",
        "га", "дан", "лик", "ни", "нинг", "да", "лар", "ми", "ча", "гача", "и"
    ));

    static {
        for (String code : new String[]{"usd", "eur", "uzs", "rub", "kzt", "cny", "gbp", "krw", "aed", "kgs", "tjs", "jpy", "pln", "uah", "azn"}) {
            WORDS.put(code, code.toUpperCase(Locale.ROOT));
        }
        WORDS.put("руб", "RUB");
        WORDS.put("som", "UZS");
        WORDS.put("sum", "UZS");
        WORDS.put("сум", "UZS");
        WORDS.put("сом", "UZS");
        WORDS.put("сумов", "UZS");
        WORDS.put("сума", "UZS");
        WORDS.put("won", "KRW");
        WORDS.put("vona", "KRW");
        WORDS.put("вон", "KRW");
        WORDS.put("вона", "KRW");
        WORDS.put("lira", "TRY");
        WORDS.put("лира", "TRY");
        WORDS.put("лир", "TRY");
        WORDS.put("zlotiy", "PLN");
        WORDS.put("злотых", "PLN");
        WORDS.put("уе", "USD");
    }

    /** In "iPhone 13 500$" the first number belongs to the name and not to the price. */
    private static final HashSet<String> NAMES = new HashSet<>(Arrays.asList(
        "iphone", "ayfon", "aifon", "айфон", "redmi", "note", "galaxy", "samsung", "samsun", "poco", "realme", "honor", "mi", "xiaomi", "pixel",
        "macbook", "ipad", "watch", "airpods", "ps", "playstation", "xbox", "windows", "oneplus", "infinix", "tecno", "vivo", "oppo", "huawei",
        "nokia", "model", "s", "a", "x", "y", "z", "pro", "max", "plus", "ultra", "air", "самсунг", "редми", "нот"
    ));

    private PriceFinder() {
    }

    /** The prices in the order they come, at most limit of them. */
    public static ArrayList<Price> find(CharSequence text, int limit) {
        final ArrayList<Price> found = new ArrayList<>(2);
        final int length = text.length();
        int free = 0; // what is before it already belongs to another price
        int i = 0;
        while (i < length && found.size() < limit) {
            if (!isDigit(text.charAt(i))) {
                i++;
                continue;
            }
            int runEnd = i;
            while (runEnd < length && (isDigit(text.charAt(runEnd)) || (text.charAt(runEnd) == '.' || text.charAt(runEnd) == ',') && runEnd + 1 < length && isDigit(text.charAt(runEnd + 1)))) {
                runEnd++;
            }
            if (i > 0 && (Character.isLetter(text.charAt(i - 1)) || text.charAt(i - 1) == '_' || text.charAt(i - 1) == '#' || text.charAt(i - 1) == '@' || text.charAt(i - 1) == '+' || text.charAt(i - 1) == '/')) {
                i = runEnd;
                continue;
            }
            final Price price = priceAt(text, i, free);
            if (price != null) {
                found.add(price);
                free = price.end;
                i = Math.max(price.end, i + 1);
            } else {
                // the groups after a space may be a price of their own: iPhone 13 500$
                i = runEnd;
            }
        }
        return found;
    }

    private static Price priceAt(CharSequence text, int start, int free) {
        final int length = text.length();
        final StringBuilder digits = new StringBuilder();
        int i = start;
        while (i < length && isDigit(text.charAt(i))) {
            digits.append(text.charAt(i++));
        }
        final int first = i - start;
        boolean decimal = false;
        if (first <= 3 && text.charAt(start) != '0') {
            char separator = 0;
            while (isGroup(text, i) && (separator == 0 || separator == text.charAt(i))) {
                if (isSpace(text.charAt(i)) && separator == 0 && first <= 2 && isAfterName(text, start)) {
                    return null;
                }
                separator = text.charAt(i);
                digits.append(text, i + 1, i + 4);
                i += 4;
            }
        }
        if (i + 1 < length && (text.charAt(i) == '.' || text.charAt(i) == ',') && isDigit(text.charAt(i + 1))) {
            digits.append('.');
            i++;
            while (i < length && isDigit(text.charAt(i))) {
                digits.append(text.charAt(i++));
            }
            decimal = true;
        }
        if (i < length && (text.charAt(i) == '.' || text.charAt(i) == ',' || text.charAt(i) == ':' || text.charAt(i) == '/') && i + 1 < length && isDigit(text.charAt(i + 1))) {
            return null; // a date, a time or a version
        }
        if (digits.length() > 15) {
            return null;
        }
        double amount;
        try {
            amount = Double.parseDouble(digits.toString());
        } catch (NumberFormatException e) {
            return null;
        }
        int end = i;

        int at = skipSpaces(text, i, 1);
        final int[] next = new int[1];
        final double times = multiplier(text, at, at > i, next);
        if (times > 1) {
            amount *= times;
            end = next[0];
            at = skipSpaces(text, end, 1);
        }

        // the sign or the word after the number
        String currency = currencyAfter(text, at, next);
        int from = start;
        if (currency != null) {
            end = next[0];
        } else {
            // the sign before it: $100, USD 100
            int back = start;
            if (back > free && isSpace(text.charAt(back - 1))) {
                back--;
            }
            if (back > free && SYMBOLS.indexOf(text.charAt(back - 1)) >= 0) {
                currency = SYMBOL_CODES[SYMBOLS.indexOf(text.charAt(back - 1))];
                from = back - 1;
            } else if (back - 3 >= free && back != start && (back - 3 == 0 || !Character.isLetterOrDigit(text.charAt(back - 4)))) {
                final String code = text.subSequence(back - 3, back).toString();
                if (code.equals(code.toUpperCase(Locale.ROOT)) && WORDS.containsKey(code.toLowerCase(Locale.ROOT)) && code.charAt(0) < 128) {
                    currency = WORDS.get(code.toLowerCase(Locale.ROOT));
                    from = back - 3;
                }
            }
            if (currency == null) {
                return null;
            }
            if (times <= 1 && end < length && Character.isLetter(text.charAt(end))) {
                return null; // $100abc
            }
        }
        if (amount <= 0 || amount > 1e15 || decimal && amount * 1e4 < 1) {
            return null;
        }
        return new Price(from, end, amount, currency);
    }

    /** A separator, three digits, and no digit after them. */
    private static boolean isGroup(CharSequence text, int index) {
        if (index + 3 >= text.length()) {
            return false;
        }
        final char separator = text.charAt(index);
        if (!isSpace(separator) && separator != '.' && separator != ',' && separator != '\'' && separator != '\u2019') {
            return false;
        }
        return isDigit(text.charAt(index + 1)) && isDigit(text.charAt(index + 2)) && isDigit(text.charAt(index + 3))
            && (index + 4 == text.length() || !isDigit(text.charAt(index + 4)));
    }

    private static boolean isAfterName(CharSequence text, int start) {
        int end = start;
        while (end > 0 && isSpace(text.charAt(end - 1))) {
            end--;
        }
        if (end == start) {
            return false;
        }
        int from = end;
        while (from > 0 && Character.isLetter(text.charAt(from - 1))) {
            from--;
        }
        return from < end && NAMES.contains(text.subSequence(from, end).toString().toLowerCase(Locale.ROOT));
    }

    private static double multiplier(CharSequence text, int index, boolean spaced, int[] end) {
        final int wordEnd = wordEnd(text, index);
        final String word = text.subSequence(index, wordEnd).toString().toLowerCase(Locale.ROOT);
        end[0] = wordEnd;
        double times = 1;
        switch (word) {
            case "k": case "к":
                times = spaced ? 1 : 1e3;
                break;
            case "ming": case "минг": case "тыс": case "тысяч": case "тысячи": case "тысяча":
                times = 1e3;
                break;
            case "mln": case "млн": case "million": case "миллион": case "миллиона": case "миллионов": case "milion":
                times = 1e6;
                break;
            case "mlrd": case "млрд": case "milliard": case "миллиард": case "миллиарда": case "миллиардов":
                times = 1e9;
                break;
        }
        if (times > 1 && wordEnd < text.length() && text.charAt(wordEnd) == '.') {
            end[0]++; // тыс. mln.
        }
        return times;
    }

    private static String currencyAfter(CharSequence text, int index, int[] end) {
        final int length = text.length();
        if (index >= length) {
            return null;
        }
        final int symbol = SYMBOLS.indexOf(text.charAt(index));
        if (symbol >= 0) {
            // "5 $100" is a number and a price
            if (index > 0 && isSpace(text.charAt(index - 1)) && index + 1 < length && isDigit(text.charAt(index + 1))) {
                return null;
            }
            end[0] = index + 1;
            return SYMBOL_CODES[symbol];
        }
        if (!Character.isLetter(text.charAt(index))) {
            return null;
        }
        // y.e. and у.е.
        final char lower = Character.toLowerCase(text.charAt(index));
        if ((lower == 'y' || lower == 'у') && index + 2 < length && text.charAt(index + 1) == '.') {
            final int e = isSpace(text.charAt(index + 2)) ? index + 3 : index + 2;
            if (e < length && (Character.toLowerCase(text.charAt(e)) == 'e' || Character.toLowerCase(text.charAt(e)) == 'е') && (e + 1 == length || !Character.isLetter(text.charAt(e + 1)))) {
                end[0] = e + 1 < length && text.charAt(e + 1) == '.' ? e + 2 : e + 1;
                return "USD";
            }
        }
        final int wordEnd = wordEnd(text, index);
        final String word = normalize(text.subSequence(index, wordEnd));
        end[0] = wordEnd;
        for (String[] stem : STEMS) {
            if (word.startsWith(stem[0])) {
                return stem[1];
            }
        }
        final String exact = WORDS.get(word);
        if (exact != null) {
            return exact;
        }
        for (int cut = word.length() - 1; cut >= 3 && cut >= word.length() - 5; cut--) {
            final String code = WORDS.get(word.substring(0, cut));
            if (code != null && ENDINGS.contains(word.substring(cut))) {
                return code;
            }
        }
        return null;
    }

    private static int wordEnd(CharSequence text, int index) {
        final int length = text.length();
        int end = index;
        while (end < length && (Character.isLetter(text.charAt(end)) || end > index && UzbekScript.isApostrophe(text.charAt(end)) && end + 1 < length && Character.isLetter(text.charAt(end + 1)))) {
            end++;
        }
        return end;
    }

    private static String normalize(CharSequence word) {
        final StringBuilder out = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            final char c = word.charAt(i);
            out.append(UzbekScript.isApostrophe(c) ? '\'' : Character.toLowerCase(c));
        }
        return out.toString();
    }

    private static int skipSpaces(CharSequence text, int index, int max) {
        while (max-- > 0 && index < text.length() && isSpace(text.charAt(index))) {
            index++;
        }
        return index;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\u00A0' || c == '\u202F' || c == '\u2009';
    }
}
