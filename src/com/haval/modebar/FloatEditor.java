package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * "Вид меню": the floating menu in its own size, page by page; a tap on a stone chooses what stands there. The way back
 * and home are the same on every page and cannot be changed.
 */
final class FloatEditor {
    /** Tiles in a row of the window with the functions. */
    private static final int COLUMNS = 6;
    /** By MenuSkin.Side. */
    private static final int[] SIDES = {R.id.float_left, R.id.float_free, R.id.float_right};

    private final Activity activity;
    private final SharedPreferences prefs;
    private final LinearLayout themes;
    private final MenuEditor editor;
    private final Button widget;
    private final View main;
    private final View apps;
    private final View radio;
    /** MAIN, APPS or RADIO: the others have nothing to choose. */
    private FloatMenu.Page page = FloatMenu.Page.MAIN;

    FloatEditor(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        themes = activity.findViewById(R.id.float_themes);
        for (MenuTheme theme : MenuTheme.values()) {
            TextView tile = (TextView) activity.getLayoutInflater().inflate(R.layout.float_chip, themes, false);
            tile.setText(theme.title);
            tile.setOnClickListener(view -> prefs.edit().putString(Prefs.FLOAT_THEME, theme.number).apply());
            themes.addView(tile);
        }
        editor = new MenuEditor(activity, this::onTap);
        ((FrameLayout) activity.findViewById(R.id.float_editor)).addView(editor);
        main = activity.findViewById(R.id.float_page_main);
        apps = activity.findViewById(R.id.float_page_apps);
        radio = activity.findViewById(R.id.float_page_radio);
        main.setOnClickListener(view -> show(FloatMenu.Page.MAIN));
        apps.setOnClickListener(view -> show(FloatMenu.Page.APPS));
        radio.setOnClickListener(view -> show(FloatMenu.Page.RADIO));
        for (MenuSkin.Side side : MenuSkin.Side.values()) {
            activity.findViewById(SIDES[side.ordinal()]).setOnClickListener(view -> prefs.edit()
                    .putBoolean(Prefs.FLOAT_FREE, side == MenuSkin.Side.FREE)
                    .putBoolean(Prefs.FLOAT_RIGHT, side == MenuSkin.Side.RIGHT).apply());
        }
        widget = activity.findViewById(R.id.float_widget);
        widget.setOnClickListener(view -> pickWidget());
        refresh();
    }

    private void show(FloatMenu.Page page) {
        this.page = page;
        refresh();
    }

    void refresh() {
        MenuTheme theme = MenuTheme.byNumber(prefs.getString(Prefs.FLOAT_THEME, null));
        for (int i = 0; i < themes.getChildCount(); i++) {
            themes.getChildAt(i).setSelected(i == theme.ordinal());
        }
        boolean onApps = page == FloatMenu.Page.APPS;
        boolean onRadio = page == FloatMenu.Page.RADIO;
        main.setSelected(!onApps && !onRadio);
        apps.setSelected(onApps);
        radio.setSelected(onRadio);
        ((TextView) activity.findViewById(R.id.float_editor_hint)).setText(onApps ? R.string.float_apps_hint
                : onRadio ? R.string.float_radio_hint : R.string.float_editor_hint);
        editor.show(theme, onApps ? appItems() : onRadio ? radioItems() : mainItems(), FloatMenu.isRight(prefs));
        for (MenuSkin.Side side : MenuSkin.Side.values()) {
            activity.findViewById(SIDES[side.ordinal()]).setSelected(side == FloatMenu.side(prefs));
        }
        widget.setText(activity.getString(R.string.float_widget, activity.getString(Stone.widget(prefs).title)));
    }

    // ----- the stones, with values as an example -----

