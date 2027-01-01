package com.haval.modebar;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * The floating menu: a handle at the edge of the screen or anywhere on it and, after a tap on it, the climate, the seats, the drive
 * modes, the volumes, the radio and the apps, over whatever is on screen, Android Auto and CarPlay too. This class knows what is
 * on the menu; what the user has put on it is in Stone, the looks are in a MenuSkin.
 */
final class FloatMenu {
    enum Page { MAIN, CLIMATE, SEATS, MODES, APPS, VOLUME, RADIO }

    private static final int MARGIN = 8;
    /** A handle let go this near to the left or the right edge goes to it. */
    private static final int STICK = 40;
    private static final long MINUTE_MS = 60_000;
    /** The stations take six of these places around the middle; under the others are the search and the pause. */
    static final int RADIO_RING = 8;
    /** From GWM's WindowManager: a window with it does not make CarPlay give the screen away (read in its code). */
    private static final int GWM_ABOVE_CARPLAY = 512;

    /** What the menu asks of the rest of the app. */
    interface Host {
        /** To the car's own home screen. */
        void home();
    }

    private final Context context;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final Handler handler;
    private final CarControls controls;
    private final ModeButtons modes;
    private final SeatButtons seats;
    private final Radio radio;
    private final Host host;
    private final Runnable closeIdle = this::close;
    private final Runnable minute = this::refresh;
    private MenuTheme theme;
    private MenuSkin skin;
    private MenuViews.Handle handle;
    private LayoutParams handleParams;
    private MenuViews.Menu menu;
    private LayoutParams menuParams;
    /** The list of apps to choose a new stone from, or null. */
    private AlertDialog picker;
    private Page page = Page.MAIN;
    private final Point screen = new Point();
    private int frameLeft;
    private int frameRight;
    private boolean hidden;
    private String foreground;
    private boolean flagTold;

    FloatMenu(Context context, WindowManager windows, SharedPreferences prefs, Handler handler, CarControls controls,
            ModeButtons modes, SeatButtons seats, Radio radio, Host host) {
        this.context = context;
        this.windows = windows;
        this.prefs = prefs;
        this.handler = handler;
        this.controls = controls;
        this.modes = modes;
        this.seats = seats;
        this.radio = radio;
        this.host = host;
    }

    /**
     * @param hidden the camera or the shade is on screen
     * @param foreground package of the app on screen, or null
     */
    void update(boolean hidden, String foreground, int frameLeft, int frameRight) {
        this.hidden = hidden;
        this.foreground = foreground;
        this.frameLeft = Math.max(0, frameLeft);
        this.frameRight = frameRight;
        windows.getDefaultDisplay().getRealSize(screen);
        MenuTheme wanted = MenuTheme.byNumber(prefs.getString(Prefs.FLOAT_THEME, null));
        if (wanted != theme) {
            removeAll();
            theme = wanted;
            skin = wanted.create(context);
        }
        if (hidden || !Prefs.flag(prefs, Prefs.FLOAT_MENU)
                || foreground != null && prefs.getStringSet(Prefs.FLOAT_HIDDEN_IN, java.util.Collections.emptySet())
                .contains(foreground)) {
            removeAll();
            return;
        }
        if (handle == null) {
            handle = new MenuViews.Handle(context, new Carry());
            handleParams = params("FloatMenuHandle", 0);
        }
        if (!handle.isCarried()) {
            MenuSkin.Side side = side(prefs);
            sizeHandle(side);
            int room = frameRight - this.frameLeft - handleParams.width;
            putHandle(side == MenuSkin.Side.LEFT ? this.frameLeft : side == MenuSkin.Side.RIGHT ? this.frameLeft + room
                    : this.frameLeft + Math.round(room * Prefs.number(prefs, Prefs.FLOAT_X) / 1000f));
            handleParams.y = (screen.y - handleParams.height) * Prefs.number(prefs, Prefs.FLOAT_Y) / 1000;
            attach(handle, handleParams);
        }
        if (menu != null) {
            placeMenu();
        }
        refresh();
    }

    static MenuSkin.Side side(SharedPreferences prefs) {
        return Prefs.flag(prefs, Prefs.FLOAT_FREE) ? MenuSkin.Side.FREE
                : Prefs.flag(prefs, Prefs.FLOAT_RIGHT) ? MenuSkin.Side.RIGHT : MenuSkin.Side.LEFT;
    }

