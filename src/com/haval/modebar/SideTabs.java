package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * The vertical menu of "preview (3).html", design "Синий металлик": slanted tabs that overlap,
 * a blue face for the open one and a glowing line along the right edge.
 */
final class SideTabs extends LinearLayout {
    /** How far a face reaches above and below its own tab, as a share of the tab's height. */
    private static final float REACH = 0.1f;
    /** How much lower the right end of a slanted edge is, as a share of the face's height. */
    private static final float SLANT = 1 / 6f;

    private final Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int muted;
    private final int bright;
    private int selected;
    private IntConsumer onSelect = index -> {};

    public SideTabs(Context context, AttributeSet attributes) {
        super(context, attributes);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        muted = context.getColor(R.color.tab_text);
        bright = context.getColor(R.color.text);
        face.setShadowLayer(dp(4), dp(3), dp(4), 0x88000000);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1);
        edge.setColor(0x20FFFFFF);
        line.setColor(context.getColor(R.color.accent));
        line.setShadowLayer(dp(7), 0, 0, context.getColor(R.color.accent));
        setBackgroundColor(context.getColor(R.color.panel));
        // The faces of the neighbours reach into each other.
        setClipChildren(false);
    }

    /** Adds a tab: an icon above its name, both in the middle of the tab. */
    void add(int icon, int title) {
        LinearLayout tab = new LinearLayout(getContext());
        tab.setOrientation(VERTICAL);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(dp(10), 0, dp(14), 0);
        ImageView image = new ImageView(getContext());
        image.setImageResource(icon);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tab.addView(image, new LayoutParams(dp(38), dp(38)));
        TextView name = new TextView(getContext());
        name.setText(title);
        name.setGravity(Gravity.CENTER);
        name.setTextSize(15);
        LayoutParams below = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        below.topMargin = dp(7);
        tab.addView(name, below);
        tab.setContentDescription(getContext().getString(title));
        int index = getChildCount();
        tab.setOnClickListener(view -> select(index));
        addView(tab, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        paintTabs();
    }

    void setOnSelect(IntConsumer onSelect) {
        this.onSelect = onSelect;
    }

    void select(int index) {
        selected = index;
        paintTabs();
        invalidate();
        onSelect.accept(index);
    }

    int selected() {
        return selected;
    }

    private void paintTabs() {
        for (int i = 0; i < getChildCount(); i++) {
            ViewGroup tab = (ViewGroup) getChildAt(i);
            int color = i == selected ? bright : muted;
            ((ImageView) tab.getChildAt(0)).setImageTintList(ColorStateList.valueOf(color));
            ((TextView) tab.getChildAt(1)).setTextColor(color);
            tab.setSelected(i == selected);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // The first tab lies on top of the second, and so on; the open one above them all.
        for (int i = getChildCount() - 1; i >= 0; i--) {
            if (i != selected) {
                drawFace(canvas, i, false);
            }
        }
        if (selected < getChildCount()) {
            drawFace(canvas, selected, true);
        }
        int width = dp(2);
        canvas.drawRect(getWidth() - width, 0, getWidth(), getHeight(), line);
    }

    private void drawFace(Canvas canvas, int index, boolean open) {
        View tab = getChildAt(index);
        float width = getWidth() - dp(2);
        float height = tab.getHeight();
        float top = tab.getTop() - (index == 0 ? 0 : height * REACH);
        float bottom = tab.getBottom() + (index == getChildCount() - 1 ? 0 : height * REACH);
        float slant = (bottom - top) * SLANT;
        boolean first = index == 0;
        boolean last = index == getChildCount() - 1;
        path.reset();
        path.moveTo(0, top);
        path.lineTo(width, first ? top : top + slant);
        path.lineTo(width, bottom);
        path.lineTo(0, last ? bottom : bottom - slant);
        path.close();
        face.setShader(open
                ? new LinearGradient(0, top, width, bottom, getContext().getColor(R.color.tab_on_start),
                        getContext().getColor(R.color.tab_on_end), Shader.TileMode.CLAMP)
                : new LinearGradient(0, top, width, bottom * 0.88f + top * 0.12f,
                        getContext().getColor(R.color.tab_start), getContext().getColor(R.color.tab_end),
                        Shader.TileMode.CLAMP));
        canvas.drawPath(path, face);
        if (!open) {
            canvas.drawPath(path, edge);
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
