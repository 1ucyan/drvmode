package com.haval.modebar;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import java.util.List;
import java.util.function.Consumer;

/** A page of the floating menu in the settings, as wide as there is room for; a tap tells which stone it was. */
final class MenuEditor extends View {
    private final Consumer<MenuItem> onTap;
    private MenuTheme theme;
    private MenuSkin skin;
    private List<MenuItem> items;
    private float scale = 1;
    private MenuItem pressed;

    MenuEditor(Context context, Consumer<MenuItem> onTap) {
        super(context);
        this.onTap = onTap;
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    void show(MenuTheme theme, List<MenuItem> items, boolean right) {
        if (theme != this.theme) {
            this.theme = theme;
            skin = theme.create(getContext());
            requestLayout();
        }
        this.items = items;
        pressed = null;
        skin.arrange(items, right);
        invalidate();
    }

    List<MenuItem> items() {
        return items;
    }

    MenuSkin skin() {
        return skin;
    }

    float scale() {
        return scale;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        float full = skin.width() * getResources().getDisplayMetrics().density;
        int width = Math.min(MeasureSpec.getSize(widthSpec), Math.round(full));
        scale = width / (float) skin.width();
        setMeasuredDimension(width, Math.round(skin.height() * scale));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.scale(scale, scale);
        skin.draw(canvas, pressed);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        MenuItem under = skin.at(event.getX() / scale, event.getY() / scale);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = under;
                invalidate();
                // Between the stones the page scrolls as usual.
                return under != null;
            case MotionEvent.ACTION_UP:
                MenuItem chosen = under == pressed ? under : null;
                pressed = null;
                invalidate();
                if (chosen != null) {
                    performClick();
                    onTap.accept(chosen);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = null;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
