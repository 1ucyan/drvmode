package com.haval.modebar;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;

import java.util.List;

/** The two windows of the floating menu. They only pass touches and drawing on to the skin. */
final class MenuViews {
    private static final long APPEAR_MS = 160;
    /** A finger that has gone no further than this has tapped a wheel, not rolled it. */
    private static final float STILL = 14;
    /** How long a wheel let go would run on at the speed of the finger, and by how many numbers at most. */
    private static final float RUN_S = 0.16f;
    private static final float RUN_MOST = 10;
    private static final long RUN_MS = 140;
    private static final long RUN_NUMBER_MS = 45;
    /** Longer than the system's own: a tap in a moving car takes its time. */
    static final long HOLD_MS = 700;

    private MenuViews() {}

    /** The handle: a tap opens the menu, and held for a moment it can be carried to any place. */
    static final class Handle extends View {
        interface Listener {
            void onTap();

            void onStart();

            void onMove(float dx, float dy);

            void onEnd();
        }

        private final Listener listener;
        private final int slop;
        private MenuSkin skin;
        private float scale = 1;
        private MenuSkin.Side side = MenuSkin.Side.LEFT;
        private MenuItem widget;
        private float downX;
        private float downY;
        private boolean carried;
        /** The finger has gone away before the handle was taken: neither a tap nor a carrying. */
        private boolean missed;
        private final Runnable take = this::take;

        Handle(Context context, Listener listener) {
            super(context);
            this.listener = listener;
            // Thrice the usual: a finger in a moving car is not still.
            slop = 3 * ViewConfiguration.get(context).getScaledTouchSlop();
            // The shadows of the stones; drawn once, the picture is then moved about as it is.
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            setContentDescription(context.getString(R.string.tab_float));
        }

        boolean isCarried() {
            return carried;
        }

        void set(MenuSkin skin, float scale, MenuSkin.Side side) {
            this.skin = skin;
            this.scale = scale;
            this.side = side;
            invalidate();
        }

        void show(MenuItem widget) {
            this.widget = widget;
            invalidate();
        }

        MenuItem widget() {
            return widget;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.scale(scale, scale);
            if (widget != null) {
                skin.drawHandle(canvas, widget, side, isPressed(), carried);
            }
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }

        private void take() {
            carried = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            listener.onStart();
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(take);
            super.onDetachedFromWindow();
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float dx = event.getRawX() - downX;
            float dy = event.getRawY() - downY;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    missed = false;
                    setPressed(true);
                    removeCallbacks(take);
                    postDelayed(take, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (carried) {
                        listener.onMove(dx, dy);
                    } else if (!missed && Math.hypot(dx, dy) > slop) {
                        missed = true;
                        removeCallbacks(take);
                        setPressed(false);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    boolean moved = carried;
                    carried = false;
                    removeCallbacks(take);
                    setPressed(false);
                    if (moved) {
                        listener.onEnd();
                    } else if (!missed && event.getActionMasked() == MotionEvent.ACTION_UP) {
                        performClick();
                    }
                    return true;
                default:
                    return false;
            }
        }

        @Override
        public boolean performClick() {
            super.performClick();
            listener.onTap();
            return true;
        }
    }

    /** The open menu. A touch between its things or outside of it closes it. */
    static final class Menu extends View {
        interface Listener {
            void onTouch();

            void onOutside();
        }

        private final Listener listener;
        private MenuSkin skin;
        private float scale = 1;
        private List<MenuItem> items;
        private boolean right;
        private MenuItem.Role pressedRole;
        private int pressedIndex = -1;
        /** The wheel under a finger or still running, or -1; the finger holds on to it wherever it goes. */
        private int wheel = -1;
        /** Where that wheel stands, in its numbers, and where it stood when the finger came down at this height. */
        private float turned;
        private float turnedFrom;
        private float downY;
        /** The finger has stopped a running wheel: that is not a tap on a number. */
        private boolean caught;
        private boolean rolled;
        private ValueAnimator run;
        private VelocityTracker speed;
        /** The menu around the wheel, drawn once. */
        private Bitmap still;
        private final Runnable hold = this::hold;

