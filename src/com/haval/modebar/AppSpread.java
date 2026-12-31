package com.haval.modebar;

import java.util.HashMap;
import java.util.Map;

/**
 * Where the stones of the apps lie: as large as their number allows, in the order of reading, clear of the way back
 * in the lower left corner. They are put down in rows and then push each other apart; if there is no room for all of
 * them, they get a little smaller and it starts anew.
 */
final class AppSpread {
    private static final float LARGEST = 158;
    /** Of the room it has: two shapes that bulge towards each other do not touch. */
    private static final float DRAWN = 0.95f;
    private static final float GAP = 8;
    /** How far the shapes bulge. */
    private static final float BULGE_X = 1.1f;
    private static final float BULGE_Y = 1.07f;
    private static final int ROUNDS = 220;
    private static final Map<Integer, AppSpread> KNOWN = new HashMap<>();

    /** x and y of each stone. */
    final float[][] at;
    final float radius;

    private AppSpread(float[][] at, float radius) {
        this.at = at;
        this.radius = radius;
    }

    /** @param corner the way back: its middle and half its size, with the room around it */
    static AppSpread of(int count, float width, float height, float[] corner) {
        return KNOWN.computeIfAbsent(count, n -> find(n, width, height, corner));
    }

    private static AppSpread find(int count, float width, float height, float[] corner) {
        double room = width * height - 4 * corner[2] * corner[3];
        float radius = (float) Math.min(LARGEST, Math.sqrt(0.7 * room / (count * Math.PI)));
        while (true) {
            float[][] at = rows(count, radius, width, height);
            if (settle(at, radius, width, height, corner)) {
                return new AppSpread(at, radius * DRAWN);
            }
            radius *= 0.98f;
        }
    }

    private static float[][] rows(int count, float radius, float width, float height) {
        float step = 2 * radius + GAP;
        int rows = Math.max(1, (int) Math.round(Math.sqrt(count * 0.86)));
        float[][] at = new float[count][2];
        for (int row = 0; row < rows; row++) {
            int from = count * row / rows;
            int to = count * (row + 1) / rows;
            for (int i = from; i < to; i++) {
                // The last row makes room for the way back.
                at[i][0] = width / 2 + (i - from - (to - from - 1) / 2f) * step + (row > 0 && row == rows - 1 ? 40 : 0);
                at[i][1] = height / 2 - (count < 4 ? 28 : 8) + (row - (rows - 1) / 2f) * step * 0.92f;
            }
        }
        return at;
    }

    /** False if they still press on each other after all the rounds. */
    private static boolean settle(float[][] at, float radius, float width, float height, float[] corner) {
        for (int round = 0; round < ROUNDS; round++) {
            float worst = 0;
            for (int i = 0; i < at.length; i++) {
                for (int j = 0; j < i; j++) {
                    worst = Math.max(worst, part(at[i], at[j], 2 * radius + GAP));
                }
            }
            for (float[] one : at) {
                float x = within(one[0], radius * BULGE_X + 2, width - radius * BULGE_X - 2);
                float y = within(one[1], radius * BULGE_Y + 2, height - radius * BULGE_Y - 2);
                worst = Math.max(worst, Math.max(Math.abs(x - one[0]), Math.abs(y - one[1])));
                one[0] = x;
                one[1] = y;
                worst = Math.max(worst, leave(one, radius * 1.03f, corner));
            }
            if (worst < 0.8f) {
                return true;
            }
        }
        return false;
    }

    /** Pushes two stones apart, each by half of what they are too near; returns that. */
    private static float part(float[] one, float[] other, float distance) {
        float dx = one[0] - other[0];
        float dy = one[1] - other[1];
        float now = Math.max(0.01f, (float) Math.hypot(dx, dy));
        float missing = distance - now;
        if (missing <= 0) {
            return 0;
        }
        float push = missing / 2 / now;
        one[0] += dx * push;
        one[1] += dy * push;
        other[0] -= dx * push;
        other[1] -= dy * push;
        return missing;
    }

    /** Out of the corner of the way back. */
    private static float leave(float[] one, float distance, float[] corner) {
        float dx = one[0] - within(one[0], corner[0] - corner[2], corner[0] + corner[2]);
        float dy = one[1] - within(one[1], corner[1] - corner[3], corner[1] + corner[3]);
        float now = (float) Math.hypot(dx, dy);
        if (now == 0) {
            // Right on it: up and to the right.
            dx = 0.7f;
            dy = -0.7f;
            now = 1;
        }
        float missing = distance - (float) Math.hypot(dx, dy);
        if (missing <= 0) {
            return 0;
        }
        one[0] += dx / now * missing;
        one[1] += dy / now * missing;
        return missing;
    }

    private static float within(float value, float least, float most) {
        return Math.max(least, Math.min(most, value));
    }
}
