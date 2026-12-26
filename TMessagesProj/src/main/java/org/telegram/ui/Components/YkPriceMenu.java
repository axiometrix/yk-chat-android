package org.telegram.ui.Components;

import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;

import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.YkCurrencyRates;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.utils.text.PriceFinder;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

/** What a price from a message costs at the rate of the Central Bank: in so'm, or a sum in so'm in other money. */
public final class YkPriceMenu {

    private static final String DOLLAR = "USD";
    private static final String[] OTHER_THAN_SOM = {DOLLAR, "EUR", "RUB"};
    private static final HashMap<String, String> SYMBOLS = new HashMap<>();

    static {
        SYMBOLS.put(DOLLAR, "$");
        SYMBOLS.put("EUR", "€");
        SYMBOLS.put("RUB", "₽");
        SYMBOLS.put("GBP", "£");
        SYMBOLS.put("KZT", "₸");
        SYMBOLS.put("TRY", "₺");
        SYMBOLS.put("KRW", "₩");
        SYMBOLS.put("UAH", "₴");
        SYMBOLS.put("AZN", "₼");
        SYMBOLS.put(YkCurrencyRates.SOM, "soʻm");
    }

    private YkPriceMenu() {
    }

    /** The progress is drawn on the price while the rates are being loaded. */
    public static void show(BaseFragment fragment, ChatMessageCell cell, YkPriceSpan span, @Nullable Browser.Progress progress) {
        final MessageObject message = cell.getMessageObject();
        final boolean[] cancelled = {false};
        final boolean wait = YkCurrencyRates.getFresh() == null;
        if (wait && progress != null) {
            progress.onCancel(() -> cancelled[0] = true);
            progress.init();
        }
        YkCurrencyRates.get(rates -> {
            if (cancelled[0]) {
                return;
            }
            if (wait && progress != null) {
                progress.end();
            }
            if (fragment.getParentActivity() == null || fragment.isPaused() || cell.getMessageObject() != message || !cell.isAttachedToWindow()) {
                return;
            }
            final ArrayList<String> sums = rates == null ? null : convert(rates, span.price);
            if (sums == null || sums.isEmpty()) {
                BulletinFactory.of(fragment).createErrorBulletin(getString(R.string.YkPriceNoRates)).show();
                return;
            }
            final ItemOptions options = ItemOptions.makeOptions(fragment, cell, true);
            final ScrimOptions dialog = new ScrimOptions(fragment.getContext(), fragment.getResourceProvider());
            options.setOnDismiss(dialog::dismissFast);
            for (String sum : sums) {
                options.add(R.drawable.msg_copy, sum, () -> {
                    dialog.dismiss();
                    AndroidUtilities.addToClipboard(sum);
                    BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.YkPriceCopied)).show();
                });
            }
            options.addGap();
            options.addText(describe(rates, span.price), 13);
            dialog.setItemOptions(options);
            dialog.setScrim(cell, span, null);
            fragment.showDialog(dialog);
        });
    }

    /** Only the result, for the places that have no menu. */
    static void showToast(Context context, YkPriceSpan span) {
        YkCurrencyRates.get(rates -> {
            if (context instanceof Activity && ((Activity) context).isFinishing()) {
                return;
            }
            final ArrayList<String> sums = rates == null ? null : convert(rates, span.price);
            final String text = sums == null || sums.isEmpty() ? getString(R.string.YkPriceNoRates) : span.text + " = " + sums.get(0);
            Toast.makeText(context, text, Toast.LENGTH_LONG).show();
        });
    }

    /** The most useful one first. */
    private static ArrayList<String> convert(YkCurrencyRates.Rates rates, PriceFinder.Price price) {
        final ArrayList<String> sums = new ArrayList<>(3);
        final boolean som = YkCurrencyRates.SOM.equals(price.currency);
        for (String currency : som ? OTHER_THAN_SOM : new String[]{YkCurrencyRates.SOM, DOLLAR}) {
            if (currency.equals(price.currency)) {
                continue;
            }
            final double amount = rates.convert(price.amount, price.currency, currency);
            if (!Double.isNaN(amount)) {
                sums.add(format(amount, currency));
            }
        }
        return sums;
    }

    private static String describe(YkCurrencyRates.Rates rates, PriceFinder.Price price) {
        final String currency = YkCurrencyRates.SOM.equals(price.currency) ? DOLLAR : price.currency;
        return format(1, currency) + " = " + format(rates.convert(1, currency, YkCurrencyRates.SOM), YkCurrencyRates.SOM)
            + "\n" + formatString(R.string.YkPriceRate, rates.date);
    }

    /** 1 203 500 soʻm; the smaller the sum, the more of its digits after the comma. */
    static String format(double amount, String currency) {
        final int digits = amount >= 1000 ? 0 : amount >= 1 ? 2 : amount >= 0.01 ? 4 : 6;
        final DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator('\u00a0');
        symbols.setDecimalSeparator(',');
        final DecimalFormat format = new DecimalFormat("#,##0.######", symbols);
        format.setMaximumFractionDigits(digits);
        final String symbol = SYMBOLS.get(currency);
        return format.format(amount) + '\u00a0' + (symbol == null ? currency : symbol);
    }
}
