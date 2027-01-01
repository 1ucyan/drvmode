package com.haval.modebar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.CheckBox;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/** Status, switches and sizes. Changes show on the panel at once. */
public class MainActivity extends Activity {
    private static final long REFRESH_MS = 1000;
    private static final int PACKS_IN_ROW = 5;
    private static final String OPEN_TAB = "tab";
    /** Extra: show the tab with the update. */
    static final String OPEN_UPDATE = "open_update";
    private static final String DEBUG = "debug";
    /** Kept apart from the settings, which can be reset or come from a file. */
    private static final String ASKED = "service_asked";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshStatus;
    private SharedPreferences prefs;
    private static final int[] PAGES =
            {R.id.page_modes, R.id.page_seats, R.id.page_climate, R.id.page_heat, R.id.page_light,
                    R.id.page_sound, R.id.page_shortcuts, R.id.page_dock, R.id.page_float, R.id.page_nav, R.id.page_wheel,
                    R.id.page_app, R.id.page_debug};
    /** "Приложение" in PAGES. */
    private static final int APP_PAGE = 11;
    private static final int DEBUG_PAGE = 12;
    /** The sections of the status bar by their numbers in PAGES. */
    private static final BarPrefs[] BAR_PAGES =
            {BarPrefs.MODES, BarPrefs.SEATS, BarPrefs.CLIMATE, BarPrefs.HEAT, BarPrefs.LIGHT, BarPrefs.SOUND};
    /** Taps on the picture of the app, one soon after another, that bring out a page for tests of the head unit. */
    private static final int DEBUG_TAPS = 7;
    private static final long TAP_MS = 600;

    private TextView statusService;
    private View enable;
    private MenuTab menuTab;
    private AppTab appTab;
    private WheelTab wheelTab;
    private DebugTab debugTab;
    private WiperChoice wiperChoice;
    private BrakeSwitch brakeSwitch;
    private SideTabs tabs;
    private FloatEditor floatEditor;
    private TextView memoryState;
    private int taps;
    private long lastTap;
    private boolean debug;
    /** Sliders by their setting, so that one changed elsewhere, as by dragging the buttons, shows here too. */
    private final Map<String, SeekBar> sliders = new HashMap<>();
    /** A slider is being shown where it is, not moved by the user. */
    private boolean showing;
    // Kept in a field: the preferences hold their listeners weakly.
    private final SharedPreferences.OnSharedPreferenceChangeListener follow = (changed, key) -> {
        SeekBar bar = sliders.get(key);
        if (bar != null && changed.contains(key) && bar.getProgress() != Prefs.number(changed, key)) {
            bar.setProgress(Prefs.number(changed, key));
        }
        if (floatEditor != null) {
            floatEditor.refresh();
        }
    };

