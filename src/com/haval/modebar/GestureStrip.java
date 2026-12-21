package com.haval.modebar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Consumer;

/**
 * The handle at the bottom of the screen, as in Android's gesture navigation: a swipe up from it goes
 * home, a swipe up that stops and holds opens the recent apps. The touch area is a little larger than
 * the line, and it does take the touches that land on it.
 */
final class GestureStrip extends View {
    /** Room around the line that still catches a finger, in px. */
    static final int SIDE = 30;
    static final int ABOVE = 26;
    /** A finger that has moved up this far is swiping, not tapping. */
    private static final int SWIPE = 30;
    /** A swipe that holds still this long asks for the recent apps. */
    private static final long HOLD_MS = 450;
    private static final int STILL = 14;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Consumer<NavItem> onGesture;
    private final Runnable hold = this::onHold;
    private int length;
    private int thickness;
    private int bottom;
    private boolean visible;
    private float startY;
    private float stillX;
    private float stillY;
    private boolean swiping;
    private boolean done;

    GestureStrip(Context context, Consumer<NavItem> onGesture) {
        super(context);
        this.onGesture = onGesture;
        paint.setColor(Color.WHITE);
    }

    void set(int length, int thickness, int bottom, boolean visible, int opacityPercent) {
        this.length = length;
        this.thickness = thickness;
        this.bottom = bottom;
        this.visible = visible;
        paint.setAlpha(255 * opacityPercent / 100);
        invalidate();
    }

    int wantedWidth() {
        return length + 2 * SIDE;
    }

    int wantedHeight() {
        return bottom + thickness + ABOVE;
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
                done = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!swiping && startY - event.getRawY() >= SWIPE) {
                    swiping = true;
                    still(event);
                } else if (swiping && Math.hypot(event.getRawX() - stillX, event.getRawY() - stillY) > STILL) {
                    still(event);
                }
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(hold);
                if (swiping && !done) {
                    done = true;
                    onGesture.accept(NavItem.HOME);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(hold);
                return true;
            default:
                return true;
        }
    }

    private void still(MotionEvent event) {
        stillX = event.getRawX();
        stillY = event.getRawY();
        handler.removeCallbacks(hold);
        handler.postDelayed(hold, HOLD_MS);
    }

    private void onHold() {
        if (swiping && !done) {
            done = true;
            onGesture.accept(NavItem.RECENTS);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(hold);
        super.onDetachedFromWindow();
    }
}
