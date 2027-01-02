package org.telegram.utils.recorder.round;

/**
 * YK Chat: which reaction the hands in a picture ask for, as in the video reactions of iOS. Made of MediaPipe's 21 points
 * of each hand; its own classifier knows one hand only and takes a hand that points at the camera for a thumb up.
 */
final class RoundVideoHandSigns {

    static final int NONE = 0;
    static final int HEARTS = 1;
    static final int THUMB_UP = 2;
    static final int THUMB_DOWN = 3;
    static final int BALLOONS = 4;
    static final int FIREWORKS = 5;
    static final int RAIN = 6;
    static final int CONFETTI = 7;
    static final int LASERS = 8;
    static final int COUNT = 9;

    private static final int WRIST = 0;
    private static final int THUMB_TIP = 4;
    private static final int INDEX_TIP = 8;
    private static final int MIDDLE_ROOT = 9;

    private RoundVideoHandSigns() {
    }

    /** One that needs both hands: they have to stay for less time, for they do not come by chance. */
    static boolean isTwoHanded(int reaction) {
        return reaction == HEARTS || reaction >= FIREWORKS;
    }

    /**
     * @param hands x, y of the points of each hand, y down, in a square picture
     * @param names what MediaPipe's classifier calls each hand
     */
    static int find(float[][] hands, String[] names) {
        if (hands.length == 2) {
            if (isHeart(hands[0], hands[1])) {
                return HEARTS;
            }
            final int first = sign(hands[0], names[0]);
            final int second = sign(hands[1], names[1]);
            // the same hand is found twice at times
            final boolean apart = distance(hands[0], MIDDLE_ROOT, hands[1], MIDDLE_ROOT) > (size(hands[0]) + size(hands[1])) * 0.5f;
            if (first == second && apart) {
                switch (first) {
                    case THUMB_UP:
                        return FIREWORKS;
                    case THUMB_DOWN:
                        return RAIN;
                    case BALLOONS:
                        return CONFETTI;
                    case LASERS:
                        return LASERS;
                }
            }
            if (first != NONE && first != LASERS) {
                return first;
            }
            return second == LASERS ? NONE : second;
        }
        if (hands.length == 1) {
            final int sign = sign(hands[0], names[0]);
            return sign == LASERS ? NONE : sign;
        }
        return NONE;
    }

    /** The tips of the index fingers meet above the tips of the thumbs, the wrists are apart. */
    private static boolean isHeart(float[] a, float[] b) {
        final float size = (size(a) + size(b)) / 2;
        final float drop = (a[THUMB_TIP * 2 + 1] + b[THUMB_TIP * 2 + 1] - a[INDEX_TIP * 2 + 1] - b[INDEX_TIP * 2 + 1]) / 2;
        return distance(a, INDEX_TIP, b, INDEX_TIP) < size * 0.45f
            && distance(a, THUMB_TIP, b, THUMB_TIP) < size * 0.5f
            && drop > size * 0.45f
            && distance(a, WRIST, b, WRIST) > size * 1.5f;
    }

    /** LASERS stands for one hand with the index and the little finger up. */
    private static int sign(float[] hand, String name) {
        final boolean index = isStraight(hand, 8), middle = isStraight(hand, 12), ring = isStraight(hand, 16), little = isStraight(hand, 20);
        if (!index && !middle && !ring && !little) {
            final boolean up = "Thumb_Up".equals(name);
            if (!up && !"Thumb_Down".equals(name)) {
                return NONE;
            }
            // the thumb stands straight up or down and out of the fist
            final float dx = hand[THUMB_TIP * 2] - hand[2 * 2];
            final float dy = (hand[THUMB_TIP * 2 + 1] - hand[2 * 2 + 1]) * (up ? -1 : 1);
            final float size = size(hand);
            return dy > Math.abs(dx) * 1.2f && dy > size * 0.33f ? up ? THUMB_UP : THUMB_DOWN : NONE;
        }
        if (index && middle && !ring && !little) {
            final boolean spread = distance(hand, 8, hand, 12) > distance(hand, 5, hand, 9) * 1.5f;
            return spread && hand[8 * 2 + 1] < hand[5 * 2 + 1] && hand[12 * 2 + 1] < hand[9 * 2 + 1] ? BALLOONS : NONE;
        }
        if (index && little && !middle && !ring) {
            return hand[8 * 2 + 1] < hand[5 * 2 + 1] && hand[20 * 2 + 1] < hand[17 * 2 + 1] ? LASERS : NONE;
        }
        return NONE;
    }

    /** The tip is clearly farther from the wrist than the middle joint. */
    private static boolean isStraight(float[] hand, int tip) {
        return distance(hand, tip, hand, WRIST) > distance(hand, tip - 2, hand, WRIST) * 1.12f;
    }

    private static float size(float[] hand) {
        return Math.max(1e-4f, distance(hand, WRIST, hand, MIDDLE_ROOT));
    }

    private static float distance(float[] a, int i, float[] b, int j) {
        return (float) Math.hypot(a[i * 2] - b[j * 2], a[i * 2 + 1] - b[j * 2 + 1]);
    }
}