        Menu(Context context, Listener listener) {
            super(context);
            this.listener = listener;
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        void set(MenuSkin skin, float scale) {
            this.skin = skin;
            this.scale = scale;
            skin.arrange(items, right);
            invalidate();
        }

        void show(List<MenuItem> items, boolean right) {
            // Another page under a resting finger: what it holds is not what it touched.
            if (pressedIndex >= items.size() || pressedIndex >= 0 && items.get(pressedIndex).role != pressedRole) {
                pressedIndex = -1;
            }
            this.items = items;
            this.right = right;
            if (wheel >= 0) {
                if (wheel < items.size() && items.get(wheel).kind == MenuItem.Kind.WHEEL && items.get(wheel).ready) {
                    items.get(wheel).turned = turned;
                } else {
                    stop();
                }
            }
            if (skin != null) {
                skin.arrange(items, right);
            }
            invalidate();
        }

        List<MenuItem> items() {
            return items;
        }

        /** Grows out of the place where the handle was. */
        void appear(float x, float y) {
            setPivotX(x);
            setPivotY(y);
            setScaleX(0.6f);
            setScaleY(0.6f);
            setAlpha(0);
            animate().scaleX(1).scaleY(1).alpha(1).setDuration(APPEAR_MS).start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (wheel >= 0 && still != null) {
                canvas.drawBitmap(still, 0, 0, null);
                canvas.scale(scale, scale);
                skin.drawWheel(canvas, items.get(wheel));
                return;
            }
            canvas.scale(scale, scale);
            skin.draw(canvas, pressedIndex < 0 ? null : items.get(pressedIndex));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                listener.onOutside();
                return true;
            }
            float x = event.getX() / scale;
            float y = event.getY() / scale;
            MenuItem under = skin.at(x, y);
            if (speed != null) {
                speed.addMovement(event);
                if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
                    onRolling(event, y);
                    return true;
                }
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (under == null) {
                        listener.onOutside();
                        return true;
                    }
                    press(items.indexOf(under));
                    listener.onTouch();
                    if (under.hold != null) {
                        postDelayed(hold, HOLD_MS);
                    }
                    if (under.kind == MenuItem.Kind.WHEEL) {
                        press(-1);
                        take(items.indexOf(under), y);
                        speed = VelocityTracker.obtain();
                        speed.addMovement(event);
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    listener.onTouch();
                    if (under == null || items.indexOf(under) != pressedIndex) {
                        removeCallbacks(hold);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    int index = pressedIndex;
                    press(-1);
                    listener.onTouch();
                    if (under != null && items.indexOf(under) == index) {
                        under.tap.run(under.kind == MenuItem.Kind.STEP ? skin.direction(under, x, y) : 0);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    press(-1);
                    return true;
                default:
                    return true;
            }
        }

        // ----- a wheel -----

        private void take(int index, float y) {
            caught = run != null && index == wheel;
            float now = caught ? turned : items.get(index).number;
            stop();
            wheel = index;
            turned = now;
            turnedFrom = now;
            items.get(index).turned = now;
            downY = y;
            rolled = false;
            if (getWidth() > 0 && getHeight() > 0) {
                Bitmap picture = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(picture);
                canvas.scale(scale, scale);
                skin.draw(canvas, null);
                still = picture;
            }
        }

        private void onRolling(MotionEvent event, float y) {
            int action = event.getActionMasked();
            listener.onTouch();
            // The link may have gone under the finger.
            if (wheel >= 0) {
                rolled |= Math.abs(downY - y) > STILL;
                if (rolled) {
                    turn(turnedFrom + skin.rolled(downY - y));
                }
            }
            if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
                return;
            }
            speed.computeCurrentVelocity(1000);
            float up = -speed.getYVelocity() / scale;
            speed.recycle();
            speed = null;
            if (wheel < 0) {
                return;
            }
            if (!items.get(wheel).ready) {
                // Tells why not.
                items.get(wheel).roll.run(items.get(wheel).number);
                stop();
                return;
            }
            float to = turned;
            if (rolled && action == MotionEvent.ACTION_UP) {
                to += Math.max(-RUN_MOST, Math.min(RUN_MOST, skin.rolled(up * RUN_S)));
            } else if (!rolled && !caught) {
                // A tap on a number brings it under the mark.
                to += skin.numberAt(y);
            }
            runTo(within(Math.round(to)));
        }

        private float within(float number) {
            return Math.max(items.get(wheel).least, Math.min(items.get(wheel).most, number));
        }

        private void turn(float to) {
            MenuItem item = items.get(wheel);
            if (!item.ready) {
                return;
            }
            turned = within(to);
            item.turned = turned;
            invalidate();
            if (Math.round(turned) != item.number) {
                // Comes back as a new list of items, with this wheel where it is.
                item.roll.run(Math.round(turned));
            }
        }

        private void runTo(float to) {
            if (to == turned) {
                stop();
                return;
            }
            run = ValueAnimator.ofFloat(turned, to);
            run.setDuration(RUN_MS + (long) (RUN_NUMBER_MS * Math.abs(to - turned)));
            run.setInterpolator(new DecelerateInterpolator(1.6f));
            run.addUpdateListener(animator -> {
                if (animator == run && wheel >= 0) {
                    turn((float) animator.getAnimatedValue());
                }
            });
            run.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animator) {
                    if (animator == run) {
                        stop();
                    }
                }
            });
            run.start();
        }

        /** The wheel stands; from here on the car's word counts again. */
        private void stop() {
            ValueAnimator last = run;
            run = null;
            if (last != null) {
                last.cancel();
            }
            if (wheel >= 0 && wheel < items.size()) {
                items.get(wheel).turned = items.get(wheel).number;
            }
            wheel = -1;
            still = null;
            invalidate();
        }

        /** The finger that is lifted after this does nothing more. */
        private void hold() {
            if (pressedIndex < 0 || items.get(pressedIndex).hold == null) {
                return;
            }
            Runnable held = items.get(pressedIndex).hold;
            press(-1);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            listener.onTouch();
            held.run();
        }

        @Override
        protected void onDetachedFromWindow() {
            removeCallbacks(hold);
            stop();
            super.onDetachedFromWindow();
        }

        private void press(int index) {
            removeCallbacks(hold);
            pressedIndex = index;
            pressedRole = index < 0 ? null : items.get(index).role;
            invalidate();
        }
    }
}
