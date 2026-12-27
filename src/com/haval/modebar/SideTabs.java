package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * The menu of the settings: sections in groups with small headings, the last two at the bottom below
 * a line. The open section has a blue plate with a bright mark on its left.
 */
final class SideTabs extends LinearLayout {
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private final List<ViewGroup> tabs = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int muted;
    private final int bright;
    private final int accent;
    private int selected;
    private IntConsumer onSelect = index -> {};

    public SideTabs(Context context, AttributeSet attributes) {
        super(context, attributes);
        setOrientation(VERTICAL);
        setPadding(dp(8), dp(8), dp(10), dp(16));
        muted = context.getColor(R.color.tab_text);
        bright = context.getColor(R.color.text);
        accent = context.getColor(R.color.accent);
        setBackgroundColor(context.getColor(R.color.panel));
    }

    /** Adds the heading of the sections that follow. */
    void addGroup(int title) {
        TextView heading = new TextView(getContext());
        heading.setText(title);
        heading.setAllCaps(true);
        heading.setTextSize(13);
        heading.setTypeface(MEDIUM);
        heading.setTextColor(muted);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(dp(12), 0, 0, 0);
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(40));
        params.topMargin = tabs.isEmpty() ? 0 : dp(14);
        addView(heading, params);
    }

    /** Moves the sections added next to the bottom, below a line. */
    void addBottomLine() {
        addView(new View(getContext()), new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        View line = new View(getContext());
        line.setBackgroundColor(getContext().getColor(R.color.card_edge));
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(1));
        params.setMargins(dp(12), 0, dp(10), dp(12));
        addView(line, params);
    }

    /** Adds a section: an icon and its name in one row. */
    void add(int icon, int title) {
        LinearLayout tab = new Tab(getContext());
        tab.setGravity(Gravity.CENTER_VERTICAL);
        tab.setPadding(dp(15), 0, dp(6), 0);
        ImageView image = new ImageView(getContext());
        image.setImageResource(icon);
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tab.addView(image, new LayoutParams(dp(30), dp(30)));
        TextView name = new TextView(getContext());
        name.setText(title);
        name.setTextSize(17);
        LayoutParams beside = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        beside.setMarginStart(dp(11));
        tab.addView(name, beside);
        tab.setContentDescription(getContext().getString(title));
        int index = tabs.size();
        tab.setOnClickListener(view -> select(index));
        tabs.add(tab);
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT,
                getResources().getDimensionPixelSize(R.dimen.tab_height));
        params.bottomMargin = dp(6);
        addView(tab, params);
        paintTabs();
    }

    void setOnSelect(IntConsumer onSelect) {
        this.onSelect = onSelect;
    }

    void select(int index) {
        selected = index;
        paintTabs();
        onSelect.accept(index);
    }

    /** A dot on the right of a section: something there waits for the user. */
    void mark(int index, boolean marked) {
        Tab tab = (Tab) tabs.get(index);
        if (tab.marked != marked) {
            tab.marked = marked;
            tab.invalidate();
        }
    }

    int selected() {
        return selected;
    }

    private void paintTabs() {
        for (int i = 0; i < tabs.size(); i++) {
            ViewGroup tab = tabs.get(i);
            boolean open = i == selected;
            ((ImageView) tab.getChildAt(0)).setImageTintList(ColorStateList.valueOf(open ? accent : muted));
            TextView name = (TextView) tab.getChildAt(1);
            name.setTextColor(getContext().getColor(open ? R.color.text : R.color.tab_name));
            name.setTypeface(open ? MEDIUM : Typeface.DEFAULT);
            tab.setSelected(open);
            tab.invalidate();
        }
    }

    /** One row; draws the mark of the open section over its plate. */
    private final class Tab extends LinearLayout {
        private final GradientDrawable plate = new GradientDrawable();
        private boolean marked;

        Tab(Context context) {
            super(context);
            plate.setCornerRadius(dp(12));
            GradientDrawable mask = new GradientDrawable();
            mask.setCornerRadius(dp(12));
            mask.setColor(bright);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), plate, mask));
        }

        @Override
        public void setSelected(boolean open) {
            super.setSelected(open);
            plate.setColor(open ? getContext().getColor(R.color.tab_open) : 0);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (isSelected()) {
                paint.setColor(accent);
                canvas.drawRoundRect(0, dp(13), dp(4), getHeight() - dp(13), dp(2), dp(2), paint);
            }
            if (marked) {
                paint.setColor(accent);
                canvas.drawCircle(getWidth() - dp(16), getHeight() / 2f, dp(5), paint);
            }
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
