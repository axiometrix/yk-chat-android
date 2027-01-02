package org.telegram.utils.recorder.round;

/**
 * YK Chat: what comes out at a reaction, as sprites for the moment {@code time}. Nothing is kept between two moments, so
 * the screen and the file, which are drawn at different times, show the same thing. x and y go from -1 to 1, y up.
 */
final class RoundVideoReactionScene {

    interface Sink {
        /**
         * @param cell     the picture of the sprite, see RoundVideoReactionArt
         * @param angle    counterclockwise, in radians
         * @param color    0xRRGGBB, the picture is multiplied by it
         * @param light    adds to what is under it instead of covering it
         * @param inFront  not hidden behind the person
         */
        void sprite(int cell, float x, float y, float halfWidth, float halfHeight, float angle, int color, float alpha, boolean light, boolean inFront);
    }

    static final int CELL_HEART = 0;
    static final int CELL_BALLOON = 1;
    static final int CELL_BALLOON_SHINE = 2;
    static final int CELL_THUMB = 3;
    static final int CELL_BUBBLE = 4;
    static final int CELL_GLOW = 5;
    static final int CELL_BAR = 6;
    static final int CELL_CLOUD = 7;
    static final int CELL_PAPER = 8;

    private static final float PI = (float) Math.PI;
    private static final int WHITE = 0xFFFFFF;
    private static final int[] BALLOONS = {0xFF3B30, 0xFF9500, 0xFFCC00, 0x34C759, 0x32ADE6, 0x5E5CE6, 0xFF2D92};
    private static final int[] PAPERS = {0xFF453A, 0xFFD60A, 0x30D158, 0x64D2FF, 0xBF5AF2, 0xFF9F0A, 0xFF6FB5};
    private static final int[] SPARKS = {0xFFD27A, 0xFF6B8A, 0x8FD0FF, 0xB8FF9E, 0xE2A5FF, 0xFFF3C4};
    private static final int[] BEAMS = {0x2BFF6A, 0x35B6FF, 0xFF3DD2, 0x2BFF6A, 0xFFE03D, 0x35B6FF};

    private RoundVideoReactionScene() {
    }

    /** In seconds. */
    static float duration(int reaction) {
        switch (reaction) {
            case RoundVideoHandSigns.THUMB_UP:
            case RoundVideoHandSigns.THUMB_DOWN:
                return 3f;
            case RoundVideoHandSigns.RAIN:
            case RoundVideoHandSigns.LASERS:
                return 5f;
            case RoundVideoHandSigns.FIREWORKS:
                return 5.4f;
            default:
                return 5.2f;
        }
    }

    static void draw(int reaction, float time, Sink sink) {
        final float duration = duration(reaction);
        if (time < 0 || time >= duration) {
            return;
        }
        switch (reaction) {
            case RoundVideoHandSigns.HEARTS:
                hearts(time, sink);
                break;
            case RoundVideoHandSigns.THUMB_UP:
                thumb(time, duration, true, sink);
                break;
            case RoundVideoHandSigns.THUMB_DOWN:
                thumb(time, duration, false, sink);
                break;
            case RoundVideoHandSigns.BALLOONS:
                balloons(time, sink);
                break;
            case RoundVideoHandSigns.FIREWORKS:
                fireworks(time, duration, sink);
                break;
            case RoundVideoHandSigns.RAIN:
                rain(time, duration, sink);
                break;
            case RoundVideoHandSigns.CONFETTI:
                confetti(time, sink);
                break;
            case RoundVideoHandSigns.LASERS:
                lasers(time, duration, sink);
                break;
        }
    }

    private static void hearts(float time, Sink sink) {
        for (int i = 0; i < 38; i++) {
            final float born = i * 0.085f * (0.75f + random(i, 1) * 0.5f);
            final float life = 1.9f + random(i, 2) * 0.9f;
            final float t = (time - born) / life;
            if (t <= 0 || t >= 1) {
                continue;
            }
            final float size = 0.07f + random(i, 3) * random(i, 3) * 0.2f;
            final float rise = t * (1.25f - 0.25f * t);
            final float x = (random(i, 4) * 2 - 1) * 0.85f + (float) Math.sin(time * 2.2f + i * 1.7f) * 0.06f;
            final float y = -1.25f + rise * 2.45f;
            final float scale = size * smooth(t / 0.15f) * (1 + 0.06f * (float) Math.sin(time * 9 + i));
            final float angle = (random(i, 5) - 0.5f) * 0.7f + (float) Math.sin(time * 1.9f + i) * 0.15f;
            sink.sprite(CELL_HEART, x, y, scale, scale, angle, WHITE, smooth((1 - t) / 0.25f), false, i % 7 == 3);
        }
    }

