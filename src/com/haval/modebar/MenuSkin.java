package com.haval.modebar;

import android.graphics.Canvas;

import java.util.List;

/**
 * How the floating menu looks: where its things stand, what they are drawn like and which one is under a finger.
 * Everything is in units of the skin's own, of which the F7's screen is 1080 high; FloatMenu scales them.
 */
interface MenuSkin {
    /** Where the handle is: half of it behind an edge of the screen, or all of it anywhere. */
    enum Side { LEFT, FREE, RIGHT }

    int width();

    int height();

    /** The part that stays on the screen while the menu is closed. */
    int handleWidth(Side side);

    int handleHeight();

    /** The middle of the handle's stone in its window; behind an edge most of the stone is not seen. */
    float handleMiddle(Side side);

    /** Where the largest thing of the first page stands: a free handle opens the menu with it in its place. */
    float mainMiddle(boolean right);

    /**
     * Gives every thing its place; on the right edge of the screen everything is mirrored, but not the words, not the
     * two halves of a split stone and not the wheels.
     */
    void arrange(List<MenuItem> items, boolean right);

    /** The thing under the finger, if any, is drawn pressed. */
    void draw(Canvas canvas, MenuItem pressed);

    /** Only the wheel itself, on what is drawn already: while it rolls nothing else changes. */
    void drawWheel(Canvas canvas, MenuItem item);

    /** @param carried it is under a finger that moves it */
    void drawHandle(Canvas canvas, MenuItem widget, Side side, boolean pressed, boolean carried);

    /** Null between the things. */
    MenuItem at(float x, float y);

    /** For a MenuItem.Kind.STEP: 1 where its "more" is, -1 where its "less" is. */
    int direction(MenuItem item, float x, float y);

    /** For a MenuItem.Kind.WHEEL: how many numbers a finger that has gone this far up has rolled by. */
    float rolled(float up);

    /** Which number of a MenuItem.Kind.WHEEL stands at this height, counted from the one under the mark; 0 outside. */
    int numberAt(float y);
}
