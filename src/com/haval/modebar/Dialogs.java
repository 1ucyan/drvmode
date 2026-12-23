package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/**
 * The look of the windows over the settings. All of it is set here and nothing is left to the theme:
 * the head unit's own one draws a grey title on blue.
 */
final class Dialogs {
    /** Widths in dp. */
    static final int NARROW = 560;
    /** Four choices of an icon, 158 dp each, and 20 dp on both sides. */
    static final int ICONS = 672;
    static final int MEDIUM = 720;
    static final int WIDE = 1100;

    private Dialogs() {}

    static AlertDialog.Builder builder(Activity activity, CharSequence title) {
        TextView view = new TextView(activity);
        int side = px(activity, 24);
        view.setPadding(side, px(activity, 20), side, px(activity, 12));
        view.setText(title);
        view.setTextColor(Color.WHITE);
        view.setTextSize(22);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return new AlertDialog.Builder(activity).setCustomTitle(view);
    }

    static void show(Activity activity, AlertDialog dialog, int width) {
        dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        dialog.getWindow().setDimAmount(0.6f);
        dialog.show();
        int room = activity.getResources().getDisplayMetrics().widthPixels - px(activity, 32);
        dialog.getWindow().setLayout(Math.min(px(activity, width), room), ViewGroup.LayoutParams.WRAP_CONTENT);

        for (int which : new int[] {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            if (button != null) {
                style(activity, button);
            }
        }
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextColor(activity.getColor(R.color.text));
            message.setTextSize(18);
        }
        ListView list = dialog.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setSelector(new ColorDrawable(Color.TRANSPARENT));
            int side = px(activity, 20);
            list.setPadding(side, 0, side, 0);
        }
    }

    private static void style(Activity activity, Button button) {
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTextColor(activity.getColorStateList(R.color.dialog_button));
        button.setBackgroundResource(R.drawable.cell);
        button.setStateListAnimator(null);
        int side = px(activity, 24);
        button.setPadding(side, 0, side, 0);
        ViewGroup.MarginLayoutParams place = (ViewGroup.MarginLayoutParams) button.getLayoutParams();
        int gap = px(activity, 6);
        place.height = px(activity, 52);
        place.setMargins(gap, 0, gap, 0);
        button.setLayoutParams(place);
        // The space above and below belongs to the bar: it cuts off what the margins push out.
        LinearLayout bar = (LinearLayout) button.getParent();
        bar.setBaselineAligned(false);
        bar.setPadding(px(activity, 18), px(activity, 14), px(activity, 18), px(activity, 18));
    }

    private static int px(Activity activity, int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }
}
