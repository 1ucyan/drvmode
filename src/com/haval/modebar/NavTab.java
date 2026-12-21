package com.haval.modebar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

/** The choice of the button set and of which buttons stand in which order, in "Три кнопки / жесты". */
final class NavTab {
    private final Activity activity;
    private final SharedPreferences prefs;
    private final LinearLayout designs;
    private final LinearLayout rows;

    NavTab(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        designs = activity.findViewById(R.id.nav_designs);
        rows = activity.findViewById(R.id.nav_items);
        for (NavDesign design : NavDesign.values()) {
            View tile = activity.getLayoutInflater().inflate(R.layout.nav_design_tile, designs, false);
            ((TextView) tile.findViewById(R.id.nav_design_name)).setText(design.title);
            NavBarView sample = new NavBarView(activity);
            ((FrameLayout) tile.findViewById(R.id.nav_sample)).addView(sample,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            sample.setTag(design);
            tile.setOnClickListener(view -> {
                prefs.edit().putString(Prefs.NAV_DESIGN, design.number).apply();
                show();
            });
            designs.addView(tile);
        }
        show();
    }

    private void show() {
        NavDesign chosen = NavDesign.byNumber(prefs.getString(Prefs.NAV_DESIGN, null));
        List<NavItem> order = NavItem.order(prefs);
        for (int i = 0; i < designs.getChildCount(); i++) {
            View tile = designs.getChildAt(i);
            NavDesign design = NavDesign.values()[i];
            tile.setSelected(design == chosen);
            NavBarView sample = (NavBarView) ((FrameLayout) tile.findViewById(R.id.nav_sample)).getChildAt(0);
            // Small enough for five in a row; the whole set, so that each tile shows its look.
            sample.set(design, order, 60, true);
        }
        rows.removeAllViews();
        for (int i = 0; i < order.size(); i++) {
            NavItem item = order.get(i);
            View row = activity.getLayoutInflater().inflate(R.layout.nav_item_row, rows, false);
            CheckBox shown = row.findViewById(R.id.nav_item_shown);
            shown.setText(item.title);
            Drawable icon = activity.getDrawable(chosen.icon(item));
            int size = Math.round(36 * activity.getResources().getDisplayMetrics().density);
            icon.setBounds(0, 0, size, size);
            shown.setCompoundDrawablesRelative(icon, null, null, null);
            shown.setChecked(Prefs.flag(prefs, item.shownKey()));
            shown.setOnCheckedChangeListener((view, on) ->
                    prefs.edit().putBoolean(item.shownKey(), on).apply());
            int index = i;
            View up = row.findViewById(R.id.nav_item_up);
            View down = row.findViewById(R.id.nav_item_down);
            up.setEnabled(i > 0);
            up.setAlpha(i > 0 ? 1 : 0.3f);
            down.setEnabled(i < order.size() - 1);
            down.setAlpha(i < order.size() - 1 ? 1 : 0.3f);
            up.setOnClickListener(view -> move(order, index, index - 1));
            down.setOnClickListener(view -> move(order, index, index + 1));
            rows.addView(row);
        }
    }

    private void move(List<NavItem> order, int from, int to) {
        Collections.swap(order, from, to);
        NavItem.saveOrder(prefs, order);
        show();
    }
}