    /** Everything in the settings is in dp and sp, so a higher density makes all of it larger. */
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        float scale = CarModel.current().settingsScale;
        if (scale != 1) {
            Configuration larger = new Configuration();
            larger.densityDpi = Math.round(base.getResources().getConfiguration().densityDpi * scale);
            applyOverrideConfiguration(larger);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        DiagLog.init(this);
        prefs = Prefs.of(this);
        Point screen = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(screen);
        BarPrefs.migrate(this, prefs, screen.x);
        prefs.registerOnSharedPreferenceChangeListener(follow);
        setContentView(R.layout.main);
        statusService = findViewById(R.id.status_service);
        enable = findViewById(R.id.enable);
        enable.setOnClickListener(view -> openAccessibilitySettings());
        showVersion(findViewById(R.id.version));

        bindSwitch(R.id.switch_visible, Prefs.VISIBLE);
        bindSwitch(R.id.switch_menu, Prefs.MENU_BUTTON);
        bindSwitch(R.id.switch_fullscreen, Prefs.HIDE_FULLSCREEN);
        bindSwitch(R.id.switch_camera, Prefs.HIDE_CAMERA);
        bindSwitch(R.id.switch_dark, Prefs.DARK_ICONS);
        bindSwitch(R.id.switch_memory, Prefs.MODE_MEMORY);
        bindSwitch(R.id.steer_keep, Prefs.STEER_KEEP);
        bindSwitch(R.id.switch_cruise, Prefs.CRUISE_SHOW);
        bindSwitch(R.id.switch_update, Prefs.UPDATE_CHECK);
        memoryState = findViewById(R.id.memory_state);

        bindBar(BarPrefs.MODES, R.id.slider_position, R.id.slider_gap, R.id.slider_width, R.id.slider_icon,
                R.id.slider_height, R.id.reset);
        bindSeatTab();
        addCheckBox(findViewById(R.id.steer_buttons), CarButton.STEER.icon(), CarButton.STEER.title,
                CarButton.STEER.shownKey());
        fillSteerLooks(findViewById(R.id.steer_looks));
        addCheckBox(findViewById(R.id.brake_buttons), CarButton.BRAKE.icon(), R.string.brake_bar,
                CarButton.BRAKE.shownKey());
        bindSwitch(R.id.brake_tap, Prefs.BRAKE_TAP);
        bindCarTab(findViewById(R.id.page_climate), BarPrefs.CLIMATE, R.string.climate_visible, R.string.climate_text);
        bindCarTab(findViewById(R.id.page_heat), BarPrefs.HEAT, R.string.heat_visible, R.string.heat_text);
        bindCarTab(findViewById(R.id.page_light), BarPrefs.LIGHT, R.string.light_visible, R.string.light_text);
        bindCarTab(findViewById(R.id.page_sound), BarPrefs.SOUND, R.string.sound_visible, R.string.sound_text);
        bindNavTab();
        bindFloatTab();

        fillModes();
        fillPacks(BarPrefs.MODES, IconPack.values(), this::fillModes, findViewById(R.id.packs));
        fillSeats();
        fillPacks(BarPrefs.SEATS, SeatPack.values(), this::fillSeats,
                findViewById(R.id.seat_packs), findViewById(R.id.seat_packs_own));

        menuTab = new MenuTab(this, prefs);
        appTab = new AppTab(this, prefs);
        wheelTab = new WheelTab(this, prefs);
        debugTab = new DebugTab(this);
        wiperChoice = new WiperChoice(this);
        brakeSwitch = new BrakeSwitch(this);
        tabs = findViewById(R.id.tabs);
        tabs.addGroup(R.string.group_top_bar);
        tabs.add(R.drawable.ic_tab_modes, R.string.tab_modes);
        tabs.add(R.drawable.ic_tab_seat, R.string.tab_seats);
        tabs.add(R.drawable.ic_tab_climate, R.string.tab_climate);
        tabs.add(R.drawable.ic_tab_heat, R.string.tab_heat);
        tabs.add(R.drawable.ic_tab_light, R.string.tab_light);
        tabs.add(R.drawable.ic_tab_sound, R.string.tab_sound);
        tabs.addGroup(R.string.group_side_menu);
        tabs.add(R.drawable.ic_tab_shortcuts, R.string.tab_shortcuts);
        tabs.add(R.drawable.ic_tab_dock, R.string.tab_dock);
        tabs.addGroup(R.string.group_screen);
        tabs.add(R.drawable.ic_tab_float, R.string.tab_float);
        tabs.add(R.drawable.ic_tab_nav, R.string.tab_nav);
        tabs.addGroup(R.string.group_wheel);
        tabs.add(R.drawable.ic_tab_wheel, R.string.tab_wheel);
        tabs.addBottomLine();
        tabs.add(R.drawable.ic_tab_app, R.string.tab_app);
        tabs.add(R.drawable.ic_tab_debug, R.string.tab_debug);
        List<BarPrefs> pages = Arrays.asList(BAR_PAGES);
        tabs.setMovable(BarPrefs.order(prefs).stream().map(pages::indexOf).collect(Collectors.toList()),
                order -> {
                    BarPrefs.saveOrder(prefs, order.stream().map(pages::get).collect(Collectors.toList()));
                    showIndents();
                });
        debug = state != null && state.getBoolean(DEBUG);
        tabs.setShown(DEBUG_PAGE, debug);
        findViewById(R.id.logo).setOnClickListener(view -> onLogo());
        findViewById(R.id.thanks).setOnClickListener(view -> showThanks());
        tabs.setOnSelect(this::showTab);
        tabs.select(state != null ? state.getInt(OPEN_TAB) : Math.max(0, asked(getIntent())));
        askForService();
    }

