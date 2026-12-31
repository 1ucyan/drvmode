package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the buttons on top of the factory panels: the drive modes, the seat memory and the one that
 * hides the side menu on the status bar, and replaced buttons on the side menu.
 *
 * It is an accessibility service for one reason: the status bar lies above ordinary app overlays and
 * would take their touches, while an accessibility overlay lies above the status bar.
 */
public class ModeBarService extends AccessibilityService implements Vehicle.Listener,
        SharedPreferences.OnSharedPreferenceChangeListener, ScreenProbes.Listener, ModeButtons.Car,
        ModeMemory.Car, SeatButtons.Car, SeatFour.Car, ComfortSeat.Car, CarControls.Car, WheelKey.Listener, StarWindow.Screen {
    private static final int FALLBACK_HEIGHT = 60;

    /**
     * Gravity of the windows that must not move when the side menu hides or comes back. The system counts
     * x from the edge of the room the side menu leaves: the left edge moves with the menu, the right one
     * stays. Counting from the left moved them for a moment each time (seen on the car with 2.0).
     */
    static final int FROM_RIGHT = Gravity.TOP | Gravity.RIGHT;

    /** SystemUI sets this to 0 when the quick settings shade opens and hides the panel icons. */
    private static final String PANEL_ICONS_SHOWN = "quicksettings_statusbar_open";

    /** What SystemUI itself does on a tap on the climate area: opens the climate panel or closes it. */
    private static final String CLIMATE_PACKAGE = "com.gwm.app.hvac";
    private static final String CLIMATE_TOGGLE = "com.gwm.intent.action.TOGGLE_HVAC_CONTROLS";

    private static final List<String> RADIO_KEYS = Arrays.asList(Radio.KEYS);

    private static ModeBarService running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    // Only changes count: a value left over from before a restart would hide the buttons for good.
    private final ContentObserver shadeObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            shadeOpen = Settings.System.getInt(getContentResolver(), PANEL_ICONS_SHOWN, 1) == 0;
            if (modes != null) {
                updateBar();
            }
        }
    };
    private final ContentObserver seatObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            if (comfort != null) {
                comfort.onCarSlot();
            }
        }
    };
    private SharedPreferences prefs;
    private WindowManager windows;
    private Vehicle vehicle;
    private ModeButtons modes;
    private SeatButtons seats;
    private SeatFour seatFour;
    private ComfortSeat comfort;
    private CarControls controls;
    private final Map<ChoiceKeeper.What, ChoiceKeeper> keepers = new EnumMap<>(ChoiceKeeper.What.class);
    /** The drive mode this app has asked for last and when: the log tells whose change it was. */
    private String askedMode;
    private long askedAt;
    private final Map<BarPrefs, CarBar> carBars = new EnumMap<>(BarPrefs.class);
    private UpdateButton updateButton;
    private Cruise cruise;
    private CruiseBar cruiseBar;
    private CornerButton corner;
    private ScreenProbes probes;
    private SideMenu menu;
    private SideMenuButtons menuButtons;
    private NavControls navControls;
    private FloatMenu floatMenu;
    private CarHome carHome;
    private Radio radio;
    private ModeMemory memory;
    private final Map<WheelButton, WheelKey> wheel = new EnumMap<>(WheelButton.class);
    private MuteKey muteKey;
    private StarWindow starWindow;
    /** Where the system starts counting x for our windows: it may be the right edge of the side menu. */
    private int frameLeft;
    /** Where the system's right edge for our windows is; the screen's right edge until measured. */
    private int frameRight;

    private boolean linked;
    private boolean everLinked;
    private boolean cameraOn;
    private boolean shadeOpen;
    /** Height of the status bar as last seen on screen, 0 if never seen. */
    private int seenPanelHeight;
    private boolean panelHidden;
    private String currentCode;
    private String gear;

    static ModeBarService running() {
        return running;
    }

    /** Height the buttons get when the user has not set one. */
    static int autoHeight(Context context) {
        if (running != null && running.seenPanelHeight > 0) {
            return running.seenPanelHeight;
        }
        // Not those of the settings screen, which may be drawn larger than the system is.
        Resources resources = context.getApplicationContext().getResources();
        int id = resources.getIdentifier("status_bar_height", "dimen", "android");
        int height = id == 0 ? 0 : resources.getDimensionPixelSize(id);
        return height > 0 ? height : FALLBACK_HEIGHT;
    }

    /** Where the status bar is free from: the right edge of the corner button or, when there is none, of the side menu. */
    static int barStart(boolean cornerButton) {
        int menu = CarModel.current().menuWidth;
        return menu + (cornerButton ? menu : 0);
    }

    /** The corner button is shown only where it can do its work. */
    static boolean hasCornerButton(Context context, SharedPreferences prefs) {
        return Prefs.flag(prefs, Prefs.MENU_BUTTON) && ServiceSwitch.isAllowed(context);
    }

    /** x for a FROM_RIGHT window that is to stand at this distance from the screen's left edge. */
    static int fromRight(int left, int width, int frameRight) {
        return frameRight - left - width;
    }

    NavControls navControls() {
        return navControls;
    }

    FloatMenu floatMenu() {
        return floatMenu;
    }

    ModeMemory memory() {
        return memory;
    }

    /** The wheel button pressed last, or null. */
    WheelButton lastWheelButton() {
        WheelButton last = null;
        for (WheelButton button : wheel.keySet()) {
            long press = wheel.get(button).lastPress();
            if (press > (last == null ? 0 : wheel.get(last).lastPress())) {
                last = button;
            }
        }
        return last;
    }

    /** Wall clock time of the last press of the button, 0 if there was none. */
    long lastWheelPress(WheelButton button) {
        return wheel.get(button).lastPress();
    }

    /** The gear as the car reports it (Vehicle.GEAR_PARK is P), or null. */
    String gear() {
        return gear;
    }

    CarControls controls() {
        return controls;
    }

    Radio radio() {
        return radio;
    }

    ComfortSeat comfort() {
        return comfort;
    }

    boolean menuHas(MenuButton button) {
        return menuButtons.mayExist(button);
    }

    /** The permission to change the system's settings has just been granted. */
    void onAllowed() {
        menu.apply();
        updateBar();
    }

    void showMenuEverywhere() {
        menu.showEverywhere();
        updateBar();
    }

    void lookForMenu() {
        menuButtons.refresh(true);
    }

    @Override
    public boolean isLinked() {
        return linked;
    }

    @Override
    public String currentCode() {
        return currentCode;
    }

    @Override
    public void setMode(DriveMode mode, Vehicle.SetCallback callback) {
        askedMode = mode.code;
        askedAt = SystemClock.uptimeMillis();
        vehicle.setMode(mode, callback);
    }

    @Override
    public void recallSeat(SeatSlot slot, boolean onlyParked, Vehicle.SetCallback callback) {
        vehicle.recallSeat(slot, onlyParked, callback);
    }

    @Override
    public void saveRest(Vehicle.SetCallback callback) {
        vehicle.saveRest(callback);
    }

    @Override
    public void onSeatRecalled(SeatSlot slot) {
        comfort.onRecalled(slot);
    }

    @Override
    public void saveSeatFour() {
        seatFour.save();
    }

    @Override
    public void set(String key, String value, Vehicle.SetCallback callback) {
        vehicle.set(key, value, callback);
    }

    /** What the diagnostics screen shows about the service, one fact a line. */
    String diagnostics() {
        StringBuilder text = new StringBuilder();
        line(text, "Машина", CarModel.current().title + " (" + CarModel.signs() + ")");
        line(text, "Связь с машиной", linked ? "есть" : "нет");
        line(text, "Код режима", currentCode == null ? "не получен" : currentCode);
        line(text, "Камера", cameraOn ? "включена" : "выключена");
        line(text, "Зажигание (car.basic.power_mode)", memory.power() == null ? "не получено" : memory.power());
        line(text, "Заводская память режима", memory.factoryValue() == null ? "не найдена" : memory.factoryValue());
        line(text, "Память режима", getString(keeperText(memory.keeper())));
        line(text, "Запомненный режим", String.valueOf(prefs.getString(Prefs.LAST_MODE, "нет")));
        line(text, "Передача (3 – это P)", gear == null ? "не получена" : gear);
        line(text, "Занятые места памяти кресла", String.valueOf(Settings.Global.getString(
                getContentResolver(), "custom_car.comfort.setting.chair_mem_posn_record")));
        line(text, "Заводская комфортная посадка", comfort.factoryValue() == null ? "не получена" : comfort.factoryValue());
        SeatSlot back = comfort.backSlot();
        line(text, "Своя комфортная посадка", (Prefs.flag(prefs, Prefs.SEAT_COMFORT) ? "включена" : "выключена")
                + ", возврат: " + (back == null ? "нет" : getString(back.title))
                + (comfort.isAway() ? ", кресло отведено" : ""));
        line(text, "Круиз (acc_state)", cruise.code() == null ? "не получен"
                : cruise.code() + ", показываю " + cruise.look() + " " + cruise.speed());
        for (CarButton button : CarButton.values()) {
            if (Prefs.flag(prefs, button.shownKey())) {
                line(text, getString(button.title), controls.describe(button));
            }
        }
        line(text, "Плавающее меню", !Prefs.flag(prefs, Prefs.FLOAT_MENU) ? "выключено"
                : floatMenu.isOpen() ? "открыто" : "включено");
        line(text, "Радио", radio.describe());
        line(text, "Сохранять усилие руля", !Prefs.flag(prefs, Prefs.STEER_KEEP) ? "выключено"
                : "включено, " + prefs.getString(Prefs.STEER_KEPT, "ещё ничего"));
        line(text, "Дворники после омывателя, выбрано", prefs.getString(Prefs.WIPER_KEPT, "ещё ничего"));
        line(text, "Перехват Mute", muteKey.state());
        line(text, "Высота верхней панели", seenPanelHeight > 0 ? seenPanelHeight + " px" : "не измерена");
        line(text, "Панель на экране", panelHidden ? "скрыта (полноэкранное приложение)" : "видна");
        line(text, "Шторка открыта", shadeOpen ? "да" : "нет");
        line(text, "Края окон", frameLeft + " … " + frameRight + " px");
        StringBuilder found = new StringBuilder();
        for (Map.Entry<MenuButton, android.graphics.Rect> button : menuButtons.seen().entrySet()) {
            found.append(found.length() == 0 ? "" : ", ").append(button.getKey())
                    .append(' ').append(button.getValue().toShortString());
        }
        line(text, "Кнопки бокового меню", found.length() == 0 ? "не найдены" : found.toString());
        line(text, "Боковое меню скрыто", menu.isHidden() ? "да" : "нет");
        String setting = SideMenu.setting(this);
        line(text, "policy_control", setting == null || setting.isEmpty() ? "пусто" : setting);
        line(text, "Приложение на экране", menu.foreground() == null ? "не известно" : menu.foreground());
        return text.toString();
    }

    static int keeperText(ModeMemory.Keeper keeper) {
        switch (keeper) {
            case CAR:
                return R.string.memory_by_car;
            case APP:
                return R.string.memory_by_app;
            case NO_LINK:
                return R.string.memory_no_link;
            default:
                return R.string.memory_off;
        }
    }

    private static void line(StringBuilder text, String name, String value) {
        text.append(name).append(": ").append(value).append('\n');
    }

    @Override
    protected void onServiceConnected() {
        if (modes != null) {
            return;
        }
        DiagLog.init(this);
        DiagLog.catchCrashes();
        DiagLog.add("Служба запущена, версия " + BuildInfo.version(this));
        prefs = Prefs.of(this);
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        Point screen = new Point();
        windows.getDefaultDisplay().getRealSize(screen);
        frameRight = screen.x;

        modes = new ModeButtons(this, windows, prefs, this, handler);
        seats = new SeatButtons(this, windows, prefs, this);
        seatFour = new SeatFour(this, this, handler);
        comfort = new ComfortSeat(this, prefs, this, handler);
        controls = new CarControls(this, this, handler, () -> {
            carBars.values().forEach(CarBar::paint);
            refreshFloat();
        });
        for (ChoiceKeeper.What what : ChoiceKeeper.What.values()) {
            keepers.put(what, new ChoiceKeeper(what, prefs, controls, handler));
        }
        controls.setOnTaken((button, value) -> {
            for (Map.Entry<ChoiceKeeper.What, ChoiceKeeper> keeper : keepers.entrySet()) {
                if (keeper.getKey().button.key.equals(button.key)) {
                    keeper.getValue().onTap(value);
                }
            }
        });
        for (BarPrefs row : BarPrefs.values()) {
            if (!CarButton.of(row).isEmpty()) {
                carBars.put(row, new CarBar(this, windows, prefs, row, controls));
            }
        }
        updateButton = new UpdateButton(this, windows, prefs);
        cruiseBar = new CruiseBar(this, windows, prefs);
        cruise = new Cruise(callback -> vehicle.readSpeed(callback), handler,
                () -> cruiseBar.show(cruise.look(), cruise.speed()));
        corner = new CornerButton(this, windows, prefs, this::onMenuClick);
        probes = new ScreenProbes(this, windows, this);

        running = this;
        // The setting outlives a restart of the head unit, but what the button hid must not stay hidden.
        menu = new SideMenu(this, prefs);
        menu.apply();
        menuButtons = new SideMenuButtons(this, windows, prefs);
        menuButtons.refresh(false);
        navControls = new NavControls(this, windows, prefs);
        carHome = new CarHome(this, windows, handler, () -> menu.foreground());
        radio = new Radio(this, prefs, this, new RadioLink(this, handler), handler, this::refreshFloat);
        floatMenu = new FloatMenu(this, windows, prefs, handler, controls, modes, seats, radio, () -> carHome.go());
        modes.setOnChange(this::refreshFloat);
        memory = new ModeMemory(prefs, this, handler);
        for (WheelButton button : WheelButton.values()) {
            wheel.put(button, new WheelKey(button, handler, this));
        }
        starWindow = new StarWindow(this, handler, this);
        muteKey = new MuteKey(this, muted -> vehicle.set(Vehicle.KEY_MUTE, muted ? "1" : "0", result -> {}));
        muteKey.setWanted(Prefs.wheelAction(prefs, Prefs.WHEEL_DOUBLE) != WheelAction.NONE);
        updateBar();
        prefs.registerOnSharedPreferenceChangeListener(this);
        getContentResolver().registerContentObserver(
                Settings.System.getUriFor(PANEL_ICONS_SHOWN), false, shadeObserver);
        getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(ComfortSeat.CAR_LAST_SLOT), false, seatObserver);
        vehicle = new Vehicle(getPackageName(), this, SeatFour.restMemory(this));
        vehicle.start();
        Updater.of(this).setListener(() -> handler.post(() -> {
            if (modes != null) {
                updateBar();
            }
        }));
        Updater.of(this).schedule(handler, prefs);
    }

    @Override
    public void onDestroy() {
        if (modes != null) {
            DiagLog.add("Служба остановлена");
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            getContentResolver().unregisterContentObserver(shadeObserver);
            getContentResolver().unregisterContentObserver(seatObserver);
            handler.removeCallbacksAndMessages(null);
            muteKey.close();
            starWindow.close();
            vehicle.stop();
            memory.close();
            menu.release();
            menuButtons.close();
            navControls.close();
            floatMenu.removeAll();
            carHome.close();
            radio.close();
            modes.close();
            seats.close();
            controls.close();
            keepers.values().forEach(ChoiceKeeper::close);
            carBars.values().forEach(CarBar::close);
            carBars.clear();
            Updater.of(this).setListener(null);
            updateButton.close();
            seatFour.close();
            comfort.close();
            cruise.close();
            cruiseBar.close();
            corner.close();
            probes.close();
            modes = null;
            running = null;
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (modes == null) {
            return;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && isActivity(event)) {
            String app = event.getPackageName().toString();
            if (!app.equals(menu.foreground())) {
                menu.onForeground(app);
                updateBar();
            }
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null) {
            starWindow.onWindow(event.getPackageName().toString());
        }
        menuButtons.refresh(false);
    }

    /** Dialogs, toasts and panels send the same event but do not change the app on screen. */
    private boolean isActivity(AccessibilityEvent event) {
        if (event.getPackageName() == null || event.getClassName() == null) {
            return false;
        }
        try {
            getPackageManager().getActivityInfo(new ComponentName(
                    event.getPackageName().toString(), event.getClassName().toString()), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (modes != null) {
            updateBar();
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences preferences, String key) {
        if (Prefs.LAST_MODE.equals(key) || Prefs.STEER_KEPT.equals(key) || Prefs.WIPER_KEPT.equals(key)) {
            return;
        }
        if (Prefs.STEER_KEEP.equals(key)) {
            keepers.get(ChoiceKeeper.What.STEER).onSwitch();
            return;
        }
        if (Prefs.MODE_MEMORY.equals(key)) {
            memory.onSwitch();
            return;
        }
        if (!Prefs.flag(prefs, Prefs.MENU_BUTTON)) {
            menu.forgetButton();
        }
        muteKey.setWanted(Prefs.wheelAction(prefs, Prefs.WHEEL_DOUBLE) != WheelAction.NONE);
        comfort.apply();
        menu.apply();
        menuButtons.refresh(false);
        updateBar();
    }

    /** A window whose x may be negative, that is, left of where the system starts counting. */
    static LayoutParams overlay(int width, int height) {
        return overlay(width, height,
                LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_LAYOUT_NO_LIMITS);
    }

    static LayoutParams overlay(int width, int height, int extraFlags) {
        LayoutParams params = new LayoutParams(
                width,
                height,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                LayoutParams.FLAG_NOT_FOCUSABLE | LayoutParams.FLAG_NOT_TOUCH_MODAL | extraFlags,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        return params;
    }

    private void updateBar() {
        Point screen = new Point();
        windows.getDefaultDisplay().getRealSize(screen);
        if (seenPanelHeight > 0) {
            // The old places depend on the size of the buttons, and that on the height of the panel.
            BarPrefs.migrate(this, prefs, screen.x);
        }
        BarPrefs.Layout layout = BarPrefs.MODES.measure(this, prefs, screen.x);
        modes.update(layout, shadeOpen || BarWindow.shouldHide(prefs, BarPrefs.MODES, panelHidden, cameraOn),
                frameRight);
        seats.update(BarPrefs.SEATS.measure(this, prefs, screen.x),
                shadeOpen || BarWindow.shouldHide(prefs, BarPrefs.SEATS, panelHidden, cameraOn), frameRight);
        carBars.forEach((row, bar) -> bar.update(row.measure(this, prefs, screen.x),
                shadeOpen || BarWindow.shouldHide(prefs, row, panelHidden, cameraOn), frameRight));
        BarPrefs.End end = BarPrefs.end(this, prefs, screen.x);
        boolean updateShown = updateButton.update(end, frameRight, shadeOpen, panelHidden, cameraOn);
        cruiseBar.update(end, updateShown, screen.x, frameRight, shadeOpen, panelHidden, cameraOn);

        boolean camera = cameraOn && Prefs.flag(prefs, Prefs.HIDE_CAMERA);
        boolean fullscreen = panelHidden && Prefs.flag(prefs, Prefs.HIDE_FULLSCREEN);
        boolean menuHidden = menu.isHidden();
        // In a full-screen app the button stays while the menu is there to be hidden, then it goes too.
        corner.update(layout.height, layout.iconSize, menuHidden,
                !hasCornerButton(this, prefs) || shadeOpen || (menuHidden && fullscreen) || camera, frameRight);
        navControls.update(shadeOpen || camera, panelHidden, menu.foreground(), frameRight);
        floatMenu.update(shadeOpen || cameraOn, menu.foreground(), frameLeft, frameRight);
    }

    private void refreshFloat() {
        if (floatMenu != null) {
            floatMenu.refresh();
        }
    }

    private void onMenuClick() {
        if (!ServiceSwitch.isAllowed(this)) {
            Toast.makeText(this, R.string.toast_menu_denied, Toast.LENGTH_LONG).show();
            return;
        }
        menu.toggle();
        updateBar();
    }

    @Override
    public void onDown(WheelButton button) {
        if (button == WheelButton.STAR && Prefs.wheelAction(prefs, button.hold) != WheelAction.NONE) {
            starWindow.onDown();
        }
    }

    @Override
    public void onShort(WheelButton button) {
        if (button == WheelButton.STAR) {
            starWindow.onShort();
        }
    }

    @Override
    public void onHold(WheelButton button) {
        WheelAction action = Prefs.wheelAction(prefs, button.hold);
        DiagLog.add(button.name + ", длительное нажатие: " + action);
        if (button == WheelButton.STAR && action != WheelAction.NONE) {
            starWindow.onHold(() -> act(action, button.holdApp));
        } else {
            act(action, button.holdApp);
        }
    }

    /** Only Mute has an action for it; the others do the car's own work twice. */
    @Override
    public void onDouble(WheelButton button) {
        if (button == WheelButton.MUTE) {
            WheelAction action = Prefs.wheelAction(prefs, Prefs.WHEEL_DOUBLE);
            DiagLog.add("Mute, двойное нажатие: " + action);
            act(action, Prefs.WHEEL_DOUBLE_APP);
        }
    }

    @Override
    public String activePackage() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        return root == null || root.getPackageName() == null ? null : root.getPackageName().toString();
    }

    @Override
    public void back() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private void act(WheelAction action, String appKey) {
        switch (action) {
            case CLIMATE:
                toggleClimate();
                break;
            case ANDROID_SETTINGS:
                Apps.openAndroidSettings(this);
                break;
            case NEXT_MODE:
                modes.next();
                break;
            case CAMERA:
                vehicle.set(Vehicle.KEY_CAMERA_ACTION, cameraOn ? "0" : "1", result -> {
                    if (result != Vehicle.Result.ACCEPTED) {
                        Toast.makeText(this, result == Vehicle.Result.NO_LINK ? getString(R.string.toast_no_link)
                                : getString(R.string.toast_refused, getString(R.string.wheel_camera)),
                                Toast.LENGTH_LONG).show();
                    }
                });
                break;
            case APP:
                String app = prefs.getString(appKey, null);
                if (app != null) {
                    Apps.launch(this, app);
                }
                break;
            case SIDE_MENU:
                onMenuClick();
                break;
            case HOME:
                performGlobalAction(GLOBAL_ACTION_HOME);
                break;
            case BACK:
                performGlobalAction(GLOBAL_ACTION_BACK);
                break;
            case PLAY_PAUSE:
                AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
                long now = SystemClock.uptimeMillis();
                for (int step : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    audio.dispatchMediaKeyEvent(
                            new KeyEvent(now, now, step, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0));
                }
                break;
            default:
                break;
        }
    }

    /** As SystemUI does it; if the system does not allow that, by a tap on the side menu's climate area. */
    private void toggleClimate() {
        try {
            if (startService(new Intent(CLIMATE_TOGGLE).setPackage(CLIMATE_PACKAGE)) != null) {
                return;
            }
            DiagLog.add("Климат: служба не найдена");
        } catch (SecurityException | IllegalStateException e) {
            DiagLog.add("Климат: служба не запущена: " + e);
        }
        boolean clicked = menuButtons.clickClimate();
        DiagLog.add("Климат через боковое меню: " + (clicked ? "нажат" : "не найден"));
        if (!clicked) {
            Toast.makeText(this, R.string.wheel_no_climate, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onPanelInset(int top) {
        if (modes == null) {
            return;
        }
        // Until the panel has been seen once, a zero means "this head unit does not report it".
        boolean hidden = top <= 0 && seenPanelHeight > 0;
        int height = top > 0 ? top : seenPanelHeight;
        if (hidden != panelHidden || height != seenPanelHeight) {
            panelHidden = hidden;
            seenPanelHeight = height;
            updateBar();
        }
    }

    /** The side menu's covers count from the left: they are only there while the menu is. */
    @Override
    public void onFrameLeft(int left) {
        if (modes != null && left != frameLeft) {
            frameLeft = left;
            menuButtons.setFrameLeft(left);
            updateBar();
        }
    }

    @Override
    public void onFrameRight(int right) {
        if (modes != null && right > 0 && right != frameRight) {
            frameRight = right;
            updateBar();
        }
    }

    @Override
    public void onLinkChanged(boolean linked) {
        this.linked = linked;
        if (modes == null) {
            return;
        }
        DiagLog.add(linked ? "Связь с машиной есть" : "Связь с машиной потеряна");
        memory.onLinkChanged(linked, linked && !everLinked);
        everLinked |= linked;
        keepers.values().forEach(keeper -> keeper.onLink(linked));
        muteKey.setLinked(linked);
        if (!linked) {
            currentCode = null;
            gear = null;
            seats.onGear(null);
            refreshFloat();
            comfort.onLinkLost();
            controls.onLinkLost();
            radio.onLinkLost();
            cruise.onState(null);
            for (WheelKey key : wheel.values()) {
                key.reset();
            }
            cameraOn = false;
            menuButtons.setCameraOn(false);
            modes.onMode(null);
            updateBar();
        }
    }

    @Override
    public void onValue(String key, String value) {
        if (modes == null) {
            return;
        }
        if (Vehicle.KEY_WHEEL.equals(key)) {
            int[] press = WheelKey.parse(value);
            if (press != null) {
                cruise.onWheel(press[0], press[1]);
            }
            for (WheelButton button : WheelButton.values()) {
                if (press != null && press[0] == button.code) {
                    wheel.get(button).onAction(press[1]);
                }
            }
            return;
        }
        if (CarButton.keys().contains(key)) {
            controls.onValue(key, value);
            for (Map.Entry<ChoiceKeeper.What, ChoiceKeeper> keeper : keepers.entrySet()) {
                if (keeper.getKey().button.key.equals(key)) {
                    keeper.getValue().onValue(value);
                }
            }
            return;
        }
        if (RADIO_KEYS.contains(key)) {
            radio.onValue(key, value);
            return;
        }
        if (Vehicle.KEY_GEAR.equals(key)) {
            gear = value;
            seats.onGear(value);
            refreshFloat();
            return;
        }
        if (Vehicle.KEY_REST_ANSWER.equals(key)) {
            seatFour.onAnswer(value);
            return;
        }
        if (Vehicle.KEY_COMFORT.equals(key)) {
            comfort.onFactory(value);
            return;
        }
        if (Vehicle.KEY_CRUISE.equals(key)) {
            cruise.onState(value);
            return;
        }
        if (Vehicle.KEY_MUTE.equals(key)) {
            muteKey.onMuted(value);
            return;
        }
        if (Vehicle.KEY_CAMERA.equals(key)) {
            cameraOn = Vehicle.isCameraOn(value);
            menuButtons.setCameraOn(cameraOn);
            updateBar();
        } else if (Vehicle.KEY_DRIVE_MODE.equals(key)) {
            currentCode = value;
            boolean ours = value != null && value.equals(askedMode)
                    && SystemClock.uptimeMillis() - askedAt < ModeButtons.CONFIRM_MS;
            DiagLog.add("Режим от машины: " + value + (ours ? ", по команде OneTap" : ", OneTap его не включал"));
            if (ours) {
                askedMode = null;
            }
            modes.onMode(value);
            controls.onDriveMode();
            keepers.get(ChoiceKeeper.What.STEER).onMode(value);
        } else if (Vehicle.KEY_POWER.equals(key)) {
            DiagLog.add("Зажигание: " + value);
            keepers.values().forEach(keeper -> keeper.onPower(value));
            comfort.onPower(value);
        }
        memory.onValue(key, value);
    }
}
