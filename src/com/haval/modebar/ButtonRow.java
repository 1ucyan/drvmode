package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

/** A row of icons in the manner of the factory panel: the bright one is on, the others are dimmed. */
class ButtonRow extends LinearLayout {
    static final int ALPHA_BRIGHT = 255;
    static final int ALPHA_DIM = 115;

    ButtonRow(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setShowDividers(SHOW_DIVIDER_MIDDLE);
    }

    ImageView addButton(int title, Runnable onClick) {
        return addButton(new ImageView(getContext()), getContext().getString(title), onClick);
    }

    ImageView addButton(ImageView button, String title, Runnable onClick) {
        button.setContentDescription(title);
        button.setOnClickListener(view -> onClick.run());
        addView(button);
        return button;
    }

    ImageView button(int index) {
        return (ImageView) getChildAt(index);
    }

    void setShown(int index, boolean shown) {
        getChildAt(index).setVisibility(shown ? View.VISIBLE : View.GONE);
    }

    void setBright(int index, boolean bright) {
        button(index).setImageAlpha(bright ? ALPHA_BRIGHT : ALPHA_DIM);
    }

    /** Moves a button over its neighbours by this much, until the next configure(). */
    void pull(int index, int left, int right) {
        LayoutParams place = (LayoutParams) button(index).getLayoutParams();
        if (place.leftMargin != -left || place.rightMargin != -right) {
            place.setMargins(-left, 0, -right, 0);
            button(index).setLayoutParams(place);
        }
    }

    /** Until the next configure(). */
    void setColour(int index, int colour) {
        ColorStateList now = button(index).getImageTintList();
        if (now == null || now.getDefaultColor() != colour) {
            button(index).setImageTintList(ColorStateList.valueOf(colour));
        }
    }

    void configure(int buttonWidth, int height, int iconSize, int gap, boolean dark) {
        GradientDrawable space = new GradientDrawable();
        space.setSize(gap, height);
        setDividerDrawable(space);
        int color = dark ? Color.BLACK : Color.WHITE;
        int padX = Math.max(0, (buttonWidth - iconSize) / 2);
        int padY = Math.max(0, (height - iconSize) / 2);
        for (int i = 0; i < getChildCount(); i++) {
            ImageView button = button(i);
            button.setLayoutParams(new LayoutParams(buttonWidth, height));
            button.setPadding(padX, padY, padX, padY);
            button.setImageTintList(ColorStateList.valueOf(color));
            button.setBackground(ripple(color, height));
        }
    }

    static RippleDrawable ripple(int color, int height) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.WHITE);
        shape.setCornerRadius(height / 4f);
        int pressed = Color.argb(70, Color.red(color), Color.green(color), Color.blue(color));
        return new RippleDrawable(ColorStateList.valueOf(pressed), null, shape);
    }
}
