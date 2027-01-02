package org.telegram.ui.Components;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning;
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * YK Chat: paper to a PDF with the scanner of Google Play services, which has its own screen (it finds the edges, straightens
 * and cleans the pages) and needs no camera permission of the app.
 */
public class YkDocumentScanner implements NotificationCenter.NotificationCenterDelegate {

    public interface Listener {
        void onScanned(File file);

        void onScanFailed();
    }

    private static final int REQUEST_CODE = 0x594b;
    private static final int MAX_PAGES = 30;

    private final Listener listener;
    private boolean observing, opening, destroyed;

    public YkDocumentScanner(Listener listener) {
        this.listener = listener;
    }

    public void start(Activity activity) {
        if (activity == null || opening || destroyed) {
            return;
        }
        opening = true;
        if (!observing) {
            observing = true;
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.onActivityResultReceived);
        }
        try {
            final GmsDocumentScannerOptions options = new GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(MAX_PAGES)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build();
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener(sender -> {
                    opening = false;
                    if (destroyed || activity.isFinishing()) {
                        return;
                    }
                    try {
                        activity.startIntentSenderForResult(sender, REQUEST_CODE, null, 0, 0, 0);
                    } catch (Throwable e) {
                        failed(e);
                    }
                })
                .addOnFailureListener(this::failed);
        } catch (Throwable e) {
            failed(e);
        }
    }

    private void failed(Throwable e) {
        FileLog.e(e);
        opening = false;
        if (!destroyed) {
            listener.onScanFailed();
        }
    }

    public void destroy() {
        destroyed = true;
        if (observing) {
            observing = false;
            NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.onActivityResultReceived);
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.onActivityResultReceived || (int) args[0] != REQUEST_CODE || (int) args[1] != Activity.RESULT_OK) {
            return;
        }
        final GmsDocumentScanningResult result = GmsDocumentScanningResult.fromActivityResultIntent((Intent) args[2]);
        if (result == null || result.getPdf() == null) {
            failed(new IllegalStateException("no scanned pdf"));
            return;
        }
        final Uri uri = result.getPdf().getUri();
        Utilities.globalQueue.postRunnable(() -> {
            final File file = copy(uri);
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) {
                    return;
                }
                if (file != null) {
                    listener.onScanned(file);
                } else {
                    listener.onScanFailed();
                }
            });
        });
    }

    /** The scanner's own file goes away with its next scan: the copy stays until it has been sent. */
    private static File copy(Uri uri) {
        final String when = new SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(new Date());
        final File file = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), LocaleController.formatString(R.string.YkScanFile, when) + ".pdf");
        try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(file)) {
            final byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        } catch (Throwable e) {
            FileLog.e(e);
            file.delete();
            return null;
        }
        return file.length() > 0 ? file : null;
    }
}
