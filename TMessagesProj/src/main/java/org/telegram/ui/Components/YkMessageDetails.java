package org.telegram.ui.Components;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.YkEditHistory;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.Date;

/** The "Details" dialog of a message: its ids, exact times and file information. */
public final class YkMessageDetails {

    private YkMessageDetails() {
    }

    public static void show(BaseFragment fragment, MessageObject message, Theme.ResourcesProvider resourcesProvider) {
        final Context context = fragment.getParentActivity();
        if (context == null || message == null || message.messageOwner == null) {
            return;
        }
        final String text = build(message);
        fragment.showDialog(new AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(R.string.YkMessageDetails))
            .setMessage(text)
            .setPositiveButton(getString(R.string.YkCopyAll), (dialog, which) -> copy(fragment, text))
            .setNeutralButton(getString(R.string.YkCopyId), (dialog, which) -> copy(fragment, String.valueOf(message.getId())))
            .setNegativeButton(getString(R.string.Close), null)
            .create());
    }

    /** The earlier texts of an edited message. */
    public static void showEdits(BaseFragment fragment, long dialogId, ArrayList<Integer> ids, Theme.ResourcesProvider resourcesProvider) {
        YkEditHistory.load(fragment.getCurrentAccount(), dialogId, ids, versions -> {
            final Context context = fragment.getParentActivity();
            if (context == null) {
                return;
            }
            final StringBuilder sb = new StringBuilder();
            for (YkEditHistory.Version version : versions) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append(date(version.date)).append('\n').append(version.text);
            }
            final AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider)
                .setTitle(getString(R.string.YkEditHistory))
                .setMessage(versions.isEmpty() ? getString(R.string.YkEditHistoryEmpty) : sb)
                .setNegativeButton(getString(R.string.Close), null);
            if (!versions.isEmpty()) {
                builder.setPositiveButton(getString(R.string.YkCopyAll), (dialog, which) -> copy(fragment, sb.toString()));
            }
            fragment.showDialog(builder.create());
        });
    }

    private static void copy(BaseFragment fragment, String text) {
        if (AndroidUtilities.addToClipboard(text) && BulletinFactory.canShowBulletin(fragment)) {
            BulletinFactory.of(fragment).createCopyBulletin(getString(R.string.TextCopied)).show();
        }
    }

    private static String build(MessageObject message) {
        final TLRPC.Message owner = message.messageOwner;
        final StringBuilder sb = new StringBuilder();
        add(sb, R.string.YkDetailMessageId, String.valueOf(message.getId()));
        add(sb, R.string.YkDetailChatId, String.valueOf(message.getDialogId()));
        if (message.getSenderId() != message.getDialogId()) {
            add(sb, R.string.YkDetailSenderId, String.valueOf(message.getSenderId()));
        }
        add(sb, R.string.YkDetailDate, date(owner.date));
        if (owner.edit_date != 0 && !owner.edit_hide) {
            add(sb, R.string.YkDetailEdited, date(owner.edit_date));
        }
        if (owner.fwd_from != null && owner.fwd_from.date != 0) {
            add(sb, R.string.YkDetailForwarded, date(owner.fwd_from.date));
        }
        if (owner.views > 0) {
            add(sb, R.string.YkDetailViews, String.valueOf(owner.views));
        }
        if (owner.forwards > 0) {
            add(sb, R.string.YkDetailForwards, String.valueOf(owner.forwards));
        }

        final TLRPC.Document document = message.getDocument();
        final TLRPC.MessageMedia media = MessageObject.getMedia(owner);
        if (document != null) {
            final String name = FileLoader.getDocumentFileName(document);
            if (!TextUtils.isEmpty(name)) {
                add(sb, R.string.YkDetailFileName, name);
            }
            add(sb, R.string.YkDetailFileSize, AndroidUtilities.formatFileSize(document.size));
            if (!TextUtils.isEmpty(document.mime_type)) {
                add(sb, R.string.YkDetailMime, document.mime_type);
            }
            for (TLRPC.DocumentAttribute attribute : document.attributes) {
                if (attribute.w > 0 && attribute.h > 0) {
                    add(sb, R.string.YkDetailResolution, attribute.w + "×" + attribute.h);
                    break;
                }
            }
            addDc(sb, document.dc_id);
        } else if (media != null && media.photo != null) {
            final TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, AndroidUtilities.getPhotoSize());
            if (size != null) {
                add(sb, R.string.YkDetailFileSize, AndroidUtilities.formatFileSize(size.size));
                add(sb, R.string.YkDetailResolution, size.w + "×" + size.h);
            }
            addDc(sb, media.photo.dc_id);
        }
        return sb.toString();
    }

    private static void addDc(StringBuilder sb, int dc) {
        if (dc > 0) {
            add(sb, R.string.YkDetailDc, "DC" + dc);
        }
    }

    private static void add(StringBuilder sb, int title, String value) {
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(getString(title)).append(": ").append(value);
    }

    private static String date(int seconds) {
        final Date date = new Date(seconds * 1000L);
        final LocaleController locale = LocaleController.getInstance();
        return LocaleController.formatString(R.string.formatDateAtTime, locale.getFormatterYear().format(date), locale.getFormatterDayWithSeconds().format(date));
    }
}