    /** The usual space depends on which row is the first. */
    private void showIndents() {
        Point screen = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(screen);
        showing = true;
        for (BarPrefs row : BarPrefs.order(prefs)) {
            sliders.get(row.indent).setProgress(row.measure(this, prefs, screen.x).indent);
        }
        showing = false;
    }

    /** The section an intent asks for, or -1. */
    private static int asked(Intent intent) {
        return intent.getBooleanExtra(OPEN_UPDATE, false) ? APP_PAGE : -1;
    }

    /** The code of the author's page, large enough for a phone at arm's length. */
    private void showThanks() {
        View view = getLayoutInflater().inflate(R.layout.thanks_dialog, null);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(view).create();
        view.findViewById(R.id.thanks_close).setOnClickListener(button -> dialog.dismiss());
        Dialogs.show(this, dialog, Dialogs.NARROW);
    }

    private void onLogo() {
        long now = SystemClock.uptimeMillis();
        taps = now - lastTap < TAP_MS ? taps + 1 : 1;
        lastTap = now;
        if (taps == DEBUG_TAPS) {
            taps = 0;
            debug = true;
            tabs.setShown(DEBUG_PAGE, true);
            tabs.select(DEBUG_PAGE);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (asked(intent) >= 0) {
            tabs.select(asked(intent));
        }
    }

    /**
     * At the first start. Android has no question of its own for an accessibility service: the user switches
     * it on in the settings, so the window explains that and leads there.
     */
    private void askForService() {
        SharedPreferences first = getSharedPreferences("first", MODE_PRIVATE);
        if (ModeBarService.running() != null || ServiceSwitch.isAllowed(this) || ServiceSwitch.isEnabled(this)
                || first.getBoolean(ASKED, false)) {
            return;
        }
        first.edit().putBoolean(ASKED, true).apply();
        Dialogs.show(this, Dialogs.builder(this, getString(R.string.service_ask_title))
                .setMessage(R.string.service_ask_text)
                .setPositiveButton(R.string.service_ask_open, (dialog, which) -> openAccessibilitySettings())
                .setNegativeButton(R.string.service_ask_later, null)
                .create(), Dialogs.MEDIUM);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(OPEN_TAB, tabs.selected());
        state.putBoolean(DEBUG, debug);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ModeBarService.running() == null && ServiceSwitch.isAllowed(this)) {
            ServiceSwitch.start(this);
        }
        refreshStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        appTab.onPermissionResult(requestCode, results);
    }

