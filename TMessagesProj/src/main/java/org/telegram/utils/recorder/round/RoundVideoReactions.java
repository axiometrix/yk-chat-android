package org.telegram.utils.recorder.round;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.framework.image.ByteBufferExtractor;
import com.google.mediapipe.framework.image.MPImage;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizerResult;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter;
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenterResult;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * YK Chat: the reactions of iOS in a round video. A sign of the hands lets hearts, balloons, fireworks and the like come out
 * from behind the person, on the screen and in the file. Small copies of the picture go to a thread of their own, which
 * looks for the sign and, while something is shown, for the person; nothing leaves the phone. Every call comes from the GL
 * thread, and a failure only ends the reactions, never the recording.
 */
@RequiresApi(Build.VERSION_CODES.N)
final class RoundVideoReactions {

    /** What both models work with. */
    private static final int SIZE = 256;
    private static final long LOOK_INTERVAL_MS = 200;
    /** A slow phone looks less often: the thread rests for this many times as long as a look took. */
    private static final float REST = 1.5f;
    /** How long a sign is held before something comes of it. */
    private static final long HOLD_MS = 650;
    private static final long HOLD_TWO_HANDED_MS = 350;
    /** A sign that was not seen for a moment is still the same one. */
    private static final long LOST_MS = 500;
    /** Without the outline of the person everything would come out in front of them: it is waited for, but not for ever. */
    private static final long MASK_TIMEOUT_MS = 900;

    private static final int NONE = RoundVideoHandSigns.NONE;

    private final Context context;
    private final RoundVideoDiagnostics diagnostics;
    private final HandlerThread thread;
    private final Handler handler;
    private RoundVideoReactionRenderer renderer;

    // the copy of the picture: GL thread
    private int copyTexture, copyFrameBuffer, copyPixels;
    private boolean copyPending;
    private boolean failed;

