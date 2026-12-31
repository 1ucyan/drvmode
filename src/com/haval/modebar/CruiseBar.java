package com.haval.modebar;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The cruise control on the status bar: a sign and, while it works, the speed it holds. It stands right of all
 * the buttons, looks and hides like its neighbour and lets touches through.
 */
final class CruiseBar {
    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final LinearLayout row;
    private final ImageView sign;
    private final TextView number;
    private final LayoutParams params = ModeBarService.overlay(0, 0,
            LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_LAYOUT_NO_LIMITS | LayoutParams.FLAG_NOT_TOUCHABLE);
    private Cruise.Look look = Cruise.Look.NOTHING;
    private boolean hidden = true;
    private boolean dark;

    CruiseBar(Context context, WindowManager windows, SharedPreferences prefs) {
        this.context = context;
        this.windows = windows;
        this.prefs = prefs;
        row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        sign = new ImageView(context);
        sign.setImageResource(R.drawable.ic_cruise);
        number = new TextView(context);
        number.setIncludeFontPadding(false);
        number.setSingleLine();
        row.addView(sign);
        row.addView(number);
        params.gravity = ModeBarService.FROM_RIGHT;
        params.setTitle("CruiseBar");
        row.setVisibility(View.GONE);
        windows.addView(row, params);
    }

    void close() {
        windows.removeViewImmediate(row);
    }

    /** What the cruise is doing; the speed is 0 when it is not known. */
    void show(Cruise.Look look, int speed) {
        this.look = look;
        boolean works = look == Cruise.Look.HOLDS || look == Cruise.Look.GAS;
        number.setText(works && speed > 0 ? String.valueOf(speed) : "");
        paint();
    }

    /** The place: half a button right of the last button, or of the sign of an update when there is nothing else. */
    void update(BarPrefs.End end, boolean updateShown, int screenWidth, int frameRight, boolean shade,
            boolean fullscreen, boolean camera) {
        BarPrefs.Layout like = end.last;
        int size = like.iconSize;
        int pad = Math.max(0, (like.buttonWidth - size) / 2);
        sign.setLayoutParams(new LinearLayout.LayoutParams(like.buttonWidth, like.height));
        sign.setPadding(pad, 0, pad, 0);
        number.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        params.width = like.buttonWidth + 2 * size;
        params.height = like.height;
        int gap = like.buttonWidth / 2;
        int left = end.right + gap + (updateShown && end.empty ? like.buttonWidth : 0);
        if (left + params.width > screenWidth) {
            left = Math.max(0, end.first - gap - params.width - (updateShown ? like.buttonWidth : 0));
        }
        params.x = ModeBarService.fromRight(left, params.width, frameRight);
        dark = Prefs.flag(prefs, end.keys.dark);
        hidden = !Prefs.flag(prefs, Prefs.CRUISE_SHOW) || shade
                || (fullscreen && Prefs.flag(prefs, end.keys.hideFullscreen))
                || (camera && Prefs.flag(prefs, end.keys.hideCamera));
        paint();
        windows.updateViewLayout(row, params);
    }

    private void paint() {
        boolean gas = look == Cruise.Look.GAS;
        int plain = context.getColor(dark ? R.color.cruise_number_dark : R.color.cruise_number);
        int over = context.getColor(dark ? R.color.cruise_gas_dark : R.color.cruise_gas);
        sign.setImageTintList(ColorStateList.valueOf(gas ? over : look == Cruise.Look.HOLDS
                ? context.getColor(dark ? R.color.cruise_holds_dark : R.color.cruise_holds) : plain));
        sign.setImageAlpha(look == Cruise.Look.READY ? ButtonRow.ALPHA_DIM : ButtonRow.ALPHA_BRIGHT);
        number.setTextColor(gas ? over : plain);
        row.setVisibility(hidden || look == Cruise.Look.NOTHING ? View.GONE : View.VISIBLE);
    }
}
