package com.haval.modebar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Consumer;

/**
 * The handle at the bottom of the screen, as in Android's gesture navigation: a swipe up from it goes
 * home. The touch area is a little larger than the line, and it does take the touches that land on it.
 */
final class GestureStrip extends View {
    /** Room around the line that still catches a finger, in px. */
    static final int SIDE = 30;
    /** A finger that has moved up this far is swiping, not tapping. */
    private static final int SWIPE = 30;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Consumer<NavItem> onGesture;
    private int length;
    private int thickness;
    private int bottom;
    /** Room above the line that still catches a finger, in px. */
    private int above;
    private boolean visible;
    private float startY;
    private boolean swiping;

    GestureStrip(Context context, Consumer<NavItem> onGesture) {
        super(context);
        this.onGesture = onGesture;
        paint.setColor(Color.WHITE);
    }

    void set(int length, int thickness, int bottom, int above, boolean visible, int opacityPercent) {
        this.length = length;
        this.thickness = thickness;
        this.bottom = bottom;
        this.above = above;
        this.visible = visible;
        paint.setAlpha(255 * opacityPercent / 100);
        invalidate();
    }

    int wantedWidth() {
        return length + 2 * SIDE;
    }

    int wantedHeight() {
        return bottom + thickness + above;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!visible) {
            return;
        }
        float left = (getWidth() - length) / 2f;
        float top = getHeight() - bottom - thickness;
        canvas.drawRoundRect(left, top, left + length, top + thickness, thickness / 2f, thickness / 2f, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startY = event.getRawY();
                swiping = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (startY - event.getRawY() >= SWIPE) {
                    swiping = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (swiping) {
                    swiping = false;
                    onGesture.accept(NavItem.HOME);
                }
                return true;
            default:
                return true;
        }
    }
}
