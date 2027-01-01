package org.telegram.messenger;

import org.telegram.tlgen.*;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.provider.MediaStore;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.annotation.UiThread;
import androidx.annotation.WorkerThread;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.voip.AnimatedFileInfo;
import org.telegram.ui.Components.AnimatedFileNative;
import org.telegram.utils.settings.SharedSettings;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns videos from the gallery into round video messages: the middle square of the picture (or of the part
 * chosen with the crop tool) and at most a minute of it, like the ones recorded in the chat.
 */
public final class YkRoundVideo {

    private static final long MAX_DURATION_US = 60_000_000L;
    private static final int AUDIO_BITRATE = 64_000;

    private YkRoundVideo() {
    }

    /** A video picked in the gallery, with the edits made to it, if any. */
    public static class Source {
        public final String path;
        @Nullable
        public final VideoEditedInfo edits;
        public final int ttl;

        public Source(String path, @Nullable VideoEditedInfo edits, int ttl) {
            this.path = path;
            this.edits = edits;
            this.ttl = ttl;
        }
    }

    public interface Listener {
        /** Called on the UI thread for every video, in the order they were given. */
        void onReady(TLRPC.TL_document document, VideoEditedInfo video, String outputPath, int ttl);

        void onFailed();
    }

    public static boolean canSendTo(@Nullable ChatActivity chatActivity) {
        if (chatActivity == null || chatActivity.getChatMode() != ChatActivity.MODE_DEFAULT) {
            return false;
        }
        final TLGen_Chat chat = chatActivity.getCurrentChat();
        if (chat != null) {
            return ChatObject.canSendRoundVideo(chat);
        }
        final TLGen_UserFull user = chatActivity.getCurrentUserInfo();
        return user == null || !user.voice_messages_forbidden;
    }

    /** Whether every chosen item is a video. */
    public static boolean areVideos(@Nullable Iterable<?> items) {
        boolean found = false;
        if (items != null) {
            for (Object item : items) {
                if (!(item instanceof MediaController.PhotoEntry)) {
                    return false;
                }
                final MediaController.PhotoEntry entry = (MediaController.PhotoEntry) item;
                if (!entry.isVideo || TextUtils.isEmpty(entry.path) || entry.starsAmount > 0) {
                    return false;
                }
                found = true;
            }
        }
        return found;
    }

    /** What the menu says under "send as a round video". */
    public static String getHint(@Nullable Iterable<?> items) {
        if (items != null) {
            for (Object item : items) {
                if (item instanceof MediaController.PhotoEntry && getDuration((MediaController.PhotoEntry) item) > MAX_DURATION_US) {
                    return LocaleController.getString(R.string.YkRoundVideoHintLong);
                }
            }
        }
        return LocaleController.getString(R.string.YkRoundVideoHint);
    }

    private static long getDuration(MediaController.PhotoEntry entry) {
        final VideoEditedInfo edits = entry.editedInfo;
        if (edits != null && edits.originalDuration > 0) {
            return getEnd(edits) - getStart(edits);
        }
        return entry.duration * 1_000_000L;
    }

    private static long getStart(VideoEditedInfo video) {
        return Math.max(0, video.startTime);
    }

    private static long getEnd(VideoEditedInfo video) {
        return video.endTime > 0 ? video.endTime : video.originalDuration;
    }

    @UiThread
    public static void prepare(AccountInstance account, List<Source> sources, long dialogId, Listener listener) {
        Utilities.globalQueue.postRunnable(() -> {
            for (Source source : sources) {
                prepare(account, source, dialogId, listener);
            }
        });
    }

    @WorkerThread
    private static void prepare(AccountInstance account, Source source, long dialogId, Listener listener) {
        TLRPC.TL_document document = null;
        VideoEditedInfo video = null;
        try {
            video = describe(source);
            if (video != null) {
                document = createDocument(account, source, video, dialogId);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        if (document == null) {
            AndroidUtilities.runOnUIThread(listener::onFailed);
            return;
        }
        final File output = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), Integer.MIN_VALUE + "_" + SharedConfig.getLastLocalId() + ".mp4");
        SharedConfig.saveConfig();

        final TLRPC.TL_document finalDocument = document;
        final VideoEditedInfo finalVideo = video;
        AndroidUtilities.runOnUIThread(() -> listener.onReady(finalDocument, finalVideo, output.getAbsolutePath(), source.ttl));
    }