    /** Grows out of the shoulder in its bubble, nods and goes back. In front: a face that fills the circle would hide it. */
    private static void thumb(float time, float duration, boolean up, Sink sink) {
        final float in = spring(time / 0.55f);
        final float out = smooth((time - duration + 0.35f) / 0.35f);
        final float shown = in * (1 - out);
        final float place = smooth(time / 0.4f) * (1 - out);
        final float x = 0.18f + place * 0.32f;
        final float y = -0.05f + place * 0.47f + (float) Math.sin(time * 2.4f) * 0.012f;
        final float size = 0.3f * shown;
        final float nod = (float) Math.sin(Math.max(0, time - 0.45f) * 9f) * 0.2f * (float) Math.exp(-Math.max(0, time - 0.45f) * 1.6f);
        sink.sprite(CELL_GLOW, x, y, size * 1.9f, size * 1.9f, 0, up ? 0x4DA3FF : 0x8E8E93, 0.55f * shown, true, false);
        sink.sprite(CELL_BUBBLE, x, y, size, size, 0, up ? 0x2F8CFF : 0x7B7F87, 1, false, true);
        sink.sprite(CELL_THUMB, x, y, size * 0.66f, size * 0.66f, (up ? 0 : PI) + nod, WHITE, 1, false, true);
    }

    private static void balloons(float time, Sink sink) {
        for (int i = 0; i < 17; i++) {
            final float born = i * 0.14f;
            final float life = 2.3f + random(i, 11) * 0.6f;
            final float t = (time - born) / life;
            if (t <= 0 || t >= 1) {
                continue;
            }
            final boolean inFront = i % 5 == 4;
            final float size = (inFront ? 0.15f : 0.2f) + random(i, 12) * 0.1f;
            // spread over the width, for two in the same place look like one
            final float x = ((i * 0.618f + 0.2f) % 1f * 2 - 1) * 0.85f + (float) Math.sin(time * 1.6f + i * 2.1f) * 0.05f;
            final float y = -1.45f + t * 3.1f;
            final float angle = (float) Math.cos(time * 1.6f + i * 2.1f) * -0.09f;
            sink.sprite(CELL_BALLOON, x, y, size, size * 1.6f, angle, BALLOONS[i % BALLOONS.length], 0.97f, false, inFront);
            sink.sprite(CELL_BALLOON_SHINE, x, y, size, size * 1.6f, angle, WHITE, 0.9f, false, inFront);
        }
    }

    private static void fireworks(float time, float duration, Sink sink) {
        dim(time, duration, 0.5f, sink);
        for (int i = 0; i < 8; i++) {
            final float start = i * 0.52f;
            final float t = time - start;
            if (t <= 0 || t >= 1.75f) {
                continue;
            }
            final float x = ((i * 0.618f + 0.35f) % 1f * 2 - 1) * 0.62f;
            final float y = 0.2f + random(i, 21) * 0.5f;
            final int color = SPARKS[i % SPARKS.length];
            final float flight = 0.38f;
            if (t < flight) {
                final float k = t / flight;
                final float head = -1.1f + (y + 1.1f) * (1 - (1 - k) * (1 - k));
                sink.sprite(CELL_GLOW, x, head - 0.06f, 0.02f, 0.1f, 0, 0xFFE2B0, 0.9f, true, false);
                sink.sprite(CELL_GLOW, x, head, 0.035f, 0.035f, 0, WHITE, 1, true, false);
                continue;
            }
            final float b = (t - flight) / (1.75f - flight);
            final float flash = (1 - smooth(b / 0.22f));
            if (flash > 0) {
                sink.sprite(CELL_GLOW, x, y, 0.6f, 0.6f, 0, color, flash * 0.8f, true, false);
            }
            final float spread = 1 - (float) Math.exp(-b * 4.2f);
            final float fade = smooth((1 - b) / 0.55f);
            for (int j = 0; j < 42; j++) {
                final float angle = j / 42f * 2 * PI + random(i, 22) + random(j, 23) * 0.12f;
                // two rings, as if it were a ball
                final float radius = (j % 2 == 0 ? 0.52f : 0.3f) * (0.88f + random(i * 64 + j, 24) * 0.24f) * spread;
                final float sx = x + (float) Math.cos(angle) * radius;
                final float sy = y + (float) Math.sin(angle) * radius - 0.22f * b * b;
                final float twinkle = b > 0.45f ? 0.55f + 0.45f * (float) Math.sin(time * 34 + j * 2.3f) : 1;
                final float length = 0.022f + 0.05f * (1 - spread);
                sink.sprite(CELL_GLOW, sx, sy, length, 0.02f, angle, j % 3 == 0 ? WHITE : color, fade * twinkle, true, false);
            }
        }
    }