    @Override
    protected void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(follow);
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void showTab(int index) {
        for (int i = 0; i < PAGES.length; i++) {
            findViewById(PAGES[i]).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        if (PAGES[index] == R.id.page_shortcuts && ModeBarService.running() != null) {
            ModeBarService.running().lookForMenu();
        }
    }

    /** The sliders of a row of buttons on the status bar. */
    private void bindBar(BarPrefs bar, int position, int gap, int width, int icon, int height, int reset) {
        bindBar(getWindow().getDecorView(), bar, position, gap, width, icon, height, reset);
    }

    private void bindBar(View page, BarPrefs bar, int position, int gap, int width, int icon, int height, int reset) {
        bindSlider(page.findViewById(position), R.string.slider_indent, bar.indent, 0, BarPrefs.MOST_INDENT, 10,
                value -> value + " px");
        bindSlider(page.findViewById(gap), R.string.slider_gap, bar.gap, 0, 100, 1, value -> value + " px");
        bindSlider(page.findViewById(width), R.string.slider_width, bar.buttonWidth, 50, 250, 5, value -> value + "%");
        bindSlider(page.findViewById(icon), R.string.slider_icon, bar.iconSize, 30, 80, 2, value -> value + "%");
        bindSlider(page.findViewById(height), R.string.slider_height, bar.height, 24, 160, 1, value -> value + " px");
        page.findViewById(reset).setOnClickListener(view -> {
            prefs.edit()
                    .remove(bar.indent)
                    .remove(bar.gap)
                    .remove(bar.buttonWidth)
                    .remove(bar.iconSize)
                    .remove(bar.height)
                    .apply();
            recreate();
        });
    }

    /** A section of car functions: the same page for each, so everything is looked up inside its own one. */
    private void bindCarTab(View page, BarPrefs bar, int visible, int text) {
        ((TextView) page.findViewById(R.id.car_visible)).setText(visible);
        ((TextView) page.findViewById(R.id.car_text)).setText(text);
        bindSwitch(page.findViewById(R.id.car_visible), bar.visible);
        bindSwitch(page.findViewById(R.id.car_switch_fullscreen), bar.hideFullscreen);
        bindSwitch(page.findViewById(R.id.car_switch_camera), bar.hideCamera);
        bindSwitch(page.findViewById(R.id.car_switch_dark), bar.dark);
        fillCarButtons(page.findViewById(R.id.car_buttons), bar);
        bindBar(page, bar, R.id.car_slider_position, R.id.car_slider_gap, R.id.car_slider_width, R.id.car_slider_icon,
                R.id.car_slider_height, R.id.car_reset);
        page.findViewById(R.id.car_as_modes).setOnClickListener(view -> copyModesLook(bar));
    }

    private void copyModesLook(BarPrefs bar) {
        bar.copyLook(prefs, BarPrefs.MODES);
        Toast.makeText(this, R.string.seat_as_modes_done, Toast.LENGTH_LONG).show();
        recreate();
    }

    private void fillCarButtons(GridLayout grid, BarPrefs bar) {
        for (CarButton button : CarButton.of(bar)) {
            addCheckBox(grid, button.icon(), button.title, button.shownKey());
        }
    }

    private void bindSeatTab() {
        BarPrefs bar = BarPrefs.SEATS;
        bindSwitch(R.id.seat_visible, bar.visible);
        bindSwitch(R.id.seat_only_parked, Prefs.SEAT_ONLY_PARKED);
        bindSwitch(R.id.seat_comfort, Prefs.SEAT_COMFORT);
        fillPlaces(findViewById(R.id.comfort_away), Prefs.SEAT_AWAY, 1, R.string.seat_one, R.string.seat_two,
                R.string.seat_three);
        fillPlaces(findViewById(R.id.comfort_back), Prefs.SEAT_BACK, 0, R.string.comfort_back_last, R.string.seat_one,
                R.string.seat_two, R.string.seat_three, R.string.comfort_back_none);
        findViewById(R.id.seat_four_save).setOnClickListener(view -> {
            if (ModeBarService.running() == null) {
                Toast.makeText(this, R.string.seat_four_no_service, Toast.LENGTH_LONG).show();
            } else {
                ModeBarService.running().saveSeatFour();
            }
        });
        bindSwitch(R.id.seat_switch_fullscreen, bar.hideFullscreen);
        bindSwitch(R.id.seat_switch_camera, bar.hideCamera);
        bindSwitch(R.id.seat_switch_dark, bar.dark);
        bindBar(bar, R.id.seat_slider_position, R.id.seat_slider_gap, R.id.seat_slider_width,
                R.id.seat_slider_icon, R.id.seat_slider_height, R.id.seat_reset);
        findViewById(R.id.seat_as_modes).setOnClickListener(view -> copyModesLook(bar));
    }

    /** The places in the order of the numbers in the setting, the first one having the number given. */
    private void fillPlaces(RadioGroup group, String key, int first, int... titles) {
        int chosen = Prefs.number(prefs, key);
        for (int i = 0; i < titles.length; i++) {
            int place = first + i;
            RadioButton button = new RadioButton(this);
            button.setId(View.generateViewId());
            button.setSaveEnabled(false);
            button.setText(titles[i]);
            button.setTextColor(getColor(R.color.text));
            button.setTextSize(17);
            // Before the listener: showing the choice is not making it.
            button.setChecked(place == chosen);
            button.setOnCheckedChangeListener((view, checked) -> {
                if (checked) {
                    prefs.edit().putInt(key, place).apply();
                }
            });
            group.addView(button, new RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.MATCH_PARENT, 1));
        }
    }

