package org.telegram.utils.recorder.round;

import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * YK Chat: draws the sprites of {@link RoundVideoReactionScene} over the square picture of the current target. What is not
 * in front of the person is hidden where the person is, by the mask of the segmentation: so it comes out from behind.
 * All calls on the GL thread; the mask is handed over with {@link #setMask}.
 */
final class RoundVideoReactionRenderer implements RoundVideoReactionScene.Sink {

    private static final int MAX_SPRITES = 260;
    /** x, y, u, v, r, g, b, a, mask */
    private static final int FLOATS = 9;
    private static final int VERTICES = 6;

    private static final String VERTEX =
            "attribute vec2 aPosition;\n" +
            "attribute vec2 aTextureCoord;\n" +
            "attribute vec4 aColor;\n" +
            "attribute float aMask;\n" +
            "varying vec2 vTexture;\n" +
            "varying vec2 vPerson;\n" +
            "varying vec4 vColor;\n" +
            "varying float vMask;\n" +
            "void main() {\n" +
            "    gl_Position = vec4(aPosition, 0.0, 1.0);\n" +
            "    vTexture = aTextureCoord;\n" +
            "    vPerson = vec2(aPosition.x * 0.5 + 0.5, 0.5 - aPosition.y * 0.5);\n" +
            "    vColor = aColor;\n" +
            "    vMask = aMask;\n" +
            "}\n";

    private static final String FRAGMENT =
            "precision mediump float;\n" +
            "varying vec2 vTexture;\n" +
            "varying vec2 vPerson;\n" +
            "varying vec4 vColor;\n" +
            "varying float vMask;\n" +
            "uniform sampler2D uAtlas;\n" +
            "uniform sampler2D uPerson;\n" +
            "void main() {\n" +
            "    vec4 color = texture2D(uAtlas, vTexture);\n" + // premultiplied
            "    color *= vec4(vColor.rgb * vColor.a, vColor.a);\n" +
            "    float person = smoothstep(0.3, 0.7, texture2D(uPerson, vPerson).r);\n" +
            "    gl_FragColor = color * (1.0 - person * vMask);\n" +
            "}\n";

    private final int program;
    private final int atlasHandle;
    private final int personHandle;
    private final int colorHandle;
    private final int maskHandle;
    private final int[] textures = new int[2];
    private final int[] buffers = new int[1];
    private final FloatBuffer solid = allocate();
    private final FloatBuffer light = allocate();
    private final float[] corner = new float[2];
    private int maskSize;
    private boolean hasMask;

    RoundVideoReactionRenderer() {
        final int vertex = RoundVideoOverlayRenderer.createShader(GLES20.GL_VERTEX_SHADER, VERTEX);
        final int fragment = RoundVideoOverlayRenderer.createShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT);
        program = RoundVideoOverlayRenderer.createProgram(vertex, fragment);
        atlasHandle = GLES20.glGetUniformLocation(program, "uAtlas");
        personHandle = GLES20.glGetUniformLocation(program, "uPerson");
        colorHandle = GLES20.glGetAttribLocation(program, "aColor");
        maskHandle = GLES20.glGetAttribLocation(program, "aMask");

        GLES20.glGenTextures(2, textures, 0);
        final Bitmap atlas = RoundVideoReactionArt.create();
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
        configureTexture(GLES20.GL_LINEAR_MIPMAP_LINEAR);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, atlas, 0);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        atlas.recycle();
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1]);
        configureTexture(GLES20.GL_LINEAR);
        GLES20.glGenBuffers(1, buffers, 0);
    }

    private static FloatBuffer allocate() {
        return ByteBuffer.allocateDirect(MAX_SPRITES * VERTICES * FLOATS * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static void configureTexture(int minFilter) {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, minFilter);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    /** @param person size x size bytes, 255 where the person is, the top row first; null when nobody is known to be there */
    void setMask(@Nullable ByteBuffer person, int size) {
        hasMask = person != null;
        if (person == null) {
            return;
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1]);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        person.position(0);
        if (maskSize == size) {
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, size, size, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, person);
        } else {
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, size, size, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, person);
            maskSize = size;
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Over the picture of {@code size} x {@code size} at GL's origin of the bound target. */
    void draw(int reaction, float time, int size) {
        solid.clear();
        light.clear();
        RoundVideoReactionScene.draw(reaction, time, this);
        final int solidCount = solid.position() / FLOATS;
        final int lightCount = light.position() / FLOATS;
        if (solidCount + lightCount == 0) {
            return;
        }
        GLES20.glViewport(0, 0, size, size);
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[1]);
        GLES20.glUniform1i(personHandle, 1);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0]);
        GLES20.glUniform1i(atlasHandle, 0);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glEnableVertexAttribArray(colorHandle);
        GLES20.glEnableVertexAttribArray(maskHandle);
        // what covers goes first: the light is seen over it
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        drawBatch(solid, solidCount);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        drawBatch(light, lightCount);
        // the other renderers set only the attributes 0 and 1 and draw without blending
        GLES20.glDisableVertexAttribArray(colorHandle);
        GLES20.glDisableVertexAttribArray(maskHandle);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawBatch(FloatBuffer batch, int vertices) {
        if (vertices == 0) {
            return;
        }
        batch.flip();
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, batch.limit() * 4, batch, GLES20.GL_STREAM_DRAW);
        final int stride = FLOATS * 4;
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, stride, 0);
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, stride, 2 * 4);
        GLES20.glVertexAttribPointer(colorHandle, 4, GLES20.GL_FLOAT, false, stride, 4 * 4);
        GLES20.glVertexAttribPointer(maskHandle, 1, GLES20.GL_FLOAT, false, stride, 8 * 4);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertices);
    }

    @Override
    public void sprite(int cell, float x, float y, float halfWidth, float halfHeight, float angle, int color, float alpha, boolean lightUp, boolean inFront) {
        final FloatBuffer batch = lightUp ? light : solid;
        if (alpha <= 0.004f || batch.remaining() < VERTICES * FLOATS) {
            return;
        }
        final float cos = (float) Math.cos(angle);
        final float sin = (float) Math.sin(angle);
        final float mask = inFront || !hasMask ? 0 : 1;
        final float a = Math.min(1, alpha);
        final float r = (color >> 16 & 0xFF) / 255f;
        final float g = (color >> 8 & 0xFF) / 255f;
        final float b = (color & 0xFF) / 255f;
        final float column = cell % RoundVideoReactionArt.COLUMNS;
        final float row = cell / RoundVideoReactionArt.COLUMNS;
        for (int i = 0; i < VERTICES; i++) {
            // two triangles: 0 1 2, 2 1 3
            final int c = i == 0 ? 0 : i == 1 || i == 4 ? 1 : i == 5 ? 3 : 2;
            final float sx = (c & 1) == 0 ? -1 : 1;
            final float sy = (c & 2) == 0 ? 1 : -1;
            corner[0] = sx * halfWidth;
            corner[1] = sy * halfHeight;
            batch.put(x + corner[0] * cos - corner[1] * sin);
            batch.put(y + corner[0] * sin + corner[1] * cos);
            // a hair inside the cell, the neighbours must not bleed in through the smaller mip levels
            batch.put((column + 0.5f + sx * 0.49f) / RoundVideoReactionArt.COLUMNS);
            batch.put((row + 0.5f - sy * 0.49f) / RoundVideoReactionArt.ROWS);
            batch.put(r).put(g).put(b).put(a).put(mask);
        }
    }

    void release() {
        GLES20.glDeleteProgram(program);
        GLES20.glDeleteTextures(2, textures, 0);
        GLES20.glDeleteBuffers(1, buffers, 0);
    }
}
