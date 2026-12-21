package com.haval.modebar;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.EnumMap;
import java.util.Map;

/** Six icons in the manner of the factory panel: the active one is bright, the others are dimmed. */
final class ModeBarView extends LinearLayout {
    interface OnModeClick {
        void onModeClick(DriveMode mode);
    }

    private static final int ALPHA_ACTIVE = 255;
    private static final int ALPHA_INACTIVE = 115;

    private final Map<DriveMode, ImageView> buttons = new EnumMap<>(DriveMode.class);

    ModeBarView(Context context, OnModeClick onClick) {
        super(context);
        setOrientation(HORIZONTAL);
        setShowDividers(SHOW_DIVIDER_MIDDLE);
        for (DriveMode mode : DriveMode.values()) {
            ImageView button = new ImageView(context);
            button.setContentDescription(context.getString(mode.title));
            button.setOnClickListener(view -> onClick.onModeClick(mode));
            buttons.put(mode, button);
            addView(button);
        }
        setActive(null);
    }

    void setIcons(IconPack pack) {
        for (Map.Entry<DriveMode, ImageView> entry : buttons.entrySet()) {
            entry.getValue().setImageResource(pack.icon(entry.getKey()));
        }
    }

    void setShown(DriveMode mode, boolean shown) {
        buttons.get(mode).setVisibility(shown ? VISIBLE : GONE);
    }

    void configure(int buttonWidth, int height, int iconSize, int gap, boolean dark) {
        GradientDrawable space = new GradientDrawable();
        space.setSize(gap, height);
        setDividerDrawable(space);
        int color = dark ? Color.BLACK : Color.WHITE;
        int padX = Math.max(0, (buttonWidth - iconSize) / 2);
        int padY = Math.max(0, (height - iconSize) / 2);
        for (ImageView button : buttons.values()) {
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

    void setActive(DriveMode active) {
        for (Map.Entry<DriveMode, ImageView> entry : buttons.entrySet()) {
            boolean selected = entry.getKey() == active;
            entry.getValue().setSelected(selected);
            entry.getValue().setImageAlpha(selected ? ALPHA_ACTIVE : ALPHA_INACTIVE);
        }
    }
}