    private void bindNavTab() {
        bindSwitch(R.id.switch_nav_buttons, Prefs.NAV_BUTTONS);
        bindSwitch(R.id.switch_nav_base, Prefs.NAV_BASE);
        bindSwitch(R.id.switch_gestures, Prefs.GESTURES);
        bindSwitch(R.id.switch_gesture_visible, Prefs.GESTURE_VISIBLE);
        bindSwitch(R.id.switch_nav_fullscreen, Prefs.NAV_HIDE_FULLSCREEN);
        IntFunction<String> percent = value -> value + "%";
        IntFunction<String> share = value -> value / 10 + "%";
        IntFunction<String> pixels = value -> value + " px";
        bindSlider(R.id.slider_nav_size, R.string.slider_nav_size, Prefs.NAV_SIZE, 50, 200, 5, percent);
        bindSlider(R.id.slider_nav_x, R.string.slider_nav_x, Prefs.NAV_X, 0, 1000, 5, share);
        bindSlider(R.id.slider_nav_y, R.string.slider_nav_y, Prefs.NAV_Y, 0, 1000, 5, share);
        bindSlider(R.id.slider_nav_opacity, R.string.slider_opacity, Prefs.NAV_OPACITY, 20, 100, 5, percent);
        bindSlider(R.id.slider_gesture_length, R.string.slider_gesture_length, Prefs.GESTURE_LENGTH,
                40, 600, 4, pixels);
        bindSlider(R.id.slider_gesture_thickness, R.string.slider_gesture_thickness,
                Prefs.GESTURE_THICKNESS, 2, 16, 1, pixels);
        bindSlider(R.id.slider_gesture_x, R.string.slider_gesture_x, Prefs.GESTURE_X, 0, 1000, 5, share);
        bindSlider(R.id.slider_gesture_bottom, R.string.slider_gesture_bottom, Prefs.GESTURE_BOTTOM,
                0, 60, 1, pixels);
        bindSlider(R.id.slider_gesture_opacity, R.string.slider_opacity, Prefs.GESTURE_OPACITY,
                10, 100, 5, percent);
        bindSlider(R.id.slider_gesture_zone, R.string.slider_gesture_zone, Prefs.GESTURE_ZONE,
                0, 80, 2, pixels);
        findViewById(R.id.nav_reset).setOnClickListener(view -> resetSliders(
                new int[] {R.id.slider_nav_size, R.id.slider_nav_x, R.id.slider_nav_y, R.id.slider_nav_opacity},
                Prefs.NAV_SIZE, Prefs.NAV_X, Prefs.NAV_Y, Prefs.NAV_OPACITY));
        findViewById(R.id.gesture_reset).setOnClickListener(view -> resetSliders(
                new int[] {R.id.slider_gesture_length, R.id.slider_gesture_thickness, R.id.slider_gesture_x,
                        R.id.slider_gesture_bottom, R.id.slider_gesture_opacity, R.id.slider_gesture_zone},
                Prefs.GESTURE_LENGTH, Prefs.GESTURE_THICKNESS, Prefs.GESTURE_X, Prefs.GESTURE_BOTTOM,
                Prefs.GESTURE_OPACITY, Prefs.GESTURE_ZONE));
        new NavTab(this, prefs);
        MenuTab.bindAppSet(this, prefs, findViewById(R.id.gesture_apps), Prefs.GESTURES_HIDDEN_IN,
                R.string.gesture_apps_title, R.string.gesture_apps, R.string.gesture_apps_none);
    }

