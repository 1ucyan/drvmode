package com.haval.modebar;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Apps with icon, name and package, narrowed by text and by origin. */
final class AppListAdapter extends BaseAdapter {
    private final Context context;
    /** Null when the list is for picking one app and has no check marks. */
    private final Set<String> checked;
    private final Map<String, Drawable> icons = new HashMap<>();
    private final List<Apps.App> shown = new ArrayList<>();
    private List<Apps.App> all = Collections.emptyList();
    private String query = "";
    private boolean onlySystem;
    private boolean onlyUser;
    private boolean enabled = true;

    AppListAdapter(Context context, Set<String> checked) {
        this.context = context;
        this.checked = checked;
    }

    /** Checked apps come first; they keep their places while the list is open. */
    void setApps(List<Apps.App> apps) {
        all = new ArrayList<>(apps);
        if (checked != null) {
            all.sort((a, b) -> Boolean.compare(
                    checked.contains(b.packageName), checked.contains(a.packageName)));
        }
        filter();
    }

    void setQuery(String text) {
        query = text.trim().toLowerCase(Locale.getDefault());
        filter();
    }

    /** With neither or both chosen every app is shown. */
    void setOrigin(boolean system, boolean user) {
        onlySystem = system && !user;
        onlyUser = user && !system;
        filter();
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        notifyDataSetChanged();
    }

    private void filter() {
        shown.clear();
        for (Apps.App app : all) {
            boolean origin = app.system ? !onlyUser : !onlySystem;
            if (origin && (app.label.toLowerCase(Locale.getDefault()).contains(query)
                    || app.packageName.toLowerCase(Locale.ROOT).contains(query))) {
                shown.add(app);
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return shown.size();
    }

    @Override
    public Apps.App getItem(int position) {
        return shown.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public boolean areAllItemsEnabled() {
        return enabled;
    }

    @Override
    public boolean isEnabled(int position) {
        return enabled;
    }

    @Override
    public View getView(int position, View recycled, ViewGroup parent) {
        View row = recycled != null
                ? recycled : LayoutInflater.from(context).inflate(R.layout.app_row, parent, false);
        Apps.App app = getItem(position);
        ((TextView) row.findViewById(R.id.app_name)).setText(app.label);
        ((TextView) row.findViewById(R.id.app_package)).setText(app.packageName);
        ((ImageView) row.findViewById(R.id.app_icon)).setImageDrawable(
                icons.computeIfAbsent(app.packageName, name -> Apps.icon(context, name)));
        CheckBox check = row.findViewById(R.id.app_check);
        check.setVisibility(checked == null ? View.GONE : View.VISIBLE);
        check.setChecked(checked != null && checked.contains(app.packageName));
        row.setAlpha(enabled ? 1f : 0.4f);
        return row;
    }
}
