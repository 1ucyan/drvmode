package com.haval.modebar;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowManager.LayoutParams;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.ImageView;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Gives buttons of the side menu other apps by laying own buttons exactly over the factory ones.
 *
 * SystemUI has the apps written into its code, so its buttons cannot be changed, only covered. Where
 * a button is not covered, a tap still reaches SystemUI, which reports it, and the app is started too.
 *
 * A long press can start a second app. A button that keeps its factory app gets a clear cover then,
 * and a short tap on it is passed on to SystemUI's own button.
 */
final class SideMenuButtons {
    static final String SYSTEM_UI = "com.android.systemui";

    private static final String ACTION_CLICK = SYSTEM_UI + ".intent.action.DOCK_CLICK";
    private static final String EXTRA_BUTTON = "button";
    /** Window changes come in bursts. */
    private static final long LOOK_DELAY_MS = 80;
    /** Lets the factory app open first, so that the chosen one ends up on top. */
    private static final long AFTER_FACTORY_MS = 300;
    /** Share of the menu's width; the factory drawings are about as large. */
    private static final float ICON_SHARE = 0.45f;

    private final AccessibilityService service;
    private final WindowManager windows;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable look = () -> show(find());
    private final Map<MenuButton, Cover> covers = new EnumMap<>(MenuButton.class);
    private final Drawable background;
    private final BroadcastReceiver clicks = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            MenuButton button = MenuButton.fromClick(intent.getStringExtra(EXTRA_BUTTON));
            String app = button == null ? null : Prefs.menuApp(prefs, button);
            if (app != null) {
                handler.postDelayed(() -> Apps.launch(service, app), AFTER_FACTORY_MS);
            }
        }
    };
    /** Empty while the menu is not on screen. */
    private MenuLayout layout = new MenuLayout();
    /** Buttons this head unit has, once the menu has been seen. */
    private MenuLayout seen;
    private int frameLeft;
    private boolean cameraOn;

    /** Screen positions of the menu and of its visible buttons. */
    static final class MenuLayout {
        final Rect menu = new Rect();
        final Map<MenuButton, Rect> buttons = new EnumMap<>(MenuButton.class);
    }

    SideMenuButtons(AccessibilityService service, WindowManager windows, SharedPreferences prefs) {
        this.service = service;
        this.windows = windows;
        this.prefs = prefs;
        background = menuBackground(service);
        service.registerReceiver(clicks, new IntentFilter(ACTION_CLICK));
    }

    void close() {
        service.unregisterReceiver(clicks);
        handler.removeCallbacksAndMessages(null);
        show(new MenuLayout());
    }

    /** Buttons and their places as last seen on screen; empty if never seen. */
    Map<MenuButton, Rect> seen() {
        return seen == null ? new EnumMap<>(MenuButton.class) : seen.buttons;
    }

    /** False only when the menu has been seen without this button. */
    boolean mayExist(MenuButton button) {
        return seen == null || seen.buttons.containsKey(button);
    }

    /** Looks the menu up again soon. Nothing is read while no button is replaced, unless asked for. */
    void refresh(boolean evenIfUnused) {
        if (evenIfUnused || !covers.isEmpty() || isUsed()) {
            handler.removeCallbacks(look);
            handler.postDelayed(look, LOOK_DELAY_MS);
        }
    }

    void setCameraOn(boolean on) {
        if (cameraOn != on) {
            cameraOn = on;
            show(layout);
        }
    }

    void setFrameLeft(int left) {
        frameLeft = left;
        show(layout);
    }

    void show(MenuLayout found) {
        layout = found;
        if (!found.buttons.isEmpty()) {
            seen = found;
        }
        for (MenuButton button : MenuButton.values()) {
            String app = Prefs.menuApp(prefs, button);
            String longApp = Prefs.menuLongApp(prefs, button);
            if (longApp != null && Apps.icon(service, longApp) == null) {
                longApp = null;
            }
            Rect place = cameraOn || (app == null && longApp == null) ? null : found.buttons.get(button);
            Drawable icon = place == null || app == null ? null : Apps.icon(service, app);
            Cover cover = covers.get(button);
            if (place == null || (app != null && icon == null)) {
                if (cover != null) {
                    windows.removeViewImmediate(cover);
                    covers.remove(button);
                }
                continue;
            }
            LayoutParams params = cover == null
                    ? ModeBarService.overlay(0, 0) : (LayoutParams) cover.getLayoutParams();
            params.setTitle("SideMenu " + button);
            params.x = place.left - frameLeft;
            params.y = place.top;
            params.width = place.width();
            params.height = place.height();
            if (cover == null) {
                cover = new Cover(service);
                covers.put(button, cover);
                windows.addView(cover, params);
            } else {
                windows.updateViewLayout(cover, params);
            }
            String system = Prefs.menuIcon(prefs, button);
            Drawable drawing = system == null ? null : SystemIcons.get(service, system);
            String held = longApp;
            if (held == null) {
                cover.setOnLongClickListener(null);
                cover.setLongClickable(false);
            } else {
                cover.setOnLongClickListener(view -> {
                    DiagLog.add("Удержание на " + button + ": " + held);
                    Apps.launch(service, held);
                    return true;
                });
            }
            if (app == null) {
                // The factory button shows through and gets the short tap.
                cover.set(null, place, found.menu, false);
                cover.setContentDescription(service.getString(button.title));
                cover.setOnClickListener(view -> passOn(button));
                continue;
            }
            if (Prefs.hasFactoryIcon(prefs, button)) {
                cover.set(null, place, found.menu, false);
            } else if (drawing != null) {
                cover.set(drawing, place, found.menu, true);
            } else {
                cover.set(icon, place, found.menu, false);
            }
            cover.setContentDescription(Apps.label(service, app));
            cover.setOnClickListener(view -> Apps.launch(service, app));
        }
    }

    /** A short tap on a clear cover. */
    private void passOn(MenuButton button) {
        boolean done = clickFactory(button.viewId);
        DiagLog.add("Заводская кнопка " + button + (done ? " нажата" : ": нажать не удалось"));
        if (!done && button == MenuButton.HOME) {
            // Covered from the start, so it must work whatever SystemUI does.
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        }
    }

    private boolean isUsed() {
        for (MenuButton button : MenuButton.values()) {
            if (Prefs.menuApp(prefs, button) != null || Prefs.menuLongApp(prefs, button) != null) {
                return true;
            }
        }
        return false;
    }

    /** Taps the climate area of the side menu; false when the menu is not on screen. */
    boolean clickClimate() {
        return clickFactory(SYSTEM_UI + ":id/hvac_hot_area");
    }

    /** Taps SystemUI's own button, which may be under a clear cover. */
    private boolean clickFactory(String viewId) {
        boolean done = false;
        for (AccessibilityNodeInfo root : systemUiRoots()) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(viewId);
            if (nodes != null) {
                for (AccessibilityNodeInfo node : nodes) {
                    if (!done) {
                        AccessibilityNodeInfo target = node;
                        // The id may sit on a picture inside the button: the nearest clickable parent takes it.
                        while (target != null && !target.isClickable()) {
                            AccessibilityNodeInfo parent = target.getParent();
                            if (target != node) {
                                target.recycle();
                            }
                            target = parent;
                        }
                        if (target != null) {
                            done = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                            if (target != node) {
                                target.recycle();
                            }
                        }
                    }
                    node.recycle();
                }
            }
            root.recycle();
        }
        return done;
    }

    private List<AccessibilityNodeInfo> systemUiRoots() {
        List<AccessibilityNodeInfo> roots = new java.util.ArrayList<>();
        for (AccessibilityWindowInfo window : service.getWindows()) {
            if (window.getType() == AccessibilityWindowInfo.TYPE_SYSTEM) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null && SYSTEM_UI.contentEquals(String.valueOf(root.getPackageName()))) {
                    roots.add(root);
                } else if (root != null) {
                    root.recycle();
                }
            }
            window.recycle();
        }
        return roots;
    }

    /**
     * Reads only the window of SystemUI that holds the menu. Every node and window read is recycled:
     * this runs on each change of windows, and the system keeps a pool of them.
     */
    private MenuLayout find() {
        MenuLayout found = new MenuLayout();
        for (AccessibilityWindowInfo window : service.getWindows()) {
            if (found.buttons.isEmpty() && window.getType() == AccessibilityWindowInfo.TYPE_SYSTEM) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null) {
                    if (SYSTEM_UI.contentEquals(String.valueOf(root.getPackageName()))) {
                        for (MenuButton button : MenuButton.values()) {
                            Rect place = new Rect();
                            if (bounds(root, button.viewId, place)) {
                                found.buttons.put(button, place);
                            }
                        }
                        if (!found.buttons.isEmpty()) {
                            window.getBoundsInScreen(found.menu);
                        }
                    }
                    root.recycle();
                }
            }
            window.recycle();
        }
        return found;
    }

    private static boolean bounds(AccessibilityNodeInfo root, String viewId, Rect out) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(viewId);
        if (nodes == null || nodes.isEmpty()) {
            return false;
        }
        boolean visible = nodes.get(0).isVisibleToUser();
        if (visible) {
            nodes.get(0).getBoundsInScreen(out);
        }
        for (AccessibilityNodeInfo node : nodes) {
            node.recycle();
        }
        return visible && !out.isEmpty();
    }

    /** SystemUI's own picture, so that the covers do not stand out. */
    private static Drawable menuBackground(Context context) {
        try {
            Context systemUi = context.createPackageContext(SYSTEM_UI, 0);
            int id = systemUi.getResources().getIdentifier("bg_dock", "drawable", SYSTEM_UI);
            return id == 0 ? null : systemUi.getDrawable(id);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private final class Cover extends ImageView {
        private final Rect place = new Rect();
        private final Rect menu = new Rect();

        Cover(Context context) {
            super(context);
            setScaleType(ScaleType.FIT_CENTER);
        }

        /** Without an icon the cover is clear and the factory button shows through. */
        void set(Drawable icon, Rect place, Rect menu, boolean menuDrawing) {
            this.place.set(place);
            this.menu.set(menu);
            int size = Math.round(menu.width() * ICON_SHARE);
            if (menuDrawing) {
                // SystemUI's drawings are as large as the button and carry their own pressed look.
                setPadding(0, 0, 0, 0);
                setScaleType(ScaleType.CENTER_INSIDE);
                setForeground(null);
            } else {
                int padX = Math.max(0, (place.width() - size) / 2);
                int padY = Math.max(0, (place.height() - size) / 2);
                setPadding(padX, padY, padX, padY);
                setScaleType(ScaleType.FIT_CENTER);
                setForeground(ButtonRow.ripple(Color.WHITE, size));
            }
            setImageDrawable(icon);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (getDrawable() == null) {
                return;
            }
            // The factory window is black under a slightly transparent picture.
            canvas.drawColor(background == null ? 0xFF1F1B18 : Color.BLACK);
            if (background != null) {
                background.setBounds(0, 0, menu.width(), menu.height());
                canvas.save();
                canvas.translate(menu.left - place.left, menu.top - place.top);
                background.draw(canvas);
                canvas.restore();
            }
            super.onDraw(canvas);
        }
    }
}