    /** The thread has a picture to look at. */
    private volatile boolean busy;
    private volatile boolean broken;
    private volatile long nextLookMs;
    private final ByteBuffer pixels = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder());

    /** Set by the thread, started by the GL thread once the person is known. */
    private volatile int asked = NONE;
    private volatile long askedMs;
    private volatile int shown = NONE;
    private volatile long shownMs;

    private final Object maskLock = new Object();
    private final ByteBuffer readyMask = ByteBuffer.allocateDirect(SIZE * SIZE);
    private boolean maskReady;
    private boolean maskKnown;

    // the thread's own
    private GestureRecognizer hands;
    private ImageSegmenter person;
    private Bitmap bitmap;
    private final float[] smoothMask = new float[SIZE * SIZE];
    private boolean smoothMaskValid;
    private long lastHandsMs;
    private int heldSign = NONE;
    private long heldSinceMs, heldSeenMs;
    private int heldLooks;
    /** The sign that has just been answered: it has to go before it is answered again. */
    private int answered = NONE;
    private long answeredSeenMs;

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && Build.SUPPORTED_64_BIT_ABIS.length > 0;
    }

    RoundVideoReactions(@NonNull Context context, @NonNull RoundVideoDiagnostics diagnostics) {
        this.context = context.getApplicationContext();
        this.diagnostics = diagnostics;
        thread = new HandlerThread("YkReactions");
        thread.start();
        handler = new Handler(thread.getLooper());
        busy = true;
        handler.post(this::load);
    }

    /** The programs and the pictures, before the first of them is needed. */
    void prepare() {
        if (failed || renderer != null) {
            return;
        }
        try {
            renderer = new RoundVideoReactionRenderer();
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /**
     * The camera's picture of {@code size} x {@code size} is at GL's origin of the encoder's frame and nothing is drawn
     * over it yet.
     */
    void onPicture(int size) {
        if (failed) {
            return;
        }
        if (broken) {
            fail(null);
            return;
        }
        try {
            if (copyPending) {
                takeCopy();
            } else if (!busy && SystemClock.elapsedRealtime() >= nextLookMs) {
                requestCopy(size);
            }
            update();
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /** What is shown at the moment, over the same picture in the bound target. */
    void draw(int size) {
        final int reaction = shown;
        if (failed || reaction == NONE || renderer == null) {
            return;
        }
        try {
            renderer.draw(reaction, (SystemClock.elapsedRealtime() - shownMs) / 1000f, size);
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    private void update() {
        final long now = SystemClock.elapsedRealtime();
        if (shown != NONE && now - shownMs >= RoundVideoReactionScene.duration(shown) * 1000) {
            shown = NONE;
            synchronized (maskLock) {
                maskReady = maskKnown = false;
            }
        }
        if (renderer == null) {
            return;
        }
        if (shown != NONE || asked != NONE) {
            synchronized (maskLock) {
                if (maskReady) {
                    renderer.setMask(readyMask, SIZE);
                    maskReady = false;
                    maskKnown = true;
                }
            }
        }
        if (shown == NONE && asked != NONE && (maskKnown || now - askedMs > MASK_TIMEOUT_MS)) {
            if (!maskKnown) {
                renderer.setMask(null, 0);
            }
            shownMs = now;
            shown = asked;
            asked = NONE;
            diagnostics.log("reaction shown: " + shown + ", person=" + maskKnown + ", waitMs=" + (now - askedMs));
        }
    }

    private void requestCopy(int size) {
        if (copyFrameBuffer == 0) {
            createCopyTarget();
        }
        final boolean scissor = GLES20.glIsEnabled(GLES20.GL_SCISSOR_TEST);
        if (scissor) GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0);
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, copyFrameBuffer);
        // turned over: the first row read is the top of the picture
        GLES30.glBlitFramebuffer(0, 0, size, size, 0, SIZE, SIZE, 0, GLES20.GL_COLOR_BUFFER_BIT, GLES20.GL_LINEAR);
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, copyFrameBuffer);
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, copyPixels);
        GLES30.glReadPixels(0, 0, SIZE, SIZE, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0);
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        if (scissor) GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
        copyPending = true;
    }

    /** With the next frame, when the copy is there without waiting for it. */
    private void takeCopy() {
        copyPending = false;
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, copyPixels);
        final ByteBuffer mapped = (ByteBuffer) GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, SIZE * SIZE * 4, GLES30.GL_MAP_READ_BIT);
        if (mapped != null) {
            pixels.clear();
            pixels.put(mapped);
            pixels.flip();
            GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER);
        }
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        if (mapped == null) {
            throw new IllegalStateException("The picture could not be read back: 0x" + Integer.toHexString(GLES20.glGetError()));
        }
        busy = true;
        handler.post(this::look);
    }

    private void createCopyTarget() {
        final String version = GLES20.glGetString(GLES20.GL_VERSION);
        if (version == null || !version.startsWith("OpenGL ES 3")) {
            throw new IllegalStateException("No OpenGL ES 3: " + version);
        }
        final int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        copyTexture = id[0];
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, copyTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, SIZE, SIZE, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        GLES20.glGenFramebuffers(1, id, 0);
        copyFrameBuffer = id[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, copyFrameBuffer);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, copyTexture, 0);
        final int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glGenBuffers(1, id, 0);
        copyPixels = id[0];
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, copyPixels);
        GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, SIZE * SIZE * 4, null, GLES30.GL_STREAM_READ);
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0);
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Incomplete framebuffer: 0x" + Integer.toHexString(status));
        }
    }

    private void fail(@Nullable RuntimeException error) {
        if (error != null) {
            diagnostics.log("reactions ended: " + error);
        }
        failed = true;
        shown = asked = NONE;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glDisable(GLES20.GL_BLEND);
        while (GLES20.glGetError() != GLES20.GL_NO_ERROR) {
            // left for nobody else to find
        }
    }

    void release() {
        failed = true;
        handler.removeCallbacksAndMessages(null);
        handler.post(this::unload);
        thread.quitSafely();
        if (renderer != null) {
            renderer.release();
            renderer = null;
        }
        final int[] id = new int[1];
        if (copyPixels != 0) {
            id[0] = copyPixels;
            GLES20.glDeleteBuffers(1, id, 0);
            copyPixels = 0;
        }
        if (copyFrameBuffer != 0) {
            id[0] = copyFrameBuffer;
            GLES20.glDeleteFramebuffers(1, id, 0);
            copyFrameBuffer = 0;
        }
        if (copyTexture != 0) {
            id[0] = copyTexture;
            GLES20.glDeleteTextures(1, id, 0);
            copyTexture = 0;
        }
    }

    // from here on: the thread

    private void load() {
        try {
            final long started = SystemClock.elapsedRealtime();
            bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            hands = GestureRecognizer.createFromOptions(context, GestureRecognizer.GestureRecognizerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("yk/hands.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumHands(2)
                .build());
            person = ImageSegmenter.createFromOptions(context, ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("yk/person.tflite").build())
                .setRunningMode(RunningMode.IMAGE)
                .setOutputConfidenceMasks(true)
                .setOutputCategoryMask(false)
                .build());
            diagnostics.log("reactions ready: loadMs=" + (SystemClock.elapsedRealtime() - started));
            busy = false;
        } catch (Throwable e) {
            // also a phone whose processor the library was not built for
            breakDown(e);
        }
    }

    private void look() {
        final long started = SystemClock.elapsedRealtime();
        try {
            pixels.position(0);
            bitmap.copyPixelsFromBuffer(pixels);
            final boolean showing = shown != NONE || asked != NONE;
            if (!showing || started - lastHandsMs >= LOST_MS / 2) {
                lookForSign(started);
            }
            if (showing || asked != NONE) {
                lookForPerson();
            } else {
                smoothMaskValid = false;
            }
            final long spent = SystemClock.elapsedRealtime() - started;
            // the outline follows the person as fast as it can, the hands may wait
            nextLookMs = started + (shown != NONE || asked != NONE ? spent : Math.max(LOOK_INTERVAL_MS, (long) (spent * (1 + REST))));
            busy = false;
        } catch (Throwable e) {
            breakDown(e);
        }
    }

    private void lookForSign(long now) {
        // the times have to grow
        lastHandsMs = Math.max(now, lastHandsMs + 1);
        final GestureRecognizerResult result;
        try (MPImage image = new BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888, false)).build()) {
            result = hands.recognizeForVideo(image, lastHandsMs);
        }
        final List<List<NormalizedLandmark>> found = result.landmarks();
        final float[][] points = new float[found.size()][];
        final String[] names = new String[found.size()];
        for (int i = 0; i < points.length; i++) {
            final List<NormalizedLandmark> hand = found.get(i);
            points[i] = new float[hand.size() * 2];
            for (int j = 0; j < hand.size(); j++) {
                points[i][j * 2] = hand.get(j).x();
                points[i][j * 2 + 1] = hand.get(j).y();
            }
            names[i] = i < result.gestures().size() && !result.gestures().get(i).isEmpty() ? result.gestures().get(i).get(0).categoryName() : "";
        }
        onSign(RoundVideoHandSigns.find(points, names), now);
    }

    private void onSign(int sign, long now) {
        if (answered != NONE) {
            if (sign != NONE) {
                answeredSeenMs = now;
            }
            // the hands go down before the next sign: else the end of one is the beginning of another
            if (now - answeredSeenMs < LOST_MS || shown != NONE || asked != NONE) {
                return;
            }
            answered = NONE;
        }
        if (sign == NONE) {
            if (now - heldSeenMs > LOST_MS) {
                heldSign = NONE;
            }
            return;
        }
        if (sign != heldSign) {
            heldSign = sign;
            heldSinceMs = now;
            heldLooks = 0;
        }
        heldSeenMs = now;
        heldLooks++;
        if (heldLooks >= 2 && now - heldSinceMs >= (RoundVideoHandSigns.isTwoHanded(sign) ? HOLD_TWO_HANDED_MS : HOLD_MS)) {
            heldSign = NONE;
            answered = sign;
            answeredSeenMs = now;
            askedMs = SystemClock.elapsedRealtime();
            asked = sign;
        }
    }

    private void lookForPerson() {
        final ImageSegmenterResult result;
        try (MPImage image = new BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888, false)).build()) {
            result = person.segment(image);
        }
        final List<MPImage> masks = result.confidenceMasks().orElse(null);
        if (masks == null || masks.isEmpty()) {
            return;
        }
        final MPImage mask = masks.get(0);
        if (mask.getWidth() != SIZE || mask.getHeight() != SIZE) {
            throw new IllegalStateException("An outline of " + mask.getWidth() + "x" + mask.getHeight());
        }
        final FloatBuffer values = ByteBufferExtractor.extract(mask).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (int i = 0; i < smoothMask.length; i++) {
            // a little of the one before, or the edge flickers
            smoothMask[i] = smoothMaskValid ? smoothMask[i] * 0.35f + values.get(i) * 0.65f : values.get(i);
        }
        smoothMaskValid = true;
        synchronized (maskLock) {
            for (int i = 0; i < smoothMask.length; i++) {
                readyMask.put(i, (byte) (int) (Math.max(0, Math.min(1, smoothMask[i])) * 255));
            }
            maskReady = true;
        }
        for (MPImage image : masks) {
            image.close();
        }
    }

    private void breakDown(Throwable error) {
        diagnostics.log("reactions broke down: " + error);
        broken = true;
    }

    private void unload() {
        try {
            if (hands != null) {
                hands.close();
            }
            if (person != null) {
                person.close();
            }
        } catch (Throwable e) {
            diagnostics.log("reactions not closed: " + e);
        }
        hands = null;
        person = null;
    }
}
