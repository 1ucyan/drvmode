package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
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
import android.widget.Toast;

import java.util.Map;

/**
 * Keeps the buttons on top of the factory panels: the drive modes and the one that hides the side menu
 * on the status bar, and replaced buttons on the side menu.
 *
 * It is an accessibility service for one reason: the status bar lies above ordinary app overlays and
 * would take their touches, while an accessibility overlay lies above the status bar.
 */
public class ModeBarService extends AccessibilityService implements Vehicle.Listener,
        SharedPreferences.OnSharedPreferenceChangeListener, ScreenProbes.Listener, ModeButtons.Car,
        ModeMemory.Car {
    private static final int FALLBACK_HEIGHT = 60;
    /** The side menu's width; the corner button stands right of it, off the engineering menu's corner. */
    static final int DOCK_WIDTH = 128;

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
    private SharedPreferences prefs;
    private WindowManager windows;
    private Vehicle vehicle;
    private ModeButtons modes;
    private CornerButton corner;
    private ScreenProbes probes;
    private SideMenu menu;
    private SideMenuButtons menuButtons;
    private NavControls navControls;
    private ModeMemory memory;
    private WheelKey wheel;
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

    static ModeBarService running() {
        return running;
    }

    /** Height the buttons get when the user has not set one. */
    static int autoHeight(Context context) {
        if (running != null && running.seenPanelHeight > 0) {
            return running.seenPanelHeight;
        }
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        int height = id == 0 ? 0 : context.getResources().getDimensionPixelSize(id);
        return height > 0 ? height : FALLBACK_HEIGHT;
    }

    /** One button away from the corner button, or from the side menu when there is none. */
    static int defaultLeft(int buttonWidth, boolean cornerButton) {
        return DOCK_WIDTH + (cornerButton ? CornerButton.WIDTH : 0) + buttonWidth;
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

    ModeMemory memory() {
        return memory;
    }

    long lastWheelPress() {
        return wheel.lastPress();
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
        vehicle.setMode(mode, callback);
    }

    @Override
    public void set(String key, String value, Vehicle.SetCallback callback) {
        vehicle.set(key, value, callback);
    }

    /** What the diagnostics screen shows about the service, one fact a line. */
    String diagnostics() {
        StringBuilder text = new StringBuilder();
        line(text, "Связь с машиной", linked ? "есть" : "нет");
        line(text, "Код режима", currentCode == null ? "не получен" : currentCode);
        line(text, "Камера", cameraOn ? "включена" : "выключена");
        line(text, "Зажигание (car.basic.power_mode)", memory.power() == null ? "не получено" : memory.power());
        line(text, "Заводская память режима", memory.factoryValue() == null ? "не найдена" : memory.factoryValue());
        line(text, "Память режима", getString(keeperText(memory.keeper())));
        line(text, "Запомненный режим", String.valueOf(prefs.getString(Prefs.LAST_MODE, "нет")));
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
        corner = new CornerButton(this, windows, prefs, this::onMenuClick);
        probes = new ScreenProbes(this, windows, this);

        running = this;
        // The setting outlives a restart of the head unit, but what the button hid must not stay hidden.
        menu = new SideMenu(this, prefs);
        menu.apply();
        menuButtons = new SideMenuButtons(this, windows, prefs);
        menuButtons.refresh(false);
        navControls = new NavControls(this, windows, prefs);
        memory = new ModeMemory(prefs, this, handler);
        wheel = new WheelKey(handler, new WheelKey.Listener() {
            @Override
            public void onHold() {
                onWheel("длительное нажатие", Prefs.WHEEL_HOLD, Prefs.WHEEL_HOLD_APP);
            }

            @Override
            public void onDouble() {
                onWheel("двойное нажатие", Prefs.WHEEL_DOUBLE, Prefs.WHEEL_DOUBLE_APP);
            }
        });
        updateBar();
        prefs.registerOnSharedPreferenceChangeListener(this);
        getContentResolver().registerContentObserver(
                Settings.System.getUriFor(PANEL_ICONS_SHOWN), false, shadeObserver);
        vehicle = new Vehicle(getPackageName(), this);
        vehicle.start();
        Updater.of(this).schedule(handler, prefs);
    }

    @Override
    public void onDestroy() {
        if (modes != null) {
            DiagLog.add("Служба остановлена");
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            getContentResolver().unregisterContentObserver(shadeObserver);
            handler.removeCallbacksAndMessages(null);
            vehicle.stop();
            memory.close();
            menu.release();
            menuButtons.close();
            navControls.close();
            modes.close();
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
        if (Prefs.LAST_MODE.equals(key)) {
            return;
        }
        if (Prefs.MODE_MEMORY.equals(key)) {
            memory.onSwitch();
            return;
        }
        if (!Prefs.flag(prefs, Prefs.MENU_BUTTON)) {
            menu.forgetButton();
        }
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
        ModeButtons.Layout layout = ModeButtons.measure(this, prefs, screen.x);
        boolean camera = cameraOn && Prefs.flag(prefs, Prefs.HIDE_CAMERA);
        boolean fullscreen = panelHidden && Prefs.flag(prefs, Prefs.HIDE_FULLSCREEN);
        modes.update(layout, shadeOpen || !Prefs.flag(prefs, Prefs.VISIBLE) || fullscreen || camera, frameRight);

        boolean menuHidden = menu.isHidden();
        // In a full-screen app the button stays while the menu is there to be hidden, then it goes too.
        corner.update(layout.height, layout.iconSize, menuHidden,
                !hasCornerButton(this, prefs) || shadeOpen || (menuHidden && fullscreen) || camera, frameRight);
        navControls.update(shadeOpen || camera, panelHidden, menu.foreground(), frameRight);
    }

    private void onMenuClick() {
        if (!ServiceSwitch.isAllowed(this)) {
            Toast.makeText(this, R.string.toast_menu_denied, Toast.LENGTH_LONG).show();
            return;
        }
        menu.toggle();
        updateBar();
    }

    private void onWheel(String press, String key, String appKey) {
        WheelAction action = Prefs.wheelAction(prefs, key);
        DiagLog.add("Mute, " + press + ": " + action);
        switch (action) {
            case CLIMATE:
                toggleClimate();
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
        if (!linked) {
            currentCode = null;
            wheel.reset();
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
            wheel.onValue(value);
            return;
        }
        if (Vehicle.KEY_CAMERA.equals(key)) {
            cameraOn = "1".equals(value);
            menuButtons.setCameraOn(cameraOn);
            updateBar();
        } else if (Vehicle.KEY_DRIVE_MODE.equals(key)) {
            currentCode = value;
            DiagLog.add("Режим от машины: " + value);
            modes.onMode(value);
        } else if (Vehicle.KEY_POWER.equals(key)) {
            DiagLog.add("Зажигание: " + value);
        }
        memory.onValue(key, value);
    }
}