    /** The conversion to do: null when the video can't be read. */
    @Nullable
    private static VideoEditedInfo describe(Source source) {
        final VideoEditedInfo edits = source.edits;
        final VideoEditedInfo video = new VideoEditedInfo();
        video.originalPath = source.path;
        video.roundVideo = true;

        if (edits != null) {
            video.startTime = edits.startTime;
            video.endTime = edits.endTime;
            video.originalDuration = edits.originalDuration;
            video.originalWidth = edits.originalWidth;
            video.originalHeight = edits.originalHeight;
            video.rotationValue = edits.rotationValue;
            video.framerate = edits.framerate;
            video.muted = edits.muted;
            video.volume = edits.volume;
            video.filterState = edits.filterState;
        } else {
            final int[] params = new int[AnimatedFileInfo.PARAM_NUM_COUNT];
            AnimatedFileNative.getVideoInfo(source.path, params, 0);
            if (params[AnimatedFileInfo.PARAM_NUM_SUPPORTED_VIDEO_CODEC] == 0) {
                return null;
            }
            video.originalDuration = params[AnimatedFileInfo.PARAM_NUM_DURATION] * 1000L;
            video.originalWidth = params[AnimatedFileInfo.PARAM_NUM_WIDTH];
            video.originalHeight = params[AnimatedFileInfo.PARAM_NUM_HEIGHT];
            video.rotationValue = params[AnimatedFileInfo.PARAM_NUM_ROTATION];
            video.framerate = params[AnimatedFileInfo.PARAM_NUM_FRAMERATE];
        }
        if (video.originalWidth <= 0 || video.originalHeight <= 0 || video.originalDuration <= 0) {
            return null;
        }

        final long start = getStart(video);
        final long end = Math.min(getEnd(video), start + MAX_DURATION_US);
        video.startTime = start > 0 ? start : -1;
        video.endTime = end < video.originalDuration ? end : -1;
        video.estimatedDuration = (end - start) / 1000;
        video.framerate = video.framerate > 0 ? Math.min(video.framerate, SharedSettings.roundVideoFrameRate.get().getValue()) : 30;
        video.originalBitrate = MediaController.getVideoBitrate(source.path);
        video.bitrate = SharedSettings.roundVideoVideoBitrate.get();
        video.estimatedSize = Math.max(1, (long) (video.estimatedDuration / 1000.0 * (video.bitrate + AUDIO_BITRATE) / 8));

        cropToSquare(video, edits);
        return video;
    }

    /** Keeps the middle square of what the edited video shows, scaled to the size of a round message. */
    private static void cropToSquare(VideoEditedInfo video, @Nullable VideoEditedInfo edits) {
        final boolean rotated = video.rotationValue == 90 || video.rotationValue == 270;
        final int width = rotated ? video.originalHeight : video.originalWidth;
        final int height = rotated ? video.originalWidth : video.originalHeight;

        final MediaController.CropState crop = edits != null && edits.cropState != null ? edits.cropState.clone() : new MediaController.CropState();
        crop.useMatrix = null;
        final float shownWidth = width * crop.cropPw;
        final float shownHeight = height * crop.cropPh;
        final float side = Math.min(shownWidth, shownHeight);

        final int size = SharedSettings.roundVideoOutputResolution.get().getSize();
        final int scaledWidth = Math.max(size, Math.round(width * size / side));
        final int scaledHeight = Math.max(size, Math.round(height * size / side));
        // The renderer cuts the fraction off: the small addition keeps the result exactly "size" pixels wide
        crop.cropPw = (size + 0.4f) / scaledWidth;
        crop.cropPh = (size + 0.4f) / scaledHeight;
        crop.transformWidth = crop.transformHeight = size;
        video.cropState = crop;
        video.resultWidth = rotated ? scaledHeight : scaledWidth;
        video.resultHeight = rotated ? scaledWidth : scaledHeight;

        if (edits != null) {
            final float keptX = side / shownWidth;
            final float keptY = side / shownHeight;
            video.paintPath = cropPaint(edits.paintPath, keptX, keptY);
            if (edits.mediaEntities != null && !edits.mediaEntities.isEmpty()) {
                video.mediaEntities = new ArrayList<>(edits.mediaEntities.size());
                for (VideoEditedInfo.MediaEntity entity : edits.mediaEntities) {
                    final VideoEditedInfo.MediaEntity copy = entity.copy();
                    copy.x = (copy.x - (1f - keptX) / 2f) / keptX;
                    copy.y = (copy.y - (1f - keptY) / 2f) / keptY;
                    copy.width /= keptX;
                    copy.height /= keptY;
                    video.mediaEntities.add(copy);
                }
            }
        }
    }

