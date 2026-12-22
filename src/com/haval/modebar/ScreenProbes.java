package com.haval.modebar;

import android.content.Context;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

/**
 * Two invisible windows that tell what the system does not report: how high the status bar is and
 * whether it is on screen, and which part of the width the system gives our windows.
 */
final class ScreenProbes {
    interface Listener {
        void onPanelInset(int top);

        void onFrameLeft(int left);

        void onFrameRight(int right);
    }

    private final WindowManager windows;
    private final View panel;
    private final View frame;

    ScreenProbes(Context context, WindowManager windows, Listener listener) {
        this.windows = windows;
        panel = new Probe(context, location -> listener.onPanelInset(location[1]));
        LayoutParams panelParams = ModeBarService.overlay(1, LayoutParams.MATCH_PARENT,
                LayoutParams.FLAG_NOT_TOUCHABLE);
        panelParams.setTitle("ModeBarProbe");
        windows.addView(panel, panelParams);

        frame = new Probe(context, null);
        ((Probe) frame).then = location -> {
            listener.onFrameLeft(location[0]);
            listener.onFrameRight(location[0] + frame.getWidth());
        };
        LayoutParams frameParams = ModeBarService.overlay(LayoutParams.MATCH_PARENT, 1,
                LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_NOT_TOUCHABLE);
        frameParams.setTitle("ModeBarFrameProbe");
        windows.addView(frame, frameParams);
    }

    void close() {
        windows.removeViewImmediate(panel);
        windows.removeViewImmediate(frame);
    }

    private interface Then {
        void run(int[] location);
    }

    /**
     * The panel probe is a strip that the system lays out below the status bar: its top edge tells how
     * high the panel is. The frame probe is a line laid out like the buttons, across all the width.
     */
    private static final class Probe extends View {
        Then then;

        Probe(Context context, Then then) {
            super(context);
            this.then = then;
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            post(() -> {
                int[] location = new int[2];
                getLocationOnScreen(location);
                then.run(location);
            });
        }
    }
}
