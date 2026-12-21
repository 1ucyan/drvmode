package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.view.accessibility.AccessibilityEvent;
import android.widget.ImageView;
import android.widget.Toast;

/**
 * Keeps the buttons on top of the factory panels: the drive modes and the one that hides the side menu
 * on the status bar, and replaced buttons on the side menu.
 *
 * It is an accessibility service for one reason: the status bar lies above ordinary app overlays and
 * would take their touches, while an accessibility overlay lies above the status bar.
 */
public class ModeBarService extends AccessibilityService
        implements Vehicle.Listener, SharedPreferences.OnSharedPreferenceChangeListener {
    /** How long the car has to confirm a mode before the button goes back. */
    private static final long CONFIRM_MS = 4000;
    private static final int FALLBACK_HEIGHT = 60;
    /** As wide as the side menu: there both the menu and the status bar leave the corner empty. */
    private static final int MENU_BUTTON_WIDTH = 128;
    /** The side menu's width; the corner button stands right of it, off the engineering menu's corner. */
    private static final int DOCK_WIDTH = 128;

    /**
     * Gravity of the windows that must not move when the side menu hides or comes back. The system counts
     * x from the edge of the room the side menu leaves: the left edge moves with the menu, the right one
     * stays. Counting from the left moved them for a moment each time (seen on the car with 2.0).
     */
    static final int FROM_RIGHT = Gravity.TOP | Gravity.RIGHT;

    /** SystemUI sets this to 0 when the quick settings shade opens and hides the panel icons. */
    private static final String PANEL_ICONS_SHOWN = "quicksettings_statusbar_open";

    private static ModeBarService running;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable confirmTimeout = this::onConfirmTimeout;
    // Only changes count: a value left over from before a restart would hide the buttons for good.
    private final ContentObserver shadeObserver = new ContentObserver(handler) {
        @Override
        public void onChange(boolean selfChange) {
            shadeOpen = Settings.System.getInt(getContentResolver(), PANEL_ICONS_SHOWN, 1) == 0;
            if (bar != null) {
                updateBar();
            }
        }
    };
    private SharedPreferences prefs;
    private WindowManager windows;
    private Vehicle vehicle;
    private ModeBarView bar;
    private LayoutParams barParams;
    private ImageView menuButton;
    private LayoutParams menuButtonParams;
    private PanelProbe probe;
    private FrameProbe frameProbe;
    private SideMenu menu;
    private SideMenuButtons menuButtons;
    private NavControls navControls;
    /** Where the system starts counting x for our windows: it may be the right edge of the side menu. */
    private int frameLeft;
    /** Where the system's right edge for our windows is; the screen's right edge until measured. */
    private int frameRight;

    private boolean linked;
    private boolean cameraOn;
    private boolean shadeOpen;
    /** Height of the status bar as last seen on screen, 0 if never seen. */
    private int seenPanelHeight;
    private boolean panelHidden;
    private String currentCode;
    /** The mode that was tapped and is not confirmed by the car yet. */
    private DriveMode pending;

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
        return DOCK_WIDTH + (cornerButton ? MENU_BUTTON_WIDTH : 0) + buttonWidth;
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

    boolean menuHas(MenuButton button) {
        return menuButtons.mayExist(button);
    }

    /** The permission to change the system's settings has just been granted. */
    void onAllowed() {
        menu.apply();
        updateBar();
    }

    void lookForMenu() {
        menuButtons.refresh(true);
    }

    boolean isLinked() {
        return linked;
    }

    String currentCode() {
        return currentCode;
    }

    @Override
    protected void onServiceConnected() {
        if (bar != null) {
            return;
        }
        prefs = Prefs.of(this);
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);

        bar = new ModeBarView(this, this::onModeClick);
        Point screen = new Point();
        windows.getDefaultDisplay().getRealSize(screen);
        frameRight = screen.x;
        barParams = overlay(0, 0);
        barParams.gravity = FROM_RIGHT;
        barParams.setTitle("ModeBar");
        windows.addView(bar, barParams);

        menuButton = new ImageView(this);
        menuButton.setOnClickListener(view -> onMenuClick());
        menuButtonParams = overlay(MENU_BUTTON_WIDTH, 0);
        menuButtonParams.gravity = FROM_RIGHT;
        menuButtonParams.setTitle("SideMenuButton");
        windows.addView(menuButton, menuButtonParams);

        probe = new PanelProbe(this);
        LayoutParams probeParams =
                overlay(1, LayoutParams.MATCH_PARENT, LayoutParams.FLAG_NOT_TOUCHABLE);
        probeParams.setTitle("ModeBarProbe");
        windows.addView(probe, probeParams);

        frameProbe = new FrameProbe(this);
        LayoutParams frameParams = overlay(LayoutParams.MATCH_PARENT, 1,
                LayoutParams.FLAG_LAYOUT_IN_SCREEN | LayoutParams.FLAG_NOT_TOUCHABLE);
        frameParams.setTitle("ModeBarFrameProbe");
        windows.addView(frameProbe, frameParams);

        running = this;
        // The setting outlives a restart of the head unit, but what the button hid must not stay hidden.
        menu = new SideMenu(this, prefs);
        menu.apply();
        menuButtons = new SideMenuButtons(this, windows, prefs);
        menuButtons.refresh(false);
        navControls = new NavControls(this, windows, prefs);
        updateBar();
        prefs.registerOnSharedPreferenceChangeListener(this);
        getContentResolver().registerContentObserver(
                Settings.System.getUriFor(PANEL_ICONS_SHOWN), false, shadeObserver);
        vehicle = new Vehicle(getPackageName(), this);
        vehicle.start();
    }

    @Override
    public void onDestroy() {
        if (bar != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            getContentResolver().unregisterContentObserver(shadeObserver);
            handler.removeCallbacksAndMessages(null);
            vehicle.stop();
            menu.release();
            menuButtons.close();
            navControls.close();
            windows.removeViewImmediate(bar);
            windows.removeViewImmediate(menuButton);
            windows.removeViewImmediate(probe);
            windows.removeViewImmediate(frameProbe);
            bar = null;
            running = null;
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (bar == null) {
            return;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && isActivity(event)) {
            menu.onForeground(event.getPackageName().toString());
            updateBar();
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
        if (bar != null) {
            updateBar();
        }
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences preferences, String key) {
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

    private static LayoutParams overlay(int width, int height, int extraFlags) {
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
        int height = Prefs.number(prefs, Prefs.HEIGHT);
        if (height == 0) {
            height = autoHeight(this);
        }
        int buttonWidth = height * Prefs.number(prefs, Prefs.BUTTON_WIDTH) / 100;
        int iconSize = height * Prefs.number(prefs, Prefs.ICON_SIZE) / 100;
        int gap = Prefs.number(prefs, Prefs.GAP);
        bar.setIcons(Prefs.iconPack(prefs));
        bar.configure(buttonWidth, height, iconSize, gap, Prefs.flag(prefs, Prefs.DARK_ICONS));

        int shown = 0;
        for (DriveMode mode : DriveMode.values()) {
            boolean show = Prefs.flag(prefs, mode.shownKey());
            bar.setShown(mode, show);
            shown += show ? 1 : 0;
        }

        Point screen = new Point();
        windows.getDefaultDisplay().getRealSize(screen);
        barParams.width = buttonWidth * shown + gap * Math.max(0, shown - 1);
        barParams.height = height;
        int left = prefs.contains(Prefs.POSITION)
                ? Math.max(0, screen.x - barParams.width) * Prefs.number(prefs, Prefs.POSITION) / 1000
                : defaultLeft(buttonWidth, hasCornerButton(this, prefs));
        barParams.x = fromRight(left, barParams.width, frameRight);

        boolean hidden = shown == 0
                || shadeOpen
                || !Prefs.flag(prefs, Prefs.VISIBLE)
                || (panelHidden && Prefs.flag(prefs, Prefs.HIDE_FULLSCREEN))
                || (cameraOn && Prefs.flag(prefs, Prefs.HIDE_CAMERA));
        bar.setVisibility(hidden ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(bar, barParams);
        updateMenuButton(height, iconSize);
        navControls.update(shadeOpen || (cameraOn && Prefs.flag(prefs, Prefs.HIDE_CAMERA)), frameRight);
    }

    private void updateMenuButton(int height, int iconSize) {
        boolean menuHidden = menu.isHidden();
        // The menu itself is always dark.
        int color = menuHidden && Prefs.flag(prefs, Prefs.DARK_ICONS) ? Color.BLACK : Color.WHITE;
        int padX = Math.max(0, (MENU_BUTTON_WIDTH - iconSize) / 2);
        int padY = Math.max(0, (height - iconSize) / 2);
        menuButton.setImageResource(menuHidden ? R.drawable.ic_menu_show : R.drawable.ic_menu_hide);
        menuButton.setContentDescription(
                getString(menuHidden ? R.string.menu_show : R.string.menu_hide));
        menuButton.setImageTintList(ColorStateList.valueOf(color));
        menuButton.setPadding(padX, padY, padX, padY);
        menuButton.setBackground(ModeBarView.ripple(color, height));
        menuButtonParams.x = fromRight(DOCK_WIDTH, MENU_BUTTON_WIDTH, frameRight);
        menuButtonParams.height = height;

        // In a full-screen app the button stays while the menu is there to be hidden, then it goes too.
        boolean hidden = !hasCornerButton(this, prefs)
                || shadeOpen
                || (menuHidden && panelHidden && Prefs.flag(prefs, Prefs.HIDE_FULLSCREEN))
                || (cameraOn && Prefs.flag(prefs, Prefs.HIDE_CAMERA));
        menuButton.setVisibility(hidden ? View.GONE : View.VISIBLE);
        windows.updateViewLayout(menuButton, menuButtonParams);
    }

    private void onMenuClick() {
        if (!ServiceSwitch.isAllowed(this)) {
            toast(getString(R.string.toast_menu_denied));
            return;
        }
        menu.toggle();
        updateBar();
    }

    private void onPanelInset(int top) {
        if (bar == null) {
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
    private void onFrameLeft(int left) {
        if (bar != null && left != frameLeft) {
            frameLeft = left;
            menuButtons.setFrameLeft(left);
        }
    }

    private void onFrameRight(int right) {
        if (bar != null && right > 0 && right != frameRight) {
            frameRight = right;
            updateBar();
        }
    }

    private void onModeClick(DriveMode mode) {
        pending = mode;
        bar.setActive(mode);
        handler.removeCallbacks(confirmTimeout);
        vehicle.setMode(mode, accepted -> {
            if (pending != mode) {
                return;
            }
            if (!accepted) {
                pending = null;
                bar.setActive(DriveMode.fromCode(currentCode));
                toast(getString(R.string.toast_no_link));
            } else if (mode.code.equals(currentCode)) {
                pending = null;
            } else {
                handler.postDelayed(confirmTimeout, CONFIRM_MS);
            }
        });
    }

    private void onConfirmTimeout() {
        if (pending == null) {
            return;
        }
        String title = getString(pending.title);
        pending = null;
        bar.setActive(DriveMode.fromCode(currentCode));
        toast(getString(R.string.toast_not_applied, title));
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onLinkChanged(boolean linked) {
        this.linked = linked;
        if (!linked && bar != null) {
            currentCode = null;
            cameraOn = false;
            menuButtons.setCameraOn(false);
            if (pending == null) {
                bar.setActive(null);
            }
            updateBar();
        }
    }

    @Override
    public void onValue(String key, String value) {
        if (bar == null) {
            return;
        }
        if (Vehicle.KEY_CAMERA.equals(key)) {
            cameraOn = "1".equals(value);
            menuButtons.setCameraOn(cameraOn);
            updateBar();
        } else if (Vehicle.KEY_DRIVE_MODE.equals(key)) {
            currentCode = value;
            if (pending != null && pending.code.equals(value)) {
                pending = null;
                handler.removeCallbacks(confirmTimeout);
            }
            if (pending == null) {
                bar.setActive(DriveMode.fromCode(value));
            }
        }
    }

    /**
     * An invisible strip that the system lays out below the status bar. Its top edge tells how high
     * the panel is and whether it is on screen at all.
     */
    private final class PanelProbe extends View {
        PanelProbe(Context context) {
            super(context);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            post(() -> {
                int[] location = new int[2];
                getLocationOnScreen(location);
                onPanelInset(location[1]);
            });
        }
    }

    /** An invisible line laid out like the buttons, across all the width the system gives them. */
    private final class FrameProbe extends View {
        FrameProbe(Context context) {
            super(context);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            post(() -> {
                int[] location = new int[2];
                getLocationOnScreen(location);
                onFrameLeft(location[0]);
                onFrameRight(location[0] + getWidth());
            });
        }
    }
}