    /** Drawings are kept as a picture as big as the shown part of the video, so it has to lose the same edges. */
    @Nullable
    private static String cropPaint(@Nullable String path, float keptX, float keptY) {
        if (path == null || keptX > 0.999f && keptY > 0.999f) {
            return path;
        }
        final Bitmap paint = BitmapFactory.decodeFile(path);
        if (paint == null) {
            return null;
        }
        final int width = Math.max(1, Math.round(paint.getWidth() * keptX));
        final int height = Math.max(1, Math.round(paint.getHeight() * keptY));
        final Bitmap cropped = Bitmap.createBitmap(paint, (paint.getWidth() - width) / 2, (paint.getHeight() - height) / 2, width, height);
        final File file = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), Integer.MIN_VALUE + "_" + SharedConfig.getLastLocalId() + ".png");
        SharedConfig.saveConfig();
        try (FileOutputStream stream = new FileOutputStream(file)) {
            cropped.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
        return file.getAbsolutePath();
    }

    private static TLRPC.TL_document createDocument(AccountInstance account, Source source, VideoEditedInfo video, long dialogId) {
        final boolean isEncrypted = DialogObject.isEncryptedDialog(dialogId);
        final TLRPC.TL_document document = new TLRPC.TL_document();
        document.file_reference = new byte[0];
        document.mime_type = "video/mp4";
        document.size = video.estimatedSize;

        final Bitmap thumb = createThumb(source, video);
        if (thumb != null) {
            final int side = isEncrypted || source.ttl != 0 ? 90 : 320;
            final TLRPC.PhotoSize size = ImageLoader.scaleAndSaveImage(thumb, side, side, side > 90 ? 80 : 55, isEncrypted);
            if (size != null) {
                document.thumbs.add(size);
                document.flags |= 1;
                putBlurredThumb(thumb, size, isEncrypted);
            }
        }
        account.getUserConfig().saveConfig(false);

        final TLRPC.TL_documentAttributeVideo attribute;
        if (isEncrypted) {
            attribute = new TLRPC.TL_documentAttributeVideo_layer159();
        } else {
            attribute = new TLRPC.TL_documentAttributeVideo();
            attribute.supports_streaming = true;
        }
        attribute.round_message = true;
        attribute.duration = video.estimatedDuration / 1000.0;
        attribute.w = video.cropState.transformWidth;
        attribute.h = video.cropState.transformHeight;
        document.attributes.add(attribute);
        return document;
    }

    /** The first frame with the same edges cut off as in the video itself. */
    @Nullable
    private static Bitmap createThumb(Source source, VideoEditedInfo video) {
        Bitmap frame = SendMessagesHelper.createVideoThumbnailAtTime(source.path, getStart(video));
        if (frame == null) {
            frame = SendMessagesHelper.createVideoThumbnail(source.path, MediaStore.Video.Thumbnails.MINI_KIND);
        }
        if (frame == null) {
            return null;
        }
        final MediaController.CropState crop = video.cropState;
        final boolean turned = crop.transformRotation == 90 || crop.transformRotation == 270;
        final float width = turned ? frame.getHeight() : frame.getWidth();
        final float height = turned ? frame.getWidth() : frame.getHeight();
        final int size = 320;
        final float scale = size / (width * crop.cropPw);

        final Matrix matrix = new Matrix();
        matrix.postTranslate(-frame.getWidth() / 2f, -frame.getHeight() / 2f);
        if (crop.mirrored) {
            matrix.postScale(-1, 1);
        }
        matrix.postRotate(crop.transformRotation + crop.cropRotate);
        matrix.postTranslate(crop.cropPx * width, crop.cropPy * height);
        matrix.postScale(crop.cropScale * scale, crop.cropScale * scale);
        matrix.postTranslate(size / 2f, size / 2f);

        final Bitmap thumb = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        new Canvas(thumb).drawBitmap(frame, matrix, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return thumb;
    }

    /** Message cells look for this blurred picture in the cache until the video itself can be shown. */
    private static void putBlurredThumb(Bitmap thumb, TLRPC.PhotoSize size, boolean isEncrypted) {
        final Bitmap blurred;
        if (isEncrypted) {
            blurred = Bitmap.createScaledBitmap(thumb, 90, 90, true);
            Utilities.blurBitmap(blurred, 7);
            Utilities.blurBitmap(blurred, 7);
            Utilities.blurBitmap(blurred, 7);
        } else {
            blurred = thumb;
            Utilities.blurBitmap(blurred, 3);
        }
        final int side = (int) (AndroidUtilities.roundMessageSize / AndroidUtilities.density);
        final String key = size.location.volume_id + "_" + size.location.local_id + "@" + side + "_" + side + (isEncrypted ? "_b2" : "_b");
        AndroidUtilities.runOnUIThread(() -> ImageLoader.getInstance().putImageToCache(new BitmapDrawable(ApplicationLoader.applicationContext.getResources(), blurred), key, false));
    }
}