    /** Whether the menu is the mirrored one: it opens towards the middle of the screen. */
    static boolean isRight(SharedPreferences prefs) {
        return Prefs.flag(prefs, Prefs.FLOAT_FREE) ? Prefs.number(prefs, Prefs.FLOAT_X) > 500
                : Prefs.flag(prefs, Prefs.FLOAT_RIGHT);
    }

    private boolean isRight() {
        return isRight(prefs);
    }

    private void sizeHandle(MenuSkin.Side side) {
        float scale = scale();
        handleParams.width = Math.round(skin.handleWidth(side) * scale);
        handleParams.height = Math.round(skin.handleHeight() * scale);
        handle.set(skin, scale, side);
    }

    /** The left end of the handle's window, from the left edge of the screen. */
    private void putHandle(int left) {
        handleParams.x = ModeBarService.fromRight(left, handleParams.width, frameRight);
    }

    private int handleLeft() {
        return frameRight - handleParams.x - handleParams.width;
    }

    /** Something the menu shows has changed. */
    void refresh() {
        if (handle == null) {
            return;
        }
        handle.show(widget());
        handle.setVisibility(menu == null ? View.VISIBLE : View.INVISIBLE);
        if (menu != null) {
            menu.show(items(), isRight());
        }
    }

    void close() {
        handler.removeCallbacks(closeIdle);
        if (menu != null) {
            windows.removeViewImmediate(menu);
            menu = null;
            page = Page.MAIN;
            refresh();
        }
    }

    void removeAll() {
        close();
        if (picker != null) {
            picker.dismiss();
            picker = null;
        }
        handler.removeCallbacks(minute);
        if (handle != null) {
            if (handle.getParent() != null) {
                windows.removeViewImmediate(handle);
            }
            handle = null;
        }
    }

    boolean isOpen() {
        return menu != null;
    }