    private List<MenuItem> mainItems() {
        List<MenuItem> items = new ArrayList<>();
        Stone[] stones = Stone.chosen(prefs);
        for (int i = 0; i < stones.length; i++) {
            Stone stone = stones[i];
            CarButton button = stone == null ? null : stone.button;
            MenuItem item = new MenuItem(MenuItem.Role.STONE, stone == null ? MenuItem.Kind.EMPTY
                    : button == null ? MenuItem.Kind.PLAIN : FloatMenu.kind(button), direction -> {});
            item.slot = i;
            if (stone != null) {
                item.icon = icon(stone.icon);
                item.about = button == null ? FloatMenu.about(stone.page) : FloatMenu.about(button);
            }
            if (button != null) {
                item.name = FloatMenu.whose(activity, button);
                item.on = button.kind == CarButton.Kind.LEVEL || button == CarButton.AUTO;
                item.value = button == CarButton.TEMP_DRIVER ? "21.5°" : button == CarButton.TEMP_PASSENGER ? "22°"
                        : button.kind == CarButton.Kind.STEP ? button == CarButton.FAN ? "3" : "12"
                        : button.kind == CarButton.Kind.LEVEL ? "2" : null;
                if (button.kind == CarButton.Kind.ROUND) {
                    FloatMenu.showRound(prefs, item, 2, activity.getString(button.names[1]));
                }
            } else if (stone != null && stone.page == FloatMenu.Page.MODES) {
                item.name = activity.getString(DriveMode.SPORT.title);
                item.icon = icon(IconPack.byNumber(prefs.getString(BarPrefs.MODES.iconPack, null))
                        .icon(DriveMode.SPORT));
            } else if (stone != null && stone.page == FloatMenu.Page.CLIMATE) {
                item.value = "3";
            } else if (stone != null && stone.page == FloatMenu.Page.RADIO) {
                item.value = "105,4";
            }
            if (stone != null) {
                FloatMenu.addName(activity, prefs, item, stone);
            }
            items.add(item);
        }
        return withPair(items);
    }

    private List<MenuItem> appItems() {
        List<MenuItem> items = new ArrayList<>();
        List<String> apps = Stone.apps(activity, prefs);
        for (int i = 0; i <= apps.size(); i++) {
            boolean free = i == apps.size();
            MenuItem item = new MenuItem(MenuItem.Role.APP, free ? MenuItem.Kind.EMPTY : MenuItem.Kind.PLAIN,
                    direction -> {});
            item.slot = i;
            item.of = apps.size() + 1;
            item.icon = free ? null : Apps.icon(activity, apps.get(i));
            item.ownColours = true;
            item.name = free ? activity.getString(R.string.app_add) : Apps.label(activity, apps.get(i));
            items.add(item);
        }
        return withPair(items);
    }

    private static Radio radio() {
        ModeBarService service = ModeBarService.running();
        return service == null ? null : service.radio();
    }

    /** With the service stopped only what the user has chosen here is known. */
    private Radio.Station[] stations() {
        Radio radio = radio();
        return radio != null ? radio.places() : Radio.places(prefs, java.util.Collections.emptyList());
    }

    private List<MenuItem> radioItems() {
        List<MenuItem> items = new ArrayList<>();
        Radio radio = radio();
        MenuItem centre = new MenuItem(MenuItem.Role.CENTRE, MenuItem.Kind.STEP, direction -> {});
        centre.about = MenuItem.About.RADIO;
        centre.arrows = true;
        centre.value = Radio.text(radio == null ? 0 : radio.freq());
        centre.name = radio == null ? null : FloatMenu.orNull(radio.name());
        items.add(centre);
        Radio.Station[] places = stations();
        for (int i = 0; i < places.length; i++) {
            MenuItem item = new MenuItem(MenuItem.Role.AROUND, places[i] != null ? MenuItem.Kind.PLAIN
                    : MenuItem.Kind.EMPTY, direction -> {});
            item.slot = i;
            item.of = FloatMenu.RADIO_RING;
            if (places[i] != null) {
                item.about = MenuItem.About.STATION;
                item.value = Radio.text(places[i].freq);
                item.name = FloatMenu.orNull(radio == null ? places[i].name : radio.nameOf(places[i].freq));
            }
            items.add(item);
        }
        for (MenuItem.Role role : new MenuItem.Role[] {MenuItem.Role.SEEK_DOWN, MenuItem.Role.SEEK_UP,
                MenuItem.Role.PAUSE}) {
            MenuItem item = new MenuItem(role, role == MenuItem.Role.PAUSE ? MenuItem.Kind.PLAIN : MenuItem.Kind.SWITCH,
                    direction -> {});
            item.icon = icon(role == MenuItem.Role.PAUSE ? R.drawable.ic_car_pause : R.drawable.ic_search);
            items.add(item);
        }
        return withPair(items);
    }

    private List<MenuItem> withPair(List<MenuItem> items) {
        for (MenuItem.Role role : new MenuItem.Role[] {MenuItem.Role.BACK, MenuItem.Role.HOME}) {
            MenuItem item = new MenuItem(role, MenuItem.Kind.PLAIN, direction -> {});
            item.icon = icon(role == MenuItem.Role.BACK ? R.drawable.ic_car_back : R.drawable.ic_car_home);
            items.add(item);
        }
        return items;
    }

    private Drawable icon(int id) {
        return activity.getDrawable(id).mutate();
    }

    // ----- a tap -----