    private void bindFloatTab() {
        bindSwitch(R.id.float_switch, Prefs.FLOAT_MENU);
        bindSwitch(R.id.float_names, Prefs.FLOAT_NAMES);
        bindSlider(R.id.slider_float_y, R.string.slider_float_y, Prefs.FLOAT_Y, 0, 1000, 10, value -> value / 10 + "%");
        bindSlider(R.id.slider_float_size, R.string.slider_nav_size, Prefs.FLOAT_SIZE, 70, 130, 5, value -> value + "%");
        bindSlider(R.id.slider_float_close, R.string.slider_float_close, Prefs.FLOAT_CLOSE, 5, 60, 5,
                value -> value + " с");
        findViewById(R.id.float_reset).setOnClickListener(view -> resetSliders(
                new int[] {R.id.slider_float_y, R.id.slider_float_size, R.id.slider_float_close},
                Prefs.FLOAT_Y, Prefs.FLOAT_SIZE, Prefs.FLOAT_CLOSE));
        MenuTab.bindAppSet(this, prefs, findViewById(R.id.float_hidden), Prefs.FLOAT_HIDDEN_IN,
                R.string.float_hidden_title, R.string.float_hidden, R.string.float_hidden_none);
        floatEditor = new FloatEditor(this, prefs);
    }

