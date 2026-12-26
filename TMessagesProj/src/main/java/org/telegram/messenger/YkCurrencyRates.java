package org.telegram.messenger;

import android.app.Activity;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * YK Chat: the exchange rates of the Central Bank of Uzbekistan. Only the list of all rates is asked for, nothing
 * about the message goes out. The last list is kept for the times without a connection.
 */
public final class YkCurrencyRates {

    public static final String SOM = "UZS";

    private static final String ADDRESS = "https://cbu.uz/uz/arkhiv-kursov-valyut/json/";
    private static final long FRESH_FOR = 3 * 60 * 60 * 1000L;
    private static final int TIMEOUT = 10_000;
    private static final int MAX_SIZE = 256 * 1024;

    public static final class Rates {
        /** The day of the rates as the bank writes it: 26.12.2026. */
        public final String date;
        private final long loadedAt;
        /** How many so'm one unit costs. */
        private final HashMap<String, Double> som;

        private Rates(String date, long loadedAt, HashMap<String, Double> som) {
            this.date = date;
            this.loadedAt = loadedAt;
            this.som = som;
        }

        /** NaN if there is no rate for one of them. */
        public double convert(double amount, String from, String to) {
            return amount * inSom(from) / inSom(to);
        }

        private double inSom(String currency) {
            if (SOM.equals(currency)) {
                return 1;
            }
            final Double rate = som.get(currency);
            return rate == null || rate <= 0 ? Double.NaN : rate;
        }

        private boolean isFresh() {
            return Math.abs(System.currentTimeMillis() - loadedAt) < FRESH_FOR;
        }
    }

    public interface Callback {
        /** In the UI thread. Null if the rates have never been loaded and cannot be loaded now. */
        void onRates(@Nullable Rates rates);
    }

    // both are for the UI thread
    private static final ArrayList<Callback> waiting = new ArrayList<>();
    private static Rates current;

    private YkCurrencyRates() {
    }

    /** The rates if they are at hand and new enough, so that nobody has to wait for them. */
    @Nullable
    public static Rates getFresh() {
        return current != null && current.isFresh() ? current : null;
    }

    /** Call it in the UI thread. */
    public static void get(Callback callback) {
        final Rates fresh = getFresh();
        if (fresh != null) {
            callback.onRates(fresh);
            return;
        }
        waiting.add(callback);
        if (waiting.size() > 1) {
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            Rates loaded = restore();
            if (loaded == null || !loaded.isFresh()) {
                final Rates downloaded = download();
                if (downloaded != null) {
                    save(downloaded);
                    loaded = downloaded;
                }
            }
            final Rates result = loaded;
            AndroidUtilities.runOnUIThread(() -> {
                if (result != null) {
                    current = result;
                }
                final ArrayList<Callback> callbacks = new ArrayList<>(waiting);
                waiting.clear();
                for (Callback waited : callbacks) {
                    waited.onRates(result);
                }
            });
        });
    }

    private static Rates download() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ADDRESS).openConnection();
            connection.setConnectTimeout(TIMEOUT);
            connection.setReadTimeout(TIMEOUT);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream(32 * 1024);
            try (InputStream in = connection.getInputStream()) {
                final byte[] buffer = new byte[8 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_SIZE) {
                        return null;
                    }
                }
            }
            final JSONArray list = new JSONArray(out.toString("UTF-8"));
            final HashMap<String, Double> som = new HashMap<>();
            String date = null;
            for (int i = 0; i < list.length(); i++) {
                final JSONObject item = list.getJSONObject(i);
                final double nominal = item.optDouble("Nominal", 1);
                final double rate = item.optDouble("Rate", 0);
                if (rate > 0 && nominal > 0) {
                    som.put(item.getString("Ccy"), rate / nominal);
                    if (date == null) {
                        date = item.optString("Date");
                    }
                }
            }
            return som.isEmpty() ? null : new Rates(date, System.currentTimeMillis(), som);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("yk_rates", Activity.MODE_PRIVATE);
    }

    private static void save(Rates rates) {
        try {
            final JSONObject json = new JSONObject();
            for (Map.Entry<String, Double> rate : rates.som.entrySet()) {
                json.put(rate.getKey(), rate.getValue());
            }
            preferences().edit().putString("rates", json.toString()).putString("date", rates.date).putLong("time", rates.loadedAt).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static Rates restore() {
        try {
            final SharedPreferences preferences = preferences();
            final String saved = preferences.getString("rates", null);
            if (saved == null) {
                return null;
            }
            final JSONObject json = new JSONObject(saved);
            final HashMap<String, Double> som = new HashMap<>();
            for (Iterator<String> names = json.keys(); names.hasNext(); ) {
                final String name = names.next();
                som.put(name, json.getDouble(name));
            }
            return new Rates(preferences.getString("date", ""), preferences.getLong("time", 0), som);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }
}
