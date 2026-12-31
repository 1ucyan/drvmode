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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The menu of the settings: sections in groups with small headings, the last ones at the bottom below
 * a line. The open section has a blue plate with a bright mark on its left. The sections of the status bar can be
 * dragged into another order, by the dots on their right at once or by the whole row after a long press.
 *
 * A section keeps its number wherever it stands.
 */
final class SideTabs extends LinearLayout {
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    /** Width of the part with the dots, dp. */
    private static final int GRIP = 34;
    private static final long MOVE_MS = 140;

    private final List<ViewGroup> tabs = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int muted;
    private final int bright;
    private final int accent;
    private int selected;
    private IntConsumer onSelect = index -> {};
    /** Those that can be dragged, from top to bottom; they stand one under another. */
    private final List<Tab> movable = new ArrayList<>();
    private Consumer<List<Integer>> onOrder = order -> {};

    public SideTabs(Context context, AttributeSet attributes) {
        super(context, attributes);
        setOrientation(VERTICAL);
        setPadding(dp(8), dp(8), dp(10), dp(8));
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
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(30));
        params.topMargin = tabs.isEmpty() ? 0 : dp(8);
        addView(heading, params);
    }

    /** Moves the sections added next to the bottom, below a line. */
    void addBottomLine() {
        addView(new View(getContext()), new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        View line = new View(getContext());
        line.setBackgroundColor(getContext().getColor(R.color.card_edge));
        LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, dp(1));
        params.setMargins(dp(12), dp(6), dp(10), dp(6));
        addView(line, params);
    }

    /** Adds a section: an icon and its name in one row. */
    void add(int icon, int title) {
        Tab tab = new Tab(getContext(), tabs.size());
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
        params.bottomMargin = dp(2);
        addView(tab, params);
        paintTabs();
    }

    /**
     * Makes these sections, now one under another, movable and puts them in the order given.
     *
     * @param onOrder gets the numbers of the sections from top to bottom after a drag
     */
    void setMovable(List<Integer> order, Consumer<List<Integer>> onOrder) {
        this.onOrder = onOrder;
        int first = Integer.MAX_VALUE;
        for (int index : order) {
            first = Math.min(first, indexOfChild(tabs.get(index)));
        }
        movable.clear();
        for (int index : order) {
            Tab tab = (Tab) tabs.get(index);
            tab.setMovable();
            movable.add(tab);
            removeView(tab);
        }
        for (Tab tab : movable) {
            addView(tab, first++);
        }
    }

    List<Integer> order() {
        List<Integer> order = new ArrayList<>();
        for (Tab tab : movable) {
            order.add(tab.index);
        }
        return order;
    }

    void setShown(int index, boolean shown) {
        tabs.get(index).setVisibility(shown ? VISIBLE : GONE);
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
        private final int index;
        private boolean marked;
        private boolean canMove;
        private boolean carried;
        /** The finger came down on the dots. */
        private boolean grip;
        /** Where the finger was, on the screen, when the tab last stood in a place of its own. */
        private float held;
        private float down;
        private float last;

        Tab(Context context, int index) {
            super(context);
            this.index = index;
            plate.setCornerRadius(dp(12));
            GradientDrawable mask = new GradientDrawable();
            mask.setCornerRadius(dp(12));
            mask.setColor(bright);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), plate, mask));
        }

        void setMovable() {
            canMove = true;
            setPadding(getPaddingLeft(), 0, dp(GRIP), 0);
            setOnLongClickListener(view -> {
                start();
                return true;
            });
        }

        private void start() {
            if (carried) {
                return;
            }
            carried = true;
            held = last;
            setPressed(false);
            cancelLongPress();
            setElevation(dp(8));
            plate.setColor(getContext().getColor(R.color.tab_open));
            // The list of sections scrolls on small screens.
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        /** One place at a time: each tab the finger has passed the middle of moves out of the way. */
        private void carry() {
            int place = movable.indexOf(this);
            int step = getHeight() + ((LayoutParams) getLayoutParams()).bottomMargin;
            while (place > 0 && last - held < -step / 2f) {
                swap(place, --place);
                held -= step;
            }
            while (place < movable.size() - 1 && last - held > step / 2f) {
                swap(place, ++place);
                held += step;
            }
            float shift = last - held;
            boolean top = place == 0 && shift < 0;
            boolean bottom = place == movable.size() - 1 && shift > 0;
            setTranslationY(top || bottom ? shift / 6 : shift);
        }

        private void swap(int from, int to) {
            Tab other = movable.get(to);
            movable.set(to, this);
            movable.set(from, other);
            // The other one is taken out: this one must keep the finger.
            int child = SideTabs.this.indexOfChild(this);
            SideTabs.this.removeView(other);
            SideTabs.this.addView(other, child);
            other.setTranslationY((to - from) * (getHeight() + ((LayoutParams) getLayoutParams()).bottomMargin));
            other.animate().translationY(0).setDuration(MOVE_MS).start();
        }

        private void end() {
            carried = false;
            setElevation(0);
            animate().translationY(0).setDuration(MOVE_MS).start();
            paintTabs();
            onOrder.accept(order());
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!canMove) {
                return super.onTouchEvent(event);
            }
            last = event.getRawY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down = last;
                    grip = event.getX() > getWidth() - dp(GRIP);
                    if (grip) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!carried && grip && Math.abs(last - down)
                            > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                        start();
                    }
                    if (carried) {
                        carry();
                        return true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (carried) {
                        end();
                        return true;
                    }
                    break;
                default:
                    break;
            }
            return super.onTouchEvent(event);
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
            if (canMove) {
                paint.setColor(muted);
                for (int i = 0; i < 6; i++) {
                    canvas.drawCircle(getWidth() - dp(i % 2 == 0 ? 20 : 13), getHeight() / 2f + dp(7) * (i / 2 - 1),
                            dp(1.8f), paint);
                }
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