    private static void rain(float time, float duration, Sink sink) {
        dim(time, duration, 0.42f, sink);
        final float shown = envelope(time, duration, 0.5f, 0.6f);
        for (int i = 0; i < 110; i++) {
            final float speed = 1.5f + random(i, 31) * 0.8f;
            final float fall = (time * speed + random(i, 32)) % 1f;
            final float y = 0.75f - fall * 1.95f;
            final float x = (random(i, 33) * 2.3f - 1.15f) - fall * 0.16f;
            sink.sprite(CELL_GLOW, x, y, 0.008f, 0.062f, -0.08f, 0xCFE4FF, 0.85f * shown * smooth(time / 0.9f), false, i % 4 == 0);
        }
        for (int i = 0; i < 5; i++) {
            final float side = i % 2 == 0 ? -1 : 1;
            final float x = -0.78f + i * 0.39f + side * (1 - shown) * 0.9f + (float) Math.sin(time * 0.8f + i) * 0.03f;
            final float y = 0.68f + (i % 2) * 0.13f;
            final float size = 0.36f + random(i, 34) * 0.08f;
            sink.sprite(CELL_CLOUD, x, y, size, size, 0, i % 2 == 0 ? 0xC9D1DC : 0xAEB8C6, shown * 0.97f, false, false);
        }
    }

    private static void confetti(float time, Sink sink) {
        for (int i = 0; i < 170; i++) {
            final float start = random(i, 41) * 1.1f;
            final float t = time - start;
            if (t <= 0 || t > 4f) {
                continue;
            }
            // shot up from both corners behind the person, then floating down
            final float side = i % 2 == 0 ? -1 : 1;
            final float reach = 0.1f + random(i, 42) * 1.7f;
            final float height = 1.25f + random(i, 43) * 1.05f;
            final float drag = 1 - (float) Math.exp(-t * 2.1f);
            final float x = side * (0.95f - reach * drag) + (float) Math.sin(t * 3f + i) * 0.05f * drag;
            final float y = -1.1f + height * drag - 0.36f * t * drag;
            if (y < -1.15f) {
                continue;
            }
            final float turn = (float) Math.cos(t * (5 + random(i, 44) * 6) + i);
            final float size = 0.022f + random(i, 45) * 0.02f;
            final float shade = 0.72f + 0.28f * Math.abs(turn);
            sink.sprite(CELL_PAPER, x, y, size, size * 1.5f * Math.max(0.12f, Math.abs(turn)), t * (random(i, 46) * 6 - 3) + i,
                shade(PAPERS[i % PAPERS.length], shade), smooth((4f - t) / 0.7f) * smooth((5.2f - time) / 0.6f), false, i % 3 == 0);
        }
    }

    private static void lasers(float time, float duration, Sink sink) {
        dim(time, duration, 0.58f, sink);
        final float shown = envelope(time, duration, 0.25f, 0.5f);
        for (int side = -1; side <= 1; side += 2) {
            final float x = side * 0.36f;
            final float y = -0.12f;
            for (int i = 0; i < 9; i++) {
                final float spread = (i - 4) * 0.27f;
                final float sweep = (float) Math.sin(time * 2.1f + i * 0.35f + side) * 0.33f;
                final float angle = PI / 2 - side * 0.1f + (spread + sweep) * side;
                final int color = BEAMS[((int) (time * 1.6f) + i + (side > 0 ? 2 : 0)) % BEAMS.length];
                final float blink = 0.72f + 0.28f * (float) Math.sin(time * 15 + i * 2.4f);
                final float length = 1.4f;
                final float cx = x + (float) Math.cos(angle) * length;
                final float cy = y + (float) Math.sin(angle) * length;
                sink.sprite(CELL_BAR, cx, cy, length, 0.055f, angle, color, 0.55f * shown * blink, true, false);
                sink.sprite(CELL_BAR, cx, cy, length, 0.014f, angle, color, shown * blink, true, false);
                sink.sprite(CELL_BAR, cx, cy, length, 0.006f, angle, WHITE, shown * blink, true, false);
            }
            sink.sprite(CELL_GLOW, x, y, 0.5f, 0.5f, 0, BEAMS[((int) (time * 1.6f) + (side > 0 ? 3 : 0)) % BEAMS.length], 0.8f * shown, true, false);
        }
    }

    /** The room behind the person gets darker, so that the light is seen. */
    private static void dim(float time, float duration, float strength, Sink sink) {
        sink.sprite(CELL_PAPER, 0, 0, 2.5f, 2.5f, 0, 0x04060E, strength * envelope(time, duration, 0.35f, 0.6f), false, false);
    }

    private static float envelope(float time, float duration, float in, float out) {
        return smooth(time / in) * smooth((duration - time) / out);
    }

    private static int shade(int color, float by) {
        return (int) ((color >> 16 & 0xFF) * by) << 16 | (int) ((color >> 8 & 0xFF) * by) << 8 | (int) ((color & 0xFF) * by);
    }

    private static float smooth(float value) {
        final float v = Math.max(0, Math.min(1, value));
        return v * v * (3 - 2 * v);
    }

    /** From 0 to 1 with a small jump over it. */
    private static float spring(float value) {
        if (value <= 0) {
            return 0;
        }
        return 1 - (float) (Math.exp(-5.2f * value) * Math.cos(7.2f * value));
    }

    private static float random(int index, int salt) {
        int h = index * 0x9E3779B1 + salt * 0x85EBCA77;
        h = (h ^ h >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        return ((h ^ h >>> 15) & 0xFFFFFF) / (float) 0x1000000;
    }
}
