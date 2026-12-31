package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** The station of one stone on the radio page: its frequency, the user's own name for it, or one the car has found. */
final class StationDialog {
    private static final int COLUMNS = 5;

    private StationDialog() {}

    /** @param radio null while the service is not running */
    static void open(Activity activity, SharedPreferences prefs, Radio radio, Radio.Station[] places, int place) {
        LinearLayout column = (LinearLayout) activity.getLayoutInflater().inflate(R.layout.station_dialog, null);
        EditText freq = column.findViewById(R.id.station_freq);
        EditText name = column.findViewById(R.id.station_name);
        if (places[place] != null) {
            freq.setText(Radio.text(places[place].freq));
            name.setText(places[place].name);
        }
        fill(activity, column.findViewById(R.id.station_list), radio, station -> {
            freq.setText(Radio.text(station.freq));
            name.setText(radio.nameOf(station.freq));
        });
        List<Radio.Station> found = radio == null ? java.util.Collections.emptyList() : radio.found();
        ((TextView) column.findViewById(R.id.station_found)).setText(
                found.isEmpty() ? R.string.station_none : R.string.station_found);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(column);
        AlertDialog dialog = Dialogs.builder(activity, activity.getString(R.string.station_title))
                .setView(scroll)
                .setPositiveButton(R.string.station_save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.stone_none, (d, which) -> Radio.put(prefs, places, place, null))
                .create();
        Dialogs.show(activity, dialog, Dialogs.WIDE);
        // Not through the builder: with a wrong frequency the window has to stay.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int khz = parse(freq.getText().toString());
            if (khz == 0) {
                Toast.makeText(activity, R.string.station_wrong, Toast.LENGTH_LONG).show();
                return;
            }
            Radio.put(prefs, places, place, new Radio.Station(khz, name.getText().toString()));
            dialog.dismiss();
        });
    }

    /** "105,4" or "105.4" in kHz, 0 if it is no frequency of the band. */
    static int parse(String text) {
        try {
            // The radio goes in steps of 100 kHz.
            int khz = Math.round(Float.parseFloat(text.trim().replace(',', '.')) * 10) * 100;
            return khz >= Radio.LOWEST && khz <= Radio.HIGHEST ? khz : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void fill(Activity activity, GridLayout grid, Radio radio,
            java.util.function.Consumer<Radio.Station> onChosen) {
        if (radio == null) {
            return;
        }
        grid.setColumnCount(COLUMNS);
        for (Radio.Station station : radio.found()) {
            TextView tile = new TextView(activity);
            String name = radio.nameOf(station.freq);
            tile.setText(name.isEmpty() ? Radio.text(station.freq) : Radio.text(station.freq) + "\n" + name);
            tile.setTextColor(activity.getColor(R.color.text));
            tile.setTextSize(17);
            tile.setMaxLines(2);
            tile.setGravity(Gravity.CENTER);
            tile.setBackgroundResource(R.drawable.cell);
            tile.setOnClickListener(view -> onChosen.accept(station));
            add(activity, grid, tile, dp(activity, 64));
        }
        // A short row keeps the width of its tiles.
        for (int i = radio.found().size(); i % COLUMNS != 0; i++) {
            add(activity, grid, new View(activity), 1);
        }
    }

    private static void add(Activity activity, GridLayout grid, View view, int height) {
        GridLayout.LayoutParams cell = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, GridLayout.TOP),
                GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1));
        cell.width = 0;
        cell.height = height;
        int gap = dp(activity, 4);
        cell.setMargins(gap, gap, gap, gap);
        grid.addView(view, cell);
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
