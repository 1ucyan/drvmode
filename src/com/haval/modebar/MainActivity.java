package com.haval.modebar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.CheckBox;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;

/** Status, switches and sizes. Changes show on the panel at once. */
public class MainActivity extends Activity {
    private static final long REFRESH_MS = 1000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refreshStatus;
    private SharedPreferences prefs;
    private static final int[] PAGES =
            {R.id.page_modes, R.id.page_shortcuts, R.id.page_dock, R.id.page_nav, R.id.page_wheel,
                    R.id.page_app};

    private TextView statusService;
    private TextView statusLink;
    private View enable;
    private MenuTab menuTab;
    private AppTab appTab;
    private WheelTab wheelTab;
    private SideTabs tabs;
    private TextView memoryState;
    /** Sliders by their setting, so that one changed elsewhere, as by dragging the buttons, shows here too. */
    private final Map<String, SeekBar> sliders = new HashMap<>();
    // Kept in a field: the preferences hold their listeners weakly.
    private final SharedPreferences.OnSharedPreferenceChangeListener follow = (changed, key) -> {
        SeekBar bar = sliders.get(key);
        if (bar != null && changed.contains(key) && bar.getProgress() != Prefs.number(changed, key)) {
            bar.setProgress(Prefs.number(changed, key));
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        DiagLog.init(this);
        prefs = Prefs.of(this);
        prefs.registerOnSharedPreferenceChangeListener(follow);
        setContentView(R.layout.main);
        statusService = findViewById(R.id.status_service);
        statusLink = findViewById(R.id.status_link);
        enable = findViewById(R.id.enable);
        enable.setOnClickListener(view -> openAccessibilitySettings());
        showVersion(findViewById(R.id.version));

        bindSwitch(R.id.switch_visible, Prefs.VISIBLE);
        bindSwitch(R.id.switch_menu, Prefs.MENU_BUTTON);
        bindSwitch(R.id.switch_fullscreen, Prefs.HIDE_FULLSCREEN);
        bindSwitch(R.id.switch_camera, Prefs.HIDE_CAMERA);
        bindSwitch(R.id.switch_dark, Prefs.DARK_ICONS);
        bindSwitch(R.id.switch_memory, Prefs.MODE_MEMORY);
        bindSwitch(R.id.switch_update, Prefs.UPDATE_CHECK);
        memoryState = findViewById(R.id.memory_state);

        bindSlider(R.id.slider_position, R.string.slider_position, Prefs.POSITION,
                0, 1000, 5, value -> value / 10 + "%");
        bindSlider(R.id.slider_gap, R.string.slider_gap, Prefs.GAP,
                0, 100, 1, value -> value + " px");
        bindSlider(R.id.slider_width, R.string.slider_width, Prefs.BUTTON_WIDTH,
                50, 250, 5, value -> value + "%");
        bindSlider(R.id.slider_icon, R.string.slider_icon, Prefs.ICON_SIZE,
                30, 80, 2, value -> value + "%");
        bindSlider(R.id.slider_height, R.string.slider_height, Prefs.HEIGHT,
                24, 160, 1, value -> value + " px");
        bindNavTab();

        findViewById(R.id.reset).setOnClickListener(view -> {
            prefs.edit()
                    .remove(Prefs.POSITION)
                    .remove(Prefs.GAP)
                    .remove(Prefs.BUTTON_WIDTH)
                    .remove(Prefs.ICON_SIZE)
                    .remove(Prefs.HEIGHT)
                    .apply();
            recreate();
        });
        fillModes();
        fillPacks(findViewById(R.id.packs));

        menuTab = new MenuTab(this, prefs);
        appTab = new AppTab(this, prefs);
        wheelTab = new WheelTab(this, prefs);
        tabs = findViewById(R.id.tabs);
        tabs.addGroup(R.string.group_top_bar);
        tabs.add(R.drawable.ic_tab_modes, R.string.tab_modes);
        tabs.addGroup(R.string.group_side_menu);
        tabs.add(R.drawable.ic_tab_shortcuts, R.string.tab_shortcuts);
        tabs.add(R.drawable.ic_tab_dock, R.string.tab_dock);
        tabs.addGroup(R.string.group_screen);
        tabs.add(R.drawable.ic_tab_nav, R.string.tab_nav);
        tabs.addGroup(R.string.group_wheel);
        tabs.add(R.drawable.ic_tab_wheel, R.string.tab_wheel);
        tabs.addBottomLine();
        tabs.add(R.drawable.ic_tab_app, R.string.tab_app);
        tabs.setOnSelect(this::showTab);
        tabs.select(0);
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
        if (index == 1 && ModeBarService.running() != null) {
            ModeBarService.running().lookForMenu();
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
        tabs.mark(PAGES.length - 1, Updater.of(this).hasNewer());
        boolean needsUser = service == null && !ServiceSwitch.isAllowed(this);
        enable.setVisibility(needsUser ? View.VISIBLE : View.GONE);
        if (service == null) {
            statusService.setText(needsUser ? R.string.status_service_denied : R.string.status_service_off);
            statusLink.setText(R.string.header_car_unknown);
        } else {
            statusService.setText(R.string.status_service_on);
            statusLink.setText(service.isLinked()
                    ? getString(R.string.status_link_on, modeName(service.currentCode()))
                    : getString(R.string.status_link_off));
        }
        showMemory(service);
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
        Intent any = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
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
        Switch view = findViewById(id);
        view.setSaveEnabled(false);
        view.setChecked(Prefs.flag(prefs, key));
        view.setOnCheckedChangeListener(
                (button, checked) -> prefs.edit().putBoolean(key, checked).apply());
    }

    private void bindSlider(
            int id, int title, String key, int min, int max, int step, IntFunction<String> format) {
        View row = findViewById(id);
        SeekBar bar = row.findViewById(R.id.slider_bar);
        TextView value = row.findViewById(R.id.slider_value);
        ((TextView) row.findViewById(R.id.slider_title)).setText(title);

        int current = Prefs.number(prefs, key);
        if (current == 0 && Prefs.HEIGHT.equals(key)) {
            current = ModeBarService.autoHeight(this);
        }
        if (Prefs.POSITION.equals(key) && !prefs.contains(key)) {
            current = defaultPosition();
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
                prefs.edit().putInt(key, progress).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        row.findViewById(R.id.slider_less)
                .setOnClickListener(view -> bar.setProgress(bar.getProgress() - step));
        row.findViewById(R.id.slider_more)
                .setOnClickListener(view -> bar.setProgress(bar.getProgress() + step));
    }

    /** The default place as the slider counts it, for the full row of buttons. */
    private int defaultPosition() {
        int height = Prefs.number(prefs, Prefs.HEIGHT);
        int button = (height == 0 ? ModeBarService.autoHeight(this) : height)
                * Prefs.number(prefs, Prefs.BUTTON_WIDTH) / 100;
        int row = button * DriveMode.values().length;
        Point screen = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(screen);
        return ModeBarService.defaultLeft(button, ModeBarService.hasCornerButton(this, prefs)) * 1000 / Math.max(1, screen.x - row);
    }

    /** The modes on the status bar and those of the steering wheel button, with the chosen icons. */
    private void fillModes() {
        fillModes(findViewById(R.id.modes), DriveMode::shownKey);
        fillModes(findViewById(R.id.wheel_modes), DriveMode::wheelKey);
    }

    private void fillModes(GridLayout grid, Function<DriveMode, String> key) {
        grid.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int icon = Math.round(28 * density);
        int gap = Math.round(12 * density);
        for (DriveMode mode : DriveMode.values()) {
            Drawable image = getDrawable(Prefs.iconPack(prefs).icon(mode));
            image.setBounds(0, 0, icon, icon);
            CheckBox box = new CheckBox(this);
            box.setText(mode.title);
            box.setTextColor(getColor(R.color.text));
            box.setTextSize(17);
            box.setCompoundDrawablesRelative(image, null, null, null);
            box.setCompoundDrawablePadding(gap);
            box.setPaddingRelative(gap, 0, 0, 0);
            box.setSaveEnabled(false);
            box.setChecked(Prefs.flag(prefs, key.apply(mode)));
            box.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean(key.apply(mode), checked).apply());

            GridLayout.LayoutParams cell = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(GridLayout.UNDEFINED, GridLayout.FILL, 1));
            cell.width = 0;
            cell.height = Math.round(48 * density);
            grid.addView(box, cell);
        }
    }

    private void fillPacks(LinearLayout row) {
        IconPack chosen = Prefs.iconPack(prefs);
        for (IconPack pack : IconPack.values()) {
            View tile = getLayoutInflater().inflate(R.layout.pack_tile, row, false);
            ((TextView) tile.findViewById(R.id.pack_name)).setText(pack.title);
            GridLayout icons = tile.findViewById(R.id.pack_icons);
            for (DriveMode mode : DriveMode.values()) {
                ((ImageView) icons.getChildAt(mode.ordinal())).setImageResource(pack.icon(mode));
            }
            tile.setSelected(pack == chosen);
            tile.setOnClickListener(view -> {
                prefs.edit().putString(Prefs.ICON_PACK, pack.number).apply();
                for (int i = 0; i < row.getChildCount(); i++) {
                    row.getChildAt(i).setSelected(row.getChildAt(i) == view);
                }
                fillModes();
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
