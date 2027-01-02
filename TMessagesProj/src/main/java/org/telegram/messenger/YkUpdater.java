package org.telegram.messenger;

import android.app.Activity;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.utils.settings.YkSettings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * YK Chat: looks for a newer build among the app's releases on GitHub, downloads and installs it. Nothing about the
 * user goes out with the question. Everything here is for the UI thread; {@link NotificationCenter#appUpdateAvailable}
 * tells about a new state and {@link NotificationCenter#appUpdateLoading} about progress.
 */
public final class YkUpdater {

    /** The workflow that builds the APK puts the files there. */
    private static String releases = "https://github.com/axiometrix/yk-chat-android/releases/";

    /** The newest APK, for friends who do not have the app yet. */
    public static final String DOWNLOAD = "https://github.com/axiometrix/yk-chat-android/releases/latest/download/YKChat.apk";

    /** Telegram's own sources: their version is the one that YK Chat gets next. */
    private static final String OFFICIAL_VERSION = "https://raw.githubusercontent.com/DrKLO/Telegram/master/gradle.properties";
    private static final Pattern OFFICIAL_VERSION_NAME = Pattern.compile("^APP_VERSION_NAME=([0-9.]{1,20})\\s*$", Pattern.MULTILINE);

    private static final long CHECK_INTERVAL = 2 * 60 * 60 * 1000L;
    /** An update that was put off is offered again after it, as often as {@link YkChannel} asks. */
    private static final long OFFER_INTERVAL = 60 * 60 * 1000L;
    /** There is nothing to do about an official version yet but wait. */
    private static final long OFFICIAL_INTERVAL = 24 * 60 * 60 * 1000L;
    private static final int TIMEOUT = 15_000;
    private static final int MAX_DESCRIPTION_SIZE = 64 * 1024;

    public static final class Release {
        public final int build;
        public final String version;
        public final long size;
        /** What is new, one thing in a line. */
        public final String notes;
        private final String sha256;

        private Release(String description) throws JSONException {
            final JSONObject json = new JSONObject(description);
            build = json.getInt("build");
            version = json.getString("version");
            size = json.getLong("size");
            sha256 = json.getString("sha256");
            notes = json.optString("notes").trim();
        }

        private String getAddress() {
            return releases + "download/b" + build + "/YKChat.apk";
        }

        private File getFile() {
            return new File(getFolder(), "YKChat-" + build + ".apk");
        }
    }

    public enum State {NONE, AVAILABLE, DOWNLOADING, READY}

    private static Release release;
    private static boolean restored;
    private static boolean checking;
    private static Download download;
    private static boolean failed;

    private YkUpdater() {
    }

    /** Only the builds that the workflow made know their number. */
    public static boolean isSupported() {
        return BuildConfig.YK_BUILD > 0;
    }

    /** What can be installed over this app; null if this is the newest known build. */
    @Nullable
    public static Release getRelease() {
        if (!restored) {
            restored = true;
            final String saved = YkSettings.updateRelease.get();
            if (!TextUtils.isEmpty(saved)) {
                try {
                    release = new Release(saved);
                } catch (JSONException e) {
                    FileLog.e(e);
                }
                if (release == null || release.build <= BuildConfig.YK_BUILD) {
                    // it is installed now
                    release = null;
                    YkSettings.updateRelease.set("");
                    Utilities.globalQueue.postRunnable(() -> deleteFilesExcept(null));
                }
            }
        }
        return release;
    }

    public static State getState() {
        if (getRelease() == null) {
            return State.NONE;
        }
        if (download != null) {
            return State.DOWNLOADING;
        }
        return release.getFile().exists() ? State.READY : State.AVAILABLE;
    }

    /** From 0 to 1. */
    public static float getProgress() {
        return download == null ? 0 : download.progress;
    }

    /** The last download did not end well. */
    public static boolean hasFailed() {
        return failed;
    }

    /** The app looks for a new release by itself a few times a day. */
    public static boolean isTimeToCheck() {
        return isSupported() && Math.abs(System.currentTimeMillis() - YkSettings.updateChecked.get()) > CHECK_INTERVAL;
    }

    /** The callback gets false if there is no connection. */
    public static void check(@Nullable Utilities.Callback<Boolean> done) {
        if (checking) {
            return;
        }
        checking = true;
        Utilities.globalQueue.postRunnable(() -> {
            final String description = load(releases + "latest/download/update.json");
            final String official = load(OFFICIAL_VERSION);
            AndroidUtilities.runOnUIThread(() -> {
                checking = false;
                setOfficialVersion(official);
                final boolean loaded = description != null && setRelease(description);
                if (loaded) {
                    YkSettings.updateChecked.set(System.currentTimeMillis());
                }
                if (done != null) {
                    done.run(loaded);
                }
            });
        });
    }

    private static void setOfficialVersion(@Nullable String properties) {
        final Matcher matcher = properties == null ? null : OFFICIAL_VERSION_NAME.matcher(properties);
        if (matcher != null && matcher.find() && !matcher.group(1).equals(YkSettings.officialVersion.get())) {
            YkSettings.officialVersion.set(matcher.group(1));
            YkSettings.officialTold.set(0);
        }
    }

    /** The version of Telegram that is out while there is no YK Chat with it; null if there is none. */
    @Nullable
    public static String getOfficialVersion() {
        final String version = YkSettings.officialVersion.get();
        final Release known = getRelease();
        final boolean newer = !TextUtils.isEmpty(version) && compareVersions(version, BuildVars.BUILD_VERSION_STRING) > 0
            && (known == null || compareVersions(version, known.version) > 0);
        return newer ? version : null;
    }

    public static boolean isTimeToTellOfficial() {
        return isSupported() && getOfficialVersion() != null
            && Math.abs(System.currentTimeMillis() - YkSettings.officialTold.get()) > OFFICIAL_INTERVAL;
    }

    public static void setOfficialTold() {
        YkSettings.officialTold.set(System.currentTimeMillis());
    }

    /** Above zero if the first one, such as 13.10.0, is newer than the second one. */
    static int compareVersions(String first, String second) {
        final String[] a = first.split("\\.");
        final String[] b = second.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            final int difference = (i < a.length ? Utilities.parseInt(a[i]) : 0) - (i < b.length ? Utilities.parseInt(b[i]) : 0);
            if (difference != 0) {
                return difference;
            }
        }
        return 0;
    }

    private static boolean setRelease(String description) {
        final Release latest;
        try {
            latest = new Release(description);
        } catch (JSONException e) {
            FileLog.e(e);
            return false;
        }
        final Release known = getRelease();
        if (latest.build <= BuildConfig.YK_BUILD || known != null && latest.build <= known.build) {
            return true;
        }
        cancel();
        release = latest;
        YkSettings.updateRelease.set(description);
        YkSettings.updateOffered.set(0);
        notifyState();
        return true;
    }

    public static boolean isTimeToOffer() {
        return isSupported() && getRelease() != null && download == null
            && Math.abs(System.currentTimeMillis() - YkSettings.updateOffered.get()) > OFFER_INTERVAL;
    }

    public static void setOffered() {
        YkSettings.updateOffered.set(System.currentTimeMillis());
    }

    /** Goes on from where the last one stopped. */
    public static void download() {
        if (getState() != State.AVAILABLE) {
            return;
        }
        failed = false;
        download = new Download(release);
        new Thread(download, "yk-update").start();
        notifyState();
    }

    public static void cancel() {
        if (download != null) {
            download.cancelled = true;
            download = null;
            notifyState();
        }
    }

    /** The phone itself asks the user to confirm it. */
    public static void install(Activity activity) {
        if (activity != null && getState() == State.READY) {
            AndroidUtilities.openForView(release.getFile(), "YKChat.apk", "application/vnd.android.package-archive", activity, null, false);
        }
    }

    private static void notifyState() {
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
    }

    @Nullable
    private static String load(String address) {
        HttpURLConnection connection = null;
        try {
            connection = open(address);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                final byte[] buffer = new byte[8 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    if (out.size() > MAX_DESCRIPTION_SIZE) {
                        return null;
                    }
                }
            }
            return out.toString("UTF-8");
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String address) throws IOException {
        final HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(TIMEOUT);
        connection.setReadTimeout(TIMEOUT);
        connection.setUseCaches(false);
        return connection;
    }

    /** One that the phone's installer may read, see provider_paths.xml. */
    private static File getFolder() {
        final File folder = new File(ApplicationLoader.getFilesDirFixed("cache"), "yk_update");
        folder.mkdirs();
        return folder;
    }

    private static void deleteFilesExcept(@Nullable File kept) {
        final File[] files = getFolder().listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.equals(kept)) {
                    file.delete();
                }
            }
        }
    }

    private static final class Download implements Runnable {

        /** A cancelled download may still have the file open when the next one starts. */
        private static final Object FILES_LOCK = new Object();
        private static final int ATTEMPTS = 5;
        private static final long PROGRESS_INTERVAL = 80;

        private final Release release;
        private volatile boolean cancelled;
        private volatile float progress;
        private long progressShownAt;

        Download(Release release) {
            this.release = release;
        }

        @Override
        public void run() {
            final File file = release.getFile();
            synchronized (FILES_LOCK) {
                load(file);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (download == this) {
                    download = null;
                    failed = !file.exists();
                    notifyState();
                }
            });
        }

        private void load(File file) {
            final File part = new File(file.getPath() + ".part");
            deleteFilesExcept(part);
            for (int i = 0; i < ATTEMPTS && !cancelled && part.length() != release.size; i++) {
                if (i > 0) {
                    SystemClock.sleep(i * 1500L);
                }
                try {
                    loadPart(part);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            if (!cancelled && part.length() == release.size) {
                if (release.sha256.equalsIgnoreCase(getSha256(part))) {
                    part.renameTo(file);
                } else {
                    part.delete();
                }
            }
        }

        private void loadPart(File part) throws IOException {
            long loaded = part.length();
            if (loaded > release.size) {
                part.delete();
                loaded = 0;
            }
            final HttpURLConnection connection = open(release.getAddress());
            try {
                connection.setRequestProperty("Accept-Encoding", "identity");
                if (loaded > 0) {
                    connection.setRequestProperty("Range", "bytes=" + loaded + "-");
                }
                final int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_OK) {
                    loaded = 0;
                } else if (code != HttpURLConnection.HTTP_PARTIAL) {
                    throw new IOException("HTTP " + code);
                }
                try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(part, loaded > 0)) {
                    final byte[] buffer = new byte[32 * 1024];
                    int read;
                    while (!cancelled && loaded < release.size && (read = in.read(buffer)) > 0) {
                        out.write(buffer, 0, read);
                        loaded += read;
                        showProgress(loaded);
                    }
                }
            } finally {
                connection.disconnect();
            }
        }

        private void showProgress(long loaded) {
            progress = Math.min(1, (float) loaded / release.size);
            final long now = SystemClock.elapsedRealtime();
            if (now - progressShownAt >= PROGRESS_INTERVAL) {
                progressShownAt = now;
                AndroidUtilities.runOnUIThread(() -> {
                    if (download == this) {
                        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateLoading);
                    }
                });
            }
        }

        private static String getSha256(File file) {
            try (InputStream in = new FileInputStream(file)) {
                final MessageDigest digest = MessageDigest.getInstance("SHA-256");
                final byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
                return Utilities.bytesToHex(digest.digest());
            } catch (Exception e) {
                FileLog.e(e);
                return "";
            }
        }
    }
}