    private void resetSliders(int[] ids, String... keys) {
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : keys) {
            editor.remove(key);
        }
        editor.apply();
        for (int i = 0; i < ids.length; i++) {
            ((SeekBar) findViewById(ids[i]).findViewById(R.id.slider_bar)).setProgress(Prefs.number(prefs, keys[i]));
        }
    }

    private void refreshStatus() {
        ModeBarService service = ModeBarService.running();
        menuTab.refresh(service);
        wheelTab.refresh(service);
        appTab.refresh();
        debugTab.refresh();
        wiperChoice.refresh(service);
        brakeSwitch.refresh(service);
        tabs.mark(APP_PAGE, Updater.of(this).hasNewer());
        boolean needsUser = service == null && !ServiceSwitch.isAllowed(this);
        enable.setVisibility(needsUser ? View.VISIBLE : View.GONE);
        if (service == null) {
            statusService.setText(needsUser ? R.string.status_service_denied : R.string.status_service_off);
        } else {
            statusService.setText(R.string.status_service_on);
        }
        showMemory(service);
        String kept = ChoiceKeeper.What.STEER.kept(prefs);
        int place = Arrays.asList(CarButton.STEER.round).indexOf(kept);
        ((TextView) findViewById(R.id.steer_keep_state)).setText(!Prefs.flag(prefs, Prefs.STEER_KEEP)
                ? getString(R.string.memory_off) : getString(R.string.steer_kept, getString(
                        place < 0 ? R.string.memory_none : CarButton.STEER.names[place])));
        ((TextView) findViewById(R.id.comfort_state)).setText(service != null ? service.comfort().stateText()
                : R.string.seat_four_no_service);
        String gear = service == null ? null : service.gear();
        ((TextView) findViewById(R.id.seat_state)).setText(gear == null ? R.string.seat_state_unknown
                : !Prefs.flag(prefs, Prefs.SEAT_ONLY_PARKED) ? R.string.seat_state_car_rule
                : Vehicle.GEAR_PARK.equals(gear) ? R.string.seat_state_ready : R.string.seat_state_gear);
        handler.postDelayed(refresh, REFRESH_MS);
    }

    private void showMemory(ModeBarService service) {
        ModeMemory.Keeper keeper = !Prefs.flag(prefs, Prefs.MODE_MEMORY) ? ModeMemory.Keeper.OFF
                : service == null ? ModeMemory.Keeper.NO_LINK : service.memory().keeper();
        String last = prefs.getString(Prefs.LAST_MODE, null);
        String lastName = last == null ? getString(R.string.memory_none) : modeName(last);
        memoryState.setText(getString(ModeBarService.keeperText(keeper), lastName));
    }

    /** The stock screen first: several settings apps on the head unit could answer the same action. */
    private void openAccessibilitySettings() {
        // Android 9 scrolls the list to the entry with this key and lights it up; others ignore it.
        String key = ":settings:fragment_args_key";
        String own = ServiceSwitch.self(this).flattenToString();
        Bundle place = new Bundle();
        place.putString(key, own);
        Intent any = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(key, own).putExtra(":settings:show_fragment_args", place);
        Intent stock = new Intent(any).setPackage("com.android.settings");
        if (!open(stock) && !open(any)) {
            Toast.makeText(this, R.string.toast_no_settings, Toast.LENGTH_LONG).show();
        }
    }

    private boolean open(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private String modeName(String code) {
        if (code == null) {
            return getString(R.string.status_mode_unknown);
        }
        DriveMode mode = DriveMode.fromCode(code);
        return mode == null ? getString(R.string.status_mode_other, code) : getString(mode.title);
    }

    private void bindSwitch(int id, String key) {
        bindSwitch((Switch) findViewById(id), key);
    }

    private void bindSwitch(Switch view, String key) {
        view.setSaveEnabled(false);
        view.setChecked(Prefs.flag(prefs, key));
        view.setOnCheckedChangeListener(
                (button, checked) -> prefs.edit().putBoolean(key, checked).apply());
    }

    private void bindSlider(
            int id, int title, String key, int min, int max, int step, IntFunction<String> format) {
        bindSlider(findViewById(id), title, key, min, max, step, format);
    }

    private void bindSlider(
            View view, int title, String key, int min, int max, int step, IntFunction<String> format) {
        SeekBar bar = view.findViewById(R.id.slider_bar);
        TextView value = view.findViewById(R.id.slider_value);
        ((TextView) view.findViewById(R.id.slider_title)).setText(title);

        int current = Prefs.number(prefs, key);
        for (BarPrefs row : BarPrefs.values()) {
            if (current == 0 && row.height.equals(key)) {
                current = ModeBarService.autoHeight(this);
            }
            if (row.isSection() && row.indent.equals(key)) {
                Point screen = new Point();
                getWindowManager().getDefaultDisplay().getRealSize(screen);
                current = row.measure(this, prefs, screen.x).indent;
            }
        }
        sliders.put(key, bar);
        bar.setSaveEnabled(false);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(current);
        value.setText(format.apply(current));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                value.setText(format.apply(progress));
                if (!showing) {
                    prefs.edit().putInt(key, progress).apply();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        view.findViewById(R.id.slider_less)
                .setOnClickListener(button -> bar.setProgress(bar.getProgress() - step));
        view.findViewById(R.id.slider_more)
                .setOnClickListener(button -> bar.setProgress(bar.getProgress() + step));
    }

    /** The modes on the status bar and those of the steering wheel buttons, with the chosen icons. */
    private void fillModes() {
        int[] icons = BarPrefs.MODES.pack(prefs).icons();
        GridLayout shown = findViewById(R.id.modes);
        GridLayout wheel = findViewById(R.id.wheel_modes);
        shown.removeAllViews();
        wheel.removeAllViews();
        List<DriveMode> modes = CarModel.current().modes;
        for (int i = 0; i < icons.length; i++) {
            DriveMode mode = modes.get(i);
            addCheckBox(shown, icons[i], mode.title, mode.shownKey());
            addCheckBox(wheel, icons[i], mode.title, mode.wheelKey());
        }
    }

    private void fillSeats() {
        int[] icons = BarPrefs.SEATS.pack(prefs).icons();
        GridLayout shown = findViewById(R.id.seat_slots);
        shown.removeAllViews();
        for (SeatSlot slot : SeatSlot.values()) {
            addCheckBox(shown, icons[slot.ordinal()], slot.title, slot.shownKey());
        }
    }

    private void addCheckBox(GridLayout grid, int icon, int title, String key) {
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(28 * density);
        int gap = Math.round(12 * density);
        Drawable image = getDrawable(icon);
        // The words AUTO, A/C and SYNC are wider than they are high.
        image.setBounds(0, 0, size, size * image.getIntrinsicHeight() / image.getIntrinsicWidth());
        CheckBox box = new CheckBox(this);
        box.setText(title);
        box.setTextColor(getColor(R.color.text));
        box.setTextSize(17);
        box.setCompoundDrawablesRelative(image, null, null, null);
        box.setCompoundDrawablePadding(gap);
        box.setPaddingRelative(gap, 0, 0, 0);
        box.setSaveEnabled(false);
        box.setChecked(Prefs.flag(prefs, key));
        box.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean(key, checked).apply());

        GridLayout.LayoutParams cell = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1));
        cell.width = 0;
        cell.height = Math.round(48 * density);
        grid.addView(box, cell);
    }

    /** Fills the rows of tiles one after another, five in each. */
    private void fillPacks(BarPrefs bar, IconSet[] packs, Runnable onChange, LinearLayout... rows) {
        List<View> tiles = new ArrayList<>();
        for (IconSet pack : packs) {
            LinearLayout row = rows[tiles.size() / PACKS_IN_ROW];
            View tile = getLayoutInflater().inflate(R.layout.pack_tile, row, false);
            ((TextView) tile.findViewById(R.id.pack_name)).setText(pack.title());
            GridLayout icons = tile.findViewById(R.id.pack_icons);
            int count = pack.icons().length;
            icons.removeViews(count, icons.getChildCount() - count);
            icons.setColumnCount((count + 1) / 2);
            for (int i = 0; i < count; i++) {
                ((ImageView) icons.getChildAt(i)).setImageResource(pack.icons()[i]);
            }
            tile.setSelected(pack == bar.pack(prefs));
            tile.setOnClickListener(view -> {
                prefs.edit().putString(bar.iconPack, pack.number()).apply();
                for (View each : tiles) {
                    each.setSelected(each == view);
                }
                onChange.run();
            });
            tiles.add(tile);
            row.addView(tile);
        }
    }

    /** The two ways to show the steering effort, each with all three of its steps. */
    private void fillSteerLooks(LinearLayout row) {
        float density = getResources().getDisplayMetrics().density;
        int side = Math.round(8 * density);
        int above = Math.round(4 * density);
        int below = Math.round(12 * density);
        for (boolean dots : new boolean[] {false, true}) {
            View tile = getLayoutInflater().inflate(R.layout.pack_tile, row, false);
            ((TextView) tile.findViewById(R.id.pack_name)).setText(dots ? R.string.steer_dots : R.string.steer_letters);
            GridLayout icons = tile.findViewById(R.id.pack_icons);
            icons.removeAllViews();
            for (int i = 0; i < CarButton.STEER.names.length; i++) {
                CarButtonView icon = new CarButtonView(this);
                icon.setImageResource(CarButton.STEER.icon());
                icon.setImageTintList(ColorStateList.valueOf(getColor(R.color.text)));
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                icon.setPadding(side, above, side, below);
                if (dots) {
                    icon.setLevel(i + 1);
                } else {
                    icon.setLetter(LetterIcon.first(getString(CarButton.STEER.names[i])));
                }
                icons.addView(icon, Math.round(50 * density), Math.round(50 * density));
            }
            tile.setSelected(dots == Prefs.flag(prefs, Prefs.STEER_DOTS));
            tile.setOnClickListener(view -> {
                prefs.edit().putBoolean(Prefs.STEER_DOTS, dots).apply();
                for (int i = 0; i < row.getChildCount(); i++) {
                    row.getChildAt(i).setSelected(row.getChildAt(i) == view);
                }
            });
            row.addView(tile);
        }
    }

    private void showVersion(TextView view) {
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            view.setText(getString(R.string.version, version));
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }
}