    private void open() {
        if (menu != null) {
            return;
        }
        menu = new MenuViews.Menu(context, new MenuViews.Menu.Listener() {
            @Override
            public void onTouch() {
                handler.removeCallbacks(closeIdle);
                handler.postDelayed(closeIdle, Prefs.number(prefs, Prefs.FLOAT_CLOSE) * 1000L);
            }

            @Override
            public void onOutside() {
                close();
            }
        });
        // The touch goes to the app below as well: one tap closes the menu and does what it was meant for.
        menuParams = params("FloatMenu", LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        menu.show(items(), isRight());
        placeMenu();
        int left = frameRight - menuParams.x - menuParams.width;
        menu.appear(handleLeft() + skin.handleMiddle(side(prefs)) * scale() - left,
                handleParams.y + handleParams.height / 2f - menuParams.y);
        handler.postDelayed(closeIdle, Prefs.number(prefs, Prefs.FLOAT_CLOSE) * 1000L);
        refresh();
    }

    private void placeMenu() {
        float scale = scale();
        menuParams.width = Math.round(skin.width() * scale);
        menuParams.height = Math.round(skin.height() * scale);
        // The side menu, where there is one, is not covered.
        int least = frameLeft + MARGIN;
        int most = Math.max(least, frameRight - menuParams.width - MARGIN);
        MenuSkin.Side side = side(prefs);
        int left = side == MenuSkin.Side.LEFT ? least : side == MenuSkin.Side.RIGHT ? most
                : Math.round(handleLeft() + (skin.handleMiddle(side) - skin.mainMiddle(isRight())) * scale);
        menuParams.x = ModeBarService.fromRight(Math.max(least, Math.min(most, left)), menuParams.width, frameRight);
        int middle = handleParams.y + handleParams.height / 2;
        menuParams.y = Math.max(MARGIN, Math.min(screen.y - menuParams.height - MARGIN, middle - menuParams.height / 2));
        menu.set(skin, scale);
        attach(menu, menuParams);
    }

    /** As large as the settings are on this car, times the user's own size, and never higher than the screen. */
    private float scale() {
        float wanted = CarModel.current().settingsScale * Prefs.number(prefs, Prefs.FLOAT_SIZE) / 100f;
        return Math.min(wanted, (screen.y - 2f * MARGIN) / skin.height());
    }

    private LayoutParams params(String title, int flags) {
        LayoutParams params = ModeBarService.overlay(0, 0,
                LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_LAYOUT_NO_LIMITS | flags);
        params.gravity = ModeBarService.FROM_RIGHT;
        params.setTitle(title);
        String result = aboveCarPlay(params);
        if (!flagTold) {
            flagTold = true;
            DiagLog.add("Плавающее меню, отметка окна «поверх CarPlay»: " + result);
        }
        return params;
    }

    /** Returns what came of it, for the log. */
    static String aboveCarPlay(LayoutParams params) {
        try {
            Class.forName("android.util.WindowManagerUtil")
                    .getMethod("addGwmFlags", LayoutParams.class, int.class).invoke(null, params, GWM_ABOVE_CARPLAY);
            return "поставлена";
        } catch (ReflectiveOperationException | LinkageError e) {
            return "недоступна: " + e;
        }
    }

    private void attach(View view, ViewGroup.LayoutParams params) {
        if (view.getParent() == null) {
            windows.addView(view, params);
        } else {
            windows.updateViewLayout(view, params);
        }
    }

    // ----- what is on the handle -----

    /** Only to look at: a tap on the handle opens the menu, whatever it shows. */
    private MenuItem widget() {
        handler.removeCallbacks(minute);
        Stone stone = Stone.widget(prefs);
        if (stone.button != null) {
            MenuItem item = car(new ArrayList<>(), MenuItem.Role.STONE, stone.button);
            item.ready |= controls.isOff(stone.button);
            if (stone.button == CarButton.FAN) {
                // Its own icon is that of the button "more".
                item.icon = icon(R.drawable.ic_car_fan);
            }
            return item;
        }
        MenuItem item = new MenuItem(MenuItem.Role.STONE, MenuItem.Kind.PLAIN, direction -> {});
        if (stone == Stone.CLOCK) {
            item.value = DateFormat.getTimeFormat(context).format(new Date());
            handler.postDelayed(minute, MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + 20);
        } else if (stone.page == Page.MODES) {
            showMode(item, modes.shown());
            item.about = MenuItem.About.MODES;
        } else if (stone.page == Page.RADIO) {
            item.about = MenuItem.About.PAGE;
            if (radio.isPlaying() && radio.freq() > 0) {
                item.value = Radio.text(radio.freq());
                item.name = orNull(radio.name());
            } else {
                item.icon = icon(stone.icon);
            }
        } else {
            item.icon = icon(stone.icon);
        }
        return item;
    }

    // ----- what is on the menu -----

    private List<MenuItem> items() {
        List<MenuItem> items = new ArrayList<>();
        switch (page) {
            case MAIN:
                fillMain(items);
                break;
            case CLIMATE:
                car(items, MenuItem.Role.CENTRE, CarButton.FAN);
                around(items, CarButton.AC, CarButton.RECIRCULATION, CarButton.FRONT_BLOW, CarButton.FRONT_HEAT,
                        CarButton.REAR_HEAT, CarButton.SYNC, CarButton.CLIMATE_POWER);
                break;
            case SEATS:
                car(items, MenuItem.Role.CENTRE, CarButton.HEAT_DRIVER);
                int[] icons = SeatPack.byNumber(prefs.getString(BarPrefs.SEATS.iconPack, null)).icons();
                for (SeatSlot slot : SeatSlot.values()) {
                    MenuItem place = item(items, MenuItem.Role.AROUND, MenuItem.Kind.PLAIN,
                            direction -> seats.recall(slot));
                    place.icon = icon(icons[slot.ordinal()]);
                    place.ready = seats.isReady();
                }
                around(items, CarButton.VENT_PASSENGER, CarButton.HEAT_PASSENGER, CarButton.HEAT_WHEEL,
                        CarButton.VENT_DRIVER);
                break;
            case MODES:
                fillModes(items);
                break;
            case VOLUME:
                fillVolumes(items);
                break;
            case RADIO:
                fillRadio(items);
                break;
            default:
                fillApps(items);
                break;
        }
        if (page != Page.RADIO) {
            number(items, MenuItem.Role.AROUND);
        }
        item(items, MenuItem.Role.BACK, MenuItem.Kind.PLAIN, direction -> back()).icon = icon(R.drawable.ic_car_back);
        item(items, MenuItem.Role.HOME, MenuItem.Kind.PLAIN, direction -> {
            close();
            host.home();
        }).icon = icon(R.drawable.ic_car_home);
        return items;
    }

    /** From the first page there is nothing to go back to but the screen under the menu. */
    private void back() {
        if (page == Page.MAIN) {
            close();
        } else {
            go(Page.MAIN);
        }
    }

    private static void number(List<MenuItem> items, MenuItem.Role role) {
        int count = 0;
        for (MenuItem item : items) {
            if (item.role == role) {
                item.slot = count++;
            }
        }
        for (MenuItem item : items) {
            if (item.role == role) {
                item.of = count;
            }
        }
    }

    private void fillMain(List<MenuItem> items) {
        Stone[] stones = Stone.chosen(prefs);
        for (int i = 0; i < stones.length; i++) {
            if (stones[i] == null) {
                continue;
            }
            Page to = stones[i].page;
            MenuItem item;
            if (to == null) {
                item = car(items, MenuItem.Role.STONE, stones[i].button);
            } else {
                item = item(items, MenuItem.Role.STONE, MenuItem.Kind.PLAIN, direction -> go(to));
                item.icon = icon(stones[i].icon);
                if (to == Page.MODES) {
                    showMode(item, modes.shown());
                }
                item.about = about(to);
                if (to == Page.CLIMATE) {
                    item.value = controls.text(CarButton.FAN);
                } else if (to == Page.RADIO && radio.isPlaying() && radio.freq() > 0) {
                    item.value = Radio.text(radio.freq());
                }
            }
            addName(context, prefs, item, stones[i]);
            item.slot = i;
        }
    }

    /**
     * The name of a section on its stone; what stood there by name, a drive mode, becomes the value over it. AUTO says
     * that it is the climate's, the other functions have no such name.
     */
    static void addName(Context context, SharedPreferences prefs, MenuItem item, Stone stone) {
        if (stone.button == CarButton.AUTO) {
            item.name = Prefs.flag(prefs, Prefs.FLOAT_NAMES) ? context.getString(R.string.tab_climate) : null;
        } else if (stone.page != null && Prefs.flag(prefs, Prefs.FLOAT_NAMES)) {
            if (item.name != null) {
                item.value = item.name;
            }
            item.name = context.getString(stone.page == Page.MODES ? R.string.stone_modes : stone.title);
        }
    }

    /** The colour of the stone that leads to a page; the seats are as light as what is on. */
    static MenuItem.About about(Page page) {
        return page == Page.MODES ? MenuItem.About.MODES : page == Page.APPS ? MenuItem.About.APPS
                : page == Page.SEATS ? null : MenuItem.About.PAGE;
    }

    /** The present mode in the middle, the others around it; a tap on one of them leads back to the first page. */
    private void fillModes(List<MenuItem> items) {
        DriveMode now = modes.shown();
        MenuItem centre = item(items, MenuItem.Role.CENTRE, MenuItem.Kind.PLAIN, direction -> go(Page.MAIN));
        centre.about = MenuItem.About.MODES;
        showMode(centre, now);
        for (DriveMode mode : CarModel.current().modes) {
            if (mode != now) {
                showMode(item(items, MenuItem.Role.AROUND, MenuItem.Kind.PLAIN, direction -> {
                    modes.choose(mode);
                    go(Page.MAIN);
                }), mode);
            }
        }
    }

    private void showMode(MenuItem item, DriveMode mode) {
        item.name = mode == null ? "–" : context.getString(mode.title);
        item.icon = mode == null ? icon(R.drawable.ic_tab_modes)
                : icon(IconPack.byNumber(prefs.getString(BarPrefs.MODES.iconPack, null)).icon(mode));
        item.ready = mode != null;
    }

    /** The user's apps and after them a free stone for one more. */
    private void fillApps(List<MenuItem> items) {
        for (String app : Stone.apps(context, prefs)) {
            MenuItem item = item(items, MenuItem.Role.APP, MenuItem.Kind.PLAIN, direction -> {
                close();
                Apps.launch(context, app);
            });
            item.icon = Apps.icon(context, app);
            item.ownColours = true;
            item.name = Apps.label(context, app);
        }
        item(items, MenuItem.Role.APP, MenuItem.Kind.EMPTY, direction -> addApp()).name =
                context.getString(R.string.app_add);
        number(items, MenuItem.Role.APP);
    }

    /** The menu makes way for the list and comes back with the new stone on it. */
    private void addApp() {
        close();
        picker = AppPicker.openOver(context, R.string.app_add_title, Stone.apps(context, prefs), app -> {
            Stone.chooseApp(context, prefs, null, app);
            if (handle != null) {
                page = Page.APPS;
                open();
            }
        });
    }

    private void fillVolumes(List<MenuItem> items) {
        for (CarButton button : CarButton.VOLUMES) {
            MenuItem item = item(items, MenuItem.Role.WHEEL, MenuItem.Kind.WHEEL, direction -> {});
            item.icon = icon(button.icon());
            item.name = context.getString(button.shortTitle());
            item.value = controls.text(button);
            item.ready = controls.isBright(button);
            item.least = controls.least(button);
            item.most = controls.most(button);
            item.number = controls.whole(button);
            item.turned = item.number;
            item.roll = number -> controls.roll(button, number);
        }
        number(items, MenuItem.Role.WHEEL);
        if (!controls.isAbsent(CarButton.DTS)) {
            car(items, MenuItem.Role.BELOW, CarButton.DTS);
        }
    }

    /** What is heard in the middle, the user's stations around it, then the search and the pause. */
    private void fillRadio(List<MenuItem> items) {
        MenuItem centre = item(items, MenuItem.Role.CENTRE, MenuItem.Kind.STEP, radio::step);
        centre.about = MenuItem.About.RADIO;
        centre.arrows = true;
        centre.hold = radio::save;
        centre.value = Radio.text(radio.freq());
        centre.name = radio.isSeeking() ? context.getString(R.string.radio_seeking) : orNull(radio.name());
        if (centre.name == null && radio.freq() > 0 && !radio.isSaved()) {
            centre.name = context.getString(R.string.radio_hold);
        }
        Radio.Station[] places = radio.places();
        for (int i = 0; i < places.length; i++) {
            int place = i;
            Radio.Station station = places[i];
            MenuItem item = item(items, MenuItem.Role.AROUND,
                    station == null ? MenuItem.Kind.EMPTY : MenuItem.Kind.PLAIN, direction -> {
                        if (station == null) {
                            radio.saveAt(place);
                        } else {
                            radio.tune(station.freq);
                        }
                    });
            item.slot = i;
            item.of = RADIO_RING;
            if (station != null) {
                item.about = MenuItem.About.STATION;
                item.value = Radio.text(station.freq);
                item.name = orNull(radio.nameOf(station.freq));
                item.on = station.freq == radio.freq() && !radio.isSeeking();
                item.hold = () -> radio.saveAt(place);
            }
        }
        for (int way : new int[] {-1, 1}) {
            MenuItem search = item(items, way < 0 ? MenuItem.Role.SEEK_DOWN : MenuItem.Role.SEEK_UP,
                    MenuItem.Kind.SWITCH, direction -> radio.seek(way));
            search.icon = icon(R.drawable.ic_search);
            search.on = radio.isSeeking(way);
        }
        item(items, MenuItem.Role.PAUSE, MenuItem.Kind.PLAIN, direction -> radio.toggle()).icon =
                icon(radio.isPlaying() ? R.drawable.ic_car_pause : R.drawable.ic_car_play);
    }

    static String orNull(String text) {
        return text.isEmpty() ? null : text;
    }

    private void go(Page to) {
        page = to;
        refresh();
    }

    private MenuItem item(List<MenuItem> items, MenuItem.Role role, MenuItem.Kind kind, MenuItem.Tap tap) {
        MenuItem item = new MenuItem(role, kind, tap);
        items.add(item);
        return item;
    }

    /** Those the car says it has. */
    private void around(List<MenuItem> items, CarButton... buttons) {
        for (CarButton button : buttons) {
            if (!controls.isAbsent(button)) {
                car(items, MenuItem.Role.AROUND, button);
            }
        }
    }

    /** A function of the car. */
    private MenuItem car(List<MenuItem> items, MenuItem.Role role, CarButton button) {
        MenuItem item = item(items, role, kind(button), direction -> controls.touch(button, direction));
        item.icon = icon(button.icon());
        item.about = about(button);
        item.on = controls.isBright(button);
        item.ready = controls.value(button) != null;
        switch (button.kind) {
            case STEP:
                item.ready = item.on && !controls.isOff(button);
                item.name = whose(context, button);
                item.value = item.name == null ? controls.text(button) : temperature(button);
                break;
            case LEVEL:
                item.value = String.valueOf(controls.level(button));
                item.name = whose(context, button);
                break;
            case ROUND:
                showRound(prefs, item, controls.level(button), controls.word(button));
                item.ready = item.on;
                break;
            default:
                break;
        }
        if (button == CarButton.BRAKE) {
            item.name = context.getString(R.string.brake_short);
            item.about = controls.isBrakeOff() ? MenuItem.About.DANGER : null;
            item.hold = controls::holdBrake;
        }
        return item;
    }

    /** Which of its values a ROUND is at: the letter on the icon or the dots under it, as the user wants. */
    static void showRound(SharedPreferences prefs, MenuItem item, int level, String word) {
        if (Prefs.flag(prefs, Prefs.STEER_DOTS)) {
            item.dots = level;
        } else {
            item.letter = LetterIcon.first(word);
        }
    }

    static MenuItem.Kind kind(CarButton button) {
        switch (button.kind) {
            case STEP:
                return MenuItem.Kind.STEP;
            case LEVEL:
                return MenuItem.Kind.LEVEL;
            case ROUND:
                return MenuItem.Kind.PLAIN;
            default:
                return MenuItem.Kind.SWITCH;
        }
    }

    static MenuItem.About about(CarButton button) {
        return button == CarButton.TEMP_DRIVER ? MenuItem.About.DRIVER
                : button == CarButton.TEMP_PASSENGER ? MenuItem.About.PASSENGER
                : button.kind == CarButton.Kind.ROUND ? MenuItem.About.PAGE : null;
    }

    /** The word under a temperature or the picture of a seat, null for anything else. */
    static String whose(Context context, CarButton button) {
        switch (button) {
            case TEMP_DRIVER:
            case HEAT_DRIVER:
            case VENT_DRIVER:
                return context.getString(R.string.stone_driver);
            case TEMP_PASSENGER:
            case HEAT_PASSENGER:
            case VENT_PASSENGER:
                return context.getString(R.string.stone_passenger);
            default:
                return null;
        }
    }

    private String temperature(CarButton button) {
        String text = controls.text(button);
        return Character.isDigit(text.charAt(0)) ? text + "°" : text;
    }

    private Drawable icon(int id) {
        return context.getDrawable(id).mutate();
    }

    // ----- the handle under a finger -----

    private final class Carry implements MenuViews.Handle.Listener {
        private int left;
        private int top;

        @Override
        public void onTap() {
            open();
        }

        /** The whole stone comes out from behind the edge. */
        @Override
        public void onStart() {
            if (handle == null) {
                return;
            }
            float middle = handleLeft() + skin.handleMiddle(side(prefs)) * scale();
            sizeHandle(MenuSkin.Side.FREE);
            left = within(Math.round(middle - skin.handleMiddle(MenuSkin.Side.FREE) * scale()));
            top = handleParams.y;
            onMove(0, 0);
        }

        @Override
        public void onMove(float dx, float dy) {
            if (handle == null) {
                return;
            }
            putHandle(within(left + Math.round(dx)));
            handleParams.y = Math.max(0, Math.min(screen.y - handleParams.height, top + Math.round(dy)));
            windows.updateViewLayout(handle, handleParams);
        }

        private int within(int x) {
            return Math.max(frameLeft, Math.min(frameRight - handleParams.width, x));
        }

        /** Stays where it is let go, or goes to the edge that is near. */
        @Override
        public void onEnd() {
            if (handle == null) {
                return;
            }
            int before = handleLeft() - frameLeft;
            int across = Math.max(1, frameRight - frameLeft - handleParams.width);
            int down = Math.max(1, screen.y - handleParams.height);
            float near = STICK * scale();
            boolean atLeft = before <= near;
            boolean atRight = !atLeft && across - before <= near;
            prefs.edit().putBoolean(Prefs.FLOAT_FREE, !atLeft && !atRight).putBoolean(Prefs.FLOAT_RIGHT, atRight)
                    .putInt(Prefs.FLOAT_X, Math.round(before * 1000f / across))
                    .putInt(Prefs.FLOAT_Y, Math.round(handleParams.y * 1000f / down)).apply();
            // The settings may be the same as before, and then nobody calls.
            handler.post(() -> {
                if (handle != null) {
                    update(hidden, foreground, frameLeft, frameRight);
                }
            });
        }
    }
}
