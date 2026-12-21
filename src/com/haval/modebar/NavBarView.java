package com.haval.modebar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Back and home drawn in one of the user's sets; on screen and as a sample in the settings. */
final class NavBarView extends View {
    private static final int BASE = 0x99081526;
    private static final int DIVIDER = 0x36B8D5EF;
    private static final int PRESSED = 0x33FFFFFF;

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pressedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<NavItem> items = new ArrayList<>();
    private final List<Drawable> icons = new ArrayList<>();
    private final float density;
    private NavDesign design = NavDesign.D10;
    private float scale = 1;
    private boolean withBase = true;
    private int pressed = -1;
    private Consumer<NavItem> onClick;
    private Drag onDrag;
    private final Runnable startDrag = this::startDrag;
    private final int slop;
    private float downX;
    private float downY;
    /** The finger held still long enough: it now moves the whole bar instead of pressing a button. */
    private boolean dragging;

    /** Moving the bar's window, by the finger's offset from where it went down, in screen px. */
    interface Drag {
        void start();

        void move(float dx, float dy);

        void end();
    }

    NavBarView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        pressedPaint.setColor(PRESSED);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    void set(NavDesign design, List<NavItem> items, int sizePercent, boolean withBase) {
        this.design = design;
        this.scale = density * sizePercent / 100f;
        this.withBase = withBase;
        this.items.clear();
        this.items.addAll(items);
        icons.clear();
        for (NavItem item : items) {
            icons.add(getContext().getDrawable(design.icon(item)));
        }
        setContentDescription(null);
        requestLayout();
        invalidate();
    }

    void setOnItemClick(Consumer<NavItem> onClick) {
        this.onClick = onClick;
        setClickable(onClick != null);
    }

    /** With a listener, a long press picks the bar up and the finger carries it. */
    void setOnDrag(Drag onDrag) {
        this.onDrag = onDrag;
    }

    boolean isDragging() {
        return dragging;
    }

    int wantedWidth() {
        return Math.round(design.width(items.size()) * scale);
    }

    int wantedHeight() {
        return items.isEmpty() ? 0 : Math.round(design.height * scale);
    }

    List<NavItem> items() {
        return items;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(wantedWidth(), widthSpec), resolveSize(wantedHeight(), heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (items.isEmpty()) {
            return;
        }
        canvas.save();
        // Centred when the view is given more room than the set needs, as a sample is.
        canvas.translate((getWidth() - wantedWidth()) / 2f, (getHeight() - wantedHeight()) / 2f);
        canvas.scale(scale, scale);
        if (withBase) {
            drawBase(canvas);
        }
        if (dragging) {
            int width = design.width(items.size());
            canvas.drawRoundRect(0, 0, width, design.height, design.radius, design.radius, pressedPaint);
        }
        for (int i = 0; i < items.size(); i++) {
            int left = design.padding + i * design.pitch;
            if (i == pressed) {
                canvas.drawCircle(left + NavDesign.ICON / 2f, design.iconTop + NavDesign.ICON / 2f,
                        NavDesign.ICON / 2f - 2, pressedPaint);
            }
            Drawable icon = icons.get(i);
            icon.setBounds(left, design.iconTop, left + NavDesign.ICON, design.iconTop + NavDesign.ICON);
            icon.draw(canvas);
        }
        canvas.restore();
    }

    private void drawBase(Canvas canvas) {
        int width = design.width(items.size());
        base.setShader(null);
        base.setColor(BASE);
        switch (design.base) {
            case SLANTED:
                for (int i = 0; i < items.size(); i++) {
                    canvas.save();
                    canvas.translate(design.padding + i * design.pitch, 0);
                    canvas.skew(NavDesign.TILE_SKEW, 0);
                    canvas.drawRoundRect(0, 0, NavDesign.TILE, design.height, design.radius, design.radius, base);
                    canvas.restore();
                }
                return;
            case FADING:
                base.setColor(Color.BLACK);
                base.setShader(new LinearGradient(0, 0, width, 0,
                        new int[] {BASE & 0x00FFFFFF, BASE, BASE, BASE & 0x00FFFFFF},
                        new float[] {0, 0.15f, 0.85f, 1}, Shader.TileMode.CLAMP));
                break;
            default:
                break;
        }
        canvas.drawRoundRect(0, 0, width, design.height, design.radius, design.radius, base);
        if (design.base == NavDesign.Base.DIVIDED) {
            base.setColor(DIVIDER);
            float top = (design.height - 17) / 2f;
            for (int i = 1; i < items.size(); i++) {
                float x = design.padding + i * design.pitch - (design.pitch - NavDesign.ICON) / 2f;
                canvas.drawRect(x, top, x + 1, top + 17, base);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (onClick == null || items.isEmpty()) {
            return false;
        }
        // Raw coordinates: while dragging, the window moves under the finger.
        float dx = event.getRawX() - downX;
        float dy = event.getRawY() - downY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                dragging = false;
                pressed = itemAt(event.getX());
                if (onDrag != null) {
                    postDelayed(startDrag, ViewConfiguration.getLongPressTimeout());
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    onDrag.move(dx, dy);
                } else if (pressed != -1 && (Math.hypot(dx, dy) > slop || itemAt(event.getX()) != pressed)) {
                    removeCallbacks(startDrag);
                    pressed = -1;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(startDrag);
                if (dragging) {
                    dragging = false;
                    onDrag.end();
                } else if (pressed != -1 && itemAt(event.getX()) == pressed) {
                    onClick.accept(items.get(pressed));
                    performClick();
                }
                pressed = -1;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(startDrag);
                if (dragging) {
                    dragging = false;
                    onDrag.end();
                }
                pressed = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void startDrag() {
        if (pressed == -1 || onDrag == null) {
            return;
        }
        pressed = -1;
        dragging = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        invalidate();
        onDrag.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(startDrag);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Each button takes half the space to its neighbours. */
    private int itemAt(float x) {
        float local = (x - (getWidth() - wantedWidth()) / 2f) / scale;
        int index = Math.round((local - design.padding - NavDesign.ICON / 2f) / design.pitch);
        return Math.max(0, Math.min(items.size() - 1, index));
    }
}