    private void onTap(MenuItem item) {
        if (item.role == MenuItem.Role.BACK || item.role == MenuItem.Role.HOME) {
            Toast.makeText(activity, R.string.stone_fixed, Toast.LENGTH_LONG).show();
        } else if (page == FloatMenu.Page.RADIO) {
            if (item.role != MenuItem.Role.AROUND) {
                Toast.makeText(activity, item.role == MenuItem.Role.CENTRE ? R.string.radio_middle
                        : R.string.radio_buttons, Toast.LENGTH_LONG).show();
            } else {
                StationDialog.open(activity, prefs, radio(), stations(), item.slot);
            }
        } else if (page == FloatMenu.Page.APPS) {
            List<String> apps = Stone.apps(activity, prefs);
            if (item.kind == MenuItem.Kind.EMPTY) {
                AppPicker.open(activity, R.string.app_add_title, apps,
                        app -> Stone.chooseApp(activity, prefs, null, app), 0, null);
                return;
            }
            String now = apps.get(item.slot);
            AppPicker.open(activity, R.string.stone_app_title, java.util.Collections.emptyList(),
                    app -> Stone.chooseApp(activity, prefs, now, app), R.string.app_remove,
                    () -> Stone.chooseApp(activity, prefs, now, null));
        } else {
            pick(item.slot);
        }
    }

    /** The pages at the top, the functions below them. */
    private void pick(int place) {
        Stone now = Stone.chosen(prefs)[place];
        pick(R.string.stone_title, R.string.stone_pages, Stone.pages(), now, stone -> Stone.choose(prefs, place, stone),
                true);
    }

    private void pickWidget() {
        pick(R.string.widget_title, R.string.widget_common, Stone.widgets(), Stone.widget(prefs),
                stone -> prefs.edit().putString(Prefs.FLOAT_WIDGET, stone.id).apply(), false);
    }

    private void pick(int title, int firstTitle, List<Stone> first, Stone now, Consumer<Stone> onChosen,
            boolean mayBeFree) {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = dp(20);
        column.setPadding(side, 0, side, dp(4));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(column);
        AlertDialog.Builder builder = Dialogs.builder(activity, activity.getString(title))
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null);
        if (mayBeFree) {
            builder.setNeutralButton(R.string.stone_none, (d, which) -> onChosen.accept(null));
        }
        AlertDialog dialog = builder.create();
        addTiles(column, firstTitle, first, now, onChosen, dialog);
        addTiles(column, R.string.stone_functions, Stone.functions(), now, onChosen, dialog);
        addTiles(column, R.string.stone_sound, Stone.sound(), now, onChosen, dialog);
        Dialogs.show(activity, dialog, Dialogs.WIDE);
    }

    private void addTiles(ViewGroup column, int title, List<Stone> stones, Stone now,
            Consumer<Stone> onChosen, AlertDialog dialog) {
        TextView heading = new TextView(activity);
        heading.setText(title);
        heading.setTextColor(activity.getColor(R.color.text_dim));
        heading.setTextSize(16);
        heading.setPadding(dp(6), dp(6), 0, dp(4));
        column.addView(heading);
        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(COLUMNS);
        for (Stone stone : stones) {
            LinearLayout tile = new LinearLayout(activity);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(6), dp(12), dp(6), dp(6));
            tile.setBackgroundResource(R.drawable.choice);
            tile.setSelected(stone == now);
            tile.setContentDescription(activity.getString(stone.title));
            ImageView picture = new ImageView(activity);
            picture.setImageResource(stone.icon);
            picture.setImageTintList(ColorStateList.valueOf(activity.getColor(R.color.text)));
            tile.addView(picture, new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView name = new TextView(activity);
            name.setText(stone.title);
            name.setTextColor(activity.getColor(R.color.text));
            name.setTextSize(15);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setPadding(0, dp(6), 0, 0);
            tile.addView(name);
            tile.setOnClickListener(view -> {
                onChosen.accept(stone);
                dialog.dismiss();
            });
            GridLayout.LayoutParams cell = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1));
            cell.width = 0;
            cell.height = dp(106);
            cell.setMargins(dp(4), dp(4), dp(4), dp(4));
            grid.addView(tile, cell);
        }
        // A short row keeps the width of its tiles.
        for (int i = stones.size(); i % COLUMNS != 0; i++) {
            GridLayout.LayoutParams cell = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1));
            cell.width = 0;
            cell.height = 1;
            cell.setMargins(dp(4), 0, dp(4), 0);
            grid.addView(new View(activity), cell);
        }
        column.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
